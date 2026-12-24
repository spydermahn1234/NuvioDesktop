// JNI surface of nuvio_whisper.dll for com.nuvio.app.features.voice.WhisperNative.
//
// One whisper_context per loaded model, owned by the Kotlin side through an opaque handle. Calls on
// one handle must not overlap (WhisperTranscriber serialises them); different handles may.
// Audio arrives as 16 kHz mono float samples in [-1, 1]; nothing here touches the file system
// except the model load.

#include <jni.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <mutex>
#include <cstdlib>
#include <sstream>
#include <string>
#include <vector>

#include "grammar-parser.h"
#include "whisper.h"

namespace {

// While a model loads: the bytes whisper.cpp reports allocating. It logs each buffer it makes ("CPU
// total size = 190.10 MB" for the weights, "kv self size", "kv cross size", "kv pad size", and
// "compute buffer (conv|encode|cross|decode)"), always in decimal MB. Their sum is the model's real
// footprint; the change in the process's committed memory across the load, used before, also
// counted whatever else the app allocated at the same moment (the home screen, at startup).
std::atomic<bool> g_measuringLoad{false};
std::atomic<long long> g_loadBytes{0};
std::atomic<long long> g_lastLoadBytes{-1};

void countAllocation(const char *text) {
    if (text == nullptr) return;
    const std::string line(text);
    const bool isBuffer = line.find("size") != std::string::npos || line.find("compute buffer") != std::string::npos;
    const size_t equals = line.rfind('=');
    const size_t unit = line.rfind("MB");
    if (!isBuffer || equals == std::string::npos || unit == std::string::npos || unit < equals) return;
    const double megabytes = std::atof(line.c_str() + equals + 1);
    if (megabytes > 0.0) g_loadBytes += static_cast<long long>(megabytes * 1e6);
}

// whisper.cpp and ggml log every model load and decode to stderr; the app's own log says what
// matters. Only the buffer sizes of a load are read, and only while one is in progress.
void quietLog(enum ggml_log_level, const char *text, void *) {
    if (g_measuringLoad.load()) countAllocation(text);
}

std::atomic<bool> g_logSilenced{false};

void silenceLogs() {
    bool expected = false;
    if (g_logSilenced.compare_exchange_strong(expected, true)) {
        whisper_log_set(quietLog, nullptr);
        ggml_log_set(quietLog, nullptr);
    }
}

std::string toUtf8(JNIEnv *env, jstring value) {
    if (value == nullptr) return {};
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

// NewStringUTF wants Modified UTF-8, which differs from the model's UTF-8 for supplementary
// characters and NUL; going through a byte array and String(bytes, UTF_8) is exact.
jstring fromUtf8(JNIEnv *env, const std::string &text) {
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(text.size()));
    if (bytes == nullptr) return nullptr;
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(text.size()), reinterpret_cast<const jbyte *>(text.data()));
    jclass stringClass = env->FindClass("java/lang/String");
    jmethodID constructor = env->GetMethodID(stringClass, "<init>", "([BLjava/lang/String;)V");
    jstring charset = env->NewStringUTF("UTF-8");
    auto result = static_cast<jstring>(env->NewObject(stringClass, constructor, bytes, charset));
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(stringClass);
    return result;
}

whisper_context *context(jlong handle) { return reinterpret_cast<whisper_context *>(handle); }

// The encoder normally runs over a full 30 s window (1500 frames, 50 per second) however short the
// clip, which is nearly all of a command's decode time: small.en took ~3.2 s for a one-word
// "pause". Voice control only ever sends short commands, so the window is cut to the clip plus a
// margin, but never below 384 frames (~7.7 s). The floor is measured, not a guess: on noisy,
// echoey command clips (small.en) a 200-frame window repeated the command ("Pause. Pause.",
// "Play. Play. Play.") and sometimes ran on for 8 s, while 384 matched the full window's text on
// every clip at ~0.7 s against ~3.1 s. Too short a window is what the model never saw in training.
int audioContextFor(whisper_context *ctx, size_t sampleCount) {
    // NUVIO_WHISPER_AUDIO_CTX=<frames> overrides it (0 = full window), for measuring.
    if (const char *forced = std::getenv("NUVIO_WHISPER_AUDIO_CTX")) return std::atoi(forced);
    constexpr int kFramesPerSecond = 50;
    constexpr int kMarginFrames = 2 * kFramesPerSecond;
    constexpr int kFloorFrames = 384;
    const int full = whisper_model_n_audio_ctx(ctx);
    const int clipFrames = static_cast<int>((sampleCount * kFramesPerSecond + WHISPER_SAMPLE_RATE - 1) / WHISPER_SAMPLE_RATE);
    int frames = clipFrames + kMarginFrames;
    if (frames < kFloorFrames) frames = kFloorFrames;
    frames = (frames + 31) / 32 * 32;  // whole blocks, as whisper.cpp's own examples pick it
    return frames >= full ? 0 : frames;  // 0 = the model's own full window
}

struct GrammarArgs {
    const whisper_grammar_element **rules;
    size_t count;
    size_t startRule;
};

struct Decoded {
    std::string text;
    float logprobSum = 0.0f;
    float logprobMin = 0.0f;
    int tokens = 0;
};

// One utterance through whisper, the same settings for both calls; with [grammar] the output is held
// to it and no temperature fallback runs (a constrained decode's low log-probabilities are the
// confidence the caller reads, not a reason to decode again).
bool decode(whisper_context *ctx, const std::vector<float> &pcm, const std::string &prompt, int threads,
            const GrammarArgs *grammar, Decoded &out) {
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads > 0 ? threads : 4;
    params.language = "en";
    params.translate = false;
    params.no_context = true;
    params.single_segment = true;
    params.no_timestamps = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_special = false;
    params.print_timestamps = false;
    params.suppress_blank = true;
    params.suppress_nst = true;
    params.initial_prompt = prompt.empty() ? nullptr : prompt.c_str();
    params.audio_ctx = audioContextFor(ctx, pcm.size());
    // A command is a handful of words; a decode stuck repeating itself stops here instead of
    // running on (and through whisper's temperature fallbacks) for seconds.
    params.max_tokens = 48;
    if (grammar != nullptr) {
        params.grammar_rules = grammar->rules;
        params.n_grammar_rules = grammar->count;
        params.i_start_rule = grammar->startRule;
        params.grammar_penalty = 100.0f;
        params.temperature_inc = 0.0f;
    }

    if (whisper_full(ctx, params, pcm.data(), static_cast<int>(pcm.size())) != 0) return false;
    const whisper_token eot = whisper_token_eot(ctx);
    const int segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < segments; ++i) {
        const char *segment = whisper_full_get_segment_text(ctx, i);
        if (segment != nullptr) out.text += segment;
        const int tokens = whisper_full_n_tokens(ctx, i);
        for (int j = 0; j < tokens; ++j) {
            const whisper_token_data token = whisper_full_get_token_data(ctx, i, j);
            if (token.id >= eot) continue;  // timestamps, start/end markers: not words
            out.logprobSum += token.plog;
            out.logprobMin = out.tokens == 0 ? token.plog : std::min(out.logprobMin, token.plog);
            out.tokens++;
        }
    }
    return true;
}

// fork:lyric-words - the words whisper is held to: their tokens, which word each belongs to, and the log-probability whisper
// itself gave each one.
struct HeldWords {
    std::vector<whisper_token> tokens;
    std::vector<int> owner;
    std::vector<float> odds;
};

// Called with the odds of every token before one is picked: notes those of the token that has to come and leaves only that one.
void holdToWords(whisper_context *ctx, whisper_state *, const whisper_token_data *, int written, float *logits, void *data) {
    auto *held = static_cast<HeldWords *>(data);
    const int vocabulary = whisper_n_vocab(ctx);
    const size_t at = static_cast<size_t>(written);
    const whisper_token next = at < held->tokens.size() ? held->tokens[at] : whisper_token_eot(ctx);
    if (at < held->odds.size()) {
        float top = -INFINITY;
        for (int i = 0; i < vocabulary; ++i) top = std::max(top, logits[i]);
        double sum = 0.0;
        for (int i = 0; i < vocabulary; ++i) {
            if (std::isfinite(logits[i])) sum += std::exp(static_cast<double>(logits[i] - top));
        }
        held->odds[at] = std::isfinite(logits[next]) ? static_cast<float>(logits[next] - top - std::log(sum)) : -30.0f;
    }
    for (int i = 0; i < vocabulary; ++i) logits[i] = -INFINITY;
    logits[next] = 10.0f;
}

// Real UTF-8 of [value] (GetStringUTFChars gives Java's own kind, which writes some characters differently).
std::string utf8Of(JNIEnv *env, jstring value) {
    if (value == nullptr) return {};
    jclass stringClass = env->FindClass("java/lang/String");
    jstring charset = env->NewStringUTF("UTF-8");
    auto bytes = static_cast<jbyteArray>(env->CallObjectMethod(value, env->GetMethodID(stringClass, "getBytes", "(Ljava/lang/String;)[B"), charset));
    std::string out;
    if (bytes != nullptr) {
        out.resize(static_cast<size_t>(env->GetArrayLength(bytes)));
        env->GetByteArrayRegion(bytes, 0, static_cast<jsize>(out.size()), reinterpret_cast<jbyte *>(&out[0]));
        env->DeleteLocalRef(bytes);
    }
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(stringClass);
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeInit(JNIEnv *env, jobject, jstring modelPath) {
    silenceLogs();
    const std::string path = toUtf8(env, modelPath);
    if (path.empty()) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    params.flash_attn = false;
    // Loads are serialised by the Kotlin side (one transcriber, under its engine lock).
    g_loadBytes = 0;
    g_measuringLoad = true;
    whisper_context *ctx = whisper_init_from_file_with_params(path.c_str(), params);
    g_measuringLoad = false;
    g_lastLoadBytes = ctx != nullptr && g_loadBytes.load() > 0 ? g_loadBytes.load() : -1;
    return reinterpret_cast<jlong>(ctx);
}

// What the last nativeInit allocated by whisper.cpp's own account, in bytes; -1 when unknown.
JNIEXPORT jlong JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeLastLoadBytes(JNIEnv *, jobject) {
    return static_cast<jlong>(g_lastLoadBytes.load());
}

JNIEXPORT jstring JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeTranscribe(
    JNIEnv *env, jobject, jlong handle, jfloatArray samples, jstring initialPrompt, jint threads) {
    whisper_context *ctx = context(handle);
    if (ctx == nullptr || samples == nullptr) return nullptr;
    const jsize count = env->GetArrayLength(samples);
    std::vector<float> pcm(static_cast<size_t>(count));
    env->GetFloatArrayRegion(samples, 0, count, pcm.data());
    const std::string prompt = toUtf8(env, initialPrompt);
    Decoded decoded;
    if (!decode(ctx, pcm, prompt, threads, nullptr, decoded)) return nullptr;
    return fromUtf8(env, decoded.text);
}

// The same decode, its output held to [grammar] (GBNF, starting at [startRule]): only text the
// grammar allows can come out, so "go write one" cannot when "write" is in no command. Returns
// "<mean log-probability>\t<min log-probability>\t<text>", the confidence for telling a command
// from noise forced into one; null when the grammar does not parse or decoding failed.
JNIEXPORT jstring JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeTranscribeWithGrammar(
    JNIEnv *env, jobject, jlong handle, jfloatArray samples, jstring initialPrompt, jint threads,
    jstring grammarText, jstring startRule) {
    whisper_context *ctx = context(handle);
    if (ctx == nullptr || samples == nullptr) return nullptr;
    const jsize count = env->GetArrayLength(samples);
    std::vector<float> pcm(static_cast<size_t>(count));
    env->GetFloatArrayRegion(samples, 0, count, pcm.data());
    const std::string prompt = toUtf8(env, initialPrompt);
    const std::string grammarSource = toUtf8(env, grammarText);
    const std::string rule = toUtf8(env, startRule);

    // Parsed once per distinct grammar: it only changes when the person's own phrases do.
    static std::mutex grammarLock;
    static std::string cachedSource;
    static grammar_parser::parse_state cachedGrammar;
    std::lock_guard<std::mutex> guard(grammarLock);
    if (grammarSource != cachedSource) {
        cachedGrammar = grammar_parser::parse(grammarSource.c_str());
        cachedSource = grammarSource;
    }
    if (cachedGrammar.rules.empty()) return nullptr;
    const auto start = cachedGrammar.symbol_ids.find(rule);
    if (start == cachedGrammar.symbol_ids.end()) return nullptr;
    auto rules = cachedGrammar.c_rules();

    Decoded decoded;
    GrammarArgs grammar{rules.data(), rules.size(), start->second};
    if (!decode(ctx, pcm, prompt, threads, &grammar, decoded)) return nullptr;
    const float mean = decoded.tokens > 0 ? decoded.logprobSum / static_cast<float>(decoded.tokens) : -100.0f;
    char head[64];
    std::snprintf(head, sizeof(head), "%.4f\t%.4f\t", mean, decoded.tokens > 0 ? decoded.logprobMin : -100.0f);
    return fromUtf8(env, std::string(head) + decoded.text);
}

// fork:live-tv-subtitles - a stretch of a programme's audio (up to 30 s) as words, each with when it was said:
// "<start ms>\t<end ms>\t<word>" per line, times from the start of [samples]. The full 30 s window and whisper's own
// token timestamps, one word per segment; no prompt, no context between calls. Null when decoding failed.
JNIEXPORT jstring JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeTranscribeWords(
    JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint threads, jstring language) {
    whisper_context *ctx = context(handle);
    if (ctx == nullptr || samples == nullptr) return nullptr;
    const jsize count = env->GetArrayLength(samples);
    std::vector<float> pcm(static_cast<size_t>(count));
    env->GetFloatArrayRegion(samples, 0, count, pcm.data());
    std::string lang = toUtf8(env, language);
    if (lang.empty()) lang = "en";

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads > 0 ? threads : 4;
    params.language = lang.c_str();
    params.translate = false;
    params.no_context = true;
    params.single_segment = false;
    params.no_timestamps = false;
    params.token_timestamps = true;
    params.max_len = 1;
    params.split_on_word = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_special = false;
    params.print_timestamps = false;
    params.suppress_blank = true;
    params.suppress_nst = true;
    if (whisper_full(ctx, params, pcm.data(), static_cast<int>(pcm.size())) != 0) return nullptr;

    std::string out;
    const int segments = whisper_full_n_segments(ctx);
    char head[48];
    for (int i = 0; i < segments; ++i) {
        const char *text = whisper_full_get_segment_text(ctx, i);
        if (text == nullptr || *text == '\0') continue;
        // Segment times are in hundredths of a second.
        const long long t0 = static_cast<long long>(whisper_full_get_segment_t0(ctx, i)) * 10;
        const long long t1 = static_cast<long long>(whisper_full_get_segment_t1(ctx, i)) * 10;
        std::snprintf(head, sizeof(head), "%lld\t%lld\t", t0, t1);
        out += head;
        for (const char *c = text; *c != '\0'; ++c) out += (*c == '\n' || *c == '\t') ? ' ' : *c;
        out += '\n';
    }
    return fromUtf8(env, out);
}

// fork:lyric-words - a context that keeps the attention of the heads that follow the sound (dynamic time warping), which is
// what says where a word is. [kind] picks the heads: they differ per model.
JNIEXPORT jlong JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeInitAlign(
    JNIEnv *env, jobject, jstring modelPath, jstring kind) {
    silenceLogs();
    const std::string path = toUtf8(env, modelPath);
    const std::string model = toUtf8(env, kind);
    if (path.empty()) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    params.flash_attn = false;
    params.dtw_token_timestamps = true;
    if (model == "base.en") params.dtw_aheads_preset = WHISPER_AHEADS_BASE_EN;
    else if (model == "small.en") params.dtw_aheads_preset = WHISPER_AHEADS_SMALL_EN;
    else return 0;
    // Taken for each call and given back after it. The most a call needs (small.en, 220 tokens, 30 s) is about 110 MB;
    // ggml ends the process when it runs out.
    params.dtw_mem_size = 256ull * 1024 * 1024;
    return reinterpret_cast<jlong>(whisper_init_from_file_with_params(path.c_str(), params));
}

// fork:lyric-words - the known [words] (one per line) found in [samples] (2 to 30 s). Whisper normally picks each next token
// itself; here the next token is always the next piece of the known words, so nothing can be misheard, and the time warping
// then lines those tokens up with the sound. The odds whisper itself gave each piece tell sung words from wrong ones.
// "<word index>\t<start ms>\t<mean log-probability>" per word placed.
JNIEXPORT jstring JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeAlign(
    JNIEnv *env, jobject, jlong handle, jfloatArray samples, jstring words, jint threads) {
    whisper_context *ctx = context(handle);
    if (ctx == nullptr || samples == nullptr) return nullptr;
    const jsize count = env->GetArrayLength(samples);
    if (count < 2 * WHISPER_SAMPLE_RATE || count > 30 * WHISPER_SAMPLE_RATE) return nullptr;
    std::vector<float> pcm(static_cast<size_t>(count));
    env->GetFloatArrayRegion(samples, 0, count, pcm.data());

    HeldWords held;
    // Room for the start and end markers: whisper writes at most half its text window at once.
    const size_t most = static_cast<size_t>(whisper_n_text_ctx(ctx) / 2 - 8);
    std::istringstream lines(utf8Of(env, words));
    std::string word;
    for (int index = 0; std::getline(lines, word); ++index) {
        const std::string spaced = " " + word;
        std::vector<whisper_token> pieces(spaced.size() + 4);
        const int n = whisper_tokenize(ctx, spaced.c_str(), pieces.data(), static_cast<int>(pieces.size()));
        if (n <= 0) continue;
        if (held.tokens.size() + n > most) break;
        for (int i = 0; i < n; ++i) {
            held.tokens.push_back(pieces[i]);
            held.owner.push_back(index);
        }
    }
    if (held.tokens.empty()) return nullptr;
    held.odds.assign(held.tokens.size(), 0.0f);

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads > 0 ? threads : 4;
    params.language = "en";
    params.no_context = true;
    params.single_segment = true;
    params.no_timestamps = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_special = false;
    params.print_timestamps = false;
    // Never decided to be silence, never tried again at another temperature.
    params.no_speech_thold = 2.0f;
    params.temperature_inc = 0.0f;
    params.logits_filter_callback = holdToWords;
    params.logits_filter_callback_user_data = &held;
    if (whisper_full(ctx, params, pcm.data(), static_cast<int>(pcm.size())) != 0) return nullptr;

    std::string out;
    size_t at = 0;
    int current = -1;
    long long start = -1;
    float sum = 0.0f;
    int parts = 0;
    char line[64];
    const auto finish = [&]() {
        if (current >= 0 && start >= 0 && parts > 0) {
            std::snprintf(line, sizeof(line), "%d\t%lld\t%.3f\n", current, start, sum / static_cast<float>(parts));
            out += line;
        }
    };
    const whisper_token eot = whisper_token_eot(ctx);
    for (int i = 0; i < whisper_full_n_segments(ctx); ++i) {
        for (int j = 0; j < whisper_full_n_tokens(ctx, i) && at < held.tokens.size(); ++j) {
            const whisper_token_data token = whisper_full_get_token_data(ctx, i, j);
            if (token.id >= eot) continue;
            if (held.owner[at] != current) {
                finish();
                current = held.owner[at];
                // Hundredths of a second; below 0 when the warping gave it no place.
                start = token.t_dtw < 0 ? -1 : static_cast<long long>(token.t_dtw) * 10;
                sum = 0.0f;
                parts = 0;
            }
            sum += held.odds[at];
            parts++;
            at++;
        }
    }
    finish();
    return fromUtf8(env, out);
}

JNIEXPORT void JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeFree(JNIEnv *, jobject, jlong handle) {
    if (whisper_context *ctx = context(handle)) whisper_free(ctx);
}

JNIEXPORT jstring JNICALL Java_com_nuvio_app_features_voice_WhisperNative_nativeSystemInfo(JNIEnv *env, jobject) {
    return fromUtf8(env, whisper_print_system_info());
}

}  // extern "C"

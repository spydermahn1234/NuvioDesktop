// FORK (Spyder): Prove It, not in UmbraProjects. See CLAUDE.md and scripts/prove/README.md.
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;

/**
 * Reads nuvio.log and marks the checks of TESTING.md that it proves, by the rules in proofs.txt. One file, only the JDK:
 *
 *   java scripts/prove/Prove.java --repo <checkout> --data <Nuvio's data folder> [--out prove.html] [--push]
 *
 * Without --push nothing is changed: it only says what it would mark. With it, one commit that touches TESTING.md alone goes
 * to origin; the checkout follows only when that worked, so a push that fails leaves everything as it was.
 */
public class Prove {
    static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // ---- The log. ----

    record Line(LocalDateTime at, String text) {}

    /** One run of Nuvio, from the first line it writes to the last. */
    static final class Session {
        final LocalDateTime at;
        final List<Line> lines = new ArrayList<>();
        /** When the commit this Nuvio was built from was made; null when the log or Git does not say. */
        LocalDateTime built;
        Session(LocalDateTime at) { this.at = at; }
    }

    static List<Session> sessions(List<String> raw) {
        List<Session> out = new ArrayList<>();
        Session now = null;
        for (String r : raw) {
            if (r.length() < 24 || r.charAt(4) != '-' || r.charAt(10) != ' ') continue;
            LocalDateTime at;
            try { at = LocalDateTime.parse(r.substring(0, 23), STAMP); } catch (Exception e) { continue; }
            String text = r.substring(24);
            if (now == null || text.startsWith("Nuvio desktop logging started")) out.add(now = new Session(at));
            now.lines.add(new Line(at, text));
        }
        return out;
    }

    // ---- The rules. ----

    enum How { ANY, SAME, THEN, NEXT_START, LATER_DAY }

    /** [count] lines like [what]; HOW says where they are looked for, seen from the step before. */
    record Step(How how, int count, Pattern what) {}

    static final class Rule {
        String check;
        boolean proves = true;
        LocalDateTime since = LocalDateTime.MIN;
        final List<Step> steps = new ArrayList<>();
        /** Settings that must be what they were set to when Nuvio starts again. */
        final List<String> kept = new ArrayList<>();
        Pattern wrong, without;
        String file;
        String says = "";
        int at;
    }

    static List<Rule> rules(List<String> lines) {
        List<Rule> out = new ArrayList<>();
        Rule r = null;
        int n = 0;
        for (String raw : lines) {
            n++;
            String l = raw.strip();
            if (l.isEmpty() || l.startsWith("#")) continue;
            int cut = l.indexOf(' ');
            String word = cut < 0 ? l : l.substring(0, cut), rest = cut < 0 ? "" : l.substring(cut + 1).strip();
            if (word.equals("check")) {
                r = new Rule();
                r.check = rest;
                r.at = n;
                out.add(r);
                continue;
            }
            if (r == null) throw new IllegalArgumentException("line " + n + ": a rule begins with check");
            switch (word) {
                case "since" -> r.since = LocalDateTime.parse(rest, MINUTE);
                case "only" -> { if (!rest.equals("used")) throw new IllegalArgumentException("line " + n + ": only used"); r.proves = false; }
                case "saw" -> r.steps.add(step(How.ANY, rest, n));
                case "same" -> r.steps.add(step(How.SAME, rest, n));
                case "then" -> r.steps.add(step(How.THEN, rest, n));
                case "next-start" -> r.steps.add(step(How.NEXT_START, rest, n));
                case "later-day" -> r.steps.add(step(How.LATER_DAY, rest, n));
                case "without" -> r.without = Pattern.compile(rest);
                case "kept" -> r.kept.add(rest);
                case "wrong" -> r.wrong = Pattern.compile(rest);
                case "file" -> r.file = rest;
                case "says" -> r.says = rest;
                default -> throw new IllegalArgumentException("line " + n + ": what is " + word + "?");
            }
        }
        for (Rule x : out) {
            if (x.steps.isEmpty() && x.kept.isEmpty() && x.file == null) throw new IllegalArgumentException("line " + x.at + ": nothing to look for");
            if (x.since == LocalDateTime.MIN) throw new IllegalArgumentException("line " + x.at + ": since is missing");
        }
        return out;
    }

    static Step step(How how, String rest, int n) {
        Matcher m = Pattern.compile("(\\d+)x (.+)").matcher(rest);
        return m.matches() ? new Step(how, Integer.parseInt(m.group(1)), Pattern.compile(m.group(2))) : new Step(how, 1, Pattern.compile(rest));
    }

    // ---- What the log says about a rule. ----

    enum Verdict { PROVED, BROKEN, USED, NOTHING }

    record Found(Rule rule, Verdict verdict, LocalDateTime at, String why) {}

    /** Where a step ended: which session, and which of its lines. */
    record Place(int session, int line) {}

    static Found look(Rule r, List<Session> all, Path data) throws IOException {
        List<Session> ss = all.stream().filter(s -> !s.at.isBefore(r.since) && (s.built == null || !s.built.isBefore(r.since))).toList();
        Line bad = null;
        Place from = new Place(0, 0);
        if (r.wrong != null) {
            for (int s = 0; s < ss.size(); s++) {
                List<Line> ls = ss.get(s).lines;
                for (int i = 0; i < ls.size(); i++) if (r.wrong.matcher(ls.get(i).text).find()) { bad = ls.get(i); from = new Place(s, i + 1); }
            }
        }
        for (String key : r.kept) {
            Line lost = lost(ss, key);
            if (lost != null && (bad == null || lost.at.isAfter(bad.at))) bad = lost;
        }
        LocalDateTime proof = proof(r, ss, from, data);
        // What was right after the last time it went wrong counts, what was right before it does not.
        if (proof != null && (bad == null || proof.isAfter(bad.at))) return new Found(r, r.proves ? Verdict.PROVED : Verdict.USED, proof, r.says);
        if (bad != null) return new Found(r, r.proves ? Verdict.BROKEN : Verdict.USED, bad.at, bad.text.replaceFirst("^\\w+: \\(Prove\\) wrong ", ""));
        return new Found(r, Verdict.NOTHING, null, "");
    }

    static LocalDateTime proof(Rule r, List<Session> ss, Place from, Path data) throws IOException {
        LocalDateTime at = null;
        if (!r.steps.isEmpty()) {
            at = steps(r, ss, 0, from, null);
            if (at == null) return null;
        }
        for (String key : r.kept) {
            LocalDateTime k = kept(ss, key);
            if (k == null) return null;
            at = later(at, k);
        }
        if (r.file != null) {
            String[] f = r.file.split(" ");
            Path p = data.resolve(f[0]);
            if (!Files.isRegularFile(p) || Files.size(p) < Long.parseLong(f[1])) return null;
            LocalDateTime made = LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), ZoneId.systemDefault());
            if (made.isBefore(r.since)) return null;
            at = later(at, made);
        }
        return at;
    }

    static LocalDateTime later(LocalDateTime a, LocalDateTime b) { return a == null || b.isAfter(a) ? b : a; }

    /** Tries every place where step [n] fits, so that a first try that leads nowhere does not hide a later one. */
    static LocalDateTime steps(Rule r, List<Session> ss, int n, Place from, Line before) {
        if (n == r.steps.size()) return before.at;
        Step st = r.steps.get(n);
        How how = n == 0 ? How.ANY : st.how;
        // The first step may begin at any of its lines; the ones after it take the first that fits.
        int first = how == How.NEXT_START || how == How.LATER_DAY ? from.session + 1 : from.session;
        int last = how == How.SAME ? from.session : how == How.NEXT_START ? Math.min(from.session + 1, ss.size() - 1) : ss.size() - 1;
        for (int s = first; s <= last && s < ss.size(); s++) {
            List<Line> ls = ss.get(s).lines;
            if (how == How.LATER_DAY && !ss.get(s).at.toLocalDate().isAfter(before.at.toLocalDate())) continue;
            int seen = 0;
            for (int i = s == from.session ? from.line : 0; i < ls.size(); i++) {
                if (n > 0 && r.without != null && r.without.matcher(ls.get(i).text).find()) return null;
                if (!st.what.matcher(ls.get(i).text).find()) continue;
                // A step that is counted is counted within one run of Nuvio.
                if (++seen < st.count) continue;
                LocalDateTime end = steps(r, ss, n + 1, new Place(s, i + 1), ls.get(i));
                if (end != null) return end;
                if (n > 0) break;
            }
        }
        return null;
    }

    static final Pattern SET = Pattern.compile("\\(Prove\\) saw set (\\S+) (.+)"), START = Pattern.compile("\\(Prove\\) saw start (\\S+) (.+)");

    /** The last [key] a run was left with, against the first of the next run that says. */
    static List<Line[]> pairs(List<Session> ss, String key) {
        List<Line[]> out = new ArrayList<>();
        Line set = null;
        for (Session s : ss) {
            Line start = null, mine = null;
            for (Line l : s.lines) {
                Matcher a = START.matcher(l.text), b = SET.matcher(l.text);
                if (start == null && a.find() && a.group(1).equals(key)) start = l;
                if (b.find() && b.group(1).equals(key)) mine = l;
            }
            if (start != null && set != null) { out.add(new Line[]{set, start}); set = null; }
            if (mine != null) set = mine;
        }
        return out;
    }

    static boolean same(Line[] p) { Matcher a = SET.matcher(p[0].text), b = START.matcher(p[1].text); return a.find() && b.find() && a.group(2).equals(b.group(2)); }

    static LocalDateTime kept(List<Session> ss, String key) {
        LocalDateTime at = null;
        for (Line[] p : pairs(ss, key)) if (same(p)) at = p[1].at;
        return at;
    }

    static Line lost(List<Session> ss, String key) {
        Line at = null;
        for (Line[] p : pairs(ss, key)) if (!same(p)) at = new Line(p[1].at, "it was set to \"" + value(SET, p[0]) + "\" and started again as \"" + value(START, p[1]) + "\"");
        return at;
    }

    static String value(Pattern p, Line l) { Matcher m = p.matcher(l.text); return m.find() ? m.group(2) : ""; }

    // ---- TESTING.md. ----

    static final String OPEN = "- [ ] ", MUST = "(must) ", BROKEN = "**BROKEN** ";
    static final Pattern ARCHIVED = Pattern.compile("^#\\s+Archived\\b.*", Pattern.CASE_INSENSITIVE);

    record Marked(String text, List<Found> proved, List<Found> broken, List<Found> used, List<String> unknown, int open, int must, int soFar) {}

    static Marked mark(String md, List<Found> found) {
        String[] lines = md.split("\n", -1);
        int end = lines.length;
        for (int i = 0; i < lines.length; i++) if (ARCHIVED.matcher(lines[i]).matches()) { end = i; break; }
        List<Found> proved = new ArrayList<>(), broken = new ArrayList<>(), used = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        for (Found f : found) {
            List<Integer> at = new ArrayList<>();
            boolean known = false;
            for (int i = 0; i < end; i++) {
                if (!lines[i].contains(f.rule.check)) continue;
                known = true;
                // A line that is already BROKEN is a record; its re-check is a line of its own.
                String l = lines[i].stripLeading();
                if (l.startsWith(OPEN) && plain(l).startsWith(f.rule.check)) at.add(i);
            }
            if (at.size() > 1) { unknown.add(f.rule.check + " (" + at.size() + " open checks begin so)"); continue; }
            if (at.isEmpty()) { if (!known) unknown.add(f.rule.check); continue; }
            int i = at.get(0);
            String indent = lines[i].substring(0, lines[i].indexOf(OPEN)), text = lines[i].stripLeading().substring(OPEN.length()).stripTrailing();
            switch (f.verdict) {
                case PROVED -> { lines[i] = indent + "- [x] " + text + " (" + f.at.toLocalDate() + "): proved by the log, " + f.why; proved.add(f); }
                case BROKEN -> { lines[i] = indent + OPEN + BROKEN + text + " (" + f.at.format(MINUTE) + "): the log says " + f.why; broken.add(f); }
                case USED -> used.add(f);
                default -> {}
            }
        }
        int open = 0, must = 0, soFar = 0;
        for (int i = 0; i < end; i++) {
            String l = lines[i].stripLeading();
            if (l.startsWith("- [x] ") && l.contains("): proved by the log, ")) soFar++;
            if (!l.startsWith(OPEN) || l.startsWith(OPEN + BROKEN)) continue;
            open++;
            if (l.startsWith(OPEN + MUST)) must++;
        }
        return new Marked(String.join("\n", lines), proved, broken, used, unknown, open, must, soFar);
    }

    static String plain(String line) { String t = line.substring(OPEN.length()); return t.startsWith(MUST) ? t.substring(MUST.length()) : t; }

    // ---- What went wrong that no check asks about. ----

    record Fault(String name, String why, Pattern what) {}

    static final List<Fault> FAULTS = List.of(
        new Fault("A key was lost", "A key press reached nothing, not even Nuvio's window.", Pattern.compile("\\(KeyRoute\\) .* NOT DELIVERED on ")),
        new Fault("A key did nothing", "No page took the key.", Pattern.compile("\\(KeyRoute\\) .* UNHANDLED on ")),
        new Fault("The keyboard had to be put back", "Nothing was in focus. Nuvio repaired it and sent the key again.", Pattern.compile("went to no one on .*sent again")),
        new Fault("Nuvio crashed in a thread", "An error that nothing caught.", Pattern.compile("^Uncaught exception on thread")),
        new Fault("A video or song failed", "The player gave up on it.", Pattern.compile("playback error")),
        new Fault("A slow start", "The first page took more than 4 seconds.", Pattern.compile("\\(LaunchOverlay\\) up ([4-9]\\d{3}|\\d{5,})ms")),
        new Fault("A result was not as it should be", "Nuvio looked at its own result and it was wrong.", Pattern.compile("\\(Prove\\) wrong ")));

    record Count(Fault fault, int times, LocalDateTime last, String most) {}

    /** What the lines of one fault have in common: the key and the page, or what the player said. */
    static final Pattern KEY = Pattern.compile("\\(KeyRoute\\) (\\S+) .*? on ([^:]+)"), SAID = Pattern.compile("playback error[^:]*: (.+)"), WRONG = Pattern.compile("\\(Prove\\) wrong (.+)");

    static String kind(String text) {
        Matcher k = KEY.matcher(text), p = SAID.matcher(text), w = WRONG.matcher(text);
        if (k.find()) return k.group(1) + " on " + (k.group(2).equals("startup") ? "a page outside Settings" : k.group(2));
        return p.find() ? p.group(1) : w.find() ? w.group(1) : "";
    }

    static List<Count> faults(List<Session> ss, LocalDateTime since) {
        List<Count> out = new ArrayList<>();
        for (Fault f : FAULTS) {
            Pattern what = f.what;
            int n = 0;
            Line last = null;
            Map<String, Integer> kinds = new LinkedHashMap<>();
            for (Session s : ss) for (Line l : s.lines) if (!l.at.isBefore(since) && what.matcher(l.text).find()) { n++; last = l; kinds.merge(kind(l.text), 1, Integer::sum); }
            if (n == 0) continue;
            var most = kinds.entrySet().stream().max(Map.Entry.comparingByValue()).get();
            out.add(new Count(f, n, last.at, most.getKey().isEmpty() ? "" : "Most often: " + most.getKey() + " (" + most.getValue() + " times)."));
        }
        out.sort(Comparator.comparingInt(c -> -c.times));
        return out;
    }

    // ---- The page. ----

    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

    static String page(Marked m, List<Count> faults, LocalDateTime now, int hours, int runs) {
        StringBuilder b = new StringBuilder();
        b.append("<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content='width=device-width'><title>Prove It</title><style>")
            .append("body{margin:0;background:#000;color:#ebedee;font:300 19px/1.5 Inter,'Segoe UI',sans-serif}main{max-width:1100px;margin:0 auto;padding:7vh 5vw}")
            .append("h1{font-weight:200;font-size:44px;margin:0}h1 b{font-weight:900}.n{display:flex;flex-wrap:wrap;gap:0 7vw;margin:5vh 0 3vh}.n div{font-size:21px}")
            .append(".n b{display:block;font-weight:200;font-size:clamp(90px,15vw,190px);line-height:1;letter-spacing:-.05em}.n .p b{font-weight:900}")
            .append("h2{font-weight:900;font-size:30px;margin:6vh 0 1vh;border-top:4px solid #ff5174;padding-top:14px}ul{list-style:none;margin:0;padding:0}")
            .append("li{padding:13px 0;border-bottom:1px solid #333}li b{font-weight:600}li span{display:block;color:#a5a8aa;overflow-wrap:anywhere}</style><main>");
        b.append("<h1><b>Prove It</b> / Nuvio</h1><p>").append(now.format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.UK))).append(". Read from ").append(runs).append(" starts of Nuvio.</p><div class=n>");
        b.append("<div class=p><b>").append(m.soFar).append("</b>proved, ").append(m.proved.size()).append(" of them new</div><div><b>").append(m.broken.size()).append("</b>newly broken</div><div><b>").append(m.open).append("</b>still open, ").append(m.must).append(" of them must</div></div>");
        list(b, "New proofs", "The box is ticked. You do not have to test these.", m.proved);
        list(b, "Broken", "The log shows that these went wrong.", m.broken);
        list(b, "Only your eyes can say", "You used these, and the log shows no fault. Did they look right?", m.used);
        if (!faults.isEmpty()) {
            b.append("<h2>Faults nobody asked about</h2><p>In the last ").append(hours / 24).append(" days.</p><ul>");
            for (Count c : faults) b.append("<li><b>").append(c.fault.name).append(", ").append(c.times == 1 ? "once" : c.times + " times").append("</b><span>").append(c.fault.why).append(" ").append(esc(c.most)).append(" Last on ").append(c.last.format(MINUTE)).append(".</span></li>");
            b.append("</ul>");
        }
        return b.append("</main></html>").toString();
    }

    static void list(StringBuilder b, String head, String line, List<Found> found) {
        if (found.isEmpty()) return;
        b.append("<h2>").append(head).append("</h2><p>").append(line).append("</p><ul>");
        for (Found f : found) b.append("<li><b>").append(esc(f.rule.check)).append("</b><span>").append(esc(f.why)).append(" / ").append(f.at.format(MINUTE)).append("</span></li>");
        b.append("</ul>");
    }

    // ---- Git. ----

    static String git(Path repo, Map<String, String> env, byte[] in, String... args) throws Exception {
        List<String> cmd = new ArrayList<>(List.of("git", "-c", "core.quotepath=false"));
        cmd.addAll(List.of(args));
        ProcessBuilder pb = new ProcessBuilder(cmd).directory(repo.toFile());
        pb.environment().putAll(env);
        // Never stop for a password: without a login there is simply no push.
        pb.environment().put("GIT_TERMINAL_PROMPT", "0");
        pb.environment().put("GCM_INTERACTIVE", "never");
        File err = File.createTempFile("prove", ".txt");
        try {
            pb.redirectError(err);
            Process p = pb.start();
            try (OutputStream o = p.getOutputStream()) { if (in != null) o.write(in); }
            byte[] out = p.getInputStream().readAllBytes();
            if (p.waitFor() != 0) throw new IOException("git " + args[0] + ": " + Files.readString(err.toPath()).strip());
            return new String(out, StandardCharsets.UTF_8);
        } finally { err.delete(); }
    }

    /** One commit on origin's branch with [text] as TESTING.md; the working tree is touched only by the fast-forward at the end. */
    static String push(Path repo, String head, String text, String message) throws Exception {
        Path index = Files.createTempFile("prove", ".index");
        Files.delete(index);
        try {
            Map<String, String> env = Map.of("GIT_INDEX_FILE", index.toString());
            String blob = git(repo, Map.of(), text.getBytes(StandardCharsets.UTF_8), "hash-object", "-w", "--stdin").strip();
            git(repo, env, null, "read-tree", head);
            git(repo, env, null, "update-index", "--cacheinfo", "100644," + blob + ",TESTING.md");
            String tree = git(repo, env, null, "write-tree").strip();
            Map<String, String> who = new HashMap<>();
            for (String w : List.of("AUTHOR", "COMMITTER")) { who.put("GIT_" + w + "_NAME", "Prove It"); who.put("GIT_" + w + "_EMAIL", "noreply@anthropic.com"); }
            String commit = git(repo, who, message.getBytes(StandardCharsets.UTF_8), "commit-tree", tree, "-p", head).strip();
            git(repo, Map.of(), null, "push", "origin", commit + ":refs/heads/Spyder");
            // It is on GitHub now. If this checkout cannot follow, the next pull brings it.
            try { git(repo, Map.of(), null, "fetch", "origin", "Spyder"); git(repo, Map.of(), null, "merge", "--ff-only", commit); } catch (IOException e) { System.out.println("The next pull brings it to this PC."); }
            return commit.substring(0, 8);
        } finally { Files.deleteIfExists(index); }
    }

    static void builds(Path repo, List<Session> ss) {
        Pattern build = Pattern.compile("\\(Prove\\) saw build ([0-9a-f]{7,40})\\b");
        Map<String, LocalDateTime> known = new HashMap<>();
        for (Session s : ss) for (Line l : s.lines) {
            Matcher m = build.matcher(l.text);
            if (!m.find()) continue;
            s.built = known.computeIfAbsent(m.group(1), c -> {
                try { return LocalDateTime.ofInstant(Instant.ofEpochSecond(Long.parseLong(git(repo, Map.of(), null, "show", "-s", "--format=%ct", c).strip())), ZoneId.systemDefault()); }
                catch (Exception e) { return null; }
            });
            break;
        }
    }

    static List<Found> all(List<Rule> rules, List<Session> ss, Path data) throws IOException {
        List<Found> out = new ArrayList<>();
        for (Rule r : rules) out.add(look(r, ss, data));
        return out;
    }

    static List<String> read(Path logs) throws IOException {
        List<String> out = new ArrayList<>();
        for (int n = 4; n >= 0; n--) {
            Path p = logs.resolve(n == 0 ? "nuvio.log" : "nuvio.log." + n);
            if (Files.isRegularFile(p)) out.addAll(new String(Files.readAllBytes(p), StandardCharsets.UTF_8).lines().toList());
        }
        return out;
    }

    /** `java Prove.java --self-test`: the rules' words on a log made up for it. */
    static void selfTest() throws Exception {
        String t = "2026-12-27 1%d:00:0%d.000 ", go = "Nuvio desktop logging started", p = "Info: (Prove) ";
        List<String> log = new ArrayList<>();
        int[] h = {0}, n = {0};
        java.util.function.Consumer<String> say = l -> { if (l.equals(go)) { h[0]++; n[0] = 0; } log.add(String.format(t, h[0], n[0]++) + l); };
        for (String l : List.of(go, p + "saw start view List", p + "saw a one", p + "saw a two", p + "saw set view Grid", go, p + "saw start view Grid", p + "saw a three", p + "saw b", p + "wrong c twice", go, p + "saw c", p + "saw set view List", go, p + "saw start view Strip")) say.accept(l);
        List<Session> ss = sessions(log);
        String[][] is = {
            {"saw 2x saw a", "PROVED"}, {"saw 3x saw a", "NOTHING"}, {"saw saw a two\nsame saw b", "NOTHING"}, {"saw saw a\nsame saw b", "PROVED"}, {"saw saw a two\nthen saw b", "PROVED"},
            {"saw saw a two\nnext-start saw b", "PROVED"}, {"saw saw a two\nnext-start saw c", "NOTHING"}, {"saw saw a two\nthen saw c\nwithout saw b", "NOTHING"}, {"saw saw a\nlater-day saw c", "NOTHING"},
            {"saw saw c\nwrong wrong c", "PROVED"}, {"saw saw b\nwrong wrong c", "BROKEN"}, {"saw saw b\nonly used", "USED"}, {"kept view", "BROKEN"}};
        for (String[] x : is) {
            Rule r = rules(List.of(("check It works\nsince 2026-12-27 10:00\nsays so\n" + x[0]).split("\n"))).get(0);
            Verdict v = look(r, ss, Path.of(".")).verdict;
            if (!v.name().equals(x[1])) throw new AssertionError(x[0] + " is " + v + ", not " + x[1]);
        }
        Rule r = rules(List.of("check It works", "since 2026-12-27 10:00", "saw saw b", "says so")).get(0);
        String md = "# T\n## A\n- [ ] (must) It works at once\n- [ ] **BROKEN** It works (x): no\n# Archived\n- [ ] It works too\n";
        Marked m = mark(md, List.of(look(r, ss, Path.of("."))));
        if (!m.text.equals("# T\n## A\n- [x] (must) It works at once (2026-12-27): proved by the log, so\n- [ ] **BROKEN** It works (x): no\n# Archived\n- [ ] It works too\n") || m.open != 0) throw new AssertionError(m.text);
        System.out.println("Prove It: all right.");
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--self-test")) { selfTest(); return; }
        Map<String, String> a = new HashMap<>();
        for (int i = 0; i < args.length; i++) a.put(args[i], i + 1 < args.length && !args[i + 1].startsWith("--") ? args[++i] : "");
        Path repo = Path.of(a.getOrDefault("--repo", ".")).toAbsolutePath().normalize(), data = Path.of(Objects.requireNonNull(a.get("--data"), "--data is missing"));
        List<Session> ss = sessions(read(data.resolve("logs")));
        builds(repo, ss);
        String head = git(repo, Map.of(), null, "rev-parse", "HEAD").strip();
        // Git's own copy: the one on disk has Windows line endings, and may be half edited.
        String md = git(repo, Map.of(), null, "show", "HEAD:TESTING.md");
        List<Found> found = all(rules(Files.readAllLines(repo.resolve("scripts/prove/proofs.txt"))), ss, data);
        Marked m = mark(md, found);
        LocalDateTime now = LocalDateTime.now();
        int hours = 72;
        for (Found f : m.proved) System.out.println("PROVED  " + f.rule.check + "\n        " + f.why + " (" + f.at.format(MINUTE) + ")");
        for (Found f : m.broken) System.out.println("BROKEN  " + f.rule.check + "\n        " + f.why + " (" + f.at.format(MINUTE) + ")");
        for (Found f : m.used) System.out.println("USED    " + f.rule.check);
        for (String u : m.unknown) System.out.println("NO SUCH CHECK in TESTING.md: " + u);
        System.out.println(m.proved.size() + " proved, " + m.broken.size() + " broken, " + m.used.size() + " for your eyes, " + m.open + " still open.");
        if (a.containsKey("--out")) Files.writeString(Path.of(a.get("--out")), page(m, faults(ss, now.minusHours(hours)), now, hours, ss.size()));
        int marked = m.proved.size() + m.broken.size();
        if (!a.containsKey("--push") || marked == 0) return;
        String origin = git(repo, Map.of(), null, "rev-parse", "origin/Spyder").strip();
        if (!origin.equals(head)) { System.out.println("Not saved: this checkout is not the same as Spyder on GitHub. It is tried again next time."); return; }
        try {
            String c = push(repo, head, m.text, "TESTING: " + m.proved.size() + " proved" + (m.broken.isEmpty() ? "" : " and " + m.broken.size() + " broken") + " by the log\n\nWritten by scripts/prove (Prove It), not by hand.\n");
            System.out.println("Saved in TESTING.md on Spyder, commit " + c + ".");
        } catch (Exception e) {
            System.out.println("Not saved, nothing was changed; it is tried again next time. " + e.getMessage());
        }
    }
}

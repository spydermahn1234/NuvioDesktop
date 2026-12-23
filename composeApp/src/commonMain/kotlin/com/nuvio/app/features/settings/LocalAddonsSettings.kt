package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.addons.AddAddonResult
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.localaddons.LocalAddonHost
import com.nuvio.app.features.localaddons.LocalAddonServer
import com.nuvio.app.features.localaddons.LocalAddonSettingsRepository
import com.nuvio.app.features.localaddons.LocalAddonStatus
import com.nuvio.app.features.localaddons.localAddonBaseUrl
import com.nuvio.app.features.localaddons.localAddonConfigureUrl
import kotlinx.coroutines.launch

/**
 * fork:local-addons - Settings > Addons > "AIOStreams and AIOMetadata on this PC": the switch,
 * each server's state with a button to its configure page and a field that
 * installs the address a configure page hands out. Off by default.
 */
internal fun LazyListScope.localAddonsSettingsContent(isTablet: Boolean) {
    item(key = "local-addons") { LocalAddonsSection(isTablet) }
}

@Composable
private fun LocalAddonsSection(isTablet: Boolean) {
    LaunchedEffect(Unit) { LocalAddonSettingsRepository.ensureLoaded() }
    val settings by LocalAddonSettingsRepository.state.collectAsStateWithLifecycle()
    val statuses by LocalAddonHost.statuses.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val bundleFound = remember { LocalAddonHost.bundleFound }

    SettingsSection(title = "AIOStreams and AIOMetadata on this PC", isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet) {
            SettingsSwitchRow(
                title = "Run them inside Nuvio",
                description = if (bundleFound) {
                    "Starts AIOStreams and AIOMetadata in the background whenever Nuvio is open, on this PC only " +
                        "(nothing is reachable from other devices). They use about 1.3 GB of memory together."
                } else {
                    "This build does not include the servers. The Windows Nightly does; a PC build gets them " +
                        "by running scripts/local-addons/build-bundle.sh."
                },
                checked = settings.enabled,
                enabled = bundleFound || settings.enabled,
                isTablet = isTablet,
                onCheckedChange = { on ->
                    LocalAddonSettingsRepository.setEnabled(on)
                    LocalAddonHost.apply()
                },
            )
            if (settings.enabled && bundleFound) {
                listOf(LocalAddonServer.AioStreams, LocalAddonServer.AioMetadata, LocalAddonServer.Redis).forEach { server ->
                    SettingsGroupDivider(isTablet = isTablet)
                    val status = statuses[server] ?: LocalAddonStatus.Off
                    val configure = localAddonConfigureUrl(server, settings)
                    SettingsActionRow(
                        title = server.label,
                        description = statusText(server, status, settings.portOf(server)),
                        isTablet = isTablet,
                    ) {
                        if (configure != null) {
                            SettingsGlassButton(
                                text = "Open configure page",
                                enabled = status is LocalAddonStatus.Running,
                                onClick = { runCatching { uriHandler.openUri(configure) } },
                            )
                        }
                    }
                }
            }
        }

        if (settings.enabled && bundleFound) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = "Keys for the servers",
                    description = "TMDB, TheTVDB, Fanart.tv, MDBList, Gemini and RPDB come from the Keys page.",
                    isTablet = isTablet,
                    onClick = LocalOpenKeysPage.current ?: {},
                )
            }
            InstallGroup(isTablet, scope)
            LocalAddonHost.logFolder?.let { folder ->
                SettingsSectionNote(
                    text = "Debrid services, catalogues and sorting are set on each configure page, which then " +
                        "gives you an addon address to install below. Logs: $folder",
                    isTablet = isTablet,
                )
            }
        }
    }
}

@Composable
private fun InstallGroup(isTablet: Boolean, scope: kotlinx.coroutines.CoroutineScope) {
    var address by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    SettingsGroup(isTablet = isTablet) {
        SettingsTextRow(
            title = "Install an addon address",
            description = result ?: "Paste the manifest address a configure page gave you " +
                "(it starts with http://127.0.0.1).",
            value = address,
            placeholder = localAddonBaseUrl(LocalAddonServer.AioStreams.defaultPort) + "/stremio/…/manifest.json",
            isTablet = isTablet,
            onValueChange = { address = it; result = null },
        )
        SettingsGroupDivider(isTablet = isTablet)
        SettingsActionRow(title = "Add to Nuvio", description = null, isTablet = isTablet) {
            SettingsGlassButton(
                text = "Install",
                enabled = address.isNotBlank() && !busy,
                loading = busy,
                onClick = {
                    busy = true
                    scope.launch {
                        result = when (val added = AddonRepository.addAddon(address.trim())) {
                            is AddAddonResult.Success -> "Installed ${added.manifest.name}.".also { address = "" }
                            is AddAddonResult.Error -> added.message
                            // fork:local-addons - upstream's tracking addons (Nov 21 merge) ask before installing;
                            // that dialog lives on the Addons page, so send it there rather than install unasked.
                            is AddAddonResult.TrackingConsentRequired ->
                                "${added.manifest.name} is a tracking addon: install it from Settings > Addons, which asks first."
                        }
                        busy = false
                    }
                },
            )
        }
    }
}

private fun statusText(server: LocalAddonServer, status: LocalAddonStatus, port: Int): String = when (status) {
    LocalAddonStatus.Off -> "Stopped"
    LocalAddonStatus.NotInBuild -> "Not in this build"
    LocalAddonStatus.Starting -> if (server == LocalAddonServer.AioMetadata) {
        "Starting on port $port (it fills its caches first, which can take a minute)"
    } else {
        "Starting on port $port"
    }
    is LocalAddonStatus.Running -> "Running at ${status.baseUrl}"
    is LocalAddonStatus.Restarting -> "Stopped unexpectedly, restarting in ${status.inSeconds} s" +
        status.reason.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()
    is LocalAddonStatus.Failed -> "Could not keep it running. Last log lines:\n${status.reason}"
}

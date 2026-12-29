// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import pl.homebox.client.R
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import pl.homebox.client.data.local.SettingsRepository
import javax.inject.Inject
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.remote.LocalServerCheck
import pl.homebox.client.data.remote.ServerUrls
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pl.homebox.client.util.str

/**
 * Android 17 (API 37): aplikacja potrzebuje zgody „Dostęp do sieci lokalnej”
 * (`ACCESS_LOCAL_NETWORK`), żeby łączyć się z adresami w sieci domowej (np. 192.168.1.10).
 * Bez niej połączenie z adresem lokalnym kończy się błędem, a aplikacja przechodzi
 * na adres zapasowy (publiczny) – „serwer nie odpowiada” dla adresu lokalnego.
 */
object LocalNetworkAccess {
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    /** Uprawnienie istnieje od Androida 17 (API 37). */
    val isRequired: Boolean get() = Build.VERSION.SDK_INT >= 37

    fun isGranted(context: Context): Boolean =
        !isRequired || ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED
}

/** Prośba o dostęp do sieci lokalnej, gdy jest potrzebny. */
@Stable
class LocalNetworkRequester internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val launch: () -> Unit,
) {
    /** Zgoda jest (albo niepotrzebna na tej wersji Androida). */
    var granted by mutableStateOf(LocalNetworkAccess.isGranted(context))
        internal set

    internal var pending: (() -> Unit)? = null
    internal var asked = false
    private var checking: Job? = null
    internal var resumeCount by mutableIntStateOf(0)
        private set

    /**
     * Wykonuje [action]; jeśli adresy są lokalne, a zgody brak – najpierw pyta o nią.
     * Akcja wykona się niezależnie od odpowiedzi (przy odmowie adres lokalny po prostu nie zadziała).
     */
    fun run(urls: Collection<String?>, action: () -> Unit) {
        if (granted) {
            action()
            return
        }
        if (pending != null) return
        val hosts = LocalServerCheck.hosts(urls)
        checking?.cancel()
        checking = scope.launch {
            if (LocalServerCheck.usesLocal(hosts)) request(action) else action()
        }
    }

    internal fun request(action: () -> Unit) {
        if (granted) return action()
        if (pending != null) return
        pending = action
        launch()
    }

    /** Przycisk „Zezwól”: okno systemowe, a po trwałej odmowie – ustawienia aplikacji. */
    fun requestOrOpenSettings() {
        if (pending != null || checking?.isActive == true) return
        val activity = context.findActivity()
        val canAsk = !asked || (activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, LocalNetworkAccess.PERMISSION))
        if (canAsk) {
            launch()
        } else {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    internal fun refresh() {
        granted = LocalNetworkAccess.isGranted(context)
        resumeCount++
    }
}

@Composable
fun rememberLocalNetworkRequester(): LocalNetworkRequester {
    val context = LocalContext.current
    var holder: LocalNetworkRequester? = null
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        holder?.let { r ->
            r.granted = ok || LocalNetworkAccess.isGranted(context)
            r.asked = true
            r.pending?.invoke()
            r.pending = null
        }
    }
    val scope = rememberCoroutineScope()
    val requester = remember { LocalNetworkRequester(context, scope) { launcher.launch(LocalNetworkAccess.PERMISSION) } }
    holder = requester
    // Zgodę można dać też w ustawieniach systemu – sprawdzamy po powrocie do aplikacji.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { requester.refresh() }
    return requester
}

/** Ostrzeżenie „brak dostępu do sieci lokalnej” z przyciskiem „Zezwól” (tylko gdy dotyczy). */
@Composable
fun LocalNetworkWarning(requester: LocalNetworkRequester, urls: Collection<String?>, modifier: Modifier = Modifier) {
    if (requester.granted) return
    val hosts = remember(urls) { LocalServerCheck.hosts(urls) }
    var local by remember(hosts) { mutableStateOf(hosts.any(ServerUrls::looksLocal)) }
    LaunchedEffect(hosts, requester.resumeCount) {
        if (!hosts.any(ServerUrls::looksLocal)) {
            delay(800)
            local = LocalServerCheck.usesLocal(hosts)
        }
    }
    if (!local) return
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WifiOff, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(str(R.string.local_network_missing), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = requester::requestOrOpenSettings) { Text(str(R.string.local_network_allow)) }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Zapisane adresy serwera – do pytania o dostęp do sieci lokalnej przy starcie aplikacji. */
@HiltViewModel
class LocalNetworkViewModel @Inject constructor(
    settings: SettingsRepository,
    private val network: NetworkStatus,
) : ViewModel() {
    fun retryIfOffline() {
        if (!network.isOnline) viewModelScope.launch { network.probe() }
    }

    val online = network.online
    val serverUrls: StateFlow<List<String?>?> = settings.serverConfig
        .map { listOf(it.primaryUrl, it.secondaryUrl) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

/**
 * Raz po starcie: jeśli adres serwera jest lokalny, a Android 17+ nie ma zgody na sieć lokalną,
 * pokaż systemowe okno z prośbą (np. zaraz po aktualizacji aplikacji).
 */
@Composable
fun AskLocalNetworkOnStart(vm: LocalNetworkViewModel = hiltViewModel()) {
    if (!LocalNetworkAccess.isRequired) return
    val requester = rememberLocalNetworkRequester()
    val urls by vm.serverUrls.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf(false) }
    val online by vm.online.collectAsStateWithLifecycle()
    LaunchedEffect(urls, requester.resumeCount, online) {
        val list = urls ?: return@LaunchedEffect
        if (asked || requester.granted) return@LaunchedEffect
        if (LocalServerCheck.usesLocal(LocalServerCheck.hosts(list))) {
            asked = true
            requester.request { if (requester.granted) vm.retryIfOffline() }
        }
    }
}

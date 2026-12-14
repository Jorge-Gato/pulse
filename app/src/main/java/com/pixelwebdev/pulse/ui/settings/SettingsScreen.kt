package com.pixelwebdev.pulse.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pixelwebdev.pulse.AppGraph
import com.pixelwebdev.pulse.data.settings.SettingsStore
import com.pixelwebdev.pulse.domain.DriveUpload
import com.pixelwebdev.pulse.domain.HeartRateZone
import com.pixelwebdev.pulse.domain.LogDestination
import com.pixelwebdev.pulse.domain.LogExport
import com.pixelwebdev.pulse.domain.ZoneMath
import com.pixelwebdev.pulse.ui.history.shareCsv
import com.pixelwebdev.pulse.ui.theme.OrbitronFont
import com.pixelwebdev.pulse.ui.theme.RajdhaniFont
import com.pixelwebdev.pulse.ui.theme.PulsePalette
import com.pixelwebdev.pulse.ui.theme.color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class SettingsUi(
    val age: Int = ZoneMath.DEFAULT_AGE,
    val maxHr: Int = ZoneMath.maxHeartRate(ZoneMath.DEFAULT_AGE),
    val bounds: ZoneMath.Bounds = ZoneMath.bounds(ZoneMath.maxHeartRate(ZoneMath.DEFAULT_AGE)),
    val autoReconnect: Boolean = true,
    val reduceMotion: Boolean = false,
    val allDay: Boolean = true,
    val keepDays: Int = 0,
    val logDestination: LogDestination = LogDestination.APP,
    val folderLabel: String? = null,
    val folderNotice: Boolean = false,
    val autoExport: Boolean = false,
    val nasEnabled: Boolean = false,
    val nasHost: String = "",
    val nasShare: String = "",
    val nasFolder: String = "",
    val nasHomeSsid: String = "",
    val nasLastSyncMs: Long = 0L,
    val nasLastStatus: String = "",
    val driveEnabled: Boolean = true,
    val driveLastSyncMs: Long = 0L,
    val driveLastStatus: String = "",
    val deviceName: String? = null,
    val deviceAddress: String? = null,
)

class SettingsViewModel(private val graph: AppGraph) : ViewModel() {
    var nasHost by mutableStateOf("")
        private set
    var nasShare by mutableStateOf("")
        private set
    var nasFolder by mutableStateOf("")
        private set
    var nasUsername by mutableStateOf("")
        private set
    var nasPassword by mutableStateOf("")
        private set
    var nasDomain by mutableStateOf("")
        private set
    var nasTestResult by mutableStateOf("")
        private set
    var nasTesting by mutableStateOf(false)
        private set
    var passwordSaved by mutableStateOf(false)
        private set
    var homeWifiMessage by mutableStateOf("")
        private set
    var driveUrl by mutableStateOf("")
        private set
    var driveFolder by mutableStateOf(DriveUpload.DEFAULT_FOLDER)
        private set
    var driveToken by mutableStateOf("")
        private set
    var driveTokenSaved by mutableStateOf(false)
        private set
    var driveTestResult by mutableStateOf("")
        private set
    var driveTesting by mutableStateOf(false)
        private set
    private var nasHostEdited = false
    private var nasShareEdited = false
    private var nasFolderEdited = false
    private var driveUrlEdited = false
    private var driveFolderEdited = false

    val ui: StateFlow<SettingsUi> = graph.settings.settings
        .map { settings ->
            val max = ZoneMath.maxHeartRate(settings.age)
            SettingsUi(
                age = settings.age,
                maxHr = max,
                bounds = ZoneMath.bounds(max),
                autoReconnect = settings.autoReconnect,
                reduceMotion = settings.reduceMotion,
                allDay = settings.allDay,
                keepDays = settings.keepDays,
                logDestination = settings.logDestination,
                folderLabel = settings.treeLabel,
                folderNotice = settings.folderNotice,
                autoExport = settings.autoExport,
                nasEnabled = settings.nasEnabled,
                nasHost = settings.nasHost,
                nasShare = settings.nasShare,
                nasFolder = settings.nasFolder,
                nasHomeSsid = settings.nasHomeSsid,
                nasLastSyncMs = settings.nasLastSyncMs,
                nasLastStatus = settings.nasLastStatus,
                driveEnabled = settings.driveEnabled,
                driveLastSyncMs = settings.driveLastSyncMs,
                driveLastStatus = settings.driveLastStatus,
                deviceName = settings.lastName,
                deviceAddress = settings.lastAddress,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUi())

    fun setAge(age: Int) {
        viewModelScope.launch { graph.settings.setAge(age) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { graph.settings.setAutoReconnect(enabled) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { graph.settings.setReduceMotion(enabled) }
    }

    fun setAllDay(enabled: Boolean) {
        viewModelScope.launch { graph.settings.setAllDay(enabled) }
    }

    fun setKeepDays(days: Int) {
        viewModelScope.launch { graph.settings.setKeepDays(days) }
    }

    init {
        viewModelScope.launch {
            reconcileFolder()
            val prefs = graph.settings.current()
            if (!nasHostEdited) nasHost = prefs.nasHost
            if (!nasShareEdited) nasShare = prefs.nasShare
            if (!nasFolderEdited) nasFolder = prefs.nasFolder
            if (!driveUrlEdited) driveUrl = prefs.driveUrl
            if (!driveFolderEdited) driveFolder = prefs.driveFolder
        }
        runCatching {
            val (username, domain) = graph.nasCredentials.readIdentity()
            nasUsername = username
            nasDomain = domain
            passwordSaved = graph.nasCredentials.hasPassword()
            driveTokenSaved = graph.driveTokens.hasToken()
        }
    }

    fun useAppStorage() {
        viewModelScope.launch { graph.settings.useAppStorage() }
    }

    fun selectPhoneFolder(openPicker: () -> Unit) {
        viewModelScope.launch {
            val prefs = graph.settings.current()
            val uri = prefs.treeUri?.let(Uri::parse)
            if (uri != null && graph.logFiles.hasWritePermission(uri)) {
                graph.settings.useSavedFolder()
            } else {
                openPicker()
            }
        }
    }

    fun persistFolder(context: android.content.Context, uri: Uri, flags: Int) {
        val granted = flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val take = if (granted != 0) {
            granted
        } else {
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        }
        try {
            context.contentResolver.takePersistableUriPermission(uri, take)
        } catch (_: SecurityException) {
            return
        }
        val label = runCatching { LogExport.folderLabel(DocumentsContract.getTreeDocumentId(uri)) }
            .getOrDefault("Selected folder")
        viewModelScope.launch { graph.settings.setFolder(uri.toString(), label) }
    }

    fun setAutoExport(enabled: Boolean) {
        viewModelScope.launch {
            graph.settings.setAutoExport(enabled)
            if (enabled) graph.exportScheduler.ensureScheduled() else graph.exportScheduler.cancel()
            graph.nasScheduler.ensureScheduled()
        }
    }

    fun setNasEnabled(enabled: Boolean) {
        viewModelScope.launch {
            graph.settings.setNasEnabled(enabled)
            graph.nasScheduler.ensureScheduled()
        }
    }

    fun changeNasHost(value: String) {
        nasHostEdited = true
        nasHost = value
        viewModelScope.launch { graph.settings.setNasHost(value) }
    }

    fun changeNasShare(value: String) {
        nasShareEdited = true
        nasShare = value
        viewModelScope.launch { graph.settings.setNasShare(value) }
    }

    fun changeNasFolder(value: String) {
        nasFolderEdited = true
        nasFolder = value
        viewModelScope.launch { graph.settings.setNasFolder(value) }
    }

    fun changeNasUsername(value: String) {
        nasUsername = value
        graph.nasCredentials.write(username = value)
    }

    fun changeNasPassword(value: String) {
        nasPassword = value
    }

    fun commitNasPassword() {
        val draft = nasPassword
        nasPassword = ""
        if (draft.isEmpty()) return
        graph.nasCredentials.write(password = draft)
        passwordSaved = true
    }

    fun forgetNasPassword() {
        nasPassword = ""
        graph.nasCredentials.clearPassword()
        passwordSaved = false
    }

    fun setDriveEnabled(enabled: Boolean) {
        viewModelScope.launch {
            graph.settings.setDriveEnabled(enabled)
            graph.driveScheduler.ensureScheduled()
        }
    }

    fun changeDriveUrl(value: String) {
        driveUrlEdited = true
        driveUrl = value
        viewModelScope.launch {
            graph.settings.setDriveUrl(value)
            graph.driveScheduler.ensureScheduled()
        }
    }

    fun changeDriveFolder(value: String) {
        driveFolderEdited = true
        driveFolder = value
        viewModelScope.launch { graph.settings.setDriveFolder(value) }
    }

    fun changeDriveToken(value: String) {
        driveToken = value
    }

    fun commitDriveToken() {
        val draft = driveToken
        driveToken = ""
        if (draft.isEmpty()) return
        graph.driveTokens.write(draft)
        driveTokenSaved = true
        viewModelScope.launch { graph.driveScheduler.ensureScheduled() }
    }

    fun forgetDriveToken() {
        driveToken = ""
        graph.driveTokens.clear()
        driveTokenSaved = false
        viewModelScope.launch { graph.driveScheduler.ensureScheduled() }
    }

    fun testDrive() {
        if (driveTesting) return
        viewModelScope.launch {
            driveTesting = true
            driveTestResult = ""
            driveTestResult = withContext(Dispatchers.IO) { graph.driveSync.test() }
            driveTesting = false
        }
    }

    fun rememberHomeWifi() {
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) { graph.homeWifi.capture() }
            val cidr = snapshot?.let {
                com.pixelwebdev.pulse.domain.HomeNetwork.networkCidr(it.ipv4, it.prefixLength)
            }
            if (snapshot == null || cidr == null) {
                homeWifiMessage = "Could not read this Wi-Fi. Allow location and stay connected."
                return@launch
            }
            graph.settings.setHomeWifi(snapshot.ssid, snapshot.bssid, cidr)
            homeWifiMessage = "Home Wi-Fi saved"
        }
    }

    fun homeWifiDenied() {
        homeWifiMessage = "Location permission is required to read the Wi-Fi name."
    }

    fun changeNasDomain(value: String) {
        nasDomain = value
        graph.nasCredentials.write(domain = value)
    }

    fun testNas() {
        if (nasTesting) return
        viewModelScope.launch {
            nasTesting = true
            nasTestResult = ""
            nasTestResult = withContext(Dispatchers.IO) { graph.nasSync.test() }
            nasTesting = false
        }
    }

    fun exportNow(onShare: (Uri) -> Unit) {
        viewModelScope.launch {
            graph.dailyLogger.flush()
            onShare(graph.dailyExport.exportToday())
        }
    }

    private suspend fun reconcileFolder() {
        val prefs = graph.settings.current()
        if (prefs.logDestination != LogDestination.FOLDER) return
        val uri = prefs.treeUri?.let(Uri::parse)
        if (uri == null || !graph.logFiles.hasWritePermission(uri)) {
            graph.settings.fallBackToAppStorage()
        }
    }

    fun forget() {
        graph.monitor.disconnect()
    }

    companion object {
        fun factory(graph: AppGraph): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(graph) as T
            }
    }
}

@Composable
fun SettingsRoute(graph: AppGraph, onOpenStatus: () -> Unit) {
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(graph))
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        viewModel.persistFolder(context, uri, result.data?.flags ?: 0)
    }
    val wifiPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.all { it }) viewModel.rememberHomeWifi() else viewModel.homeWifiDenied()
    }
    val openPicker = {
        picker.launch(
            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
                )
            },
        )
    }
    SettingsScreen(
        state = state,
        onAge = viewModel::setAge,
        onAutoReconnect = viewModel::setAutoReconnect,
        onReduceMotion = viewModel::setReduceMotion,
        onAllDay = viewModel::setAllDay,
        onKeepDays = viewModel::setKeepDays,
        onAppStorage = viewModel::useAppStorage,
        onPhoneFolder = { viewModel.selectPhoneFolder(openPicker) },
        onChangeFolder = openPicker,
        onAutoExport = viewModel::setAutoExport,
        onExportNow = { viewModel.exportNow { uri -> shareCsv(context, uri, "Export daily log") } },
        onOpenStatus = onOpenStatus,
        driveSection = {
            DriveSettingsSection(
                enabled = state.driveEnabled,
                url = viewModel.driveUrl,
                folder = viewModel.driveFolder,
                token = viewModel.driveToken,
                tokenSaved = viewModel.driveTokenSaved,
                lastSyncMs = state.driveLastSyncMs,
                lastStatus = state.driveLastStatus,
                testResult = viewModel.driveTestResult,
                testing = viewModel.driveTesting,
                onEnabled = viewModel::setDriveEnabled,
                onUrl = viewModel::changeDriveUrl,
                onFolder = viewModel::changeDriveFolder,
                onToken = viewModel::changeDriveToken,
                onTokenCommit = viewModel::commitDriveToken,
                onForgetToken = viewModel::forgetDriveToken,
                onTest = viewModel::testDrive,
            )
        },
        nasSection = {
            NasSettingsSection(
                enabled = state.nasEnabled,
                host = viewModel.nasHost,
                share = viewModel.nasShare,
                folder = viewModel.nasFolder,
                username = viewModel.nasUsername,
                password = viewModel.nasPassword,
                passwordSaved = viewModel.passwordSaved,
                domain = viewModel.nasDomain,
                homeSsid = state.nasHomeSsid,
                homeMessage = viewModel.homeWifiMessage,
                lastSyncMs = state.nasLastSyncMs,
                lastStatus = state.nasLastStatus,
                testResult = viewModel.nasTestResult,
                testing = viewModel.nasTesting,
                onEnabled = viewModel::setNasEnabled,
                onHost = viewModel::changeNasHost,
                onShare = viewModel::changeNasShare,
                onFolder = viewModel::changeNasFolder,
                onUsername = viewModel::changeNasUsername,
                onPassword = viewModel::changeNasPassword,
                onPasswordCommit = viewModel::commitNasPassword,
                onDomain = viewModel::changeNasDomain,
                onForgetPassword = viewModel::forgetNasPassword,
                onUseHomeWifi = {
                    val needed = buildList {
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
                    }
                    wifiPermission.launch(needed.toTypedArray())
                },
                onTest = viewModel::testNas,
            )
        },
        onForget = viewModel::forget,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUi,
    onAge: (Int) -> Unit,
    onAutoReconnect: (Boolean) -> Unit,
    onReduceMotion: (Boolean) -> Unit,
    onAllDay: (Boolean) -> Unit,
    onKeepDays: (Int) -> Unit,
    onAppStorage: () -> Unit,
    onPhoneFolder: () -> Unit,
    onChangeFolder: () -> Unit,
    onAutoExport: (Boolean) -> Unit,
    onExportNow: () -> Unit,
    onOpenStatus: () -> Unit,
    driveSection: @Composable () -> Unit,
    nasSection: @Composable () -> Unit,
    onForget: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text("SETTINGS", color = PulsePalette.cyan, fontFamily = RajdhaniFont, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, letterSpacing = 3.sp, fontSize = 12.sp)
        Text("Your monitor", color = PulsePalette.text, fontFamily = RajdhaniFont, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 28.sp)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onOpenStatus,
            colors = ButtonDefaults.buttonColors(
                containerColor = PulsePalette.surfaceHigh,
                contentColor = PulsePalette.neonCyan,
            ),
        ) { Text("Strap & sync status") }
        Spacer(Modifier.height(18.dp))
        Text("Age  ${state.age}", color = PulsePalette.text, fontFamily = OrbitronFont, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, fontSize = 18.sp)
        Text("MAX HR ${state.maxHr}  ·  220 − AGE", color = PulsePalette.muted, fontSize = 13.sp)
        Slider(
            value = state.age.toFloat(),
            onValueChange = { onAge(it.roundToInt()) },
            valueRange = SettingsStore.MIN_AGE.toFloat()..SettingsStore.MAX_AGE.toFloat(),
        )
        Spacer(Modifier.height(8.dp))
        Text("Zones", color = PulsePalette.text, fontSize = 16.sp)
        ZoneLine(HeartRateZone.REST, "under ${state.bounds.fatBurnStarts}")
        ZoneLine(HeartRateZone.FAT_BURN, "${state.bounds.fatBurnStarts}–${state.bounds.cardioStarts - 1}")
        ZoneLine(HeartRateZone.CARDIO, "${state.bounds.cardioStarts}–${state.bounds.peakStarts - 1}")
        ZoneLine(HeartRateZone.PEAK, "${state.bounds.peakStarts}+")
        Spacer(Modifier.height(16.dp))
        ToggleRow(
            title = "Record all day while connected",
            body = "Save every reading while the strap is connected, even when a workout is not running. A low-priority notification keeps the link alive with the screen off.",
            checked = state.allDay,
            onChecked = onAllDay,
        )
        Spacer(Modifier.height(8.dp))
        Text("Keep daily logs", color = PulsePalette.text, fontSize = 16.sp)
        Text(
            if (state.keepDays <= 0) "Forever" else "${state.keepDays} days",
            color = PulsePalette.muted,
            fontSize = 13.sp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Forever", 7 to "7", 30 to "30", 90 to "90").forEach { (days, label) ->
                androidx.compose.material3.TextButton(onClick = { onKeepDays(days) }) {
                    Text(label, color = if (state.keepDays == days) PulsePalette.cyan else PulsePalette.muted)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Log file location", color = PulsePalette.text, fontFamily = RajdhaniFont, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        Text("Save logs to", color = PulsePalette.text, fontSize = 16.sp)
        Text(
            "App storage keeps the CSV inside Pulse. Phone folder copies it into a folder you pick. The database on this phone is unchanged either way.",
            color = PulsePalette.muted,
            fontSize = 13.sp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onAppStorage) {
                Text(
                    "App storage",
                    color = if (state.logDestination == LogDestination.APP) PulsePalette.cyan else PulsePalette.muted,
                )
            }
            TextButton(onClick = onPhoneFolder) {
                Text(
                    "Phone folder",
                    color = if (state.logDestination == LogDestination.FOLDER) PulsePalette.cyan else PulsePalette.muted,
                )
            }
        }
        if (state.logDestination == LogDestination.FOLDER && state.folderLabel != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(state.folderLabel, color = PulsePalette.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onChangeFolder) { Text("Change", color = PulsePalette.cyan) }
            }
        }
        if (state.folderNotice) {
            Text(
                "That folder permission was lost. Logs are saving to app storage until you choose a folder again.",
                color = PulsePalette.zoneCardio,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Auto-export daily CSV at midnight",
            body = "Writes the previous day as pulse-YYYY-MM-DD.csv into the chosen folder. If the phone is off at midnight, missed days are written the next time it runs. Running it again replaces that day’s file.",
            checked = state.autoExport,
            onChecked = onAutoExport,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onExportNow,
            colors = ButtonDefaults.buttonColors(
                containerColor = PulsePalette.surfaceHigh,
                contentColor = PulsePalette.neonCyan,
            ),
        ) { Text("Export now") }
        Spacer(Modifier.height(18.dp))
        driveSection()
        Spacer(Modifier.height(18.dp))
        nasSection()
        Spacer(Modifier.height(18.dp))
        ToggleRow(
            title = "Reduce motion",
            body = "Hold the heart still. The BPM number and zone colors still update.",
            checked = state.reduceMotion,
            onChecked = onReduceMotion,
        )
        Spacer(Modifier.height(12.dp))
        ToggleRow(
            title = "Reconnect automatically",
            body = "When Pulse opens, connect to the last strap.",
            checked = state.autoReconnect,
            onChecked = onAutoReconnect,
        )
        Spacer(Modifier.height(12.dp))
        Text("Strap", color = PulsePalette.text, fontSize = 16.sp)
        Text(
            state.deviceName ?: state.deviceAddress ?: "None remembered",
            color = PulsePalette.muted,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (state.deviceAddress != null) {
            TextButton(onClick = onForget) { Text("Forget strap") }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Heart-rate logs stay in a private database on this phone. A CSV copy can be written to a folder you choose, and to Google Drive when that is set up.",
            color = PulsePalette.muted,
            fontSize = 13.sp,
        )
        Text(
            "Pulse is a training log, not a medical device.",
            color = PulsePalette.muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun ZoneLine(zone: HeartRateZone, range: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(zone.label, color = zone.color(), modifier = Modifier.weight(1f))
        Text("$range bpm", color = PulsePalette.textSecondary, fontFamily = OrbitronFont, fontSize = 13.sp)
    }
}

@Composable
internal fun ToggleRow(title: String, body: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = PulsePalette.text, fontSize = 16.sp)
            Text(body, color = PulsePalette.muted, fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedTrackColor = PulsePalette.neonCyan,
                checkedThumbColor = Color(0xFF042026),
            ),
        )
    }
}

package com.monitorveicular.hondash

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.ui.screens.ChartsScreen
import com.monitorveicular.hondash.ui.screens.DashboardScreen
import com.monitorveicular.hondash.ui.screens.DiagnosticsScreen
import com.monitorveicular.hondash.ui.screens.SessionDetailScreen
import com.monitorveicular.hondash.ui.screens.SessionsScreen
import com.monitorveicular.hondash.ui.screens.SettingsScreen
import com.monitorveicular.hondash.ui.theme.AppColors
import com.monitorveicular.hondash.ui.theme.AppTheme

enum class Tab(val label: String, val icon: ImageVector, val inBar: Boolean = true) {
    PAINEL("Painel", Icons.Filled.Speed),
    GRAFICOS("Gráficos", Icons.Filled.Insights),
    SESSOES("Sessões", Icons.Filled.ListAlt),
    DIAGNOSTICO("Diagnóstico", Icons.Filled.MedicalServices),
    FERRAMENTAS("Recursos", Icons.Filled.Build),
    /** Aberta pelo ícone de engrenagem no topo. */
    AJUSTES("Ajustes", Icons.Filled.Settings, inBar = false),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as App
        handleIntent(intent)
        setContent {
            AppTheme {
                val settings by app.settings.settings.collectAsStateWithLifecycle()
                LaunchedEffect(settings.keepScreenOn) {
                    if (settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                AppRoot(app.repo, app.settings, tools = app.tools, parking = app.parking, backup = app.backup)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** `adb shell am start -n com.monitorveicular.hondash/.MainActivity --ez test_alert true` dispara um alerta de teste. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("test_alert", false) == true) (application as App).repo.emitTestAlert()
    }
}

/** Permissões que o monitoramento precisa: Bluetooth (Android 12+) e notificações (Android 13+). */
fun missingPermissions(context: Context): Array<String> = buildList {
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(repo: TelemetryRepository, store: SettingsStore, initialTab: Tab = Tab.PAINEL, initialSession: String? = null,
            initialTool: com.monitorveicular.hondash.ui.screens.tools.Tool? = null,
            tools: com.monitorveicular.hondash.data.ToolsData = androidx.compose.runtime.remember { com.monitorveicular.hondash.data.ToolsData(null) },
            parking: ParkingTracker? = null,
            backup: com.monitorveicular.hondash.data.Backup? = null) {
    val settings by store.settings.collectAsStateWithLifecycle()
    val conn by repo.connection.collectAsStateWithLifecycle()
    val rec by repo.recording.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var openSession by rememberSaveable { mutableStateOf(initialSession) }
    var openTool by rememberSaveable { mutableStateOf(initialTool) }
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    fun startMonitoring() {
        if (store.settings.value.backgroundMode) TelemetryService.start(context) else repo.connect()
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { startMonitoring() }
    fun connectWithPermission() {
        val missing = missingPermissions(context)
        if (missing.isNotEmpty()) permLauncher.launch(missing) else startMonitoring()
    }
    fun disconnect() {
        TelemetryService.stop(context)
        repo.disconnect()
    }
    // Com o modo segundo plano ligado, o app já abre monitorando.
    LaunchedEffect(Unit) {
        if (settings.backgroundMode && !repo.isActive) connectWithPermission()
    }
    BackHandler(enabled = openSession != null) { openSession = null }
    BackHandler(enabled = openTool != null) { openTool = null }

    val content: @Composable () -> Unit = {
        when (tab) {
            Tab.PAINEL -> DashboardScreen(repo, settings)
            Tab.GRAFICOS -> ChartsScreen(repo, settings, store)
            Tab.SESSOES -> openSession?.let { id -> SessionDetailScreen(repo, settings, id) { openSession = null } }
                ?: SessionsScreen(repo, settings) { openSession = it }
            Tab.DIAGNOSTICO -> DiagnosticsScreen(repo, settings, store)
            Tab.FERRAMENTAS -> when (openTool) {
                null -> com.monitorveicular.hondash.ui.screens.tools.ToolsScreen { openTool = it }
                com.monitorveicular.hondash.ui.screens.tools.Tool.COMBUSTIVEL ->
                    com.monitorveicular.hondash.ui.screens.tools.FuelScreen(tools, repo) { openTool = null }
                com.monitorveicular.hondash.ui.screens.tools.Tool.ESTACIONAMENTO ->
                    com.monitorveicular.hondash.ui.screens.tools.ParkingScreen(tools, settings, store, parking) { openTool = null }
                com.monitorveicular.hondash.ui.screens.tools.Tool.MEDICOES ->
                    com.monitorveicular.hondash.ui.screens.tools.MeasurementsScreen(repo, settings, tools) { openTool = null }
                com.monitorveicular.hondash.ui.screens.tools.Tool.PAINEL ->
                    com.monitorveicular.hondash.ui.screens.tools.DashboardCustomizeScreen(settings, store) { openTool = null }
                com.monitorveicular.hondash.ui.screens.tools.Tool.BACKUP ->
                    com.monitorveicular.hondash.ui.screens.tools.BackupScreen(backup, repo) { openTool = null }
                com.monitorveicular.hondash.ui.screens.tools.Tool.CALIBRACAO ->
                    com.monitorveicular.hondash.ui.screens.tools.CalibrationScreen(repo, settings, store) { openTool = null }
            }
            Tab.AJUSTES -> SettingsScreen(settings, store, repo)
        }
    }
    val connected = conn !is ConnectionState.Disconnected
    val connectButton: @Composable () -> Unit = {
        Button(
            onClick = { if (connected) disconnect() else connectWithPermission() },
            colors = ButtonDefaults.buttonColors(containerColor = if (connected) AppColors.SurfaceHigh else AppColors.Red),
            modifier = Modifier.padding(end = 8.dp),
        ) { Text(if (connected) "Desconectar" else "Conectar") }
    }

    Scaffold(
        containerColor = AppColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppColors.Background),
                expandedHeight = if (landscape) 48.dp else TopAppBarDefaults.TopAppBarExpandedHeight,
                title = {
                    if (landscape) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Monitor Hondash", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(Modifier.size(12.dp))
                        ConnectionLabel(conn)
                    } else Column {
                        Text("Monitor Hondash", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        ConnectionLabel(conn)
                    }
                },
                actions = {
                    if (rec != null) IconButton(onClick = { tab = Tab.SESSOES; openSession = null }) {
                        Icon(Icons.Filled.FiberManualRecord, "Gravando", tint = AppColors.Red)
                    }
                    IconButton(onClick = { tab = Tab.AJUSTES; openSession = null; openTool = null }) {
                        Icon(Icons.Filled.Settings, "Ajustes", tint = if (tab == Tab.AJUSTES) AppColors.Red else AppColors.Muted)
                    }
                    connectButton()
                },
            )
        },
        bottomBar = {
            if (!landscape) NavigationBar(containerColor = AppColors.Surface) {
                Tab.entries.filter { it.inBar }.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t; openSession = null; openTool = null },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = AppColors.Red.copy(alpha = 0.25f)),
                    )
                }
            }
        },
    ) { pad ->
        Row(Modifier.padding(pad).fillMaxSize()) {
            if (landscape) NavigationRail(containerColor = AppColors.Surface) {
                Tab.entries.filter { it.inBar }.forEach { t ->
                    NavigationRailItem(
                        selected = tab == t, onClick = { tab = t; openSession = null; openTool = null },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label, fontSize = 10.sp, maxLines = 1, softWrap = false) },
                        colors = NavigationRailItemDefaults.colors(indicatorColor = AppColors.Red.copy(alpha = 0.25f)),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxSize()) { content() }
        }
    }
}

@Composable
private fun ConnectionLabel(conn: ConnectionState) {
    val (color, text) = when (conn) {
        is ConnectionState.Connected -> AppColors.Green to conn.detail
        is ConnectionState.Connecting -> AppColors.Amber to conn.detail
        is ConnectionState.Error -> AppColors.Red to conn.message
        ConnectionState.Disconnected -> AppColors.Muted to "Desconectado"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
        Text("  $text", fontSize = 12.sp, color = AppColors.Muted, maxLines = 1)
    }
}

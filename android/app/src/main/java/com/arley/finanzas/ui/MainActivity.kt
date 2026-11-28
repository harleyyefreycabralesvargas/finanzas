package com.arley.finanzas.ui

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arley.finanzas.data.Tabs
import com.arley.finanzas.data.TxEntity
import com.arley.finanzas.data.UiSettings
import com.arley.finanzas.util.Fmt
import com.arley.finanzas.data.TxStatus
import com.arley.finanzas.ui.theme.FinanzasTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    /** Pestaña pedida desde fuera (p. ej. el recordatorio "Tienes N por revisar"), también con la app ya abierta. */
    private val requestedTab = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestedTab.value = intent.getStringExtra("tab")
        setContent {
            val ui = vm.ui.collectAsStateWithLifecycle().value ?: return@setContent
            androidx.compose.runtime.LaunchedEffect(ui.hideAmounts) { Fmt.maskAmounts = ui.hideAmounts }
            FinanzasTheme(ui.theme, ui.accent) {
                CompositionLocalProvider(LocalCompact provides ui.compact) {
                    MainApp(vm, ui, requestedTab.value) { requestedTab.value = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("tab")?.let { requestedTab.value = it }
    }
}

private fun tabIcon(t: String): ImageVector = when (t) {
    Tabs.HOME -> Icons.Filled.Home
    Tabs.MOVES -> Icons.AutoMirrored.Filled.List
    Tabs.REVIEW -> Icons.Filled.Notifications
    Tabs.HABITS -> BoltIcon
    Tabs.CATEGORIES -> Icons.Filled.Star
    else -> Icons.Filled.Settings
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainApp(vm: MainViewModel, ui: UiSettings, requestedTab: String?, onTabHandled: () -> Unit) {
    val ctx = LocalContext.current
    val month by vm.month.collectAsStateWithLifecycle()
    val txs by vm.monthTx.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val concepts by vm.concepts.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val dirty by vm.dirtyCount.collectAsStateWithLifecycle()
    val log by vm.captureLog.collectAsStateWithLifecycle()
    val toast by vm.toast.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val merchants by vm.merchants.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val undo by vm.undo.collectAsStateWithLifecycle()
    var legalFromWelcome by rememberSaveable { mutableStateOf(false) }

    val tabs = ui.effectiveTabs()
    var tab by rememberSaveable { mutableStateOf(ui.effectiveStart()) }
    if (tab !in tabs) tab = Tabs.SETTINGS
    /** Subpantalla de Ajustes: null | "ALERTS" | "UI" | "RULES" | "LEGAL". */
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<TxEntity, Boolean>?>(null) }
    var newCatReq by remember { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; vm.onResumeCheckMonth(); vm.tickHabits(); onPauseOrDispose { } }
    val setupMissing = remember(tick) { !Perms.listenerEnabled(ctx) && !Perms.smsOk(ctx) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!Perms.notifOk(ctx)) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(toast) {
        toast?.let { snack.showSnackbar(it); vm.toastShown() }
    }
    LaunchedEffect(undo) {
        undo?.let { (msg, id) ->
            val r = snack.showSnackbar(msg, actionLabel = "Deshacer", duration = androidx.compose.material3.SnackbarDuration.Long)
            vm.undoShown()
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoRegister(id)
        }
    }
    BackHandler(enabled = sub != null) { sub = null }

    fun go(t: String) {
        sub = null
        tab = if (t in tabs) t else Tabs.SETTINGS
    }
    LaunchedEffect(requestedTab) {
        requestedTab?.takeIf { it in Tabs.ALL }?.let { go(it) }
        if (requestedTab != null) onTabHandled()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { go(t) },
                        icon = {
                            if (t == Tabs.REVIEW && pending.isNotEmpty()) BadgedBox(badge = { Badge { Text("${pending.size}") } }) { Icon(tabIcon(t), Tabs.label(t)) }
                            else Icon(tabIcon(t), Tabs.label(t))
                        },
                        label = if (ui.showTabLabels) ({ Text(Tabs.label(t), maxLines = 1, style = MaterialTheme.typography.labelSmall) }) else null,
                        alwaysShowLabel = ui.showTabLabels
                    )
                }
            }
        },
        floatingActionButton = {
            if (ui.showFab && sub == null && (tab == Tabs.HOME || tab == Tabs.MOVES)) ExtendedFloatingActionButton(
                onClick = { editing = vm.newManual() to true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Registrar") }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            when {
                sub == "ALERTS" -> CustomizeAlertsScreen(
                    settings = alerts, onChange = vm::setAlerts,
                    onOpenSoundSettings = { vm.openSoundSettings(ctx, alerts.popup) },
                    onTestAlert = vm::testAlert, onBack = { sub = null }, padding = padding
                )
                sub == "UI" -> CustomizeUiScreen(settings = ui, onChange = vm::setUi, onBack = { sub = null }, padding = padding)
                sub == "RULES" -> RulesScreen(
                    vm, rules, cats, concepts, settings?.ownerName ?: "", onBack = { sub = null }, padding = padding
                )
                sub == "LEGAL" -> LegalScreen(onBack = { sub = null }, padding = padding)
                tab == Tabs.HOME -> HomeScreen(
                    vm, ui, month, txs, cats, concepts, pending.size, setupMissing,
                    onOpenTx = { editing = it to false }, onGoReview = { go(Tabs.REVIEW) }, onGoSetup = { go(Tabs.SETTINGS) },
                    onGoMovements = { go(Tabs.MOVES) }, onGoHabits = { go(Tabs.HABITS) }, padding = padding
                )
                tab == Tabs.HABITS -> HabitsScreen(vm, habits, cats, concepts, onEdit = { editing = it to true }, padding = padding)
                tab == Tabs.MOVES -> MovementsScreen(vm, month, txs, cats, concepts, onOpenTx = { editing = it to false }, padding = padding)
                tab == Tabs.REVIEW -> ReviewScreen(vm, pending, cats, concepts, onOpenTx = { editing = it to false }, padding = padding)
                tab == Tabs.CATEGORIES -> CategoriesScreen(vm, txs, cats, concepts, padding, newCatReq)
                else -> SettingsScreen(
                    vm, settings, busy, dirty, log, padding,
                    onCustomizeAlerts = { sub = "ALERTS" }, onCustomizeUi = { sub = "UI" },
                    onCustomizeRules = { sub = "RULES" }, onOpenLegal = { sub = "LEGAL" }
                )
            }
        }
    }

    editing?.let { (tx, isNew) ->
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        fun close() { scope.launch { sheet.hide() }.invokeOnCompletion { editing = null } }
        ModalBottomSheet(onDismissRequest = { editing = null }, sheetState = sheet) {
            Box(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
                TxEditor(
                    tx = tx, categories = cats, concepts = concepts, isNew = isNew,
                    onSave = { vm.save(it); close() },
                    onSkip = if (tx.status == TxStatus.PENDING) ({ vm.skip(tx.id); close() }) else null,
                    onDelete = if (!isNew) ({ vm.delete(tx.id); close() }) else null,
                    onAddConcept = vm::addConcept,
                    onAddCategory = vm::addCategory,
                    predict = vm::predict,
                    notes = notes,
                    merchants = merchants,
                    onSkipAlways = if (tx.status == TxStatus.PENDING) ({ vm.skipAlways(tx.id); close() }) else null
                )
            }
        }
    }

    if (settings != null && settings?.onboardingDone == false) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("¡Bienvenido a Mis Finanzas! 💰") },
            text = {
                Text(
                    "Cada vez que muevas plata en Nequi, Bancolombia, Daviplata, Nu o Banco de Bogotá te llegará un aviso para registrar el movimiento con su categoría u omitirlo.\n\n" +
                        "Para eso hay que darle permiso a la app de leer las notificaciones y los SMS de tus bancos. Escribe también tu nombre completo para reconocer transferencias entre tus propias cuentas.\n\n" +
                        "Al usar la app aceptas los Términos y la Política de privacidad."
                )
            },
            confirmButton = { TextButton(onClick = { vm.setOnboardingDone(); go(Tabs.SETTINGS) }) { Text("Configurar") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { legalFromWelcome = true }) { Text("📄 Términos") }
                    TextButton(onClick = {
                        ctx.startActivity(android.content.Intent(ctx, TutorialActivity::class.java))
                    }) { Text("🎬 Video") }
                    TextButton(onClick = { vm.setOnboardingDone() }) { Text("Después") }
                }
            }
        )
    }

    if (legalFromWelcome) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { legalFromWelcome = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                LegalScreen(onBack = { legalFromWelcome = false }, padding = androidx.compose.foundation.layout.PaddingValues(top = 32.dp, bottom = 16.dp))
            }
        }
    }
}

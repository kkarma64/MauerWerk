package de.bauhaupt.mauerwerk

import android.os.Bundle
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import de.bauhaupt.mauerwerk.ui.theme.MauerWerkTheme
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlin.math.ceil

object AppRoutes {
    const val START = "start"
    const val WANDSTAERKE = "wandstaerke"
    const val STEINFORMAT = "steinformat/{wandstaerke}"
    const val HOEHENART = "hoehenart/{wandstaerke}/{format}"
    const val EINGABE = "eingabe/{wandstaerke}/{format}/{hoehenart}"
    const val ERGEBNIS = "ergebnis/{wandstaerke}/{format}/{hoehe}/{hoehenart}/{mauerwerksart}/{obereFuge}"
    const val ERGEBNIS_SNAPSHOT = "ergebnis_snapshot"
    const val PROJEKTE = "projekte"
    const val EINSTELLUNGEN = "einstellungen"
    const val HILFE = "hilfe"

    val calculationFlow = listOf(WANDSTAERKE, STEINFORMAT, HOEHENART, EINGABE, ERGEBNIS)
    val navWithBar = listOf(START, WANDSTAERKE, STEINFORMAT, HOEHENART, EINGABE, ERGEBNIS, ERGEBNIS_SNAPSHOT, PROJEKTE, EINSTELLUNGEN, HILFE)

    fun matchesRoute(routePattern: String, currentRoute: String): Boolean {
        return routePattern == currentRoute
    }

    fun isNavWithBar(currentRoute: String): Boolean {
        return navWithBar.any { matchesRoute(it, currentRoute) }
    }

    fun isCalculationFlow(currentRoute: String): Boolean {
        return calculationFlow.any { matchesRoute(it, currentRoute) }
    }
}

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(SettingsManager.nightMode(SettingsManager.getErscheinungsbild(this)))
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        UpdateChecker.checkForUpdate(this)
        setContent {
            MauerWerkTheme {
                val darkTheme = isSystemInDarkTheme()
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !darkTheme
                        isAppearanceLightNavigationBars = !darkTheme
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(Modifier.fillMaxSize()) {
                        // Unten übernimmt die Navigation bzw. imePadding die Insets.
                        // Die oberen/seitlichen Insets werden für TopAppBars verbraucht.
                        Box(Modifier.fillMaxSize().windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )) { MauerWerkApp() }
                        // API 23–25 können keine dunklen Navigations-Icons. Nur den
                        // für die Systemleiste reservierten Bereich dunkel hinterlegen.
                        if (Build.VERSION.SDK_INT < 26) {
                            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .windowInsetsBottomHeight(WindowInsets.navigationBars).background(Color.Black))
                        }
                    }
                }
            }
        }
    }
}

/** Adaptiv (Phase 1b-2): ab 600 dp Breite Navigations-Rail statt
 * Navigationsleiste unten. Grenze per Unit-Test gesichert (Phase 4). */
internal fun sollNavigationRail(breite: Dp): Boolean = breite >= 600.dp

@Composable
fun MauerWerkApp() {
    val navController = rememberNavController()
    val viewModel: MauerWerkViewModel = viewModel()
    val context = LocalContext.current

    LaunchedEffect(context.applicationContext) { ProjektRepository.init(context.applicationContext) }
    if (!ProjektRepository.isLoaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppRoutes.START

    // Auf Schritt 4 wird die Hauptnavigation bei geöffneter Tastatur ausgeblendet.
    val tastaturSichtbar = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val showBar = AppRoutes.isNavWithBar(currentRoute) &&
        !(currentRoute == AppRoutes.EINGABE && tastaturSichtbar)
    val inCalculationFlow = AppRoutes.isCalculationFlow(currentRoute) || viewModel.isEditing

    var pendingNavigationRoute by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    fun checkAndNavigate(targetRoute: String) {
        if (inCalculationFlow && !AppRoutes.matchesRoute(targetRoute, currentRoute)) {
            pendingNavigationRoute = targetRoute
            showDiscardDialog = true
        } else {
            if (!AppRoutes.matchesRoute(targetRoute, currentRoute)) {
                viewModel.reset()
                navController.navigate(targetRoute) {
                    popUpTo(navController.graph.startDestinationId) {
                        inclusive = (targetRoute == AppRoutes.START)
                    }
                    launchSingleTop = true
                }
            }
        }
    }

    // Adaptive Shell (Phase 1b-2): ab 600 dp verfuegbarer Breite NavigationRail
    // statt NavigationBar unten. Auswahl-Logik (checkAndNavigate) bleibt gleich.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = sollNavigationRail(maxWidth)
        val railItemColors = NavigationRailItemDefaults.colors(
            indicatorColor = MaterialTheme.colorScheme.primary,
            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    Scaffold(
        // IME-Inset nur hier anwenden, damit der gesamte Screen 4 oberhalb
        // der Tastatur liegt und das Inset nicht doppelt berücksichtigt wird.
        modifier = if (currentRoute == AppRoutes.EINGABE) Modifier.imePadding() else Modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar && !useRail) {
                val navItemColors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NavigationBar(
                    modifier = Modifier.navigationBarsPadding(),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Calculate, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_start)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.START, currentRoute) || AppRoutes.isCalculationFlow(currentRoute) || currentRoute == AppRoutes.ERGEBNIS,
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.START, currentRoute)) {
                                checkAndNavigate(AppRoutes.START)
                            }
                        },
                        colors = navItemColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_projekte)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.PROJEKTE, currentRoute) || currentRoute == AppRoutes.ERGEBNIS_SNAPSHOT,
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.PROJEKTE, currentRoute)) {
                                checkAndNavigate(AppRoutes.PROJEKTE)
                            }
                        },
                        colors = navItemColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_einstellungen)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.EINSTELLUNGEN, currentRoute),
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.EINSTELLUNGEN, currentRoute)) {
                                checkAndNavigate(AppRoutes.EINSTELLUNGEN)
                            }
                        },
                        colors = navItemColors
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Info, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_hilfe)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.HILFE, currentRoute),
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.HILFE, currentRoute)) {
                                checkAndNavigate(AppRoutes.HILFE)
                            }
                        },
                        colors = navItemColors
                    )
                }
            }
        }
    ) { paddingValues ->
        Row(Modifier.fillMaxSize()) {
            if (useRail && showBar) {
                NavigationRail(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Spacer(Modifier.height(8.dp))
                    NavigationRailItem(
                        icon = { Icon(Icons.Default.Calculate, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_start)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.START, currentRoute) || AppRoutes.isCalculationFlow(currentRoute) || currentRoute == AppRoutes.ERGEBNIS,
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.START, currentRoute)) {
                                checkAndNavigate(AppRoutes.START)
                            }
                        },
                        colors = railItemColors
                    )
                    NavigationRailItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_projekte)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.PROJEKTE, currentRoute) || currentRoute == AppRoutes.ERGEBNIS_SNAPSHOT,
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.PROJEKTE, currentRoute)) {
                                checkAndNavigate(AppRoutes.PROJEKTE)
                            }
                        },
                        colors = railItemColors
                    )
                    NavigationRailItem(
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_einstellungen)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.EINSTELLUNGEN, currentRoute),
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.EINSTELLUNGEN, currentRoute)) {
                                checkAndNavigate(AppRoutes.EINSTELLUNGEN)
                            }
                        },
                        colors = railItemColors
                    )
                    NavigationRailItem(
                        icon = { Icon(Icons.Default.Info, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_hilfe)) },
                        selected = AppRoutes.matchesRoute(AppRoutes.HILFE, currentRoute),
                        onClick = {
                            if (!AppRoutes.matchesRoute(AppRoutes.HILFE, currentRoute)) {
                                checkAndNavigate(AppRoutes.HILFE)
                            }
                        },
                        colors = railItemColors
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (showBar && !useRail) Modifier.padding(bottom = paddingValues.calculateBottomPadding()) else Modifier)
            ) {
            NavHost(navController = navController, startDestination = AppRoutes.START) {
                composable(AppRoutes.START) {
                    StartScreen(
                        onNeueBerechnungClick = {
                            viewModel.reset()
                            navController.navigate(AppRoutes.WANDSTAERKE)
                        }
                    )
                }

                composable(AppRoutes.WANDSTAERKE) {
                    WandstaerkeScreen(
                        viewModel = viewModel,
                        onZurueckClick = { navController.popBackStack() },
                        onWeiterClick = { dicke -> navController.navigate("steinformat/$dicke") }
                    )
                }

                composable(AppRoutes.STEINFORMAT) { backStackEntry ->
                    val wandstaerke = backStackEntry.arguments?.getString("wandstaerke")?.toIntOrNull() ?: viewModel.wandstaerkeMm ?: 240
                    SteinformatScreen(
                        wandstaerkeMm = wandstaerke,
                        viewModel = viewModel,
                        onZurueckClick = { navController.popBackStack() },
                        onWeiterClick = { format -> navController.navigate("hoehenart/$wandstaerke/${format.name}") }
                    )
                }

                composable(AppRoutes.HOEHENART) { backStackEntry ->
                    val wandstaerke = backStackEntry.arguments?.getString("wandstaerke")?.toIntOrNull() ?: viewModel.wandstaerkeMm ?: 240
                    val formatName = backStackEntry.arguments?.getString("format")
                    val format = try { SteinFormat.valueOf(formatName!!) } catch (e: Exception) { viewModel.steinFormat ?: SteinFormat.DREI_DF }

                    HoehenartScreen(
                        viewModel = viewModel,
                        onZurueckClick = { navController.popBackStack() },
                        onWeiterClick = { hoehenart ->
                            navController.navigate("eingabe/$wandstaerke/${format.name}/${hoehenart.name}")
                        }
                    )
                }

                composable(AppRoutes.EINGABE) { backStackEntry ->
                    val wandstaerke = backStackEntry.arguments?.getString("wandstaerke")?.toIntOrNull() ?: viewModel.wandstaerkeMm ?: 240
                    val formatName = backStackEntry.arguments?.getString("format")
                    val format = try { SteinFormat.valueOf(formatName!!) } catch (e: Exception) { viewModel.steinFormat ?: SteinFormat.DREI_DF }
                    val hoehenartName = backStackEntry.arguments?.getString("hoehenart")
                    val hoehenart = try { Hoehenart.valueOf(hoehenartName!!) } catch (e: Exception) { viewModel.hoehenart ?: Hoehenart.OEFFNUNG }

                    EingabeScreen(
                        wandstaerkeMm = wandstaerke,
                        format = format,
                        hoehenart = hoehenart,
                        viewModel = viewModel,
                        onZurueckClick = { navController.popBackStack() },
                        onBerechnenClick = { hoehe, mauerwerksart, obereFuge ->
                            navController.navigate("ergebnis/$wandstaerke/${format.name}/$hoehe/${hoehenart.name}/${mauerwerksart.name}/$obereFuge")
                        }
                    )
                }

                composable(
                    route = AppRoutes.ERGEBNIS,
                    arguments = listOf(
                        navArgument("wandstaerke") { type = NavType.IntType },
                        navArgument("format") { type = NavType.StringType },
                        navArgument("hoehe") { type = NavType.IntType },
                        navArgument("hoehenart") { type = NavType.StringType },
                        navArgument("mauerwerksart") { type = NavType.StringType },
                        navArgument("obereFuge") { type = NavType.IntType }
                    )
                ) { backStackEntry ->
                    val wandstaerke = backStackEntry.arguments?.getInt("wandstaerke") ?: 240
                    val formatName = backStackEntry.arguments?.getString("format") ?: SteinFormat.DREI_DF.name
                    val hoehe = backStackEntry.arguments?.getInt("hoehe") ?: 1250
                    val hoehenartName = backStackEntry.arguments?.getString("hoehenart") ?: Hoehenart.OEFFNUNG.name
                    val mauerwerksartName = backStackEntry.arguments?.getString("mauerwerksart") ?: Mauerwerksart.HINTERMAUERWERK.name
                    val obereFuge = backStackEntry.arguments?.getInt("obereFuge") ?: 12

                    val format = try { SteinFormat.valueOf(formatName) } catch (e: Exception) { SteinFormat.DREI_DF }
                    val hoehenart = try { Hoehenart.valueOf(hoehenartName) } catch (e: Exception) { Hoehenart.OEFFNUNG }
                    val mauerwerksart = try { Mauerwerksart.valueOf(mauerwerksartName) } catch (e: Exception) { Mauerwerksart.HINTERMAUERWERK }

                    val toleranz = SettingsManager.ermittleToleranz(context, viewModel, mauerwerksart)
                    val mindestSchnitt = SettingsManager.ermittleMindestSchnitt(context, viewModel)

                    val eingabe = BerechnungsEingabe(
                        wandstaerkeMm = wandstaerke,
                        format = format,
                        hoehenart = hoehenart,
                        zielhoeheMm = hoehe,
                        mauerwerksart = mauerwerksart,
                        obereFugeMm = obereFuge,
                        schnittPosition = viewModel.schnittPosition,
                        customToleranzMm = if (toleranz != mauerwerksart.toleranzMm) toleranz else null,
                        customMindestSchnittMm = if (mindestSchnitt != 30) mindestSchnitt else null
                    )

                    ErgebnisScreen(
                        eingabe = eingabe,
                        onSchnittPositionChange = { viewModel.schnittPosition = it },
                        bearbeitetesProjektId = viewModel.bearbeitetesProjektId,
                        projektName = ProjektRepository.findeProjekt(viewModel.bearbeitetesProjektId)?.name,
                        onZurueckClick = { navController.popBackStack() },
                        onNeueBerechnungClick = {
                            viewModel.reset()
                            navController.navigate(AppRoutes.START) {
                                popUpTo(AppRoutes.START) { inclusive = true }
                            }
                        }
                    )
                }

                composable(AppRoutes.PROJEKTE) {
                    ProjekteScreen(
                        onZurueckClick = { navController.popBackStack() },
                        onOeffneProjekt = { projekt ->
                            viewModel.geoeffnetesProjektId = projekt.id
                            navController.navigate(AppRoutes.ERGEBNIS_SNAPSHOT)
                        },
                        onBearbeiteProjekt = { projekt ->
                            val eingabe = projekt.eingabe
                            val snapshotAusgang = projekt.ergebnisSnapshot?.let {
                                SchichtBerechnung.pruefeSnapshot(eingabe, it)
                            }
                            viewModel.schnittPosition = (snapshotAusgang as? BerechnungsAusgang.Erfolg)
                                ?.ergebnis?.schnittPosition ?: eingabe.schnittPosition
                            viewModel.isEditing = true
                            viewModel.customToleranzMm = null
                            viewModel.customMindestSchnittMm = null
                            viewModel.bearbeitetesProjektId = projekt.id
                            viewModel.originalMauerwerksart = eingabe.mauerwerksart
                            viewModel.originalToleranzMm = eingabe.customToleranzMm ?: eingabe.mauerwerksart.toleranzMm
                            viewModel.originalMindestSchnittMm = eingabe.customMindestSchnittMm
                            viewModel.wandstaerkeMm = eingabe.wandstaerkeMm
                            viewModel.steinFormat = eingabe.format
                            viewModel.hoehenart = eingabe.hoehenart
                            viewModel.zielhoeheText = (eingabe.zielhoeheMm / 10.0).toString().replace('.', ',')
                            viewModel.mauerwerksart = eingabe.mauerwerksart
                            viewModel.obereFugeText = (eingabe.obereFugeMm / 10.0).toString().replace('.', ',')
                            navController.navigate(AppRoutes.WANDSTAERKE)
                        }
                    )
                }

                composable(AppRoutes.ERGEBNIS_SNAPSHOT) {
                    // Bei Prozessneustart wird nur die ID wiederhergestellt;
                    // Eingabe und historischer Snapshot kommen aus dem Repository.
                    val projekt = ProjektRepository.findeProjekt(viewModel.geoeffnetesProjektId)
                    val snapshot = projekt?.ergebnisSnapshot
                    if (projekt == null || snapshot == null) {
                        Column(modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(stringResource(R.string.project_snapshot_unavailable))
                            Button(onClick = { navController.popBackStack() }) { Text(stringResource(R.string.back)) }
                        }
                    } else {
                        ErgebnisScreen(
                            eingabe = projekt.eingabe,
                            ergebnisSnapshot = snapshot,
                            projektName = projekt.name,
                            onZurueckClick = { navController.popBackStack() },
                            onNeueBerechnungClick = {
                                viewModel.reset()
                                navController.navigate(AppRoutes.START) {
                                    popUpTo(AppRoutes.START) { inclusive = true }
                                }
                            }
                        )
                    }
                }

                composable(AppRoutes.EINSTELLUNGEN) {
                    EinstellungenScreen(
                        onZurueckClick = { navController.popBackStack() },
                        onNavigiereZuHilfe = { navController.navigate(AppRoutes.HILFE) }
                    )
                }

                composable(AppRoutes.HILFE) {
                    HilfeScreen(
                        onZurueckClick = { navController.popBackStack() }
                    )
                }
            }
            }
        }
    }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false; pendingNavigationRoute = null },
            title = { Text(stringResource(R.string.discard_calculation_title)) },
            text = { Text(stringResource(R.string.discard_calculation_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pendingNavigationRoute
                        showDiscardDialog = false
                        pendingNavigationRoute = null
                        viewModel.reset()
                        if (target != null) {
                            navController.navigate(target) {
                                popUpTo(navController.graph.startDestinationId) {
                                    inclusive = (target == AppRoutes.START)
                                }
                                launchSingleTop = true
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false; pendingNavigationRoute = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

// Dasselbe Raster wird für Hintergrund und Symbol verwendet.
private val startRasterSchritt = 30.dp

@Composable
fun MauerwerkSymbol(rasterUrsprung: Offset, modifier: Modifier = Modifier) {
    // Theme-Farben statt fester Orange-Toene: passt zu Titel, Button und
    // zum Hell-/Dunkel-Modus (Primaer fuer die Steine, Sekundaer fuer den Massstrich).
    val brickColor = MaterialTheme.colorScheme.primary
    val markerColor = MaterialTheme.colorScheme.secondary
    var symbolUrsprung by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier = modifier.onGloballyPositioned { coordinates ->
            symbolUrsprung = coordinates.positionInRoot()
        }
    ) {
        val step = startRasterSchritt.toPx()
        val localGridY = rasterUrsprung.y - symbolUrsprung.y
        val stroke = 2.dp.toPx()
        val tickHalf = 5.dp.toPx()
        val joint = 2.dp.toPx()
        val rows = 5

        // Die gesamte Zeichnung (einschließlich Maßstrich) optisch exakt
        // zentrieren. Ein Abstand von 2,25 Rasterspalten garantiert auch bei
        // verschobener Wandkante mindestens eine vollständig freie Rasterspalte.
        val markerAbstand = 2.25f * step
        val zeichnungsRand = tickHalf + stroke / 2f
        val wallColumns = listOf(6, 4, 2).firstOrNull { columns ->
            columns * step + markerAbstand + zeichnungsRand <= size.width
        }
        if (wallColumns != null) {
            val wallWidth = wallColumns * step
            val zeichnungsBreite = wallWidth + markerAbstand + zeichnungsRand
            val wallLeft = (size.width - zeichnungsBreite) / 2f
            val wallRight = wallLeft + wallWidth
            val brickWidth = 2f * step
            val markerX = wallRight + markerAbstand
            val topY = localGridY + ceil((stroke / 2f - localGridY) / step) * step + step

            for (row in 0 until rows) {
                val y = topY + row * step
                val offset = if (row % 2 == 0) 0f else brickWidth / 2f
                val steinAnzahl = wallColumns / 2 + if (row % 2 == 0) 0 else 1
                for (index in 0 until steinAnzahl) {
                    val brickStart = wallLeft - offset + index * brickWidth
                    val brickEnd = brickStart + brickWidth
                    // Nur an inneren Stoßfugen Abstand lassen; die äußeren
                    // Steinkanten bleiben exakt auf der geraden Wandkante.
                    val left = if (index == 0) wallLeft else brickStart + joint / 2f
                    val right = if (index == steinAnzahl - 1) wallRight else brickEnd - joint / 2f
                    if (right > left) {
                        drawRect(
                            color = if (row % 2 == 0) brickColor else brickColor.copy(alpha = 0.88f),
                            topLeft = Offset(left, y),
                            size = Size(right - left, step - joint)
                        )
                    }
                }
            }

            drawLine(markerColor, Offset(markerX, topY), Offset(markerX, topY + rows * step), stroke)
            for (boundary in 0..rows) {
                val y = topY + boundary * step
                drawLine(markerColor, Offset(markerX - tickHalf, y), Offset(markerX + tickHalf, y), stroke)
            }
        }
    }
}

@Composable
fun GerasterterHintergrund(content: @Composable BoxScope.(Offset) -> Unit) {
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    var rasterUrsprung by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rasterUrsprung = it.positionInRoot() }
            .drawBehind {
                val step = startRasterSchritt.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }
            }
    ) {
        content(rasterUrsprung)
    }
}

/** Die letzte Textgrundlinie liegt auf der nächstfolgenden Hintergrund-Rasterlinie. */
@Composable
private fun Modifier.aufRasterSchreiblinie(rasterUrsprung: Offset): Modifier {
    val ursprung = remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { ursprung.value = it.positionInRoot() }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val step = startRasterSchritt.toPx()
            val extra = ceil(step).toInt()
            val height = (placeable.height + extra).coerceIn(constraints.minHeight, constraints.maxHeight)
            val baseline = placeable[LastBaseline]
            val verschiebung = if (baseline == androidx.compose.ui.layout.AlignmentLine.Unspecified) {
                0f
            } else {
                val relativeBaseline = ursprung.value.y + baseline - rasterUrsprung.y
                val naechsteLinie = ceil(relativeBaseline / step) * step
                (naechsteLinie - relativeBaseline).coerceIn(0f, (height - placeable.height).toFloat())
            }
            layout(placeable.width, height) {
                placeable.placeWithLayer(0, 0) { translationY = verschiebung }
            }
        }
}

@Composable
fun StartScreen(onNeueBerechnungClick: () -> Unit) {
    GerasterterHintergrund { rasterUrsprung ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceAround
        ) {
            Spacer(Modifier.height(8.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MauerwerkSymbol(rasterUrsprung = rasterUrsprung, modifier = Modifier.fillMaxWidth().height(186.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    modifier = Modifier.fillMaxWidth().padding(top = startRasterSchritt * 2).aufRasterSchreiblinie(rasterUrsprung),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.start_subtitle),
                    modifier = Modifier.fillMaxWidth().padding(top = startRasterSchritt).aufRasterSchreiblinie(rasterUrsprung),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onNeueBerechnungClick,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(56.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(stringResource(R.string.start_button), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

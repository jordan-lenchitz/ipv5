package net.notipv6.ipv5

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import net.notipv6.ipv5.os.IPv5OsScreen
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.*

sealed class Screen {
    abstract val route: String
    abstract val label: String
    abstract val icon: @Composable () -> Unit

    object Dashboard : Screen() {
        override val route = "dashboard"
        override val label = "home"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Home, null) }
    }
    object Security : Screen() {
        override val route = "security"
        override val label = "mac"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Lock, null) }
    }
    object Predictor : Screen() {
        override val route = "predictor"
        override val label = "ports"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Refresh, null) }
    }
    object Ping : Screen() {
        override val route = "ping"
        override val label = "ping"
        override val icon: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Filled.Send, null) }
    }
    object DNS : Screen() {
        override val route = "dns"
        override val label = "dns"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Search, null) }
    }
    object IPv7 : Screen() {
        override val route = "ipv7"
        override val label = "ipv7+"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Star, null) }
    }
    object More : Screen() {
        override val route = "more"
        override val label = "tools"
        override val icon: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Filled.List, null) }
    }
    object About : Screen() {
        override val route = "about"
        override val label = "about"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Info, null) }
    }
    object Settings : Screen() {
        override val route = "settings"
        override val label = "settings"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Settings, null) }
    }
    object Admin : Screen() {
        override val route = "admin"
        override val label = "admin panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Lock, null) }
    }
    object Dev : Screen() {
        override val route = "dev"
        override val label = "dev panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Build, null) }
    }
    object DevOps : Screen() {
        override val route = "devops"
        override val label = "devops panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Refresh, null) }
    }
    object FinOps : Screen() {
        override val route = "finops"
        override val label = "finops panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.ShoppingCart, null) }
    }
    object Splunk : Screen() {
        override val route = "splunk"
        override val label = "splunk panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Search, null) }
    }
    object Grafana : Screen() {
        override val route = "grafana"
        override val label = "grafana panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Filled.List, null) }
    }
    object Ansible : Screen() {
        override val route = "ansible"
        override val label = "ansible panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Check, null) }
    }
    object B2BSaaS : Screen() {
        override val route = "b2bsaas"
        override val label = "b2b saas panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Star, null) }
    }
    object Chaos : Screen() {
        override val route = "chaos"
        override val label = "chaos panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Warning, null) }
    }
    object Pizza : Screen() {
        override val route = "pizza"
        override val label = "pizza tracker"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.ShoppingCart, null) }
    }
    object HR : Screen() {
        override val route = "hr"
        override val label = "hr portal"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Person, null) }
    }
    object Lawyer : Screen() {
        override val route = "lawyer"
        override val label = "legal dept"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Info, null) }
    }
    object Marketing : Screen() {
        override val route = "marketing"
        override val label = "marketing"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Email, null) }
    }
    object Coffee : Screen() {
        override val route = "coffee"
        override val label = "coffee status"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Favorite, null) }
    }
    object Weather : Screen() {
        override val route = "weather"
        override val label = "mars weather"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.LocationOn, null) }
    }
    object Stock : Screen() {
        override val route = "stock"
        override val label = "stock market"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Notifications, null) }
    }
    object Astrology : Screen() {
        override val route = "astrology"
        override val label = "astrology routing"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Star, null) }
    }
    object History : Screen() {
        override val route = "history"
        override val label = "history"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.AccountBox, null) }
    }
    object Secret : Screen() {
        override val route = "secret"
        override val label = "secret panel"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Lock, null) }
    }
    object BugTracker : Screen() {
        override val route = "bugtracker"
        override val label = "bug tracker"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Warning, null) }
    }
    object Support : Screen() {
        override val route = "support"
        override val label = "support"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Call, null) }
    }
    object Compliance : Screen() {
        override val route = "compliance"
        override val label = "compliance"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Check, null) }
    }
    object Doc : Screen() {
        override val route = "doc"
        override val label = "documentation"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Menu, null) }
    }
    object Feedback : Screen() {
        override val route = "feedback"
        override val label = "feedback"
        override val icon: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Filled.Send, null) }
    }
    object Sales : Screen() {
        override val route = "sales"
        override val label = "sales"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.ShoppingCart, null) }
    }
    object Infra : Screen() {
        override val route = "infra"
        override val label = "infrastructure"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Build, null) }
    }
    object Database : Screen() {
        override val route = "database"
        override val label = "database"
        override val icon: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Filled.List, null) }
    }
    object ApiDocs : Screen() {
        override val route = "apidocs"
        override val label = "api docs"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.MoreVert, null) }
    }
    object Telemetry : Screen() {
        override val route = "telemetry"
        override val label = "telemetry"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Info, null) }
    }
    object Void : Screen() {
        override val route = "void"
        override val label = "the void"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Clear, null) }
    }
    object QuantumCat : Screen() {
        override val route = "quantumcat"
        override val label = "quantum cat"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Face, null) }
    }
    object WordSearch : Screen() {
        override val route = "wordsearch"
        override val label = "word search"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Search, null) }
    }
    object Sudoku : Screen() {
        override val route = "sudoku"
        override val label = "sudoku"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Check, null) }
    }
    object PacketSweeper : Screen() {
        override val route = "packetsweeper"
        override val label = "packet sweeper"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Warning, null) }
    }
    object IPv5Shell : Screen() {
        override val route = "ipv5shell"
        override val label = "ipv5 shell"
        override val icon: @Composable () -> Unit = { Icon(Icons.Default.Build, null) }
    }
}


@Composable
fun App() {
    val navController = rememberNavController()
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val isAccessible = GlobalAppState.accessibilityMode.value
    val scope = rememberCoroutineScope()

    var isLeftDrawerOpen by remember { mutableStateOf(false) }
    var isRightDrawerOpen by remember { mutableStateOf(false) }
    var selectedFeature by remember { mutableStateOf<InteractiveFeature?>(null) }
    var toolSearchQuery by remember { mutableStateOf("") }
    var shuffledEsotericFeatures by remember { mutableStateOf(MoreFeaturesInteractive.list.shuffled()) }

    fun shuffleEsotericFeatures(keepFeature: InteractiveFeature? = null) {
        val allTools = MoreFeaturesInteractive.list
        val currentList = shuffledEsotericFeatures
        if (keepFeature == null) {
            shuffledEsotericFeatures = allTools.shuffled()
        } else {
            val keepIndex = currentList.indexOf(keepFeature)
            if (keepIndex == -1 || keepIndex >= allTools.size) {
                shuffledEsotericFeatures = allTools.shuffled()
            } else {
                val otherFeatures = allTools.filter { it != keepFeature }.shuffled().toMutableList()
                val newList = mutableListOf<InteractiveFeature>()
                for (i in allTools.indices) {
                    if (i == keepIndex) {
                        newList.add(keepFeature)
                    } else {
                        newList.add(otherFeatures.removeAt(0))
                    }
                }
                shuffledEsotericFeatures = newList
            }
        }
    }

    var firstDrawerOpenTrigger by remember { mutableStateOf(true) }

    LaunchedEffect(isRightDrawerOpen) {
        if (firstDrawerOpenTrigger) {
            firstDrawerOpenTrigger = false
            shuffleEsotericFeatures(null)
        } else {
            GlobalAppState.refreshColors()
            shuffleEsotericFeatures(null)
        }
    }

    var prevSelectedFeature by remember { mutableStateOf<InteractiveFeature?>(null) }

    LaunchedEffect(selectedFeature) {
        if (selectedFeature != prevSelectedFeature) {
            GlobalAppState.refreshColors()
            if (selectedFeature != null) {
                shuffleEsotericFeatures(selectedFeature)
            } else {
                shuffleEsotericFeatures(prevSelectedFeature)
            }
            prevSelectedFeature = selectedFeature
        }
    }


    val drawerScreens = remember {
        mutableStateOf(
            listOf(
                Screen.WordSearch, Screen.Sudoku, Screen.PacketSweeper,
                Screen.Admin, Screen.Telemetry, Screen.Grafana,
                Screen.About, Screen.Dev,
                Screen.Settings, Screen.DevOps, Screen.FinOps, Screen.Splunk,
                Screen.Ansible, Screen.B2BSaaS, Screen.Chaos, Screen.Pizza,
                Screen.HR, Screen.Lawyer, Screen.Marketing, Screen.Coffee,
                Screen.Weather, Screen.Stock, Screen.Astrology, Screen.History,
                Screen.Secret, Screen.BugTracker, Screen.Support, Screen.Compliance,
                Screen.Doc, Screen.Feedback, Screen.Sales, Screen.Infra,
                Screen.Database, Screen.ApiDocs,
                Screen.Void, Screen.QuantumCat
            )
        )
    }

    var drawerFonts by remember {
        mutableStateOf(drawerScreens.value.associate { it.route to GlobalAppState.getRandomFont() })
    }

    fun randomizeScreens() {
        val topList = listOf(
            Screen.WordSearch, Screen.Sudoku, Screen.PacketSweeper,
            Screen.Admin, Screen.Telemetry, Screen.Grafana,
            Screen.About, Screen.Dev
        )
        val bottom2 = listOf(Screen.Void, Screen.QuantumCat)
        val others = listOf(
            Screen.Settings, Screen.DevOps, Screen.FinOps, Screen.Splunk,
            Screen.Ansible, Screen.B2BSaaS, Screen.Chaos, Screen.Pizza,
            Screen.HR, Screen.Lawyer, Screen.Marketing, Screen.Coffee,
            Screen.Weather, Screen.Stock, Screen.Astrology, Screen.History,
            Screen.Secret, Screen.BugTracker, Screen.Support, Screen.Compliance,
            Screen.Doc, Screen.Feedback, Screen.Sales, Screen.Infra,
            Screen.Database, Screen.ApiDocs
        ).shuffled()
        val combined = topList + others + bottom2
        drawerScreens.value = combined
        drawerFonts = combined.associate { it.route to GlobalAppState.getRandomFont() }
    }
    
    LaunchedEffect(Unit) {
        GlobalAppState.refreshColors()
        randomizeScreens()
    }
    
    val bgColor = if (isAccessible) Color.White else GlobalAppState.currentBgColor.value
    val navColor = if (isAccessible) Color.LightGray else GlobalAppState.currentNavColor.value
    val textColor = if (isAccessible) Color.Black else GlobalAppState.currentTextColor.value
    val navTextColor = if (isAccessible) Color.Black else GlobalAppState.currentNavTextColor.value

    // Hardware / gesture back closes sub-drawer -> right drawer -> left drawer
    PlatformBackHandler(
        enabled = selectedFeature != null || isRightDrawerOpen || isLeftDrawerOpen
    ) {
        when {
            selectedFeature != null -> selectedFeature = null
            isRightDrawerOpen -> {
                isRightDrawerOpen = false
                toolSearchQuery = ""
            }
            isLeftDrawerOpen -> isLeftDrawerOpen = false
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isInShell = currentRoute == Screen.IPv5Shell.route

    MaterialTheme(
        colors = MaterialTheme.colors.copy(
            background = bgColor,
            surface = navColor,
            primary = textColor,
            onBackground = textColor,
            onSurface = textColor
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    Surface(color = navColor, elevation = AppBarDefaults.TopAppBarElevation) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(56.dp)
                                .padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { isLeftDrawerOpen = true }) {
                                Icon(Icons.Default.Menu, contentDescription = "menu", tint = navTextColor)
                            }
                            Text(
                                text = if (isIpv7) "ipv5 chaos" else "ipv5",
                                color = navTextColor,
                                style = MaterialTheme.typography.h6,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isInShell) navTextColor else Color.Transparent,
                                    border = BorderStroke(1.dp, navTextColor.copy(alpha = 0.85f)),
                                    modifier = Modifier.clickable {
                                        isLeftDrawerOpen = false
                                        isRightDrawerOpen = false
                                        selectedFeature = null
                                        if (isInShell) {
                                            navController.popBackStack()
                                        } else {
                                            navController.navigate(Screen.IPv5Shell.route) {
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        text = "ipv5 shell",
                                        color = if (isInShell) navColor else navTextColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            TextButton(
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                onClick = {
                                    val wasAccessible = GlobalAppState.accessibilityMode.value
                                    GlobalAppState.accessibilityMode.value = !wasAccessible
                                    GlobalAppState.refreshColors()
                                    randomizeScreens()
                                }
                            ) {
                                Text(
                                    if (GlobalAppState.accessibilityMode.value) "accessibility mode on" else "accessibility mode off",
                                    color = navTextColor,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!isInShell) {
                        Surface(color = navColor, elevation = BottomNavigationDefaults.Elevation) {
                            BottomNavigation(
                                backgroundColor = Color.Transparent,
                                contentColor = navTextColor,
                                elevation = 0.dp,
                                modifier = Modifier.navigationBarsPadding()
                            ) {
                                val screens = listOf(Screen.Dashboard, Screen.Security, Screen.Predictor, Screen.Ping, Screen.DNS, Screen.IPv7, Screen.More)
                                
                                screens.forEach { screen ->
                                    val isSelected = if (screen == Screen.More) isRightDrawerOpen else currentRoute == screen.route
                                    BottomNavigationItem(
                                        icon = screen.icon,
                                        label = {
                                            Text(
                                                screen.label,
                                                fontFamily = if (isIpv7) FontFamily.Cursive else FontFamily.Default,
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Clip
                                            )
                                        },
                                        selected = isSelected,
                                        selectedContentColor = navTextColor,
                                        unselectedContentColor = navTextColor.copy(alpha = 0.65f),
                                        onClick = {
                                            scope.launch {
                                                if (isIpv7) delay(2000)
                                                if (screen == Screen.More) {
                                                    isRightDrawerOpen = true
                                                } else {
                                                    navController.navigate(screen.route) {
                                                        popUpTo(Screen.Dashboard.route)
                                                        launchSingleTop = true
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val contentOffset = remember { Animatable(0f) }
                LaunchedEffect(isIpv7) {
                    if (isIpv7) {
                        while(true) {
                            contentOffset.animateTo(15f, animationSpec = tween(10000))
                            contentOffset.animateTo(-15f, animationSpec = tween(10000))
                        }
                    } else {
                        contentOffset.animateTo(0f)
                    }
                }
                Box(modifier = Modifier.padding(innerPadding).fillMaxSize().offset(y = contentOffset.value.dp).background(color = bgColor)) {
                    NavHost(navController, startDestination = Screen.Dashboard.route) {
                        composable(Screen.Dashboard.route) { DashboardScreen() }
                        composable(Screen.Security.route) { SecurityScreen() }
                        composable(Screen.Predictor.route) { PredictorScreen() }
                        composable(Screen.Ping.route) { PingScreen() }
                        composable(Screen.DNS.route) { DnsScreen() }
                        composable(Screen.IPv7.route) { Ipv7Screen() }
                        composable(Screen.More.route) { MoreFeaturesScreen() }
                        
                        composable(Screen.About.route) { AboutScreen() }
                        composable(Screen.Settings.route) { SettingsScreen() }
                        composable(Screen.Admin.route) { AdminScreen() }
                        composable(Screen.Dev.route) { DevScreen() }
                        
                        composable(Screen.DevOps.route) { DevOpsPanel() }
                        composable(Screen.FinOps.route) { FinOpsPanel() }
                        composable(Screen.Splunk.route) { SplunkPanel() }
                        composable(Screen.Grafana.route) { GrafanaPanel() }
                        composable(Screen.Ansible.route) { AnsiblePanel() }
                        composable(Screen.B2BSaaS.route) { B2BSaaSPanel() }
                        composable(Screen.Chaos.route) { ChaosPanel() }
                        composable(Screen.Pizza.route) { PizzaTrackerPanel() }
                        composable(Screen.HR.route) { HRPanel() }
                        composable(Screen.Lawyer.route) { LawyerPanel() }
                        composable(Screen.Marketing.route) { MarketingPanel() }
                        composable(Screen.Coffee.route) { CoffeePanel() }
                        composable(Screen.Weather.route) { WeatherPanel() }
                        composable(Screen.Stock.route) { StockPanel() }
                        composable(Screen.Astrology.route) { AstrologyPanel() }
                        composable(Screen.History.route) { HistoryPanel() }
                        composable(Screen.Secret.route) { SecretPanel() }
                        composable(Screen.BugTracker.route) { BugTrackerPanel() }
                        composable(Screen.Support.route) { SupportPanel() }
                        composable(Screen.Compliance.route) { CompliancePanel() }
                        composable(Screen.Doc.route) { DocPanel() }
                        composable(Screen.Feedback.route) { FeedbackPanel() }
                        composable(Screen.Sales.route) { SalesPanel() }
                        composable(Screen.Infra.route) { InfraPanel() }
                        composable(Screen.Database.route) { DatabasePanel() }
                        composable(Screen.ApiDocs.route) { ApiDocsPanel() }
                        composable(Screen.Telemetry.route) { TelemetryPanel() }
                        composable(Screen.Void.route) { VoidPanel() }
                        composable(Screen.QuantumCat.route) { QuantumCatPanel() }
                        composable(Screen.WordSearch.route) { WordSearchPanel() }
                        composable(Screen.Sudoku.route) { SudokuPanel() }
                        composable(Screen.PacketSweeper.route) { PacketSweeperPanel() }
                        composable(Screen.IPv5Shell.route) { IPv5OsScreen() }
                    }
                }
            }

            // Sliding Left Drawer (replaces Material 1 ModalDrawer to avoid 21:9 landscape anchor-snap bug)
            AnimatedVisibility(
                visible = isLeftDrawerOpen,
                enter = fadeIn(animationSpec = tween(220)),
                exit = fadeOut(animationSpec = tween(220))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { isLeftDrawerOpen = false }
                )
            }
            AnimatedVisibility(
                visible = isLeftDrawerOpen,
                enter = slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(250)),
                exit = slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(250))
            ) {
                Surface(
                    color = bgColor,
                    elevation = 16.dp,
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.82f)
                        .widthIn(max = 320.dp)
                        .clickable(enabled = false) {}
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "systems and as operations",
                                style = MaterialTheme.typography.h6,
                                color = textColor,
                                fontFamily = if (isIpv7) FontFamily.Cursive else FontFamily.Default,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { isLeftDrawerOpen = false }) {
                                Icon(Icons.Default.Close, contentDescription = "close menu", tint = textColor)
                            }
                        }
                        Divider(color = textColor.copy(alpha = 0.2f))

                        LazyColumn {
                            items(drawerScreens.value, key = { it.route }) { screen ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            scope.launch {
                                                if (isIpv7) delay(2000)
                                                navController.navigate(screen.route) {
                                                    popUpTo(Screen.Dashboard.route)
                                                    launchSingleTop = true
                                                }
                                                isLeftDrawerOpen = false
                                            }
                                        }
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompositionLocalProvider(LocalContentColor provides textColor) {
                                        screen.icon()
                                    }
                                    Spacer(Modifier.width(32.dp))
                                    Text(
                                        screen.label,
                                        color = textColor,
                                        fontFamily = if (isAccessible) FontFamily.Default else (drawerFonts[screen.route] ?: FontFamily.Default)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sliding Right Drawer (Full Screen Width)
            AnimatedVisibility(
                visible = isRightDrawerOpen,
                enter = slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(300)),
                exit = slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(300))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(color = bgColor)
                        .clickable(enabled = false) {} // block clicks below
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                isRightDrawerOpen = false
                                toolSearchQuery = ""
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "close", tint = textColor)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "esoteric toolset (${MoreFeaturesInteractive.list.size})",
                                style = MaterialTheme.typography.h6,
                                color = textColor,
                                fontFamily = if (isIpv7) FontFamily.Cursive else FontFamily.Default,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    selectedFeature = MoreFeaturesInteractive.list.random()
                                }
                            ) {
                                Text("🎲 random", color = textColor, fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedTextField(
                            value = toolSearchQuery,
                            onValueChange = { toolSearchQuery = it },
                            placeholder = { Text("filter tools...", color = textColor.copy(alpha = 0.6f)) },
                            singleLine = true,
                            colors = TextFieldDefaults.outlinedTextFieldColors(
                                textColor = textColor,
                                focusedBorderColor = textColor,
                                unfocusedBorderColor = textColor.copy(alpha = 0.4f),
                                cursorColor = textColor
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Divider(color = textColor.copy(alpha = 0.2f))
                        val filteredFeatures = remember(shuffledEsotericFeatures, toolSearchQuery) {
                            val q = toolSearchQuery.trim().lowercase()
                            if (q.isEmpty()) shuffledEsotericFeatures
                            else shuffledEsotericFeatures.filter {
                                it.name.contains(q) || it.description.contains(q)
                            }
                        }
                        LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            items(filteredFeatures, key = { it.name }) { feature ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                        .clickable {
                                            selectedFeature = feature
                                        },
                                    elevation = 4.dp,
                                    backgroundColor = navColor
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            feature.name,
                                            fontWeight = FontWeight.Bold,
                                            color = navTextColor,
                                            fontFamily = if (isIpv7) FontFamily.Monospace else FontFamily.Default
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            feature.description,
                                            style = MaterialTheme.typography.body2,
                                            color = navTextColor.copy(alpha = 0.85f),
                                            fontFamily = if (isIpv7) FontFamily.Cursive else FontFamily.Default
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sliding Custom Sub-Drawer (Slide-Up Bottom Sheet Panel)
            AnimatedVisibility(
                visible = selectedFeature != null,
                enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)),
                exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor)
                        .clickable(enabled = false) {} // block clicks below
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(navColor)
                                .statusBarsPadding()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { selectedFeature = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "back", tint = navTextColor)
                            }
                            Spacer(Modifier.width(16.dp))
                            Text(
                                selectedFeature?.name ?: "",
                                style = MaterialTheme.typography.h6,
                                color = navTextColor,
                                fontFamily = if (isIpv7) FontFamily.Cursive else FontFamily.Default
                            )
                        }
                        Divider(color = textColor.copy(alpha = 0.2f))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            selectedFeature?.content?.invoke()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val isAccessible = GlobalAppState.accessibilityMode.value
    val fontFamily = if (isIpv7) FontFamily.Monospace else FontFamily.Default
    val titleFont = if (isIpv7) FontFamily.Cursive else FontFamily.Default
    
    var ip by remember { mutableStateOf(IPv5Address.random()) }
    var ipv7Address by remember { mutableStateOf(IPv5Address.randomIPv7()) }
    var realIpv4 by remember { mutableStateOf("fetching...") }
    var realIpv6 by remember { mutableStateOf("fetching...") }
    var selectedSign by remember { mutableStateOf("aries") }
    var astrologicalIp by remember { mutableStateOf("") }
    var quantumState by remember { mutableStateOf("superposition") }
    var cloudDensity by remember { mutableStateOf(Random.nextInt(0, 100)) }
    var copiedNotice by remember { mutableStateOf("") }
    var telemetry by remember { mutableStateOf(getDeviceTelemetry()) }
    val sensors by rememberLiveSensorReadings(enabled = true)
    var lastShakeMs by remember { mutableStateOf(0L) }
    var isVerifying by remember { mutableStateOf(false) }
    val verificationLogs = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val navTextColor = if (isAccessible) Color.Black else GlobalAppState.currentNavTextColor.value

    // Shake phone to re-polarize quantum field!
    LaunchedEffect(sensors.accelMagnitude) {
        val mag = sensors.accelMagnitude ?: return@LaunchedEffect
        val now = currentTimeMillis()
        if (mag > 21f && now - lastShakeMs > 1200L) {
            lastShakeMs = now
            ip = IPv5Address.random()
            cloudDensity = Random.nextInt(0, 100)
            if (isIpv7) ipv7Address = IPv5Address.randomIPv7()
            telemetry = getDeviceTelemetry()
            if (!isAccessible) GlobalAppState.refreshColors()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            copiedNotice = "quantum shake detected! field re-polarized"
        }
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            val v4Deferred = async { fetchIp(false) }
            val v6Deferred = async { fetchIp(true) }
            realIpv4 = v4Deferred.await()
            realIpv6 = v6Deferred.await()
        }
        while(true) {
            delay(2000)
            quantumState = listOf("alive", "dead", "both", "missing").random()
        }
    }

    LaunchedEffect(copiedNotice) {
        if (copiedNotice.isNotEmpty()) {
            delay(1800)
            copiedNotice = ""
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("ipv5 dashboard", style = MaterialTheme.typography.h3, fontFamily = titleFont, color = if(isAccessible) Color.Black else if(isIpv7) Color.Cyan else Color.Unspecified)
        Spacer(Modifier.height(16.dp))
        
        Text("quantum packet state: $quantumState", color = if(isAccessible) Color.Black else Color.Magenta, fontWeight = FontWeight.Bold, fontFamily = fontFamily)
        val envParts = buildList {
            sensors.pressureHpa?.let { add("${it.toInt()} hpa") }
            sensors.ambientLightLux?.let { add("${it.toInt()} lux") }
            sensors.magneticFluxUt?.let { add("${it.toInt()} µt") }
        }
        val envLine = if (envParts.isNotEmpty()) {
            "live sensors: ${envParts.joinToString(" | ")} | cloud: ${cloudDensity}%"
        } else {
            "local cloud density: ${cloudDensity}% (routing impact: high)"
        }
        Text(envLine, style = MaterialTheme.typography.caption, fontFamily = fontFamily)
        
        Spacer(Modifier.height(16.dp))
        Text("legacy protocols:", style = MaterialTheme.typography.h6, fontFamily = fontFamily)
        Text("ipv3 (deprecated): 192.168.1.???", color = Color.Gray, fontFamily = fontFamily, fontWeight = FontWeight.Bold)
        Text("ipv4 (boring): $realIpv4", color = if(isAccessible) Color.Black else if(isIpv7) Color.Green else Color.Gray, fontFamily = fontFamily)
        Text("ipv6 (try-hard): $realIpv6", color = if(isAccessible) Color.Black else if(isIpv7) Color.Red else Color.Gray, fontFamily = fontFamily)

        if (isIpv7) {
            Spacer(Modifier.height(8.dp))
            Text(
                "ipv7 (premium): $ipv7Address",
                color = if(isAccessible) Color.Black else Color.Yellow,
                fontFamily = fontFamily,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clickable {
                    clipboardManager.setText(AnnotatedString(ipv7Address))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    copiedNotice = "copied ipv7 address!"
                }
            )
        }

        Spacer(Modifier.height(32.dp))
        Text("current dynamic ipv5 (tap to copy):", style = MaterialTheme.typography.h6, fontFamily = fontFamily)
        Card(
            elevation = if(isIpv7) 24.dp else 4.dp, 
            modifier = Modifier
                .padding(16.dp)
                .clickable {
                    val addr = ip.octets.joinToString(".")
                    clipboardManager.setText(AnnotatedString(addr))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    copiedNotice = "copied $addr"
                }, 
            backgroundColor = if(isIpv7) Color.Black else MaterialTheme.colors.surface
        ) {
            Text(
                ip.octets.joinToString("."),
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.h5,
                color = if(isIpv7) Color.Yellow else navTextColor,
                fontFamily = fontFamily
            )
        }
        if (copiedNotice.isNotEmpty()) {
            Text(copiedNotice, style = MaterialTheme.typography.caption, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold, fontFamily = fontFamily)
            Spacer(Modifier.height(4.dp))
        }
        val realVolt = telemetry.batteryVoltageMv?.let { "${it}mv" } ?: "${ip.fluxCapacitorState.toString().take(5)}v"
        val realTemp = telemetry.batteryTempC?.let { " | ${it}°c" } ?: ""
        Text(
            "flux: $realVolt$realTemp | power: ${telemetry.chargingSource} | qei: ${ip.quantumEntanglementIndex}",
            style = MaterialTheme.typography.caption,
            fontFamily = fontFamily,
            color = if(isAccessible) Color.Black else Color.Gray,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Button(
            onClick = { 
                ip = IPv5Address.random()
                cloudDensity = Random.nextInt(0, 100)
                telemetry = getDeviceTelemetry()
                if (isIpv7) ipv7Address = IPv5Address.randomIPv7()
            },
            colors = ButtonDefaults.buttonColors(backgroundColor = if(isIpv7) Color.Red else Color(0xFF6200EE))
        ) {
            Text("re-polarize quantum field", fontFamily = fontFamily, color = Color.White)
        }
        Text("tip: shake phone to re-polarize", style = MaterialTheme.typography.caption, fontFamily = fontFamily, color = if(isAccessible) Color.Black else Color.Gray)
        Spacer(Modifier.height(16.dp))
        Text("ipv5 protocol status: ${if (isIpv7) "mind blown" else "hyper-active"}", color = if(isIpv7) Color.Blue else Color(0xFF4CAF50), fontSize = if(isIpv7) 24.sp else 16.sp, fontFamily = titleFont)
        
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                scope.launch {
                    isVerifying = true
                    verificationLogs.clear()
                    
                    verificationLogs.add("counting octets...")
                    delay(600)
                    
                    val isQuantumException = Random.nextInt(100) < 15
                    
                    verificationLogs.add("found one octet...")
                    delay(600)
                    
                    verificationLogs.add("found two octets...")
                    delay(600)
                    
                    verificationLogs.add("found three octets...")
                    delay(600)
                    
                    verificationLogs.add("found four octets...")
                    delay(600)
                    
                    if (isQuantumException) {
                        verificationLogs.add("error: under close observation, octet 5 behaved as a wave and temporarily disappeared. please do not look directly at the screen.")
                    } else {
                        verificationLogs.add("found five octets...")
                        delay(600)
                        
                        verificationLogs.add("yes six...")
                        delay(600)
                        
                        verificationLogs.add("seven...")
                        delay(600)
                        
                        verificationLogs.add("verdict: mathematically superior to ipv4 by exactly 25%.")
                    }
                    isVerifying = false
                }
            },
            enabled = !isVerifying,
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF009688))
        ) {
            Text(if (isVerifying) "verifying..." else "verify octet count", fontFamily = fontFamily, color = Color.White)
        }
        
        if (verificationLogs.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(color = if (isAccessible) Color.Transparent else Color(0x1A009688))
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                verificationLogs.forEach { log ->
                    Text(
                        log,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = if (log.startsWith("error")) Color.Red else if (isAccessible) Color.Black else Color(0xFF00796B),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
        
        Spacer(Modifier.height(32.dp))
        Divider()
        Text("astrological ip allocation", style = MaterialTheme.typography.h6, fontFamily = fontFamily)
        val signs = listOf("aries", "taurus", "gemini", "cancer", "leo", "virgo", "libra", "scorpio", "sagittarius", "capricorn", "aquarius", "pisces")
        var expanded by remember { mutableStateOf(false) }
        Box {
            Button(
                onClick = { expanded = true },
                colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF6200EE))
            ) { 
                Text(selectedSign, color = Color.White) 
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                signs.forEach { sign ->
                    DropdownMenuItem(onClick = { 
                        selectedSign = sign
                        expanded = false
                        astrologicalIp = IPv5Utilities.getAstrologicalIp(sign)
                    }) { Text(sign) }
                }
            }
        }
        if (astrologicalIp.isNotEmpty()) {
            Text("your astral ip: $astrologicalIp", color = Color(0xFF9C27B0), fontWeight = FontWeight.Bold, fontFamily = fontFamily)
        }
    }
}

@Composable
fun SecurityScreen() {
    var mac by remember { mutableStateOf("00:1A:2B:3C:4D:5E") }
    var ipv5 by remember { mutableStateOf(IPv5Address.random()) }
    var entangled by remember { mutableStateOf("") }
    var culinaryMac by remember { mutableStateOf("") }
    var tinFoilMode by remember { mutableStateOf(false) }
    var bluetoothStatus by remember { mutableStateOf("ready") }
    var macCopied by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val isAccessible = GlobalAppState.accessibilityMode.value
    val fontFamily = if (isIpv7) FontFamily.Monospace else FontFamily.Default
 
    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("mac entanglement", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Text("xor security for the modern age.", style = MaterialTheme.typography.caption, fontFamily = fontFamily)
        Spacer(Modifier.height(16.dp))
        
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("tin foil hat protection", modifier = Modifier.weight(1f))
            Switch(checked = tinFoilMode, onCheckedChange = { tinFoilMode = it })
        }
        
        Spacer(Modifier.height(8.dp))
        TextField(value = mac, onValueChange = { mac = it }, label = { Text("device mac address") })
        Spacer(Modifier.height(8.dp))
        
        Box(modifier = if(tinFoilMode) Modifier.background(color = Color.LightGray).padding(8.dp) else Modifier) {
            Text("base ipv5: ${ipv5}", fontFamily = fontFamily)
        }
        
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { 
                val mathResult = IPv5Utilities.evaluateSimpleMath(mac)
                if (mathResult != null) {
                    entangled = "00:00:00:00:00:" + mathResult.toString(16).uppercase().padStart(2, '0')
                } else {
                    entangled = IPv5Utilities.entangleMac(ipv5, mac) 
                }
            },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF6200EE))
        ) {
            Text("entangle security", fontFamily = fontFamily, color = Color.White)
        }
        
        if (entangled.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("entangled ipv5 address (tap to copy):", style = MaterialTheme.typography.h6, fontFamily = fontFamily)
            Text(
                entangled,
                color = if(isAccessible) Color.Black else if(isIpv7) Color.White else Color.Magenta,
                style = MaterialTheme.typography.h5,
                fontFamily = fontFamily,
                modifier = Modifier
                    .background(color = if(isAccessible) Color.Transparent else if(isIpv7) Color.Black else Color.Transparent)
                    .clickable {
                        clipboardManager.setText(AnnotatedString(entangled))
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        macCopied = true
                    }
            )
            if (macCopied) {
                Text("copied entangled mac!", style = MaterialTheme.typography.caption, color = Color(0xFF4CAF50), fontFamily = fontFamily)
            }
        }
        
        Spacer(Modifier.height(32.dp))
        Divider()
        Text("experimental security", style = MaterialTheme.typography.h6, fontFamily = fontFamily)
        
        Button(
            onClick = { culinaryMac = IPv5Utilities.scrambleMacCulinary(mac) },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF4CAF50))
        ) {
            Text("hash mac with chicken noodle soup", fontFamily = fontFamily, color = Color.White)
        }
        if (culinaryMac.isNotEmpty()) {
            Text("culinary hash: $culinaryMac", color = Color(0xFF4CAF50), fontFamily = fontFamily)
        }
        
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { 
                bluetoothStatus = "translating bluetooth signals to ipv5..."
                // Mock delay logic could go here
            },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF2196F3))
        ) {
            Text("translate bluetooth to ipv5 node", fontFamily = fontFamily, color = Color.White)
        }
        Text("bluetooth status: $bluetoothStatus", style = MaterialTheme.typography.caption, fontFamily = fontFamily)
    }
}

@Composable
fun PredictorScreen() {
    var battery by remember { mutableStateOf(getBatteryLevel() ?: 42) }
    var batterySource by remember { mutableStateOf(if (getBatteryLevel() != null) "live device battery" else "simulated") }
    var port by remember { mutableStateOf(0) }
    var teaReading by remember { mutableStateOf("") }
    var tunnelingPort by remember { mutableStateOf(0) }
    var isTunneling by remember { mutableStateOf(false) }
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val isAccessible = GlobalAppState.accessibilityMode.value
    val fontFamily = if (isIpv7) FontFamily.Monospace else FontFamily.Default

    LaunchedEffect(isTunneling) {
        if (isTunneling) {
            while (isTunneling) {
                tunnelingPort = Random.nextInt(1024, 65535)
                delay(50)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("dynamic port predictor", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Text("ports determined by energy levels.", style = MaterialTheme.typography.caption, fontFamily = fontFamily)
        Spacer(Modifier.height(16.dp))
        Text("battery ($batterySource): ${battery}%", fontFamily = fontFamily)
        Slider(
            value = battery.toFloat(),
            onValueChange = {
                battery = it.toInt()
                batterySource = "manual override"
            },
            valueRange = 0f..100f
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { port = IPv5Utilities.predictPort(battery) },
                colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF6200EE))
            ) {
                Text("predict active port", fontFamily = fontFamily, color = Color.White)
            }
            Button(
                onClick = {
                    val live = getBatteryLevel()
                    if (live != null) {
                        battery = live
                        batterySource = "live device battery"
                    } else {
                        batterySource = "sensor unavailable (simulated)"
                    }
                },
                colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF009688))
            ) {
                Text("sync real battery", fontFamily = fontFamily, color = Color.White)
            }
        }
        if (port != 0) {
            Text("suggested port: $port", style = MaterialTheme.typography.h5, color = if(isAccessible) Color.Black else if(isIpv7) Color.Red else Color(0xFF4CAF50), fontFamily = fontFamily)
        }
        
        Spacer(Modifier.height(32.dp))
        Divider()
        Text("esoteric port methods", style = MaterialTheme.typography.h6, fontFamily = fontFamily)
        
        Button(
            onClick = { teaReading = IPv5Utilities.getTeaLeafReading() },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF795548))
        ) {
            Text("divinate port via tea leaves", fontFamily = fontFamily, color = Color.White)
        }
        if (teaReading.isNotEmpty()) {
            Text("the leaves say: $teaReading", color = Color(0xFF795548), fontFamily = fontFamily)
            Text("recommended port: ${Random.nextInt(1, 1024)}", fontWeight = FontWeight.Bold, fontFamily = fontFamily)
        }
        
        Spacer(Modifier.height(16.dp))
        Text("quantum tunneling port: ${if (tunnelingPort == 0) "---" else tunnelingPort}", style = MaterialTheme.typography.h5, fontFamily = fontFamily)
        Button(
            onClick = { 
                if (isTunneling) {
                    isTunneling = false
                } else {
                    isTunneling = true
                }
            },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF9C27B0))
        ) {
            Text(if (isTunneling) "collapse wavefunction" else "begin quantum tunneling", fontFamily = fontFamily, color = Color.White)
        }
    }
}

private data class PingEntry(val display: String, val realMs: Long? = null)

@Composable
fun PingScreen() {
    var host by remember { mutableStateOf("127.0.0.1") }
    val results = remember { mutableStateListOf<PingEntry>() }
    var pinging by remember { mutableStateOf(false) }
    var paranormalMode by remember { mutableStateOf(false) }
    var pigeonMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val fontFamily = if (isIpv7) FontFamily.Monospace else FontFamily.Default

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("boomerang ping", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Text("routes localhost through the moon for accuracy.", style = MaterialTheme.typography.caption, fontFamily = fontFamily)
        
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("paranormal mode", modifier = Modifier.weight(1f))
            Checkbox(checked = paranormalMode, onCheckedChange = { paranormalMode = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("carrier pigeon mode", modifier = Modifier.weight(1f))
            Checkbox(checked = pigeonMode, onCheckedChange = { pigeonMode = it })
        }
        
        TextField(value = host, onValueChange = { host = it }, label = { Text("target host") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                scope.launch {
                    pinging = true
                    results.clear()
                    val modePrefix = if(paranormalMode) "[ghost] " else if(pigeonMode) "[bird] " else ""
                    results.add(0, PingEntry("${modePrefix}pinging $host via boomerang route..."))
                    repeat(4) {
                        val realLatency = pingHost(host)
                        delay(if(isIpv7) 100 else 1000)
                        
                        if (paranormalMode) {
                            results.add(0, PingEntry("reply from the beyond: latency=${IPv5Utilities.getParanormalLatency()}", realLatency))
                        } else if (pigeonMode) {
                            results.add(0, PingEntry("pigeon at ${Random.nextInt(10, 50)}km/h. wind resistance: high. reply in ${Random.nextInt(5, 30)}s", realLatency))
                        } else if (realLatency != null) {
                            results.add(0, PingEntry("reply from $host: bytes=40 time=${realLatency * 10000}ms ttl=1", realLatency))
                        } else {
                            results.add(0, PingEntry("request timed out: the moon is currently blocked by a cloud.", null))
                        }
                    }
                    pinging = false
                }
            }, 
            enabled = !pinging,
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFFE91E63))
        ) {
            Text(if (pinging) "pinging..." else "start boomerang ping", fontFamily = fontFamily, color = Color.White)
        }
        
        Spacer(Modifier.height(16.dp))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(results) { entry ->
                Column {
                    Text(entry.display, style = MaterialTheme.typography.overline, fontFamily = fontFamily, fontSize = if(isIpv7) 14.sp else 10.sp)
                    if (entry.realMs != null) {
                        Text(
                            "actual latency: ${entry.realMs}ms (highlight to reveal secrets)", 
                            color = Color.Transparent, 
                            fontSize = 8.sp,
                            fontFamily = fontFamily
                        )
                    }
                }
            }
        }
    }
}
 
@Composable
fun DnsScreen() {
    var url by remember { mutableStateOf("google.com") }
    var logs = remember { mutableStateListOf<String>() }
    var resolving by remember { mutableStateOf(false) }
    var emojiDnsMode by remember { mutableStateOf(false) }
    var ancestralMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val isAccessible = GlobalAppState.accessibilityMode.value
    val fontFamily = if (isIpv7) FontFamily.Monospace else FontFamily.Default
 
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("slow-dns resolver", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("emoji translation", modifier = Modifier.weight(1f))
            Switch(checked = emojiDnsMode, onCheckedChange = { emojiDnsMode = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ancestral (geocities) mode", modifier = Modifier.weight(1f))
            Switch(checked = ancestralMode, onCheckedChange = { ancestralMode = it })
        }
        
        TextField(value = url, onValueChange = { url = it }, label = { Text("url to resolve") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                scope.launch {
                    resolving = true
                    logs.clear()
                    val realIp = resolveDns(url)
                    val steps = if(ancestralMode) {
                        listOf("connecting to 56k modem...", "bypassing under construction signs...", "searching the yahoo! directory...", "ancestral site located!")
                    } else {
                        listOf("contacting root servers...", "reticulating splines...", "consulting the oracle...", "waiting for carrier pigeon...", "ipv5 found!")
                    }
                    
                    for (step in steps) {
                        logs.add(if(emojiDnsMode) "🛠️ ${step}" else step)
                        delay(if(isIpv7) Random.nextLong(10, 100) else Random.nextLong(1000, 3000))
                    }
                    
                    if (emojiDnsMode) {
                        logs.add("resolution result: ${IPv5Utilities.getEmojiDns(url)}")
                    } else if (ancestralMode) {
                        logs.add("ancestral url: www.geocities.com/siliconvalley/hacker/${url.split(".")[0]}/index.html")
                    } else if (realIp != null) {
                        val antiIp = realIp.split(".").reversed().joinToString(".")
                        val hexMac = realIp.split(".").map { it.toIntOrNull()?.toString(16)?.uppercase()?.padStart(2, '0') ?: "00" }.joinToString(":")
                        logs.add("resolved anti-ip: $antiIp")
                        logs.add("discovered mac address: $hexMac")
                    } else {
                        logs.add("resolution failed: carrier pigeon lost at sea.")
                    }
                    resolving = false
                }
            }, 
            enabled = !resolving,
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFFFF9800))
        ) {
            Text(if (resolving) "resolving..." else "resolve url", fontFamily = fontFamily, color = Color.White)
        }
        
        Spacer(Modifier.height(16.dp))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(logs) { log ->
                Text("> $log", style = MaterialTheme.typography.overline, fontFamily = fontFamily, fontSize = if(isIpv7) 16.sp else 10.sp, color = if(isAccessible) Color.Black else if(isIpv7) Color.White else Color.Unspecified)
            }
        }
    }
}

@Composable
fun Ipv7Screen() {
    val isIpv7 = GlobalAppState.ipv7Mode.value
    
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ipv7 premium", style = MaterialTheme.typography.h2, fontFamily = if(isIpv7) FontFamily.Monospace else FontFamily.Default, color = if(isIpv7) Color.White else Color.Unspecified)
            Text("9-octet base64 addresses", style = MaterialTheme.typography.h5, color = if(isIpv7) Color.Yellow else Color.Unspecified)
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    GlobalAppState.ipv7Mode.value = !GlobalAppState.ipv7Mode.value
                    GlobalAppState.refreshColors()
                },
                colors = ButtonDefaults.buttonColors(backgroundColor = if(isIpv7) Color.Green else Color(0xFF6200EE))
            ) {
                Text(if(isIpv7) "deactivate chaos" else "unleash ipv7 chaos", color = Color.White)
            }
        }
    }
}

@Composable
fun AboutScreen() {
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val fontFamily = if (isIpv7) FontFamily.Monospace else FontFamily.Default
    
    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("About IPv5", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Spacer(Modifier.height(16.dp))
        Text(
            "IPv5 is the networking protocol nobody asked for. Four was already taken, six felt like showing off, and five sits right in the sweet spot until IPv7 shows up and ruins everything.",
            fontFamily = fontFamily
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Built by a crew of heavily caffeinated octopuses, IPv5 leans on quantum-entangled MAC addresses and battery-powered port guessing to keep your packets roughly where you meant to send them.",
            fontFamily = fontFamily
        )
        Spacer(Modifier.height(16.dp))
        Text("Release: 1.2.0 (Build 9) | Protocol: 0.5.7-beta (Bleeding Edge)", fontWeight = FontWeight.Bold, fontFamily = fontFamily)
        
        Spacer(Modifier.height(32.dp))
        Divider()
        Text("The Esoteric History of Proto-IPv5 Systems", style = MaterialTheme.typography.h6, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Spacer(Modifier.height(12.dp))
        
        Text(
            "Phase 1: The MGH Era (1966-1968)",
            fontWeight = FontWeight.Bold,
            fontFamily = fontFamily,
            color = if(isIpv7) Color.Yellow else Color.Unspecified
        )
        Text(
            "Back in 1966, G. Octo Barnett and his group at the MGH Laboratory of Computer Science built MUMPS (Massachusetts General Hospital Utility Multi-Programming System). They put disk-based sparse trees called ^Globals right at the center of the language, letting hospital code stash deeply nested records in a single subscripted string.",
            fontFamily = fontFamily,
            style = MaterialTheme.typography.body2
        )
        
        Spacer(Modifier.height(12.dp))
        Text(
            "Phase 2: The MIIS Schism (1969-1972)",
            fontWeight = FontWeight.Bold,
            fontFamily = fontFamily,
            color = if(isIpv7) Color.Yellow else Color.Unspecified
        )
        Text(
            "By 1969, Neil Pappalardo and Curt Marble spun off into MIIS (Meditech Interpretive Information System) for the DEC PDP-11. MIIS ran straight on the bare hardware and treated the whole disk platter like one giant MUMPS global.\n\nIt also used ASCII 127 (the Delete character) for boolean True and an empty string for False, which meant every true statement looked like the machine was asking to erase itself.",
            fontFamily = fontFamily,
            style = MaterialTheme.typography.body2
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "Phase 3: The Secret IPv5 Pre-Scoping (1974)",
            fontWeight = FontWeight.Bold,
            fontFamily = fontFamily,
            color = if(isIpv7) Color.Yellow else Color.Unspecified
        )
        Text(
            "Legend has it a basement lab in Boston tried linking MIIS boxes over 'MIIS-Net' in 1974 by clocking a PDP-11 at 14.318 MHz and pushing three-octet packets called IPv5-Alpha. The experiment supposedly started guessing keystrokes ahead of time, so somebody buried the tapes under a pile of punch cards until 2026.",
            fontFamily = fontFamily,
            style = MaterialTheme.typography.body2
        )
        
        Spacer(Modifier.height(12.dp))
        Text(
            "Phase 4: The MAGIC and NPR Dark Ages",
            fontWeight = FontWeight.Bold,
            fontFamily = fontFamily,
            color = if(isIpv7) Color.Yellow else Color.Unspecified
        )
        Text(
            "MIIS eventually gave way to MAGIC in 1982, and later NPR (Non-Procedural Representation), a report writer with a reputation for working great on Wednesdays and mysteriously sulking on Tuesdays.",
            fontFamily = fontFamily,
            style = MaterialTheme.typography.body2
        )

        Spacer(Modifier.height(32.dp))
        Divider()
        Text("THE SACRED TEXTS (1000+ Lines of Pure Chaos)", style = MaterialTheme.typography.h6, fontFamily = if(isIpv7) FontFamily.Monospace else FontFamily.Default)
        Spacer(Modifier.height(8.dp))
        
        Card(
            modifier = Modifier.fillMaxWidth().height(400.dp),
            backgroundColor = if(isIpv7) Color.Black else Color.DarkGray
        ) {
            Box(modifier = Modifier.padding(8.dp).verticalScroll(rememberScrollState())) {
                Text(
                    IPv5Lore.HUGE_HISTORY,
                    color = if(isIpv7) Color.Green else Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }
        
        Spacer(Modifier.height(16.dp))
        Text("Copyright © 2026 The Chaos Foundation", style = MaterialTheme.typography.caption, fontFamily = fontFamily)
    }
}

@Composable
fun SettingsScreen() {
    val isIpv7 = GlobalAppState.ipv7Mode.value
    var quantumRouting by remember { mutableStateOf(true) }
    var bypassMainframe by remember { mutableStateOf(false) }
    var pigeonPriority by remember { mutableStateOf(true) }
    var entanglementStrength by remember { mutableStateOf(0.5f) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("System Settings", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Spacer(Modifier.height(24.dp))
        
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text("Enable Quantum Routing", modifier = Modifier.weight(1f))
            Switch(checked = quantumRouting, onCheckedChange = { quantumRouting = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text("Bypass Mainframe (Risky)", modifier = Modifier.weight(1f))
            Switch(checked = bypassMainframe, onCheckedChange = { bypassMainframe = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text("Carrier Pigeon Priority", modifier = Modifier.weight(1f))
            Switch(checked = pigeonPriority, onCheckedChange = { pigeonPriority = it })
        }
        
        Spacer(Modifier.height(16.dp))
        Text("Quantum Entanglement Strength: ${(entanglementStrength * 100).toInt()}%")
        Slider(value = entanglementStrength, onValueChange = { entanglementStrength = it })
        
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = { 
                GlobalAppState.ipv7Mode.value = !isIpv7
                GlobalAppState.refreshColors()
            }, 
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(backgroundColor = if(isIpv7) Color.Red else Color(0xFF6200EE))
        ) {
            Text(if(isIpv7) "RESTORE SANITY" else "ACTIVATE IPv7 PROTOCOL", color = Color.White)
        }
    }
}

@Composable
fun AdminScreen() {
    val isIpv7 = GlobalAppState.ipv7Mode.value
    var ramStatus by remember { mutableStateOf("Low") }
    var load by remember { mutableStateOf(0.99f) }
    var telemetry by remember { mutableStateOf(getDeviceTelemetry()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Admin Panel", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Text("Restricted Access - Level 5 Clearance Required", color = Color.Red, style = MaterialTheme.typography.caption)
        Spacer(Modifier.height(24.dp))
        
        Text("System Load: ${(load * 10000).toInt()}%", style = MaterialTheme.typography.h6)
        LinearProgressIndicator(progress = load, modifier = Modifier.fillMaxWidth(), color = Color.Red)
        Spacer(Modifier.height(16.dp))
        
        Button(
            onClick = { 
                ramStatus = "Downloading..."
                load = 0.42f
                telemetry = getDeviceTelemetry()
                ramStatus = "RAM Downloaded (Capacity: ∞)"
            },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF2196F3))
        ) {
            Text("Download More RAM for Router", color = Color.White)
        }
        Text("RAM Status: $ramStatus", fontFamily = FontFamily.Monospace)
        Text("Real App Heap: ${telemetry.heapUsedMb} MB / ${telemetry.heapMaxMb} MB", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.caption)
        
        Spacer(Modifier.height(16.dp))
        Divider()
        Spacer(Modifier.height(12.dp))
        Text("Hardware Node: ${telemetry.model}", style = MaterialTheme.typography.body1)
        Text("CPU: ${telemetry.cpuCores} cores (${telemetry.abi})", style = MaterialTheme.typography.body1)
        Text("Display: ${telemetry.screenResolution} @ ${telemetry.refreshRateHz}Hz", style = MaterialTheme.typography.body1)
        Text("Real Uptime: ${telemetry.uptimeFormatted}", style = MaterialTheme.typography.body1)
        Text("Active Entanglements: 1,337", style = MaterialTheme.typography.body1)
        Text("Banned IPs: localhost, 127.0.0.1, ::1", style = MaterialTheme.typography.body1)
        Text("Mainframe Status: VIBRATING", style = MaterialTheme.typography.body1)
        
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { /* Do nothing */ }, 
            modifier = Modifier.fillMaxWidth(), 
            colors = ButtonDefaults.buttonColors(backgroundColor = Color.Black)
        ) {
            Text("SELF-DESTRUCT (MOCK)", color = Color.White)
        }
    }
}

@Composable
fun DevScreen() {
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val scope = rememberCoroutineScope()
    val scaffoldState = rememberScaffoldState() // Note: This is local to DevScreen, maybe use a SnackbarHostState

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Dev Tools", style = MaterialTheme.typography.h4, fontFamily = if(isIpv7) FontFamily.Cursive else FontFamily.Default)
        Spacer(Modifier.height(24.dp))
        
        Button(
            onClick = { throw NullPointerException("Chaos Mode NPE: Someone spilled coffee on the mainframe") },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(backgroundColor = Color.Red)
        ) {
            Text("Force NullPointerException", color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { 
                GlobalAppState.refreshColors()
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF673AB7))
        ) {
            Text("Vaporize Local Cache", color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { 
                if (!GlobalAppState.accessibilityMode.value) {
                    scope.launch {
                        repeat(10) {
                            GlobalAppState.refreshColors()
                            delay(100)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFFFF5722))
        ) {
            Text(
                if (GlobalAppState.accessibilityMode.value) "Solar Flare Disabled (Accessibility Mode)" else "Simulate Solar Flare Interference",
                color = Color.White
            )
        }        
        Spacer(Modifier.height(32.dp))
        Text("Developer Logs:", style = MaterialTheme.typography.h6)
        Card(modifier = Modifier.fillMaxWidth().height(200.dp), backgroundColor = Color.DarkGray) {
            LazyColumn(modifier = Modifier.padding(8.dp)) {
                item { Text("DEBUG: Reticulating splines...", color = Color.Green, fontFamily = FontFamily.Monospace) }
                item { Text("WARN: Quantum fluctuation detected in sector 7G", color = Color.Yellow, fontFamily = FontFamily.Monospace) }
                item { Text("ERROR: Pizza delivery failed (Timeout)", color = Color.Red, fontFamily = FontFamily.Monospace) }
                item { Text("DEBUG: Entangling MACs with coffee...", color = Color.Green, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

@Composable
fun MoreFeaturesScreen() {
    val isIpv7 = GlobalAppState.ipv7Mode.value
    val fontFamily = if (isIpv7) FontFamily.Cursive else FontFamily.Default
    
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("Premium Features (Quantity > Quality)", style = MaterialTheme.typography.h4, fontFamily = fontFamily)
            Spacer(modifier = Modifier.height(16.dp))
        }
        val allFeatures = listOf(
            "DNS Roulette" to MoreFeatures.dnsRoulette("example.com"),
            "Quantum Packet Loss" to (MoreFeatures.quantumPacketLoss("Hello") ?: "Dropped!"),
            "Blockchain ARP" to MoreFeatures.blockchainArp(),
            "UDP Handshake" to MoreFeatures.udpHandshake(),
            "TCP Window Breaker" to MoreFeatures.tcpWindowBreaker().toString(),
            "HTTP/0.9 Downgrade" to MoreFeatures.http09Downgrade("request").trim(),
            "BGP Roulette" to MoreFeatures.bgpRoulette(),
            "ICMP Scream" to "65535 bytes of noise sent",
            "Subnet Mask Gen" to MoreFeatures.subnetMaskGenerator(),
            "WiFi De-auth" to MoreFeatures.wifiDeauthenticator(),
            "Localhost LB" to MoreFeatures.localhostLoadBalancer(),
            "IPv4 Exhaustion" to (MoreFeatures.ipv4ExhaustionSimulator("data") ?: "Out of IPs"),
            "IPv5 Literal" to MoreFeatures.ipv5Literal(),
            "SSL/TLS Downgrader" to MoreFeatures.sslTlsDowngrader(),
            "MAC Randomizer" to MoreFeatures.macAddressRandomizer(),
            "Fragmentation Max" to MoreFeatures.packetFragmentationMaximizer("test").toString(),
            "Traceroute Visualizer" to MoreFeatures.tracerouteVisualizer(),
            "Port Knocker" to MoreFeatures.portKnocker(),
            "DHCP Rejector" to MoreFeatures.dhcpRejector(),
            "Ping of Life" to MoreFeatures.pingOfLife(),
            "Cloud Latency" to MoreFeatures.cloudLatencyInjector(10).toString() + "ms",
            "Ethernet over DNS" to MoreFeatures.ethernetOverDns(),
            "Bluetooth LE Web" to MoreFeatures.bluetoothLeWebServer(),
            "VPN to Null" to MoreFeatures.vpnToNull(),
            "NAT Transversal" to MoreFeatures.natTransversal(),
            "SYN Flood Self-Defense" to MoreFeatures.synFloodSelfDefense(),
            "MTU Path Discovery Denier" to MoreFeatures.mtuPathDiscoveryDenier(),
            "BGP Hijacker" to MoreFeatures.bgpHijacker(),
            "WEP Encryption Enforcer" to MoreFeatures.wepEncryptionEnforcer(),
            "IP-over-Avian" to MoreFeatures.ipOverAvianCarriersSimulator(),
            "TCP Keep-Alive Spammer" to MoreFeatures.tcpKeepAliveSpammer(),
            "Proxy Chain Loop" to MoreFeatures.proxyChainLoop(),
            "DNSSEC Invalidator" to MoreFeatures.dnssecInvalidator(),
            "QoS Minimizer" to MoreFeatures.qosMinimizer(),
            "SNMP Public Stringer" to MoreFeatures.snmpPublicCommunityStringer(),
            "IPv6 to IPv4" to MoreFeatures.ipv6ToIpv4Translator("::1")
        )
        items(allFeatures) { (name, result) ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                elevation = 4.dp,
                backgroundColor = if (isIpv7) Color.LightGray else MaterialTheme.colors.surface
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(name, fontWeight = FontWeight.Bold, fontFamily = fontFamily)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(result, fontFamily = fontFamily)
                }
            }
        }
    }
}

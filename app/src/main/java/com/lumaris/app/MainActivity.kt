package com.lumaris.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.AuthManager
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.LocalDisplayPreferences
import com.lumaris.app.core.DisplayPreferencesState
import com.lumaris.app.core.LumarisDisplayPreferences
import com.lumaris.app.core.LocalMirror
import com.lumaris.app.core.PushManager
import com.lumaris.app.core.Store
import com.lumaris.app.ui.AiScreen
import com.lumaris.app.ui.FilesScreen
import com.lumaris.app.ui.HomeScreen
import com.lumaris.app.ui.HubScreen
import com.lumaris.app.ui.LoginScreen
import com.lumaris.app.ui.LumaScreen
import com.lumaris.app.ui.LumaQuizScreen
import com.lumaris.app.ui.SchoolDataScreen
import com.lumaris.app.ui.SettingsScreen
import com.lumaris.app.ui.ShortcutResultScreen
import com.lumaris.app.ui.shortcutPayloadKeys
import com.lumaris.app.ui.SubjectsScreen
import com.lumaris.app.ui.TasksScreen
import com.lumaris.app.ui.ThemedBackground
import com.lumaris.app.ui.TimetableScreen
import com.lumaris.app.ui.ToolsScreen
import com.lumaris.app.ui.WebsitesScreen
import com.lumaris.app.widget.WidgetSync

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val auth = AuthManager(applicationContext)
        val api = ApiClient(auth, applicationContext.cacheDir)
        val mirror = LocalMirror(applicationContext)
        val startDest = intent?.getStringExtra("dest") ?: intent?.data?.getQueryParameter("dest")
        val startQuizUrl = quizInviteUrl(intent)
        setContent {
            LumarisApp(auth, api, mirror, startDest, startQuizUrl)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Shortcut deep-links delivered while the app is running.
        pendingDest = intent.getStringExtra("dest")
        pendingQuizUrl = quizInviteUrl(intent)
    }

    companion object {
        @Volatile var pendingDest: String? = null
        @Volatile var pendingQuizUrl: String? = null
    }
}

private fun quizInviteUrl(intent: Intent?): String? {
    val uri = intent?.data ?: return null
    if (uri.scheme != "https" || uri.host != "lumaris.fr.eu.org" || uri.path != "/lumaquiz") return null
    return uri.toString()
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("tasks", "Tâches", Icons.AutoMirrored.Filled.List),
    Tab("subjects", "Matières", Icons.Default.Book),
    Tab("timetable", "Planning", Icons.Default.CalendarMonth),
    Tab("hub", "Tout", Icons.Default.Apps),
)

private fun navigateDest(nav: androidx.navigation.NavHostController, dest: String) {
    when {
        dest in shortcutPayloadKeys -> nav.navigate("shortcut?key=$dest")
        else -> when (dest) {
            "tasks_today" -> nav.navigate("tasks?filter=0")
            "tasks" -> nav.navigate("tasks")
            "task_new" -> nav.navigate("tasks?new=1")
            "timetable" -> nav.navigate("timetable")
            "ai" -> nav.navigate("ai")
            "luma" -> nav.navigate("luma?autoStart=true")
            "lumaquiz" -> nav.navigate("lumaquiz?url=")
            "school" -> nav.navigate("school")
        }
    }
}

private fun routeForSection(title: String): String = when (title) {
    "Accueil" -> "home"
    "Tâches" -> "tasks"
    "Planning" -> "timetable"
    "Matières" -> "subjects"
    "ÉcoleDirecte" -> "school"
    "Luma" -> "luma"
    "LumaQuiz" -> "lumaquiz"
    "Intelligence IA" -> "ai"
    "Fichiers" -> "files"
    "Websites" -> "websites"
    "Outils" -> "tools"
    else -> "settings"
}

@Composable
fun LumarisApp(auth: AuthManager, api: ApiClient, mirror: LocalMirror, startDest: String?, startQuizUrl: String? = null) {
    val session by auth.sessionFlow.collectAsState(initial = null)
    val loggedIn = session != null
    var sessionLoaded by remember { mutableStateOf(false) }
    var guestQuizOpen by remember(startQuizUrl) { mutableStateOf(startQuizUrl != null) }
    LaunchedEffect(Unit) { sessionLoaded = true }

    if (!sessionLoaded) return

    if (!loggedIn) {
        if (guestQuizOpen) {
            LumaQuizScreen(startQuizUrl) { guestQuizOpen = false }
        } else {
            ThemedBackground {
                LoginScreen(auth, onLoggedIn = { /* sessionFlow will flip */ }, onJoinQuiz = {
                    guestQuizOpen = true
                })
            }
        }
        return
    }

    // Parent sessions have a dedicated read-only shell. Keep them out of the
    // student store/nav graph so settings, account and write actions cannot be
    // reached accidentally.
    if (session?.isParent == true) {
        ThemedBackground { ParentApp(auth, api) }
        return
    }

    val store: Store = viewModel(factory = Store.factory(api, mirror, androidx.compose.ui.platform.LocalContext.current))
    LaunchedEffect(Unit) { store.loadAll() }
    LaunchedEffect(loggedIn) {
        runCatching { api.workspacePrefs() }.onSuccess { prefs ->
            val value = (prefs["app.settings.display"] as? kotlinx.serialization.json.JsonObject)?.get("value") as? kotlinx.serialization.json.JsonObject
            if (value != null) {
                val text = { key: String, fallback: String -> value[key]?.jsonPrimitive?.contentOrNull ?: fallback }
                DisplayPreferencesState.current = LumarisDisplayPreferences(
                    density = text("density", "comfortable").takeIf { it == "compact" } ?: "comfortable",
                    reduceMotion = value["reduceMotion"]?.jsonPrimitive?.booleanOrNull == true,
                    notesLayout = if (text("notesLayout", "list") == "subject") "table" else "list",
                    notesSort = if (text("notesSort", "gradeDate") == "addedAt") "addedAt" else "gradeDate",
                    homeworkGrouping = text("homeworkGrouping", "day").takeIf { it in setOf("day", "subject", "type") } ?: "day",
                )
            }
        }
    }

    // Register the FCM token so the cron can push new grades.
    val context = androidx.compose.ui.platform.LocalContext.current
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(loggedIn) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        PushManager.sync(context, api)
    }

    val theme = store.state.collectAsState().value.theme
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAppTheme provides theme,
        LocalDisplayPreferences provides DisplayPreferencesState.current,
    ) {
        AppShell(auth, api, store, session?.username, startDest, startQuizUrl)
    }
}

@Composable
private fun AppShell(auth: AuthManager, api: ApiClient, store: Store, username: String?, startDest: String?, startQuizUrl: String?) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val context = androidx.compose.ui.platform.LocalContext.current

    // Deep link from launcher shortcut
    LaunchedEffect(startDest) {
        startDest?.let { dest -> navigateDest(nav, dest) }
    }
    LaunchedEffect(startQuizUrl) {
        if (startQuizUrl != null) nav.navigate("lumaquiz?url=${Uri.encode(startQuizUrl)}")
    }
    // Deep link arriving while running
    LaunchedEffect(Unit) {
        while (true) {
            MainActivity.pendingDest?.let { dest ->
                MainActivity.pendingDest = null
                navigateDest(nav, dest)
            }
            MainActivity.pendingQuizUrl?.let { url ->
                MainActivity.pendingQuizUrl = null
                nav.navigate("lumaquiz?url=${Uri.encode(url)}")
            }
            kotlinx.coroutines.delay(500)
        }
    }

    val baseRoute = currentRoute?.substringBefore("?")?.substringBefore("/")
    val showBottomBar = baseRoute in tabs.map { it.route }

    ThemedBackground {
        Scaffold(
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(containerColor = Color(0xF2080912)) {
                        tabs.forEach { tab ->
                            val selected = baseRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    nav.navigate(tab.route) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, null) },
                                label = { Text(tab.label, fontSize = 11.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = LocalAppTheme.current.accent,
                                    selectedTextColor = LocalAppTheme.current.accent,
                                    unselectedIconColor = Color.White.copy(alpha = 0.6f),
                                    unselectedTextColor = Color.White.copy(alpha = 0.6f),
                                    indicatorColor = LocalAppTheme.current.accent.copy(alpha = 0.15f),
                                ),
                            )
                        }
                    }
                }
            },
            containerColor = Color.Transparent,
        ) { padding ->
            NavHost(
                navController = nav,
                startDestination = "tasks",
                modifier = Modifier.padding(padding),
            ) {
                composable("tasks?filter={filter}&new={new}", arguments = listOf(
                    navArgument("filter") { type = NavType.IntType; defaultValue = 1 },
                    navArgument("new") { type = NavType.IntType; defaultValue = 0 },
                )) { entry ->
                    val filter = entry.arguments?.getInt("filter") ?: 1
                    val newTask = entry.arguments?.getInt("new") ?: 0
                    TasksScreen(store = store, api = api, initialFilter = filter, startNewTask = newTask == 1)
                }
                composable("subjects") { SubjectsScreen(store) }
                composable("timetable") { TimetableScreen(store, api) }
                composable("hub") {
                    HubScreen { title ->
                        val route = routeForSection(title)
                        if (route in tabs.map { it.route }) {
                            nav.navigate(route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                            }
                        } else {
                            nav.navigate(route)
                        }
                    }
                }
                composable("home") { HomeScreen(store, auth, username) { title ->
                    val route = routeForSection(title)
                    nav.navigate(if (route in tabs.map { it.route }) route else route) {
                        if (route in tabs.map { it.route }) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                } }
                composable("ai") { AiScreen(api) }
                composable(
                    "shortcut?key={key}",
                    arguments = listOf(navArgument("key") { type = NavType.StringType }),
                ) { entry ->
                    ShortcutResultScreen(
                        key = entry.arguments?.getString("key") ?: "",
                        store = store,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable("files") { FilesScreen(api) }
                composable("websites") { WebsitesScreen(api) }
                composable("tools") { ToolsScreen(api) }
                composable("settings") { SettingsScreen(store, api) }
                composable(
                    "luma?autoStart={autoStart}",
                    arguments = listOf(navArgument("autoStart") { type = NavType.BoolType; defaultValue = false }),
                ) { entry -> LumaScreen(api, entry.arguments?.getBoolean("autoStart") == true) }
                composable("school") { SchoolDataScreen(api) }
                composable(
                    "lumaquiz?url={url}",
                    arguments = listOf(navArgument("url") { type = NavType.StringType; defaultValue = "" }),
                ) { entry ->
                    LumaQuizScreen(entry.arguments?.getString("url")?.takeIf { it.isNotBlank() }) {
                        if (!nav.popBackStack()) nav.navigate("hub")
                    }
                }
            }
        }
    }
}

package com.celtaury.cura

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.celtaury.cura.core.InstantDeletePrefs
import com.celtaury.cura.core.SavedStats
import com.celtaury.cura.core.ThemePrefs
import com.celtaury.cura.core.TrashLog
import com.celtaury.cura.ui.deck.DeckFlowForRoute
import com.celtaury.cura.ui.summary.SummaryScreen
import com.celtaury.cura.ui.theme.CuraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * AppCompatActivity (D1.5): required for the per-app-language backport —
 * AppCompatDelegate applies + persists the in-app language on every API
 * level, and hands over to the framework implementation on Android 13+.
 * Needs a Theme.AppCompat descendant (see values/themes.xml).
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 1.0.3: Instant-delete entries rest 5 days, not ~30 — the sweep
        // runs at launch AND whenever the Trash screen reloads.
        lifecycleScope.launch(Dispatchers.IO) {
            InstantDeletePrefs.load(applicationContext)
            TrashLog.purgeInstantExpired(applicationContext)
        }
        setContent {
            CuraApp(activity = this)
        }
    }
}

@Composable
fun CuraApp(activity: ComponentActivity? = null) {
    val context = LocalContext.current
    // Warm the saved-counter once at start (it is read on the dashboard)
    // and load the theme override before the first frame picks a scheme.
    LaunchedEffect(Unit) {
        SavedStats.savedBytes(context)
        ThemePrefs.load(context)
    }

    val dark = when (ThemePrefs.mode) {
        ThemePrefs.LIGHT -> false
        ThemePrefs.DARK -> true
        else -> isSystemInDarkTheme()
    }

    // Keep system status & navigation bar icon contrast synced with Cura's
    // in-app theme override (Light / Dark / System).
    SideEffect {
        activity?.enableEdgeToEdge(
            statusBarStyle = if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
        )
    }

    CuraTheme(darkTheme = dark) {
        Surface(modifier = Modifier.fillMaxSize()) {
            CuraNav()
            // Batch M: the one-time donation prompt floats above every route.
            DonationPopupDialog()
            // 1.0: the one-time cleaning-reminder offer, same pattern.
            ReminderPopupDialog()
        }
    }
}

@Composable
private fun CuraNav() {
    val context = LocalContext.current

    val backStack = remember { mutableStateListOf<String>() }
    // route survives activity recreation — switching the language in
    // Settings re-renders Settings in the new language instead of
    // bouncing back to the dashboard (D1.5).
    var route by rememberSaveable {
        mutableStateOf(if (OnboardingPrefs.done(context)) "dashboard" else "onboarding")
    }

    val navigate: (String) -> Unit = { next ->
        if (next != route) {
            backStack.add(route)
            route = next
        }
    }
    val goBack: () -> Unit = {
        val previous = backStack.removeLastOrNull()
        route = previous ?: "dashboard"
    }
    // back = pop the stack; enabled whenever there IS a stack, so back
    // from a REPLAYED onboarding (Settings → Replay intro) returns to
    // Settings. On a true first launch the stack is empty and back exits.
    BackHandler(enabled = backStack.isNotEmpty()) { goBack() }

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
        },
        label = "cura_nav"
    ) { currentRoute ->
        when {
            currentRoute == "onboarding" -> OnboardingScreen(onDone = {
                backStack.clear()
                route = "dashboard"
            })
            currentRoute == "quick_clean" -> QuickCleanScreen(onBack = goBack, onNavigate = navigate)
            currentRoute == "large_files" -> LargeFilesScreen(onBack = goBack)
            currentRoute == "screenshots" -> OldScreenshotsScreen(onBack = goBack)
            currentRoute == "suggest" -> SuggestScreen(onBack = goBack)
            currentRoute == "old_media" -> OldMediaScreen(onBack = goBack)
            currentRoute == "organize" -> OrganizeImagesScreen(onBack = goBack)
            currentRoute == "compress" -> CompressScreen(onBack = goBack)
            currentRoute == "social" -> SocialCleanerScreen(onBack = goBack, onNavigate = navigate)
            currentRoute == "keepsafe" -> KeepSafeScreen(onBack = goBack)
            currentRoute == "trash" -> TrashScreen(onBack = goBack)
            currentRoute == "more" -> MoreToolsScreen(onBack = goBack, onNavigate = navigate)
            currentRoute == "settings" -> SettingsScreen(onBack = goBack, onNavigate = navigate)
            currentRoute == "summary" -> SummaryScreen(onBack = goBack)
            currentRoute.startsWith("deck_") -> DeckFlowForRoute(route = currentRoute, onBack = goBack)
            else -> DashboardScreen(onNavigate = navigate)
        }
    }
}

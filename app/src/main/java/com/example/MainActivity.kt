package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ThemeMode
import com.example.data.ThemePreferencesStore
import com.example.data.WallpaperAiService
import com.example.data.WallpaperRepository
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.ui.MainScreen
import com.example.ui.WallpaperViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.LumoraWallsTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            LumoraAppRoot()
        }
    }
}

@Composable
private fun LumoraAppRoot() {
    val context = LocalContext.current
    val themeStore = remember(context) { ThemePreferencesStore(context.applicationContext) }
    val localThemeMode by themeStore.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.DARK)

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        LumoraWallsTheme(themeMode = localThemeMode) {
            AuthScreen(
                onAuthSuccess = { /* AuthStateListener drives navigation cleanly */ }
            )
        }
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Lumora Member"
        val email = user.email.orEmpty()

        key(uid) {
            val viewModel: WallpaperViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        WallpaperViewModel(
                            repository = WallpaperRepository(db),
                            aiService = WallpaperAiService(app.applicationContext),
                            themeStore = ThemePreferencesStore(app.applicationContext),
                            appContext = app.applicationContext,
                            currentUserId = uid,
                            userDisplayName = displayName,
                            userEmail = email,
                        )
                    }
                }
            )

            val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
            val effectiveThemeMode = userPrefs?.themeMode?.let { ThemeMode.fromWire(it) } ?: localThemeMode
            val isDarkTheme = when (effectiveThemeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LumoraWallsTheme(themeMode = effectiveThemeMode) {
                MainScreen(
                    viewModel = viewModel,
                    currentThemeMode = effectiveThemeMode,
                    isDarkTheme = isDarkTheme,
                )
            }
        }
    }
}

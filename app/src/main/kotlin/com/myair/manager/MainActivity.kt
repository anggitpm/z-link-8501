package com.myair.manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.myair.manager.ui.theme.MyAirManagerTheme
import com.myair.manager.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val store = (application as MyAirApplication).container.credentialStore
            var themeMode by rememberSaveable {
                val saved = runCatching { ThemeMode.valueOf(store.getThemeModeName()) }
                    .getOrDefault(ThemeMode.SYSTEM)
                mutableStateOf(saved)
            }
            MyAirManagerTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainNavigation(
                        currentThemeMode = themeMode,
                        onThemeModeChange = { next ->
                            themeMode = next
                            store.setThemeModeName(next.name)
                        }
                    )
                }
            }
        }
    }
}

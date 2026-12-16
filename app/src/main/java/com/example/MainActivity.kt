package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.shizuku.ShizukuManager
import com.example.ui.navigation.GfxNavHost
import com.example.ui.theme.AppLanguageViewModel
import com.example.ui.theme.GfxLiteTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var shizukuManager: ShizukuManager

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val languageViewModel: AppLanguageViewModel = hiltViewModel()
            val language by languageViewModel.language.collectAsStateWithLifecycle()

            GfxLiteTheme(language = language) {
                GfxNavHost(
                    windowSizeClass = windowSizeClass,
                    onToggleLanguage = languageViewModel::toggleLanguage
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        shizukuManager.refreshStatus()
    }
}

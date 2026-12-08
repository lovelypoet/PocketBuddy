package com.pocketbuddy.android.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.theme.PocketBuddyTheme
import com.pocketbuddy.android.components.PocketBuddySplashOverlay

class MainActivity : ComponentActivity() {
    private val viewModel: PocketBuddyViewModel by viewModels {
        PocketBuddyViewModel.Factory((application as PocketBuddyApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(true) }

            CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
                PocketBuddyTheme(themeMode = themeMode) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PocketBuddyAppUi(viewModel = viewModel)
                        PocketBuddySplashOverlay(
                            visible = showSplash,
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }
}

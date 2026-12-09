package com.pocketbuddy.android.app

import android.content.Intent
import android.net.Uri
import android.os.Build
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
import java.io.BufferedReader
import java.io.InputStreamReader

class MainActivity : ComponentActivity() {
    private val viewModel: PocketBuddyViewModel by viewModels {
        PocketBuddyViewModel.Factory((application as PocketBuddyApplication).container)
    }

    private var pendingSharedNote by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(true) }

            CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
                PocketBuddyTheme(themeMode = themeMode) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PocketBuddyAppUi(
                            viewModel = viewModel,
                            sharedNoteText = pendingSharedNote,
                            onConsumeSharedNote = { pendingSharedNote = null }
                        )
                        PocketBuddySplashOverlay(
                            visible = showSplash,
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val extraText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
        if (!extraText.isNullOrBlank()) {
            pendingSharedNote = extraText
            return
        }
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (streamUri != null) {
            val textFromUri = runCatching {
                contentResolver.openInputStream(streamUri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                }
            }.getOrNull()?.trim()
            if (!textFromUri.isNullOrBlank()) {
                pendingSharedNote = textFromUri
            }
        }
    }
}

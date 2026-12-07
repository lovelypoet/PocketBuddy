package com.pocketbuddy.android.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketbuddy.android.app.theme.PocketBuddyTheme

class MainActivity : ComponentActivity() {
    private val viewModel: PocketBuddyViewModel by viewModels {
        PocketBuddyViewModel.Factory((application as PocketBuddyApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            PocketBuddyTheme(themeMode = themeMode) {
                PocketBuddyAppUi(viewModel = viewModel)
            }
        }
    }
}

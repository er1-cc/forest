package com.forest.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forest.app.data.AppLock
import com.forest.app.data.LocaleHelper
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.ForestDeepLink
import com.forest.app.ui.ForestRoot
import com.forest.app.ui.LockScreen
import com.forest.app.ui.theme.ForestTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val deepLink = MutableStateFlow<ForestDeepLink?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            deepLink.value = DeepLinks.fromIntent(intent)
        }
        setContent {
            val viewModel: MainViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            ForestTheme(
                themeMode = settings.theme,
                dynamicColor = settings.dynamicColor,
                accent = settings.accent,
                font = settings.font
            ) {
                var unlocked by remember { mutableStateOf(!AppLock.isEnabled(this@MainActivity)) }
                if (!unlocked) {
                    LockScreen(onUnlocked = { unlocked = true })
                } else {
                    val link by deepLink.collectAsStateWithLifecycle()
                    ForestRoot(
                        viewModel = viewModel,
                        deepLink = link,
                        onDeepLinkConsumed = { deepLink.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLinks.fromIntent(intent)?.let { deepLink.value = it }
    }
}

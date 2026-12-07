package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.MainScaffoldScreen
import com.example.ui.theme.RutaVivaTheme
import com.example.util.ShareCodeCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
  private val pendingDeepLinkInput = MutableStateFlow<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    extractIncomingIntent(intent)

    setContent {
      RutaVivaTheme {
        val deepLinkInput by pendingDeepLinkInput.asStateFlow().collectAsStateWithLifecycle()
        MainScaffoldScreen(
          pendingDeepLinkCode = deepLinkInput,
          onConsumeDeepLink = { pendingDeepLinkInput.value = null }
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractIncomingIntent(intent)
  }

  private fun extractIncomingIntent(intent: Intent?) {
    val rawData = intent?.data?.toString()
    val rawExtra = intent?.getStringExtra(Intent.EXTRA_TEXT)
    val candidate = rawData ?: rawExtra ?: return
    val normalized = ShareCodeCodec.normalizeCode(candidate)
    if (normalized != null) {
      pendingDeepLinkInput.value = normalized
    } else if (
      ShareCodeCodec.parseSharedLocation(candidate) != null ||
        ShareCodeCodec.extractShortMapsUrl(candidate) != null
    ) {
      pendingDeepLinkInput.value = candidate
    }
  }
}

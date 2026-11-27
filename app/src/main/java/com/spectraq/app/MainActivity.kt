package com.spectraq.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.spectraq.app.theme.SpectraQTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    if (BuildConfig.DRIVE_MODE && com.spectraq.app.network.NetworkConfig.REMOTE_URL.isNotEmpty()) {
      com.spectraq.app.network.NetworkConfig.setBaseUrl(com.spectraq.app.network.NetworkConfig.REMOTE_URL)
    }

    enableEdgeToEdge()
    setContent {
      SpectraQTheme { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation() } }
    }
  }
}

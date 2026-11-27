package com.spectraq.app

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.spectraq.app.auth.AuthManager
import com.spectraq.app.auth.AuthState
import com.spectraq.app.ui.auth.LoginScreen
import com.spectraq.app.ui.dashboard.LiveTelemetryScreen

@Composable
fun MainNavigation() {
  val authManager = remember { AuthManager() }
  val authState by authManager.authState.collectAsStateWithLifecycle()
  val initialKey = if (authState is AuthState.Authenticated) Main else Login
  val backStack = rememberNavBackStack(initialKey)

  LaunchedEffect(authState) {
    when (authState) {
      is AuthState.Authenticated -> {
        if (!backStack.contains(Main)) {
          backStack.clear()
          backStack.add(Main)
        }
      }
      is AuthState.Unauthenticated, is AuthState.Locked -> {
        if (!backStack.contains(Login)) {
          backStack.clear()
          backStack.add(Login)
        }
      }
    }
  }

  NavDisplay(
    backStack = backStack,
    onBack = {
      if (backStack.size > 1) {
        backStack.removeLastOrNull()
      }
    },
    entryProvider =
      entryProvider {
        entry<Login> {
          LoginScreen(
            authManager = authManager,
            onLoginSuccess = {
              backStack.clear()
              backStack.add(Main)
            },
            modifier = Modifier.safeDrawingPadding()
          )
        }
        entry<Main> {
          val session = (authState as? AuthState.Authenticated)?.session
          if (BuildConfig.FRESH_SCREENS) {
            com.spectraq.app.ui.fresh.FreshApp(
              technicianName = session?.mechanicName,
              shopName = session?.shopName,
              onLogout = {
                authManager.logout()
                backStack.clear()
                backStack.add(Login)
              },
              modifier = Modifier.safeDrawingPadding()
            )
          } else {
            LiveTelemetryScreen(
              technicianName = session?.mechanicName,
              shopName = session?.shopName,
              onLogout = {
                authManager.logout()
                backStack.clear()
                backStack.add(Login)
              },
              modifier = Modifier.safeDrawingPadding()
            )
          }
        }
      },
  )
}

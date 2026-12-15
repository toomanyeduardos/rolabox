package com.eduardoflores.rolabox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.eduardoflores.rolabox.auth.ui.api.AuthUiEntries
import com.eduardoflores.rolabox.device.ui.api.DeviceUiEntries
import com.eduardoflores.rolabox.splash.RolaboxSplash
import com.eduardoflores.rolabox.splash.SplashHandoff
import com.eduardoflores.rolabox.splash.rememberAnimationsEnabled

private const val SPLASH_FADE_OUT_MILLIS = 250

/**
 * The splash covers the screen until the start destination is known. Then it fades out, over the
 * destination, which is already composed underneath. If it's known straight away, that's just a
 * quick fade.
 *
 * When the system splash is showing ([awaitingSystemSplash]), the splash also stays until it has
 * taken over from it, even if the destination is already known. Otherwise a start that resolves
 * before the first frame would go from the system splash straight to the destination.
 */
@Composable
internal fun RolaboxApp(
    startup: StartupUiState,
    splashHandoff: SplashHandoff?,
    awaitingSystemSplash: Boolean,
    authUiEntries: AuthUiEntries,
    deviceUiEntries: DeviceUiEntries,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = rememberAnimationsEnabled()

    // Tools outside the app, such as Maestro, see each test tag as the part's resource id.
    Box(modifier = modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        if (startup is StartupUiState.Ready) {
            RolaboxNavigation(
                startDestination = startup.destination,
                authUiEntries = authUiEntries,
                deviceUiEntries = deviceUiEntries,
                modifier = Modifier.fillMaxSize(),
            )
        }
        AnimatedVisibility(
            visible = startup is StartupUiState.Resolving || (awaitingSystemSplash && splashHandoff == null),
            exit = if (animationsEnabled) fadeOut(tween(SPLASH_FADE_OUT_MILLIS)) else ExitTransition.None,
        ) {
            RolaboxSplash(
                startAngle = splashHandoff?.iconAngle ?: 0f,
                animate = animationsEnabled,
            )
        }
    }
}

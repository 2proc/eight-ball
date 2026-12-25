package dev.eightball.ui.ball

import android.view.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.eightball.data.Ball
import dev.eightball.render.Backdrop
import dev.eightball.render.BallStyle
import dev.eightball.render.BallView
import dev.eightball.sensors.MotionSensors

/**
 * The 3D ball for [ball], driven by the phone's motion sensors while the screen is resumed.
 * [onAnswer] receives the answer once the die settles, and null while it moves.
 */
@Composable
fun BallSurface(
    ball: Ball,
    answer: String?,
    onAnswer: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val view = remember { BallView(context) }
    val sensors = remember { MotionSensors(context, view::setMotion) }

    val style = remember(ball) { BallStyle(ball.prismColor, ball.liquidColor, ball.textColor, ball.faceTexts(), ball.billiard) }
    val scheme = MaterialTheme.colorScheme
    val backdrop = Backdrop(
        top = scheme.surfaceContainer.toArgb(),
        bottom = scheme.surface.toArgb(),
        glow = scheme.primary.toArgb(),
    )

    val currentOnAnswer by rememberUpdatedState(onAnswer)
    val faceTexts by rememberUpdatedState(style.faceTexts)
    DisposableEffect(view) {
        view.onSettledChange = { face -> currentOnAnswer(face?.let { faceTexts[it] }) }
        onDispose { view.onSettledChange = null }
    }

    // The die keeps its place when the ball changes, so report what it shows now.
    LaunchedEffect(style) {
        currentOnAnswer(view.settledFace?.let { style.faceTexts[it] })
    }

    LifecycleResumeEffect(view) {
        view.onResume()
        onPauseOrDispose { view.onPause() }
    }

    // The activity handles rotation itself, so restart the sensors to remap their axes.
    val orientation = LocalConfiguration.current.orientation
    LifecycleResumeEffect(sensors, orientation) {
        sensors.start(hostView.display?.rotation ?: Surface.ROTATION_0)
        onPauseOrDispose { sensors.stop() }
    }

    AndroidView(
        factory = { view },
        update = {
            it.style = style
            it.backdrop = backdrop
        },
        modifier = modifier.semantics {
            contentDescription = if (answer != null) "8 ball showing: $answer" else "8 ball, the die is moving"
            customActions = listOf(
                CustomAccessibilityAction("Shake") {
                    view.shake()
                    true
                },
            )
        },
    )
}

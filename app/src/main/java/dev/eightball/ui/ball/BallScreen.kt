package dev.eightball.ui.ball

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.eightball.appViewModel
import dev.eightball.data.Ball
import dev.eightball.ui.components.BallPreview

@Composable
fun BallScreen(onOpenBalls: () -> Unit, onEditBall: (Long) -> Unit, onNewBall: () -> Unit) {
    val vm = appViewModel { container, _ -> BallViewModel(container) }
    val ball by vm.current.collectAsStateWithLifecycle()
    val balls by vm.balls.collectAsStateWithLifecycle()
    var answer by remember { mutableStateOf<String?>(null) }
    // The hint stays until the first shake of the session.
    var shaken by rememberSaveable { mutableStateOf(false) }

    // A Surface so overlaid icons and text pick up the theme's content color.
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            val current = ball ?: return@Box
            BallSurface(
                ball = current,
                answer = answer,
                onAnswer = { new ->
                    if (new == null && answer != null) shaken = true
                    answer = new
                },
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    BallPicker(current = current, balls = balls, onSelect = vm::select, onNewBall = onNewBall)
                }
                IconButton(onClick = { onEditBall(current.id) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit ${current.name}")
                }
                IconButton(onClick = onOpenBalls) {
                    Icon(Icons.Outlined.GridView, contentDescription = "All balls")
                }
            }

            AnimatedVisibility(
                // In landscape the ball fills the height and the hint would cover it.
                visible = !shaken && LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 32.dp, end = 32.dp, bottom = 40.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Ask a question, then shake",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "Or flick the ball, or double-tap it",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun BallPicker(
    current: Ball,
    balls: List<Ball>,
    onSelect: (Long) -> Unit,
    onNewBall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        FilledTonalButton(onClick = { open = true }) {
            BallPreview(current, Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text(current.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.ExpandMore, contentDescription = "Switch ball")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            balls.forEach { ball ->
                DropdownMenuItem(
                    text = { Text(ball.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { BallPreview(ball, Modifier.size(28.dp)) },
                    trailingIcon = {
                        if (ball.id == current.id) Icon(Icons.Outlined.Check, contentDescription = "Current")
                    },
                    onClick = {
                        open = false
                        onSelect(ball.id)
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("New ball") },
                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                onClick = {
                    open = false
                    onNewBall()
                },
            )
        }
    }
}

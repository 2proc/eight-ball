package dev.eightball.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.eightball.ui.ball.BallScreen
import dev.eightball.ui.balls.BallsScreen
import dev.eightball.ui.editor.EditBallScreen
import kotlinx.serialization.Serializable

@Serializable data object BallRoute

@Serializable data object BallsRoute

/** [ballId] 0 starts a new ball. */
@Serializable data class EditBallRoute(val ballId: Long = 0)

@Composable
fun EightBallNavHost() {
    val nav = rememberNavController()
    val backToBall: () -> Unit = { nav.popBackStack(BallRoute, inclusive = false) }

    NavHost(navController = nav, startDestination = BallRoute) {
        composable<BallRoute> {
            BallScreen(
                onOpenBalls = { nav.navigate(BallsRoute) },
                onEditBall = { id -> nav.navigate(EditBallRoute(id)) },
                onNewBall = { nav.navigate(EditBallRoute()) },
            )
        }
        composable<BallsRoute> {
            BallsScreen(
                onBack = { nav.popBackStack() },
                onPicked = backToBall,
                onEdit = { id -> nav.navigate(EditBallRoute(id)) },
                onCreate = { nav.navigate(EditBallRoute()) },
            )
        }
        composable<EditBallRoute> {
            EditBallScreen(
                onBack = { nav.popBackStack() },
                onSaved = backToBall,
            )
        }
    }
}

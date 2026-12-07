package dev.photocleaner.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.photocleaner.model.MediaFilter
import dev.photocleaner.ui.home.HomeScreen
import dev.photocleaner.ui.months.MonthsScreen
import dev.photocleaner.ui.permission.MediaAccess
import dev.photocleaner.ui.review.ReviewScreen
import dev.photocleaner.ui.trash.TrashScreen

private const val HOME = "home"
private const val MONTHS = "months"
private const val TRASH = "trash"
private const val REVIEW_ARG = "filter"
private const val REVIEW = "review/{$REVIEW_ARG}"

private fun reviewRoute(filter: MediaFilter) = "review/${filter.toRouteArg()}"

/**
 * Screens after the permission check: home (pick what to review), the month list, and the review.
 * What is being reviewed travels in the route, so it survives the system killing the process.
 */
@Composable
fun AppNavHost(access: MediaAccess, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    // The default cross-fade is slow enough to feel like lag; keep it short.
    val fastFade = tween<Float>(durationMillis = 180)

    NavHost(
        navController = navController,
        startDestination = HOME,
        modifier = modifier,
        enterTransition = { fadeIn(fastFade) },
        exitTransition = { fadeOut(fastFade) },
        popEnterTransition = { fadeIn(fastFade) },
        popExitTransition = { fadeOut(fastFade) },
    ) {
        composable(HOME) {
            HomeScreen(
                onOpen = { filter -> navController.navigate(reviewRoute(filter)) },
                onOpenMonths = { navController.navigate(MONTHS) },
                onOpenTrash = { navController.navigate(TRASH) },
            )
        }
        composable(TRASH) {
            TrashScreen(access = access, onBack = { navController.popBackStack() })
        }
        composable(MONTHS) {
            MonthsScreen(
                onBack = { navController.popBackStack() },
                onOpenMonth = { month -> navController.navigate(reviewRoute(MediaFilter.Month(month))) },
            )
        }
        composable(
            route = REVIEW,
            arguments = listOf(navArgument(REVIEW_ARG) { type = NavType.StringType }),
        ) { entry ->
            val filter = MediaFilter.fromRouteArg(entry.arguments?.getString(REVIEW_ARG))
            ReviewScreen(
                access = access,
                filter = filter,
                onBack = { navController.popBackStack() },
            )
        }
    }
}

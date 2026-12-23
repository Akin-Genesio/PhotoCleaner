// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.navigation

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.photocleaner.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation.compose.currentBackStackEntryAsState
import dev.photocleaner.feature.review.GalleryChip
import dev.photocleaner.feature.review.GalleryChips
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.SimilarKind
import dev.photocleaner.feature.gallery.ViewerScreen
import dev.photocleaner.feature.gallery.ViewerSource
import dev.photocleaner.feature.home.HomeScreen
import dev.photocleaner.feature.home.TrashBadgeViewModel
import dev.photocleaner.feature.months.MonthsScreen
import dev.photocleaner.feature.permission.MediaAccess
import dev.photocleaner.feature.review.ReviewScreen
import dev.photocleaner.feature.settings.AccessViewModel
import dev.photocleaner.feature.settings.SettingsScreen
import dev.photocleaner.feature.vault.VaultMoveHost
import dev.photocleaner.feature.vault.VaultMoveViewModel
import dev.photocleaner.feature.vault.VaultScreen
import dev.photocleaner.feature.widget.PhotoOfTheDayScreen
import dev.photocleaner.feature.reviewed.ReviewedScreen
import dev.photocleaner.feature.about.AboutScreen
import dev.photocleaner.feature.explore.ExploreScreen
import dev.photocleaner.feature.faq.FaqScreen
import dev.photocleaner.feature.nonphoto.NonPhotoScreen
import dev.photocleaner.feature.similar.SimilarScreen
import dev.photocleaner.feature.trash.TrashScreen
import androidx.compose.ui.platform.LocalContext
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.platform.WriteRequestEffect

internal const val HOME = "home"
private const val MONTHS = "months"
private const val EXPLORE = "explore"
internal const val GALLERY = "gallery"
internal const val TRASH = "trash"
private const val REVIEW_ARG = "filter"
private const val REVIEW = "review/{$REVIEW_ARG}"
private const val VIEWER_ID_ARG = "id"
private const val VIEWER = "viewer/{$REVIEW_ARG}/{$VIEWER_ID_ARG}"
private const val SIMILAR_ARG = "kind"
private const val SIMILAR = "similar/{$SIMILAR_ARG}"
private const val NON_PHOTOS = "non-photos"
private const val REVIEWED = "reviewed"
internal const val SETTINGS = "settings"
private const val FAQ = "faq"
private const val ABOUT = "about"
private const val VAULT = "vault"
private const val PHOTO_OF_THE_DAY = "photo-of-the-day"
private const val GROUP_IDS_ARG = "ids"
private const val GROUP_VIEWER = "group-viewer/{$GROUP_IDS_ARG}/{$VIEWER_ID_ARG}"

private fun reviewRoute(filter: MediaFilter) = "review/${filter.toRouteArg()}"

private fun viewerRoute(filter: MediaFilter, id: Long) = "viewer/${filter.toRouteArg()}/$id"

/** The ids of a burst (at most 30) travel in the route, so the viewer survives the process being killed. */
private fun groupViewerRoute(ids: List<Long>, startId: Long) = "group-viewer/${ids.joinToString(",")}/$startId"

/**
 * Screens after the permission check: home (pick what to review), the month list, and the review.
 * What is being reviewed travels in the route, so it survives the system killing the process.
 */
@Composable
fun AppNavHost(
    access: MediaAccess,
    modifier: Modifier = Modifier,
    /** A photo to show in the viewer as soon as the app is up, from a tap on the widget. */
    photoToOpen: Long? = null,
    onPhotoOpened: () -> Unit = {},
) {
    val navController = rememberNavController()
    LaunchedEffect(photoToOpen) {
        if (photoToOpen != null) {
            navController.navigate(viewerRoute(MediaFilter.All, photoToOpen))
            onPhotoOpened()
        }
    }
    // The one place that shows the system's confirmation for a favourite marked on any screen.
    val vaultMove: VaultMoveViewModel = viewModel(factory = vaultMoveViewModelFactory)
    VaultMoveHost(vaultMove)
    WriteRequestEffect((LocalContext.current.applicationContext as PhotoCleanerApp).container.favoriteRepository.writes)
    // The default cross-fade is slow enough to feel like lag; keep it short.
    val fastFade = tween<Float>(durationMillis = 180)

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val trashBadge: TrashBadgeViewModel = viewModel(factory = trashBadgeViewModelFactory)
    val trashCount by trashBadge.count.collectAsStateWithLifecycle()

    // The bar belongs to the four places of the app; the review and every list inside them are full screen.
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (currentRoute in topLevelRoutes) {
                AppNavigationBar(currentRoute, trashCount) { place ->
                    navController.navigate(place.route) {
                        popUpTo(HOME) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        },
    ) { padding ->
    NavHost(
        navController = navController,
        startDestination = HOME,
        modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        enterTransition = { fadeIn(fastFade) },
        exitTransition = { fadeOut(fastFade) },
        popEnterTransition = { fadeIn(fastFade) },
        popExitTransition = { fadeOut(fastFade) },
    ) {
        composable(HOME) {
            HomeScreen(
                onOpen = { filter -> navController.navigate(reviewRoute(filter)) },
                onOpenMonths = { navController.navigate(MONTHS) },
                onOpenSimilar = { kind -> navController.navigate("similar/${kind.name.lowercase()}") },
                onOpenNonPhotos = { navController.navigate(NON_PHOTOS) },
                onOpenExplore = { navController.navigate(EXPLORE) },
                viewModel = viewModel(factory = statsViewModelFactory),
                access = viewModel(factory = accessViewModelFactory),
                reminder = viewModel(factory = reminderViewModelFactory),
            )
        }
        composable(TRASH) {
            val accessSettings: AccessViewModel = viewModel(factory = accessViewModelFactory)
            TrashScreen(
                access = access,
                // With the media-management access the system no longer asks before a deletion, so the app does.
                needsDeleteConfirmation = accessSettings::grantedNow,
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = remember(access) { trashViewModelFactory(canPrune = access == MediaAccess.FULL) }),
            )
        }
        composable(GALLERY) {
            var chip by rememberSaveable { mutableStateOf(GalleryChip.All) }
            val filter = chip.filter
            val key = filter.toRouteArg()
            ReviewScreen(
                access = access,
                filter = filter,
                onBack = null,
                topLevel = true,
                chips = { GalleryChips(selected = chip, onSelect = { chip = it }) },
                viewModel = viewModel(key = "review-$key", factory = remember(filter) { reviewViewModelFactory(filter) }),
                galleryViewModel = viewModel(key = "gallery-$key", factory = remember(filter) { galleryViewModelFactory(filter) }),
                albumsViewModel = viewModel(factory = albumsViewModelFactory),
                vaultMoveViewModel = vaultMove,
                onOpenViewer = { item -> navController.navigate(viewerRoute(filter, item.id)) },
                trashCount = trashCount,
                onOpenTrash = { navController.navigate(TRASH) },
            )
        }
        composable(EXPLORE) {
            ExploreScreen(
                onBack = { navController.popBackStack() },
                onOpen = { filter -> navController.navigate(reviewRoute(filter)) },
                onOpenReviewed = { navController.navigate(REVIEWED) },
                onOpenVault = { navController.navigate(VAULT) },
                onOpenPhotoOfTheDay = { navController.navigate(PHOTO_OF_THE_DAY) },
                onNewAlbum = { navController.navigate(GALLERY) },
                viewModel = viewModel(factory = statsViewModelFactory),
            )
        }
        composable(MONTHS) {
            MonthsScreen(
                onBack = { navController.popBackStack() },
                onOpenMonth = { month -> navController.navigate(reviewRoute(MediaFilter.Month(month))) },
                viewModel = viewModel(factory = statsViewModelFactory),
            )
        }
        composable(
            route = REVIEW,
            arguments = listOf(navArgument(REVIEW_ARG) { type = NavType.StringType }),
        ) { entry ->
            val filter = mediaFilterFromRoute(entry.arguments?.getString(REVIEW_ARG))
            ReviewScreen(
                access = access,
                filter = filter,
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = remember(filter) { reviewViewModelFactory(filter) }),
                galleryViewModel = viewModel(factory = remember(filter) { galleryViewModelFactory(filter) }),
                albumsViewModel = viewModel(factory = albumsViewModelFactory),
                vaultMoveViewModel = vaultMove,
                onOpenViewer = { item -> navController.navigate(viewerRoute(filter, item.id)) },
                trashCount = trashCount,
                onOpenTrash = { navController.navigate(TRASH) },
            )
        }
        composable(
            route = VIEWER,
            arguments = listOf(
                navArgument(REVIEW_ARG) { type = NavType.StringType },
                navArgument(VIEWER_ID_ARG) { type = NavType.LongType },
            ),
        ) { entry ->
            val filter = mediaFilterFromRoute(entry.arguments?.getString(REVIEW_ARG))
            val startId = entry.arguments?.getLong(VIEWER_ID_ARG) ?: -1L
            ViewerScreen(
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = remember(filter, startId) { viewerViewModelFactory(ViewerSource.Filter(filter), startId) }),
                albumsViewModel = viewModel(factory = albumsViewModelFactory),
                vaultMoveViewModel = vaultMove,
            )
        }
        composable(VAULT) {
            VaultScreen(
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = vaultViewModelFactory),
            )
        }
        composable(PHOTO_OF_THE_DAY) {
            PhotoOfTheDayScreen(
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = photoOfTheDayViewModelFactory),
            )
        }
        composable(SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = accessViewModelFactory),
                reminder = viewModel(factory = reminderViewModelFactory),
                // The same instance as the activity's, so a change repaints the whole app at once.
                theme = viewModel(viewModelStoreOwner = LocalContext.current as ComponentActivity, factory = themeViewModelFactory),
                onOpenFaq = { navController.navigate(FAQ) },
                onOpenAbout = { navController.navigate(ABOUT) },
            )
        }
        composable(FAQ) { FaqScreen(onBack = { navController.popBackStack() }) }
        composable(ABOUT) { AboutScreen(onBack = { navController.popBackStack() }) }
        composable(REVIEWED) {
            ReviewedScreen(
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = reviewedViewModelFactory),
            )
        }
        composable(
            route = SIMILAR,
            arguments = listOf(navArgument(SIMILAR_ARG) { type = NavType.StringType }),
        ) { entry ->
            val kind = SimilarKind.entries.firstOrNull { it.name.lowercase() == entry.arguments?.getString(SIMILAR_ARG) } ?: SimilarKind.Camera
            SimilarScreen(
                kind = kind,
                onBack = { navController.popBackStack() },
                onOpenGroup = { ids, startId -> navController.navigate(groupViewerRoute(ids, startId)) },
                viewModel = viewModel(factory = remember(kind) { similarViewModelFactory(kind) }),
            )
        }
        composable(NON_PHOTOS) {
            NonPhotoScreen(
                onBack = { navController.popBackStack() },
                onOpen = { ids, startId -> navController.navigate(groupViewerRoute(ids, startId)) },
                viewModel = viewModel(factory = nonPhotoViewModelFactory),
            )
        }
        composable(
            route = GROUP_VIEWER,
            arguments = listOf(
                navArgument(GROUP_IDS_ARG) { type = NavType.StringType },
                navArgument(VIEWER_ID_ARG) { type = NavType.LongType },
            ),
        ) { entry ->
            val ids = entry.arguments?.getString(GROUP_IDS_ARG).orEmpty().split(",").mapNotNull { it.toLongOrNull() }
            val startId = entry.arguments?.getLong(VIEWER_ID_ARG) ?: -1L
            ViewerScreen(
                onBack = { navController.popBackStack() },
                viewModel = viewModel(factory = remember(ids, startId) { viewerViewModelFactory(ViewerSource.Ids(ids), startId) }),
                albumsViewModel = viewModel(factory = albumsViewModelFactory),
                vaultMoveViewModel = vaultMove,
            )
        }
    }    }
}

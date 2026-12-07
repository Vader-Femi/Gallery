package com.femi.gallery.presentation.viewer

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.femi.gallery.core.perf.ScreenTag
import com.femi.gallery.domain.model.MediaItem
import com.femi.gallery.presentation.common.GridCells
import com.femi.gallery.presentation.common.PhotoClose
import com.femi.gallery.presentation.common.PhotoCloseHint
import com.femi.gallery.presentation.common.PhotoCloseMillis
import com.femi.gallery.presentation.common.PhotoTravelMillis
import com.femi.gallery.presentation.common.ViewedMedia
import com.femi.gallery.presentation.navigation.EnterFadeMillis
import com.femi.gallery.presentation.navigation.GalleryRoutes
import com.femi.gallery.presentation.navigation.sharedComposable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val EmptyRoute = "viewer-closed"

/** How much of the finger's movement during the Back gesture the photo follows. */
private const val BackDragFactor = 0.6f

/**
 * Opens the photo viewer over the screen that is showing, and remembers which photo the user is on
 * so that screen can follow along.
 *
 * The viewer is not a screen of the app's navigation. A screen is replaced when another opens, but
 * the viewer has to float above the grid so the grid stays visible behind a photo that is being
 * dragged away (like Google Photos). So it has a navigation of its own, with one screen, and every
 * visit still gets its own view model with its arguments from the route.
 */
@Stable
class ViewerSession(internal val navController: NavHostController) {

    /** The photo the viewer is on, for the grid under it to scroll to. */
    var viewed by mutableStateOf<ViewedMedia?>(null)
        private set

    /** How far the photo has been pulled away, by a finger or the Back gesture. */
    val drag = ViewerDragState()

    /** The photo the viewer shows now (its address and size), so closing can fly it into its grid cell. */
    private var currentItem: MediaItem? = null

    /** A close that is flying the photo into its cell; the viewer is removed when the flight ends. */
    internal var closeRequest by mutableStateOf<CloseRequest?>(null)

    internal class CloseRequest(
        val cell: PhotoRect,
        val mediaWidth: Int,
        val mediaHeight: Int,
        val durationMillis: Int,
        val startsMoving: Boolean,
    )

    fun onCurrentItem(item: MediaItem?) {
        currentItem = item
    }

    /** The screen that opened the viewer; only that grid follows along. */
    private var origin: String? = null

    /** The editor (or the trim screen) is opening under the viewer, which fades away once it has its picture on screen. */
    private var handingOverToEditor = false

    /** The route of the screen that opened the viewer (e.g. GalleryRoutes.MAP). */
    var originRoute by mutableStateOf<String?>(null)
        private set

    /** Opens the viewer at [route] (see [GalleryRoutes.viewer]) over the screen identified by [origin]. */
    fun open(route: String, origin: String, originRoute: String? = null) {
        if (navController.currentDestination?.route == GalleryRoutes.VIEWER) return // a double tap
        this.origin = origin
        this.originRoute = originRoute
        viewed = null
        drag.reset()
        PhotoClose.hint = null
        handingOverToEditor = false
        navController.navigate(route)
    }

    /**
     * Edit was tapped. The viewer stays up while the editor opens under it, instead of flying the photo into its grid
     * cell and leaving the editor to appear from nothing. The editor calls [finishHandOverToEditor] once its photo is
     * on screen, and the viewer fades into it: the photo stays where it is, the bars change.
     */
    fun beginHandOverToEditor() {
        handingOverToEditor = true
    }

    /** The editor has its photo: the viewer fades away. Does nothing if no hand-over is going on. */
    fun finishHandOverToEditor() {
        if (!handingOverToEditor) return
        handingOverToEditor = false
        PhotoClose.hint = null
        // Not close(): that flies the photo into its cell. The viewer's own pop is a plain fade.
        if (navController.currentDestination?.route == GalleryRoutes.VIEWER) navController.popBackStack()
    }

    fun close() {
        if (drag.closing) return
        // The photo's grid cell, when it is on screen: the photo flies into it by itself, from exactly where it is,
        // at the speed it was thrown. Photos that came from the map, whose cells are not in a grid, and photos
        // whose cell is off screen use the shared-bounds flight below.
        val item = currentItem
        val cell = item?.let { GridCells.boundsInWindow(it.id) }
        if (item != null && cell != null && drag.canFly() && originRoute != GalleryRoutes.MAP) {
            drag.closing = true
            closeRequest = CloseRequest(
                cell = PhotoRect(cell.left, cell.top, cell.right, cell.bottom),
                mediaWidth = item.width,
                mediaHeight = item.height,
                durationMillis = ViewerDragMath.closeMillis(drag.releaseVelocityY, PhotoTravelMillis),
                startsMoving = drag.progress > 0f,
            )
            drag.releaseVelocityY = 0f
            return
        }
        // The photo flies into its cell from where it is, at the speed it was thrown.
        drag.photoBoundsInWindow()?.let { rect ->
            PhotoClose.hint = PhotoCloseHint(
                start = Rect(rect.left, rect.top, rect.right, rect.bottom),
                durationMillis = ViewerDragMath.closeMillis(drag.releaseVelocityY, PhotoTravelMillis),
                startsMoving = drag.progress > 0f,
            )
        }
        drag.releaseVelocityY = 0f
        navController.popBackStack()
    }

    fun onViewed(mediaIndex: Int, mediaId: Long) {
        viewed = ViewedMedia(mediaIndex, mediaId)
    }

    /** The grid has scrolled to the viewed photo. */
    fun consumeViewed() {
        viewed = null
    }

    /** The viewed photo, for the screen [origin] (and for no other). */
    fun viewedFor(origin: String): ViewedMedia? = viewed.takeIf { this.origin == origin }
}

/**
 * The viewer's navigation: nothing while closed (so the screen below stays fully usable), the viewer
 * while open. Place it above everything, inside the shared-transition layout of the screen.
 */
@Composable
fun ViewerHost(
    session: ViewerSession,
    onEdit: (uri: String) -> Unit,
    onTrim: (uri: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = session.navController
    val viewerEntry by navController.currentBackStackEntryAsState()
    val showing = viewerEntry?.destination?.route == GalleryRoutes.VIEWER

    // The photo flies into its grid cell, and only then is the viewer removed.
    val haptic = LocalHapticFeedback.current
    val closeRequest = session.closeRequest
    LaunchedEffect(closeRequest) {
        val request = closeRequest ?: return@LaunchedEffect
        try {
            session.drag.flyTo(request.cell, request.mediaWidth, request.mediaHeight, request.durationMillis, request.startsMoving)
            // The photo has landed in its cell.
            haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
        } finally {
            withContext(NonCancellable) {
                session.closeRequest = null
                navController.popBackStack()
            }
        }
    }

    // Back must close the viewer before it does anything to the screen under it. Android asks the
    // handler that was registered last first, and the screens below register theirs after this host
    // (a scaffold composes its content later than what is next to it): on any screen the user got to
    // by navigating (an album, the Recycle bin, a story...) Back would pop that screen and leave the
    // viewer floating over the one before it. Registering the handler again each time the viewer
    // opens puts it last, so it is asked first.
    key(showing) {
        PredictiveBackHandler(enabled = showing) { backEvents ->
            // The photo follows the finger like it does when it is pulled down, then flies into its cell.
            var startX = Float.NaN
            var startY = Float.NaN
            try {
                backEvents.collect { event ->
                    if (startX.isNaN()) {
                        startX = event.touchX
                        startY = event.touchY
                    }
                    session.drag.followBack(
                        progress = event.progress,
                        dx = (event.touchX - startX) * BackDragFactor + ViewerDragMath.backEdgeShift(
                            fromRightEdge = event.swipeEdge == BackEventCompat.EDGE_RIGHT,
                            progress = event.progress,
                            containerWidth = session.drag.containerWidth,
                        ),
                        dy = (event.touchY - startY) * BackDragFactor,
                    )
                }
                // Let go: close from where the photo is.
                session.close()
            } catch (e: CancellationException) {
                // Moved back to the edge: the photo springs back.
                withContext(NonCancellable) { session.drag.restore() }
                throw e
            }
        }
    }

    // Once the viewer is gone nothing else may use the hint of its last flight.
    LaunchedEffect(showing) {
        if (!showing) {
            delay(PhotoCloseMillis.toLong() + 200L)
            PhotoClose.hint = null
        }
    }

    // Tells the frame monitor that the viewer is what is on screen, not the grid under it.
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            ScreenTag.overlay = if (destination.route == GalleryRoutes.VIEWER) "viewer" else null
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
            ScreenTag.overlay = null
        }
    }

    NavHost(
        navController = navController,
        startDestination = EmptyRoute,
        modifier = modifier.fillMaxSize(),
        enterTransition = { fadeIn(tween(EnterFadeMillis)) },
        exitTransition = { fadeOut(tween(PhotoCloseMillis)) },
        popEnterTransition = { fadeIn(tween(EnterFadeMillis)) },
        // Closing: the photo flies back into its grid cell (PhotoTravelMillis) while the black
        // background and the bars fade out. The viewer is removed when this ends, so it must outlast the flight.
        popExitTransition = { fadeOut(tween(PhotoCloseMillis)) },
    ) {
        composable(EmptyRoute) { }
        sharedComposable(
            route = GalleryRoutes.VIEWER,
            arguments = listOf(
                navArgument(ViewerViewModel.INDEX_ARG) { type = NavType.IntType },
                navArgument(ViewerViewModel.MEDIA_ID_ARG) {
                    type = NavType.LongType
                    defaultValue = GalleryRoutes.NO_MEDIA_ID
                },
                navArgument(ViewerViewModel.BUCKET_ARG) {
                    type = NavType.LongType
                    defaultValue = GalleryRoutes.NO_BUCKET
                },
                navArgument(ViewerViewModel.QUERY_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) {
            ViewerScreen(
                onBack = session::close,
                drag = session.drag,
                onEdit = onEdit,
                onTrim = onTrim,
                isMapOrigin = session.originRoute == GalleryRoutes.MAP,
                // Tells the grid under the viewer which photo we are on.
                onViewedChange = session::onViewed,
                onCurrentItemChange = session::onCurrentItem,
            )
        }
    }
}

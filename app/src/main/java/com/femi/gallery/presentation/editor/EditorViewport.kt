package com.femi.gallery.presentation.editor

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import com.femi.gallery.domain.edit.GestureOwner
import com.femi.gallery.domain.edit.GestureRouter
import com.femi.gallery.domain.edit.PhotoFrame
import com.femi.gallery.domain.edit.TouchMode
import com.femi.gallery.domain.edit.ViewTransform
import com.femi.gallery.domain.edit.ZoomMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.femi.gallery.domain.edit.CropRect
import com.femi.gallery.domain.edit.CropViewMath

/**
 * Where the photo is in the editor's viewport (zoom and position) and the sizes that the maths needs. The maths itself
 * is in [ZoomMath] (pure Kotlin, unit tested); this class only holds the state and runs the animation.
 */
@Stable
class EditorViewportState(private val scope: CoroutineScope) {
    var transform by mutableStateOf(ViewTransform.Fit)
        private set
    var containerWidth by mutableFloatStateOf(0f)
        private set
    var containerHeight by mutableFloatStateOf(0f)
        private set
    var imageWidth by mutableIntStateOf(0)
        private set
    var imageHeight by mutableIntStateOf(0)
        private set

    private var animation: Job? = null

    // ---- the crop tool ---------------------------------------------------------------------
    // In the crop tool the box keeps its size on screen while the photo is pinched and moved under it; when the gesture
    // is over the box and the photo are brought together again so that the box is as large as the screen allows (all the
    // maths is in CropViewMath). The viewport only holds what it needs for that.

    /** Whether the crop tool is showing (and so the photo is placed by the crop, not by the zoom limits). */
    var cropActive by mutableStateOf(false)
        private set

    /** A drag of a handle or a pinch on the photo is going on: no fitting until it is over. */
    var cropInteracting by mutableStateOf(false)
        private set

    private var cropRect: CropRect = CropRect.Full
    private var cropBox: PhotoFrame? = null

    /** The crop tool is on or off, and the crop it shows (called with every change of the crop). */
    fun syncCrop(active: Boolean, crop: CropRect) {
        cropActive = active
        cropRect = crop
    }

    fun beginCropInteraction() {
        stopAnimation()
        cropInteracting = true
    }

    fun endCropInteraction() {
        cropBox = null
        cropInteracting = false
    }

    /** The box and the photo together again: the crop on the largest box that fits, now or on a spring. */
    fun fitToCrop(crop: CropRect, animated: Boolean) {
        cropRect = crop
        val target = CropViewMath.fittedTransform(crop, containerWidth, containerHeight, imageWidth, imageHeight)
        if (animated) animateTo(target) else {
            stopAnimation()
            transform = target
        }
    }

    /**
     * One step of a pinch and drag on the photo in the crop tool: the box stays where it is and the photo moves under it.
     * Returns the crop that the box now shows.
     */
    fun cropTransformBy(focal: Offset, pan: Offset, zoom: Float): CropRect {
        val box = cropBox ?: ZoomMath.cropBox(screenFrame(), cropRect).also {
            cropBox = it
            beginCropInteraction()
        }
        transform = CropViewMath.transformBy(
            transform, focal.x, focal.y, pan.x, pan.y, zoom, box, containerWidth, containerHeight, imageWidth, imageHeight,
        )
        return CropViewMath.cropShownBy(box, screenFrame())
    }

    private fun placed(): ViewTransform =
        if (cropActive && !cropInteracting) {
            CropViewMath.fittedTransform(cropRect, containerWidth, containerHeight, imageWidth, imageHeight)
        } else {
            clamped(transform)
        }

    fun setContainer(width: Float, height: Float) {
        containerWidth = width
        containerHeight = height
        if (cropActive) stopAnimation()
        transform = placed()
    }

    /** The size of the picture on show, which changes with a crop or a turn. */
    fun setPhoto(width: Int, height: Int) {
        if (width == imageWidth && height == imageHeight) return
        imageWidth = width
        imageHeight = height
        if (cropActive) stopAnimation()
        transform = placed()
    }

    /** Where the photo is drawn when fitted (the zoom not applied). */
    fun fitFrame(): PhotoFrame = ZoomMath.fitFrame(containerWidth, containerHeight, imageWidth, imageHeight)

    /** Where the photo is drawn on screen now. */
    fun screenFrame(): PhotoFrame = ZoomMath.screenFrame(transform, containerWidth, containerHeight, imageWidth, imageHeight)

    /** One step of a pinch and drag; [focal] is the middle of the fingers. */
    fun transformBy(focal: Offset, pan: Offset, zoom: Float) {
        if (cropActive) return // in the crop tool the photo moves by cropTransformBy
        transform = ZoomMath.transformBy(
            transform, focal.x, focal.y, pan.x, pan.y, zoom, containerWidth, containerHeight, imageWidth, imageHeight,
        )
    }

    fun stopAnimation() {
        animation?.cancel()
        animation = null
    }

    fun reset() {
        stopAnimation()
        transform = ViewTransform.Fit
    }

    fun animateToFit() = animateTo(ViewTransform.Fit)

    /** Double tap: back to fit when zoomed in, otherwise in around [focal]. */
    fun toggleZoom(focal: Offset) = animateTo(
        ZoomMath.doubleTapTarget(transform, focal.x, focal.y, containerWidth, containerHeight, imageWidth, imageHeight),
    )

    private fun animateTo(target: ViewTransform) {
        stopAnimation()
        val from = transform
        animation = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            ) { fraction, _ -> transform = ZoomMath.lerp(from, target, fraction) }
        }
    }

    private fun clamped(t: ViewTransform) = ZoomMath.clamp(t, containerWidth, containerHeight, imageWidth, imageHeight)
}

@Composable
fun rememberEditorViewport(): EditorViewportState {
    val scope = rememberCoroutineScope()
    return remember { EditorViewportState(scope) }
}

/**
 * The editor's viewport: the photo fills it, and it can be zoomed and moved. Give it padding from the outside to keep
 * the photo (zoomed in too) away from the screen's edges, as the crop tool does. [photo] is drawn inside the zoomed layer
 * (the picture and the markup, which then stay exactly aligned and scale with it); [overlay] is drawn on top in
 * screen space, so that it keeps a constant size when zoomed (the crop box and its handles).
 *
 * How it lives with the tools, which have touch handling of their own (Crop, Markup): the viewport watches every
 * gesture first (`PointerEventPass.Initial`, before the tools see it) and asks [GestureRouter] who owns it.
 *  - The tool owns it: the viewport does not touch the events, and the tool works as before.
 *  - The photo owns it (a finger away from anything the tool owns, or two fingers): the viewport zooms and moves the
 *    photo and consumes the events, so a tool that had started, for instance a line being drawn, is cancelled.
 * [isToolTarget] says whether a finger at a screen position is on something the tool owns (a crop corner or side, a
 * markup item). [isPinchOnTool] says whether two fingers around a screen position are on the chosen
 * markup item. Double tap toggles fit and zoomed in (not while drawing or cropping). In the crop tool the photo moves
 * under a box that stays where it is: [onCropByPhoto] gets the crop the box shows after every step, [onCropByPhotoEnd]
 * says the gesture is over (see [CropViewMath]). Press and hold on the photo calls
 * [onHoldOriginal] with true, and with false when the finger lifts.
 */
@Composable
fun EditorViewport(
    viewport: EditorViewportState,
    touchMode: TouchMode,
    isToolTarget: (Offset) -> Boolean,
    isPinchOnTool: (Offset) -> Boolean,
    onHoldOriginal: (Boolean) -> Unit,
    onCropByPhoto: (CropRect) -> Unit,
    onCropByPhotoEnd: () -> Unit,
    modifier: Modifier = Modifier,
    photo: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val currentMode by rememberUpdatedState(touchMode)
    val currentIsToolTarget by rememberUpdatedState(isToolTarget)
    val currentIsPinchOnTool by rememberUpdatedState(isPinchOnTool)
    val currentOnHold by rememberUpdatedState(onHoldOriginal)
    val currentOnCropByPhoto by rememberUpdatedState(onCropByPhoto)
    val currentOnCropByPhotoEnd by rememberUpdatedState(onCropByPhotoEnd)
    val feedback = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .onSizeChanged { viewport.setContainer(it.width.toFloat(), it.height.toFloat()) }
            // 1. Pinch and drag. Initial pass: the viewport sees the gesture before the tools do.
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    viewport.stopAnimation()
                    val oneFinger = GestureRouter.oneFinger(currentMode, currentIsToolTarget(down.position))
                    var photoOwns = false
                    var secondFingerSeen = false
                    var travelled = Offset.Zero
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (!photoOwns) {
                            if (pressed >= 2 && !secondFingerSeen) {
                                secondFingerSeen = true
                                val middle = event.calculateCentroid(useCurrent = true)
                                val onTool = middle != Offset.Unspecified && currentIsPinchOnTool(middle)
                                photoOwns = GestureRouter.twoFingers(currentMode, onTool) == GestureOwner.Photo
                            } else if (!secondFingerSeen && pressed == 1 && oneFinger == GestureOwner.Photo) {
                                // Not before the finger has really moved, so that a tap still reaches the tool.
                                travelled += event.calculatePan()
                                if (travelled.getDistance() > slop) photoOwns = true
                            }
                        }
                        if (photoOwns) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f || pan != Offset.Zero) {
                                val focal = event.calculateCentroid(useCurrent = false)
                                if (viewport.cropActive) {
                                    currentOnCropByPhoto(viewport.cropTransformBy(focal, pan, zoom))
                                } else {
                                    viewport.transformBy(focal, pan, zoom)
                                }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (photoOwns && viewport.cropInteracting) {
                        // The crop moved with the photo: one step for Undo, then the box and the photo come together.
                        currentOnCropByPhotoEnd()
                        viewport.endCropInteraction()
                    }
                }
            }
            // 2. Double tap, and press and hold. Main pass: a tool that used the touch has consumed it by then.
            .pointerInput(Unit) {
                var holding = false
                detectTapGestures(
                    onDoubleTap = { offset ->
                        if (GestureRouter.allowsDoubleTapZoom(currentMode)) {
                            feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            viewport.toggleZoom(offset)
                        }
                    },
                    onLongPress = { offset ->
                        if (GestureRouter.allowsHoldForOriginal(currentMode, currentIsToolTarget(offset))) {
                            holding = true
                            feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnHold(true)
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (holding) {
                            holding = false
                            currentOnHold(false)
                        }
                    },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Only the photo is clipped to the viewport: the overlay (the crop handles) may reach past its edge.
                .clipToBounds()
                .graphicsLayer {
                    val t = viewport.transform
                    scaleX = t.scale
                    scaleY = t.scale
                    translationX = t.offsetX
                    translationY = t.offsetY
                },
            content = photo,
        )
        overlay()
    }
}

package com.femi.gallery.presentation.editor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text, not a behaviour test (the editor is Compose, which these tests cannot run). The editor's
 * layout and touch handling rest on a few rules that an unrelated edit could quietly break: the photo fills the
 * middle and is zoomed by one viewport that decides who gets each gesture, the tools open a slim strip (not a sheet),
 * the bars are tonal and opaque, and nothing is coloured by hand. The maths behind it is tested in ViewTransformTest,
 * GestureRouterTest and CropHitTestTest.
 */
class EditorGuardTest {

    private fun source(relative: String): String {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            for (root in listOf("src/main/java", "app/src/main/java")) {
                val file = File(dir, "$root/com/femi/gallery/$relative")
                if (file.exists()) return file.readText()
            }
            dir = dir.parentFile
        }
        error("Source file not found: $relative")
    }

    private val screen get() = source("presentation/editor/EditorScreen.kt")
    private val strips get() = source("presentation/editor/EditorStrips.kt")
    private val viewport get() = source("presentation/editor/EditorViewport.kt")
    private val markupOverlay get() = source("presentation/editor/MarkupOverlay.kt")
    private val cropOverlay get() = source("presentation/editor/CropOverlay.kt")
    private val markupPanel get() = source("presentation/editor/MarkupPanel.kt")
    private val editorSlider get() = source("presentation/editor/EditorSlider.kt")
    private val controls get() = source("presentation/common/ExpressiveControls.kt")

    @Test
    fun thePhotoAndItsOverlaysLiveInOneViewport() {
        val canvas = screen.substringAfter("private fun EditorCanvas(")
        assertTrue("the canvas must be built on EditorViewport", canvas.contains("EditorViewport("))
        val photoPart = canvas.substringAfter("photo = {").substringBefore("overlay = {")
        assertTrue("the markup is drawn inside the zoomed layer, so it scales with the photo", photoPart.contains("MarkupOverlay("))
        assertFalse("the crop box is drawn in screen space, not scaled with the photo", photoPart.contains("CropOverlay("))
        assertTrue("the crop box is the viewport's overlay", canvas.substringAfter("overlay = {").contains("CropOverlay("))
    }

    @Test
    fun theViewportDecidesWhoOwnsAGestureBeforeTheToolsSeeIt() {
        assertTrue("the zoom handler watches the Initial pass", viewport.contains("PointerEventPass.Initial"))
        assertTrue("ownership comes from GestureRouter", viewport.contains("GestureRouter.oneFinger(") && viewport.contains("GestureRouter.twoFingers("))
        assertTrue("the viewport scales the photo layer", viewport.contains("graphicsLayer"))
        assertTrue("the viewport clips what is zoomed out of its bounds", viewport.contains("clipToBounds()"))
    }

    @Test
    fun theToolsStopWhenTheViewportTakesAGesture() {
        val consumedChecks = Regex("""isConsumed""").findAll(markupOverlay).count()
        assertTrue("the markup overlay must stop on consumed events (drawing and moving items), found $consumedChecks", consumedChecks >= 2)
        assertTrue("the crop overlay reports the end of a drag (one step for Undo)", cropOverlay.contains("onDragEnd"))
        assertTrue("the crop overlay uses the shared hit test", cropOverlay.contains("CropHitTest.at("))
        assertTrue("the screen asks the same hit test", screen.contains("CropHitTest.at("))
    }

    @Test
    fun theControlsAreASlimStripAboveOneRowOfTools() {
        for (file in listOf(screen, strips)) {
            assertFalse("no bottom sheet in the editor: a tool opens a slim strip", file.contains("ModalBottomSheet") || file.contains("ExpressiveBottomSheet"))
        }
        assertTrue("one scrolling row of tools", strips.contains("internal fun ToolRow(") && strips.contains("horizontalScroll("))
        assertTrue("the strip opens and closes", screen.contains("AnimatedVisibility("))
        assertFalse("the photo gets no padding of its own", screen.substringAfter("private fun EditorCanvas(").contains("padding(16.dp)"))
    }

    @Test
    fun theBarsAreTonalAndOpaque() {
        val bars = screen.substringBefore("/** Brings the photo back to fit")
        val backgrounds = Regex("""\.background\([^)]*\)""").findAll(bars).map { it.value }.filterNot { it.contains("scrim") }.toList()
        assertTrue("the top and the bottom bar must paint a background, found ${backgrounds.size}", backgrounds.size >= 2)
        for (background in backgrounds) {
            assertTrue("a bar must be surfaceContainer, got: $background", background.contains("surfaceContainer"))
            assertFalse("a bar must be opaque, got: $background", background.contains("alpha"))
        }
    }

    @Test
    fun nothingIsColouredByHandAndHapticsGoThroughTheGate() {
        for ((name, text) in listOf(
            "EditorScreen.kt" to screen,
            "EditorStrips.kt" to strips,
            "EditorViewport.kt" to viewport,
            "MarkupPanel.kt" to markupPanel,
            "EditorSlider.kt" to editorSlider,
            "ExpressiveControls.kt" to controls,
        )) {
            assertFalse("$name: no hard-coded colour (dark mode, wallpaper colours)", Regex("""Color\(0x""").containsMatchIn(text))
            assertFalse("$name: no Color.White, Black, Gray or DarkGray", Regex("""Color\.(White|Black|Gray|DarkGray)""").containsMatchIn(text))
            assertFalse("$name: no direct view haptics, they would bypass the gate", text.contains("view.performHapticFeedback"))
        }
        assertTrue("haptics come from LocalHapticFeedback", strips.contains("LocalHapticFeedback.current") && viewport.contains("LocalHapticFeedback.current"))
        assertTrue("the tools have the spring press", strips.contains("springyPress("))
    }

    @Test
    fun theTopBarUsesTheExpressiveButtons() {
        for (plain in listOf("IconButton(", "TextButton(")) {
            val hits = Regex("""(^|[^A-Za-z])${Regex.escape(plain)}""").findAll(screen).count()
            assertEquals("EditorScreen.kt uses a plain $plain: use ViewerIconButton", 0, hits)
        }
        for (label in listOf("markup_undo", "editor_redo", "editor_close", "editor_save")) {
            assertTrue("the top bar must have $label", screen.contains("R.string.$label"))
        }
    }

    @Test
    fun theCropToolInsetsThePhotoFromTheBackGestureZone() {
        val canvas = screen.substringAfter("private fun EditorCanvas(")
        assertTrue("the inset follows the system gesture insets", canvas.contains("WindowInsets.systemGestures"))
        assertTrue("the inset eases in and out", canvas.contains("animateDpAsState("))
        assertTrue("the viewport is padded by the inset", canvas.contains("padding(horizontal = sideInset"))
        assertTrue("the crop box has side handles", canvas.contains("onDragEdge = viewModel::dragCropEdge") && cropOverlay.contains("CropTouch.Edge"))
    }

    @Test
    fun onlyThePhotoIsClippedToTheViewportSoTheHandlesAreNotCutOff() {
        val clips = Regex("""\.clipToBounds\(\)""").findAll(viewport).map { it.range.first }.toList()
        assertEquals("exactly one clip, on the photo layer", 1, clips.size)
        assertTrue("the clip is on the zoomed photo layer, after the viewport's own modifiers", clips.single() > viewport.indexOf("onSizeChanged {"))
        assertTrue("the clip sits right before the layer's transform", viewport.substringAfter(".clipToBounds()").trimStart().startsWith(".graphicsLayer"))
    }

    @Test
    fun theEditorOffersRevertToOriginalWhereTheViewerDoes() {
        assertTrue("a Revert item in the menu, only when there is an original", screen.contains("if (canRevert)") && screen.contains("R.string.action_revert_original"))
        assertTrue("it asks first, as unsaved edits are lost", screen.contains("confirmRevert") && screen.contains("R.string.editor_revert_title"))
        val viewModel = source("presentation/editor/EditorViewModel.kt")
        assertTrue("it uses the same use cases as the viewer", viewModel.contains("CanRevertOriginalUseCase") && viewModel.contains("RevertOriginalUseCase"))
    }

    @Test
    fun theViewerFadesIntoTheEditorInsteadOfFlyingToTheGrid() {
        val app = source("presentation/GalleryApp.kt")
        val onEdit = app.substringAfter("onEdit = { uri ->").substringBefore("},")
        assertTrue("Edit hands over to the editor", onEdit.contains("beginHandOverToEditor()"))
        assertFalse("Edit must not fly the photo into its grid cell", onEdit.contains(".close()"))
        assertTrue("the editor says when its photo is on screen", screen.contains("onReady()"))
        assertTrue("the nav host connects that to the viewer", source("presentation/navigation/GalleryNavHost.kt").contains("onReady = viewerSession::finishHandOverToEditor"))
        assertTrue("the grid keeps counting the viewer as showing while the editor is open", app.contains("viewerShowing || editorShowing"))
    }

    @Test
    fun theStripsUseTheExpressiveControlsNotThePlainMaterialOnes() {
        for ((name, text) in listOf("EditorScreen.kt" to screen, "EditorStrips.kt" to strips, "MarkupPanel.kt" to markupPanel)) {
            for (plain in listOf("FilterChip", "AssistChip", "Button", "TextButton", "OutlinedButton", "IconButton", "Slider")) {
                val hits = Regex("""(^|[^A-Za-z])$plain\(""").findAll(text).count()
                assertEquals("$name uses a plain $plain: use ExpressiveChip, ExpressivePillButton, ViewerIconButton or EditorSlider", 0, hits)
            }
        }
        assertTrue("the sliders are the editor's slider", strips.contains("EditorSlider(") && markupPanel.contains("EditorSlider("))
        assertTrue("the chips are expressive", strips.contains("ExpressiveChip(") && markupPanel.contains("ExpressiveChip("))
        assertTrue("Save is an expressive pill", screen.contains("ExpressivePillButton("))
    }

    @Test
    fun cornersAndRingsThatSpringAreNeverNegative() {
        for ((name, text) in listOf("ExpressiveControls.kt" to controls, "EditorStrips.kt" to strips, "MarkupPanel.kt" to markupPanel)) {
            if (text.contains("animateDpAsState(")) {
                assertTrue("$name: a spring can overshoot below zero, clamp with coerceAtLeast(0.dp)", text.contains("coerceAtLeast(0.dp)"))
            }
        }
    }

    @Test
    fun theCropHandlesFeelTheTouch() {
        assertTrue("a tick when a handle is grabbed, through the gate", cropOverlay.contains("LocalHapticFeedback.current") && cropOverlay.contains("performHapticFeedback"))
        assertTrue("the grabbed handle is highlighted", cropOverlay.contains("var active") && cropOverlay.contains("activeColor"))
        assertTrue("the sliders tick through the gate", editorSlider.contains("SliderDetents.crossed(") && editorSlider.contains("LocalHapticFeedback.current"))
    }

    @Test
    fun theSharpPatchIsAskedForOnlyWhereItCanMatchAndIsDrawnWithThePreviewInTheZoomedLayer() {
        val canvas = screen.substringAfter("private fun EditorCanvas(")
        assertTrue("not while cropping, with the original held, or saving", canvas.contains("val patchesWanted = !cropping && !showingOriginal && !state.saving && RegionMath.isEligible(state.edit)"))
        assertTrue("it waits for the zoom to settle and drops the old read when the zoom moves on", canvas.contains(".debounce(SharpPatchSettleMs).collectLatest"))
        assertTrue("and starts again when a turn, a flip or the crop changes", canvas.contains("state.edit.rotationTurns") && canvas.contains("state.edit.crop,"))
        val photoPart = canvas.substringAfter("photo = {").substringBefore("overlay = {")
        val layer = photoPart.indexOf("SharpPatchLayer(")
        assertTrue("the patch is drawn in the zoomed layer", layer > 0)
        assertTrue("above the preview and below the markup", photoPart.indexOf("Image(") < layer && layer < photoPart.indexOf("MarkupOverlay("))
        assertTrue("with the same colour filter as the preview", photoPart.substring(layer).substringBefore("MarkupOverlay(").contains("colorFilter = colorFilter"))
        val model = source("presentation/editor/EditorViewModel.kt")
        assertTrue("the photo is closed with the view model", model.contains("override fun onCleared()") && model.contains("regions?.close()"))
    }

    @Test
    fun theFullSizeReaderIsOnlyUsedForFormatsWhoseOrientationItGetsRight() {
        val reader = source("data/edit/RegionReader.kt")
        assertTrue("only JPEG, PNG and WebP", reader.contains("setOf(\"image/jpeg\", \"image/png\", \"image/webp\")") && reader.contains("!in SUPPORTED"))
        assertTrue("the decoder is used by one thread at a time", reader.contains("Mutex()") && reader.contains("lock.withLock"))
        assertTrue("and the editor falls back to the preview when it cannot open", source("data/edit/BitmapEditor.kt").contains("runCatching { RegionReader.open(") && source("data/edit/BitmapEditor.kt").contains(".getOrNull()"))
    }
}

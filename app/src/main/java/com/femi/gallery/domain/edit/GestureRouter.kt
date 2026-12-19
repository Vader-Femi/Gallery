package com.femi.gallery.domain.edit

/** What a touch on the photo does in the editor right now. */
enum class TouchMode {
    /** No tool takes touches (nothing open, Adjust, Filters): the photo moves and zooms. */
    PhotoOnly,

    /** The crop tool: its corners and its sides take a finger (the inside of the box moves the photo under it). */
    Crop,

    /** Markup, drawing: a finger draws. */
    MarkupDraw,

    /** Markup, text and stickers: a finger on an item moves it. */
    MarkupMove,
}

enum class GestureOwner { Photo, Tool }

/**
 * Who gets a gesture when the photo can be zoomed and moved and the open tool has touch handling of its own (Crop,
 * Markup). Rules: a finger on something the tool owns (a crop corner or side, a text or sticker)
 * goes to the tool; drawing always does; a finger anywhere else moves the photo. Two fingers zoom the photo, except
 * in Markup text and stickers when they are on the chosen item (then they scale and turn it). A gesture keeps its
 * owner until all fingers are up, except that a second finger arriving takes it from a single-finger tool gesture.
 */
object GestureRouter {

    /** The owner of a one-finger gesture that started on something the tool owns ([onToolTarget]) or not. */
    fun oneFinger(mode: TouchMode, onToolTarget: Boolean): GestureOwner = when (mode) {
        TouchMode.PhotoOnly -> GestureOwner.Photo
        TouchMode.MarkupDraw -> GestureOwner.Tool
        TouchMode.Crop, TouchMode.MarkupMove -> if (onToolTarget) GestureOwner.Tool else GestureOwner.Photo
    }

    /** The owner once a second finger is down; [pinchOnToolTarget]: the middle of the fingers is on the chosen item. */
    fun twoFingers(mode: TouchMode, pinchOnToolTarget: Boolean): GestureOwner =
        if (mode == TouchMode.MarkupMove && pinchOnToolTarget) GestureOwner.Tool else GestureOwner.Photo

    /**
     * A double tap zooms, except while drawing (a tap there leaves a dot) and in the crop tool (there the box and the
     * photo are always brought together after a gesture, see [CropViewMath]).
     */
    fun allowsDoubleTapZoom(mode: TouchMode): Boolean = mode != TouchMode.MarkupDraw && mode != TouchMode.Crop

    /** Press and hold shows the original, but only where a finger would move the photo anyway. */
    fun allowsHoldForOriginal(mode: TouchMode, onToolTarget: Boolean): Boolean =
        oneFinger(mode, onToolTarget) == GestureOwner.Photo
}

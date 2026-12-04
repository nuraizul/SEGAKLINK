package dev.caraalink.video

import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * Horizontal fling on a view: left calls [onSwipeLeft], right calls [onSwipeRight].
 * Returns false from the touch listener so taps still reach buttons and tiles.
 */
fun attachSwipe(view: View, onSwipeLeft: (() -> Unit)?, onSwipeRight: (() -> Unit)?) {
    val detector = GestureDetector(view.context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val dx = e2.x - (e1?.x ?: e2.x)
            if (abs(dx) < 200f || abs(velocityX) < 800f || abs(velocityX) < abs(velocityY)) return false
            if (dx < 0) onSwipeLeft?.invoke() else onSwipeRight?.invoke()
            return true
        }
    })
    view.setOnTouchListener { _, event ->
        detector.onTouchEvent(event)
        false
    }
}

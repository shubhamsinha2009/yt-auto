package com.shubhamsinha2009.cartube

import org.json.JSONObject

// Car video gestures. Points and rects (left, top, right, bottom) are in car surface pixels.

// The host turns a double tap into onScale with factor 2 (a map zoom) and drops both taps: seconds to skip, 0 for none.
internal fun doubleTapSkip(onWatch: Boolean, scale: Float, x: Float, y: Float, player: List<Float>?): Int {
    if (!onWatch || scale != 2f || player == null) return 0
    val (l, t, r, b) = player
    if (x !in l..r || y !in t..b) return 0
    return if (x < (l + r) / 2) -10 else 10
}

// Total the bubble shows: double taps on the same side within 1 s add up.
internal fun addSkip(total: Int, at: Long, skip: Int, now: Long) =
    if (total != 0 && (total > 0) == (skip > 0) && now - at <= 1000) total + skip else skip

// Tap on YouTube's progress bar (null while its controls are hidden): where to seek, or null to pass the tap on.
internal fun barTapMs(x: Float, y: Float, bar: List<Float>?, durationMs: Long): Long? {
    if (bar == null || durationMs <= 0) return null
    val (l, t, r, b) = bar
    if (r <= l || x !in l..r || y !in t..b) return null
    return ((x - l) / (r - l) * durationMs).toLong()
}

// A drag seeks when it starts mostly sideways on a video with a known duration; otherwise it scrolls the page.
internal fun dragSeeks(onWatch: Boolean, durationMs: Long, dx: Float, dy: Float) =
    onWatch && durationMs > 0 && kotlin.math.abs(dx) > kotlin.math.abs(dy)

// Off a video a sideways drag scrolls the feed's filter chips (the host gives no finger position, and the chip bar is
// the page's one sideways strip worth reaching); any other drag scrolls the page.
internal fun dragScrollsChips(onWatch: Boolean, dx: Float, dy: Float) = !onWatch && kotlin.math.abs(dx) > kotlin.math.abs(dy)

// Scrolls the feed's chip bar by [dx] CSS px (positive shows chips further right); nothing on pages without one.
internal fun jsScrollChips(dx: Int) = "(e=>e&&e.scrollBy($dx,0))(document.querySelector('.chip-bar-contents'))"

// The player's width is the whole video; [fingerDx] is positive to the right.
internal fun dragTargetMs(startMs: Long, fingerDx: Float, width: Float, durationMs: Long): Long {
    val dur = durationMs.coerceAtLeast(0L)
    if (width <= 0f || dur == 0L) return startMs.coerceIn(0L, dur)
    return (startMs + fingerDx / width * dur).toLong().coerceIn(0L, dur)
}

// "target / duration" and the signed difference from where the drag started.
internal fun dragLabel(targetMs: Long, durationMs: Long, startMs: Long): Pair<String, String> {
    val diff = targetMs / 1000 - startMs / 1000
    return "${clock(targetMs / 1000)} / ${clock(durationMs / 1000)}" to (if (diff < 0) "-" else "+") + clock(kotlin.math.abs(diff))
}

// Player and progress bar in surface px, the main video's duration and time; read from the page when a gesture lands.
internal class Geometry(val player: List<Float>?, val bar: List<Float>?, val durationMs: Long, val positionMs: Long)

/** [json] from JS_GEOMETRY (page px) in surface px: times [density], from the WebView's corner [left], [top]. */
internal fun parseGeometry(json: String?, density: Float, left: Int, top: Int): Geometry {
    // Unreadable page: no player, no bar, no duration, so the gesture falls back to what it did before.
    val o = runCatching { JSONObject(json) }.getOrNull() ?: JSONObject()
    fun rect(k: String) = o.optJSONArray(k)?.let { a -> List(4) { (a.getDouble(it) * density).toFloat() + if (it % 2 == 0) left else top } }
    return Geometry(rect("p"), rect("b"), (o.optDouble("d", 0.0) * 1000).toLong(), (o.optDouble("t", 0.0) * 1000).toLong())
}

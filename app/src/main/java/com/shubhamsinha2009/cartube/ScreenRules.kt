package com.shubhamsinha2009.cartube

// Car's Tocar/Pausar: only with a video to control - a video page (playing or paused) or one playing elsewhere (miniplayer).
internal fun playToggleShown(url: String, playing: Boolean) = playing || videoIdFromUrl(url) != null

/**
 * The car's side strip (spec prev-next): on a video, previous, next (only when YouTube has one), aspect and settings;
 * elsewhere settings only, as the aspect changes nothing off a video (spec critique-fixes). The host allows four.
 */
internal fun mapStrip(onWatch: Boolean, hasNext: Boolean) =
    if (!onWatch) listOf("goto", "settings") else listOfNotNull("previous", "next".takeIf { hasNext }, "settings")

// The car's strips stay up while a video is stopped (spec video-title); the flag needs Car API 4.
internal fun stripsPinned(onWatch: Boolean, playing: Boolean, carApi: Int) = onWatch && !playing && carApi >= 4

// The car's strips are up when the visible area shrinks into the stable one, the part they never cover (spec
// title-with-strips). On the DHU 800x400: idle [12,12,788,388], strips and stable [12,88,712,388]. A media card
// beside the app shrinks the page too, and reads as no strips.
internal fun stripsShown(w: Int, h: Int, area: List<Int>?, stable: List<Int>?): Boolean {
    if (area == null || stable == null || webViewBounds(w, h, area) != listOf(0, 0, w, h)) return false
    val (l, t, r, b) = area
    val (sl, st, sr, sb) = stable
    return l >= sl && t >= st && r <= sr && b <= sb
}

// Tells the page whether the car's strips are up, for the video title (yta-strips on <html>).
internal fun stripsJs(shown: Boolean) = "document.documentElement.classList.toggle('yta-strips',$shown)"

/**
 * Script for previous, from the car's side strip and from the steering wheel / media card alike: the previous video
 * in YouTube's queue when there is one, else the start of the current video.
 */
internal fun previousJs(hasPrevious: Boolean) = if (hasPrevious) JS_PREVIOUS else JS_RESTART

/**
 * Whether a video that [ended] (for [endedForMs]) should start the countdown back to the start page (spec video-end):
 * with autoplay off ([autonav] false) nothing comes next, so at once; on or unknown, only if YouTube opened nothing in
 * 10 s.
 */
internal fun endCountdownDue(ended: Boolean, autonav: Boolean?, endedForMs: Long) =
    ended && (autonav == false || endedForMs >= 10_000)

/**
 * Whether the car starts the next video itself as a video [ended] on page [url] (spec next-video): only outside a
 * playlist (YouTube already moves a playlist on at once), with autoplay ([autonav]) known to be on (YouTube would wait
 * about 10 s), once per end ([sent] is whether it already did), and only when the player's own video ([playerVideo])
 * is the URL's: during an ad the player holds the ad, whose end is not the video's.
 */
internal fun earlyNextDue(ended: Boolean, autonav: Boolean?, url: String, sent: Boolean, playerVideo: String) =
    ended && autonav == true && !sent && !Regex("[?&]list=").containsMatchIn(url) && playerVideo == videoIdFromUrl(url)

internal const val GESTURE_HINT_SESSIONS = 3

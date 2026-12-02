package com.shubhamsinha2009.cartube

import android.content.Context
import android.content.SharedPreferences

// Player quality names (YouTube's) -> label string ids. "medium" (360p) is the bandwidth-saving default.
internal val QUALITIES = linkedMapOf(
    // Six options: car hosts truncate lists while driving, and 144p isn't worth a slot.
    "auto" to R.string.quality_auto, "small" to R.string.quality_240, "medium" to R.string.quality_360,
    "large" to R.string.quality_480, "hd720" to R.string.quality_720, "hd1080" to R.string.quality_1080,
)

// Settings, shared by the car's SettingsScreen and the phone's menu. Stored values are the option keys;
// titles and option labels are string resource ids, resolved in the device's language.
internal class Choice(val key: String, val title: Int, val options: Map<String, Int>, val default: String)
internal class Flag(val key: String, val title: Int, val default: Boolean = true)

internal val QUALITY = Choice("quality", R.string.quality_title, QUALITIES, "medium")
internal val SPEED = Choice(
    "speed", R.string.speed_title,
    linkedMapOf(
        "0.75" to R.string.speed_075, "1" to R.string.speed_normal, "1.25" to R.string.speed_125,
        "1.5" to R.string.speed_150, "1.75" to R.string.speed_175, "2" to R.string.speed_200,
    ),
    "1",
)
internal val HOME_PAGE = Choice(
    "home", R.string.home_title,
    linkedMapOf(
        "https://m.youtube.com" to R.string.home_home,
        "https://m.youtube.com/feed/subscriptions" to R.string.subscriptions,
        "https://m.youtube.com/feed/history" to R.string.history,
        "https://m.youtube.com/feed/playlists" to R.string.playlists,
    ),
    "https://m.youtube.com",
)
internal val TEXT_ZOOM = Choice(
    "textZoom", R.string.text_size_title,
    linkedMapOf("100" to R.string.zoom_100, "115" to R.string.zoom_115, "130" to R.string.zoom_130, "150" to R.string.zoom_150),
    "130",
)
// Keys are the CSS object-fit values applied to the video on /watch.
internal val ASPECT = Choice(
    "aspect", R.string.aspect_title,
    linkedMapOf("contain" to R.string.aspect_fit, "cover" to R.string.aspect_fill, "fill" to R.string.aspect_stretch),
    "cover", // fills the car screen; the button switches it (and the switch is kept, see nextAspect)
)
internal val CHOICES = listOf(QUALITY, SPEED, ASPECT, HOME_PAGE, TEXT_ZOOM)
// Flags default to on (the behavior before they were settings), except captions and audio-only while moving.
internal val FLAGS = listOf(
    Flag("skipAds", R.string.flag_skip_ads),
    Flag("sponsorBlock", R.string.flag_sponsor_block),
    Flag("audioWhileMoving", R.string.flag_audio_while_moving, default = false),
    Flag("fullscreen", R.string.flag_fullscreen),
    Flag("background", R.string.flag_background),
    Flag("captions", R.string.flag_captions, default = false),
    Flag("navOverlay", R.string.flag_nav_overlay), // needs notification access, asked on the phone (see Prefs)
)

// Car settings (setting key, icon), in order: only what a driver changes while watching; the rest is on the phone.
internal val CAR_SETTINGS = listOf(
    QUALITY.key to R.drawable.ic_high_quality,
    SPEED.key to R.drawable.ic_speed,
    ASPECT.key to R.drawable.ic_aspect_ratio,
    "captions" to R.drawable.ic_closed_caption,
    "navOverlay" to R.drawable.ic_navigation,
)

// Phone settings layout: group title -> setting keys, in order. Keys are those of CHOICES and FLAGS, unchanged.
internal val PHONE_GROUPS = listOf(
    R.string.group_playback to listOf("quality", "speed", "aspect", "captions", "fullscreen"),
    R.string.group_ads to listOf("skipAds", "sponsorBlock"),
    R.string.group_car to listOf("audioWhileMoving", "background", "navOverlay", "home", "textZoom"),
)
// Phone settings row icon per setting key.
internal val SETTING_ICONS = mapOf(
    "quality" to R.drawable.ic_high_quality, "speed" to R.drawable.ic_speed, "aspect" to R.drawable.ic_aspect_ratio,
    "captions" to R.drawable.ic_closed_caption, "fullscreen" to R.drawable.ic_fullscreen, "skipAds" to R.drawable.ic_block,
    "sponsorBlock" to R.drawable.ic_fast_forward, "audioWhileMoving" to R.drawable.ic_headphones,
    "background" to R.drawable.ic_picture_in_picture_alt, "home" to R.drawable.ic_home, "textZoom" to R.drawable.ic_format_size,
    "navOverlay" to R.drawable.ic_navigation,
)
// Summary shown under each phone switch: what it does, in the driver's words.
internal val SWITCH_SUMMARIES = mapOf(
    "skipAds" to R.string.summary_skip_ads, "sponsorBlock" to R.string.summary_sponsor_block,
    "audioWhileMoving" to R.string.summary_audio_while_moving, "fullscreen" to R.string.summary_fullscreen,
    "background" to R.string.summary_background, "captions" to R.string.summary_captions,
    "navOverlay" to R.string.summary_nav_overlay,
)

// Label of option [key] of [c], in the device's language.
internal fun Context.label(c: Choice, key: String) = getString(c.options.getValue(key))

internal fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
internal fun choice(prefs: SharedPreferences, c: Choice) = prefs.getString(c.key, null)?.takeIf { it in c.options } ?: c.default
internal fun setChoice(prefs: SharedPreferences, c: Choice, v: String) {
    if (v in c.options) prefs.edit().putString(c.key, v).apply()
}
internal fun flag(prefs: SharedPreferences, key: String) =
    prefs.getBoolean(key, FLAGS.find { it.key == key }?.default ?: true)
internal fun setFlag(prefs: SharedPreferences, key: String, on: Boolean) = prefs.edit().putBoolean(key, on).apply()

// Aspect button (phone remote): saves the next mode in ASPECT's order (Ajustar -> Preencher -> Esticar -> Ajustar)
// as the default, so the pick stays for every video and run.
internal fun nextAspect(prefs: SharedPreferences): String {
    val keys = ASPECT.options.keys.toList()
    return keys[(keys.indexOf(choice(prefs, ASPECT)) + 1) % keys.size].also { setChoice(prefs, ASPECT, it) }
}

// Car home menu (url, title string id, icon): the pages YouTube's hidden tab bar led to. Playlists is its own feed
// (the library page is YouTube's "You" page, profile and history first).
internal val HOME_MENU = listOf(
    Triple("https://m.youtube.com", R.string.home_home, R.drawable.ic_home),
    Triple("https://m.youtube.com/feed/subscriptions", R.string.subscriptions, R.drawable.ic_subscriptions),
    Triple("https://m.youtube.com/feed/history", R.string.history, R.drawable.ic_history),
    Triple("https://m.youtube.com/feed/playlists", R.string.playlists, R.drawable.ic_video_library),
)

// Page the car screen opens on: the last one shown in this process, else the chosen home page.
internal fun startUrl(prefs: SharedPreferences, lastPage: String) = lastPage.ifEmpty { choice(prefs, HOME_PAGE) }

// Home button label (string id): the chosen home page's name (Home / Subscriptions / History).
internal fun homeLabel(prefs: SharedPreferences) = HOME_PAGE.options.getValue(choice(prefs, HOME_PAGE))

internal fun choice(ctx: Context, c: Choice) = choice(prefs(ctx), c)
internal fun setChoice(ctx: Context, c: Choice, v: String) = setChoice(prefs(ctx), c, v)
internal fun flag(ctx: Context, key: String) = flag(prefs(ctx), key)
internal fun setFlag(ctx: Context, key: String, on: Boolean) = setFlag(prefs(ctx), key, on)

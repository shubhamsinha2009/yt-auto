package com.shubhamsinha2009.cartube

import android.content.ContentProvider
import android.content.ContentValues
import android.media.MediaDescription
import android.media.browse.MediaBrowser
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.service.media.MediaBrowserService
import android.webkit.CookieManager
import android.webkit.WebView
import java.io.File
import java.net.URL
import kotlin.concurrent.thread

internal const val THUMBS_AUTHORITY = "com.shubhamsinha2009.cartube.thumbs"
internal val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

/**
 * Serves content://…thumbs/<videoId> as the video's i.ytimg.com thumbnail: Android Auto only loads
 * browse-list artwork from content:// URIs. Exported because the car host reads it; it only ever
 * returns public YouTube thumbnails, and the id regex blocks path tricks.
 */
// ponytail: cache dir grows unbounded (~15 KB per video); Android clears cacheDir under storage pressure
class ThumbProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = uri.lastPathSegment?.takeIf(::isVideoId) ?: throw java.io.FileNotFoundException(uri.toString())
        val dir = File(context!!.cacheDir, "thumbs")
        val file = File(dir, "$id.jpg")
        if (!file.exists()) {
            dir.mkdirs()
            // Unique temp file per call avoids races between concurrent thumbnail requests for the same video.
            val tmp = File.createTempFile(id, ".tmp", dir)
            try {
                val conn = URL("https://i.ytimg.com/vi/$id/mqdefault.jpg").openConnection().apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                }
                conn.getInputStream().use { input -> tmp.outputStream().use(input::copyTo) }
                if (!tmp.renameTo(file)) tmp.delete()
            } catch (e: Throwable) {
                tmp.delete()
                throw e
            }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

/** Title and subtitle (string ids) of the placeholder row shown when a feed has no videos. */
internal fun feedNotice(signedIn: Boolean, failed: Boolean) = when {
    !signedIn -> R.string.notice_signed_out to R.string.notice_signed_out_hint
    failed -> R.string.notice_failed to R.string.notice_failed_hint
    else -> R.string.notice_empty to R.string.notice_empty_hint
}

/**
 * Makes the app a media source for Android Auto: the now-playing card shows the session's
 * title/thumbnail, and the browse list offers history and subscriptions. Playback itself lives in
 * the navigation screen's WebView, so picking a video there needs that screen open.
 */
class MediaService : MediaBrowserService() {
    override fun onCreate() {
        super.onCreate()
        sessionToken = mediaSession(this).sessionToken
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) = BrowserRoot("root", null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        fun folder(id: String, title: String) =
            MediaBrowser.MediaItem(MediaDescription.Builder().setMediaId(id).setTitle(title).build(), MediaBrowser.MediaItem.FLAG_BROWSABLE)
        if (parentId == "root") {
            result.sendResult((FEEDS.map { (id, feed) -> folder(id, getString(feed.first)) } +
                folder(PLAYLISTS, getString(R.string.playlists))).toMutableList())
            return
        }
        val url = if (parentId == PLAYLISTS) "https://www.youtube.com/feed/playlists" else feedUrl(parentId)
            ?: return result.sendResult(mutableListOf())
        result.detach()
        thread {
            // SAPISID is the cookie Google sets on sign-in.
            val signedIn = "SAPISID=" in CookieManager.getInstance().getCookie(url).orEmpty()
            val fetched = runCatching {
                if (parentId == PLAYLISTS) parsePlaylists(fetchHtml(url)).map { (id, title) -> folder(LIST_PREFIX + id, title) }
                else fetchFeed(url, parentId)
            }
            val items = fetched.getOrDefault(emptyList()).ifEmpty {
                val (title, subtitle) = feedNotice(signedIn, fetched.isFailure)
                listOf(
                    MediaBrowser.MediaItem(
                        MediaDescription.Builder().setMediaId("empty").setTitle(getString(title)).setSubtitle(getString(subtitle)).build(),
                        0
                    )
                )
            }
            mainExecutor.execute { result.sendResult(items.toMutableList()) }
        }
    }
}

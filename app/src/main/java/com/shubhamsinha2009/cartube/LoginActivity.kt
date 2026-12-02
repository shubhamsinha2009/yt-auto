package com.shubhamsinha2009.cartube

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.media.session.MediaController
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout

// Phone sign-in banner: shown while signed out, unless closed since the last sign-in state change.
internal fun bannerShown(signedIn: Boolean, closedWhileSignedOut: Boolean) = !signedIn && !closedWhileSignedOut
// The car's gestures have no buttons: the first video played on a watch page shows them (gestureHint),
// while the video is on screen (not behind another app or the audio-only cover).
internal fun takeGestureHint(prefs: SharedPreferences, onWatch: Boolean, visible: Boolean, shownThisSession: Boolean): Boolean {
    if (!onWatch || !visible || shownThisSession) return false
    // A passenger or another driver uses the car too: the hint comes back on the first video of each car screen, for
    // the first GESTURE_HINT_SESSIONS of them. The old once-only flag counts as one.
    val shown = prefs.getInt("gestureHints", if (prefs.getBoolean("gestureHintShown", false)) 1 else 0)
    if (shown >= GESTURE_HINT_SESSIONS) return false
    prefs.edit().putInt("gestureHints", shown + 1).apply()
    return true
}

internal fun bannerClosed(prefs: SharedPreferences) = prefs.getBoolean("bannerClosed", false)
internal fun closeBanner(prefs: SharedPreferences) = prefs.edit().putBoolean("bannerClosed", true).apply()

/** Records the sign-in state [signedIn]; a change clears the banner's closing. True when it went from out to in. */
internal fun signInChanged(prefs: SharedPreferences, signedIn: Boolean): Boolean {
    val was = prefs.getBoolean("signedIn", signedIn) // first run: no change
    val edit = prefs.edit().putBoolean("signedIn", signedIn)
    if (was != signedIn) edit.putBoolean("bannerClosed", false)
    edit.apply()
    return !was && signedIn
}

// Google's sign-in for YouTube, back to the mobile site; the same link as the page's own "Fazer login".
private const val SIGN_IN_URL = "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=" +
    "https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Dm%26next%3D%252F"

/**
 * Phone launcher screen: YouTube, signed in or not (sign in from the page). WebView cookies are app-wide, so the car WebView
 * picks up the session. Google rejects embedded WebViews by the "; wv" UA token, hence the strip.
 */
// ponytail: UA trick can break if Google tightens WebView detection; fallback is a cookie export from a real browser
class LoginActivity : Activity() {
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) =
        locationAnswered()

    private var client: OfflineRetry? = null
    private var web: WebView? = null
    private var bar: RemoteBar? = null
    private var banner: View? = null
    // Phone -> car: the same session the steering wheel uses; it opens the video in the car, or keeps it for later.
    private val car by lazy { MediaController(this, mediaSession(this).sessionToken) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Spec app-bar-icon: the launcher icon beside "CarTube", the only cue that this is not the YouTube site.
        // Drawn at 32dp: at the bar's own size the adaptive icon fills its height and outweighs the title. The bar puts no
        // space between the icon and the title, so the icon carries 12dp of it on its end side (the left one in RTL).
        actionBar?.apply {
            val dp = resources.displayMetrics.density
            val px = (32 * dp).toInt()
            val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
            getDrawable(R.mipmap.ic_launcher)!!.apply { setBounds(0, 0, px, px) }.draw(android.graphics.Canvas(bmp))
            setIcon(android.graphics.drawable.LayerDrawable(arrayOf(android.graphics.drawable.BitmapDrawable(resources, bmp)))
                .apply { setLayerInsetEnd(0, (12 * dp).toInt()) })
            setDisplayShowHomeEnabled(true)
        }
        val offline = offlineView(this)
        val barBox = FrameLayout(this) // the remote bar sets its own visibility; this hides it on Google's sign-in
        val retrying = object : OfflineRetry(this, offline) {
            override fun onLoaded(view: WebView) {
                view.evaluateJavascript(PHONE_JS, null)
                checkSignIn()
            }

            // Every main-frame navigation, page loads and in-page ones alike.
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                barBox.visibility = if (isCarSignIn(url)) View.GONE else View.VISIBLE
            }
        }.also { client = it }
        bar = RemoteBar(this, car).also { barBox.addView(it) }
        val page = FrameLayout(this).apply {
            addView(WebView(context).also { web = it }.apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                settings.mediaPlaybackRequiresUserGesture = true // no autoplay on the phone; PHONE_JS pauses the rest
                addJavascriptInterface(object {
                    /** Sends [url]'s video to the car; false when it has no video id (the page then follows the link). */
                    @JavascriptInterface
                    fun cast(url: String): Boolean {
                        val id = videoIdFromUrl(url) ?: return false
                        runOnUiThread {
                            if (!carPlaying()) {
                                android.widget.Toast.makeText(
                                    this@LoginActivity, R.string.video_saved,
                                    android.widget.Toast.LENGTH_LONG,
                                ).show()
                            }
                            car.transportControls.playFromMediaId(id, null)
                        }
                        return true
                    }
                }, "remote")
                webViewClient = retrying
                // No sign-in required: the page's own "Fazer login" leads to accounts.google.com in this WebView.
                loadUrl("https://m.youtube.com")
            })
            addView(offline)
        }
        setContentView(android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(signInBanner().also { banner = it })
            addView(page, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
            addView(barBox)
        })
        checkSignIn()
        if (savedInstanceState == null) {
            // Audio-only turned on in the car: the car can't ask for location, so the phone does on its next launch.
            if (flag(this, "audioWhileMoving")) requestLocation()
        }
    }

    override fun onResume() {
        super.onResume()
        checkSignIn()
    }

    // Account icon, "Entre para ver suas inscrições no carro", Entrar (Google's sign-in here) and X (closes until the next change).
    private fun signInBanner() = android.widget.LinearLayout(this).apply {
        val dp = resources.displayMetrics.density
        gravity = android.view.Gravity.CENTER_VERTICAL
        setBackgroundColor(0xFF1F1F1F.toInt()) // same as the remote bar
        setPadding((12 * dp).toInt(), (4 * dp).toInt(), 0, (4 * dp).toInt())
        val white = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
        addView(android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ic_account_circle)
            imageTintList = white
        })
        addView(android.widget.TextView(context).apply {
            setText(R.string.banner_text)
            setTextColor(android.graphics.Color.WHITE)
            setPadding((12 * dp).toInt(), 0, (8 * dp).toInt(), 0)
        }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        addView(android.widget.Button(context, null, android.R.attr.borderlessButtonStyle).apply {
            setText(R.string.banner_signin)
            setOnClickListener { web?.loadUrl(SIGN_IN_URL) }
        })
        addView(android.widget.ImageButton(context).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = white
            contentDescription = getString(R.string.close)
            setBackgroundResource(obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless)).run {
                getResourceId(0, 0).also { recycle() }
            })
            minimumWidth = (48 * dp).toInt()
            minimumHeight = (48 * dp).toInt()
            setOnClickListener {
                closeBanner(prefs(this@LoginActivity))
                checkSignIn()
            }
        })
    }

    // SAPISID is the cookie Google sets on sign-in (as in MediaService). On sign-in: toast, and the car reloads signed in.
    private fun checkSignIn() {
        val signedIn = "SAPISID=" in CookieManager.getInstance().getCookie("https://m.youtube.com").orEmpty()
        val p = prefs(this)
        if (signInChanged(p, signedIn)) {
            android.widget.Toast.makeText(this, R.string.signed_in_toast, android.widget.Toast.LENGTH_LONG).show()
            carLink?.reload()
        }
        banner?.visibility = if (bannerShown(signedIn, bannerClosed(p))) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        bar?.release()
        client?.release()
        web?.destroy() // e.g. on rotation: the old page must not keep loading in the background
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    // Settings live here, on the phone, so they're not fiddled with while driving.
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // The gear is white; tint it to the action bar's icon color so it shows in light mode too.
        val tint = obtainStyledAttributes(intArrayOf(android.R.attr.colorControlNormal)).run {
            getColorStateList(0).also { recycle() }
        }
        menu.add(R.string.settings)
            .setIcon(getDrawable(R.drawable.ic_settings)!!.mutate().apply { setTintList(tint) })
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        startActivity(Intent(this, SettingsActivity::class.java))
        return true
    }
}

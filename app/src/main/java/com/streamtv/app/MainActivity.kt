package com.streamtv.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var home: View
    private lateinit var toolbar: View
    private lateinit var urlBar: EditText
    private lateinit var homeUrl: EditText
    private lateinit var favGrid: LinearLayout
    private lateinit var fullscreen: FrameLayout
    private lateinit var cursor: CursorView
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private lateinit var btnPointer: Button
    private lateinit var btnTheater: Button

    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var pointerOn = true
    private var theaterOn = false
    private var tapDownTime = 0L

    private val prefs by lazy { getSharedPreferences("streamtv", Context.MODE_PRIVATE) }
    private val density by lazy { resources.displayMetrics.density }
    private val browsing get() = home.visibility != View.VISIBLE

    private val defaultFavorites = listOf(
        "YouTube|https://www.youtube.com",
        "Vimeo|https://vimeo.com/watch",
        "Dailymotion|https://www.dailymotion.com",
        "Twitch|https://www.twitch.tv",
        "Internet Archive|https://archive.org/details/movies"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        web = findViewById(R.id.web)
        home = findViewById(R.id.home)
        toolbar = findViewById(R.id.toolbar)
        urlBar = findViewById(R.id.urlBar)
        homeUrl = findViewById(R.id.homeUrl)
        favGrid = findViewById(R.id.favGrid)
        fullscreen = findViewById(R.id.fullscreen)
        cursor = findViewById(R.id.cursor)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)
        btnPointer = findViewById(R.id.btnPointer)
        btnTheater = findViewById(R.id.btnTheater)

        AdBlocker.init(this)
        pointerOn = prefs.getBoolean("pointer", true)
        setupWebView()
        setupControls()
        renderFavorites()
        updatePointerLabel()
        showHome()
    }

    // ---------------------------------------------------------------- web view

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true) // so pop-ups come to onCreateWindow, where they're dropped
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            // Look like regular Chrome; some sites refuse embedded browsers.
            userAgentString = userAgentString
                .replace("; wv", "")
                .replace(Regex("Version/\\S+ "), "")
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webViewClient = object : WebViewClient() {

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (AdBlocker.isBlocked(request.url)) {
                    AdBlocker.blockedOnPage.incrementAndGet()
                    return AdBlocker.emptyResponse()
                }
                return null
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme?.lowercase() ?: ""
                if (scheme !in setOf("http", "https", "about", "data", "blob")) return true // intent:, market:, app links
                if (AdBlocker.isBlocked(request.url)) {
                    if (request.isForMainFrame) toast("Blocked a redirect to an ad")
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                AdBlocker.blockedOnPage.set(0)
                theaterOn = false
                btnTheater.text = getString(R.string.theater)
                urlBar.setText(url)
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                view.evaluateJavascript(Scripts.CLEAN, null)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(Scripts.CLEAN, null)
                updateStatus()
            }
        }

        web.webChromeClient = object : WebChromeClient() {

            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99 && browsing) View.VISIBLE else View.GONE
            }

            // HTML5 full screen (the video player's own full-screen button).
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) { callback.onCustomViewHidden(); return }
                customView = view
                customCallback = callback
                fullscreen.addView(view, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                fullscreen.visibility = View.VISIBLE
                hideToolbar()
            }

            override fun onHideCustomView() {
                customCallback = null
                exitFullscreen()
            }

            // Pop-ups: open same-site links the user clicked in this window, drop everything else.
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                val temp = WebView(this@MainActivity)
                temp.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                        val target = r.url
                        if (isUserGesture && sameSite(target, Uri.parse(web.url ?: "")) && !AdBlocker.isBlocked(target)) {
                            web.loadUrl(target.toString())
                        } else {
                            toast("Blocked a pop-up")
                        }
                        v.post { v.destroy() }
                        return true
                    }
                }
                (resultMsg.obj as WebView.WebViewTransport).webView = temp
                resultMsg.sendToTarget()
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest) = request.deny()
        }
    }

    private fun sameSite(a: Uri, b: Uri): Boolean {
        fun base(u: Uri) = u.host?.lowercase()?.split('.')?.takeLast(2)?.joinToString(".")
        val x = base(a)
        return x != null && x == base(b)
    }

    // ---------------------------------------------------------------- controls

    private fun setupControls() {
        val goFromEditor = TextView.OnEditorActionListener { v, actionId, event ->
            val enter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                open(v.text.toString()); true
            } else false
        }
        homeUrl.setOnEditorActionListener(goFromEditor)
        urlBar.setOnEditorActionListener(goFromEditor)

        findViewById<Button>(R.id.homeGo).setOnClickListener { open(homeUrl.text.toString()) }
        findViewById<Button>(R.id.btnGo).setOnClickListener { open(urlBar.text.toString()) }
        findViewById<Button>(R.id.btnBack).setOnClickListener {
            if (web.canGoBack()) { web.goBack(); hideToolbar() } else showHome()
        }
        findViewById<Button>(R.id.btnReload).setOnClickListener { web.reload(); hideToolbar() }
        findViewById<Button>(R.id.btnHome).setOnClickListener { showHome() }
        findViewById<Button>(R.id.btnSave).setOnClickListener {
            showSiteDialog(null, web.title?.take(40) ?: "", web.url ?: "")
        }
        btnTheater.setOnClickListener { toggleTheater(); hideToolbar() }
        btnPointer.setOnClickListener {
            pointerOn = !pointerOn
            prefs.edit().putBoolean("pointer", pointerOn).apply()
            updatePointerLabel()
        }
    }

    private fun updatePointerLabel() {
        btnPointer.text = getString(if (pointerOn) R.string.pointer_on else R.string.pointer_off)
    }

    private fun updateStatus() {
        status.text = getString(R.string.ads_blocked, AdBlocker.blockedOnPage.get())
    }

    private fun open(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val url = toAddress(text) ?: ("https://duckduckgo.com/?q=" + Uri.encode(text))
        hideKeyboard()
        showBrowser()
        hideToolbar()
        web.loadUrl(url)
    }

    private fun toggleTheater() {
        web.evaluateJavascript(Scripts.THEATER) { result ->
            when (result?.trim('"')) {
                "on" -> { theaterOn = true; btnTheater.text = getString(R.string.theater_exit) }
                "off" -> { theaterOn = false; btnTheater.text = getString(R.string.theater) }
                else -> toast("No video found on this page yet")
            }
        }
    }

    // ---------------------------------------------------------------- screens

    private fun showHome() {
        exitFullscreen()
        web.evaluateJavascript(Scripts.PAUSE_ALL, null)
        toolbar.visibility = View.GONE
        progress.visibility = View.GONE
        cursor.visibility = View.GONE
        web.visibility = View.INVISIBLE
        home.visibility = View.VISIBLE
        focusFirstTile()
    }

    private fun showBrowser() {
        home.visibility = View.GONE
        web.visibility = View.VISIBLE
        cursor.visibility = if (pointerOn) View.VISIBLE else View.GONE
        web.requestFocus()
    }

    private fun showToolbar() {
        updateStatus()
        urlBar.setText(web.url)
        toolbar.visibility = View.VISIBLE
        cursor.visibility = View.GONE
        btnTheater.requestFocus()
    }

    private fun hideToolbar() {
        toolbar.visibility = View.GONE
        hideKeyboard()
        if (browsing) {
            cursor.visibility = if (pointerOn) View.VISIBLE else View.GONE
            web.requestFocus()
        }
    }

    private fun exitFullscreen() {
        val v = customView ?: return
        fullscreen.removeView(v)
        fullscreen.visibility = View.GONE
        customView = null
        customCallback?.onCustomViewHidden()
        customCallback = null
    }

    // ---------------------------------------------------------------- favorites

    private fun loadFavorites(): MutableList<Pair<String, String>> {
        val raw = prefs.getString("favs", null)
        val lines = raw?.split('\n')?.filter { it.isNotBlank() } ?: defaultFavorites
        return lines.mapNotNull {
            val i = it.indexOf('|')
            if (i < 0) null else it.substring(0, i) to it.substring(i + 1)
        }.toMutableList()
    }

    private fun saveFavorites(list: List<Pair<String, String>>) {
        prefs.edit().putString("favs", list.joinToString("\n") { (title, url) ->
            "${title.replace('|', ' ').replace('\n', ' ')}|$url"
        }).apply()
    }

    /** Turns what the person typed into a web address, or null if it isn't one. */
    private fun toAddress(input: String): String? {
        val t = input.trim()
        return when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            t.isNotEmpty() && !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> null
        }
    }

    /** Add a new saved website (index == null) or edit an existing one. */
    private fun showSiteDialog(index: Int?, name: String, url: String) {
        val nameIn = EditText(this).apply {
            hint = getString(R.string.site_name)
            setText(name)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_NEXT
        }
        val urlIn = EditText(this).apply {
            hint = getString(R.string.site_address)
            setText(url)
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(TextView(context).apply { text = getString(R.string.site_name) })
            addView(nameIn)
            addView(TextView(context).apply {
                text = getString(R.string.site_address); setPadding(0, dp(12), 0, 0)
            })
            addView(urlIn)
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(if (index == null) R.string.add_site else R.string.edit_site)
            .setView(box)
            .setPositiveButton(R.string.save_plain) { _, _ ->
                val address = toAddress(urlIn.text.toString())
                if (address == null) { toast("Enter a website address, like example.com"); return@setPositiveButton }
                val label = nameIn.text.toString().trim().replace('\n', ' ')
                    .ifEmpty { Uri.parse(address).host?.removePrefix("www.") ?: address }.take(40)
                val list = loadFavorites()
                if (index == null) {
                    if (list.any { it.second == address }) { toast("That website is already saved"); return@setPositiveButton }
                    list.add(label to address)
                    toast("Saved \"$label\"")
                } else if (index in list.indices) {
                    list[index] = label to address
                    toast("Updated \"$label\"")
                }
                saveFavorites(list)
                renderFavorites()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        nameIn.requestFocus()
    }

    /** Long-press menu on a saved website. */
    private fun showSiteMenu(index: Int, name: String, url: String) {
        val options = arrayOf(
            getString(R.string.menu_open),
            getString(R.string.menu_edit),
            getString(R.string.menu_first),
            getString(R.string.menu_remove)
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(name)
            .setItems(options) { _, which ->
                val list = loadFavorites()
                when (which) {
                    0 -> open(url)
                    1 -> showSiteDialog(index, name, url)
                    2 -> if (index in list.indices) {
                        list.add(0, list.removeAt(index)); saveFavorites(list); renderFavorites(); focusFirstTile()
                    }
                    3 -> if (index in list.indices) {
                        list.removeAt(index); saveFavorites(list); renderFavorites(); focusFirstTile()
                        toast("Removed \"$name\"")
                    }
                }
            }
            .show()
    }

    private fun focusFirstTile() {
        (favGrid.getChildAt(0) as? ViewGroup)?.getChildAt(0)?.requestFocus() ?: homeUrl.requestFocus()
    }

    private fun renderFavorites() {
        favGrid.removeAllViews()
        val tiles = ArrayList<View>()
        loadFavorites().forEachIndexed { i, (title, url) -> tiles.add(makeTile(i, title, url)) }
        tiles.add(makeAddTile())
        tiles.chunked(4).forEach { row ->
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
            }
            row.forEach { rowView.addView(it) }
            favGrid.addView(rowView)
        }
    }

    private fun baseTile(label: String): Button =
        Button(this, null, 0, R.style.TvTile).apply {
            text = label
            gravity = Gravity.START or Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(dp(230), dp(120)).apply {
                setMargins(0, 0, dp(18), dp(18))
            }
            setOnFocusChangeListener { v, focused ->
                v.animate().scaleX(if (focused) 1.07f else 1f).scaleY(if (focused) 1.07f else 1f)
                    .setDuration(120).start()
            }
        }

    private fun makeTile(index: Int, title: String, url: String): Button {
        val host = Uri.parse(url).host?.removePrefix("www.") ?: url
        return baseTile(getString(R.string.tile_text, title, host)).apply {
            setOnClickListener { open(url) }
            setOnLongClickListener { showSiteMenu(index, title, url); true }
        }
    }

    private fun makeAddTile(): Button =
        baseTile(getString(R.string.add_tile)).apply {
            gravity = Gravity.CENTER
            setOnClickListener { showSiteDialog(null, "", "") }
        }

    // ---------------------------------------------------------------- remote control

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN

        when (code) {
            KeyEvent.KEYCODE_BACK -> {
                if (!down && !event.isCanceled) onBackKey()
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_GUIDE -> if (browsing) {
                if (down && event.repeatCount == 0) {
                    if (toolbar.visibility == View.VISIBLE) hideToolbar() else showToolbar()
                }
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> if (browsing) {
                if (down) web.evaluateJavascript(Scripts.PLAY_PAUSE, null)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (browsing) {
                if (down) web.evaluateJavascript(Scripts.seek(10), null)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND -> if (browsing) {
                if (down) web.evaluateJavascript(Scripts.seek(-10), null)
                return true
            }
        }

        val pointerActive = browsing && pointerOn && toolbar.visibility != View.VISIBLE
        if (pointerActive) when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) movePointer(code, event.repeatCount)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (down && event.repeatCount == 0) touch(MotionEvent.ACTION_DOWN)
                else if (!down) touch(MotionEvent.ACTION_UP)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun onBackKey() {
        when {
            customView != null -> exitFullscreen()
            toolbar.visibility == View.VISIBLE -> hideToolbar()
            !browsing -> finish()
            theaterOn -> toggleTheater()
            web.canGoBack() -> web.goBack()
            else -> showHome()
        }
    }

    private fun movePointer(keyCode: Int, repeat: Int) {
        if (cursor.visibility != View.VISIBLE) cursor.visibility = View.VISIBLE
        val step = (10 + minOf(repeat, 12) * 5) * density // speeds up while a key is held
        var dx = 0f
        var dy = 0f
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> dx = -step
            KeyEvent.KEYCODE_DPAD_RIGHT -> dx = step
            KeyEvent.KEYCODE_DPAD_UP -> dy = -step
            KeyEvent.KEYCODE_DPAD_DOWN -> dy = step
        }
        // Pushing up past the top of a page that's already at the top opens the toolbar.
        if (dy < 0 && cursor.cy <= 1f && customView == null && web.scrollY == 0) {
            showToolbar(); return
        }
        val (overX, overY) = cursor.moveBy(dx, dy)
        if (customView == null && (overX != 0f || overY != 0f)) scrollAt(overX, overY)
    }

    @Suppress("DEPRECATION")
    private fun scrollAt(dx: Float, dy: Float) {
        val scale = web.scale.takeIf { it > 0f } ?: density
        val x = cursor.cx / scale
        val y = cursor.cy / scale
        val sx = (dx / scale * 3).toInt()
        val sy = (dy / scale * 3).toInt()
        web.evaluateJavascript("(${Scripts.SCROLL_AT})($x,$y,$sx,$sy)", null)
    }

    /** Sends a finger tap at the pointer, so any page works without a mouse. */
    private fun touch(action: Int) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) tapDownTime = now
        val props = MotionEvent.PointerProperties().apply {
            id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER
        }
        val coords = MotionEvent.PointerCoords().apply {
            x = cursor.cx; y = cursor.cy; pressure = 1f; size = 1f
        }
        val ev = MotionEvent.obtain(
            tapDownTime, now, action, 1, arrayOf(props), arrayOf(coords),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        (customView ?: web).dispatchTouchEvent(ev)
        ev.recycle()
    }

    // ---------------------------------------------------------------- helpers

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun dp(v: Int) = (v * density).toInt()

    override fun onPause() { super.onPause(); web.onPause() }
    override fun onResume() { super.onResume(); web.onResume() }
    override fun onDestroy() { web.destroy(); super.onDestroy() }
}

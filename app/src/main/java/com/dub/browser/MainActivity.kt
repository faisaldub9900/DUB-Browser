package com.dub.browser

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*

class MainActivity : Activity() {
    private val pages = mutableListOf<WebView>()
    private var active = 0
    private lateinit var address: EditText
    private lateinit var tabButton: Button
    private lateinit var webHolder: FrameLayout
    private val prefs by lazy { getSharedPreferences("nexora_browser", Context.MODE_PRIVATE) }
    private val history = mutableListOf<String>()
    private val bookmarks = mutableListOf<String>()
    private var desktopMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(22, 13, 48)
        window.navigationBarColor = Color.BLACK
        history.addAll(prefs.getStringSet("history", emptySet()) ?: emptySet())
        bookmarks.addAll(prefs.getStringSet("bookmarks", emptySet()) ?: emptySet())
        buildShell()
        addTab(intent?.dataString ?: "nexora://start")
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent?.dataString?.let { addTab(it) }
    }

    private fun rounded(color: Int, radius: Float = 22f) =
        GradientDrawable().apply { setColor(color); cornerRadius = radius }

    private fun makeButton(label: String, width: Int = 48, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 16f; isAllCaps = false
        setTextColor(Color.WHITE); background = rounded(Color.rgb(57, 39, 82), 18f)
        setPadding(0, 0, 0, 0); setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(width, 44).apply { leftMargin = 4 }
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(12, 10, 27)) }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(8, 8, 8, 8)
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.rgb(42, 20, 82), Color.rgb(19, 18, 52)))
        }
        val brand = TextView(this).apply {
            text = "DUB"; textSize = 19f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(2, 0, 6, 0)
        }
        address = EditText(this).apply {
            setSingleLine(true); textSize = 14f; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            hint = "Search or enter website"; imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(12, 0, 12, 0); background = rounded(Color.rgb(57, 43, 83), 26f)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) { navigateFromBar(); true } else false
            }
        }
        top.addView(brand)
        top.addView(address, LinearLayout.LayoutParams(0, 44, 1f))
        top.addView(makeButton("+", 42) { addTab("nexora://start") })
        tabButton = makeButton("1", 44) { showTabs() }; top.addView(tabButton)
        top.addView(makeButton("⋮", 42) { showBrowserMenu() })
        root.addView(top)
        webHolder = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        root.addView(webHolder, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this).apply {
            gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL; setPadding(4, 5, 4, 5); setBackgroundColor(Color.rgb(24, 17, 48))
        }
        fun navButton(label: String, action: () -> Unit) = Button(this).apply {
            text = label; textSize = 12f; isAllCaps = false; setTextColor(Color.WHITE)
            background = rounded(Color.rgb(55, 37, 83), 16f); setOnClickListener { action() }
        }
        fun params() = LinearLayout.LayoutParams(0, 44, 1f).apply { setMargins(2, 0, 2, 0) }
        nav.addView(navButton("‹ Back") { current()?.let { if (it.canGoBack()) it.goBack() } }, params())
        nav.addView(navButton("Forward ›") { current()?.let { if (it.canGoForward()) it.goForward() } }, params())
        nav.addView(navButton("Home") { showHome() }, params())
        nav.addView(navButton("Refresh") { current()?.reload() }, params())
        nav.addView(navButton("Downloads ↓") { showDownloads() }, params())
        root.addView(nav); setContentView(root)
    }

    private fun current(): WebView? = pages.getOrNull(active)

    private fun addTab(url: String) {
        val w = WebView(this)
        w.settings.javaScriptEnabled = true; w.settings.domStorageEnabled = true
        w.settings.loadsImagesAutomatically = true; w.settings.javaScriptCanOpenWindowsAutomatically = true
        w.settings.setSupportMultipleWindows(false); w.settings.allowFileAccess = false; w.settings.allowContentAccess = false
        w.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (desktopMode) w.settings.userAgentString = desktopAgent()
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                return if (uri.scheme == "http" || uri.scheme == "https") false else {
                    try { startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}; true
                }
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (view == current()) address.setText(if (url?.startsWith("data:") == true) "" else url ?: "")
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (view == current()) address.setText(if (url?.startsWith("data:") == true) "" else url ?: "")
                if (!url.isNullOrBlank() && url.startsWith("http")) saveHistory(url)
            }
        }
        w.webChromeClient = WebChromeClient()
        w.setDownloadListener { url, userAgent, disposition, mimeType, _ -> enqueueDownload(url, userAgent, disposition, mimeType) }
        pages.add(w); active = pages.lastIndex
        webHolder.removeAllViews(); webHolder.addView(w, FrameLayout.LayoutParams(-1, -1)); updateTabs()
        if (url == "nexora://start") loadHome(w) else w.loadUrl(url)
    }

    private fun desktopAgent() = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private fun saveHistory(url: String) {
        history.remove(url); history.add(0, url); while (history.size > 200) history.removeAt(history.lastIndex)
        prefs.edit().putStringSet("history", history.toSet()).apply()
    }

    private fun enqueueDownload(url: String, userAgent: String?, disposition: String?, mimeType: String?) {
        try {
            val name = URLUtil.guessFileName(url, disposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(name); setDescription("Downloading with DUB NEXORA Browser")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "DUB NEXORA Browser/$name")
                setAllowedOverMetered(true); setAllowedOverRoaming(false)
                if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                if (mimeType != null) setMimeType(mimeType)
            }
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, "Download started: Downloads/DUB NEXORA Browser", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(this, "Download failed: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    private fun showDownloads() {
        try { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        catch (_: Exception) { Toast.makeText(this, "Open Files > Downloads > DUB NEXORA Browser", Toast.LENGTH_LONG).show() }
    }
    private fun updateTabs() { tabButton.text = pages.size.toString() }

    private fun navigateFromBar() {
        val raw = address.text.toString().trim(); if (raw.isEmpty()) return
        val url = when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.contains(".") && !raw.contains(" ") -> "https://$raw"
            else -> "https://www.google.com/search?q=" + Uri.encode(raw)
        }
        current()?.loadUrl(url)
    }
    private fun showHome() { current()?.let { loadHome(it) } }

    private fun loadHome(w: WebView) {
        val html = """
<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<style>*{box-sizing:border-box}body{margin:0;background:linear-gradient(145deg,#171033,#29134b 55%,#101b43);color:white;font-family:Arial,sans-serif;min-height:100vh;padding:24px 16px}.brand{text-align:center;margin:25px 0 22px}.logo{font-size:38px;font-weight:900;letter-spacing:1px;background:linear-gradient(90deg,#ff58bd,#b38aff,#58cfff);-webkit-background-clip:text;color:transparent}.sub{color:#d9c9ed;font-size:13px;margin-top:6px}.search{display:flex;gap:8px;margin:20px auto;max-width:520px}input{flex:1;min-width:0;border:0;border-radius:28px;padding:15px;background:#fff;color:#171033;font-size:16px}button{border:0;border-radius:24px;padding:0 18px;background:#ed3297;color:#fff;font-weight:bold}.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:11px;max-width:520px;margin:24px auto}a{color:white;text-decoration:none}.tile{background:#ffffff17;border:1px solid #ffffff25;border-radius:18px;padding:17px 5px;text-align:center;font-size:13px;min-height:90px}.emoji{font-size:25px;display:block;margin-bottom:7px}.foot{text-align:center;color:#b7a8d2;font-size:11px;margin-top:25px}</style></head><body>
<div class="brand"><div class="logo">DUB NEXORA</div><div class="sub">Explore beyond. Browse smarter.</div></div>
<form class="search" action="https://www.google.com/search" method="get"><input name="q" placeholder="Search Google or enter a website"><button>Search</button></form>
<div class="grid">
<a href="https://www.google.com"><div class="tile"><span class="emoji">🔎</span>Google</div></a>
<a href="https://gemini.google.com"><div class="tile"><span class="emoji">✨</span>Google Gemini</div></a>
<a href="https://chatgpt.com"><div class="tile"><span class="emoji">🤖</span>ChatGPT</div></a>
<a href="https://www.youtube.com"><div class="tile"><span class="emoji">▶️</span>YouTube</div></a>
<a href="https://www.facebook.com"><div class="tile"><span class="emoji">f</span>Facebook</div></a>
<a href="https://www.instagram.com"><div class="tile"><span class="emoji">📸</span>Instagram</div></a>
<a href="https://www.tiktok.com"><div class="tile"><span class="emoji">♪</span>TikTok</div></a>
<a href="https://web.whatsapp.com"><div class="tile"><span class="emoji">☏</span>WhatsApp Web</div></a>
<a href="https://mail.google.com"><div class="tile"><span class="emoji">✉️</span>Gmail</div></a>
</div><div class="foot">DUB NEXORA Browser • Android WebView</div></body></html>
        """.trimIndent()
        w.loadDataWithBaseURL("https://www.google.com", html, "text/html", "UTF-8", null); address.setText("")
    }

    private fun showBrowserMenu() {
        val options = arrayOf("New tab", "Bookmarks", "Add bookmark", "History", "Downloads", "Add page to Home Screen", if (desktopMode) "Mobile site mode" else "Desktop site mode", "Share page", "Clear browsing history")
        AlertDialog.Builder(this).setTitle("DUB NEXORA Browser").setItems(options) { _, which ->
            when (which) {
                0 -> addTab("nexora://start")
                1 -> showSavedList("Bookmarks", bookmarks, true)
                2 -> addBookmark()
                3 -> showSavedList("History", history, false)
                4 -> showDownloads()
                5 -> pinCurrentPage()
                6 -> toggleDesktopMode()
                7 -> shareCurrentPage()
                8 -> { history.clear(); prefs.edit().remove("history").apply(); Toast.makeText(this, "Browsing history cleared", Toast.LENGTH_SHORT).show() }
            }
        }.setNegativeButton("Close", null).show()
    }

    private fun addBookmark() {
        val url = current()?.url ?: return
        if (!url.startsWith("http")) { Toast.makeText(this, "Open a website first", Toast.LENGTH_SHORT).show(); return }
        bookmarks.remove(url); bookmarks.add(0, url); prefs.edit().putStringSet("bookmarks", bookmarks.toSet()).apply()
        Toast.makeText(this, "Bookmark saved", Toast.LENGTH_SHORT).show()
    }

    private fun showSavedList(label: String, items: List<String>, isBookmark: Boolean) {
        if (items.isEmpty()) { AlertDialog.Builder(this).setTitle(label).setMessage("Nothing saved yet.").setPositiveButton("OK", null).show(); return }
        AlertDialog.Builder(this).setTitle(label).setItems(items.toTypedArray()) { _, index -> addTab(items[index]) }
            .setNeutralButton("Clear") { _, _ ->
                if (isBookmark) { bookmarks.clear(); prefs.edit().remove("bookmarks").apply() }
                else { history.clear(); prefs.edit().remove("history").apply() }
            }.setNegativeButton("Close", null).show()
    }

    private fun pinCurrentPage() {
        val url = current()?.url ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) { Toast.makeText(this, "Home screen shortcuts require Android 8 or newer", Toast.LENGTH_LONG).show(); return }
        val manager = getSystemService(ShortcutManager::class.java)
        if (manager == null || !manager.isRequestPinShortcutSupported) { Toast.makeText(this, "Launcher does not support pinned shortcuts", Toast.LENGTH_LONG).show(); return }
        val shortcut = ShortcutInfo.Builder(this, "page_${url.hashCode()}")
            .setShortLabel((current()?.title ?: "Website").take(18)).setLongLabel("Open in DUB NEXORA Browser")
            .setIntent(Intent(this, MainActivity::class.java).apply { action = Intent.ACTION_VIEW; data = Uri.parse(url) }).build()
        manager.requestPinShortcut(shortcut, null)
    }

    private fun toggleDesktopMode() {
        desktopMode = !desktopMode
        current()?.settings?.userAgentString = if (desktopMode) desktopAgent() else WebSettings.getDefaultUserAgent(this)
        current()?.reload()
        Toast.makeText(this, if (desktopMode) "Desktop site mode on" else "Mobile site mode on", Toast.LENGTH_SHORT).show()
    }

    private fun shareCurrentPage() {
        val url = current()?.url ?: return
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, url) }, "Share page"))
    }

    private fun showTabs() {
        val labels = pages.mapIndexed { i, w -> "${if (i == active) "✓ " else ""}${i + 1}. ${(w.title ?: w.url ?: "New tab").take(36)}" }.toMutableList()
        labels.add("＋ New tab")
        AlertDialog.Builder(this).setTitle("Open tabs (${pages.size})").setItems(labels.toTypedArray()) { _, which ->
            if (which == pages.size) addTab("nexora://start") else switchTab(which)
        }.setNegativeButton("Close current tab") { _, _ -> closeTab() }.setNeutralButton("Done", null).show()
    }

    private fun switchTab(index: Int) {
        if (index !in pages.indices) return
        active = index; webHolder.removeAllViews(); webHolder.addView(pages[active], FrameLayout.LayoutParams(-1, -1))
        address.setText(pages[active].url ?: ""); updateTabs()
    }
    private fun closeTab() {
        if (pages.size <= 1) { showHome(); return }
        pages.removeAt(active).apply { stopLoading(); destroy() }
        active = (active - 1).coerceAtLeast(0); switchTab(active)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        val w = current()
        if (w != null && w.canGoBack()) w.goBack() else if (pages.size > 1) closeTab() else showHome()
    }
    override fun onDestroy() { pages.forEach { it.stopLoading(); it.destroy() }; pages.clear(); super.onDestroy() }
}

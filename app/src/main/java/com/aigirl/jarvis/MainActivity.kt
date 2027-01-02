package com.aigirl.jarvis

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var urlInput: EditText
    private val prefs by lazy { getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F19"))
            fitsSystemWindows = true
        }

        val controlBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#131926"))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        urlInput = EditText(this).apply {
            hint = "https://username.github.io/ai-girl-jarvis/"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setBackgroundColor(Color.parseColor("#0B0F19"))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            textSize = 13f
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6)
            }
        }

        val loadBtn = Button(this).apply {
            text = "Load"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#2563EB"))
            textSize = 13f
            setOnClickListener { saveAndLoadUrl() }
        }
        row1.addView(urlInput)
        row1.addView(loadBtn)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }

        val floatBtn = Button(this).apply {
            text = "Float (30%)"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0284C7"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { requestOverlayAndStart() }
        }

        val stopBtn = Button(this).apply {
            text = "Stop Float"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#334155"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
                Toast.makeText(this@MainActivity, "Floating overlay stop cheythu.", Toast.LENGTH_SHORT).show()
            }
        }
        row2.addView(floatBtn)
        row2.addView(stopBtn)

        controlBox.addView(row1)
        controlBox.addView(row2)

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.parseColor("#0B0F19"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    request.grant(request.resources)
                }
            }
        }

        root.addView(controlBox)
        root.addView(webView)
        setContentView(root)

        val savedUrl = prefs.getString("site_url", "")?.trim().orEmpty()
        if (savedUrl.isNotEmpty()) {
            urlInput.setText(savedUrl)
            webView.loadUrl(savedUrl)
        } else {
            showWelcomePage()
        }

        requestNeededPermissions()
    }

    private fun saveAndLoadUrl() {
        var url = urlInput.text.toString().trim()
        if (url.isEmpty()) {
            Toast.makeText(this, "Aadyam GitHub Pages link paste cheyyuka.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://$url"
        }
        prefs.edit().putString("site_url", url).apply()
        urlInput.setText(url)
        webView.loadUrl(url)
    }

    private fun requestOverlayAndStart() {
        val currentInput = urlInput.text.toString().trim()
        if (currentInput.isNotEmpty() && prefs.getString("site_url", "").isNullOrEmpty()) {
            saveAndLoadUrl()
        }
        val savedUrl = prefs.getString("site_url", "")?.trim().orEmpty()
        if (savedUrl.isEmpty()) {
            Toast.makeText(this, "Aadyam GitHub Pages link paste cheythu Load thoduka.", Toast.LENGTH_LONG).show()
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Ee app-inu 'Display over other apps' ON aakkuka.", Toast.LENGTH_LONG).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }

        val serviceIntent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        Toast.makeText(this, "AI Girl screen-il float cheyyunnu!", Toast.LENGTH_SHORT).show()
        moveTaskToBack(true)
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (perms.isNotEmpty()) {
            requestPermissions(perms.toTypedArray(), 101)
        }
    }

    private fun showWelcomePage() {
        val html = """
            <html><body style="background:#0b0f19;color:#e2e8f0;font-family:sans-serif;padding:24px;line-height:1.6;">
              <h2 style="color:#38bdf8;">AI Girl Jarvis</h2>
              <p>1. Mukalile box-il ningalude <b>GitHub Pages link</b> paste cheyyuka.</p>
              <p>2. <b>Load</b> button thoduka.</p>
              <p>3. Page open aayal <b>Settings -> Gemini API Key</b> Save cheyyuka.</p>
              <p>4. Athinu shesham <b>Float (30%)</b> thottaal WhatsApp/YouTube-inu mukalil aval float cheyyum!</p>
            </body></html>
        """.trimIndent()
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}

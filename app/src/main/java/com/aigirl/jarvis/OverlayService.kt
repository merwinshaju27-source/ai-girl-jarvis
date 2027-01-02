package com.aigirl.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.util.Locale

class OverlayService : Service() {

    private val channelId = "jarvis_overlay_channel"
    private val notifId = 1001
    private val mainHandler = Handler(Looper.getMainLooper())

    private var windowManager: WindowManager? = null
    private var overlayRoot: LinearLayout? = null
    private var webView: WebView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isFocusable = false
    private var isListening = false

    private lateinit var micBtn: Button
    private lateinit var keyBtn: Button

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundSafe()
        initTts()
        createOverlayWindow()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        loadSavedPage()
        return START_STICKY
    }

    private fun startForegroundSafe() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(channelId, "AI Girl Overlay", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }

        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("AI Girl Jarvis")
            .setContentText("Floating assistant active — tap to open full app")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(notifId, notification)
        }
    }

    private fun initTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ml", "IN")
                tts?.setSpeechRate(0.98f)
                tts?.setPitch(1.06f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {
                        mainHandler.post {
                            webView?.evaluateJavascript(
                                "if(typeof setTalkingState==='function') setTalkingState(true);",
                                null
                            )
                        }
                    }

                    override fun onDone(id: String?) {
                        mainHandler.post {
                            webView?.evaluateJavascript(
                                "if(typeof setTalkingState==='function') setTalkingState(false);",
                                null
                            )
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        mainHandler.post {
                            webView?.evaluateJavascript(
                                "if(typeof setTalkingState==='function') setTalkingState(false);",
                                null
                            )
                        }
                    }
                })
            }
        }
    }

    private fun createOverlayWindow() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        val winW = (dm.widthPixels * 0.56).toInt()
        val winH = (dm.heightPixels * 0.34).toInt()

        val winType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            winW,
            winH,
            winType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - winW - dp(8)).coerceAtLeast(0)
            y = (dm.heightPixels - winH - dp(96)).coerceAtLeast(dp(40))
        }
        layoutParams = params

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC0F172A"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#6638BDF8"))
            }
        }

        val dragHandle = TextView(this).apply {
            text = " ⋮⋮ "
            setTextColor(Color.parseColor("#7DD3FC"))
            textSize = 14f
            setPadding(dp(4), dp(4), dp(8), dp(4))
        }

        micBtn = makeMiniBtn("🎤", "#1E293B") { toggleVoiceInput() }
        keyBtn = makeMiniBtn("⌨", "#1E293B") { toggleKeyboardFocus() }
        val openBtn = makeMiniBtn("⤢", "#1E293B") {
            val i = Intent(this@OverlayService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(i)
        }
        val closeBtn = makeMiniBtn("✕", "#7F1D1D") { stopSelf() }

        bar.addView(dragHandle)
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(micBtn)
        bar.addView(keyBtn)
        bar.addView(openBtn)
        bar.addView(closeBtn)

        val wv = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            addJavascriptInterface(VoiceBridge(), "AndroidBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    request.grant(request.resources)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    injectOverlayStyling()
                }
            }
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f

        dragHandle.setOnTouchListener { _, event ->
            val p = layoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = p.x
                    initY = p.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val curDm = resources.displayMetrics
                    val maxX = (curDm.widthPixels - p.width).coerceAtLeast(0)
                    val maxY = (curDm.heightPixels - p.height).coerceAtLeast(0)
                    p.x = (initX + (event.rawX - touchX).toInt()).coerceIn(0, maxX)
                    p.y = (initY + (event.rawY - touchY).toInt()).coerceIn(0, maxY)
                    windowManager?.updateViewLayout(root, p)
                    true
                }
                else -> false
            }
        }

        root.addView(bar)
        root.addView(wv)
        overlayRoot = root
        webView = wv

        windowManager?.addView(root, params)
    }

    private fun makeMiniBtn(label: String, bgHex: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            minWidth = 0
            minHeight = 0
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(28)).apply {
                leftMargin = dp(4)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun toggleKeyboardFocus() {
        val p = layoutParams ?: return
        val root = overlayRoot ?: return
        isFocusable = !isFocusable
        p.flags = if (isFocusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        (keyBtn.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (isFocusable) "#0284C7" else "#1E293B")
        )
        windowManager?.updateViewLayout(root, p)
        val msg = if (isFocusable) "Typing ON — ippo box-il type cheyyaam" else "Typing OFF — vere app use cheyyaam"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun toggleVoiceInput() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Aadyam full app open cheythu Mic permission allow cheyyuka.", Toast.LENGTH_SHORT).show()
            return
        }
        mainHandler.post {
            try {
                if (isListening) {
                    speechRecognizer?.stopListening()
                    setMicUi(false)
                    return@post
                }
                if (speechRecognizer == null) {
                    if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                        Toast.makeText(this, "Voice service phone-il available alla.", Toast.LENGTH_SHORT).show()
                        return@post
                    }
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                        setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) { setMicUi(true) }
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() { setMicUi(false) }
                            override fun onError(error: Int) { setMicUi(false) }
                            override fun onResults(results: Bundle?) {
                                setMicUi(false)
                                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                val text = list?.firstOrNull().orEmpty().trim()
                                if (text.isNotEmpty()) submitVoiceText(text)
                            }
                            override fun onPartialResults(partialResults: Bundle?) {}
                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        })
                    }
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ml-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                speechRecognizer?.startListening(intent)
                setMicUi(true)
            } catch (_: Exception) {
                setMicUi(false)
                Toast.makeText(this, "Mic start cheyyaan pattiyilla.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setMicUi(listening: Boolean) {
        isListening = listening
        (micBtn.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (listening) "#DC2626" else "#1E293B")
        )
    }

    private fun submitVoiceText(spoken: String) {
        val safeText = JSONObject.quote(spoken)
        val js = """
            (function() {
              var inp = document.getElementById('promptInput');
              var form = document.getElementById('chatForm');
              if (inp && form) {
                inp.value = $safeText;
                if (form.requestSubmit) { form.requestSubmit(); }
                else { form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })); }
              }
            })();
        """.trimIndent()
        webView?.evaluateJavascript(js, null)
    }

    private fun loadSavedPage() {
        val prefs = getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("site_url", "")?.trim().orEmpty()
        if (raw.isEmpty()) return
        val sep = if (raw.contains("?")) "&" else "?"
        webView?.loadUrl(raw + sep + "overlay=1")
    }

    private fun injectOverlayStyling() {
        val js = """
            (function() {
              if (!document.getElementById('jarvisOverlayStyle')) {
                var st = document.createElement('style');
                st.id = 'jarvisOverlayStyle';
                st.textContent = 'html,body{background:transparent !important;} header,.dress-bar,#chat,.settings-box,#micBtn{display:none !important;} #avatarWrap{position:fixed !important;inset:0 0 38px 0 !important;width:100% !important;height:calc(100% - 38px) !important;max-width:none !important;max-height:none !important;pointer-events:none !important;} #avatarBadge{font-size:10px !important;max-width:95% !important;white-space:normal !important;text-align:center !important;} .input-bar{position:fixed !important;left:0 !important;right:0 !important;bottom:0 !important;padding:4px !important;background:rgba(15,23,42,0.78) !important;border-radius:12px !important;border:1px solid rgba(56,189,248,0.35) !important;} #promptInput{padding:5px 8px !important;font-size:12px !important;} #sendBtn{padding:5px 9px !important;font-size:11px !important;}';
                document.head.appendChild(st);
              }
              var chat = document.getElementById('chat');
              var badge = document.getElementById('avatarBadge');
              if (chat && badge && !window.__jarvisObs) {
                window.__jarvisObs = new MutationObserver(function() {
                  var bots = chat.querySelectorAll('.msg.bot');
                  if (bots.length) {
                    var t = (bots[bots.length - 1].textContent || '').trim();
                    if (t && t.length > 90) t = t.slice(0, 90) + '...';
                    if (t) badge.textContent = t;
                  }
                });
                window.__jarvisObs.observe(chat, { childList: true, subtree: true, characterData: true });
              }
              if (window.AndroidBridge && window.speechSynthesis) {
                window.speechSynthesis.cancel = function() { window.AndroidBridge.stop(); };
                window.speechSynthesis.speak = function(utter) {
                  if (utter && utter.text) {
                    if (typeof utter.onstart === 'function') { try { utter.onstart(); } catch(e){} }
                    window.AndroidBridge.speak(utter.text);
                  }
                };
              }
            })();
        """.trimIndent()
        webView?.evaluateJavascript(js, null)
    }

    inner class VoiceBridge {
        @JavascriptInterface
        fun speak(text: String) {
            mainHandler.post {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_utt")
            }
        }

        @JavascriptInterface
        fun stop() {
            mainHandler.post { tts?.stop() }
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        try { speechRecognizer?.destroy() } catch (_: Exception) {}
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        try { webView?.destroy() } catch (_: Exception) {}
        overlayRoot?.let {
            try { windowManager?.removeView(it) } catch (_: Exception) {}
        }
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

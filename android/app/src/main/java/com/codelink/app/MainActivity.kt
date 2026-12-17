@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")

package com.codelink.app

import android.Manifest
import android.app.*
import android.bluetooth.*
import android.content.*
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.InputFilter
import android.text.InputFilter.LengthFilter
import android.text.InputType
import android.text.TextUtils
import android.util.Base64
import android.util.TypedValue
import android.view.*
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.view.inputmethod.*
import android.webkit.*
import android.widget.*
import com.codelink.app.FormDialog.Submit
import com.codelink.app.ReminderState.Notice
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.*
import java.util.concurrent.*
import kotlin.math.max
import kotlin.math.min
import org.json.*

class MainActivity : Activity(), LinkConnection.Listener {
    private lateinit var presentation: SharedPreferences
    private lateinit var reminders: ReminderState
    private var groupTab = "B"
    private var notificationTarget = ""
    private lateinit var tabA: Button
    private lateinit var tabB: Button
    private lateinit var groupButton: Button
    private lateinit var renameButton: Button
    private lateinit var groupSummary: TextView
    private lateinit var attention: TextView
    private lateinit var runtime: LinkRuntime
    private var observing = false
    private lateinit var link: LinkConnection
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val handler: Handler = Handler(Looper.getMainLooper())
    private lateinit var terminalKeys: LinearLayout
    private lateinit var connectionStatus: TextView
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var emptyText: TextView
    private lateinit var banner: TextView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private lateinit var sessionList: LinearLayout
    private lateinit var approvals: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var outputScroll: ScrollView
    private lateinit var terminal: WebView
    private lateinit var outputFrame: FrameLayout
    private lateinit var sessionPane: LinearLayout
    private lateinit var detailPane: LinearLayout
    private lateinit var appHeader: LinearLayout
    private lateinit var keyStrip: View
    private lateinit var detailActions: View
    private lateinit var requestScroll: ScrollView
    private var dualPane = false
    private var detailOpen = false
    private var keepAwake = true
    private var requestCount = 0
    private val drafts: Bundle = Bundle()
    private var layoutRoot: View? = null
    private var layoutListener: OnGlobalLayoutListener? = null
    private var connectionSetup: AlertDialog? = null
    private var bluetoothScan = false
    private lateinit var scrollMode: Button
    private lateinit var scrollLatest: Button
    private lateinit var scrollControls: LinearLayout
    private var desktopScroll = true
    private var terminalFullscreen: Dialog? = null
    private lateinit var composerView: View
    private var fullscreenInput = false
    private var restoringOrientation = false
    private var priorOrientation = 0
    private var priorDisplayOrientation = 0
    private var noticeBannerId = ""
    private var noticeBannerKey = ""
    private var noticeBannerText = ""
    private var pendingScrollLines = 0
    private var pendingScrollLatest = false
    private var scrollSession = ""
    private var scrollRequest = ""
    @Volatile private var scrollEpoch: Long = 0

    private fun detachLayoutListener() {
        if (
            layoutRoot != null &&
                layoutListener != null &&
                layoutRoot?.viewTreeObserver?.isAlive == true
        )
            layoutRoot?.viewTreeObserver?.removeOnGlobalLayoutListener(layoutListener)
        layoutRoot = null
        layoutListener = null
    }

    private var selected = ""
    private var approvalsSignature = ""
    private var sessionSignature = ""
    private var currentKind = ""
    private var fullText = ""
    private var lastState: JSONObject? = null
    private var connected = false
    private var controller = false
    private var terminalReady = false
    private var building = false

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        runtime = LinkRuntime.get(this)
        link = runtime.link
        presentation = runtime.presentation
        reminders = runtime.reminders
        groupTab = presentation.getString("tab", "B") ?: "B"
        keepAwake = presentation.getBoolean("keepAwake", true)
        if (keepAwake) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (saved != null) {
            bluetoothScan = saved.getBoolean("bluetoothScan")
            scanSelection = saved.getString("scanSelection", "Auto") ?: "Auto"
            selected = saved.getString("selected", "").orEmpty()
            detailOpen = saved.getBoolean("detailOpen")
            val prior: Bundle? = saved.getBundle("drafts")
            if (prior != null) drafts.putAll(prior)
        }
        if (saved != null) {
            surface = saved.getString("surface", "home") ?: "home"
            artworkGif = saved.getBoolean("artworkGif", artworkGif)
        }
        buildUi()
        handleIntent(getIntent())
        if (
            Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        )
            requestPermissions(arrayOf<String>(Manifest.permission.POST_NOTIFICATIONS), 100)
        if (
            getIntent().getStringExtra("invite") == null &&
                getIntent().getStringExtra("btAddress") == null
        )
            runtime.ensureStarted()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        if (observing && lastState != null) consumeNotificationTarget()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val notice: String? = intent.getStringExtra("notice-session")
        if (notice != null) {
            notificationTarget = notice
            intent.removeExtra("notice-session")
        }
        val invite: String? = intent.getStringExtra("invite")
        val bt: String? = intent.getStringExtra("btAddress")
        try {
            if (invite != null && !invite.isEmpty()) {
                link.invite(invite)
                val mode: String? = intent.getStringExtra("mode")
                if (mode != null) { link.mode = mode; link.selectPolicy(mode) }
                link.save()
            }
            if (bt != null) {
                link.btAddress = bt
                link.mode = "Bluetooth"
                link.selectPolicy("Bluetooth")
                link.save()
            }
            if (invite != null || bt != null) {
                if (link.policy.selection == "Bluetooth" && bt == null) bluetoothDialog() else runtime.start()
            }
        } catch (e: Exception) {
            toast(e.message)
        }
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        if (terminalFullscreen != null || restoringOrientation) return
        buildUi()
        val snapshot: JSONObject? = runtime.snapshot()
        if (snapshot != null) applyState(snapshot)
    }

    override fun onSaveInstanceState(saved: Bundle) {
        saveDraft()
        saved.putBoolean("bluetoothScan", bluetoothScan)
        saved.putString("scanSelection", scanSelection)
        saved.putBundle("drafts", drafts)
        saved.putString("selected", selected)
        saved.putBoolean("detailOpen", detailOpen)
        saved.putString("surface", surface)
        saved.putBoolean("artworkGif", artworkGif)
        super.onSaveInstanceState(saved)
    }

    private fun saveDraft() {
        if (::input.isInitialized && !selected.isEmpty())
            drafts.putString(selected, input.getText().toString())
    }

    private fun showSessionList() {
        surface = "workspace"
        detailOpen = false
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.getWindowToken(), 0)
        input.clearFocus()
        updatePanes()
    }

    private fun updatePanes() {
        sessionPane.setVisibility(if (dualPane || !detailOpen) View.VISIBLE else View.GONE)
        detailPane.setVisibility(if (dualPane || detailOpen) View.VISIBLE else View.GONE)
        updateSurface()
    }

    override fun onBackPressed() {
        if (terminalFullscreen != null) {
            terminalFullscreen?.dismiss()
            return
        }
        if (surface == "home") {
            super.onBackPressed()
            return
        }
        if (surface != "workspace") {
            showSurface("workspace")
            return
        }
        if (!dualPane && detailOpen) {
            showSessionList()
            return
        }
        showSurface("home")
    }

    private fun fullscreenTerminal() {
        if (terminalFullscreen != null || selected.isEmpty()) return
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.getWindowToken(), 0)
        input.clearFocus()
        priorOrientation = getRequestedOrientation()
        priorDisplayOrientation =
            if (
                getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
            )
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        fullscreenInput = false
        val moved: Array<View> = arrayOf<View>(outputFrame, keyStrip, composerView)
        val positions: IntArray = IntArray(moved.size)
        val priorParams: Array<ViewGroup.LayoutParams?> =
            arrayOfNulls<ViewGroup.LayoutParams>(moved.size)
        for (i in moved.indices) {
            positions[i] = detailPane.indexOfChild(moved[i])
            priorParams[i] = moved[i].getLayoutParams()
        }
        for (view in moved) detailPane.removeView(view)
        val dialog: Dialog =
            Dialog(this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        terminalFullscreen = dialog
        val full: LinearLayout = LinearLayout(this)
        full.setOrientation(1)
        full.setBackgroundColor(DARK)
        full.setPadding(dp(8f), 0, dp(8f), 0)
        full.setContentDescription("terminal-fullscreen-pane")
        val bar: LinearLayout = LinearLayout(this)
        bar.setGravity(Gravity.CENTER_VERTICAL)
        bar.setPadding(0, dp(2f), 0, dp(2f))
        val back: Button = button("返回", { dialog.dismiss() })
        back.setContentDescription("exit-terminal-fullscreen")
        bar.addView(back)
        val name: TextView = text(title.getText().toString(), 13, -0x1b1423)
        name.setSingleLine(true)
        name.setEllipsize(TextUtils.TruncateAt.END)
        bar.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
        val typing: Button =
            button(
                "输入",
                {
                    fullscreenInput = !fullscreenInput
                    composerView.setVisibility(if (fullscreenInput) View.VISIBLE else View.GONE)
                    keyStrip.setVisibility(if (fullscreenInput) View.VISIBLE else View.GONE)
                    if (fullscreenInput) {
                        input.requestFocus()
                        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                            .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
                    } else {
                        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                            .hideSoftInputFromWindow(input.getWindowToken(), 0)
                        input.clearFocus()
                    }
                },
            )
        typing.setContentDescription("fullscreen-input")
        bar.addView(typing)
        val latest: Button =
            button(
                "回到最新",
                { if (terminalReady) terminal.evaluateJavascript("scrollLatest()", null) },
            )
        latest.setContentDescription("fullscreen-latest")
        bar.addView(latest)
        full.addView(bar, LinearLayout.LayoutParams(-1, dp(48f)))
        full.addView(outputFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        full.addView(composerView, LinearLayout.LayoutParams(-1, -2))
        full.addView(keyStrip, LinearLayout.LayoutParams(-1, dp(48f)))
        composerView.setVisibility(View.GONE)
        keyStrip.setVisibility(View.GONE)
        dialog.setContentView(full)
        dialog.setOnDismissListener(
            DialogInterface.OnDismissListener { d: DialogInterface? ->
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(input.getWindowToken(), 0)
                input.clearFocus()
                for (i in moved.indices) {
                    full.removeView(moved[i])
                    detailPane.addView(moved[i], positions[i], priorParams[i])
                }
                composerView.setVisibility(View.VISIBLE)
                keyStrip.setVisibility(
                    if (currentKind == "terminal" || currentKind == "observer") View.VISIBLE
                    else View.GONE
                )
                terminalFullscreen = null
                restoringOrientation = true
                setRequestedOrientation(priorDisplayOrientation)
                handler.postDelayed(
                    {
                        if (terminalFullscreen == null) {
                            val rotationLocked: Boolean =
                                Settings.System.getInt(
                                    getContentResolver(),
                                    Settings.System.ACCELEROMETER_ROTATION,
                                    0,
                                ) == 0
                            setRequestedOrientation(
                                if (
                                    priorOrientation ==
                                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED &&
                                        rotationLocked
                                )
                                    priorDisplayOrientation
                                else priorOrientation
                            )
                            restoringOrientation = false
                        }
                    },
                    1500,
                )
            }
        )
        dialog.show()
        val window = requireNotNull(dialog.window)
        window.setLayout(-1, -1)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window
            .getDecorView()
            .setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    }

    private fun dp(n: Float): Int {
        return (n * getResources().getDisplayMetrics().density + 0.5f).toInt()
    }

    private fun text(value: String?, size: Int, color: Int): TextView {
        val v: TextView = TextView(this)
        v.setText(value)
        v.setTextSize(size.toFloat())
        v.setTextColor(color)
        return v
    }

    private fun bg(color: Int, radius: Int): GradientDrawable {
        val d: GradientDrawable = GradientDrawable()
        d.setColor(color)
        d.setCornerRadius(dp(radius.toFloat()).toFloat())
        return d
    }

    private fun button(label: String?, action: Runnable): Button {
        val b: Button = Button(this)
        b.setText(label)
        b.setTextColor(INK)
        b.setTextSize(13f)
        b.setAllCaps(false)
        b.setMinWidth(dp(48f))
        b.setMinimumWidth(dp(48f))
        b.setMinHeight(dp(48f))
        b.setMinimumHeight(dp(48f))
        b.setBackground(surfaceBackground(-1, 8, -0x1e1828))
        b.setPadding(dp(12f), 0, dp(12f), 0)
        val p: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, -2)
        p.setMargins(0, 0, dp(8f), 0)
        b.setLayoutParams(p)
        b.setOnClickListener({ v: View? -> action.run() })
        return b
    }

    private var surface = "home"
    private var surfaceSignature = ""
    private var artworkGif: Boolean = Random().nextBoolean()
    private lateinit var surfaceRoot: FrameLayout
    private lateinit var workspaceRoot: LinearLayout
    private lateinit var homeRoot: LinearLayout
    private lateinit var bottomNav: LinearLayout
    private lateinit var auxiliaryContent: LinearLayout
    private lateinit var auxiliaryPage: ScrollView
    private lateinit var pageHeading: TextView
    private lateinit var homeStatus: TextView
    private lateinit var homePeerStatus: TextView
    private lateinit var homePeerMarker: TextView
    private lateinit var homeAlertTitle: TextView
    private lateinit var homeAlertDetail: TextView
    private lateinit var waitingStat: TextView
    private lateinit var runningStat: TextView
    private lateinit var batchStat: TextView
    private lateinit var homeConnect: Button
    private lateinit var tabAll: Button
    private var homeAlertTarget: JSONObject? = null

    private fun glyph(name: String, color: Int, size: Int): Drawable {
        val d: Drawable = UiGlyph(name, color)
        d.setBounds(0, 0, dp(size.toFloat()), dp(size.toFloat()))
        return d
    }

    private fun surfaceBackground(color: Int, radius: Int, stroke: Int): GradientDrawable {
        val d: GradientDrawable = bg(color, radius)
        d.setStroke(dp(1f), stroke)
        return d
    }

    private fun primaryButton(button: Button) {
        button.setTextColor(
            ColorStateList(
                arrayOf<IntArray>(
                    kotlin.intArrayOf(-android.R.attr.state_enabled),
                    kotlin.intArrayOf(),
                ),
                kotlin.intArrayOf(-0xa99eb1, -0x8070f),
            )
        )
        val states: StateListDrawable = StateListDrawable()
        states.addState(kotlin.intArrayOf(-android.R.attr.state_enabled), bg(-0x1d1a24, 9))
        states.addState(kotlin.intArrayOf(android.R.attr.state_pressed), bg(-0xb9aec2, 9))
        states.addState(kotlin.intArrayOf(), bg(PRIMARY, 9))
        button.setBackground(states)
    }

    private fun iconButton(name: String, description: String?, run: Runnable): Button {
        val b: Button = button("", run)
        b.setContentDescription(description)
        b.setPadding(0, dp(10f), 0, dp(10f))
        b.setCompoundDrawables(null, glyph(name, GREEN, 20), null, null)
        b.setLayoutParams(LinearLayout.LayoutParams(dp(44f), dp(44f)))
        return b
    }

    private fun statTile(row: LinearLayout, label: String, warm: Boolean, run: Runnable): TextView {
        val tile: LinearLayout = LinearLayout(this)
        tile.setOrientation(0)
        tile.setGravity(Gravity.CENTER_VERTICAL)
        tile.setPadding(dp(11f), dp(13f), dp(11f), dp(13f))
        tile.setBackground(
            surfaceBackground(if (warm) -0x208 else -1, 10, if (warm) -0x15233f else -0x1a1722)
        )
        tile.setOnClickListener({ v: View? -> run.run() })
        tile.setContentDescription(
            "summary-" + (if (warm) "waiting" else if (label == "运行中") "running" else "batch")
        )
        val words: LinearLayout = LinearLayout(this)
        words.setOrientation(1)
        words.addView(text(label, 10, if (warm) -0x6b8ec5 else -0x8e7e9e))
        val value: TextView = text("0", 24, INK)
        value.setSingleLine(true)
        value.setAutoSizeTextTypeUniformWithConfiguration(14, 24, 1, TypedValue.COMPLEX_UNIT_SP)
        value.setPadding(0, dp(9f), 0, 0)
        words.addView(value, LinearLayout.LayoutParams(-1, dp(39f)))
        tile.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        val icon: TextView = text("", 12, GREEN)
        icon.setCompoundDrawables(
            glyph(
                if (warm) "shield" else if (label == "运行中") "terminal" else "check",
                if (warm) -0x5377b0 else GREEN,
                18,
            ),
            null,
            null,
            null,
        )
        if (!dualPane && getResources().getConfiguration().screenWidthDp >= 390)
            tile.addView(icon, LinearLayout.LayoutParams(dp(20f), dp(24f)))
        val lp: LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        lp.setMargins(0, 0, dp((if (row.getChildCount() == 2) 0 else 8).toFloat()), 0)
        row.addView(tile, lp)
        return value
    }

    private fun buildBottomNav(): LinearLayout {
        val nav: LinearLayout = LinearLayout(this)
        nav.setGravity(Gravity.CENTER_VERTICAL)
        nav.setPadding(0, dp(7f), 0, dp(5f))
        val ids: Array<String> = arrayOf<String>("workspace", "devices", "messages", "settings")
        val labels: Array<String> = arrayOf<String>("工作台", "设备", "消息", "设置")
        for (i in ids.indices) {
            val id: String = ids[i]
            val b: Button = button(labels[i], { showSurface(id) })
            b.setTag(id)
            b.setContentDescription("nav-" + id)
            b.setTextSize(10f)
            b.setPadding(0, dp(5f), 0, dp(5f))
            b.setCompoundDrawables(null, glyph(id, GREEN, 19), null, null)
            b.setCompoundDrawablePadding(dp(4f))
            nav.addView(b, LinearLayout.LayoutParams(0, -1, 1f))
        }
        return nav
    }

    private fun showSurface(next: String) {
        saveDraft()
        if (::input.isInitialized) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(input.getWindowToken(), 0)
            input.clearFocus()
        }
        if (terminalFullscreen != null) terminalFullscreen?.dismiss()
        surface = next
        if (next == "workspace") detailOpen = false
        surfaceSignature = ""
        updatePanes()
        refreshSurface()
    }

    private fun updateSurface() {
        if (!::homeRoot.isInitialized || !::workspaceRoot.isInitialized) return
        val home: Boolean = surface == "home"
        homeRoot.setVisibility(if (home) View.VISIBLE else View.GONE)
        workspaceRoot.setVisibility(if (home) View.GONE else View.VISIBLE)
        if (home) return
        val work: Boolean = surface == "workspace"
        body.setVisibility(if (work) View.VISIBLE else View.GONE)
        auxiliaryPage.setVisibility(if (work) View.GONE else View.VISIBLE)
        appHeader.setVisibility(if (work && detailOpen && !dualPane) View.GONE else View.VISIBLE)
        pageHeading.setText(
            if (work) "工作台"
            else if (surface == "devices") "设备" else if (surface == "messages") "消息" else "设置"
        )
        for (i in 0..<bottomNav.getChildCount()) {
            val b: Button = bottomNav.getChildAt(i) as Button
            val chosen: Boolean = surface == b.getTag()
            b.setBackground(bg(if (chosen) -0x171021 else CREAM, 10))
            b.setTextColor(if (chosen) GREEN else -0x645973)
        }
    }

    private fun quickConnect() {
        if (link.pin.isEmpty()) {
            connectionDialog()
            return
        }
        if (connected) {
            showSurface("workspace")
            return
        }
        if (link.policy.selection == "Bluetooth" && link.btAddress.isEmpty()) bluetoothDialog()
        else runtime.start()
    }

    private fun homeImage(): ImageView {
        val image: ImageView = ImageView(this)
        try {
            if (artworkGif) {
                val d: Drawable? =
                    ImageDecoder.decodeDrawable(
                        ImageDecoder.createSource(getAssets(), "startup.gif")
                    )
                image.setImageDrawable(d)
                image.setScaleType(ImageView.ScaleType.FIT_CENTER)
                if (d is AnimatedImageDrawable) (d as AnimatedImageDrawable).start()
            } else {
                image.setImageResource(R.drawable.home_painting)
                image.setScaleType(ImageView.ScaleType.MATRIX)
                image.addOnLayoutChangeListener({
                    v: View?,
                    l: Int,
                    t: Int,
                    r: Int,
                    b: Int,
                    ol: Int,
                    ot: Int,
                    or: Int,
                    ob: Int ->
                    val d: Drawable? = image.getDrawable()
                    if (d == null || r - l <= 0) return@addOnLayoutChangeListener
                    val scale: Float =
                        max(
                            (r - l).toFloat() / d.getIntrinsicWidth(),
                            (b - t).toFloat() / d.getIntrinsicHeight(),
                        )
                    val m: Matrix = Matrix()
                    m.setScale(scale, scale)
                    m.postTranslate(((r - l) - d.getIntrinsicWidth() * scale) / 2, 0f)
                    image.setImageMatrix(m)
                })
            }
        } catch (ignored: Exception) {}
        image.setContentDescription("首页插画")
        return image
    }

    private fun buildHome() {
        val wideHome: Boolean =
            getResources().getConfiguration().screenWidthDp >
                getResources().getConfiguration().screenHeightDp
        homeRoot = LinearLayout(this)
        homeRoot.setOrientation(1)
        homeRoot.setBackgroundColor(CREAM)
        homeRoot.setPadding(dp(14f), 0, dp(14f), dp(14f))
        homeRoot.setContentDescription("home-screen")
        surfaceRoot.addView(homeRoot, FrameLayout.LayoutParams(-1, -1))
        val header: LinearLayout = LinearLayout(this)
        header.setGravity(Gravity.CENTER_VERTICAL)
        val brand: TextView = text("Code Link", 21, INK)
        brand.setTypeface(null, Typeface.BOLD)
        brand.setCompoundDrawables(glyph("link", INK, 25), null, null, null)
        brand.setCompoundDrawablePadding(dp(10f))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button("工作台 →", { showSurface("workspace") }))
        homeRoot.addView(
            header,
            LinearLayout.LayoutParams(-1, dp((if (wideHome) 48 else 60).toFloat())),
        )
        val homeBody: LinearLayout = LinearLayout(this)
        homeBody.setOrientation(if (wideHome) 0 else 1)
        homeRoot.addView(homeBody, LinearLayout.LayoutParams(-1, 0, 1f))
        val art: FrameLayout = FrameLayout(this)
        art.setBackground(bg(-0xd8ccc9, 13))
        art.setClipToOutline(true)
        homeBody.addView(
            art,
            if (wideHome) LinearLayout.LayoutParams(0, -1, 1f)
            else LinearLayout.LayoutParams(-1, 0, 1f),
        )
        val image: ImageView = homeImage()
        val imageSize: FrameLayout.LayoutParams = FrameLayout.LayoutParams(-1, -1)
        if (artworkGif) {
            imageSize.bottomMargin = dp(90f)
            imageSize.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }
        art.addView(image, imageSize)
        val dock: LinearLayout = LinearLayout(this)
        dock.setOrientation(1)
        dock.setPadding(dp(15f), dp(11f), dp(15f), dp(12f))
        dock.setBackground(surfaceBackground(-0xa000001, 12, -0xa0911))
        val cap: TextView = text("●  REAL-TIME ALERTS", 9, -0x756986)
        dock.addView(cap)
        val row: LinearLayout = LinearLayout(this)
        row.setGravity(Gravity.CENTER_VERTICAL)
        val words: LinearLayout = LinearLayout(this)
        words.setOrientation(1)
        homeAlertTitle = text("尚无待处理任务", 13, INK)
        homeAlertTitle.setTypeface(null, Typeface.BOLD)
        homeAlertTitle.setSingleLine(true)
        homeAlertTitle.setEllipsize(TextUtils.TruncateAt.END)
        homeAlertDetail = text("", 10, -0x71677f)
        homeAlertDetail.setSingleLine(true)
        homeAlertDetail.setPadding(0, dp(5f), 0, 0)
        words.addView(homeAlertTitle)
        words.addView(homeAlertDetail)
        row.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(
            iconButton(
                "arrow",
                "home-alert-open",
                { homeAlertTarget?.let { openSession(it) } ?: showSurface("messages") },
            )
        )
        dock.addView(row)
        val dockSize: FrameLayout.LayoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        dockSize.setMargins(dp(15f), 0, dp(15f), dp(16f))
        art.addView(dock, dockSize)
        val connection: LinearLayout = LinearLayout(this)
        connection.setOrientation(1)
        connection.setPadding(
            dp((if (wideHome) 18 else 8).toFloat()),
            dp((if (wideHome) 0 else 15).toFloat()),
            dp(8f),
            0,
        )
        if (wideHome) connection.setGravity(Gravity.CENTER_VERTICAL)
        homeBody.addView(
            connection,
            if (wideHome) LinearLayout.LayoutParams(0, -1, 1f)
            else LinearLayout.LayoutParams(-1, -2),
        )
        val heading: TextView = text("连接电脑", if (wideHome) 20 else 24, INK)
        heading.setPadding(0, 0, 0, dp(9f))
        connection.addView(heading)
        val recent: TextView = text("最近连接", 11, -0x766a84)
        recent.setPadding(0, 0, 0, dp(8f))
        connection.addView(recent)
        if (wideHome) recent.setVisibility(View.GONE)
        val peer: LinearLayout = LinearLayout(this)
        peer.setGravity(Gravity.CENTER_VERTICAL)
        peer.setPadding(dp(14f), dp(10f), dp(12f), dp(10f))
        peer.setBackground(surfaceBackground(-0x8060d, 11, -0x5b4a6c))
        peer.setContentDescription("recent-computer")
        peer.setOnClickListener({ v: View? -> quickConnect() })
        val pc: TextView = text("", 14, GREEN)
        pc.setCompoundDrawables(glyph("monitor", GREEN, 26), null, null, null)
        peer.addView(pc)
        val peerWords: LinearLayout = LinearLayout(this)
        peerWords.setOrientation(1)
        peerWords.setPadding(dp(12f), 0, dp(10f), 0)
        homePeerName = text("", 14, INK)
        homePeerName.setSingleLine(true)
        homePeerName.setEllipsize(TextUtils.TruncateAt.END)
        peerWords.addView(homePeerName)
        homePeerStatus = text("", 10, -0x6f627f)
        homePeerStatus.setPadding(0, dp(5f), 0, 0)
        peerWords.addView(homePeerStatus)
        peer.addView(peerWords, LinearLayout.LayoutParams(0, -2, 1f))
        homePeerMarker = text("○", 18, GREEN)
        peer.addView(homePeerMarker)
        connection.addView(
            peer,
            LinearLayout.LayoutParams(-1, dp((if (wideHome) 58 else 68).toFloat())),
        )
        homeConnect = button("连接电脑 →", { quickConnect() })
        homeConnect.setContentDescription("home-quick-connect")
        primaryButton(homeConnect)
        homeConnect.setGravity(Gravity.CENTER)
        val cp: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, dp(48f))
        cp.setMargins(0, dp(10f), 0, 0)
        connection.addView(homeConnect, cp)
        homeStatus = text("", 10, -0x746786)
        homeStatus.setMaxLines(1)
        homeStatus.setEllipsize(TextUtils.TruncateAt.END)
        homeStatus.setGravity(Gravity.CENTER)
        homeStatus.setPadding(0, dp(8f), 0, dp(9f))
        connection.addView(homeStatus)
        if (wideHome) homeStatus.setVisibility(View.GONE)
        val pair: Button = button("连接新电脑", { connectionDialog("Remote") })
        pair.setContentDescription("home-scan-computer")
        pair.setCompoundDrawables(glyph("plus", GREEN, 19), null, null, null)
        pair.setCompoundDrawablePadding(dp(8f))
        pair.setBackground(surfaceBackground(CREAM, 9, -0x292036))
        connection.addView(pair, LinearLayout.LayoutParams(-1, dp(44f)))
    }

    private lateinit var homePeerName: TextView

    private fun openAttention() {
        val all: JSONArray = visibleSessions()
        for (i in 0..<all.length()) {
            val s: JSONObject? = all.optJSONObject(i)
            if (
                s != null &&
                    (s.optString("status") == "approval" || s.optString("status") == "input")
            ) {
                openSession(s)
                return
            }
        }
        showSurface("messages")
    }

    private fun openRunning() {
        val all: JSONArray = visibleSessions()
        for (i in 0..<all.length()) {
            val s: JSONObject? = all.optJSONObject(i)
            if (s != null && s.optString("status") == "running") {
                openSession(s)
                return
            }
        }
    }

    private fun refreshSurface() {
        if (!::homeRoot.isInitialized) return
        val all: JSONArray = visibleSessions()
        val statisticItems: kotlin.collections.MutableList<ReminderState.Item> =
            ArrayList<ReminderState.Item>()
        var priority: JSONObject? = null
        for (i in 0..<all.length()) {
            val s: JSONObject? = all.optJSONObject(i)
            if (s == null) continue
            val status: String = s.optString("status")
            val pending: Boolean = status == "approval" || status == "input"
            statisticItems.add(ReminderState.Item(reminderId(s), groupOf(s), status, "", ""))
            if (
                priority == null ||
                    pending &&
                        !(priority.optString("status") == "approval" ||
                            priority.optString("status") == "input")
            )
                priority = s
        }
        val statistics: WorkspaceStats = WorkspaceStats.from(statisticItems)
        waitingStat.setText(String.format(Locale.ROOT, "%02d", statistics.waiting))
        runningStat.setText(String.format(Locale.ROOT, "%02d", statistics.running))
        batchStat.setText(statistics.batchDone.toString() + " / " + statistics.batchTotal)
        homeAlertTarget = priority
        homeAlertTitle.setText(if (priority == null) "暂无任务" else displayName(priority))
        homeAlertDetail.setText(if (priority == null) "" else label(priority.optString("status")))
        homePeerName.setText(
            if (link.pin.isEmpty()) "尚未配对电脑" else lastState?.optString("host")
                ?: getSharedPreferences("connection", 0).getString("hostName", "已配对的电脑")
        )
        homePeerStatus.setText(
            if (link.pin.isEmpty()) "扫描电脑配对码"
            else if (connected) link.policyLabel() + " · " + link.modeLabel() else "已保存配对 · " + link.policyLabel()
        )
        homePeerMarker.text = if (connected) "●" else "○"
        homeConnect.setText(
            if (link.pin.isEmpty()) "连接新电脑 →" else if (connected) "进入工作台 →" else "快速重连 →"
        )
        homeStatus.setText(if (link.pin.isEmpty()) "" else connectionStatus.getText())
        if (surface == "devices" || surface == "messages" || surface == "settings")
            renderAuxiliary()
    }

    private fun surfaceCard(): LinearLayout {
        val card: LinearLayout = LinearLayout(this)
        card.setOrientation(1)
        card.setPadding(dp(20f), dp(19f), dp(20f), dp(19f))
        card.setBackground(surfaceBackground(-1, 12, -0x1c1726))
        val lp: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, 0, 0, dp(13f))
        card.setLayoutParams(lp)
        return card
    }

    private fun addSetting(
        card: LinearLayout,
        title: String?,
        description: String?,
        action: Runnable,
    ) {
        val row: LinearLayout = LinearLayout(this)
        row.setGravity(Gravity.CENTER_VERTICAL)
        row.setPadding(0, dp(9f), 0, dp(9f))
        val words: LinearLayout = LinearLayout(this)
        words.setOrientation(1)
        words.addView(text(title, 14, INK))
        val sub: TextView = text(description, 11, -0x857b93)
        sub.setPadding(0, dp(5f), 0, 0)
        words.addView(sub)
        row.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(iconButton("arrow", "setting-" + title, action))
        row.setOnClickListener({ v: View? -> action.run() })
        card.addView(row)
    }

    private fun renderAuxiliary() {
        var sig: String =
            surface + connected + keepAwake + (lastState?.optString("host").orEmpty()) + link.mode + link.policy.save() + connectionStatus.text
        val all: JSONArray = visibleSessions()
        for (i in 0..<all.length()) {
            val s: JSONObject? = all.optJSONObject(i)
            if (s != null)
                sig +=
                    s.optString("id") +
                        s.optString("status") +
                        displayName(s) +
                        reminders.unread(reminderId(s))
        }
        if (sig == surfaceSignature) return
        surfaceSignature = sig
        auxiliaryContent.removeAllViews()
        if (surface == "devices") {
            val card: LinearLayout = surfaceCard()
            val heading: LinearLayout = LinearLayout(this)
            heading.setGravity(Gravity.CENTER_VERTICAL)
            val icon: TextView = text("", 14, GREEN)
            icon.setCompoundDrawables(glyph("monitor", GREEN, 30), null, null, null)
            icon.setPadding(0, 0, dp(14f), 0)
            heading.addView(icon)
            val words: LinearLayout = LinearLayout(this)
            words.setOrientation(1)
            val pc: TextView = text(homePeerName.getText().toString(), 17, INK)
            pc.setTypeface(null, Typeface.BOLD)
            words.addView(pc)
            val status: TextView =
                text(
                    if (connected) "● 已连接 · " + link.modeLabel()
                    else if (link.pin.isEmpty()) "尚未配对" else "○ " + connectionStatus.text,
                    11,
                    -0x8e7e9e,
                )
            status.setPadding(0, dp(7f), 0, 0)
            words.addView(status)
            heading.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(heading)
            val details: LinearLayout = LinearLayout(this)
            details.setPadding(0, dp(22f), 0, dp(18f))
            val values: Array<String?> =
                arrayOf<String?>(
                    link.policyLabel(),
                    all.length().toString() + " 个终端",
                    if (controller) "可控制" else "只读",
                )
            val labels: Array<String?> = arrayOf<String?>("连接方式", "终端访问", "操作权限")
            for (i in 0..2) {
                val column: LinearLayout = LinearLayout(this)
                column.setOrientation(1)
                column.addView(text(values[i], 12, GREEN))
                val label: TextView = text(labels[i], 10, -0x857b93)
                label.setPadding(0, dp(6f), 0, 0)
                column.addView(label)
                details.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
            }
            card.addView(details)
            val line: View = View(this)
            line.setBackgroundColor(-0x1c1824)
            card.addView(line, LinearLayout.LayoutParams(-1, dp(1f)))
            val actions: LinearLayout = LinearLayout(this)
            actions.setPadding(0, dp(16f), 0, 0)
            val connect: Button =
                button(
                    if (connected) "断开连接" else "快速重连",
                    {
                        if (connected) runtime.disconnect() else quickConnect()
                        surfaceSignature = ""
                        refreshSurface()
                    },
                )
            if (!connected) primaryButton(connect)
            actions.addView(connect)
            actions.addView(button("连接方式", { connectionDialog() }))
            if (!connected && link.policy.selection != "Auto") actions.addView(button("改用自动选择", {
                link.selectPolicy("Auto"); runtime.start()
            }))
            card.addView(actions)
            card.addView(button("连接详情", { connectionDetails() }))
            auxiliaryContent.addView(card)
            val pair: Button = button("连接新电脑", { connectionDialog() })
            primaryButton(pair)
            auxiliaryContent.addView(pair)
        } else if (surface == "messages") {
            var any = false
            for (i in 0..<all.length()) {
                val s: JSONObject? = all.optJSONObject(i)
                if (s == null) continue
                val status: String = s.optString("status")
                val n: Notice? = reminders.unread(reminderId(s))
                if (n == null && (status != "approval") && (status != "input")) continue
                any = true
                val card: LinearLayout = surfaceCard()
                card.addView(text(displayName(s), 15, INK))
                card.addView(
                    text(if (n == null) label(status) else reminderLabel(n.kind), 12, GREEN)
                )
                card.addView(button("查看终端 →", { openSession(s) }))
                auxiliaryContent.addView(card)
            }
            if (reminders.batchUnread()) {
                any = true
                val card: LinearLayout = surfaceCard()
                card.addView(text("B 组全部完成", 15, INK))
                card.addView(
                    button(
                        "查看并确认",
                        {
                            acknowledgeBatch()
                            showSurface("workspace")
                            chooseGroup("B")
                        },
                    )
                )
                auxiliaryContent.addView(card)
            }
            if (!any) auxiliaryContent.addView(text("暂无消息", 14, -0x6d627c))
        } else if (surface == "settings") {
            val notifications: LinearLayout = surfaceCard()
            notifications.addView(text("提醒", 15, INK))
            addSetting(notifications, "任务通知", "A 组逐项提醒，B 组全部完成后提醒", { backgroundSettings() })
            addSetting(notifications, "后台保持连接", "切换应用后继续接收进度与授权请求", { backgroundSettings() })
            val awakeRow: LinearLayout = LinearLayout(this)
            awakeRow.setGravity(Gravity.CENTER_VERTICAL)
            awakeRow.setPadding(0, dp(14f), 0, dp(8f))
            val awakeWords: LinearLayout = LinearLayout(this)
            awakeWords.setOrientation(1)
            awakeWords.addView(text("终端常亮", 14, INK))
            val description: TextView = text("查看终端时保持屏幕开启", 11, -0x857b93)
            description.setPadding(0, dp(6f), 0, 0)
            awakeWords.addView(description)
            awakeRow.addView(awakeWords, LinearLayout.LayoutParams(0, -2, 1f))
            val awake: Switch = Switch(this)
            awake.setContentDescription("keep-terminal-awake")
            awake.setChecked(keepAwake)
            awake.setOnCheckedChangeListener(
                CompoundButton.OnCheckedChangeListener { b: CompoundButton?, on: Boolean ->
                    keepAwake = on
                    presentation.edit().putBoolean("keepAwake", on).apply()
                    if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            )
            awakeRow.addView(awake)
            notifications.addView(awakeRow)
            auxiliaryContent.addView(notifications)
            val connections: LinearLayout = surfaceCard()
            connections.addView(text("连接方式", 15, INK))
            addSetting(connections, "连接策略", link.policyLabel(), { connectionDialog() })
            addSetting(connections, "自动连接顺序", link.policy.order.joinToString(" → ") { link.transportLabel(it) }, { connectionOrder() })
            addSetting(connections, "远程连接", "自动选择直连或中继", { connectionDialog("Remote") })
            addSetting(connections, "USB", "通过数据线连接电脑", { connectionDialog("USB") })
            addSetting(connections, "蓝牙", "附近设备直连", { bluetoothDialog() })
            addSetting(connections, "局域网", "在同一网络中连接", { connectionDialog("Wi-Fi") })
            auxiliaryContent.addView(connections)
            val workspace: LinearLayout = surfaceCard()
            workspace.addView(text("工作空间", 15, INK))
            addSetting(workspace, "重新连接", "保留当前配对信息", { quickConnect() })
            auxiliaryContent.addView(workspace)
            auxiliaryContent.addView(button("返回首页", { showSurface("home") }))
        }
    }

    private fun buildUi() {
        detachLayoutListener()
        saveDraft()
        val draft: String = drafts.getString(selected, "")
        val connectionText: String =
            if (!::connectionStatus.isInitialized) "尚未连接" else connectionStatus.getText().toString()
        if (::terminal.isInitialized) {
            terminal.removeJavascriptInterface("CodeLink")
            terminal.destroy()
        }
        building = true
        sessionSignature = ""
        approvalsSignature = ""
        surfaceSignature = ""
        terminalReady = false
        val config: Configuration = getResources().getConfiguration()
        dualPane = config.screenWidthDp >= 600 && config.screenHeightDp >= 480
        surfaceRoot = FrameLayout(this)
        surfaceRoot.setBackgroundColor(CREAM)
        surfaceRoot.setFocusableInTouchMode(true)
        val root: LinearLayout = LinearLayout(this)
        root.setOrientation(1)
        root.setPadding(
            dp((if (dualPane) 20 else 14).toFloat()),
            0,
            dp((if (dualPane) 20 else 14).toFloat()),
            0,
        )
        workspaceRoot = root
        surfaceRoot.addView(root, FrameLayout.LayoutParams(-1, -1))
        appHeader = LinearLayout(this)
        appHeader.setOrientation(1)
        root.addView(appHeader, LinearLayout.LayoutParams(-1, -2))
        val header: LinearLayout = LinearLayout(this)
        header.setGravity(Gravity.CENTER_VERTICAL)
        header.setPadding(dp(4f), dp(8f), 0, dp(6f))
        pageHeading = text("工作台", 20, INK)
        pageHeading.setTypeface(null, Typeface.BOLD)
        header.addView(pageHeading, LinearLayout.LayoutParams(0, -2, 1f))
        val connect: Button = button("连接电脑", { connectionDialog() })
        connect.setContentDescription("connect-device")
        header.addView(connect)
        val more: Button = iconButton("more", "connection-options", {})
        more.setOnClickListener({ v: View? -> connectionMenu(v) })
        header.addView(more)
        appHeader.addView(header)
        connectionStatus = text(connectionText, 11, if (connected) GREEN else -0x5787b8)
        connectionStatus.setContentDescription("connection-status")
        connectionStatus.setMaxLines(1)
        connectionStatus.setEllipsize(TextUtils.TruncateAt.END)
        connectionStatus.setPadding(dp(4f), 0, 0, dp(10f))
        appHeader.addView(connectionStatus)
        body = LinearLayout(this)
        body.setOrientation(0)
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        sessionPane = LinearLayout(this)
        sessionPane.setOrientation(1)
        sessionPane.setContentDescription("terminal-list-pane")
        val stats: LinearLayout = LinearLayout(this)
        stats.setPadding(0, dp(6f), 0, dp(18f))
        waitingStat = statTile(stats, "待处理", true, { openAttention() })
        runningStat = statTile(stats, "运行中", false, { openRunning() })
        batchStat = statTile(stats, "B 组进度", false, { chooseGroup("B") })
        sessionPane.addView(stats)
        val listSurface: LinearLayout = LinearLayout(this)
        listSurface.setOrientation(1)
        listSurface.setPadding(dp(12f), dp(16f), dp(12f), dp(12f))
        listSurface.setBackground(surfaceBackground(-1, 12, -0x1a1722))
        sessionPane.addView(listSurface, LinearLayout.LayoutParams(-1, 0, 1f))
        val listTitle: TextView = text("我的终端", 14, INK)
        listTitle.setTypeface(null, Typeface.BOLD)
        listTitle.setPadding(dp(4f), 0, 0, dp(12f))
        listSurface.addView(listTitle)
        val tabs: LinearLayout = LinearLayout(this)
        tabs.setPadding(dp(3f), dp(3f), dp(3f), dp(3f))
        tabs.setBackground(bg(-0xf0c17, 8))
        tabAll = button("全部", { chooseGroup("all") })
        tabA = button("A · 单项", { chooseGroup("A") })
        tabB = button("B · 整组", { chooseGroup("B") })
        for (b in arrayOf<Button>(tabAll, tabA, tabB)) {
            b.setPadding(dp(3f), 0, dp(3f), 0)
            b.setTextSize(11f)
            b.setMinHeight(dp(39f))
            b.setMinimumHeight(dp(39f))
            tabs.addView(b, LinearLayout.LayoutParams(0, dp(39f), 1f))
        }
        tabAll.setContentDescription("group-tab-all")
        tabA.setContentDescription("group-tab-A")
        tabB.setContentDescription("group-tab-B")
        listSurface.addView(tabs)
        sessionList = LinearLayout(this)
        sessionList.setOrientation(1)
        val listScroll: ScrollView = ScrollView(this)
        listScroll.setClipToPadding(false)
        listScroll.addView(sessionList)
        listSurface.addView(listScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        emptyText = text("尚无终端", 14, -0x6d637a)
        emptyText.setPadding(dp(8f), dp(28f), dp(8f), dp(20f))
        sessionList.addView(emptyText)
        groupSummary = text("", 11, -0x78698b)
        groupSummary.setPadding(dp(4f), dp(14f), dp(4f), dp(2f))
        groupSummary.setContentDescription("group-summary")
        groupSummary.setOnClickListener({ v: View? -> if (groupTab != "A") acknowledgeBatch() })
        listSurface.addView(groupSummary)
        val sp: LinearLayout.LayoutParams =
            LinearLayout.LayoutParams(
                if (dualPane) dp((if (config.screenWidthDp >= 840) 290 else 240).toFloat()) else -1,
                -1,
            )
        sp.setMargins(0, 0, if (dualPane) dp(16f) else 0, 0)
        body.addView(sessionPane, sp)
        detailPane = LinearLayout(this)
        detailPane.setOrientation(1)
        detailPane.setBackground(bg(-1, 12))
        detailPane.setClipToOutline(true)
        detailPane.setContentDescription("terminal-detail-pane")
        body.addView(detailPane, LinearLayout.LayoutParams(0, -1, 1f))
        val nav: LinearLayout = LinearLayout(this)
        nav.setGravity(Gravity.CENTER_VERTICAL)
        nav.setPadding(dp(5f), dp(3f), dp(5f), 0)
        if (!dualPane) nav.addView(iconButton("back", "back-to-terminals", { showSessionList() }))
        title = text("选择终端", 14, INK)
        title.setTypeface(null, Typeface.BOLD)
        title.setSingleLine(true)
        title.setEllipsize(TextUtils.TruncateAt.END)
        title.setContentDescription("session-title")
        nav.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val options: Button = iconButton("more", "terminal-options", {})
        options.setOnClickListener({ v: View? -> terminalMenu(v) })
        nav.addView(options)
        nav.addView(iconButton("expand", "terminal-fullscreen", { fullscreenTerminal() }))
        detailPane.addView(nav, LinearLayout.LayoutParams(-1, dp(48f)))
        subtitle = text("", 10, -0x6d627c)
        subtitle.setSingleLine(true)
        subtitle.setEllipsize(TextUtils.TruncateAt.END)
        subtitle.setPadding(dp(16f), 0, dp(12f), dp(10f))
        detailPane.addView(subtitle)
        val controls: LinearLayout = LinearLayout(this)
        groupButton = button("B 模式", { toggleGroup() })
        groupButton.setContentDescription("toggle-session-group")
        controls.addView(groupButton)
        renameButton = button("重命名", { renameSession() })
        renameButton.setContentDescription("rename-session")
        controls.addView(renameButton)
        controls.addView(button("中断", { action("interrupt", fields()) }))
        detailActions = horizontalStrip(controls)
        detailActions.setVisibility(View.GONE)
        detailPane.addView(detailActions, LinearLayout.LayoutParams(-1, 0))
        attention = text("", 11, -0x5e81be)
        attention.setContentDescription("confirm-reminder")
        attention.setPadding(dp(13f), dp(8f), dp(13f), dp(8f))
        attention.setBackground(bg(-0x40c1e, 8))
        attention.setOnClickListener({ v: View? -> acknowledge(selected) })
        attention.setVisibility(View.GONE)
        detailPane.addView(attention, LinearLayout.LayoutParams(-1, -2))
        outputFrame = FrameLayout(this)
        outputFrame.setBackgroundColor(DARK)
        detailPane.addView(outputFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        outputScroll = ScrollView(this)
        outputScroll.setFillViewport(true)
        output = TextView(this)
        output.setTextColor(-0x26202f)
        output.setTextSize(13f)
        output.setTypeface(Typeface.MONOSPACE)
        output.setTextIsSelectable(true)
        output.setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
        output.setContentDescription("session-output")
        outputScroll.addView(output, FrameLayout.LayoutParams(-1, -2))
        outputFrame.addView(outputScroll, FrameLayout.LayoutParams(-1, -1))
        terminal = WebView(this)
        terminal.setBackgroundColor(DARK)
        terminal.getSettings().setJavaScriptEnabled(true)
        terminal.getSettings().setMinimumFontSize(1)
        terminal.getSettings().setMinimumLogicalFontSize(1)
        terminal.getSettings().setAllowFileAccess(false)
        terminal.getSettings().setAllowContentAccess(false)
        terminal.addJavascriptInterface(TerminalBridge(), "CodeLink")
        terminal.setWebViewClient(
            object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    return true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    terminalReady = true
                    configureTerminalScroll()
                    if (currentKind == "terminal")
                        terminal.evaluateJavascript(
                            "appendTerminal(" + JSONObject.quote(fullText) + ",true)",
                            null,
                        )
                    else if (currentKind == "observer") renderWindowText()
                }
            }
        )
        terminal.loadUrl("file:///android_asset/terminal.html")
        terminal.setVisibility(View.GONE)
        terminal.setContentDescription("terminal-output-view")
        outputFrame.addView(terminal, FrameLayout.LayoutParams(-1, -1))
        scrollControls = LinearLayout(this)
        scrollControls.setGravity(Gravity.CENTER_VERTICAL)
        scrollControls.setPadding(dp(8f), 0, dp(6f), 0)
        scrollMode =
            button(
                "跟随电脑滚动",
                {
                    desktopScroll = !desktopScroll
                    clearScroll()
                    configureTerminalScroll()
                },
            )
        scrollMode.setTextSize(10f)
        scrollMode.setContentDescription("terminal-scroll-mode")
        scrollControls.addView(scrollMode, LinearLayout.LayoutParams(0, dp(38f), 1f))
        scrollLatest =
            button(
                "最新输出 ↓",
                { if (terminalReady) terminal.evaluateJavascript("scrollLatest()", null) },
            )
        scrollLatest.setTextSize(10f)
        scrollLatest.setContentDescription("terminal-scroll-latest")
        scrollControls.addView(scrollLatest, LinearLayout.LayoutParams(-2, dp(38f)))
        detailPane.addView(scrollControls, LinearLayout.LayoutParams(-1, -2))
        scrollControls.setVisibility(View.GONE)
        approvals = LinearLayout(this)
        approvals.setOrientation(1)
        requestScroll = ScrollView(this)
        requestScroll.setFillViewport(false)
        requestScroll.addView(approvals)
        detailPane.addView(requestScroll, LinearLayout.LayoutParams(-1, 0))
        requestCount = 0
        banner = text("", 10, GREEN)
        banner.setMaxLines(1)
        banner.setEllipsize(TextUtils.TruncateAt.END)
        banner.setPadding(dp(12f), dp(5f), dp(12f), dp(5f))
        banner.setContentDescription("activity-banner")
        detailPane.addView(banner)
        terminalKeys = LinearLayout(this)
        terminalKeys.setPadding(dp(8f), 0, 0, 0)
        val labels: Array<String?> =
            arrayOf<String?>("Esc", "Tab", "↑", "↓", "←", "→", "Ctrl+C", "Enter")
        val codes: Array<String> =
            arrayOf<String>(
                "\u001b",
                "\t",
                "\u001b[A",
                "\u001b[B",
                "\u001b[D",
                "\u001b[C",
                "\u0003",
                "\r",
            )
        for (i in labels.indices) {
            val value: String = codes[i]
            val key: Button =
                button(
                    labels[i],
                    {
                        if (controller && connected)
                            try {
                                action("input", fields().put("text", value).put("raw", true))
                            } catch (ignored: Exception) {}
                    },
                )
            key.setTextSize(11f)
            key.setPadding(dp(10f), 0, dp(10f), 0)
            terminalKeys.addView(key)
        }
        keyStrip = horizontalStrip(terminalKeys)
        keyStrip.setContentDescription("terminal-shortcuts")
        detailPane.addView(keyStrip, LinearLayout.LayoutParams(-1, dp(46f)))
        keyStrip.setVisibility(View.GONE)
        val composer: LinearLayout = LinearLayout(this)
        composer.setGravity(Gravity.CENTER_VERTICAL)
        composer.setPadding(dp(12f), dp(8f), dp(12f), dp(12f))
        input = EditText(this)
        input.setHint("发送到电脑终端…")
        input.setTextSize(14f)
        input.setTextColor(INK)
        input.setBackground(surfaceBackground(-0x5030a, 8, -0x1f192a))
        input.setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
        input.setMinHeight(dp(46f))
        input.setMinLines(1)
        input.setMaxLines(3)
        input.setInputType(
            InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        )
        input.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI)
        input.setContentDescription("command-input")
        input.setText(draft)
        input.setSelection(input.length())
        input.setEnabled(connected && controller)
        composer.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        val send: Button = iconButton("send", "send-command", { sendInput() })
        primaryButton(send)
        send.setCompoundDrawables(null, glyph("send", -1, 19), null, null)
        val sendSize: LinearLayout.LayoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f))
        sendSize.setMargins(dp(8f), 0, 0, 0)
        composer.addView(send, sendSize)
        detailPane.addView(composer, LinearLayout.LayoutParams(-1, -2))
        composerView = composer
        bottomNav = buildBottomNav()
        root.addView(bottomNav, LinearLayout.LayoutParams(-1, dp(66f)))
        auxiliaryPage = ScrollView(this)
        auxiliaryContent = LinearLayout(this)
        auxiliaryContent.setOrientation(1)
        auxiliaryContent.setPadding(dp(4f), dp(12f), dp(4f), dp(18f))
        auxiliaryPage.addView(auxiliaryContent)
        root.addView(
            auxiliaryPage,
            root.indexOfChild(body) + 1,
            LinearLayout.LayoutParams(-1, 0, 1f),
        )
        auxiliaryPage.setVisibility(View.GONE)
        buildHome()
        layoutRoot = root
        layoutListener = OnGlobalLayoutListener {
            if (isFinishing()) return@OnGlobalLayoutListener
            val tight: Boolean = !dualPane && detailOpen && root.getHeight() < dp(500f)
            appHeader.setVisibility(
                if (surface == "workspace" && detailOpen && !dualPane) View.GONE else View.VISIBLE
            )
            detailActions.setVisibility(View.GONE)
            banner.setVisibility(if (tight) View.GONE else View.VISIBLE)
            val height: Int =
                if (requestCount == 0) 0
                else
                    min(
                        dp((requestCount * 130).toFloat()),
                        min(
                            dp((if (dualPane) 230 else 155).toFloat()),
                            max(dp(64f), detailPane.getHeight() / 3),
                        ),
                    )
            if (requestScroll.getLayoutParams().height != height) {
                val lp: ViewGroup.LayoutParams = requestScroll.getLayoutParams()
                lp.height = height
                requestScroll.setLayoutParams(lp)
            }
        }
        root.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener)
        updatePanes()
        setContentView(surfaceRoot)
        root.requestFocus()
        building = false
        refreshSurface()
    }

    private fun horizontalStrip(child: View?): HorizontalScrollView {
        val scroll: HorizontalScrollView = HorizontalScrollView(this)
        scroll.setHorizontalScrollBarEnabled(false)
        scroll.addView(child)
        return scroll
    }

    private fun connectionMenu(anchor: View?) {
        val menu: PopupMenu = PopupMenu(this, anchor)
        menu
            .getMenu()
            .add("蓝牙连接")
            .setOnMenuItemClickListener(
                MenuItem.OnMenuItemClickListener { i: MenuItem? ->
                    bluetoothDialog()
                    true
                }
            )
        menu
            .getMenu()
            .add("重新连接")
            .setOnMenuItemClickListener(
                MenuItem.OnMenuItemClickListener { i: MenuItem? ->
                    runtime.start()
                    true
                }
            )
        menu
            .getMenu()
            .add("后台与通知")
            .setOnMenuItemClickListener(
                MenuItem.OnMenuItemClickListener { i: MenuItem? ->
                    backgroundSettings()
                    true
                }
            )
        menu
            .getMenu()
            .add("保持常亮")
            .setCheckable(true)
            .setChecked(keepAwake)
            .setOnMenuItemClickListener(
                MenuItem.OnMenuItemClickListener { i: MenuItem? ->
                    keepAwake = !keepAwake
                    presentation.edit().putBoolean("keepAwake", keepAwake).apply()
                    if (keepAwake)
                        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    true
                }
            )
        menu.show()
    }

    private fun terminalMenu(anchor: View?) {
        val menu: PopupMenu = PopupMenu(this, anchor)
        val active: Boolean = session(selected) != null
        menu
            .getMenu()
            .add("切换提醒分组")
            .setEnabled(active)
            .setOnMenuItemClickListener(
                MenuItem.OnMenuItemClickListener { i: MenuItem? ->
                    toggleGroup()
                    true
                }
            )
        menu
            .getMenu()
            .add("重命名")
            .setEnabled(active)
            .setOnMenuItemClickListener(
                MenuItem.OnMenuItemClickListener { i: MenuItem? ->
                    renameSession()
                    true
                }
            )
        menu
            .getMenu()
            .add("中断")
            .setEnabled(active && controller && connected)
            .setOnMenuItemClickListener(
                MenuItem.OnMenuItemClickListener { i: MenuItem? ->
                    action("interrupt", fields())
                    true
                }
            )
        menu.show()
    }

    private fun showSplash() {
        val overlay: FrameLayout = FrameLayout(this)
        overlay.setBackgroundColor(CREAM)
        val panel: LinearLayout = LinearLayout(this)
        panel.setOrientation(1)
        panel.setGravity(Gravity.CENTER)
        val animation: ImageView = ImageView(this)
        val imageSize: LinearLayout.LayoutParams =
            LinearLayout.LayoutParams(
                dp(min(360, getResources().getConfiguration().screenWidthDp - 32).toFloat()),
                dp(220f),
            )
        panel.addView(animation, imageSize)
        val label: TextView = text("Code Link", 30, INK)
        label.setGravity(Gravity.CENTER)
        panel.addView(label)
        val note: TextView = text("连接你的另一块屏幕", 14, GREEN)
        note.setGravity(Gravity.CENTER)
        note.setPadding(0, dp(14f), 0, 0)
        panel.addView(note)
        overlay.addView(panel, FrameLayout.LayoutParams(-1, -1))
        addContentView(overlay, ViewGroup.LayoutParams(-1, -1))
        try {
            val bytes: ByteArray
            getAssets().open("startup.gif").use { `in` ->
                ByteArrayOutputStream().use { out ->
                    val b: ByteArray = ByteArray(8192)
                    var n: Int
                    while ((`in`.read(b).also { n = it }) > 0) out.write(b, 0, n)
                    bytes = out.toByteArray()
                }
            }
            val d: Drawable? =
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
            animation.setImageDrawable(d)
            if (d is AnimatedImageDrawable) (d as AnimatedImageDrawable).start()
        } catch (ignored: Exception) {}
        handler.postDelayed(
            {
                val p: ViewGroup? = overlay.getParent() as ViewGroup?
                if (p != null) p.removeView(overlay)
            },
            2400,
        )
    }

    override fun status(text: String, online: Boolean) {
        runOnUiThread({
            if (!observing) return@runOnUiThread
            connected = online
            connectionStatus.setText(text)
            connectionStatus.setTextColor(if (online) GREEN else -0x5ca5cd)
            input.setEnabled(online && controller)
            if (online) banner.setText("已连接电脑，状态已同步")
            if (!online) {
                clearScroll()
                input.setEnabled(false)
                banner.setText("连接恢复后同步状态，电脑上的任务继续运行")
            }
            configureTerminalScroll()
            refreshSurface()
        })
    }

    override fun message(message: JSONObject) {
        runOnUiThread({
            if (!observing) return@runOnUiThread
            val type: String = message.optString("type")
            if (type == "state") applyState(message)
            else if (type == "notice") {
                noticeBannerId = message.optString("sessionId")
                noticeBannerKey = message.optString("noticeKey")
                noticeBannerText = UiMessages.server(message.optString("text"))
                banner.setText(noticeBannerText)
            } else if (type == "result") {
                if (scrollResult(message)) return@runOnUiThread
                val result: JSONObject? = message.optJSONObject("result")
                if (result != null && !result.optBoolean("ok")) {
                    banner.setText(UiMessages.server(result.optString("error")))
                    toast(result.optString("error"))
                } else if (result != null && result.optBoolean("queued"))
                    banner.setText("任务已排队，当前回合结束后开始")
                else banner.setText("操作已确认")
            }
        })
    }

    private fun applyState(state: JSONObject) {
        lastState = state
        val sessions: JSONArray? = state.optJSONArray("sessions")
        if (sessions == null) return
        val previous: String = selected
        val next: String = state.optString("selected")
        if (previous != next) saveDraft()
        selected = next
        var active: JSONObject? = null
        for (i in 0..<sessions.length()) {
            val item: JSONObject? = sessions.optJSONObject(i)
            if (item != null && item.optString("id") == selected) active = item
        }
        if (selected != previous) {
            input.setText(drafts.getString(selected, ""))
            input.setSelection(input.length())
            if (active != null) {
                detailOpen = true
                groupTab = groupOf(active)
                presentation.edit().putString("tab", groupTab).apply()
            }
        }
        if (active == null) {
            detailOpen = false
            if (terminalFullscreen != null) terminalFullscreen?.dismiss()
        }
        updatePanes()
        consumeNotificationTarget()
        renderSessions()
        val reset: Boolean = state.optBoolean("reset") || previous != selected
        val chunk: String = state.optString("output")
        if (reset) fullText = chunk else fullText += chunk
        if (fullText.length > 120000) fullText = fullText.substring(fullText.length - 100000)
        currentKind = if (active == null) "" else active.optString("kind")
        val isTerminal: Boolean = currentKind == "terminal"
        keyStrip.setVisibility(
            if (
                (terminalFullscreen == null || fullscreenInput) &&
                    (isTerminal || currentKind == "observer")
            )
                View.VISIBLE
            else View.GONE
        )
        terminal.setVisibility(
            if (isTerminal || currentKind == "observer") View.VISIBLE else View.GONE
        )
        outputScroll.setVisibility(
            if (isTerminal || currentKind == "observer") View.GONE else View.VISIBLE
        )
        if (selected != previous) clearScroll()
        controller = active != null && link.deviceId == active.optString("controller")
        configureTerminalScroll()
        if (currentKind == "observer") {
            if (terminalReady) renderWindowText()
        } else if (isTerminal) {
            if (terminalReady && (!chunk.isEmpty() || reset))
                terminal.evaluateJavascript(
                    "appendTerminal(" + JSONObject.quote(chunk) + "," + reset + ")",
                    null,
                )
        } else {
            val follow: Boolean =
                reset ||
                    outputScroll.getChildAt(0).getHeight() -
                        outputScroll.getHeight() -
                        outputScroll.getScrollY() < dp(80f)
            if (reset) output.setText(strip(chunk))
            else if (!chunk.isEmpty()) output.append(strip(chunk))
            if (output.length() > 120000)
                output.setText(
                    output.getText().subSequence(output.length() - 100000, output.length())
                )
            if (follow) outputScroll.post({ outputScroll.fullScroll(View.FOCUS_DOWN) })
        }
        if (active == null) {
            title.setText("选择电脑映射的命令行")
            subtitle.setText("在电脑上选择窗口，点击映射到移动端")
            controller = false
        } else {
            title.setText(displayName(active))
            controller = link.deviceId == active.optString("controller")
            subtitle.setText(
                label(active.optString("status")) +
                    (if (currentKind == "observer") " · 窗口识别" else "") +
                    "  ·  " +
                    (if (controller) "可操作" else "未分配输入") +
                    (if (currentKind == "observer") "" else "  ·  " + active.optString("cwd"))
            )
        }
        input.setEnabled(connected && controller)
        input.setHint(if (controller) "输入下一项任务或终端命令" else "请在电脑映射此命令行")
        var requests: JSONArray? =
            if (active == null) JSONArray() else active.optJSONArray("approvals")
        if (requests == null) requests = JSONArray()
        val reqSignature: String = requests.toString() + selected
        if (reqSignature != approvalsSignature) {
            approvalsSignature = reqSignature
            approvals.removeAllViews()
            requestCount = requests.length()
            requestScroll.requestLayout()
            for (i in 0..<requests.length()) {
                val request: JSONObject? = requests.optJSONObject(i)
                if (request != null) {
                    addRequest(request)
                }
            }
        }
    }

    private fun session(id: String?): JSONObject? {
        return SessionCatalog.session(lastState, id)
    }

    private fun reminderId(s: JSONObject): String {
        return SessionCatalog.reminderId(s)
    }

    private fun reminderSession(key: String?): JSONObject? {
        val all: JSONArray = visibleSessions()
        for (i in 0..<all.length()) {
            val s: JSONObject? = all.optJSONObject(i)
            if (s != null && reminderId(s) == key) return s
        }
        return null
    }

    private fun prefKey(s: JSONObject): String {
        return runtime.prefKey(s)
    }

    private fun groupOf(s: JSONObject): String {
        return runtime.groupOf(s)
    }

    private fun displayName(s: JSONObject): String {
        return runtime.displayName(s)
    }

    private fun chooseGroup(group: String) {
        groupTab = group
        presentation.edit().putString("tab", group).apply()
        renderSessions()
    }

    private fun toggleGroup() {
        val s: JSONObject? = session(selected)
        if (s == null) return
        val group: String = if (groupOf(s) == "B") "A" else "B"
        presentation.edit().putString("group:" + prefKey(s), group).putString("tab", group).apply()
        groupTab = group
        runtime.presentationChanged()
        renderSessions()
    }

    private fun renameSession() {
        val s: JSONObject? = session(selected)
        if (s == null) return
        val key: String = "name:" + prefKey(s)
        val name: EditText = EditText(this)
        name.setSingleLine(true)
        name.setText(displayName(s))
        name.setSelectAllOnFocus(true)
        name.setContentDescription("session-name-input")
        name.setFilters(arrayOf<InputFilter>(LengthFilter(40)))
        val dialog: AlertDialog =
            AlertDialog.Builder(this)
                .setTitle("重命名命令行")
                .setView(name)
                .setPositiveButton("保存", null)
                .setNegativeButton("取消", null)
                .setNeutralButton(
                    "恢复窗口名称",
                    DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                        presentation.edit().remove(key).apply()
                        renderSessions()
                    },
                )
                .create()
        dialog.setOnShowListener({ d: DialogInterface? ->
            dialog
                .getButton(-1)
                .setOnClickListener({ v: View? ->
                    val value: String = name.getText().toString().trim { it <= ' ' }
                    if (value.isEmpty()) {
                        name.setError("请输入名称")
                        return@setOnClickListener
                    }
                    presentation.edit().putString(key, value).apply()
                    renderSessions()
                    dialog.dismiss()
                })
        })
        dialog.show()
    }

    private fun reminderLabel(kind: String): String {
        return LinkNotifications.label(kind)
    }

    private fun acknowledge(id: String) {
        runtime.acknowledge(id)
        renderSessions()
    }

    private fun acknowledgeBatch() {
        runtime.acknowledgeBatch()
        renderSessions()
    }

    private fun visibleSessions(): JSONArray {
        return SessionCatalog.visible(lastState)
    }

    private fun consumeNotificationTarget() {
        if (notificationTarget.isEmpty()) return
        val target: String? = notificationTarget
        if (target == "@B") {
            notificationTarget = ""
            chooseGroup("B")
            showSessionList()
        } else {
            val item: JSONObject? = reminderSession(target)
            if (item != null) {
                notificationTarget = ""
                openSession(item)
            }
        }
    }

    private fun openSession(s: JSONObject) {
        surface = "workspace"
        updateSurface()
        if (s.has("catalogKey")) {
            acknowledge(reminderId(s))
            try {
                action("openCommand", JSONObject().put("key", s.optString("catalogKey")))
            } catch (e: Exception) {
                toast(e.message)
            }
        } else watch(s.optString("id"))
    }

    private fun sessionCard(item: JSONObject): View {
        val id: String = item.optString("id")
        val status: String = item.optString("status")
        val notice: Notice? = reminders.unread(reminderId(item))
        val pending: Boolean = status == "approval" || status == "input"
        val card: LinearLayout = LinearLayout(this)
        card.setGravity(Gravity.TOP)
        card.setPadding(dp(12f), dp(14f), dp(10f), dp(14f))
        card.setContentDescription("session-card-" + id)
        card.setClickable(true)
        card.setFocusable(true)
        card.setOnClickListener({ v: View? -> openSession(item) })
        val border: Int =
            if (notice != null) -0x375b93 else if (id == selected) -0x322642 else -0xf0d17
        card.setBackground(surfaceBackground(if (id == selected) -0xe0a17 else -1, 9, border))
        val icon: TextView = text("", 13, GREEN)
        icon.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
        icon.setCompoundDrawables(
            null,
            glyph(
                if (pending) "shield" else if (status == "completed") "check" else "terminal",
                if (pending) -0x5b83c7 else GREEN,
                18,
            ),
            null,
            null,
        )
        icon.setBackground(bg(if (pending) -0x71125 else -0x120f19, 8))
        card.addView(icon, LinearLayout.LayoutParams(dp(34f), dp(34f)))
        val words: LinearLayout = LinearLayout(this)
        words.setOrientation(1)
        words.setPadding(dp(11f), 0, dp(8f), 0)
        val name: TextView = text(displayName(item), 13, INK)
        name.setTypeface(null, Typeface.BOLD)
        name.setMaxLines(1)
        name.setEllipsize(TextUtils.TruncateAt.END)
        words.addView(name)
        val path: TextView =
            text(item.optString("cwd", item.optString("executable", "")), 10, -0x857b93)
        path.setSingleLine(true)
        path.setEllipsize(TextUtils.TruncateAt.END)
        path.setPadding(0, dp(6f), 0, 0)
        words.addView(path)
        val state: TextView =
            text(
                (if (notice != null) "● " else "• ") + label(status),
                11,
                if (pending) -0x5b83c7 else -0x8e7ba2,
            )
        state.setPadding(0, dp(8f), 0, 0)
        words.addView(state)
        card.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        val group: TextView = text(groupOf(item), 9, -0x8b7c9c)
        group.setPadding(dp(4f), dp(2f), dp(4f), dp(2f))
        group.setBackground(surfaceBackground(-1, 3, -0x231c2f))
        card.addView(group)
        val lp: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, dp(4f), 0, dp(2f))
        card.setLayoutParams(lp)
        return card
    }

    private fun renderSessions() {
        if (!::sessionList.isInitialized) return
        val all: JSONArray = visibleSessions()
        val shown: kotlin.collections.MutableList<JSONObject> = ArrayList<JSONObject>()
        var a = 0
        var b = 0
        var redA = false
        val redB: Boolean = reminders.batchUnread()
        for (i in 0 until all.length()) {
            val s: JSONObject? = all.optJSONObject(i)
            if (s == null) continue
            val isA: Boolean = groupOf(s) == "A"
            if (isA) {
                a++
                redA = redA or (reminders.unread(reminderId(s)) != null)
            } else {
                b++
            }
            if (groupTab == "all" || groupOf(s) == groupTab) shown.add(s)
        }
        tabAll.setBackground(bg(if (groupTab == "all") -1 else -0xf0c17, 6))
        tabA.setText((if (redA) "● " else "") + "A · 逐个 (" + a + ")")
        tabB.setText((if (redB) "● " else "") + "B · 汇总 (" + b + ")")
        tabA.setTextColor(if (redA) -0x4fd1c8 else INK)
        tabB.setTextColor(if (redB) -0x4fd1c8 else INK)
        tabA.setBackground(bg(if (groupTab == "A") -1 else -0xd0b13, 6))
        tabB.setBackground(bg(if (groupTab == "B") -1 else -0xd0b13, 6))
        groupSummary.setText(
            if (groupTab == "A") "每个任务完成后单独提醒"
            else if (reminders.batchUnread()) "● 本轮全部完成 · 点击确认"
            else if (reminders.batchTotal() > 0)
                "本轮完成 " + reminders.batchDone() + " / " + reminders.batchTotal()
            else "本轮尚无运行任务"
        )
        groupSummary.setTextColor(
            if (reminders.batchUnread() && groupTab == "B") -0x4fd1c8 else -0x938490
        )
        val signature: StringBuilder = StringBuilder(groupTab).append(selected)
        for (s in shown) {
            val n: Notice? = reminders.unread(reminderId(s))
            signature
                .append(s.optString("id"))
                .append(displayName(s))
                .append(s.optString("status"))
                .append(if (n == null) "" else n.key)
        }
        if (signature.toString() != sessionSignature) {
            sessionSignature = signature.toString()
            sessionList.removeAllViews()
            if (shown.isEmpty()) {
                emptyText.setText(
                    if (all.length() == 0) "连接后，这里会出现\n电脑映射给你的命令行。"
                    else "本组暂无命令行\n选中命令行后可切换 A / B 模式"
                )
                sessionList.addView(emptyText)
            }
            for (item in shown) {
                sessionList.addView(sessionCard(item))
            }
        }

        val active: JSONObject? = session(selected)
        groupButton.setEnabled(active != null)
        renameButton.setEnabled(active != null)
        if (active != null) {
            title.setText(displayName(active))
            groupButton.setText(groupOf(active) + " 模式 ⇄")
        }
        val note: Notice? = if (active == null) null else reminders.unread(reminderId(active))
        attention.setVisibility(if (note == null) View.GONE else View.VISIBLE)
        if (note != null) attention.setText("● " + reminderLabel(note.kind) + "  ·  点击确认提醒")
        if (!noticeBannerKey.isEmpty()) {
            val latest: Notice? = reminders.unread(noticeBannerId)
            val key: String? =
                if (noticeBannerId == "@B") reminders.batchNoticeKey()
                else if (latest == null) "" else latest.key
            if (noticeBannerKey != key) {
                if (banner.getText().toString() == noticeBannerText)
                    banner.setText(if (connected) "已连接电脑，状态已同步" else "连接恢复后同步状态，电脑上的任务继续运行")
                noticeBannerId = ""
                noticeBannerKey = ""
                noticeBannerText = ""
            }
        }
        refreshSurface()
    }

    private fun strip(s: String): String {
        return s.replace(
                "\\x1B(?:\\[[0-?]*[ -/]*[@-~]|\\][^\\x07]*(?:\\x07|\\x1B\\\\))".toRegex(),
                "",
            )
            .replace("\r", "")
    }

    private fun label(s: String): String {
        when (s) {
            "running" -> return "运行中"
            "approval" -> return "等待授权"
            "input" -> return "等待输入"
            "completed" -> return "本轮完成"
            "failed" -> return "运行失败"
            "interrupted" -> return "已中断"
            "exited" -> return "进程已退出"
            "unmapped" -> return "点击查看并连接"
            "unknown" -> return "任务状态待识别"
            "disconnected" -> return "状态待同步"
            else -> return "就绪"
        }
    }

    private fun fields(): JSONObject {
        try {
            return JSONObject().put("sessionId", selected)
        } catch (e: Exception) {
            return JSONObject()
        }
    }

    private fun action(action: String, fields: JSONObject?) {
        if (!connected) {
            toast("当前未连接电脑")
            return
        }
        io.execute({
            try {
                link.action(action, fields)
            } catch (e: Exception) {
                runOnUiThread({ toast(e.message) })
            }
        })
    }

    private fun watch(id: String) {
        surface = "workspace"
        updateSurface()
        if (id == selected) {
            detailOpen = true
            updatePanes()
        }
        acknowledge(id)
        io.execute({
            try {
                link.send(JSONObject().put("type", "watch").put("sessionId", id))
            } catch (e: Exception) {
                runOnUiThread({ toast(e.message) })
            }
        })
    }

    private fun sendInput() {
        val value: String = input.getText().toString()
        if (value.isEmpty() || !controller || !connected) return
        try {
            action("input", fields().put("text", value))
            input.setText("")
            drafts.remove(selected)
        } catch (e: Exception) {
            toast(e.message)
        }
    }

    private fun renderWindowText() {
        terminal.evaluateJavascript(
            "showWindowText(" +
                JSONObject.quote(fullText) +
                "," +
                JSONObject.quote(lastState?.optString("viewport", fullText) ?: fullText) +
                ")",
            null,
        )
    }

    private fun configureTerminalScroll() {
        if (!::scrollControls.isInitialized) return
        val observer: Boolean = currentKind == "observer"
        scrollControls.setVisibility(
            if (observer || currentKind == "terminal") View.VISIBLE else View.GONE
        )
        scrollMode.setVisibility(if (observer) View.VISIBLE else View.GONE)
        scrollMode.setEnabled(controller && connected)
        val sync: Boolean = observer && desktopScroll && controller && connected
        scrollMode.setText(if (sync) "滑动：同步电脑" else "滑动：本地查看")
        if (terminalReady)
            terminal.evaluateJavascript(
                "configureTerminal(" +
                    JSONObject.quote(selected) +
                    "," +
                    observer +
                    "," +
                    sync +
                    ")",
                null,
            )
    }

    private fun clearScroll() {
        scrollEpoch++
        scrollSession = ""
        scrollRequest = ""
        pendingScrollLines = 0
        pendingScrollLatest = false
        handler.removeCallbacks(flushScroll)
    }

    private val flushScroll: Runnable = Runnable { flushDesktopScroll() }

    private fun requestScroll(sessionId: String, lines: Int, latest: Boolean) {
        if (
            !observing ||
                !connected ||
                !controller ||
                !desktopScroll ||
                (currentKind != "observer") ||
                (selected != sessionId)
        )
            return
        scrollSession = sessionId
        pendingScrollLines = max(-72, min(72, pendingScrollLines + max(-36, min(36, lines))))
        if (latest) {
            pendingScrollLatest = true
            pendingScrollLines = 0
        }
        handler.removeCallbacks(flushScroll)
        handler.postDelayed(flushScroll, 100)
    }

    private fun flushDesktopScroll() {
        if (
            !scrollRequest.isEmpty() ||
                scrollSession.isEmpty() ||
                (!pendingScrollLatest && pendingScrollLines == 0)
        )
            return
        if (
            !observing || !connected || !controller || !desktopScroll || (selected != scrollSession)
        ) {
            clearScroll()
            return
        }
        val id: String = UUID.randomUUID().toString()
        val sessionId: String = scrollSession
        val epoch: Long = scrollEpoch
        val lines: Int = max(-36, min(36, pendingScrollLines))
        val latest: Boolean = pendingScrollLatest
        pendingScrollLines -= lines
        pendingScrollLatest = false
        scrollRequest = id
        io.execute({
            try {
                if (epoch == scrollEpoch)
                    link.send(
                        JSONObject()
                            .put("type", "action")
                            .put("id", id)
                            .put("action", "scroll")
                            .put("sessionId", sessionId)
                            .put("lines", lines)
                            .put("latest", latest)
                    )
            } catch (error: Exception) {
                handler.post({
                    if (scrollRequest == id) {
                        clearScroll()
                        banner.setText(error.message)
                    }
                })
            }
        })
        handler.postDelayed(
            {
                if (scrollRequest == id) {
                    clearScroll()
                    banner.setText("电脑滚动未及时响应，请重试或切换本地查看。")
                }
            },
            16000,
        )
    }

    private fun scrollResult(message: JSONObject): Boolean {
        if (message.optString("id") != scrollRequest || scrollRequest.isEmpty()) return false
        scrollRequest = ""
        val result: JSONObject? = message.optJSONObject("result")
        if (result == null || !result.optBoolean("ok")) {
            clearScroll()
            banner.setText(
                if (result == null) "电脑滚动未及时响应，请重试或切换本地查看。"
                else UiMessages.server(result.optString("error"))
            )
        } else {
            banner.setText("已滚动电脑窗口 · 下滑查看前文，上滑查看后文")
            handler.post(flushScroll)
        }
        return true
    }

    private fun requestPointer(sessionId: String?, row: Int, column: Int, expectedLine: String?) {
        if (
            !observing ||
                !connected ||
                !controller ||
                !desktopScroll ||
                (currentKind != "observer") ||
                (selected != sessionId)
        )
            return
        if (!scrollRequest.isEmpty() || pendingScrollLines != 0 || pendingScrollLatest) {
            banner.setText("请等滚动停止后再点击终端内容。")
            return
        }
        val epoch: Long = scrollEpoch
        io.execute({
            try {
                if (epoch == scrollEpoch)
                    link.action(
                        "pointer",
                        JSONObject()
                            .put("sessionId", sessionId)
                            .put("row", row)
                            .put("column", column)
                            .put("expectedLine", expectedLine),
                    )
            } catch (error: Exception) {
                handler.post({ banner.setText(error.message) })
            }
        })
    }

    inner class TerminalBridge {
        @JavascriptInterface
        fun keys(value: String?) {
            if (controller && connected)
                try {
                    action("input", fields().put("text", value).put("raw", true))
                } catch (ignored: Exception) {}
        }

        @JavascriptInterface
        fun scroll(sessionId: String, lines: Int, latest: Boolean) {
            handler.post({ requestScroll(sessionId, lines, latest) })
        }

        @JavascriptInterface
        fun pointer(sessionId: String?, row: Int, column: Int, expectedLine: String?) {
            handler.post({ requestPointer(sessionId, row, column, expectedLine) })
        }
    }

    private fun addRequest(request: JSONObject) {
        try {
            request.put("_sessionId", selected)
        } catch (ignored: Exception) {}
        val card: LinearLayout = LinearLayout(this)
        card.setOrientation(1)
        card.setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        card.setBackground(surfaceBackground(-0x40a18, 10, -0x111e3b))
        val heading: TextView = text(UiMessages.server(request.optString("summary")), 13, -0x6588c0)
        heading.setMaxLines(1)
        heading.setEllipsize(TextUtils.TruncateAt.END)
        card.addView(heading)
        val params: JSONObject? = request.optJSONObject("parameters")
        val details: String =
            if (params == null) ""
            else params.optString("command", params.optString("reason", params.toString()))
        val detail: TextView = text(details, 11, -0x727e98)
        detail.setMaxLines(2)
        detail.setPadding(0, dp(5f), 0, dp(5f))
        card.addView(detail)
        val row: LinearLayout = LinearLayout(this)
        card.addView(row)
        val resolve: Button = button("查看并处理 →", { showRequest(request) })
        primaryButton(resolve)
        resolve.setTextSize(12f)
        row.addView(resolve)
        val lp: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(dp(12f), dp(8f), dp(12f), dp(8f))
        approvals.addView(card, lp)
    }

    private fun showRequest(request: JSONObject) {
        if (!controller) {
            toast("请先在电脑映射此命令行")
            return
        }
        val method: String = request.optString("method")
        val params: JSONObject? = request.optJSONObject("parameters")
        if (method.contains("requestUserInput")) {
            answerQuestions(request)
            return
        }
        if (method.contains("elicitation")) {
            answerForm(request)
            return
        }
        val content: LinearLayout = LinearLayout(this)
        content.setOrientation(1)
        content.setPadding(dp(18f), dp(5f), dp(18f), dp(8f))
        val detail: TextView = text(if (params == null) "" else pretty(params), 14, INK)
        detail.setTextIsSelectable(true)
        content.addView(detail)
        val scroll: ScrollView = ScrollView(this)
        scroll.addView(content)
        val builder: AlertDialog.Builder =
            AlertDialog.Builder(this)
                .setTitle(UiMessages.server(request.optString("summary")))
                .setView(scroll)
        val decisions: JSONArray? =
            if (params == null) null else params.optJSONArray("availableDecisions")
        if (offers(decisions, "accept"))
            builder.setPositiveButton(
                "允许一次",
                DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                    approve(request, "accept", null)
                },
            )
        if (offers(decisions, "decline"))
            builder.setNegativeButton(
                "拒绝",
                DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                    approve(request, "decline", null)
                },
            )
        if (!method.contains("permissions") && offers(decisions, "cancel"))
            builder.setNeutralButton(
                "取消任务",
                DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                    approve(request, "cancel", null)
                },
            )
        builder.show()
    }

    private fun offers(choices: JSONArray?, decision: String): Boolean {
        if (choices == null) return true
        for (i in 0..<choices.length()) if (decision == choices.optString(i)) return true
        return false
    }

    private fun pretty(o: JSONObject): String {
        try {
            return o.toString(2)
        } catch (e: Exception) {
            return o.toString()
        }
    }

    private fun approve(r: JSONObject, decision: String?, response: JSONObject?) {
        if (!connected || !controller) {
            toast("连接尚未就绪")
            return
        }
        try {
            val msg: JSONObject =
                JSONObject()
                    .put("sessionId", r.optString("_sessionId", selected))
                    .put("requestId", r.optString("id"))
                    .put("decision", decision)
            if (response != null) msg.put("response", response)
            action("approve", msg)
        } catch (e: Exception) {
            toast(e.message)
        }
    }

    private fun answerQuestions(request: JSONObject) {
        val questions: JSONArray? = request.optJSONObject("parameters")?.optJSONArray("questions")
        if (questions == null) return
        val panel: LinearLayout = LinearLayout(this)
        panel.setOrientation(1)
        panel.setPadding(dp(20f), 0, dp(20f), 0)
        val answers: kotlin.collections.MutableMap<String, EditText> =
            LinkedHashMap<String, EditText>()
        for (i in 0..<questions.length()) {
            val q: JSONObject? = questions.optJSONObject(i)
            if (q == null) continue
            panel.addView(text(q.optString("question"), 16, INK))
            val field: EditText = EditText(this)
            field.setTextSize(15f)
            if (q.optBoolean("isSecret")) field.setInputType(129)
            panel.addView(field)
            answers.put(q.optString("id"), field)
            val options: JSONArray? = q.optJSONArray("options")
            if (options != null)
                for (j in 0..<options.length()) {
                    val option: JSONObject? = options.optJSONObject(j)
                    if (option != null)
                        panel.addView(
                            button(
                                option.optString("label"),
                                { field.setText(option.optString("label")) },
                            )
                        )
                }
        }
        val scroll: ScrollView = ScrollView(this)
        scroll.addView(panel)
        val dialog: AlertDialog =
            AlertDialog.Builder(this)
                .setTitle("需要你的回答")
                .setView(scroll)
                .setPositiveButton("提交", null)
                .setNegativeButton("稍后", null)
                .create()
        dialog.setOnShowListener({ d: DialogInterface? ->
            dialog
                .getButton(-1)
                .setOnClickListener({ v: View? ->
                    try {
                        val values: JSONObject = JSONObject()
                        for (a in answers.entries) values.put(
                            a.key,
                            JSONObject()
                                .put("answers", JSONArray().put(a.value.getText().toString())),
                        )
                        approve(request, "", JSONObject().put("answers", values))
                        dialog.dismiss()
                    } catch (e: Exception) {
                        toast(e.message)
                    }
                })
        })
        dialog.show()
    }

    private fun answerForm(request: JSONObject) {
        val params: JSONObject? = request.optJSONObject("parameters")
        if (params != null)
            FormDialog.show(
                this,
                params,
                Submit { response: JSONObject -> approve(request, "", response) },
            )
    }

    private var scanSelection = "Auto"

    private fun connectionDetails() {
        val lines = arrayListOf(link.policyLabel(), connectionStatus.text.toString())
        lines.addAll(link.attempts)
        if (connected && link.mode == "Remote") {
            val path = link.remoteStatus().optString("path")
            lines.add(if (path == "direct") "远程直连" else if (path == "relay") "远程中继" else "远程连接")
        }
        AlertDialog.Builder(this).setTitle("连接详情").setMessage(lines.joinToString("\n"))
            .setPositiveButton("完成", null).show()
    }

    private fun connectionOrder() {
        val order = link.policy.order.toMutableList()
        val disabled = link.policy.disabled.toMutableSet()
        val panel = LinearLayout(this).apply { orientation = 1; setPadding(dp(18f), dp(8f), dp(18f), dp(8f)) }
        fun render() {
            panel.removeAllViews()
            panel.addView(text("调整自动尝试顺序；取消勾选可跳过该通道。", 12, GREEN))
            for (index in order.indices) {
                val transport = order[index]
                val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                val enabled = CheckBox(this).apply {
                    text = link.transportLabel(transport)
                    isChecked = transport !in disabled
                    contentDescription = "auto-enabled-" + transport
                    setOnCheckedChangeListener { _, checked -> if (checked) disabled.remove(transport) else disabled.add(transport) }
                }
                row.addView(enabled, LinearLayout.LayoutParams(0, dp(48f), 1f))
                val up = button("上移", {
                    if (index > 0) { java.util.Collections.swap(order, index, index - 1); render() }
                }).apply { isEnabled = index > 0; contentDescription = "auto-up-" + transport }
                val down = button("下移", {
                    if (index < order.lastIndex) { java.util.Collections.swap(order, index, index + 1); render() }
                }).apply { isEnabled = index < order.lastIndex; contentDescription = "auto-down-" + transport }
                row.addView(up); row.addView(down); panel.addView(row)
            }
        }
        render()
        val dialog = AlertDialog.Builder(this).setTitle("自动连接顺序").setView(scrollable(panel))
            .setNegativeButton("取消", null).setPositiveButton("保存", null).create()
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener {
                if (disabled.size == ConnectionPolicy.DEFAULT_ORDER.size) { toast("请至少保留一种自动连接方式"); return@setOnClickListener }
                link.policy.order = order.toList()
                link.policy.disabled = disabled.toSet()
                link.savePolicy()
                surfaceSignature = ""; refreshSurface()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun connectionDialog(initialMode: String = link.policy.selection) {
        if (connectionSetup != null) connectionSetup?.dismiss()
        val panel: LinearLayout = LinearLayout(this)
        panel.setOrientation(1)
        panel.setPadding(dp(24f), dp(4f), dp(24f), dp(16f))
        val subtitle: TextView = text("选择一种连接方式", 12, -0x978ca1)
        subtitle.setPadding(0, 0, 0, dp(16f))
        panel.addView(subtitle)
        val mode: IntArray =
            kotlin.intArrayOf(
                if (initialMode == "Bluetooth") 1
                else if (initialMode == "Wi-Fi") 2 else if (initialMode == "Remote") 3 else if (initialMode == "Auto") 4 else 0
            )
        val tabs: LinearLayout = LinearLayout(this)
        tabs.setContentDescription("connection-transport")
        tabs.setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
        tabs.setBackground(bg(-0x120f1b, 9))
        val choices: Array<Button?> = arrayOfNulls<Button>(5)
        val positions: IntArray = kotlin.intArrayOf(4, 3, 0, 2, 1)
        val names: Array<String?> = arrayOf<String?>("自动", "远程", "USB", "局域网", "蓝牙")
        val hint: TextView = text("", 13, -0xac9dba)
        hint.setContentDescription("connection-mode-hint")
        hint.setPadding(dp(15f), dp(14f), dp(15f), dp(14f))
        hint.setBackground(surfaceBackground(-0xf0b17, 10, -0x1f182b))
        val scan: Button =
            button(
                "扫描电脑配对码",
                {
                    bluetoothScan = mode[0] == 1
                    scanSelection = when (mode[0]) { 4 -> "Auto"; 3 -> "Remote"; 2 -> "Wi-Fi"; 1 -> "Bluetooth"; else -> "USB" }
                    scanConnection()
                },
            )
        scan.setContentDescription("connection-scan")
        scan.setCompoundDrawables(null, glyph("scan", GREEN, 36), null, null)
        scan.setCompoundDrawablePadding(dp(8f))
        scan.setGravity(Gravity.CENTER)
        scan.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        scan.setBackground(surfaceBackground(-0xf0b17, 12, -0x322742))
        val pairedBluetooth: Button =
            button(
                "选择已配对电脑",
                {
                    if (link.pin.isEmpty()) {
                        toast("请先扫描或粘贴电脑的配对信息。")
                        return@button
                    }
                    if (connectionSetup != null) connectionSetup?.dismiss()
                    bluetoothDialog()
                },
            )
        pairedBluetooth.setContentDescription("connection-bluetooth-devices")
        val updateMode: Runnable = Runnable {
            val position: Int = mode[0]
            hint.setText(
                if (position == 4) "按自动连接顺序尝试可用通道，连接成功后保持当前通道。"
                else if (position == 3) "扫描远程配对码，或粘贴电脑发来的邀请链接。"
                else if (position == 1) "选择已配对的蓝牙电脑；首次连接需导入电脑配对信息。"
                else if (position == 0) "用数据线连接电脑并允许 USB 调试，导入配对信息后连接。"
                else "手机与电脑连接同一网络，扫描配对码或粘贴邀请链接。"
            )
            for (i in choices.indices) {
                val choice = choices[i] ?: continue
                val selected: Boolean = positions[i] == position
                choice.setSelected(selected)
                choice.setBackground(bg(if (selected) -1 else -0x120f1b, 6))
                choice.setTextColor(if (selected) INK else -0x978ca1)
            }
            scan.setText(if (position == 3) "扫描远程配对码" else "扫描电脑配对码")
            pairedBluetooth.setVisibility(if (position == 1) View.VISIBLE else View.GONE)
        }
        for (i in choices.indices) {
            val value: Int = positions[i]
            val tab: Button =
                button(
                    names[i],
                    {
                        mode[0] = value
                        updateMode.run()
                    },
                )
            tab.setTextSize(12f)
            tab.setPadding(0, 0, 0, 0)
            tab.setContentDescription("connection-mode-" + value)
            tabs.addView(tab, LinearLayout.LayoutParams(0, dp(43f), 1f))
            choices[i] = tab
        }
        panel.addView(tabs)
        val hp: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-1, -2)
        hp.setMargins(0, dp(12f), 0, dp(12f))
        panel.addView(hint, hp)
        panel.addView(button("自动连接顺序", { connectionOrder() }))
        panel.addView(scan, LinearLayout.LayoutParams(-1, dp(110f)))
        panel.addView(pairedBluetooth, LinearLayout.LayoutParams(-1, dp(44f)))
        updateMode.run()
        val linkLabel: TextView = text("邀请链接", 12, -0x978ca1)
        linkLabel.setPadding(0, dp(18f), 0, dp(8f))
        panel.addView(linkLabel)
        val invite: EditText = EditText(this)
        invite.setHint("codelink:...")
        invite.setContentDescription("connection-invitation")
        invite.setTextSize(12f)
        invite.setTextColor(INK)
        invite.setMinLines(2)
        invite.setMaxLines(3)
        invite.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        invite.setBackground(surfaceBackground(-1, 8, -0x211a2d))
        panel.addView(invite)
        val paste: Button =
            button(
                "粘贴邀请链接",
                {
                    val clipboard: ClipboardManager =
                        getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = clipboard.primaryClip
                    if (clip != null && clip.itemCount > 0) {
                        val value: kotlin.CharSequence? = clip.getItemAt(0).coerceToText(this)
                        invite.setText(value)
                        invite.setSelection(invite.length())
                    } else invite.setError("剪贴板为空")
                },
            )
        paste.setContentDescription("connection-paste-invitation")
        panel.addView(paste)
        val dialog: AlertDialog =
            AlertDialog.Builder(this)
                .setTitle("连接新电脑")
                .setView(scrollable(panel))
                .setPositiveButton("连接", null)
                .setNegativeButton("取消", null)
                .setNeutralButton(
                    "断开连接",
                    DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                        runtime.disconnect()
                        status("未连接", false)
                    },
                )
                .create()
        connectionSetup = dialog
        dialog.setOnDismissListener(
            DialogInterface.OnDismissListener { d: DialogInterface? ->
                if (connectionSetup === dialog) connectionSetup = null
            }
        )
        dialog.setOnShowListener({ d: DialogInterface? ->
            dialog.window?.setBackgroundDrawable(bg(CREAM, 18))
            val connect: Button = dialog.getButton(-1)
            connect.setContentDescription("connection-start")
            primaryButton(connect)
            connect.setPadding(dp(20f), 0, dp(20f), 0)
            connect.setOnClickListener({ v: View? ->
                try {
                    val choice: Int = mode[0]
                    val imported: Boolean = invite.length() > 0
                    if (imported) {
                        val value: String = invite.getText().toString().trim { it <= ' ' }
                        if (choice == 3) {
                            if (!value.startsWith("codelink:")) {
                                invite.setError("请粘贴电脑的远程邀请链接")
                                return@setOnClickListener
                            }
                            val details: JSONObject =
                                JSONObject(
                                    String(
                                        Base64.decode(
                                            value.substring(9),
                                            Base64.URL_SAFE or Base64.NO_WRAP,
                                        ),
                                        charset("UTF-8"),
                                    )
                                )
                            if (details.optString("transport") != "Remote") {
                                invite.setError("请使用电脑远程连接页生成的邀请链接")
                                return@setOnClickListener
                            }
                        }
                        link.invite(value)
                    }
                    if (choice == 3 && !imported && link.remotePeer.isEmpty()) {
                        invite.setError("请先导入电脑的远程邀请链接")
                        return@setOnClickListener
                    }
                    val selection = when (choice) { 4 -> "Auto"; 1 -> "Bluetooth"; 2 -> "Wi-Fi"; 3 -> "Remote"; else -> "USB" }
                    if (link.pin.isEmpty()) {
                        invite.setError("请先扫描或粘贴电脑的配对信息。")
                        return@setOnClickListener
                    }
                    link.save()
                    link.selectPolicy(selection)
                    dialog.dismiss()
                    if (selection == "Bluetooth" && link.btAddress.isEmpty()) bluetoothDialog() else runtime.start()
                } catch (e: Exception) {
                    invite.setError(e.message)
                }
            })
        })
        dialog.show()
    }

    private fun scanConnection() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf<String>(Manifest.permission.CAMERA), 102)
            return
        }
        if (connectionSetup != null) connectionSetup?.dismiss()
        startActivityForResult(Intent(this, ScanActivity::class.java), 200)
    }

    private fun bluetoothSettings() {
        try {
            startActivityForResult(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), 201)
        } catch (e: Exception) {
            toast(e.message)
        }
    }

    private fun bluetoothDialog() {
        if (link.pin.isEmpty()) {
            connectionDialog("Bluetooth")
            return
        }
        if (
            Build.VERSION.SDK_INT >= 31 &&
                (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != 0 ||
                    checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != 0)
        ) {
            requestPermissions(
                arrayOf<String>(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                ),
                101,
            )
            return
        }
        try {
            val manager: BluetoothManager? =
                getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?
            val adapter: BluetoothAdapter? = if (manager == null) null else manager.getAdapter()
            if (adapter == null) {
                toast("此设备不支持蓝牙，请使用 USB 或 Wi-Fi。")
                return
            }
            if (!adapter.isEnabled()) {
                AlertDialog.Builder(this)
                    .setTitle("蓝牙连接")
                    .setMessage("蓝牙尚未开启。请在系统设置中开启并配对电脑，再返回继续。")
                    .setPositiveButton(
                        "打开蓝牙设置",
                        DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                            bluetoothSettings()
                        },
                    )
                    .setNegativeButton("取消", null)
                    .show()
                return
            }
            val devices: ArrayList<BluetoothDevice> =
                ArrayList<BluetoothDevice>(adapter.getBondedDevices())
            Collections.sort<BluetoothDevice>(
                devices,
                Comparator { a: BluetoothDevice, b: BluetoothDevice ->
                    a.getName().toString().compareTo(b.getName().toString(), ignoreCase = true)
                },
            )
            val names: Array<String?> = arrayOfNulls<String>(devices.size)
            for (i in names.indices) names[i] =
                (if (devices.get(i).getName() == null) "蓝牙设备" else devices.get(i).getName()) +
                    "\n" +
                    devices.get(i).getAddress()
            val picker: AlertDialog.Builder =
                AlertDialog.Builder(this)
                    .setTitle("选择配对的电脑")
                    .setNegativeButton("取消", null)
                    .setNeutralButton(
                        "打开蓝牙设置",
                        DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                            bluetoothSettings()
                        },
                    )
            if (names.size == 0)
                picker
                    .setMessage("尚无已配对的设备。请先在系统蓝牙设置中配对电脑，再返回刷新。")
                    .setPositiveButton(
                        "刷新设备",
                        DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                            bluetoothDialog()
                        },
                    )
            else
                picker.setItems(
                    names,
                    DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                        link.btAddress = devices.get(w).getAddress()
                        link.mode = "Bluetooth"
                        link.selectPolicy("Bluetooth")
                        link.save()
                        runtime.start()
                    },
                )
            picker.show()
        } catch (e: Exception) {
            toast(e.message)
        }
    }

    override fun onRequestPermissionsResult(
        request: Int,
        permissions: Array<out String>,
        results: IntArray,
    ) {
        super.onRequestPermissionsResult(request, permissions, results)
        var granted: Boolean = results.size > 0
        for (result in results) granted = granted and (result == PackageManager.PERMISSION_GRANTED)
        if (request == 101) {
            if (granted) bluetoothDialog()
            else
                AlertDialog.Builder(this)
                    .setTitle("需要附近的设备权限")
                    .setMessage("允许附近的设备权限后才能连接已配对的电脑。可在应用设置的权限中开启。")
                    .setPositiveButton(
                        "打开应用设置",
                        DialogInterface.OnClickListener { d: DialogInterface?, w: Int ->
                            try {
                                startActivityForResult(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + getPackageName()),
                                    ),
                                    201,
                                )
                            } catch (e: Exception) {
                                toast(e.message)
                            }
                        },
                    )
                    .setNegativeButton("取消", null)
                    .show()
        }
        if (request == 102) {
            if (granted) scanConnection() else toast("相机权限未开启，也可以粘贴电脑的配对信息。")
        }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request == 201) {
            bluetoothDialog()
            return
        }
        if (request == 200 && result == Activity.RESULT_OK && data != null)
            try {
                link.invite(data.getStringExtra("invite").orEmpty())
                if (bluetoothScan) link.mode = "Bluetooth"
                link.selectPolicy(if (bluetoothScan) "Bluetooth" else scanSelection)
                link.save()
                if (link.policy.selection == "Bluetooth") bluetoothDialog() else runtime.start()
            } catch (e: Exception) {
                toast(e.message)
            }
        if (request == 200) bluetoothScan = false
    }

    private fun backgroundSettings() {
        val nm: NotificationManager =
            getSystemService<NotificationManager>(NotificationManager::class.java)
        val pm: PowerManager = getSystemService<PowerManager>(PowerManager::class.java)
        val channel: NotificationChannel? = nm.getNotificationChannel(LinkNotifications.COMPLETED)
        val high: Boolean =
            channel != null && channel.getImportance() >= NotificationManager.IMPORTANCE_HIGH
        val panel: LinearLayout = LinearLayout(this)
        panel.setOrientation(1)
        panel.setPadding(dp(20f), dp(8f), dp(20f), dp(12f))
        panel.addView(
            text(
                "切换到其他应用后继续接收终端内容。A 组单个完成、B 组全部完成和等待授权时发送通知。\n\n通知权限：" +
                    (if (nm.areNotificationsEnabled()) "已开启" else "未开启") +
                    "\n完成横幅：" +
                    (if (high) "已开启" else "需要开启") +
                    "\n勿扰模式：" +
                    (if (
                        nm.getCurrentInterruptionFilter() ==
                            NotificationManager.INTERRUPTION_FILTER_ALL
                    )
                        "已关闭"
                    else "已开启，可能拦截横幅") +
                    "\n电池优化：" +
                    (if (pm.isIgnoringBatteryOptimizations(getPackageName())) "已允许后台运行"
                    else "可能限制锁屏后的连接") +
                    "\n\nZUI 中请允许 Code Link 后台运行，并开启悬浮通知。通知栏的“断开连接”可停止后台连接。",
                14,
                INK,
            )
        )
        panel.addView(
            button(
                "设置完成横幅",
                {
                    if (
                        Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0
                    )
                        requestPermissions(
                            arrayOf<String>(Manifest.permission.POST_NOTIFICATIONS),
                            100,
                        )
                    else
                        startActivity(
                            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                                .putExtra(Settings.EXTRA_CHANNEL_ID, LinkNotifications.COMPLETED)
                        )
                },
            )
        )
        panel.addView(
            button(
                "允许后台运行",
                {
                    try {
                        if (!pm.isIgnoringBatteryOptimizations(getPackageName()))
                            startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:" + getPackageName()),
                                )
                            )
                        else toast("已允许后台运行")
                    } catch (e: ActivityNotFoundException) {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                },
            )
        )
        panel.addView(
            button(
                "应用系统设置",
                {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName()),
                        )
                    )
                },
            )
        )
        panel.addView(
            button(
                "勿扰模式设置",
                {
                    try {
                        startActivity(Intent("android.settings.ZEN_MODE_SETTINGS"))
                    } catch (e: ActivityNotFoundException) {
                        startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
                    }
                },
            )
        )
        AlertDialog.Builder(this)
            .setTitle("后台与通知")
            .setView(scrollable(panel))
            .setPositiveButton("完成", null)
            .show()
    }

    private fun scrollable(child: View?): ScrollView {
        val scroll: ScrollView = ScrollView(this)
        scroll.addView(child)
        return scroll
    }

    private fun toast(message: String?) {
        Toast.makeText(
                this,
                if (message == null) "操作失败" else UiMessages.server(message),
                Toast.LENGTH_LONG,
            )
            .show()
    }

    override fun onStart() {
        super.onStart()
        observing = true
        runtime.attach(this)
    }

    override fun onStop() {
        observing = false
        clearScroll()
        runtime.detach(this)
        super.onStop()
    }

    override fun onDestroy() {
        if (terminalFullscreen != null) terminalFullscreen?.dismiss()
        if (connectionSetup != null) connectionSetup?.dismiss()
        observing = false
        runtime.detach(this)
        detachLayoutListener()
        handler.removeCallbacksAndMessages(null)
        io.shutdownNow()
        if (::terminal.isInitialized) terminal.destroy()
        super.onDestroy()
    }

    companion object {
        private const val CREAM: Int = -0x8090e
        private const val INK: Int = -0xdad4d6
        private const val GREEN: Int = -0x9b8eac
        private const val PRIMARY: Int = -0xd1c8d1
        private const val DARK: Int = -0xdad3d7
    }
}

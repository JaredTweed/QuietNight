package dev.jaredtweed.quietnight

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.*
import android.location.LocationManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.InputType
import android.view.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.slider.Slider
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import dev.jaredtweed.quietnight.audio.StreamVolumeController
import dev.jaredtweed.quietnight.service.VolumeControlService
import dev.jaredtweed.quietnight.sleep.*
import dev.jaredtweed.quietnight.util.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The fork's permanent home: light, schedule, and sound in one place. */
class MainActivity : NightActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val schedule = SleepPlanCache()
    private lateinit var root: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var actions: LinearLayout
    private var screenAction: ExtendedFloatingActionButton? = null
    private var audioAction: ExtendedFloatingActionButton? = null
    private var renderedAudioReady = false
    private var renderedSystemOverlay = false
    private var quietIndicator: QuietLevelIndicator? = null
    private var quietHint: TextView? = null
    private var locationRequest: CancellationSignal? = null
    private var locationTimeout: Runnable? = null
    private val streamVolume by lazy { StreamVolumeController(applicationContext) }
    private val reconcile = Runnable { SleepScheduler.reconcile(this); refreshStatus() }
    private val refresh = object : Runnable {
        override fun run() { refreshStatus(); handler.postDelayed(this, 250) }
    }
    private val overlayPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        SleepScheduler.reconcile(this)
        if (SleepSettings.read(this).screen && PermissionHelper.canDrawOverlays(this)) continueScreenAccess()
        render()
    }
    private val timingPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        SleepScheduler.reconcile(this); render()
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) SleepScheduler.reconcile(this, refreshNotification = true)
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.any { granted -> granted }) locate() else toast("You can enter a location manually instead")
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scroll = pageScroll()
        root = pageBody(scroll, bottomPadding = 112)
        actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(this@MainActivity.colors.surface); cornerRadius = dp(32).toFloat()
            }
        }
        val frame = FrameLayout(this).apply { setBackgroundColor(colors.background) }
        val dock = FrameLayout(this).apply {
            addView(actions, FrameLayout.LayoutParams(if (widePage) dp(520) else -1, -2,
                Gravity.CENTER_HORIZONTAL))
        }
        actions.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            // Keep the last card reachable even when the controls wrap or stack.
            root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, view.height + dp(40))
        }
        frame.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        frame.addView(dock, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        applyPageInsets(frame, scroll) { bars ->
            dock.setPadding(bars.left + dp(20), 0, bars.right + dp(20), bars.bottom + dp(16))
        }
        setContentView(frame)
        restoreTimePickerListener(true)
        restoreTimePickerListener(false)
        render()
    }
    override fun onResume() {
        super.onResume(); SleepScheduler.reconcile(this)
        if (::root.isInitialized) render()
        handler.removeCallbacks(refresh); handler.post(refresh)
    }
    override fun onPause() {
        // Do not lose a pending schedule edit when the user immediately leaves the screen.
        handler.removeCallbacks(reconcile); SleepScheduler.reconcile(this)
        handler.removeCallbacks(refresh); super.onPause()
    }
    override fun onDestroy() {
        cancelLocationRequest(); handler.removeCallbacksAndMessages(null); super.onDestroy()
    }
    private fun actionButton(label: String, icon: Int, active: Boolean, description: String, action: () -> Unit) =
        ExtendedFloatingActionButton(this).apply {
            text = label; contentDescription = description
            isAllCaps = false; textSize = 14f
            isSingleLine = false; maxLines = Int.MAX_VALUE; ellipsize = null
            minHeight = dp(56)
            setPaddingRelative(dp(12), dp(8), dp(12), dp(8))
            iconSize = dp(20); iconPadding = dp(8)
            setIconResource(icon); minimumWidth = dp(126)
            setTextColor(if (active) colors.onPrimary else colors.text)
            iconTint = ColorStateList.valueOf(if (active) colors.onPrimary else colors.secondaryAccent)
            backgroundTintList = ColorStateList.valueOf(if (active) colors.primary else colors.surface)
            elevation = 0f; cornerRadius = dp(24)
            setOnClickListener { action() }
        }
    private fun persist(redraw: Boolean = false, change: (SleepConfig) -> SleepConfig) {
        SleepSettings.update(this, change)
        handler.removeCallbacks(reconcile); handler.postDelayed(reconcile, 150)
        if (redraw) render()
    }
    private fun formatTime(minutes: Int): String = LocalTime.of(minutes / 60, minutes % 60).format(
        DateTimeFormatter.ofPattern(if (android.text.format.DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a", Locale.getDefault()))
    private fun slider(parent: LinearLayout, label: String, value: Int, max: Int, unit: String = "%", step: Float = 1f,
                       color: Int = colors.primary, format: (Int) -> String = { "$it$unit" },
                       changed: (Int) -> Unit): Pair<Slider, TextView> {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(text(label, 14f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        val amount = text(format(value), 18f, color, true); row.addView(amount); parent.add(row, 19)
        val s = Slider(this).apply {
            valueFrom = 0f; valueTo = max.toFloat(); stepSize = step; this.value = value.toFloat()
            isTickVisible = false
            contentDescription = label
            thumbTintList = ColorStateList.valueOf(color); trackActiveTintList = ColorStateList.valueOf(color)
            trackInactiveTintList = ColorStateList.valueOf(colors.stroke)
            setLabelFormatter { format(it.toInt()) }
            addOnChangeListener { _, n, user -> if (user) { amount.text = format(n.toInt()); changed(n.toInt()) } }
        }
        parent.add(s); return s to amount
    }
    // Use the measured space inside the card, including in split-screen and after insets.
    private fun LinearLayout.fitScheduleButtons(widthSpec: Int, gap: Int = 0) {
        if (childCount == 0 || View.MeasureSpec.getMode(widthSpec) == View.MeasureSpec.UNSPECIFIED) return
        val available = View.MeasureSpec.getSize(widthSpec) - paddingLeft - paddingRight - gap * (childCount - 1)
        val stack = (0 until childCount).any { index ->
            val button = getChildAt(index) as Button
            val labelWidth = android.text.Layout.getDesiredWidth(button.text, button.paint)
            labelWidth + button.compoundPaddingLeft + button.compoundPaddingRight > available / childCount
        }
        orientation = if (stack) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        for (i in 0 until childCount) {
            val params = getChildAt(i).layoutParams as LinearLayout.LayoutParams
            params.width = if (stack) ViewGroup.LayoutParams.MATCH_PARENT else 0
            params.weight = if (stack) 0f else 1f
            if (gap > 0 && i > 0) {
                params.marginStart = if (stack) 0 else gap
                params.topMargin = if (stack) gap else 0
            }
        }
    }

    private fun render() {
        val y = scroll.scrollY
        root.removeAllViews(); actions.removeAllViews()
        quietIndicator = null; quietHint = null
        screenAction = null; audioAction = null
        val config = SleepSettings.read(this)
        val plan = schedule.plan(config)
        renderedAudioReady = ControlLive.audioState != null
        renderedSystemOverlay = ScreenOverlayService.isConnected()

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(heading("Quiet Night", 30f), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(iconButton(R.drawable.ic_more, "More options", ::moreOptions),
            LinearLayout.LayoutParams(dp(48), dp(48)))
        root.add(header, 4)

        val light = card(root, "Screen")
        slider(light, "Warmth", config.warmth, 100) { n -> persist { it.copy(warmth = n) } }
        slider(light, "Dim", config.dim, 85, color = colors.secondaryAccent) { n -> persist { it.copy(dim = n) } }
        if (!ScreenOverlayService.isConnected()) {
            light.add(button("Include Quick Settings") { screenOverlayHelp() }, 6)
        }
        if (!ScreenOverlayService.isConnected() && !PermissionHelper.canDrawOverlays(this)) {
            light.add(button("Allow screen overlay") {
                overlayPermission.launch(PermissionHelper.overlayPermissionIntent(this))
            }, 4)
        }
        if (config.screen && !SleepScheduler.screenRunnable(this, config)) {
            light.add(button("Turn off filter") { persist(true) { it.copy(screen = false) } }, 6)
        }

        val schedule = card(root, "Screen schedule")
        val modes = object : MaterialButtonToggleGroup(this@MainActivity) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                fitScheduleButtons(widthMeasureSpec)
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }.apply {
            isSingleSelection = true; isSelectionRequired = true
        }
        val modeIds = mutableMapOf<Int, ScheduleMode>()
        for ((mode, name) in listOf(ScheduleMode.ALWAYS to "Always", ScheduleMode.SUN to "Sunset", ScheduleMode.CUSTOM to "Custom")) {
            val choice = button(name, config.mode == mode) {}.apply {
                id = View.generateViewId(); isCheckable = true; minHeight = dp(48)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                insetTop = 0; insetBottom = 0
                strokeWidth = dp(1)
                strokeColor = ColorStateList.valueOf(if (config.mode == mode) colors.primary else colors.stroke)
            }
            modeIds[choice.id] = mode
            modes.addView(choice, LinearLayout.LayoutParams(0, -2, 1f))
            if (config.mode == mode) modes.check(choice.id)
        }
        modes.addOnButtonCheckedListener { _, id, checked ->
            if (checked) modeIds[id]?.takeIf { it != config.mode }?.let { selected ->
                persist(true) { it.copy(mode = selected) }
            }
        }
        schedule.add(modes, 12)
        var customStartButton: Button? = null
        fun startLabel(minutes: Int) = if (minutes == 0) "START" else "START FADE-IN"
        when (config.mode) {
            ScheduleMode.ALWAYS -> Unit
            ScheduleMode.SUN -> {
                val sunset = plan.windowStart?.atZone(ZoneId.systemDefault())?.toLocalTime()
                val sunrise = plan.windowEnd?.atZone(ZoneId.systemDefault())?.toLocalTime()
                val solarLabel = if (sunset != null && sunrise != null)
                    "Sunset ${formatTime(sunset.hour * 60 + sunset.minute)} → Sunrise ${formatTime(sunrise.hour * 60 + sunrise.minute)}"
                    else "Sunset → Sunrise"
                schedule.add(text(solarLabel, 14f, colors.secondary), 14)
                val sourceLabel = if (config.sunLocationSource == SunLocationSource.TIME_ZONE) "Time zone · automatic" else "Saved location"
                schedule.add(button(sourceLabel) { showSunLocationSourceDialog() }, 6)
                plan.message?.let { schedule.add(text(it, 12f, colors.secondary), 8) }
            }
            ScheduleMode.CUSTOM -> {
                val dial = SleepWindowDial(this).apply { start = config.start; end = config.end }
                schedule.addView(dial, LinearLayout.LayoutParams(-1, dp(232)).apply { topMargin = dp(8) })
                val times = object : LinearLayout(this@MainActivity) {
                    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                        fitScheduleButtons(widthMeasureSpec, dp(8))
                        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                    }
                }
                val startButton = button("${startLabel(config.fadeInMinutes)}\n${formatTime(config.start)}") { pickTime(true) }
                customStartButton = startButton
                val endButton = button("END\n${formatTime(config.end)}") { pickTime(false) }
                times.addView(startButton, LinearLayout.LayoutParams(0, -2, 1f))
                times.addView(endButton, LinearLayout.LayoutParams(0, -2, 1f))
                schedule.add(times, 2)
                dial.onChange = { start, end ->
                    startButton.text = "${startLabel(SleepSettings.read(this).fadeInMinutes)}\n${formatTime(start)}"
                    endButton.text = "END\n${formatTime(end)}"
                    persist { it.copy(start = start, end = end) }
                }
            }
        }
        if (config.mode != ScheduleMode.ALWAYS) {
            slider(schedule, "Fade-in time", config.fadeInMinutes, SleepConfig.MAX_FADE_IN_MINUTES,
                color = colors.secondaryAccent, format = { if (it == 0) "Instant" else "$it min" }) { n ->
                persist { it.copy(fadeInMinutes = n) }
                customStartButton?.text = "${startLabel(n)}\n${formatTime(SleepSettings.read(this).start)}"
            }
        }
        if (config.mode != ScheduleMode.ALWAYS && !SleepScheduler.timingReady(this, config)) {
            schedule.add(button("Allow schedule access") { openTimingPermission() }, 8)
        }

        if (config.audio) {
            val sound = card(root, "Sound")
            val active = ControlLive.audioState != null
            quietIndicator = QuietLevelIndicator(this)
            sound.add(quietIndicator!!, 10)
            quietHint = text("", 12f, colors.secondary)
            sound.add(quietHint!!, 2)
            bluetoothCalibration(sound, active)
        }

        val screen = actionButton("Filter off", R.drawable.ic_screen_controls, config.screen, "Toggle screen filter") { toggleScreen() }
        val audio = actionButton("Quiet steps off", R.drawable.ic_volume_slider, config.audio, "Toggle quiet steps") { toggleAudio() }
        // Keep room for a full word and the icon even in the longest states.
        val pageWidth = if (widePage) dp(520) else dp(resources.configuration.screenWidthDp) - dp(40)
        val halfWidth = (pageWidth - actions.paddingLeft - actions.paddingRight - dp(8)) / 2
        val stack = audio.paint.measureText("scheduled") + audio.paddingStart + audio.paddingEnd +
            audio.iconSize + audio.iconPadding > halfWidth
        actions.orientation = if (stack) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        fun actionParams() = if (stack) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 1f)
        actions.addView(screen, actionParams())
        actions.addView(audio, actionParams().apply {
            if (stack) topMargin = dp(8) else marginStart = dp(8)
        })
        screenAction = screen; audioAction = audio
        refreshStatus(); scroll.post { scroll.scrollTo(0, y) }
    }

    private fun moreOptions(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("How to use").setOnMenuItemClickListener { help(); true }
            menu.add("About & privacy").setOnMenuItemClickListener { about(); true }
            menu.add("Licenses").setOnMenuItemClickListener {
                startActivity(Intent(this@MainActivity, LicensesActivity::class.java)); true
            }
        }.show()
    }

    private fun help() {
        MaterialAlertDialogBuilder(this).setTitle("How to use")
            .setMessage("Screen filter and Quiet steps work independently.\n\nWarmth adds a tint; Dim darkens the display. Set either to 0% to turn it off. System brightness stays unchanged.\n\nSchedule applies to the filter only. Sunset estimates use your time-zone city automatically; choose Use current location for more accurate local times. Location stays on this phone. Drag the Custom dial or tap Start and End for exact times.\n\nWith Quiet steps on, use your volume keys. Volume-down adds quiet steps below the usual minimum, then mutes after −30 dB. Volume-up brings sound back. With full-screen accessibility access enabled, holding volume-down for two seconds mutes media even outside the app.\n\nFor notifications and Quick Settings, enable full-screen dimming. The accessibility service draws the filter and handles the volume-down hold while Quiet steps is on. It does not read screens, record keys, or control gestures.")
            .setNeutralButton("Full-screen dimming") { _, _ -> screenOverlayHelp() }
            .setPositiveButton("Done", null).show()
    }

    private fun screenOverlayHelp() {
        MaterialAlertDialogBuilder(this).setTitle("Full-screen dimming")
            .setMessage("Enable Quiet Night screen dimming in Accessibility settings to automatically include notifications and Quick Settings whenever the filter is on. Leave the accessibility shortcut off; no floating button is needed.\n\nIt draws a touch-through filter and detects a two-second volume-down hold while Quiet steps is on. Other keys are ignored and none are recorded. It does not read screen content or control gestures. System brightness stays unchanged.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Open settings") { _, _ ->
                timingPermission.launch(ScreenOverlayService.settingsIntent())
            }.show()
    }
    private fun refreshStatus() {
        val config = SleepSettings.read(this); val plan = schedule.plan(config)
        if (renderedSystemOverlay != ScreenOverlayService.isConnected() ||
            (config.audio && renderedAudioReady != (ControlLive.audioState != null))) { render(); return }
        styleAction(screenAction, "Filter", "screen filter", config.screen,
            SleepScheduler.screenReady(this, config) && SleepScheduler.timingReady(this, config), plan.active)
        styleAction(audioAction, "Quiet steps", "quiet steps", config.audio, true, ControlLive.audioState != null)
        if (config.audio && ControlLive.audioState == null) audioAction?.text = "Starting quiet steps"
        val audioState = ControlLive.audioState
        quietIndicator?.setLevel(-(audioState?.quietDb ?: 0f), config.audio && audioState != null, audioState)
        val hint = when {
            !config.audio -> ""
            !ControlLive.running -> "Starting…"
            ControlLive.effect == ControlLive.Effect.NONE -> "Quiet steps unavailable on this device"
            streamVolume.inCellularCall() -> "Unavailable during cellular calls"
            ControlLive.effect == ControlLive.Effect.FALLBACK -> "Compatibility mode · use volume keys"
            else -> "Use volume keys"
        }
        quietHint?.text = hint
        quietHint?.visibility = if (hint.isEmpty()) View.GONE else View.VISIBLE
    }
    private fun styleAction(action: ExtendedFloatingActionButton?, name: String, feature: String, on: Boolean, ready: Boolean, active: Boolean) {
        action ?: return
        val live = on && ready && active
        action.text = when {
            !on -> "$name off"
            !ready -> "Set up ${name.lowercase(Locale.ROOT)}"
            active -> "$name on"
            else -> "$name scheduled"
        }
        action.contentDescription = if (on && !ready) "Set up $feature" else "Turn $feature ${if (on) "off" else "on"}"
        val fg = when { !on -> colors.text; live -> colors.onPrimary; else -> colors.secondaryAccent }
        action.setTextColor(fg)
        action.iconTint = ColorStateList.valueOf(fg)
        action.backgroundTintList = ColorStateList.valueOf(if (live) colors.primary else colors.surface)
    }
    private fun toggleScreen() {
        val config = SleepSettings.read(this)
        if (config.screen && !SleepScheduler.screenRunnable(this, config)) {
            requestScreenAccess()
            return
        }
        val on = !config.screen
        persist(true) { it.copy(screen = on) }
        if (on) { requestScreenAccess(); requestNotifications() }
    }
    private fun toggleAudio() {
        val on = !SleepSettings.read(this).audio
        persist(true) { it.copy(audio = on) }
        if (on) {
            requestNotifications()
        }
    }
    private fun requestScreenAccess() {
        if (!ScreenOverlayService.isConnected() && !PermissionHelper.canDrawOverlays(this)) {
            screenOverlayHelp(); return
        }
        continueScreenAccess()
    }
    private fun continueScreenAccess() {
        val config = SleepSettings.read(this)
        if (config.mode != ScheduleMode.ALWAYS && !SleepScheduler.timingReady(this, config)) openTimingPermission()
    }
    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    private fun openTimingPermission() {
        if (Build.VERSION.SDK_INT >= 31) timingPermission.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
    }
    private fun pickTime(start: Boolean) {
        val cfg = SleepSettings.read(this)
        val time = if (start) cfg.start else cfg.end
        val tag = timePickerTag(start)
        if (supportFragmentManager.findFragmentByTag(tag) != null) return
        val format = if (android.text.format.DateFormat.is24HourFormat(this))
            TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H
        MaterialTimePicker.Builder()
            .setTimeFormat(format)
            .setHour(time / 60)
            .setMinute(time % 60)
            .setTitleText(if (start) "Start time" else "End time")
            .build()
            .also { bindTimePicker(it, start) }
            .showNow(supportFragmentManager, tag)
    }

    private fun timePickerTag(start: Boolean) = if (start) "schedule-start" else "schedule-end"

    private fun restoreTimePickerListener(start: Boolean) {
        val picker = supportFragmentManager.findFragmentByTag(timePickerTag(start)) as? MaterialTimePicker
        if (picker != null) bindTimePicker(picker, start)
    }

    private fun bindTimePicker(picker: MaterialTimePicker, start: Boolean) {
        picker.clearOnPositiveButtonClickListeners()
        picker.addOnPositiveButtonClickListener {
            val value = picker.hour * 60 + picker.minute
            val cfg = SleepSettings.read(this)
            if (value == if (start) cfg.end else cfg.start) toast("Choose different start and end times")
            else persist(true) { if (start) it.copy(start = value) else it.copy(end = value) }
        }
    }
    private fun command(action: String, extras: Intent.() -> Unit = {}) {
        if (!ControlLive.running || !SleepSettings.read(this).audio) { toast("Turn on Quiet steps first"); return }
        startService(Intent(this, VolumeControlService::class.java).setAction(action).apply(extras))
    }
    private fun bluetoothCalibration(parent: LinearLayout, active: Boolean) {
        val volume = streamVolume
        if (!active || volume.inCall()) return
        val name = volume.activeBluetoothName() ?: return
        val am = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        val min = maxOf(1, am.getStreamMinVolume(android.media.AudioManager.STREAM_MUSIC)); val max = volume.calibrationMaxIndex()
        parent.add(button("Headphones · $name") {
            var selected = Prefs.getBluetoothFloor(this, name).coerceIn(min, max)
            val body = dialogContent()
            body.add(text("With audio playing, find the first step you can hear. Previews use normal gain and are limited to steps $min–$max. The setting is saved for this headset name.", 14f, colors.secondary))
            val value = text("Step $selected", 24f, colors.primary, true).apply { gravity = Gravity.CENTER }
            body.add(value, 16)
            val row = LinearLayout(this)
            val down = button("−") {}.apply { contentDescription = "Preview lower step" }
            val up = button("+") {}.apply { contentDescription = "Preview higher step" }
            fun preview(delta: Int) {
                if (volume.activeBluetoothName() != name || volume.inCall()) { toast("The audio route changed; reopen setup"); return }
                selected = (selected + delta).coerceIn(min, max); value.text = "Step $selected"
                down.isEnabled = selected > min; up.isEnabled = selected < max
                command(VolumeControlService.ACTION_CALIBRATE_BLUETOOTH_FLOOR) {
                    putExtra(VolumeControlService.EXTRA_BLUETOOTH_NAME, name); putExtra(VolumeControlService.EXTRA_BLUETOOTH_FLOOR, selected)
                }
            }
            down.setOnClickListener { preview(-1) }; up.setOnClickListener { preview(1) }
            down.isEnabled = selected > min; up.isEnabled = selected < max
            row.addView(down, LinearLayout.LayoutParams(0, dp(50), 1f)); row.addView(up, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginStart = dp(12) })
            body.add(row, 14)
            MaterialAlertDialogBuilder(this).setTitle("First audible step").setView(body).setPositiveButton("Done", null).show()
        }, 10)
    }
    private fun showSunLocationSourceDialog() {
        val config = SleepSettings.read(this)
        val choices = mutableListOf("Time zone (automatic)", "Use current location", "Enter coordinates")
        if (config.latitude != null && config.longitude != null) choices.add("Use saved location")
        MaterialAlertDialogBuilder(this).setTitle("Sunset timing")
            .setItems(choices.toTypedArray()) { _, which ->
                when (which) {
                    0 -> {
                        cancelLocationRequest()
                        persist(true) { it.copy(sunLocationSource = SunLocationSource.TIME_ZONE) }
                    }
                    1 -> requestLocation()
                    2 -> locationDialog()
                    3 -> {
                        cancelLocationRequest()
                        persist(true) { it.copy(sunLocationSource = SunLocationSource.SAVED_LOCATION) }
                    }
                }
            }.show()
    }
    private fun requestLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate()
        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    private fun cancelLocationRequest() {
        locationTimeout?.let(handler::removeCallbacks)
        locationTimeout = null
        val pending = locationRequest
        locationRequest = null
        pending?.cancel()
    }
    private fun locate() {
        cancelLocationRequest()
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        try {
            val providers = manager.getProviders(true).filter {
                it != LocationManager.GPS_PROVIDER || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            }
            // Ask the platform for a current fix; a day-old cached fix can be less accurate
            // than the time-zone estimate after travel.
            val candidates = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
                .filter { it in providers }
            if (candidates.isEmpty()) { toast("Turn on location, or enter coordinates manually"); return }
            toast("Finding your location…")
            requestFix(manager, candidates)
        } catch (_: SecurityException) {
            toast("Location access was not granted")
        }
    }

    private fun requestFix(manager: LocationManager, candidates: List<String>, budget: Long = 30_000L) {
        val timeout = if (candidates.size > 1) 8_000L else budget
        val cancellation = CancellationSignal()
        locationRequest = cancellation
        fun retry() {
            if (locationRequest !== cancellation || isDestroyed) return
            cancelLocationRequest()
            if (candidates.size > 1) requestFix(manager, candidates.drop(1), budget - timeout)
            else toast("Location unavailable; you can enter it manually")
        }
        // Give GPS most of the 30-second budget when the network provider is silent.
        locationTimeout = Runnable { retry() }.also { handler.postDelayed(it, timeout) }
        try {
            LocationManagerCompat.getCurrentLocation(manager, candidates.first(), cancellation,
                ContextCompat.getMainExecutor(this)) { location ->
                if (locationRequest !== cancellation || isDestroyed) return@getCurrentLocation
                if (location == null) {
                    retry()
                    return@getCurrentLocation
                }
                cancelLocationRequest()
                persist(true) { it.copy(latitude = location.latitude, longitude = location.longitude,
                    sunLocationSource = SunLocationSource.SAVED_LOCATION) }
            }
        } catch (_: IllegalArgumentException) {
            // The provider may have disappeared after the enabled-provider check.
            retry()
        } catch (_: SecurityException) {
            if (locationRequest === cancellation) {
                cancelLocationRequest()
                toast("Location access was not granted")
            }
        }
    }
    private fun locationDialog() {
        cancelLocationRequest()
        val cfg = SleepSettings.read(this)
        val form = dialogContent()
        fun input(label: String, value: Double?, margin: Int): TextInputLayout {
            val field = TextInputLayout(this).apply {
                hint = label
                addView(TextInputEditText(context).apply {
                    setSingleLine()
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
                        InputType.TYPE_NUMBER_FLAG_SIGNED
                    setText(value?.toString().orEmpty())
                }, LinearLayout.LayoutParams(-1, -2))
            }
            form.add(field, margin)
            return field
        }
        val latitude = input("Latitude (−90 to 90)", cfg.latitude, 0)
        val longitude = input("Longitude (−180 to 180)", cfg.longitude, 12)
        val dialog = MaterialAlertDialogBuilder(this).setTitle("Sun times location").setView(form)
            .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.show()
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val lat = latitude.editText?.text?.toString()?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
            val lon = longitude.editText?.text?.toString()?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
            latitude.error = if (lat == null) "Enter a value from −90 to 90" else null
            longitude.error = if (lon == null) "Enter a value from −180 to 180" else null
            if (lat == null || lon == null) return@setOnClickListener
            persist(true) { it.copy(latitude = lat, longitude = lon, sunLocationSource = SunLocationSource.SAVED_LOCATION) }
            dialog.dismiss()
        }
    }
    private fun about() {
        MaterialAlertDialogBuilder(this).setTitle("About & privacy")
            .setMessage("Quiet Night brings screen tint, dimming, and quiet media controls together in a minimal Material interface.\n\nEverything stays on your device. No ads, accounts, tracking, or internet permission. Location is optional and saved only to calculate sun times; there is no background location tracking.\n\nScreen and audio controls are independent. Evening light uses a touch-through display overlay, so it never changes your saved brightness or adaptive-brightness mode. Enable accessibility screen dimming to cover notifications and Quick Settings. This service draws the filter and detects volume-down holds while Quiet steps is on. It does not read screen content, record keys, or control gestures. Some protected screens and always-on displays may still hide filters.\n\nGPL-3.0. Source: github.com/JaredTweed/QuietNight")
            .setNeutralButton("Source code") { _, _ ->
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/JaredTweed/QuietNight"))) }
                    .onFailure { toast("Source: github.com/JaredTweed/QuietNight") }
            }.setPositiveButton("Done", null).show()
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

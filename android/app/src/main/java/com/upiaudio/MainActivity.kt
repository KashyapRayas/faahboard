package com.upiaudio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.database.ContentObserver
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Date
import java.util.concurrent.Executors

/** The settings screen. Layout and rationale: docs/features/linear-ui.md. */
class MainActivity : AppCompatActivity() {

    private companion object {
        const val RECENT_SHOWN = 3
    }

    private var showAllLog = false

    private lateinit var settings: Settings
    private lateinit var library: SoundLibrary

    private val requestSms = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS)) {
            // Android won't show the dialog again (denied twice, or blocked as a restricted setting for a
            // sideloaded app), so the button would do nothing. Send the user to where they can allow it.
            say("Allow SMS under Permissions. If it's blocked, tap ⋮ (top right) → Allow restricted settings first.", long = true)
            openAppSettings()
        }
        refresh()
    }

    /** Set while the user is adding a sound from an event's sound sheet, so the new sound is selected for it. */
    private var addingFor: UpiParser.Direction? = null

    /** Copies picked files off the main thread: a cloud file downloads while it is read. */
    private val importer = Executors.newSingleThreadExecutor()

    private val pickSounds = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val target = addingFor
        addingFor = null
        if (uris.isEmpty()) return@registerForActivityResult
        say("Adding…")
        importer.execute {
            var lastAdded: String? = null
            var added = 0
            val errors = mutableListOf<String>()
            for (uri in uris) {
                try {
                    lastAdded = library.import(uri); added++
                } catch (e: Exception) {
                    errors += e.message ?: "Couldn't add that file."
                }
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                onImported(lastAdded, added, target, errors)
            }
        }
    }

    // Keeps the volume line current while the user changes volume with the keys or the slider.
    private val volumeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    private var logWatcher: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null

    private val masterSwitch by lazy { findViewById<MaterialSwitch>(R.id.master_switch) }
    private val silentSwitch by lazy { findViewById<MaterialSwitch>(R.id.silent_switch) }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        addingFor?.let { outState.putString("adding_for", it.name) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge() // also picks dark or light status-bar icons to match the theme
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)
        library = SoundLibrary(this)
        addingFor = savedInstanceState?.getString("adding_for")?.let { UpiParser.Direction.valueOf(it) }

        // targetSdk 35 draws edge to edge; keep content clear of the status and navigation bars.
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        masterSwitch.apply {
            isChecked = settings.enabled
            setOnCheckedChangeListener { _, on -> settings.enabled = on; refresh() }
        }

        bindEvent(R.id.event_sent, UpiParser.Direction.SENT)
        bindEvent(R.id.event_received, UpiParser.Direction.RECEIVED)

        findViewById<MaterialButton>(R.id.add_sound).setOnClickListener { pickSounds.launch(arrayOf("audio/*")) }
        findViewById<TextView>(R.id.sound_rules).text = SoundLibrary.RULES

        bindSwitchRow(R.id.silent_row, R.id.silent_switch, settings.playOnSilent) { settings.playOnSilent = it; refresh() }
        bindSwitchRow(R.id.louder_row, R.id.louder_switch, settings.louder) { settings.louder = it }
        bindSwitchRow(R.id.bank_row, R.id.bank_switch, settings.bankSendersOnly) { settings.bankSendersOnly = it }

        findViewById<MaterialButton>(R.id.volume_button).setOnClickListener { showVolumeSlider() }
        findViewById<View>(R.id.test_row).setOnClickListener { showTestSheet() }
        findViewById<View>(R.id.battery_row).setOnClickListener { askBatteryExemption() }
        findViewById<View>(R.id.app_settings_row).setOnClickListener { openAppSettings() }
        findViewById<MaterialButton>(R.id.clear_log).setOnClickListener {
            val saved = settings.clearLog()
            showAllLog = false
            refresh()
            Snackbar.make(findViewById(R.id.root), "Recent cleared", Snackbar.LENGTH_LONG)
                .setAction("Undo") { settings.restoreLog(saved); refresh() }
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        contentResolver.registerContentObserver(AndroidSettings.System.CONTENT_URI, true, volumeObserver)
        // Ringer mode and Do Not Disturb live in Global settings; watch them so the status and alert stay current.
        for (key in listOf("mode_ringer", "zen_mode")) {
            contentResolver.registerContentObserver(AndroidSettings.Global.getUriFor(key), false, volumeObserver)
        }
        logWatcher = settings.watchLog { renderLog() }
        refresh()
    }

    override fun onPause() {
        super.onPause()
        contentResolver.unregisterContentObserver(volumeObserver)
        logWatcher?.let { settings.unwatchLog(it) }
        logWatcher = null
        SoundPlayer.stop(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        importer.shutdown()
    }

    // ---- Binding ----

    private fun eventRow(direction: UpiParser.Direction): View =
        findViewById(if (direction == UpiParser.Direction.SENT) R.id.event_sent else R.id.event_received)

    private fun bindEvent(rowId: Int, direction: UpiParser.Direction) {
        val row = findViewById<View>(rowId)
        val title = label(direction).replaceFirstChar { it.uppercase() }
        row.findViewById<TextView>(R.id.event_title).text = title
        row.findViewById<MaterialSwitch>(R.id.event_switch).apply {
            contentDescription = "Play a sound for $title"
            isChecked = settings.isEnabled(direction)
            setOnCheckedChangeListener { _, on ->
                if (direction == UpiParser.Direction.SENT) settings.sentEnabled = on else settings.receivedEnabled = on
                refresh()
            }
        }
        row.findViewById<MaterialButton>(R.id.event_play).apply {
            contentDescription = "Preview the sound for ${label(direction)}"
            setOnClickListener { preview(settings.soundFor(direction)) }
        }
        row.setOnClickListener { showSoundSheet(direction) }
    }

    /** A settings row whose whole area toggles its switch, as Linear's and the system's settings rows do. */
    private fun bindSwitchRow(rowId: Int, switchId: Int, value: Boolean, onChange: (Boolean) -> Unit) {
        val switch = findViewById<MaterialSwitch>(switchId)
        switch.isChecked = value
        switch.setOnCheckedChangeListener { _, on -> onChange(on) }
        findViewById<View>(rowId).setOnClickListener { switch.toggle() }
    }

    // ---- Sheets ----

    private fun showSoundSheet(direction: UpiParser.Direction) {
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_sounds, null)
        view.findViewById<TextView>(R.id.sheet_title).text = "Sound for ${label(direction)}"
        view.findViewById<TextView>(R.id.sheet_meta).text =
            "Plays for every payment. To play another sound from an amount up, tap that sound on the Soundboard."
        view.findViewById<TextView>(R.id.sheet_add_sub).text = SoundLibrary.RULES
        val list = view.findViewById<LinearLayout>(R.id.sheet_list)
        val selected = settings.soundFor(direction)
        for (sound in library.all()) {
            val row = layoutInflater.inflate(R.layout.row_sound, list, false)
            val isSelected = sound.id == selected
            row.findViewById<ImageView>(R.id.sound_check).visibility = if (isSelected) View.VISIBLE else View.INVISIBLE
            row.findViewById<TextView>(R.id.sound_name).text = sound.name
            if (sound.id == SoundLibrary.defaultFor(direction)) {
                row.findViewById<TextView>(R.id.sound_sub).apply { visibility = View.VISIBLE; text = "Default" }
            }
            row.findViewById<MaterialButton>(R.id.sound_play).apply {
                contentDescription = "Preview ${sound.name}"
                setOnClickListener { preview(sound.id, anchor = view) }
            }
            row.background = ContextCompat.getDrawable(this, selectableBackground())
            row.contentDescription = sound.name + if (isSelected) ", selected" else ""
            row.setOnClickListener {
                setSound(direction, sound.id)
                SoundPlayer.stop(this)
                sheet.dismiss()
                refresh()
                say("${sound.name} will play for ${label(direction)}")
            }
            list.addView(row)
        }
        view.findViewById<View>(R.id.sheet_add).setOnClickListener {
            addingFor = direction
            sheet.dismiss()
            pickSounds.launch(arrayOf("audio/*"))
        }
        sheet.setOnDismissListener { SoundPlayer.stop(this) }
        sheet.setContentView(view)
        sheet.show()
    }

    private fun showTestSheet() {
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_test, null)
        val input = view.findViewById<EditText>(R.id.test_input)
        val result = view.findViewById<TextView>(R.id.test_result)
        input.setText(
            "Sent Rs.150.00 From HDFC Bank A/C *1234 To CHAI POINT On 20/12/26 Ref 634512345678 " +
                "Not You? Call 18002586161/SMS BLOCK UPI to 7308080808"
        )
        view.findViewById<MaterialButton>(R.id.test_button).setOnClickListener { runTest(input.text.toString(), result) }
        sheet.setOnDismissListener { SoundPlayer.stop(this) }
        sheet.setContentView(view)
        sheet.show()
    }

    private fun runTest(text: String, out: TextView) {
        // The pasted text has no sender, so pretend it came from a bank ID.
        when (val r = UpiParser.parse("VM-BANK", text, bankSendersOnly = false)) {
            is UpiParser.Result.NoMatch -> {
                out.setTextColor(getColor(R.color.danger))
                out.text = "Not detected: ${r.reason}"
            }
            is UpiParser.Result.Match -> {
                val what = label(r.txn.direction).replaceFirstChar { it.uppercase() }
                val amount = r.txn.amount?.let { " · " + rupees(it) } ?: ""
                out.setTextColor(getColor(R.color.text))
                if (settings.isEnabled(r.txn.direction)) {
                    val sound = settings.soundFor(r.txn.direction, r.txn.amount)
                    out.text = "Detected: $what$amount. Playing ${library.nameOf(sound)}."
                    preview(sound, toggle = false, anchor = out)
                } else {
                    out.text = "Detected: $what$amount, but $what is switched off."
                }
            }
        }
    }

    // ---- Actions ----

    private fun onImported(lastAdded: String?, added: Int, target: UpiParser.Direction?, errors: List<String>) {
        // One message for the whole pick, so what was added isn't hidden by what wasn't.
        val parts = mutableListOf<String>()
        when {
            lastAdded != null && target != null -> {
                setSound(target, lastAdded)
                parts += "${library.nameOf(lastAdded)} will play for ${label(target)}."
            }
            lastAdded != null -> parts += if (added == 1) "Added ${library.nameOf(lastAdded)}." else "Added $added sounds."
        }
        parts += errors
        if (parts.isNotEmpty()) say(parts.joinToString("\n"), long = errors.isNotEmpty())
        refresh()
    }

    /** What tapping a sound on the Soundboard opens: play, what it plays for, amount rules, rename, remove. */
    private fun showSoundActions(sound: SoundLibrary.Sound) {
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_sound_actions, null)
        view.findViewById<View>(R.id.action_play).setOnClickListener { preview(sound.id, anchor = view) }
        view.findViewById<View>(R.id.own_actions).visibility = if (sound.builtin) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.builtin_note).visibility = if (sound.builtin) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.action_rename).setOnClickListener { sheet.dismiss(); showRename(sound) }
        view.findViewById<View>(R.id.action_remove).setOnClickListener { sheet.dismiss(); confirmRemove(sound) }

        fun render() {
            view.findViewById<TextView>(R.id.sheet_title).text = sound.name
            view.findViewById<TextView>(R.id.sheet_meta).apply {
                text = soundMeta(sound)
                visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
            }
            for (d in UpiParser.Direction.entries) {
                val sent = d == UpiParser.Direction.SENT
                val row = view.findViewById<View>(if (sent) R.id.action_sent else R.id.action_received)
                val sub = view.findViewById<TextView>(if (sent) R.id.action_sent_sub else R.id.action_received_sub)
                val isUsual = settings.soundFor(d) == sound.id
                val default = SoundLibrary.defaultFor(d)
                view.findViewById<View>(if (sent) R.id.action_sent_check else R.id.action_received_check).visibility =
                    if (isUsual) View.VISIBLE else View.INVISIBLE
                sub.visibility = if (isUsual) View.VISIBLE else View.GONE
                sub.text = if (sound.id == default) "Default" else "Tap to go back to ${library.nameOf(default)}"
                row.contentDescription = "Play for ${label(d)}" + if (isUsual) ", selected. ${sub.text}" else ""
                row.setOnClickListener {
                    when {
                        !isUsual -> { setSound(d, sound.id); say("${sound.name} will play for ${label(d)}", anchor = view) }
                        sound.id != default -> {
                            setSound(d, default)
                            say("${cap(label(d))} is back to ${library.nameOf(default)}", anchor = view)
                        }
                        else -> say("${sound.name} is the default for ${label(d)}", anchor = view)
                    }
                    refresh(); render()
                }

                val rule = settings.ruleFor(sound.id, d)
                val minRow = view.findViewById<View>(if (sent) R.id.action_min_sent else R.id.action_min_received)
                val minSub = view.findViewById<TextView>(if (sent) R.id.action_min_sent_sub else R.id.action_min_received_sub)
                minSub.text = rule?.let { "${wholeRupees(it.min)} or more" } ?: "Off · set an amount"
                minRow.contentDescription = "Big ${label(d)}: ${minSub.text}"
                minRow.setOnClickListener { showMinDialog(sound, d) { refresh(); render() } }
            }
        }
        render()
        sheet.setOnDismissListener { SoundPlayer.stop(this) }
        sheet.setContentView(view)
        sheet.show()
    }

    /** "Built in · 1.3 s", "2.4 s". */
    private fun soundMeta(sound: SoundLibrary.Sound): String =
        listOfNotNull("Built in".takeIf { sound.builtin }, library.durationMs(sound.id)?.let { SoundLibrary.length(it) })
            .joinToString(" · ")

    /** "Plays for money sent, money received from ₹2,000", or null when the sound plays for nothing. */
    private fun usesText(id: String): String? {
        val uses = UpiParser.Direction.entries.mapNotNull { d ->
            when {
                settings.soundFor(d) == id -> label(d)
                else -> settings.ruleFor(id, d)?.let { "${label(d)} from ${wholeRupees(it.min)}" }
            }
        }
        return uses.takeIf { it.isNotEmpty() }?.let { "Plays for " + it.joinToString(", ") }
    }

    private fun showMinDialog(sound: SoundLibrary.Sound, direction: UpiParser.Direction, onDone: () -> Unit) {
        val current = settings.ruleFor(sound.id, direction)
        val (box, layout, field) = dialogField()
        layout.hint = "Minimum amount"
        layout.prefixText = "₹"
        layout.helperText = "${sound.name} plays instead of ${library.nameOf(settings.soundFor(direction))} " +
            "when ${label(direction)} is this much or more."
        field.inputType = InputType.TYPE_CLASS_NUMBER
        current?.let { field.setText(it.min.toString()) }
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle("Big ${label(direction)}")
            .setView(box)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
        if (current != null) builder.setNeutralButton("Turn off") { _, _ ->
            settings.setRule(sound.id, direction, null)
            onDone()
        }
        val dialog = builder.create()
        dialog.setOnShowListener {
            // Validate before closing, so a typo keeps the dialog and says what's wrong.
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val min = field.text?.toString()?.trim()?.toLongOrNull()
                if (min == null || min < 1 || min > AmountRule.MAX_MIN) {
                    layout.error = "Enter an amount from ₹1 to ${wholeRupees(AmountRule.MAX_MIN)}"
                    return@setOnClickListener
                }
                settings.setRule(sound.id, direction, min)
                dialog.dismiss()
                onDone()
            }
        }
        showWithKeyboard(dialog, field)
    }

    private fun showRename(sound: SoundLibrary.Sound) {
        val (box, layout, field) = dialogField()
        layout.hint = "Name"
        layout.counterMaxLength = SoundLibrary.MAX_NAME
        layout.isCounterEnabled = true
        field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        field.filters = arrayOf(android.text.InputFilter.LengthFilter(SoundLibrary.MAX_NAME))
        field.setText(sound.name)
        field.selectAll()
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Rename sound")
            .setView(box)
            .setPositiveButton("Rename", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = field.text?.toString().orEmpty()
                if (name.isBlank()) {
                    layout.error = "Enter a name"
                    return@setOnClickListener
                }
                try {
                    SoundPlayer.stop(this)
                    val newId = library.rename(sound.id, name)
                    settings.soundRenamed(sound.id, newId)
                    dialog.dismiss()
                    refresh()
                    say("Renamed to ${library.nameOf(newId)}")
                } catch (e: Exception) {
                    layout.error = e.message ?: "Couldn't rename it."
                }
            }
        }
        showWithKeyboard(dialog, field)
    }

    private fun confirmRemove(sound: SoundLibrary.Sound) {
        // Name what changes, so removing a sound in use is never a surprise.
        val effects = UpiParser.Direction.entries.filter { settings.soundFor(it) == sound.id }
            .map { "${cap(label(it))} goes back to ${library.nameOf(SoundLibrary.defaultFor(it))}." }
            .toMutableList()
        if (settings.amountRules.any { it.soundId == sound.id }) effects += "Its amount rules are removed."
        effects += "Your original file isn't touched."
        MaterialAlertDialogBuilder(this)
            .setTitle("Remove “${sound.name}”?")
            .setMessage(effects.joinToString("\n"))
            .setPositiveButton("Remove") { _, _ ->
                SoundPlayer.stop(this)
                library.delete(sound.id)
                settings.soundRemoved(sound.id)
                refresh()
                say("Removed ${sound.name}")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun dialogField(): Triple<View, TextInputLayout, TextInputEditText> {
        val box = layoutInflater.inflate(R.layout.dialog_field, null)
        val layout = box.findViewById<TextInputLayout>(R.id.field_layout)
        val field = box.findViewById<TextInputEditText>(R.id.field)
        field.doAfterTextChangedCompat { layout.error = null }
        return Triple(box, layout, field)
    }

    private fun TextInputEditText.doAfterTextChangedCompat(action: () -> Unit) =
        addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) = action()
        })

    private fun showWithKeyboard(dialog: androidx.appcompat.app.AlertDialog, field: View) {
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        field.requestFocus()
    }

    /**
     * Plays a sound from the settings screen. With [toggle], tapping the sound that is playing stops it.
     * Warns when the phone would keep it silent, so a quiet preview is never a mystery.
     */
    private fun preview(soundId: String, toggle: Boolean = true, anchor: View? = null) {
        if (toggle && SoundPlayer.isCurrent(soundId)) {
            SoundPlayer.stop(this)
            return
        }
        AudioCheck.muteReason(this, settings.playOnSilent)?.let { reason ->
            val fix = if (settings.playOnSilent) "" else " Turn on Play on silent to hear it anyway."
            say("Silent right now: $reason.$fix", long = true, anchor = anchor)
        }
        SoundPlayer.play(this, soundId, settings.playOnSilent)
    }

    private fun showVolumeSlider() {
        // Shows the system slider for the volume the app's sounds actually use.
        getSystemService(AudioManager::class.java).adjustStreamVolume(
            AudioCheck.stream(settings.playOnSilent), AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI
        )
    }

    private fun openAppSettings() {
        startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    @SuppressLint("BatteryLife") // Sideloaded app; Play Store policy does not apply.
    private fun askBatteryExemption() {
        val pm = getSystemService(PowerManager::class.java)
        val intent = if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } else {
            Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        }
        runCatching { startActivity(intent) }.onFailure { openAppSettings() }
    }

    // ---- Rendering ----

    private fun refresh() {
        // Volume keys pressed in this screen change the volume the sounds use, not media volume.
        val stream = AudioCheck.stream(settings.playOnSilent)
        volumeControlStream = stream
        val audio = getSystemService(AudioManager::class.java)
        val low = audio.getStreamVolume(stream) * 2 < audio.getStreamMaxVolume(stream)
        findViewById<TextView>(R.id.volume_text).apply {
            text = AudioCheck.volumeText(this@MainActivity, settings.playOnSilent).replaceFirstChar { it.uppercase() } +
                if (low) " · low" else ""
            setTextColor(getColor(if (low) R.color.warning else R.color.text_muted))
        }

        renderStatus()

        val rules = settings.amountRules
        for (direction in UpiParser.Direction.entries) {
            val usual = settings.soundFor(direction)
            val mine = rules.filter { it.direction == direction && it.soundId != usual }.sortedBy { it.min }
            val sub = library.nameOf(usual) + when (mine.size) {
                0 -> ""
                1 -> " · ${library.nameOf(mine[0].soundId)} from ${wholeRupees(mine[0].min)}"
                else -> " · ${mine.size} amount rules"
            }
            eventRow(direction).findViewById<TextView>(R.id.event_sound).text = sub
            eventRow(direction).contentDescription = "${cap(label(direction))}, sound $sub. Change sound"
        }

        val unrestricted = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        findViewById<TextView>(R.id.battery_text).text =
            if (unrestricted) "Unrestricted" else "Optimized. Tap to lift it if sounds go missing"

        renderSoundList()
        renderLog()
    }

    /** The status line under the title, and the alert card with its one fix. */
    private fun renderStatus() {
        val hasSms = ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val muted = if (hasSms && settings.enabled) AudioCheck.muteReason(this, settings.playOnSilent) else null
        val dot = findViewById<ImageView>(R.id.status_dot)
        val status = findViewById<TextView>(R.id.status_text)
        val (text, color) = when {
            !hasSms -> "SMS access is off" to R.color.warning
            !settings.enabled -> "Paused" to R.color.text_muted
            muted != null -> "Listening, but sounds are silent" to R.color.warning
            else -> "Listening for UPI payments" to R.color.primary
        }
        status.text = text
        dot.imageTintList = ColorStateList.valueOf(getColor(color))

        val alert = findViewById<View>(R.id.alert)
        val action = findViewById<MaterialButton>(R.id.alert_action)
        fun show(title: String, body: String, actionText: String?, onAction: () -> Unit) {
            alert.visibility = View.VISIBLE
            findViewById<TextView>(R.id.alert_title).text = title
            findViewById<TextView>(R.id.alert_text).text = body
            action.visibility = if (actionText == null) View.GONE else View.VISIBLE
            action.text = actionText
            action.setOnClickListener { onAction() }
        }
        when {
            !hasSms -> show(
                "Allow SMS access",
                "The app needs to see incoming bank SMS to know when you pay. It never reads your inbox.",
                "Allow SMS access",
            ) { requestSms.launch(Manifest.permission.RECEIVE_SMS) }
            muted != null && !settings.playOnSilent -> show(
                "Sounds are silent right now",
                "${sentence(muted)} Turn on Play on silent to hear payments anyway.",
                "Play on silent",
            ) { silentSwitch.isChecked = true }
            muted != null -> show(
                "Sounds are silent right now",
                sentence(muted),
                if (muted.contains("volume")) "Adjust volume" else null,
            ) { showVolumeSlider() }
            else -> alert.visibility = View.GONE
        }
    }

    private fun renderSoundList() {
        val list = findViewById<LinearLayout>(R.id.sound_list)
        list.removeAllViews()
        val sounds = library.all()
        sounds.forEachIndexed { i, sound ->
            if (i > 0) list.addView(divider(list))
            val row = layoutInflater.inflate(R.layout.row_sound, list, false)
            row.findViewById<TextView>(R.id.sound_name).text = sound.name
            val sub = listOf(soundMeta(sound), usesText(sound.id)).filter { !it.isNullOrEmpty() }.joinToString(" · ")
            row.findViewById<TextView>(R.id.sound_sub).apply {
                visibility = if (sub.isEmpty()) View.GONE else View.VISIBLE
                text = sub
            }
            row.findViewById<MaterialButton>(R.id.sound_play).apply {
                contentDescription = "Play or stop ${sound.name}"
                setOnClickListener { preview(sound.id) }
            }
            row.background = ContextCompat.getDrawable(this, selectableBackground())
            row.contentDescription = "${sound.name}. $sub. Options"
            row.setOnClickListener { showSoundActions(sound) }
            list.addView(row)
        }
    }

    private fun renderLog() {
        val list = findViewById<LinearLayout>(R.id.log_list)
        list.removeAllViews()
        val all = settings.log()
        findViewById<View>(R.id.log_empty).visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        findViewById<View>(R.id.clear_log).visibility = if (all.isEmpty()) View.GONE else View.VISIBLE
        // The latest few answer "did my last payment play?"; the rest are one tap away.
        val entries = if (showAllLog) all else all.take(RECENT_SHOWN)
        val more = findViewById<TextView>(R.id.log_more)
        val hidden = all.size - RECENT_SHOWN
        more.visibility = if (hidden > 0) View.VISIBLE else View.GONE
        findViewById<View>(R.id.log_more_divider).visibility = more.visibility
        more.text = if (showAllLog) "Show less" else "Show $hidden more"
        more.setOnClickListener { showAllLog = !showAllLog; renderLog() }
        entries.forEachIndexed { i, e ->
            if (i > 0) list.addView(divider(list))
            val row = layoutInflater.inflate(R.layout.row_log, list, false)
            val dir = if (e.direction == "SENT") "Sent" else "Received"
            val title = dir + (e.amount?.let { " " + rupees(it) } ?: "")
            val color = when (e.outcome()) {
                Settings.LogEntry.Outcome.PLAYED -> R.color.primary
                Settings.LogEntry.Outcome.SILENT, Settings.LogEntry.Outcome.FAILED -> R.color.warning
                Settings.LogEntry.Outcome.SKIPPED, Settings.LogEntry.Outcome.PENDING -> R.color.text_muted
            }
            // The outcome is written out in the second line, so the dot's colour is never the only signal.
            // Outcome first, as it's what the row is for; the full note is in the screen-reader description.
            val sub = "${e.summary()} · ${e.sender ?: "unknown sender"}"
            val time = DateFormat.format(if (DateUtils.isToday(e.at)) "h:mm a" else "d MMM", Date(e.at)).toString()
            row.findViewById<ImageView>(R.id.log_dot).imageTintList = ColorStateList.valueOf(getColor(color))
            row.findViewById<TextView>(R.id.log_title).text = title
            row.findViewById<TextView>(R.id.log_sub).apply {
                text = sub
                if (e.outcome() == Settings.LogEntry.Outcome.SILENT) setTextColor(getColor(R.color.warning))
            }
            row.findViewById<TextView>(R.id.log_time).text = time
            ViewCompat.setScreenReaderFocusable(row, true)
            row.contentDescription =
                "$title, ${DateFormat.format("d MMM, h:mm a", Date(e.at))}. ${e.note.replaceFirstChar { it.uppercase() }}. From ${e.sender ?: "an unknown sender"}"
            list.addView(row)
        }
    }

    // ---- Helpers ----

    private fun divider(parent: LinearLayout): View =
        LayoutInflater.from(this).inflate(R.layout.divider, parent, false)

    private fun selectableBackground(): Int {
        val attrs = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
        return attrs.getResourceId(0, 0).also { attrs.recycle() }
    }

    /** "1200.00" → "₹1,200.00", Indian digit grouping (₹1,00,000.00 for a lakh). */
    private fun rupees(amount: String): String =
        amount.replace(",", "").toBigDecimalOrNull()?.let {
            "₹" + java.text.NumberFormat.getNumberInstance(java.util.Locale("en", "IN")).apply {
                minimumFractionDigits = 2; maximumFractionDigits = 2
            }.format(it)
        } ?: "₹$amount"

    /** 2000 → "₹2,000". */
    private fun wholeRupees(amount: Long): String =
        "₹" + java.text.NumberFormat.getNumberInstance(java.util.Locale("en", "IN")).format(amount)

    private fun cap(text: String) = text.replaceFirstChar { it.uppercase() }

    private fun sentence(reason: String) = reason.replaceFirstChar { it.uppercase() } + "."

    private fun label(direction: UpiParser.Direction) =
        if (direction == UpiParser.Direction.SENT) "money sent" else "money received"

    private fun setSound(direction: UpiParser.Direction, id: String) {
        if (direction == UpiParser.Direction.SENT) settings.sentSound = id else settings.receivedSound = id
    }

    /** A compact pill message near the bottom (Pulse's toast). */
    private fun say(text: String, long: Boolean = false, anchor: View? = null) {
        // From a sheet, anchor to the sheet's own view so the message shows above it, not behind it.
        // Long messages explain a problem and its fix, so they stay up long enough to read twice.
        Snackbar.make(anchor ?: findViewById(R.id.root), text, if (long) 6_000 else Snackbar.LENGTH_SHORT).apply {
            view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)?.maxLines = 6
        }.show()
    }
}

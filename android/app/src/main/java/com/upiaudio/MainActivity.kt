package com.upiaudio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import java.util.Date
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private companion object {
        const val PLAY_ON_SILENT = "Play even when phone is on silent"
    }

    private lateinit var settings: Settings
    private lateinit var library: SoundLibrary

    private val requestSms = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECEIVE_SMS)) {
            // Android won't show the dialog again (denied twice, or blocked as a restricted setting for a
            // sideloaded app), so the button would do nothing. Send the user to where they can allow it.
            Toast.makeText(
                this,
                "Allow SMS under Permissions. If it's blocked: tap ⋮ (top right) → Allow restricted settings first.",
                Toast.LENGTH_LONG
            ).show()
            openAppSettings()
        }
        refresh()
    }

    /** Set while the user is adding a sound from an event's "Choose sound" list, so the new sound is selected for it. */
    private var addingFor: UpiParser.Direction? = null

    /** Copies picked files off the main thread: a cloud file downloads while it is read. */
    private val importer = Executors.newSingleThreadExecutor()

    private val pickSounds = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val target = addingFor
        addingFor = null
        if (uris.isEmpty()) return@registerForActivityResult
        Toast.makeText(this, "Adding…", Toast.LENGTH_SHORT).show()
        importer.execute {
            var lastAdded: String? = null
            var added = 0
            val errors = mutableListOf<String>()
            for (uri in uris) {
                try {
                    lastAdded = library.import(uri); added++
                } catch (e: Exception) {
                    errors += e.message ?: "Could not add that file"
                }
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                errors.forEach { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
                onImported(lastAdded, added, target)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        importer.shutdown()
    }

    private fun onImported(lastAdded: String?, added: Int, target: UpiParser.Direction?) {
        if (lastAdded != null) {
            if (target != null) {
                setSound(target, lastAdded)
                Toast.makeText(this, "\"${library.nameOf(lastAdded)}\" will play for ${label(target)}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Added $added sound${if (added > 1) "s" else ""}", Toast.LENGTH_SHORT).show()
            }
        }
        refresh()
    }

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
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        findViewById<MaterialSwitch>(R.id.master_switch).apply {
            isChecked = settings.enabled
            setOnCheckedChangeListener { _, on -> settings.enabled = on; refresh() }
        }
        findViewById<MaterialButton>(R.id.grant_button).setOnClickListener {
            requestSms.launch(Manifest.permission.RECEIVE_SMS)
        }

        bindSlot(R.id.slot_sent, UpiParser.Direction.SENT, "Money sent")
        bindSlot(R.id.slot_received, UpiParser.Direction.RECEIVED, "Money received")

        findViewById<MaterialButton>(R.id.add_sound).setOnClickListener {
            pickSounds.launch(arrayOf("audio/*"))
        }

        findViewById<MaterialSwitch>(R.id.silent_switch).apply {
            isChecked = settings.playOnSilent
            setOnCheckedChangeListener { _, on -> settings.playOnSilent = on; refresh() }
        }
        findViewById<MaterialSwitch>(R.id.louder_switch).apply {
            isChecked = settings.louder
            setOnCheckedChangeListener { _, on -> settings.louder = on }
        }
        findViewById<MaterialButton>(R.id.volume_button).setOnClickListener {
            // Shows the system slider for the volume the app's sounds actually use.
            getSystemService(AudioManager::class.java).adjustStreamVolume(
                AudioCheck.stream(settings.playOnSilent), AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI
            )
        }
        findViewById<MaterialSwitch>(R.id.bank_switch).apply {
            isChecked = settings.bankSendersOnly
            setOnCheckedChangeListener { _, on -> settings.bankSendersOnly = on }
        }

        findViewById<MaterialButton>(R.id.battery_button).setOnClickListener { askBatteryExemption() }
        findViewById<MaterialButton>(R.id.app_settings_button).setOnClickListener { openAppSettings() }

        val testInput = findViewById<TextInputEditText>(R.id.test_input)
        testInput.setText(
            "Sent Rs.150.00 From HDFC Bank A/C *1234 To CHAI POINT On 20/12/26 Ref 634512345678 " +
                "Not You? Call 18002586161/SMS BLOCK UPI to 7308080808"
        )
        findViewById<MaterialButton>(R.id.test_button).setOnClickListener { runTest(testInput.text.toString()) }

        findViewById<MaterialButton>(R.id.clear_log).setOnClickListener { settings.clearLog(); refresh() }
    }

    // Keeps the volume line current while the user changes volume with the keys or the slider.
    private val volumeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    override fun onResume() {
        super.onResume()
        contentResolver.registerContentObserver(AndroidSettings.System.CONTENT_URI, true, volumeObserver)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        contentResolver.unregisterContentObserver(volumeObserver)
        SoundPlayer.stop(this)
    }

    private fun bindSlot(slotId: Int, direction: UpiParser.Direction, title: String) {
        val slot = findViewById<View>(slotId)
        slot.findViewById<MaterialSwitch>(R.id.slot_switch).apply {
            text = title
            isChecked = settings.isEnabled(direction)
            setOnCheckedChangeListener { _, on ->
                if (direction == UpiParser.Direction.SENT) settings.sentEnabled = on else settings.receivedEnabled = on
            }
        }
        slot.findViewById<MaterialButton>(R.id.slot_change).setOnClickListener { chooseSound(direction) }
        slot.findViewById<MaterialButton>(R.id.slot_play).setOnClickListener {
            preview(settings.soundFor(direction))
        }
    }

    private fun chooseSound(direction: UpiParser.Direction) {
        val sounds = library.all()
        val names = sounds.map { it.name }.toTypedArray() + "+ Add a new sound…"
        val current = sounds.indexOfFirst { it.id == settings.soundFor(direction) }
        MaterialAlertDialogBuilder(this)
            .setTitle("Sound for ${label(direction)}")
            .setSingleChoiceItems(names, current) { dialog, which ->
                if (which == sounds.size) {
                    addingFor = direction
                    pickSounds.launch(arrayOf("audio/*"))
                } else {
                    val id = sounds[which].id
                    setSound(direction, id)
                    preview(id, toggle = false)
                }
                dialog.dismiss()
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun label(direction: UpiParser.Direction) =
        if (direction == UpiParser.Direction.SENT) "money sent" else "money received"

    private fun setSound(direction: UpiParser.Direction, id: String) {
        if (direction == UpiParser.Direction.SENT) settings.sentSound = id else settings.receivedSound = id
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

    private fun runTest(text: String) {
        val out = findViewById<TextView>(R.id.test_result)
        // The pasted text has no sender, so pretend it came from a bank ID.
        when (val r = UpiParser.parse("VM-BANK", text, bankSendersOnly = false)) {
            is UpiParser.Result.NoMatch -> out.text = "✗ Not detected: ${r.reason}"
            is UpiParser.Result.Match -> {
                val what = if (r.txn.direction == UpiParser.Direction.SENT) "Money sent" else "Money received"
                val amount = r.txn.amount?.let { " · ₹$it" } ?: ""
                if (settings.isEnabled(r.txn.direction)) {
                    out.text = "✓ Detected: $what$amount. Playing its sound."
                    preview(settings.soundFor(r.txn.direction), toggle = false)
                } else {
                    out.text = "✓ Detected: $what$amount, but \"$what\" is switched off above."
                }
            }
        }
    }

    /**
     * Plays a sound from the settings screen. With [toggle], tapping the sound that is playing stops it.
     * Warns when the phone would keep it silent, so a quiet preview is never a mystery.
     */
    private fun preview(soundId: String, toggle: Boolean = true) {
        if (toggle && SoundPlayer.isCurrent(soundId)) {
            SoundPlayer.stop(this)
            return
        }
        AudioCheck.muteReason(this, settings.playOnSilent)?.let { reason ->
            Toast.makeText(this, "Silent right now: $reason. Turn on \"$PLAY_ON_SILENT\" to hear it anyway.", Toast.LENGTH_LONG).show()
        }
        SoundPlayer.play(this, soundId, settings.playOnSilent)
    }

    private fun refresh() {
        // Volume keys pressed in this screen change the volume the sounds use, not media volume.
        volumeControlStream = AudioCheck.stream(settings.playOnSilent)
        val audio = getSystemService(AudioManager::class.java)
        val stream = AudioCheck.stream(settings.playOnSilent)
        val low = audio.getStreamVolume(stream) * 2 < audio.getStreamMaxVolume(stream)
        findViewById<TextView>(R.id.volume_text).text =
            "Plays at ${AudioCheck.volumeText(this, settings.playOnSilent)}" + if (low) ", which is low" else ""
        val hasSms = ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) ==
            PackageManager.PERMISSION_GRANTED
        findViewById<MaterialButton>(R.id.grant_button).visibility = if (hasSms) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.status_text).text = when {
            !hasSms -> "⚠ SMS access is off. Nothing will play until you allow it."
            !settings.enabled -> "Paused. Switch on to start listening."
            else -> AudioCheck.muteReason(this, settings.playOnSilent)?.let {
                "⚠ Ready, but sounds are silent right now: $it. Turn on \"$PLAY_ON_SILENT\" below to hear them anyway."
            } ?: "Ready. You can close the app; it wakes up only when an SMS arrives."
        }

        for ((slotId, dir) in listOf(R.id.slot_sent to UpiParser.Direction.SENT, R.id.slot_received to UpiParser.Direction.RECEIVED)) {
            findViewById<View>(slotId).findViewById<TextView>(R.id.slot_sound_name).text =
                "Sound: ${library.nameOf(settings.soundFor(dir))}"
        }

        val pm = getSystemService(PowerManager::class.java)
        val unrestricted = pm.isIgnoringBatteryOptimizations(packageName)
        findViewById<TextView>(R.id.battery_text).text =
            if (unrestricted) "✓ Battery: unrestricted." else "Battery: optimized. Most phones are fine, but if sounds go missing, lift the restriction."
        findViewById<MaterialButton>(R.id.battery_button).text =
            if (unrestricted) "Battery settings" else "Don't restrict battery"

        renderSoundList()
        renderLog()
    }

    private fun renderSoundList() {
        val list = findViewById<LinearLayout>(R.id.sound_list)
        list.removeAllViews()
        val inUse = setOf(settings.sentSound, settings.receivedSound)
        for (sound in library.all()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(TextView(this).apply {
                text = sound.name + if (sound.id in inUse) "  •  in use" else ""
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(iconButton(R.drawable.ic_play, "Play or stop ${sound.name}") {
                preview(sound.id)
            })
            if (!sound.builtin) {
                row.addView(iconButton(R.drawable.ic_delete, "Delete ${sound.name}") { confirmDelete(sound) })
            }
            list.addView(row)
        }
    }

    private fun confirmDelete(sound: SoundLibrary.Sound) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete \"${sound.name}\"?")
            .setMessage("Removes the app's copy. Your original file is not touched.")
            .setPositiveButton("Delete") { _, _ ->
                SoundPlayer.stop(this)
                library.delete(sound.id)
                if (settings.sentSound == sound.id) settings.sentSound = SoundLibrary.BUILTIN_FAAAH
                if (settings.receivedSound == sound.id) settings.receivedSound = SoundLibrary.BUILTIN_CHIME
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun iconButton(icon: Int, label: String, onClick: () -> Unit) =
        MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(icon)
            contentDescription = label
            setOnClickListener { onClick() }
        }

    private fun renderLog() {
        val entries = settings.log()
        findViewById<TextView>(R.id.log_text).text = if (entries.isEmpty()) {
            "Nothing yet. Detected payments show up here."
        } else {
            entries.joinToString("\n") { e ->
                val time = DateFormat.format("d MMM, h:mm a", Date(e.at))
                val dir = if (e.direction == "SENT") "Sent" else "Received"
                val amount = e.amount?.let { " ₹$it" } ?: ""
                val fix = if (e.note.startsWith("silent:")) " → turn on \"$PLAY_ON_SILENT\"" else ""
                "$time · $dir$amount · ${e.sender ?: "?"} · ${e.note}$fix"
            }
        }
    }
}

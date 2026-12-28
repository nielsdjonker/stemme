package com.stemme.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.stemme.app.asr.ModelManager
import com.stemme.app.asr.Transcriber
import com.stemme.app.ui.SelectableTextView
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var transcriptView: SelectableTextView
    private lateinit var statusView: TextView
    private lateinit var recordButton: FloatingActionButton
    private lateinit var recordRing: View
    private lateinit var scrollView: ScrollView
    private lateinit var languageGroup: MaterialButtonToggleGroup
    private lateinit var translateBar: View
    private lateinit var selectedWordText: TextView
    private lateinit var translateButton: com.google.android.material.button.MaterialButton

    private lateinit var modelManager: ModelManager
    private lateinit var translator: com.stemme.app.translate.WordTranslator

    private var transcriber: Transcriber? = null
    private var isRecording = false
    private var isDownloading = false
    private var pulseAnimator: android.animation.ObjectAnimator? = null

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startRecording()
            else showStatus(getString(R.string.permission_denied))
        }

    private val createDocument =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) writeTranscript(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        transcriptView = findViewById(R.id.transcript)
        statusView = findViewById(R.id.status)
        recordButton = findViewById(R.id.recordButton)
        recordRing = findViewById(R.id.recordRing)
        scrollView = findViewById(R.id.scrollView)
        languageGroup = findViewById(R.id.languageGroup)
        translateBar = findViewById(R.id.translateBar)
        selectedWordText = findViewById(R.id.selectedWordText)
        translateButton = findViewById(R.id.translateButton)

        // Android 15 draws edge-to-edge; pad the content below the system bars.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        modelManager = ModelManager(this)
        translator = com.stemme.app.translate.WordTranslator()

        recordButton.setOnClickListener { onRecordClicked() }

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_save -> {
                    onSave()
                    true
                }
                R.id.action_clear -> {
                    onClear()
                    true
                }
                R.id.action_model -> {
                    showModelChooser()
                    true
                }
                else -> false
            }
        }

        languageGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val code = if (checkedId == R.id.btnNorwegian) "no" else "en"
            transcriber?.languageCode = code
        }

        setupSelectionTranslation()

        translateButton.setOnClickListener {
            translateSelection(selectedWordText.text.toString())
        }
        transcriptView.onSelectionChanged = { start, end ->
            val text = transcriptView.text
            if (start in 0..end && end <= text.length && end > start) {
                val selected = text.subSequence(start, end).toString().trim()
                if (selected.isNotEmpty()) {
                    selectedWordText.text = selected
                    translateBar.visibility = View.VISIBLE
                } else {
                    translateBar.visibility = View.GONE
                }
            } else {
                translateBar.visibility = View.GONE
            }
        }

        if (savedInstanceState == null) {
            showStatus(getString(R.string.status_ready))
        }
    }

    override fun onStop() {
        super.onStop()
        if (isRecording) stopRecording()
    }

    override fun onDestroy() {
        super.onDestroy()
        translator.close()
    }

    private fun onRecordClicked() {
        when {
            isDownloading -> Unit
            isRecording -> stopRecording()
            !modelManager.isReady() -> downloadModelAndRecord()
            else -> requestPermissionAndRecord()
        }
    }

    private fun requestPermissionAndRecord() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startRecording()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun downloadModelAndRecord() {
        isDownloading = true
        recordButton.isEnabled = false
        lifecycleScope.launch {
            try {
                modelManager.ensure { progress ->
                    runOnUiThread {
                        showStatus(getString(R.string.status_downloading, progress))
                    }
                }
                showStatus(getString(R.string.status_model_ready))
                requestPermissionAndRecord()
            } catch (e: Exception) {
                showStatus(getString(R.string.status_download_failed))
                snack(getString(R.string.status_download_failed))
            } finally {
                isDownloading = false
                recordButton.isEnabled = true
            }
        }
    }

    private fun startRecording() {
        if (isRecording) return
        val languageCode =
            if (languageGroup.checkedButtonId == R.id.btnEnglish) "en" else "no"
        val t = Transcriber(
            onTranscript = { text -> runOnUiThread { renderTranscript(text) } },
            onStatus = { status ->
                runOnUiThread {
                    showStatus(
                        getString(
                            when (status) {
                                Transcriber.Status.LISTENING -> R.string.status_listening
                                Transcriber.Status.TRANSCRIBING -> R.string.status_transcribing
                            }
                        )
                    )
                }
            },
        ).apply { this.languageCode = languageCode }

        lifecycleScope.launch {
            try {
                recordButton.isEnabled = false
                showStatus(getString(R.string.status_loading_model))
                t.start(modelManager.modelFile.absolutePath)
                transcriber = t
                setRecordingUi(true)
            } catch (e: Exception) {
                showStatus(getString(R.string.status_error))
                snack(e.message ?: getString(R.string.status_error))
            } finally {
                recordButton.isEnabled = true
            }
        }
    }

    private fun stopRecording() {
        transcriber?.stop()
        transcriber = null
        setRecordingUi(false)
        showStatus(getString(R.string.status_paused))
    }

    private fun setRecordingUi(recording: Boolean) {
        isRecording = recording
        recordButton.setImageResource(if (recording) R.drawable.ic_stop else R.drawable.ic_mic)
        recordButton.contentDescription =
            getString(if (recording) R.string.action_stop else R.string.action_start)
        if (recording) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            startPulse()
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            stopPulse()
        }
    }

    private fun startPulse() {
        recordRing.alpha = 0.7f
        pulseAnimator = android.animation.ObjectAnimator.ofFloat(recordRing, View.ALPHA, 0.7f, 0.1f).apply {
            duration = 900
            repeatCount = android.animation.ObjectAnimator.INFINITE
            repeatMode = android.animation.ObjectAnimator.REVERSE
            start()
        }
    }

    private fun stopPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        recordRing.alpha = 0f
    }

    private fun renderTranscript(text: String) {
        transcriptView.text = text
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun showStatus(text: String) {
        statusView.text = text
    }

    private fun onSave() {
        val text = transcriber?.currentText() ?: transcriptView.text.toString()
        if (text.isBlank()) {
            snack(getString(R.string.nothing_to_save))
            return
        }
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd-HH-mm", java.util.Locale.US)
            .format(java.util.Date())
        createDocument.launch("transcript-$stamp.txt")
    }

    private fun writeTranscript(uri: Uri) {
        val text = transcriber?.currentText() ?: transcriptView.text.toString()
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
            snack(getString(R.string.saved))
        } catch (e: Exception) {
            snack(getString(R.string.save_failed))
        }
    }

    private fun onClear() {
        if ((transcriber?.currentText() ?: transcriptView.text.toString()).isBlank()) return
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.clear_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.clear) { _, _ ->
                transcriber?.clear()
                renderTranscript("")
            }
            .show()
    }

    private fun showModelChooser() {
        val models = ModelManager.MODELS
        val labels = models.map { "${it.label} (${it.approxMb} MB)" }.toTypedArray()
        val checked = models.indexOf(modelManager.selected)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.speech_model)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                modelManager.selected = models[which]
                dialog.dismiss()
                showStatus(getString(R.string.model_selected, models[which].label))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun setupSelectionTranslation() {
        transcriptView.customSelectionActionModeCallback = object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean = true

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                // The platform rebuilds this menu, so add our item every time.
                menu.removeItem(MENU_TRANSLATE)
                menu.add(Menu.NONE, MENU_TRANSLATE, 100, getString(R.string.translate))
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                return true
            }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                if (item.itemId == MENU_TRANSLATE) {
                    val start = transcriptView.selectionStart
                    val end = transcriptView.selectionEnd
                    if (start >= 0 && end > start) {
                        translateSelection(transcriptView.text.subSequence(start, end).toString())
                    }
                    mode.finish()
                    return true
                }
                return false
            }

            override fun onDestroyActionMode(mode: ActionMode) {}
        }
    }

    private fun translateSelection(text: String) {
        val selected = text.trim()
        if (selected.isEmpty()) return
        val isNorwegian = languageGroup.checkedButtonId != R.id.btnEnglish
        val source = if (isNorwegian) "no" else "en"
        val target = if (isNorwegian) "en" else "no"
        translator.translate(
            selected, source, target,
            onResult = { result -> runOnUiThread { showTranslationDialog(selected, result) } },
            onError = { e -> runOnUiThread { snack(getString(R.string.translate_failed)) } },
        )
    }

    private fun showTranslationDialog(original: String, translated: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.translation_title)
            .setMessage("$original\n\n\u2192 $translated")
            .setPositiveButton(R.string.copy) { _, _ ->
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("translation", translated))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun snack(message: String) {
        Snackbar.make(findViewById(R.id.root), message, Snackbar.LENGTH_SHORT).show()
    }

    companion object {
        private const val MENU_TRANSLATE = 0x5E001
    }
}

package com.jarvis.hud

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.jarvis.hud.ai.AiClient
import com.jarvis.hud.ai.CommandProcessor
import com.jarvis.hud.ai.DeviceActions
import com.jarvis.hud.ai.SpecialUiAction
import com.jarvis.hud.data.ChatMessage
import com.jarvis.hud.data.JarvisStore
import com.jarvis.hud.databinding.ActivityMainBinding
import com.jarvis.hud.service.FloatingOverlayService
import com.jarvis.hud.ui.ArcReactorView
import com.jarvis.hud.ui.ChatAdapter
import com.jarvis.hud.ui.MemoryActivity
import com.jarvis.hud.ui.SettingsActivity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var store: JarvisStore
    private lateinit var device: DeviceActions
    private lateinit var processor: CommandProcessor
    private lateinit var aiClient: AiClient
    private lateinit var chatAdapter: ChatAdapter

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var isListening = false

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            appendKiyaraMessage(
                "आवाज़ से बात करने के लिए माइक्रोफोन अनुमति (Microphone permission) आवश्यक है।",
                tag = "PERMISSION"
            )
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val result = device.openCamera()
            appendKiyaraMessage(result, tag = "CAMERA", speak = true)
        } else {
            appendKiyaraMessage(
                "Camera permission नहीं दी गई, इसलिए कैमरा नहीं खोला गया।",
                tag = "PERMISSION",
                speak = true
            )
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional notification access for reminders */ }

    private val screenAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            appendKiyaraMessage(
                "Screen Access की अनुमति मिल गई है। सुरक्षा के लिए Kiyara इसे बैकग्राउंड में रिकॉर्ड नहीं करेगी—जब आप चाहें तब ही स्क्रीन एक्सेस उपयोग होगा।",
                tag = "SCREEN OK",
                speak = true
            )
        } else {
            appendKiyaraMessage(
                "Screen Access रद्द कर दिया गया। कोई स्क्रीन डेटा कैप्चर नहीं किया गया।",
                tag = "PERMISSION",
                speak = true
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        store = JarvisStore(this)
        device = DeviceActions(this)
        processor = CommandProcessor(store, device)
        aiClient = AiClient()

        setupChatList()
        setupSpeechAndTts()
        bindUi()
        requestNotificationPermissionIfNeeded()

        if (store.getMessages().isEmpty()) {
            val name = store.loadConfig().userName
            appendKiyaraMessage(
                "नमस्ते $name! मैं Kiyara हूँ — आपकी हिन्दी और English AI Voice Assistant।\n" +
                    "बोलने के लिए Arc Reactor या Mic दबाएँ। मदद के लिए \"commands\" या \"मदद\" लिखें।",
                tag = "ONLINE",
                speak = false
            )
        }

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        updateTelemetryAndMode()
        applyTtsVoiceSettings()
        val stored = store.getMessages()
        if (stored.size != chatAdapter.itemCount) {
            chatAdapter.replaceAll(stored)
            scrollToBottom()
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun setupChatList() {
        val history = store.getMessages()
        chatAdapter = ChatAdapter(history)
        binding.rvChat.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.rvChat.adapter = chatAdapter
        scrollToBottom()
    }

    private fun setupSpeechAndTts() {
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                        setHudState(ArcReactorView.State.LISTENING, R.string.status_listening)
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        binding.arcReactor.audioLevel = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        isListening = false
                        binding.arcReactor.audioLevel = 0f
                        setHudState(ArcReactorView.State.PROCESSING, R.string.status_processing)
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        binding.arcReactor.audioLevel = 0f
                        setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "आवाज़ साफ नहीं आई, कृपया फिर से बोलें।"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "कोई आवाज़ सुनाई नहीं दी।"
                            SpeechRecognizer.ERROR_AUDIO -> "माइक्रोफोन में समस्या आई।"
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Speech recognition के लिए इंटरनेट कनेक्शन जाँचें।"
                            else -> null
                        }
                        if (msg != null) {
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        binding.arcReactor.audioLevel = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            handleUserInput(text)
                        } else {
                            setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }
    }

    private fun bindUi() {
        binding.arcReactor.setOnClickListener { toggleVoiceInput() }
        binding.btnMic.setOnClickListener { toggleVoiceInput() }

        binding.btnSend.setOnClickListener {
            submitTypedInput()
        }
        binding.etInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitTypedInput()
                true
            } else {
                false
            }
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.btnMemory.setOnClickListener {
            startActivity(Intent(this, MemoryActivity::class.java))
        }
        binding.btnOverlay.setOnClickListener { toggleOverlayBubble() }

        // Quick action chips
        binding.chipCamera.setOnClickListener { handleUserInput("camera kholo") }
        binding.chipSettings.setOnClickListener { handleUserInput("settings kholo") }
        binding.chipLight.setOnClickListener { handleUserInput("flashlight") }
        binding.chipBattery.setOnClickListener { handleUserInput("battery status") }
        binding.chipTimer.setOnClickListener { handleUserInput("5 minute ka timer lagao") }
        binding.chipTime.setOnClickListener { handleUserInput("what time is it") }
        binding.chipHelp.setOnClickListener { handleUserInput("commands") }
    }

    private fun submitTypedInput() {
        val text = binding.etInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        binding.etInput.setText("")
        handleUserInput(text)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == ACTION_VOICE) {
            binding.root.postDelayed({ toggleVoiceInput() }, 300L)
        }
    }

    private fun toggleVoiceInput() {
        if (isListening) {
            speechRecognizer?.stopListening()
            isListening = false
            setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
            return
        }

        tts?.stop()

        val hasAudio = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasAudio) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        startListening()
    }

    private fun startListening() {
        val recognizer = speechRecognizer
        if (recognizer == null) {
            Toast.makeText(this, "इस फ़ोन पर Speech Recognition उपलब्ध नहीं है।", Toast.LENGTH_LONG).show()
            return
        }
        val lang = store.loadConfig().voiceLanguage.ifBlank { "hi-IN" }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "बोलिए, Kiyara सुन रही है...")
        }
        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            Toast.makeText(this, "वॉइस शुरू नहीं हो पाया: ${it.message}", Toast.LENGTH_SHORT).show()
            setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
        }
    }

    private fun handleUserInput(text: String) {
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            fromUser = true,
            text = text,
            timestamp = System.currentTimeMillis()
        )
        store.addMessage(userMsg)
        chatAdapter.append(userMsg)
        scrollToBottom()

        setHudState(ArcReactorView.State.PROCESSING, R.string.status_processing)

        // 1) Try fast offline Hindi/Hinglish/English command processor first
        val localResult = processor.tryLocalCommand(text)
        if (localResult != null) {
            appendKiyaraMessage(localResult.reply, tag = localResult.tag, speak = true)
            handleSpecialAction(localResult.specialAction)
            updateTelemetryAndMode()
            return
        }

        // 2) Otherwise query configured Cloud AI (if ready)
        val cfg = store.loadConfig()
        if (!cfg.isCloudReady()) {
            val fallback = processor.offlineFallbackReply()
            appendKiyaraMessage(fallback.reply, tag = fallback.tag, speak = true)
            return
        }

        lifecycleScope.launch {
            val history = store.getMessages().dropLast(1)
            val result = aiClient.sendMessage(
                config = cfg,
                userText = text,
                history = history,
                memories = store.getMemories(),
                notes = store.getNotes(),
                batterySummary = device.getBatterySummary()
            )
            result.onSuccess { rawReply ->
                val processed = processor.processAiResponse(rawReply)
                appendKiyaraMessage(processed.reply, tag = processed.tag, speak = true)
                handleSpecialAction(processed.specialAction)
            }.onFailure { err ->
                appendKiyaraMessage(
                    "AI से जुड़ने में समस्या आई: ${err.message ?: "unknown error"}",
                    tag = "ERROR",
                    speak = false
                )
            }
            updateTelemetryAndMode()
        }
    }

    private fun handleSpecialAction(action: SpecialUiAction) {
        when (action) {
            SpecialUiAction.REQUEST_CAMERA_PERMISSION -> {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
            SpecialUiAction.REQUEST_SCREEN_ACCESS -> {
                val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenAccessLauncher.launch(mpm.createScreenCaptureIntent())
            }
            SpecialUiAction.NONE -> Unit
        }
    }

    private fun appendKiyaraMessage(text: String, tag: String, speak: Boolean = true) {
        val msg = ChatMessage(
            id = UUID.randomUUID().toString(),
            fromUser = false,
            text = text,
            timestamp = System.currentTimeMillis(),
            tag = tag
        )
        store.addMessage(msg)
        chatAdapter.append(msg)
        scrollToBottom()

        if (speak && store.loadConfig().autoSpeak && isTtsReady) {
            speakText(text)
        } else {
            setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
        }
    }

    private fun speakText(rawText: String) {
        val cleaned = rawText
            .replace(Regex("[*_`#•]"), "")
            .replace(Regex("\\[.*?]"), "")
            .trim()
        if (cleaned.isEmpty()) {
            setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
            return
        }
        applyTtsVoiceSettings()
        setHudState(ArcReactorView.State.SPEAKING, R.string.status_speaking)
        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = true
            applyTtsVoiceSettings()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        if (!isListening) {
                            setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        setHudState(ArcReactorView.State.STANDBY, R.string.status_standby)
                    }
                }
            })
        }
    }

    private fun applyTtsVoiceSettings() {
        val engine = tts ?: return
        val cfg = store.loadConfig()
        val parts = cfg.voiceLanguage.split("-")
        val locale = if (parts.size >= 2) Locale(parts[0], parts[1]) else Locale("hi", "IN")
        val langResult = engine.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale("en", "IN"))
        }
        engine.setPitch(cfg.voicePitch)
        engine.setSpeechRate(cfg.voiceRate)
    }

    private fun toggleOverlayBubble() {
        if (FloatingOverlayService.isRunning) {
            FloatingOverlayService.stop(this)
            Toast.makeText(this, "Floating bubble बंद कर दिया गया।", Toast.LENGTH_SHORT).show()
            return
        }
        if (Settings.canDrawOverlays(this)) {
            FloatingOverlayService.start(this)
            Toast.makeText(this, "Kiyara floating bubble चालू हो गया।", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "कृपया 'Display over other apps' की अनुमति दें।", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun updateTelemetryAndMode() {
        val bat = device.getBatteryInfo()
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val pwr = if (bat.percent >= 0) "${bat.percent}%" else "--%"
        val chg = if (bat.isCharging) "+" else ""
        binding.tvTelemetry.text = "KIYARA AI // PWR $pwr$chg // $time"

        val cfg = store.loadConfig()
        binding.tvBrainMode.text = if (cfg.isCloudReady()) {
            "HYBRID // ${cfg.provider.displayName.uppercase(Locale.getDefault())} (${cfg.voiceLanguage})"
        } else {
            "OFFLINE READY // ${cfg.voiceLanguage} // ADD API KEY"
        }
    }

    private fun setHudState(state: ArcReactorView.State, statusRes: Int) {
        binding.arcReactor.state = state
        binding.tvStatus.setText(statusRes)
    }

    private fun scrollToBottom() {
        if (chatAdapter.itemCount > 0) {
            binding.rvChat.scrollToPosition(chatAdapter.itemCount - 1)
        }
    }

    companion object {
        const val ACTION_VOICE = "com.jarvis.hud.ACTION_VOICE"
    }
}

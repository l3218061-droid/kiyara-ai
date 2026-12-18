package com.jarvis.hud.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.jarvis.hud.data.AiConfig
import com.jarvis.hud.data.AiProvider
import com.jarvis.hud.data.JarvisStore
import com.jarvis.hud.databinding.ActivitySettingsBinding
import com.jarvis.hud.service.FloatingOverlayService
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var store: JarvisStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        store = JarvisStore(this)
        loadCurrentSettings()
        bindListeners()
    }

    private fun loadCurrentSettings() {
        val cfg = store.loadConfig()
        when (cfg.provider) {
            AiProvider.GEMINI -> binding.rbGemini.isChecked = true
            AiProvider.OPENAI -> binding.rbOpenAi.isChecked = true
            AiProvider.OPENROUTER -> binding.rbOpenRouter.isChecked = true
            AiProvider.CUSTOM -> binding.rbCustom.isChecked = true
            AiProvider.OFFLINE -> binding.rbOffline.isChecked = true
        }
        updateProviderUi(cfg.provider)

        when (cfg.voiceLanguage) {
            "en-IN" -> binding.rbLangEnIn.isChecked = true
            "en-US" -> binding.rbLangEnUs.isChecked = true
            else -> binding.rbLangHindi.isChecked = true
        }

        binding.etApiKey.setText(cfg.apiKey)
        binding.etModel.setText(cfg.model)
        binding.etBaseUrl.setText(cfg.baseUrl)
        binding.etUserName.setText(cfg.userName)
        binding.etSystemPrompt.setText(cfg.systemPrompt)
        binding.swAutoSpeak.isChecked = cfg.autoSpeak
        binding.swOverlay.isChecked = FloatingOverlayService.isRunning

        val pitchProg = ((cfg.voicePitch - 0.5f) * 100f).toInt().coerceIn(0, 150)
        val rateProg = ((cfg.voiceRate - 0.5f) * 100f).toInt().coerceIn(0, 150)
        binding.sbPitch.progress = pitchProg
        binding.sbRate.progress = rateProg
        updatePitchLabel(cfg.voicePitch)
        updateRateLabel(cfg.voiceRate)
    }

    private fun bindListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.rgProvider.setOnCheckedChangeListener { _, _ ->
            updateProviderUi(selectedProvider())
        }

        binding.sbPitch.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                updatePitchLabel(0.5f + progress / 100f)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.sbRate.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                updateRateLabel(0.5f + progress / 100f)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.swOverlay.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                if (Settings.canDrawOverlays(this)) {
                    FloatingOverlayService.start(this)
                } else {
                    binding.swOverlay.isChecked = false
                    Toast.makeText(
                        this,
                        "Allow 'Display over other apps' for the floating bubble.",
                        Toast.LENGTH_LONG
                    ).show()
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            } else {
                FloatingOverlayService.stop(this)
            }
        }

        binding.btnSave.setOnClickListener {
            val newCfg = AiConfig(
                provider = selectedProvider(),
                apiKey = binding.etApiKey.text?.toString().orEmpty(),
                model = binding.etModel.text?.toString().orEmpty(),
                baseUrl = binding.etBaseUrl.text?.toString().orEmpty(),
                userName = binding.etUserName.text?.toString().orEmpty(),
                systemPrompt = binding.etSystemPrompt.text?.toString().orEmpty(),
                voiceLanguage = selectedLanguage(),
                autoSpeak = binding.swAutoSpeak.isChecked,
                voicePitch = 0.5f + binding.sbPitch.progress / 100f,
                voiceRate = 0.5f + binding.sbRate.progress / 100f
            )
            store.saveConfig(newCfg)
            Toast.makeText(this, "Configuration saved.", Toast.LENGTH_SHORT).show()
            finish()
        }

        binding.btnClearChat.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Clear Conversation Log?")
                .setMessage("This removes stored chat messages. Notes, memories, and reminders are kept.")
                .setPositiveButton("Clear") { _, _ ->
                    store.clearMessages()
                    Toast.makeText(this, "Chat history cleared.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun selectedLanguage(): String = when {
        binding.rbLangEnIn.isChecked -> "en-IN"
        binding.rbLangEnUs.isChecked -> "en-US"
        else -> "hi-IN"
    }

    private fun selectedProvider(): AiProvider = when {
        binding.rbGemini.isChecked -> AiProvider.GEMINI
        binding.rbOpenAi.isChecked -> AiProvider.OPENAI
        binding.rbOpenRouter.isChecked -> AiProvider.OPENROUTER
        binding.rbCustom.isChecked -> AiProvider.CUSTOM
        else -> AiProvider.OFFLINE
    }

    private fun updateProviderUi(provider: AiProvider) {
        binding.tilBaseUrl.visibility = if (provider == AiProvider.CUSTOM) View.VISIBLE else View.GONE
        binding.etModel.hint = if (provider.defaultModel.isNotEmpty()) {
            "Default: ${provider.defaultModel}"
        } else {
            "Not used in offline mode"
        }
    }

    private fun updatePitchLabel(pitch: Float) {
        binding.tvPitchLabel.text = String.format(Locale.getDefault(), "VOICE PITCH: %.2f", pitch)
    }

    private fun updateRateLabel(rate: Float) {
        binding.tvRateLabel.text = String.format(Locale.getDefault(), "VOICE SPEED: %.2f", rate)
    }
}

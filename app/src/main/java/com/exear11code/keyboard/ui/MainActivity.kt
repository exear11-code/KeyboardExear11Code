package com.exear11code.keyboard.ui

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.exear11code.keyboard.R
import com.exear11code.keyboard.databinding.ActivityMainBinding
import com.exear11code.keyboard.ime.ExearInputMethodService
import com.exear11code.keyboard.prefs.KeyboardPrefs

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: KeyboardPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)
        setupButtons()
        loadSettings()
        bindSettingsListeners()
    }

    override fun onResume() {
        super.onResume()
        refreshKeyboardStatus()
    }

    private fun setupButtons() {
        binding.btnEnableKeyboard.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        binding.btnSelectKeyboard.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        binding.btnAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
    }

    private fun loadSettings() {
        if (prefs.language == KeyboardPrefs.LANG_EN) {
            binding.rbLangEn.isChecked = true
        } else {
            binding.rbLangEs.isChecked = true
        }

        binding.swVibration.isChecked = prefs.vibrationEnabled
        binding.sliderVibration.value = prefs.vibrationMs.toFloat()
        binding.sliderVibration.isEnabled = prefs.vibrationEnabled
        binding.tvVibrationValue.text = getString(R.string.pref_vibration_strength) + ": ${prefs.vibrationMs} ms"

        binding.swSound.isChecked = prefs.soundEnabled

        binding.sliderHeight.value = prefs.keyHeightDp.toFloat()
        binding.tvHeightValue.text = getString(R.string.pref_height_title) + ": ${prefs.keyHeightDp} dp"

        binding.swAutoCaps.isChecked = prefs.autoCapsEnabled
        binding.swDoubleSpace.isChecked = prefs.doubleSpacePeriodEnabled
    }

    private fun bindSettingsListeners() {
        binding.rgLanguage.setOnCheckedChangeListener { _, checkedId ->
            prefs.language = if (checkedId == R.id.rbLangEn) {
                KeyboardPrefs.LANG_EN
            } else {
                KeyboardPrefs.LANG_ES
            }
        }

        binding.swVibration.setOnCheckedChangeListener { _, isChecked ->
            prefs.vibrationEnabled = isChecked
            binding.sliderVibration.isEnabled = isChecked
        }

        binding.sliderVibration.addOnChangeListener { _, value, _ ->
            val ms = value.toInt()
            prefs.vibrationMs = ms
            binding.tvVibrationValue.text = getString(R.string.pref_vibration_strength) + ": $ms ms"
        }

        binding.swSound.setOnCheckedChangeListener { _, isChecked ->
            prefs.soundEnabled = isChecked
        }

        binding.sliderHeight.addOnChangeListener { _, value, _ ->
            val dp = value.toInt()
            prefs.keyHeightDp = dp
            binding.tvHeightValue.text = getString(R.string.pref_height_title) + ": $dp dp"
        }

        binding.swAutoCaps.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoCapsEnabled = isChecked
        }

        binding.swDoubleSpace.setOnCheckedChangeListener { _, isChecked ->
            prefs.doubleSpacePeriodEnabled = isChecked
        }
    }

    private fun refreshKeyboardStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val ourComponent = ComponentName(this, ExearInputMethodService::class.java)
        val isEnabled = imm.enabledInputMethodList.any {
            it.component == ourComponent || it.packageName == packageName
        }

        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val isDefault = defaultIme == ourComponent.flattenToShortString() ||
            defaultIme == ourComponent.flattenToString()

        if (isEnabled) {
            binding.tvStatusEnabled.text = getString(R.string.status_enabled_yes)
            binding.tvStatusEnabled.setBackgroundColor(ContextCompat.getColor(this, R.color.status_ok_bg))
            binding.tvStatusEnabled.setTextColor(ContextCompat.getColor(this, R.color.status_ok_text))
        } else {
            binding.tvStatusEnabled.text = getString(R.string.status_enabled_no)
            binding.tvStatusEnabled.setBackgroundColor(ContextCompat.getColor(this, R.color.status_warn_bg))
            binding.tvStatusEnabled.setTextColor(ContextCompat.getColor(this, R.color.status_warn_text))
        }

        if (isDefault) {
            binding.tvStatusDefault.text = getString(R.string.status_default_yes)
            binding.tvStatusDefault.setBackgroundColor(ContextCompat.getColor(this, R.color.status_ok_bg))
            binding.tvStatusDefault.setTextColor(ContextCompat.getColor(this, R.color.status_ok_text))
        } else {
            binding.tvStatusDefault.text = getString(R.string.status_default_no)
            binding.tvStatusDefault.setBackgroundColor(ContextCompat.getColor(this, R.color.status_warn_bg))
            binding.tvStatusDefault.setTextColor(ContextCompat.getColor(this, R.color.status_warn_text))
        }
    }
}

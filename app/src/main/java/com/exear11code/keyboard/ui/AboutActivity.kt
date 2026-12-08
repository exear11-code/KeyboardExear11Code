package com.exear11code.keyboard.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.exear11code.keyboard.BuildConfig
import com.exear11code.keyboard.databinding.ActivityAboutBinding

class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvVersion.text = "Versión: ${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE})"
        binding.btnBack.setOnClickListener { finish() }
    }
}

package com.example.widgetblur

import android.app.Activity
import android.os.Bundle
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class WidgetBlurSettings : Activity() {

    private val prefs by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private lateinit var switchEnable: Switch
    private lateinit var switchForceLowRam: Switch
    private lateinit var seekRadius: SeekBar
    private lateinit var seekSaturation: SeekBar
    private lateinit var tvRadiusValue: TextView
    private lateinit var tvSaturationValue: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        switchEnable = findViewById(R.id.switch_enable)
        switchForceLowRam = findViewById(R.id.switch_force_low_ram)
        seekRadius = findViewById(R.id.seek_radius)
        seekSaturation = findViewById(R.id.seek_saturation)
        tvRadiusValue = findViewById(R.id.tv_radius_value)
        tvSaturationValue = findViewById(R.id.tv_saturation_value)

        val radius = prefs.getInt(KEY_RADIUS, 25).coerceIn(0, 50)
        val saturation = prefs.getInt(KEY_SATURATION, 100).coerceIn(0, 200)

        switchEnable.isChecked = prefs.getBoolean(KEY_ENABLED, true)
        switchForceLowRam.isChecked = prefs.getBoolean(KEY_FORCE_LOW_RAM, true)
        seekRadius.progress = radius
        seekSaturation.progress = saturation
        tvRadiusValue.text = radius.toString()
        tvSaturationValue.text = String.format("%.2f", saturation / 100.0f)

        switchEnable.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(KEY_ENABLED, checked).apply()
        }

        switchForceLowRam.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(KEY_FORCE_LOW_RAM, checked).apply()
        }

        seekRadius.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                tvRadiusValue.text = progress.toString()
                if (fromUser) prefs.edit().putInt(KEY_RADIUS, progress).apply()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })

        seekSaturation.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                tvSaturationValue.text = String.format("%.2f", progress / 100.0f)
                if (fromUser) prefs.edit().putInt(KEY_SATURATION, progress).apply()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })

        findViewById<android.widget.Button>(R.id.btn_apply).setOnClickListener {
            Toast.makeText(this, "Saved. Restart One UI Home to apply changes.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    companion object {
        const val PREFS_NAME = "widget_blur_config"
        const val KEY_ENABLED = "enable_widget_blur"
        const val KEY_RADIUS = "blur_radius"
        const val KEY_SATURATION = "blur_saturation"
        const val KEY_FORCE_LOW_RAM = "force_low_ram"
    }
}

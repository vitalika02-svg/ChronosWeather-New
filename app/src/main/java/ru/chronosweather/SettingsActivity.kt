package ru.chronosweather

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class SettingsActivity : Activity() {
    private val requestLocation = 41
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = getSharedPreferences("chronos", MODE_PRIVATE)
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(28, 36, 28, 24)
            setBackgroundColor(android.graphics.Color.rgb(24, 31, 40))
        }
        val title = TextView(this).apply { text = "Chronos Weather"; textSize = 24f; setTextColor(-1) }
        val hint = TextView(this).apply { text = "Настройки погоды"; setTextColor(0xFFCCD5DE.toInt()); setPadding(0, 12, 0, 12) }
        val city = EditText(this).apply {
            this.hint = "Город, например Кунгур"
            setText(p.getString("city_name", "Кунгур"))
            setTextColor(-1); setHintTextColor(0xFF9EABB8.toInt())
        }
        val auto = Switch(this).apply {
            text = "Автоматическое местоположение"
            setTextColor(-1); isChecked = p.getBoolean("auto_location", true)
        }
        val save = Button(this).apply { text = "Сохранить" }
        box.addView(title); box.addView(hint); box.addView(city); box.addView(auto); box.addView(save)
        setContentView(box)
        save.setOnClickListener {
            p.edit().putString("city_name", city.text.toString().trim().ifBlank { "Кунгур" })
                .putBoolean("auto_location", auto.isChecked).apply()
            if (auto.isChecked && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), requestLocation)
            } else finishAndRefresh()
        }
    }
    private fun finishAndRefresh() {
        WeatherWorker.refresh(this)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
            intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))
        setResult(RESULT_OK, result)
        finish()
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        finishAndRefresh()
    }
}

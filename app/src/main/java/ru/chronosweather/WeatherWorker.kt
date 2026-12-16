package ru.chronosweather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

class WeatherWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result = try {
        updateWeather(applicationContext)
        Result.success()
    } catch (_: Exception) { Result.retry() }

    companion object {
        fun refresh(context: Context) {
            Thread {
                try { updateWeather(context.applicationContext) } catch (_: Exception) { }
            }.start()
        }

        private fun getLocation(context: Context): Pair<Double, Double>? {
            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!fine && !coarse) return null
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            return providers.mapNotNull { provider ->
                try { lm.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
            }.maxByOrNull { it.time }?.let { Pair(it.latitude, it.longitude) }
        }

        private fun request(url: String): String {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 10000
            return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        }

        private fun updateWeather(context: Context) {
            val prefs = context.getSharedPreferences("chronos", Context.MODE_PRIVATE)
            val auto = prefs.getBoolean("auto_location", true)
            var coords = if (auto) getLocation(context) else null
            var cityName = prefs.getString("city_name", "Кунгур") ?: "Кунгур"
            if (coords == null) {
                val encoded = URLEncoder.encode(cityName, "UTF-8")
                val geo = JSONObject(request("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=ru&format=json"))
                val result = geo.optJSONArray("results")
                if (result != null && result.length() > 0) {
                    val place = result.getJSONObject(0)
                    coords = Pair(place.getDouble("latitude"), place.getDouble("longitude"))
                    cityName = place.optString("name", cityName)
                }
            } else {
                cityName = "Моё местоположение"
            }
            val point = coords ?: return
            val json = JSONObject(request("https://api.open-meteo.com/v1/forecast?latitude=${point.first}&longitude=${point.second}&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=5&timezone=auto"))
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val highs = daily.getJSONArray("temperature_2m_max")
            val lows = daily.getJSONArray("temperature_2m_min")
            val dayFmt = SimpleDateFormat("EE", Locale("ru"))
            val forecast = (0 until dates.length()).joinToString("|") { i ->
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dates.getString(i))
                val day = date?.let { dayFmt.format(it).replaceFirstChar { c -> c.uppercase() } } ?: ""
                "$day;${icon(codes.getInt(i))};${highs.getDouble(i).toInt()}°/${lows.getDouble(i).toInt()}°"
            }
            val weatherText = description(current.getInt("weather_code"))
            prefs.edit()
                .putString("city_name", cityName)
                .putString("temperature", "${current.getDouble("temperature_2m").toInt()}°")
                .putString("condition", weatherText)
                .putString("feels", "${current.getDouble("apparent_temperature").toInt()}°")
                .putString("wind", "${current.getDouble("wind_speed_10m").toInt()} км/ч")
                .putString("forecast", forecast)
                .putString("next_alarm", "◷  Будильник — открыть будильники")
                .apply()
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ClockWeatherWidget::class.java))
            ids.forEach { ClockWeatherWidget.render(context, manager, it) }
        }

        private fun icon(code: Int) = when (code) {
            0 -> "☀"; 1,2 -> "⛅"; 3 -> "☁"; 45,48 -> "≋"; in 51..67 -> "☂"
            in 71..77 -> "❄"; in 80..82 -> "🌧"; in 95..99 -> "⚡"; else -> "·"
        }
        private fun description(code: Int) = when (code) {
            0 -> "Ясно"; 1 -> "Преимущественно ясно"; 2 -> "Переменная облачность"; 3 -> "Облачно"
            45,48 -> "Туман"; in 51..67 -> "Морось / дождь"; in 71..77 -> "Снег"
            in 80..82 -> "Ливень"; in 95..99 -> "Гроза"; else -> "Переменная погода"
        }
    }
}

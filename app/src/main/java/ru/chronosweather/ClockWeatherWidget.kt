package ru.chronosweather

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class ClockWeatherWidget : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        val work = PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "chronos_weather_refresh", ExistingPeriodicWorkPolicy.UPDATE, work
        )
        WeatherWorker.refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) WeatherWorker.refresh(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> render(context, manager, id) }
        WeatherWorker.refresh(context)
    }

    companion object {
        const val ACTION_REFRESH = "ru.chronosweather.REFRESH"
        fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val p = context.getSharedPreferences("chronos", Context.MODE_PRIVATE)
            val views = RemoteViews(context.packageName, R.layout.widget_chronos)
            val now = Date()
            views.setTextViewText(R.id.time, SimpleDateFormat("HH:mm", Locale.getDefault()).format(now))
            views.setTextViewText(R.id.date, SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(now))
            views.setTextViewText(R.id.city, p.getString("city_name", "Погода"))
            views.setTextViewText(R.id.temp, p.getString("temperature", "--°"))
            views.setTextViewText(R.id.condition, p.getString("condition", "Загрузка погоды…"))
            views.setTextViewText(R.id.feels, "Ощущается: " + p.getString("feels", "--°"))
            views.setTextViewText(R.id.wind, "Ветер: " + p.getString("wind", "--"))
            views.setTextViewText(R.id.alarm, p.getString("next_alarm", "◷  Будильник — нажмите «＋ Будильник»"))
            val forecast = p.getString("forecast", "Ожидается обновление прогноза") ?: "Ожидается обновление прогноза"
            views.removeAllViews(R.id.forecast)
            val rows = forecast.split("|")
            rows.take(5).forEach { row ->
                val item = RemoteViews(context.packageName, R.layout.forecast_item)
                val bits = row.split(";")
                item.setTextViewText(R.id.forecast_day, bits.getOrElse(0) { "" })
                item.setTextViewText(R.id.forecast_icon, bits.getOrElse(1) { "·" })
                item.setTextViewText(R.id.forecast_temp, bits.getOrElse(2) { "--°" })
                views.addView(R.id.forecast, item)
            }
            val refresh = PendingIntent.getBroadcast(context, id, Intent(context, ClockWeatherWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.refresh, refresh)
            val alarm = PendingIntent.getActivity(context, id + 1000,
                Intent(android.provider.AlarmClock.ACTION_SET_ALARM).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.alarm_button, alarm)
            val showAlarms = PendingIntent.getActivity(context, id + 2000,
                Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.alarm, showAlarms)
            val settings = PendingIntent.getActivity(context, id + 3000,
                Intent(context, SettingsActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.city, settings)
            manager.updateAppWidget(id, views)
        }
    }
}

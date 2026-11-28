package com.tripplanner.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tripplanner.app.data.local.entity.TripEntity
import com.tripplanner.app.data.auth.AuthRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TripPlannerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as TripPlannerApplication
                val accountId = AuthRepository(context.applicationContext).currentSession()?.accountId
                val nextTrip = runCatching {
                    if (accountId == null) return@runCatching null
                    val today = LocalDate.now()
                    app.database.tripDao().getActiveTripsForWidget(accountId)
                        .mapNotNull { trip -> trip.toUpcoming(today) }
                        .minByOrNull { it.first }
                        ?.second
                }.getOrNull()
                ids.forEach { id -> manager.updateAppWidget(id, createViews(context, nextTrip)) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun createViews(context: Context, nextTrip: TripEntity?): RemoteViews =
        RemoteViews(context.packageName, R.layout.trip_planner_widget).apply {
            setTextViewText(
                R.id.widget_trip_summary,
                nextTrip?.widgetSummary(LocalDate.now())
                    ?: "Your next escape starts here"
            )
            setOnClickPendingIntent(R.id.widget_plan_trip, destinationIntent(context, DESTINATION_PLAN))
            setOnClickPendingIntent(R.id.widget_my_trips, destinationIntent(context, DESTINATION_TRIPS))
            setOnClickPendingIntent(
                R.id.widget_header,
                if (nextTrip != null) destinationIntent(context, DESTINATION_TRIP, nextTrip.id)
                else destinationIntent(context, DESTINATION_TRIPS)
            )
        }

    private fun TripEntity.toUpcoming(today: LocalDate): Pair<LocalDate, TripEntity>? = runCatching {
        val start = LocalDate.parse(startDate)
        val end = LocalDate.parse(endDate)
        if (end.isBefore(today)) null else maxOf(start, today) to this
    }.getOrNull()

    private fun TripEntity.widgetSummary(today: LocalDate): String = runCatching {
        val start = LocalDate.parse(startDate)
        val end = LocalDate.parse(endDate)
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
        if (start.isBefore(today)) "$destination · In progress until ${end.format(formatter)}"
        else "$destination · ${start.format(formatter)}–${end.format(formatter)}"
    }.getOrDefault(destination)

    private fun destinationIntent(context: Context, destination: String, tripId: Long? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.tripplanner.app.widget.$destination"
            putExtra(EXTRA_DESTINATION, destination)
            tripId?.let { putExtra(EXTRA_TRIP_ID, it) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val requestCode = when (destination) {
            DESTINATION_PLAN -> 1
            DESTINATION_TRIP -> (tripId ?: 0L).hashCode() + 100
            else -> 2
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val EXTRA_DESTINATION = "trip_planner_widget_destination"
        const val EXTRA_TRIP_ID = "trip_planner_widget_trip_id"
        const val DESTINATION_PLAN = "plan"
        const val DESTINATION_TRIPS = "trips"
        const val DESTINATION_TRIP = "trip"

        fun refresh(context: Context) {
            val intent = Intent(context, TripPlannerWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS,
                    AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TripPlannerWidgetProvider::class.java)))
            }
            context.sendBroadcast(intent)
        }
    }
}

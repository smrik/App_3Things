package com.example

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import com.example.data.AppDatabase
import com.example.data.localDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TaskWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val tasks = AppDatabase.getDatabase(app).taskDao().getFocusTasksByDateNow(localDay())
                AppNotifier.updateWidget(app, tasks, appWidgetManager, appWidgetIds)
            } finally {
                pending?.finish()
            }
        }
    }
}

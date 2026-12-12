package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Task
import java.io.File
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaskMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "upgrade-from-3.db"

    private suspend fun withUpgradedDatabase(block: suspend (AppDatabase) -> Unit) {
        val db = AppDatabase.open(context, name)
        try {
            block(db)
        } finally {
            db.close()
        }
    }

    @Test fun upgradeAnOccupiedBoardThenReopenInAnotherZone() = runBlocking(Dispatchers.IO) {
        val zone = TimeZone.getDefault()
        val schema = JSONObject(File("schemas/com.example.data.AppDatabase/3.json").readText()).getJSONObject("database")
        val completedAt = 1767225600000L // 2026-01-01 at UTC midnight
        val before = listOf(
            Task(id = 8, title = "Inbox", notes = "Original note", dateCreated = 100L),
            Task(id = 21, title = "Open", targetDate = "2026-01-08", isFocus = true, focusSlot = 3,
                subtasks = """["✓ First", "Second"]"""),
            Task(id = 27, title = "Done", isCompleted = true, dateCompleted = completedAt,
                isFocus = true, focusSlot = 2, targetDate = "2026-01-08"),
            Task(id = 42, title = "Archived", isCompleted = true, dateCompleted = completedAt),
        )
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            val ddl = schema.getJSONArray("entities").getJSONObject(0).getString("createSql")
            db.execSQL(ddl.replace("\${TABLE_NAME}", "tasks"))
            val setup = schema.getJSONArray("setupQueries")
            repeat(setup.length()) { db.execSQL(setup.getString(it)) }
            db.version = schema.getInt("version")
            before.forEach {
                db.execSQL("INSERT INTO tasks VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", arrayOf<Any?>(
                    it.id, it.title, if (it.isCompleted) 1 else 0, if (it.isFocus) 1 else 0, it.focusSlot,
                    it.dateCreated, it.dateCompleted, it.targetDate, it.notes, it.subtasks,
                ))
            }
        }
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("GMT-04:00"))
            val expected = before.map {
                if (it.isCompleted) it.copy(completedDay = "2025-12-31") else it
            }
            withUpgradedDatabase { db ->
                assertEquals(expected, db.taskDao().getAllTasks().first().sortedBy { it.id })
            }
            TimeZone.setDefault(TimeZone.getTimeZone("GMT+09:00"))
            withUpgradedDatabase { db ->
                val dao = db.taskDao()
                assertEquals(expected, dao.getAllTasks().first().sortedBy { it.id })
                dao.insertTask(Task(title = "After upgrade"))
                assertTrue(dao.getAllTasks().first().single { it.title == "After upgrade" }.id > 42)
                val task = dao.findTask(21)!!
                dao.setDeadline(task.id, "2026-02-01")
                dao.movePriorityToDay(task, "2026-01-09")
                assertEquals("2026-02-01", dao.findTask(task.id)?.deadline)
                dao.recoverMissedPriorities("2026-01-10")
                assertEquals(task.copy(deadline = "2026-02-01", targetDate = null, isFocus = false, focusSlot = null),
                    dao.findTask(task.id))
            }
        } finally {
            TimeZone.setDefault(zone)
        }
    }
}

package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.Date

@Database(entities = [Task::class], version = 4, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private val migration3To4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN deadline TEXT")
                db.execSQL("ALTER TABLE tasks ADD COLUMN completedDay TEXT")
                // v3 kept the instant but not the original time zone. Use the upgrade zone once.
                val format = plannerDateFormat()
                db.compileStatement("UPDATE tasks SET completedDay = ? WHERE id = ?").use { update ->
                    db.query("SELECT id, dateCompleted FROM tasks WHERE isCompleted = 1 AND dateCompleted IS NOT NULL").use { rows ->
                        while (rows.moveToNext()) {
                            update.bindString(1, format.format(Date(rows.getLong(1))))
                            update.bindLong(2, rows.getLong(0))
                            update.executeUpdateDelete()
                        }
                    }
                }
            }
        }

        internal fun open(context: Context, name: String): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(migration3To4)
                .build()

        fun getDatabase(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: open(context, "three_things_database").also { instance = it }
            }
    }
}

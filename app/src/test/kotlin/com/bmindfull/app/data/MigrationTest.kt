package com.bmindfull.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Builds a version-1 database from the exported schema (so it is exactly what shipped), then lets
 * Room open it with the real migration. Room validates the migrated schema against version 2.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @Test
    fun migrating1To2KeepsRulesAndAddsAnEmptyVerificationPrompt() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("migration-test.db").apply { parentFile?.mkdirs() }

        val schema = JSONObject(File("schemas/com.bmindfull.app.data.AppDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO rules (id, name, enabled, conditionJson, cooldownMillis, reflectionPrompt, minReflectionLength, position) " +
                    "VALUES ('r1', 'Old rule', 1, '{\"type\":\"leaf\",\"id\":\"a\",\"trigger\":{\"typeId\":\"x\"}}', 60000, 'Why?', 30, 0)",
            )
            db.version = 1
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, "migration-test.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        val rule = RuleRepository(db.ruleDao()).get("r1")!!
        assertEquals("Old rule", rule.name)
        assertEquals("Why?", rule.reflectionPrompt)
        assertEquals("", rule.verificationPrompt)
        db.close()
    }
}

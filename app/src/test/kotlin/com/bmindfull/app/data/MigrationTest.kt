package com.bmindfull.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Builds an old database from its exported schema (so it is exactly what shipped), then lets Room
 * open it with the real migrations. Room validates the migrated schema against the current one.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val rule = "'r1', 'Old rule', 1, '{\"type\":\"leaf\",\"id\":\"a\",\"trigger\":{\"typeId\":\"x\"}}', 60000, 'Why?'"

    private fun createOldDatabase(version: Int, name: String, seed: (SQLiteDatabase) -> Unit) {
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.bmindfull.app.data.AppDatabase/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            seed(db)
            db.version = version
        }
    }

    private fun open(name: String) = Room.databaseBuilder(context, AppDatabase::class.java, name)
        .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
        .allowMainThreadQueries()
        .build()

    @Test
    fun migratingFromVersion1KeepsRulesAndFillsNewColumns() = runBlocking {
        createOldDatabase(1, "from1.db") { db ->
            db.execSQL("INSERT INTO rules (id, name, enabled, conditionJson, cooldownMillis, reflectionPrompt, minReflectionLength, position) VALUES ($rule, 30, 0)")
        }
        val db = open("from1.db")
        val migrated = RuleRepository(db.ruleDao()).get("r1")!!
        assertEquals("Old rule", migrated.name)
        assertEquals("", migrated.verificationPrompt)
        db.close()
    }

    @Test
    fun migratingFromVersion2KeepsReflectionsAsTypedWithNoAudio() = runBlocking {
        createOldDatabase(2, "from2.db") { db ->
            db.execSQL("INSERT INTO rules (id, name, enabled, conditionJson, cooldownMillis, reflectionPrompt, verificationPrompt, minReflectionLength, position) VALUES ($rule, 'Be strict', 30, 0)")
            db.execSQL("INSERT INTO reflections (ruleId, ruleName, reasonsJson, text, status, verdictNote, createdAtMillis, updatedAtMillis) VALUES ('r1', 'Old rule', '[]', 'I typed this', 'Accepted', NULL, 1, 2)")
        }
        val db = open("from2.db")
        val reflection = ReflectionRepository(db.reflectionDao()).observeAll().first().single()
        assertEquals("I typed this", reflection.text)
        assertFalse(reflection.viaVoice)
        assertNull(reflection.audioPath)
        assertEquals("Be strict", RuleRepository(db.ruleDao()).get("r1")!!.verificationPrompt)
        db.close()
    }
}

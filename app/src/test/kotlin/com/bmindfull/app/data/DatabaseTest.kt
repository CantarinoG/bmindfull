package com.bmindfull.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bmindfull.core.reflection.Reflection
import com.bmindfull.core.reflection.ReflectionStatus
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.rule.TriggerReason
import com.bmindfull.core.trigger.TriggerSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import kotlin.time.Duration.Companion.minutes

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    private lateinit var db: AppDatabase
    private lateinit var rules: RuleRepository
    private lateinit var reflections: ReflectionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        rules = RuleRepository(db.ruleDao())
        reflections = ReflectionRepository(db.reflectionDao())
    }

    @After
    fun tearDown() = db.close()

    private val rule = Rule(
        id = "r1",
        name = "Low battery or offline",
        condition = Condition.Or(
            listOf(
                Condition.Leaf("a", TriggerSpec("battery", mapOf("below" to "15"))),
                Condition.Leaf("b", TriggerSpec("net")),
            ),
        ),
        cooldown = 30.minutes,
        reflectionPrompt = "Why are you on your phone?",
        verificationPrompt = "Be strict about specifics.",
        minReflectionLength = 40,
    )

    @Test
    fun ruleRoundTrips() = runBlocking {
        rules.save(rule)
        assertEquals(rule, rules.get("r1"))
        assertEquals(listOf(rule), rules.observeAll().first())
    }

    @Test
    fun ruleUpdateAndDelete() = runBlocking {
        rules.save(rule)
        rules.save(rule.copy(name = "Renamed", enabled = false))
        assertEquals("Renamed", rules.get("r1")?.name)
        assertEquals(false, rules.get("r1")?.enabled)
        rules.delete("r1")
        assertNull(rules.get("r1"))
    }

    @Test
    fun reflectionLifecycle() = runBlocking {
        val reasons = listOf(TriggerReason("b", "net", "No internet"))
        val added = reflections.add(
            Reflection(ruleId = "r1", ruleName = "n", reasons = reasons, createdAtMillis = 100),
        )
        assertEquals(ReflectionStatus.Blocked, reflections.get(added.id)?.status)
        assertEquals(reasons, reflections.get(added.id)?.reasons)

        reflections.update(
            added.copy(text = "offline text", status = ReflectionStatus.PendingVerification, updatedAtMillis = 200),
        )
        assertEquals(listOf("offline text"), reflections.pendingVerification().map { it.text })

        reflections.update(added.copy(text = "offline text", status = ReflectionStatus.Accepted))
        assertEquals(emptyList<Reflection>(), reflections.unresolved())
        assertEquals(1, reflections.observeAll().first().size)
    }
}

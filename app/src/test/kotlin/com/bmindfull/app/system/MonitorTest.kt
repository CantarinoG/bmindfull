package com.bmindfull.app.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bmindfull.app.data.AppDatabase
import com.bmindfull.app.data.ReflectionRepository
import com.bmindfull.app.data.RuleRepository
import com.bmindfull.core.engine.RuleEngine
import com.bmindfull.core.reflection.ReflectionStatus
import com.bmindfull.core.rule.Condition
import com.bmindfull.core.rule.Rule
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerRegistry
import com.bmindfull.core.trigger.TriggerSpec
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MonitorTest {
    @Test
    fun firingIsRecordedAsABlockedReflection() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val state = MutableStateFlow<TriggerState>(TriggerState.Inactive)
        val plugin = object : TriggerPlugin {
            override val typeId = "fake"
            override val displayName = "fake"
            override fun observe(params: Map<String, String>): Flow<TriggerState> = state
        }
        val rules = RuleRepository(db.ruleDao())
        val reflections = ReflectionRepository(db.reflectionDao())
        rules.save(Rule("r", "Rule", Condition.Leaf("l", TriggerSpec("fake"))))

        val monitor = Monitor(
            rules,
            RuleEngine(TriggerRegistry(listOf(plugin))) { System.currentTimeMillis() },
            RecordingFiringHandler(reflections),
        )
        val job = launch(Dispatchers.Default) { monitor.run() }
        delay(300)
        state.value = TriggerState.Active("fake on")

        val recorded = withTimeout(5_000) {
            reflections.observeAll().first { it.isNotEmpty() }
        }
        assertEquals(ReflectionStatus.Blocked, recorded.single().status)
        assertEquals("fake on", recorded.single().reasons.single().message)
        job.cancel()
        db.close()
    }
}

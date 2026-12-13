package com.bmindfull.core.trigger

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

private class FakePlugin(override val typeId: String) : TriggerPlugin {
    override val displayName = typeId
    override fun observe(params: Map<String, String>): Flow<TriggerState> = flowOf(TriggerState.Inactive)
}

class TriggerRegistryTest {
    @Test
    fun looksUpPluginsByType() {
        val battery = FakePlugin("battery")
        val registry = TriggerRegistry(listOf(battery, FakePlugin("time")))
        assertSame(battery, registry.require("battery"))
        assertNull(registry.find("nope"))
    }

    @Test
    fun rejectsDuplicateTypes() {
        assertFailsWith<IllegalArgumentException> {
            TriggerRegistry(listOf(FakePlugin("a"), FakePlugin("a")))
        }
    }

    @Test
    fun requireFailsForUnknownType() {
        assertFailsWith<IllegalStateException> { TriggerRegistry(emptyList()).require("x") }
    }
}

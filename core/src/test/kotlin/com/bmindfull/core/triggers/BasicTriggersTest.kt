package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class BasicTriggersTest {
    @Test
    fun timeTriggerPulsesEveryInterval() = runTest {
        val seen = mutableListOf<Pair<Long, TriggerState>>()
        backgroundScope.launch { TimeTrigger().observe(mapOf("minutes" to "10")).collect { seen += currentTime to it } }
        runCurrent()
        advanceTimeBy(25.minutes.inWholeMilliseconds)
        runCurrent()

        val activeAt = seen.filter { it.second is TriggerState.Active }.map { it.first }
        assertEquals(listOf(10.minutes.inWholeMilliseconds, 20.minutes.inWholeMilliseconds + 60_000), activeAt)
        assertEquals(TriggerState.Inactive, seen.last().second)
    }

    @Test
    fun batteryIsActiveBelowThresholdUnlessChargingIsIgnored() = runTest {
        val low = TriggerState.Active("Battery is at 10%")
        suspend fun states(status: BatteryStatus, params: Map<String, String> = mapOf("below" to "15")) =
            BatteryTrigger { flowOf(status) }.observe(params).toList()

        assertEquals(listOf(low), states(BatteryStatus(10, false)))
        assertEquals(listOf(TriggerState.Inactive), states(BatteryStatus(10, true)))
        assertEquals(listOf(low), states(BatteryStatus(10, true), mapOf("below" to "15", "ignoreWhenCharging" to "false")))
        assertEquals(listOf(TriggerState.Inactive), states(BatteryStatus(80, false)))
    }

    @Test
    fun connectivityWaitsOutShortBlips() = runTest {
        val online = MutableStateFlow(true)
        val seen = mutableListOf<TriggerState>()
        backgroundScope.launch { ConnectivityTrigger { online }.observe(mapOf("afterSeconds" to "20")).collect { seen += it } }
        runCurrent()

        online.value = false; runCurrent()
        advanceTimeBy(10.seconds.inWholeMilliseconds); runCurrent()
        online.value = true; runCurrent() // blip: back before 20s
        advanceTimeBy(30.seconds.inWholeMilliseconds); runCurrent()
        assertEquals(listOf<TriggerState>(TriggerState.Inactive), seen.distinct())

        online.value = false; runCurrent()
        advanceTimeBy(21.seconds.inWholeMilliseconds); runCurrent()
        assertEquals(TriggerState.Active("No internet connection"), seen.last())

        online.value = true; runCurrent()
        assertEquals(TriggerState.Inactive, seen.last())
    }
}

package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DAY = 24 * 60 * 60 * 1000L

class AppUsageTriggerTest {
    private val now = 100 * DAY
    private fun app(installedDaysAgo: Long, minutes: Long, pkg: String = "com.x") =
        ForegroundApp(pkg, "X", now - installedDaysAgo * DAY, minutes)

    private suspend fun result(app: ForegroundApp?, params: Map<String, String> = emptyMap()) =
        AppUsageTrigger({ flowOf(app) }, { now }).observe(params).toList().single()

    @Test
    fun aRecentlyInstalledAppTriggers() = runTest {
        assertEquals(TriggerState.Active("X was installed 3 days ago"), result(app(3, 500)))
        assertEquals(TriggerState.Active("X was installed today"), result(app(0, 500)))
    }

    @Test
    fun anOldAppTriggersOnlyIfRarelyUsed() = runTest {
        assertEquals(TriggerState.Active("You rarely use X"), result(app(60, 3)))
        assertEquals(TriggerState.Inactive, result(app(60, 120)))
    }

    @Test
    fun thresholdsCanBeTurnedOffAndAppsIgnored() = runTest {
        assertEquals(TriggerState.Inactive, result(app(1, 0), mapOf("newWithinDays" to "0", "rarelyUsedMinutes" to "0")))
        assertEquals(TriggerState.Inactive, result(app(1, 0, "com.skip"), mapOf("ignore" to "com.a, com.skip")))
        assertEquals(TriggerState.Inactive, result(null))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationTriggerTest {
    private fun kotlinx.coroutines.test.TestScope.collect(params: Map<String, String>, events: MutableSharedFlow<NotificationEvent>): MutableList<TriggerState> {
        val seen = mutableListOf<TriggerState>()
        backgroundScope.launch {
            NotificationTrigger({ events }, { testScheduler.currentTime }).observe(params).collect { seen += it }
        }
        return seen
    }

    @Test
    fun onlyChosenAppsPulse() = runTest {
        val events = MutableSharedFlow<NotificationEvent>()
        val seen = collect(mapOf("apps" to "com.chat, com.feed"), events)
        runCurrent()

        events.emit(NotificationEvent("com.other", "Other")); runCurrent()
        assertTrue(seen.isEmpty())

        events.emit(NotificationEvent("com.chat", "Chat")); runCurrent()
        assertEquals(TriggerState.Active("New notification from Chat"), seen.last())
        advanceTimeBy(61_000); runCurrent()
        assertEquals(TriggerState.Inactive, seen.last())
    }

    @Test
    fun needsTheConfiguredCountWithinTheWindowAcrossApps() = runTest {
        val events = MutableSharedFlow<NotificationEvent>()
        val seen = collect(mapOf("apps" to "com.chat,com.mail", "count" to "3", "windowMinutes" to "5"), events)
        runCurrent()

        events.emit(NotificationEvent("com.chat", "Chat")); runCurrent()
        advanceTimeBy(60_000)
        events.emit(NotificationEvent("com.mail", "Mail")); runCurrent()
        assertTrue(seen.isEmpty())

        advanceTimeBy(60_000)
        events.emit(NotificationEvent("com.chat", "Chat")); runCurrent()
        assertEquals(TriggerState.Active("3 notifications in 3 min (Chat, Mail)"), seen.last())
    }

    @Test
    fun oldNotificationsFallOutOfTheWindowAndABatchIsNotCountedTwice() = runTest {
        val events = MutableSharedFlow<NotificationEvent>()
        val seen = collect(mapOf("apps" to "com.chat", "count" to "2", "windowMinutes" to "2"), events)
        runCurrent()

        events.emit(NotificationEvent("com.chat", "Chat")); runCurrent()
        advanceTimeBy(3 * 60_000) // first one is now outside the window
        events.emit(NotificationEvent("com.chat", "Chat")); runCurrent()
        assertTrue(seen.isEmpty())

        events.emit(NotificationEvent("com.chat", "Chat")); runCurrent()
        assertEquals(1, seen.count { it is TriggerState.Active })

        // The batch was consumed: one more is not enough on its own.
        advanceTimeBy(61_000); runCurrent()
        events.emit(NotificationEvent("com.chat", "Chat")); runCurrent()
        assertEquals(1, seen.count { it is TriggerState.Active })
    }
}

class MotionTriggerTest {

    private fun steady(seconds: Int, magnitude: Double, startAt: Long = 0) =
        (0 until seconds * 5).map { MotionSample(startAt + it * 200L, magnitude) }

    @Test
    fun aStillPhoneNeverTriggers() = runTest {
        val states = MotionTrigger { flowOf(*steady(30, 9.81).toTypedArray()) }.observe(mapOf("threshold" to "3", "seconds" to "10")).toList()
        assertEquals(listOf(TriggerState.Inactive), states)
    }

    @Test
    fun sustainedShakingTriggersOnceTheWindowHasFilledAndStopsWhenItCalmsDown() = runTest {
        val shaking = steady(12, 15.0) // 5.2 m/s² away from gravity
        val calm = steady(15, 9.81, startAt = 12_000)
        val states = MotionTrigger { flowOf(*(shaking + calm).toTypedArray()) }
            .observe(mapOf("threshold" to "3", "seconds" to "10")).toList()
        assertEquals(listOf(TriggerState.Inactive, TriggerState.Active("The phone is moving a lot"), TriggerState.Inactive), states)
    }

    @Test
    fun aSingleJoltIsNotEnough() = runTest {
        val samples = steady(5, 9.81) + MotionSample(5_000, 40.0) + steady(5, 9.81, startAt = 5_200)
        val states = MotionTrigger { flowOf(*samples.toTypedArray()) }.observe(mapOf("threshold" to "3", "seconds" to "10")).toList()
        assertEquals(listOf(TriggerState.Inactive), states)
    }
}

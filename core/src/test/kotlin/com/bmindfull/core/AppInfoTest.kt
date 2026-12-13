package com.bmindfull.core

import kotlin.test.Test
import kotlin.test.assertEquals

class AppInfoTest {
    @Test
    fun nameIsStable() {
        assertEquals("bmindfull", AppInfo.NAME)
    }
}

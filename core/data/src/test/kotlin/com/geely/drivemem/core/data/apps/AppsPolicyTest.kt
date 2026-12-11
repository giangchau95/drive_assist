package com.geely.drivemem.core.data.apps

import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.apps.StoreBlock
import com.geely.drivemem.core.model.apps.StoreStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsPolicyTest {
    @Test
    fun `vehicle state first, then ModeHelper version`() {
        assertEquals(StoreBlock.NotParked, AppsPolicy.storeBlock(OtaFailure.NotParked, 30_000_000))
        assertEquals(StoreBlock.Charging, AppsPolicy.storeBlock(OtaFailure.Charging, 30_000_000))
        assertEquals(StoreBlock.VehicleStateUnknown, AppsPolicy.storeBlock(OtaFailure.VehicleStateUnknown, 30_000_000))
        assertEquals(StoreBlock.HelperMissing, AppsPolicy.storeBlock(null, -1))
        assertEquals(StoreBlock.HelperOutdated, AppsPolicy.storeBlock(null, 29_911_175))
        assertNull(AppsPolicy.storeBlock(null, 29_911_176))
    }

    @Test
    fun `only an unanswered start times out`() {
        val start = StoreStatus(StoreStatus.START, startedAtMs = 1_000)
        assertFalse(AppsPolicy.timedOut(start, 21_000))
        assertTrue(AppsPolicy.timedOut(start, 21_001))
        assertFalse(AppsPolicy.timedOut(StoreStatus("download", percent = 5), 99_999))
        assertFalse(AppsPolicy.timedOut(null, 99_999))
    }
}

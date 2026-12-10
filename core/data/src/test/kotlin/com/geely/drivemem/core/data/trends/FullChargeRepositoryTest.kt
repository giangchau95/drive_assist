package com.geely.drivemem.core.data.trends

import android.content.ContentValues
import com.geely.drivemem.core.engine.EngineHarness
import com.geely.drivemem.core.model.trends.TrendPeriod
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class FullChargeRepositoryTest {
    private lateinit var h: EngineHarness
    private lateinit var full: FullChargeRepository
    private val day = FullChargeRepository.DAY_MS

    @Before
    fun setUp() {
        h = EngineHarness()
        full = FullChargeRepository(RuntimeEnvironment.getApplication(), h.db, h.clock)
    }

    @After
    fun tearDown() {
        RuntimeEnvironment.getApplication().getSharedPreferences("trends_prefs", 0).edit().clear().commit()
        h.close()
    }

    private fun chargeTo(socEnd: Int, endMs: Long) {
        h.db.db().insert(
            "charge_session",
            null,
            ContentValues().apply {
                put("start_ms", endMs - 3_600_000)
                put("end_ms", endMs)
                put("soc_start", 40)
                put("soc_end", socEnd)
                put("kwh", 10.0)
            },
        )
    }

    @Test
    fun `counts from the first run until a 100 percent charge is known`() {
        full.touch()
        h.clock.advance(31 * day)
        val status = full.status()
        assertEquals(0L, status.lastFullMs)
        assertEquals(31, status.daysSince)
        assertTrue(status.isDue)
        assertNotNull(full.reminderDue())
    }

    @Test
    fun `a charge to 100 percent resets the count`() {
        full.touch()
        chargeTo(100, h.clock.wallMs() - 10 * day)
        chargeTo(90, h.clock.wallMs() - 2 * day)
        val status = full.status()
        assertEquals(10, status.daysSince)
        assertFalse(status.isDue)
        full.setIntervalDays(7)
        assertTrue(full.status().isDue)
    }

    @Test
    fun `a manual date wins when it is later, and a snooze hides the reminder`() {
        full.touch()
        chargeTo(100, h.clock.wallMs() - 40 * day)
        assertTrue(full.status().isDue)
        full.setManualFullMs(h.clock.wallMs() - day)
        assertEquals(1, full.status().daysSince)

        full.setManualFullMs(0)
        full.snooze(day)
        assertNull(full.reminderDue())
        h.clock.advance(day + 1)
        assertNotNull(full.reminderDue())
    }

    @Test
    fun `bar labels`() {
        assertEquals("7/3", DefaultTrendsRepository.barLabel("2026-03-07", TrendPeriod.DAY))
        assertEquals("3/26", DefaultTrendsRepository.barLabel("2026-03-01", TrendPeriod.MONTH))
    }
}

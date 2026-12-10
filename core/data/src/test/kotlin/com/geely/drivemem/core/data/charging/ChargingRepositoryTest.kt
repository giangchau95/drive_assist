package com.geely.drivemem.core.data.charging

import com.geely.drivemem.core.data.stats.StatsRepository
import com.geely.drivemem.core.data.trends.PricingRepository
import com.geely.drivemem.core.engine.EngineHarness
import com.geely.drivemem.core.engine.state.ChargeSession
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ChargingRepositoryTest {
    private lateinit var h: EngineHarness
    private lateinit var repo: DefaultChargingRepository

    @Before
    fun setUp() {
        h = EngineHarness()
        h.start()
        val app = RuntimeEnvironment.getApplication()
        val stats = StatsRepository(h.db, h.actor, h.trip, h.charge, h.clock, h.bus)
        repo = DefaultChargingRepository(h.db, h.charge, stats, PricingRepository(app, h.db, h.charge), h.clock, h.bus)
    }

    @After
    fun tearDown() = h.close()

    private fun charge(amps: Float, volts: Float, minutes: Int) {
        h.plugIn(amps, volts)
        h.thread.advanceBy(minutes * 60_000L)
        h.unplug()
        h.thread.advanceBy(ChargeSession.CHARGE_GRACE_PERIOD_MS + 10_000)
    }

    @Test
    fun `overview lists sessions newest first with totals and a cost can be typed`() = runBlocking {
        charge(16f, 220f, 30)
        h.thread.advanceBy(3_600_000)
        charge(100f, 400f, 10)
        val o = repo.overview(30)
        assertEquals(2, o.count)
        assertTrue(o.sessions[0].isDcfc)
        assertFalse(o.sessions[1].isDcfc)
        assertEquals(0, o.costedCount)
        assertEquals(30, o.balance.size)
        assertTrue(o.balance.sumOf { it.acKwh + it.dcKwh } > 0)

        var updates = 0
        h.bus.subscribe(ChargeSession.COST_UPDATED) { _, _ -> updates++ }
        repo.updateCost(o.sessions[0].id, 120_000.0)
        h.thread.runCurrent()
        assertEquals(1, updates)
        val after = repo.overview(30)
        assertEquals(1, after.costedCount)
        assertEquals(120_000.0, after.totalCost, 0.0)
    }

    @Test
    fun `curve has power points over the session`() = runBlocking {
        charge(16f, 220f, 20)
        val s = repo.overview(30).sessions.single()
        val curve = repo.curve(s)
        assertTrue(curve.powerKw.isNotEmpty())
        assertEquals(3.52f, curve.powerKw.maxOf { it.value }, 0.05f)
    }
}

package com.geely.drivemem.core.engine.demo

import com.geely.drivemem.core.database.CarDb
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DemoHistorySeederTest {
    @Test
    fun `a month of drives and charges lands in car db`() {
        val context = RuntimeEnvironment.getApplication()
        val db = CarDb(context, name = null)
        val seeder = DemoHistorySeeder(context, db, days = 30)
        val t0 = System.currentTimeMillis()
        seeder.seed()
        val ms = System.currentTimeMillis() - t0
        fun count(sql: String) = db.db().rawQuery(sql, null).use { it.moveToFirst(); it.getInt(0) }
        val trips = count("SELECT COUNT(*) FROM trip WHERE end_ms IS NOT NULL")
        val charges = count("SELECT COUNT(*) FROM charge_session")
        val days = count("SELECT COUNT(*) FROM daily_stat")
        println("all trips=" + count("SELECT COUNT(*) FROM trip") + " samples=" + count("SELECT COUNT(*) FROM telemetry_sample") + " gearD=" + count("SELECT COUNT(*) FROM telemetry_sample WHERE gear=8") + " park=" + count("SELECT COUNT(*) FROM park_session"))
        println("seed: $ms ms, trips=$trips charges=$charges daily_stat=$days odo=${seeder.car.odometer} soc=${seeder.car.soc}")
        assertTrue("trips $trips", trips >= 40)
        assertTrue("charges $charges", charges >= 4)
        assertTrue("daily_stat $days", days >= 20)
        assertTrue(seeder.alreadySeeded())
    }
}

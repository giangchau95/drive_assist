package com.geely.drivemem.core.testing

import com.geely.drivemem.core.data.vhal.VhalInspectorRepository
import com.geely.drivemem.core.model.vhal.VhalProperty
import com.geely.drivemem.core.model.vhal.VhalReport

class TestVhalInspectorRepository(
    var report: VhalReport = VhalReport(
        listOf(
            VhalProperty(0x11600309, 0, "EV_BATTERY_LEVEL", "Float", "28400", null),
            VhalProperty(0x11400401, 0, "CURRENT_GEAR", "Integer", "4", null),
            VhalProperty(557885165, 0, "DA: battery SoC", "Float", "72", null),
            VhalProperty(0x21402001, 0, null, "Integer", null, "IllegalStateException"),
            VhalProperty(0x21602002, 0, null, "Float", "12.5", null),
        ),
        scannedAtMs = 0,
        connected = true,
    ),
) : VhalInspectorRepository {
    var scans = 0
    val exports = mutableListOf<VhalReport>()

    override suspend fun scan(): VhalReport {
        scans++
        return report
    }

    override suspend fun export(report: VhalReport): String {
        exports += report
        return "/sdcard/Android/data/com.geely.drivemem/files/EX2_HAL_Report.json"
    }
}

package com.geely.drivemem.core.model.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectionAppsTest {
    @Test
    fun `recognises carplay and android auto`() {
        assertTrue(ProjectionApps.matches("com.google.android.projection.gearhead", "Android Auto"))
        assertTrue(ProjectionApps.matches("com.vendor.unknown", "Apple CarPlay"))
        assertTrue(ProjectionApps.matches("com.ecarx.carplay.ui", "x"))
        assertTrue(ProjectionApps.matches("com.vendor.app", "Android Auto"))
    }

    @Test
    fun `leaves other apps alone`() {
        assertFalse(ProjectionApps.matches("com.spotify.music", "Spotify"))
        assertFalse(ProjectionApps.matches("com.google.android.apps.maps", "Maps"))
    }
}

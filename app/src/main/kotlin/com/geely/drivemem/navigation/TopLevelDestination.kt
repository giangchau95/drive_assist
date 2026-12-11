package com.geely.drivemem.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.geely.drivemem.R

/**
 * Tabs of the left rail. Plain enum state in the shell ViewModel (no Navigation library):
 * a flat set of tabs on one screen does not need a back stack.
 */
enum class TopLevelDestination(@StringRes val label: Int, @DrawableRes val icon: Int?) {
    Home(R.string.tab_home, R.drawable.ic_home),
    Daily(R.string.tab_daily, R.drawable.ic_chart_bar),
    Charging(R.string.tab_charging, R.drawable.ic_ev_station),
    Trends(R.string.tab_trends, R.drawable.ic_chart_line),
    Apps(R.string.tab_apps, R.drawable.ic_cards_view),

    /** Opened from the update button at the bottom of the rail (drawn, has no icon resource). */
    Update(R.string.tab_update, null),

    /** Read-only VHAL list, opened from the Home tab. */
    Inspector(R.string.tab_inspector, null),
    ;

    companion object {
        val railTabs = listOf(Home, Daily, Charging, Trends, Apps)
    }
}

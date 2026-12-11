package com.geely.drivemem.feature.charging

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.geely.drivemem.core.data.charging.ChargingRepository
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.charging.ChargingProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToLong

@HiltViewModel
class ChargingBannerViewModel @Inject constructor(repository: ChargingRepository) : ViewModel() {
    val progress: StateFlow<ChargingProgress?> =
        repository.progress.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** "Charging 63% · +12.4 kWh" on top of the tabs while the car charges. Hidden otherwise. */
@Composable
fun ChargingBannerRoute(modifier: Modifier = Modifier, viewModel: ChargingBannerViewModel = hiltViewModel()) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    progress?.let { ChargingBanner(it, System.currentTimeMillis(), modifier) }
}

@Composable
fun ChargingBanner(progress: ChargingProgress, nowMs: Long, modifier: Modifier = Modifier) {
    val (line1, line2) = ChargingBannerText.of(progress, nowMs)
    DaCard(modifier.fillMaxWidth().padding(bottom = 12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Text(line1, style = DaTheme.typography.headline, color = DaTheme.colors.text)
        Spacer(Modifier.height(4.dp))
        Text(line2, style = DaTheme.typography.bodyDim, color = DaTheme.colors.textDim)
    }
}

object ChargingBannerText {
    fun of(p: ChargingProgress, nowMs: Long): Pair<String, String> {
        val line1 = String.format(Locale.US, com.geely.drivemem.core.model.tx("Charging  %d%%  ·  +%.1f kWh", "Đang sạc  %d%%  ·  +%.1f kWh"), p.soc, p.kwh)
        if (p.ratePctPerHour <= 0 || p.soc < 0) return line1 to com.geely.drivemem.core.model.tx("Estimating time left…", "Đang ước tính thời gian còn lại…")
        val clock = SimpleDateFormat("HH:mm", Locale.US)
        val sb = StringBuilder()
        if (p.soc < 80) {
            val h = (80 - p.soc) / p.ratePctPerHour
            sb.append(com.geely.drivemem.core.model.tx("To 80%: ~", "Tới 80%: ~")).append(dur(h)).append(" (").append(clock.format(Date(nowMs + (h * 3_600_000).toLong()))).append(")   ")
        }
        if (p.soc < 100) {
            val h = (100 - p.soc) / p.ratePctPerHour
            sb.append(com.geely.drivemem.core.model.tx("To 100%: ~", "Tới 100%: ~")).append(dur(h)).append(" (").append(clock.format(Date(nowMs + (h * 3_600_000).toLong()))).append(")")
        } else {
            sb.append(com.geely.drivemem.core.model.tx("Fully charged", "Đã sạc đầy"))
        }
        return line1 to sb.toString()
    }

    private fun dur(hours: Double): String {
        val min = (hours * 60).roundToLong()
        return when {
            min < 1 -> com.geely.drivemem.core.model.tx("<1 min", "<1 phút")
            min < 60 -> "$min " + com.geely.drivemem.core.model.tx("min", "phút")
            else -> "${min / 60} h ${min % 60} " + com.geely.drivemem.core.model.tx("min", "phút")
        }
    }
}

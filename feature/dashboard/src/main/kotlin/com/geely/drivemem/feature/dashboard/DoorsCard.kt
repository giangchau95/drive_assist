package com.geely.drivemem.feature.dashboard

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.home.CarOpening
import com.geely.drivemem.core.model.home.VehicleStatus

/**
 * Home "Doors" card: both sides of the car from the official EX2 photo; an open door is
 * outlined and filled in the warning colour (pulsing), with a line per door. Read-only.
 */
@Composable
internal fun DoorsCard(status: VehicleStatus, modifier: Modifier) {
    val c = DaTheme.colors
    val doors = status.doors
    val open = SIDE_DOORS.filter { doors[it] == true }
    val known = SIDE_DOORS.any { it in doors }
    val openNames = open.map { doorName(it) }
    DaCard(modifier, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
        com.geely.drivemem.core.designsystem.component.DaCardTitle(tr("Doors", "Cửa xe")) {
            val (label, color) = when {
                !known -> "—" to c.textDim
                open.isEmpty() -> tr("Closed", "Đã đóng") to c.good
                else -> tr("${open.size} open", "${open.size} mở") to c.warn
            }
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text(label, style = DaTheme.typography.caption.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1)
            }
        }
        val summary = when {
            !known -> tr("No door data", "Chưa có dữ liệu cửa")
            open.isEmpty() -> tr("All doors closed", "Tất cả cửa đã đóng")
            else -> openNames.joinToString(", ")
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth > 420.dp) {
                // Wide card: the car on the left, one line per door on the right.
                androidx.compose.foundation.layout.Row(Modifier.fillMaxSize(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    CarSides(doors, Modifier.weight(1.15f).fillMaxHeight().padding(vertical = 4.dp))
                    androidx.compose.foundation.layout.Column(
                        Modifier.weight(1f),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        SIDE_DOORS.forEach { DoorRow(doorName(it), doors[it]) }
                    }
                }
            } else {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                    CarSides(doors, Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp))
                    Text(
                        summary,
                        style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = if (open.isEmpty()) c.textDim else c.warn,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** One door in the list: name, and Open (warning) / Closed (dim) in a small tile. */
@Composable
private fun DoorRow(name: String, open: Boolean?) {
    val c = DaTheme.colors
    val color = when (open) { true -> c.warn; false -> c.good; null -> c.textDim }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clip(DaTheme.shapes.control)
            .background(if (open == true) c.warn.copy(alpha = 0.14f) else c.tile)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(color))
        androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
        Text(name, style = DaTheme.typography.label, color = c.text, maxLines = 1, modifier = Modifier.weight(1f))
        Text(
            when (open) { true -> tr("Open", "Mở"); false -> tr("Closed", "Đóng"); null -> "—" },
            style = DaTheme.typography.label.copy(fontWeight = FontWeight.Bold),
            color = color,
            maxLines = 1,
        )
    }
}

private val SIDE_DOORS = listOf(CarOpening.FrontLeft, CarOpening.FrontRight, CarOpening.RearLeft, CarOpening.RearRight)

@Composable
private fun doorName(d: CarOpening): String = when (d) {
    CarOpening.FrontLeft -> tr("Front left", "Trước trái")
    CarOpening.FrontRight -> tr("Front right", "Trước phải")
    CarOpening.RearLeft -> tr("Rear left", "Sau trái")
    CarOpening.RearRight -> tr("Rear right", "Sau phải")
    CarOpening.Hood -> tr("Hood", "Nắp capo")
    CarOpening.Trunk -> tr("Trunk", "Cốp")
}

@Composable
private fun doorSwing(open: Boolean?): Float {
    val t by animateFloatAsState(
        if (open == true) 1f else 0f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "door",
    )
    return t
}

/**
 * Door outlines on the side photo (res/drawable-nodpi/ex2_side.webp: the car's RIGHT side, nose
 * to the right), as fractions of the image. The left side is the same photo mirrored.
 */
private val FRONT_DOOR = listOf(
    0.531f to 0.041f, 0.623f to 0.068f, 0.701f to 0.194f, 0.738f to 0.273f, 0.766f to 0.308f,
    0.769f to 0.729f, 0.533f to 0.740f,
)
private val REAR_DOOR = listOf(
    0.311f to 0.057f, 0.531f to 0.041f, 0.533f to 0.740f, 0.385f to 0.747f, 0.373f to 0.615f,
    0.344f to 0.490f, 0.316f to 0.387f, 0.305f to 0.296f,
)

/** Both sides of the car from the official EX2 photo; open doors glow in the warning colour. */
@Composable
private fun CarSides(doors: Map<CarOpening, Boolean>, modifier: Modifier) {
    androidx.compose.foundation.layout.Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly) {
        SideView(tr("Left side", "Bên trái"), front = doors[CarOpening.FrontLeft], rear = doors[CarOpening.RearLeft], mirrored = true, Modifier.weight(1f).fillMaxWidth())
        SideView(tr("Right side", "Bên phải"), front = doors[CarOpening.FrontRight], rear = doors[CarOpening.RearRight], mirrored = false, Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
private fun SideView(label: String, front: Boolean?, rear: Boolean?, mirrored: Boolean, modifier: Modifier) {
    val c = DaTheme.colors
    val f = doorSwing(front)
    val r = doorSwing(rear)
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.45f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    val warn = c.warn
    val photo = androidx.compose.ui.res.painterResource(R.drawable.ex2_side)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            // Fit the photo (aspect of the file) inside, centred.
            val src = photo.intrinsicSize
            val scale = minOf(size.width / src.width, size.height / src.height)
            val w = src.width * scale
            val h = src.height * scale
            val ox = (size.width - w) / 2
            val oy = (size.height - h) / 2
            fun pt(fx: Float, fy: Float) = Offset(ox + w * (if (mirrored) 1f - fx else fx), oy + h * fy)
            translate(ox, oy) {
                scale(if (mirrored) -1f else 1f, 1f, pivot = Offset(w / 2, h / 2)) {
                    with(photo) { draw(Size(w, h)) }
                }
            }
            listOf(FRONT_DOOR to f, REAR_DOOR to r).forEach { (shape, t0) ->
                val t = t0.coerceIn(0f, 1f)
                if (t <= 0.02f) return@forEach
                val path = Path().apply {
                    shape.forEachIndexed { i, (x, y) -> val p = pt(x, y); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
                    close()
                }
                drawPath(path, warn.copy(alpha = 0.42f * t * (0.6f + 0.4f * pulse)))
                drawPath(path, warn.copy(alpha = 0.95f * t), style = Stroke(2.5.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
        Text(
            label,
            style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = c.textDim,
            modifier = Modifier.align(if (mirrored) androidx.compose.ui.Alignment.TopEnd else androidx.compose.ui.Alignment.TopStart),
        )
    }
}

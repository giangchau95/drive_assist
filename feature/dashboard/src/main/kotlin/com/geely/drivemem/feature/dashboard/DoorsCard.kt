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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.geely.drivemem.core.designsystem.component.DaCard
import com.geely.drivemem.core.designsystem.i18n.tr
import com.geely.drivemem.core.designsystem.theme.DaTheme
import com.geely.drivemem.core.model.home.CarOpening
import com.geely.drivemem.core.model.home.VehicleStatus

/** Largest swing of an open door in the drawing, degrees. */
private const val DOOR_OPEN_DEG = 58f

/**
 * Home "Doors" card: the car seen from above, front up. An open door swings out on its hinge
 * and turns the warning colour; a closed door folds back into the body. Read-only.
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
        TopViewCar(doors, Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp))
        Text(
            when {
                !known -> tr("No door data", "Chưa có dữ liệu cửa")
                open.isEmpty() -> tr("All doors closed", "Tất cả cửa đã đóng")
                else -> openNames.joinToString(", ")
            },
            style = DaTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = if (open.isEmpty()) c.textDim else c.warn,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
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

/** Top view of the car, front up, with animated doors. */
@Composable
private fun TopViewCar(doors: Map<CarOpening, Boolean>, modifier: Modifier) {
    val c = DaTheme.colors
    val fl = doorSwing(doors[CarOpening.FrontLeft])
    val fr = doorSwing(doors[CarOpening.FrontRight])
    val rl = doorSwing(doors[CarOpening.RearLeft])
    val rr = doorSwing(doors[CarOpening.RearRight])
    val hood = doorSwing(doors[CarOpening.Hood])
    val trunk = doorSwing(doors[CarOpening.Trunk])
    // Open doors pulse softly so they catch the eye.
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    val body = c.cardHigh
    val outline = c.stroke
    val glass = c.cool.copy(alpha = 0.28f)
    val closed = c.textDim
    val warn = c.warn
    val head = c.accent
    val tail = c.danger
    val wheel = c.textDim.copy(alpha = 0.45f)

    Canvas(modifier) {
        // Fit the car: length:width about 2.25:1, room left and right for open doors.
        var carW = size.width * 0.42f
        var carH = carW * 2.25f
        if (carH > size.height * 0.98f) {
            carH = size.height * 0.98f
            carW = carH / 2.25f
        }
        val left = (size.width - carW) / 2
        val top = (size.height - carH) / 2
        fun y(f: Float) = top + carH * f
        fun x(f: Float) = left + carW * f

        // Wheels, under the body.
        val wheelW = carW * 0.13f
        val wheelH = carH * 0.12f
        listOf(0.14f, 0.73f).forEach { fy ->
            listOf(left - wheelW * 0.35f, left + carW - wheelW * 0.65f).forEach { wx ->
                drawRoundRect(wheel, Offset(wx, y(fy)), Size(wheelW, wheelH), CornerRadius(wheelW * 0.35f))
            }
        }

        // Body.
        val corner = CornerRadius(carW * 0.34f, carW * 0.42f)
        drawRoundRect(body, Offset(left, top), Size(carW, carH), corner)
        drawRoundRect(outline, Offset(left, top), Size(carW, carH), corner, style = Stroke(1.5.dp.toPx()))

        // Hood / trunk highlight (only where the car reports them).
        if (hood > 0.01f) drawRoundRect(warn.copy(alpha = 0.35f * hood * pulse), Offset(x(0.08f), y(0.02f)), Size(carW * 0.84f, carH * 0.22f), CornerRadius(carW * 0.3f))
        if (trunk > 0.01f) drawRoundRect(warn.copy(alpha = 0.35f * trunk * pulse), Offset(x(0.08f), y(0.82f)), Size(carW * 0.84f, carH * 0.16f), CornerRadius(carW * 0.3f))

        // Glass: windshield, roof, rear window.
        drawPath(trapezoid(x(0.14f), x(0.86f), y(0.27f), x(0.22f), x(0.78f), y(0.36f)), glass)
        drawRoundRect(c.card.copy(alpha = 0.55f), Offset(x(0.2f), y(0.37f)), Size(carW * 0.6f, carH * 0.33f), CornerRadius(carW * 0.08f))
        drawPath(trapezoid(x(0.22f), x(0.78f), y(0.71f), x(0.16f), x(0.84f), y(0.79f)), glass)

        // Lights.
        val lightW = 3.dp.toPx()
        drawLine(head, Offset(x(0.12f), y(0.035f)), Offset(x(0.32f), y(0.02f)), lightW, StrokeCap.Round)
        drawLine(head, Offset(x(0.88f), y(0.035f)), Offset(x(0.68f), y(0.02f)), lightW, StrokeCap.Round)
        drawLine(tail, Offset(x(0.1f), y(0.975f)), Offset(x(0.3f), y(0.985f)), lightW, StrokeCap.Round)
        drawLine(tail, Offset(x(0.9f), y(0.975f)), Offset(x(0.7f), y(0.985f)), lightW, StrokeCap.Round)

        // Side doors: hinge at the front edge, panel along the body side.
        val doorStroke = carW * 0.075f
        val frontLen = carH * 0.2f
        val rearLen = carH * 0.18f
        door(Offset(left, y(0.335f)), frontLen, fl, leftSide = true, doorStroke, closed, warn, pulse, doors.containsKey(CarOpening.FrontLeft), mirror = true)
        door(Offset(left + carW, y(0.335f)), frontLen, fr, leftSide = false, doorStroke, closed, warn, pulse, doors.containsKey(CarOpening.FrontRight), mirror = true)
        door(Offset(left, y(0.545f)), rearLen, rl, leftSide = true, doorStroke, closed, warn, pulse, doors.containsKey(CarOpening.RearLeft), mirror = false)
        door(Offset(left + carW, y(0.545f)), rearLen, rr, leftSide = false, doorStroke, closed, warn, pulse, doors.containsKey(CarOpening.RearRight), mirror = false)
    }
}

private fun trapezoid(tl: Float, tr: Float, ty: Float, bl: Float, br: Float, by: Float) = Path().apply {
    moveTo(tl, ty); lineTo(tr, ty); lineTo(br, by); lineTo(bl, by); close()
}

/**
 * One side door. [t] 0 = closed, 1 = fully open (may overshoot a little with the spring).
 * Left doors swing clockwise (out to the left), right doors anticlockwise.
 */
private fun DrawScope.door(
    hinge: Offset,
    length: Float,
    t: Float,
    leftSide: Boolean,
    stroke: Float,
    closed: Color,
    warn: Color,
    pulse: Float,
    known: Boolean,
    mirror: Boolean,
) {
    val angle = DOOR_OPEN_DEG * t
    val open = t > 0.02f
    if (open) {
        // Swept area and the gap in the body.
        drawArc(
            color = warn.copy(alpha = 0.22f * t.coerceIn(0f, 1f)),
            startAngle = if (leftSide) 90f else 90f - angle,
            sweepAngle = angle,
            useCenter = true,
            topLeft = Offset(hinge.x - length, hinge.y - length),
            size = Size(length * 2, length * 2),
        )
        drawLine(warn.copy(alpha = 0.55f * pulse), hinge, Offset(hinge.x, hinge.y + length), stroke * 0.45f, StrokeCap.Round)
    }
    val color = when {
        !known -> closed.copy(alpha = 0.35f)
        else -> lerp(closed, warn, t.coerceIn(0f, 1f))
    }
    rotate(if (leftSide) angle else -angle, pivot = hinge) {
        // Closed: the panel sits on the body edge, a hair inside.
        val inset = if (leftSide) stroke * 0.5f else -stroke * 0.5f
        val shift = inset * (1f - t.coerceIn(0f, 1f))
        drawLine(color, Offset(hinge.x + shift, hinge.y), Offset(hinge.x + shift, hinge.y + length), stroke, StrokeCap.Round)
        // Mirror nub.
        if (mirror) {
            val dir = if (leftSide) -1f else 1f
            drawLine(color, Offset(hinge.x + shift, hinge.y + stroke), Offset(hinge.x + shift + dir * stroke * 1.4f, hinge.y + stroke * 0.4f), stroke * 0.6f, StrokeCap.Round)
        }
    }
}

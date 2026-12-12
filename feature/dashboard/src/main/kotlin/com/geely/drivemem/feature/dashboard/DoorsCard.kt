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
        val summary = when {
            !known -> tr("No door data", "Chưa có dữ liệu cửa")
            open.isEmpty() -> tr("All doors closed", "Tất cả cửa đã đóng")
            else -> openNames.joinToString(", ")
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth > 420.dp) {
                // Wide card: the car on the left, one line per door on the right.
                androidx.compose.foundation.layout.Row(Modifier.fillMaxSize(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TopViewCar(doors, Modifier.weight(1.15f).fillMaxHeight().padding(vertical = 4.dp))
                    androidx.compose.foundation.layout.Column(
                        Modifier.weight(1f),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        SIDE_DOORS.forEach { DoorRow(doorName(it), doors[it]) }
                    }
                }
            } else {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                    TopViewCar(doors, Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp))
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

/** Paint of the drawing: a silver EX2 with the black roof and glass of the real car. */
private object CarPaint {
    val silverEdge = Color(0xFF5F646C)
    val silverMid = Color(0xFFAEB3B9)
    val silverHigh = Color(0xFFE3E6EA)
    val outline = Color(0xFF3F434A)
    val glass = Color(0xFF15181D)
    val glassHigh = Color(0xFF3A3F47)
    val tyre = Color(0xFF0E1013)
    val cabin = Color(0xFF2B2F36)
    val seat = Color(0xFF4A4F57)
    val led = Color(0xFFEAF4FF)
    val tail = Color(0xFFE5303C)
}

/**
 * Top view of the EX2, front up: silver body, black roof and glass in one piece (as on the car),
 * mirrors, LED strip in front and wrap-around tail lights. Side doors swing out on their front
 * hinge, turn the warning colour and show the cabin behind them.
 */
@Composable
private fun TopViewCar(doors: Map<CarOpening, Boolean>, modifier: Modifier) {
    val c = DaTheme.colors
    val swing = SIDE_DOORS.associateWith { doorSwing(doors[it]) }
    val hood = doorSwing(doors[CarOpening.Hood])
    val trunk = doorSwing(doors[CarOpening.Trunk])
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    val warn = c.warn
    val shadow = Color.Black.copy(alpha = if (c.text.luminanceApprox() > 0.5f) 0.45f else 0.18f)

    Canvas(modifier) {
        // Fit: length / width of the EX2 is about 2.29; leave room on both sides for open doors.
        var w = size.width * 0.38f
        var h = w * 2.29f
        if (h > size.height * 0.96f) {
            h = size.height * 0.96f
            w = h / 2.29f
        }
        val ox = (size.width - w) / 2
        val oy = (size.height - h) / 2
        fun p(fx: Float, fy: Float) = Offset(ox + w * fx, oy + h * fy)

        // Soft ground shadow.
        for (i in 3 downTo 1) {
            val g = i * w * 0.035f
            drawRoundRect(shadow.copy(alpha = shadow.alpha / (i + 1)), Offset(ox - g, oy + h * 0.02f - g / 2), Size(w + g * 2, h + g), CornerRadius(w * 0.4f))
        }

        // Tyres, peeking out under the body.
        listOf(0.115f, 0.765f).forEach { fy ->
            listOf(-0.035f, 0.905f).forEach { fx ->
                drawRoundRect(CarPaint.tyre, p(fx, fy), Size(w * 0.13f, h * 0.125f), CornerRadius(w * 0.04f))
            }
        }

        // Body with a metallic sheen across.
        val body = bodyPath(ox, oy, w, h)
        val sheen = Brush.horizontalGradient(
            0f to CarPaint.silverEdge, 0.12f to CarPaint.silverMid, 0.32f to CarPaint.silverHigh,
            0.5f to CarPaint.silverMid, 0.68f to CarPaint.silverHigh, 0.88f to CarPaint.silverMid, 1f to CarPaint.silverEdge,
            startX = ox, endX = ox + w,
        )
        drawPath(body, sheen)
        SIDE_DOORS.forEach { d ->
            val t = swing.getValue(d).coerceIn(0f, 1f)
            if (t <= 0.02f) return@forEach
            val (y0, y1) = doorSpan(d)
            val left = d == CarOpening.FrontLeft || d == CarOpening.RearLeft
            val x0 = if (left) 0.0f else 0.86f
            drawRect(CarPaint.cabin.copy(alpha = t), p(x0, y0), Size(w * 0.14f, h * (y1 - y0)))
            // Cabin and a seat show through the opening.
            drawRect(CarPaint.seat.copy(alpha = t), p(x0 + (if (left) 0.05f else 0.02f), y0 + 0.035f), Size(w * 0.07f, h * (y1 - y0 - 0.07f)))
        }
        drawPath(body, CarPaint.outline, style = Stroke(1.2.dp.toPx()))

        // Hood centre crease and front LED strip.
        drawLine(CarPaint.silverEdge.copy(alpha = 0.5f), p(0.5f, 0.07f), p(0.5f, 0.2f), 1.dp.toPx())
        val ledW = 2.6.dp.toPx()
        // Dark bezel under the LEDs so they read on silver.
        drawLine(CarPaint.glass, p(0.15f, 0.047f), p(0.85f, 0.047f), ledW * 2.2f, StrokeCap.Round)
        drawLine(CarPaint.glass, p(0.15f, 0.047f), p(0.38f, 0.024f), ledW * 2.2f, StrokeCap.Round)
        drawLine(CarPaint.glass, p(0.85f, 0.047f), p(0.62f, 0.024f), ledW * 2.2f, StrokeCap.Round)
        drawLine(CarPaint.led, p(0.16f, 0.045f), p(0.38f, 0.022f), ledW, StrokeCap.Round)
        drawLine(CarPaint.led, p(0.84f, 0.045f), p(0.62f, 0.022f), ledW, StrokeCap.Round)
        drawLine(CarPaint.led.copy(alpha = 0.7f), p(0.38f, 0.022f), p(0.62f, 0.022f), ledW * 0.5f, StrokeCap.Round)

        // Roof and glass, black in one piece, with reflections.
        val glass = glassPath(ox, oy, w, h)
        drawPath(glass, Brush.verticalGradient(listOf(CarPaint.glassHigh, CarPaint.glass, CarPaint.glass, CarPaint.glassHigh.copy(alpha = 0.9f)), startY = oy + h * 0.24f, endY = oy + h * 0.9f))
        drawRoundRect(Color.White.copy(alpha = 0.06f), p(0.24f, 0.4f), Size(w * 0.52f, h * 0.36f), CornerRadius(w * 0.08f))
        drawLine(Color.White.copy(alpha = 0.18f), p(0.22f, 0.245f), p(0.4f, 0.225f), 1.5.dp.toPx(), StrokeCap.Round)
        drawLine(Color.Black.copy(alpha = 0.5f), p(0.15f, 0.35f), p(0.85f, 0.35f), 1.dp.toPx()) // windshield top
        drawLine(Color.Black.copy(alpha = 0.5f), p(0.17f, 0.8f), p(0.83f, 0.8f), 1.dp.toPx()) // rear glass top
        drawLine(CarPaint.tail, p(0.42f, 0.84f), p(0.58f, 0.84f), 2.dp.toPx(), StrokeCap.Round) // high brake light

        // Wrap-around tail lights.
        val tailPath = Path().apply {
            moveTo(ox + w * 0.05f, oy + h * 0.915f); quadraticTo(ox + w * 0.08f, oy + h * 0.965f, ox + w * 0.33f, oy + h * 0.968f)
            moveTo(ox + w * 0.95f, oy + h * 0.915f); quadraticTo(ox + w * 0.92f, oy + h * 0.965f, ox + w * 0.67f, oy + h * 0.968f)
        }
        drawPath(tailPath, CarPaint.tail, style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round))

        // Hood / trunk highlight (only where the car reports them).
        if (hood > 0.01f) drawPath(hoodPath(ox, oy, w, h), warn.copy(alpha = 0.45f * hood * pulse))
        if (trunk > 0.01f) drawRoundRect(warn.copy(alpha = 0.45f * trunk * pulse), p(0.12f, 0.885f), Size(w * 0.76f, h * 0.09f), CornerRadius(w * 0.1f))

        // Door shut lines on the shoulders.
        val shut = CarPaint.outline.copy(alpha = 0.8f)
        listOf(0.335f, 0.525f, 0.705f).forEach { fy ->
            drawLine(shut, p(0.0f, fy), p(0.15f, fy), 1.dp.toPx())
            drawLine(shut, p(0.85f, fy), p(1.0f, fy), 1.dp.toPx())
        }

        // Mirrors on short stalks.
        listOf(true, false).forEach { left ->
            val sx = if (left) -0.17f else 1.03f
            drawLine(CarPaint.glass, p(if (left) 0.06f else 0.94f, 0.3f), p(if (left) -0.06f else 1.06f, 0.285f), w * 0.025f, StrokeCap.Round)
            drawRoundRect(CarPaint.glass, p(sx, 0.268f), Size(w * 0.14f, h * 0.035f), CornerRadius(w * 0.05f))
        }

        // Door panels: closed they lie on the shoulder; open they swing out on the front hinge.
        SIDE_DOORS.forEach { d ->
            val t = swing.getValue(d)
            if (t.coerceIn(0f, 1f) <= 0.02f) return@forEach
            val (y0, y1) = doorSpan(d)
            val left = d == CarOpening.FrontLeft || d == CarOpening.RearLeft
            val hinge = p(if (left) 0.02f else 0.98f, y0)
            val len = h * (y1 - y0)
            val thick = w * 0.075f
            val angle = DOOR_OPEN_DEG * t
            // Swept area.
            drawArc(
                color = warn.copy(alpha = 0.18f * t.coerceIn(0f, 1f)),
                startAngle = if (left) 90f else 90f - angle,
                sweepAngle = angle,
                useCenter = true,
                topLeft = Offset(hinge.x - len, hinge.y - len),
                size = Size(len * 2, len * 2),
            )
            rotate(if (left) angle else -angle, pivot = hinge) {
                val x = if (left) hinge.x - thick else hinge.x
                val panel = lerp(CarPaint.silverMid, warn, 0.75f * t.coerceIn(0f, 1f))
                drawRoundRect(panel, Offset(x, hinge.y), Size(thick, len), CornerRadius(thick * 0.45f))
                // Inner trim on the cabin side, and a glowing edge.
                val innerX = if (left) hinge.x - thick * 0.28f else hinge.x
                drawRoundRect(CarPaint.cabin, Offset(innerX, hinge.y + len * 0.08f), Size(thick * 0.28f, len * 0.84f), CornerRadius(thick * 0.14f))
                drawRoundRect(warn.copy(alpha = 0.9f * pulse), Offset(x, hinge.y), Size(thick, len), CornerRadius(thick * 0.45f), style = Stroke(1.6.dp.toPx()))
            }
        }
    }
}

/** Front-to-back span of a side door, as fractions of the car length. */
private fun doorSpan(d: CarOpening): Pair<Float, Float> = when (d) {
    CarOpening.FrontLeft, CarOpening.FrontRight -> 0.335f to 0.525f
    else -> 0.525f to 0.705f
}

/** Outline of the body seen from above: rounded nose, straight flanks, squarer tail. */
private fun bodyPath(ox: Float, oy: Float, w: Float, h: Float) = Path().apply {
    fun X(f: Float) = ox + w * f
    fun Y(f: Float) = oy + h * f
    moveTo(X(0.5f), Y(0f))
    cubicTo(X(0.76f), Y(0f), X(0.93f), Y(0.012f), X(0.965f), Y(0.06f))
    cubicTo(X(0.995f), Y(0.1f), X(1f), Y(0.15f), X(1f), Y(0.22f))
    cubicTo(X(1f), Y(0.45f), X(0.99f), Y(0.62f), X(0.995f), Y(0.84f))
    cubicTo(X(1f), Y(0.93f), X(0.985f), Y(0.975f), X(0.92f), Y(0.99f))
    cubicTo(X(0.78f), Y(1.003f), X(0.22f), Y(1.003f), X(0.08f), Y(0.99f))
    cubicTo(X(0.015f), Y(0.975f), X(0f), Y(0.93f), X(0.005f), Y(0.84f))
    cubicTo(X(0.01f), Y(0.62f), X(0f), Y(0.45f), X(0f), Y(0.22f))
    cubicTo(X(0f), Y(0.15f), X(0.005f), Y(0.1f), X(0.035f), Y(0.06f))
    cubicTo(X(0.07f), Y(0.012f), X(0.24f), Y(0f), X(0.5f), Y(0f))
    close()
}

/** Windshield, roof and rear glass: one black shape, as on the two-tone EX2. */
private fun glassPath(ox: Float, oy: Float, w: Float, h: Float) = Path().apply {
    fun X(f: Float) = ox + w * f
    fun Y(f: Float) = oy + h * f
    moveTo(X(0.2f), Y(0.235f))
    cubicTo(X(0.36f), Y(0.205f), X(0.64f), Y(0.205f), X(0.8f), Y(0.235f))
    cubicTo(X(0.85f), Y(0.27f), X(0.865f), Y(0.33f), X(0.865f), Y(0.4f))
    lineTo(X(0.865f), Y(0.81f))
    cubicTo(X(0.865f), Y(0.865f), X(0.8f), Y(0.89f), X(0.7f), Y(0.895f))
    lineTo(X(0.3f), Y(0.895f))
    cubicTo(X(0.2f), Y(0.89f), X(0.135f), Y(0.865f), X(0.135f), Y(0.81f))
    lineTo(X(0.135f), Y(0.41f))
    cubicTo(X(0.135f), Y(0.33f), X(0.15f), Y(0.27f), X(0.2f), Y(0.235f))
    close()
}

/** Hood panel, for the hood-open highlight. */
private fun hoodPath(ox: Float, oy: Float, w: Float, h: Float) = Path().apply {
    fun X(f: Float) = ox + w * f
    fun Y(f: Float) = oy + h * f
    moveTo(X(0.12f), Y(0.06f))
    cubicTo(X(0.3f), Y(0.03f), X(0.7f), Y(0.03f), X(0.88f), Y(0.06f))
    lineTo(X(0.84f), Y(0.24f))
    cubicTo(X(0.64f), Y(0.22f), X(0.36f), Y(0.22f), X(0.16f), Y(0.24f))
    close()
}

private fun Color.luminanceApprox(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

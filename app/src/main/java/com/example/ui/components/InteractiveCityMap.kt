package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MapArterialDark
import com.example.ui.theme.MapArterialLight
import com.example.ui.theme.MapBlockDark
import com.example.ui.theme.MapBlockLight
import com.example.ui.theme.MapParkDark
import com.example.ui.theme.MapParkLight
import com.example.ui.theme.MapRoadDark
import com.example.ui.theme.MapRoadLight
import com.example.ui.theme.MapWaterDark
import com.example.ui.theme.MapWaterLight
import kotlin.math.sin

@Composable
fun InteractiveCityMap(
    showRoute: Boolean,
    rideProgress: Float,
    matchingActive: Boolean,
    modifier: Modifier = Modifier,
    deviationAlert: Boolean = false
) {
    val isDark = isSystemInDarkTheme()
    val blockColor = if (isDark) MapBlockDark else MapBlockLight
    val roadColor = if (isDark) MapRoadDark else MapRoadLight
    val arterialColor = if (isDark) MapArterialDark else MapArterialLight
    val parkColor = if (isDark) MapParkDark else MapParkLight
    val waterColor = if (isDark) MapWaterDark else MapWaterLight
    val routeColor = MaterialTheme.colorScheme.primary
    val safeColor = MaterialTheme.colorScheme.secondary
    val alertColor = MaterialTheme.colorScheme.error

    val infinite = rememberInfiniteTransition(label = "map_motion")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // City blocks base
        drawRect(color = blockColor)

        // Parks & river zones for spatial warmth
        drawRoundRect(
            color = parkColor,
            topLeft = Offset(w * 0.06f, h * 0.14f),
            size = Size(w * 0.28f, h * 0.19f),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
        )
        drawRoundRect(
            color = parkColor,
            topLeft = Offset(w * 0.68f, h * 0.42f),
            size = Size(w * 0.24f, h * 0.16f),
            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
        )
        val riverPath = Path().apply {
            moveTo(0f, h * 0.07f)
            cubicTo(w * 0.35f, h * 0.02f, w * 0.65f, h * 0.13f, w, h * 0.08f)
        }
        drawPath(
            path = riverPath,
            color = waterColor,
            style = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Round)
        )

        // Secondary street grid
        val gridStroke = 7.dp.toPx()
        for (i in 1..6) {
            val y = h * (i * 0.145f)
            drawLine(
                color = roadColor,
                start = Offset(0f, y),
                end = Offset(w, y + (if (i % 2 == 0) 14f else -10f)),
                strokeWidth = gridStroke
            )
        }
        for (i in 1..5) {
            val x = w * (i * 0.175f)
            drawLine(
                color = roadColor,
                start = Offset(x, 0f),
                end = Offset(x + (if (i % 2 == 0) -18f else 22f), h),
                strokeWidth = gridStroke
            )
        }

        // Major diagonal boulevard
        val arterialStroke = 14.dp.toPx()
        drawLine(
            color = arterialColor,
            start = Offset(-20f, h * 0.66f),
            end = Offset(w + 20f, h * 0.22f),
            strokeWidth = arterialStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = roadColor,
            start = Offset(-20f, h * 0.66f),
            end = Offset(w + 20f, h * 0.22f),
            strokeWidth = 9.dp.toPx(),
            cap = StrokeCap.Round
        )

        val pickup = Offset(w * 0.26f, h * 0.48f)
        val destination = Offset(w * 0.78f, h * 0.21f)

        // Nearby verified female drivers (ambient movement)
        val nearbyOffsets = listOf(
            Offset(w * 0.19f + sin(drift) * 14f, h * 0.34f),
            Offset(w * 0.56f, h * 0.41f + sin(drift + 1.8f) * 12f),
            Offset(w * 0.43f + sin(drift + 3.2f) * 16f, h * 0.26f),
            Offset(w * 0.74f, h * 0.50f + sin(drift + 4.5f) * 10f)
        )

        if (!showRoute) {
            nearbyOffsets.forEach { carPos ->
                drawCircle(
                    color = routeColor.copy(alpha = 0.18f),
                    radius = 15.dp.toPx(),
                    center = carPos
                )
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = carPos
                )
                drawCircle(
                    color = routeColor,
                    radius = 6.dp.toPx(),
                    center = carPos
                )
            }
        }

        if (showRoute) {
            val routePath = Path().apply {
                moveTo(pickup.x, pickup.y)
                cubicTo(
                    w * 0.42f, h * 0.48f,
                    w * 0.48f, h * 0.27f,
                    destination.x, destination.y
                )
            }
            // Route glow
            drawPath(
                path = routePath,
                color = routeColor.copy(alpha = 0.20f),
                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Route core
            drawPath(
                path = routePath,
                color = routeColor,
                style = Stroke(
                    width = 5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = if (rideProgress == 0f) {
                        PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                    } else null
                )
            )

            // Active driver car moving along the route curve
            if (rideProgress > 0f) {
                val measure = PathMeasure().apply { setPath(routePath, false) }
                val pos = measure.getPosition(measure.length * rideProgress.coerceIn(0f, 1f))
                val activeCarColor = if (deviationAlert) alertColor else safeColor
                drawCircle(
                    color = activeCarColor.copy(alpha = if (deviationAlert) (1f - pulse) * 0.45f else 0.22f),
                    radius = (if (deviationAlert) 24.dp.toPx() + pulse * 30.dp.toPx() else 18.dp.toPx() + pulse * 10.dp.toPx()),
                    center = pos
                )
                drawCircle(
                    color = Color.White,
                    radius = 12.dp.toPx(),
                    center = pos
                )
                drawCircle(
                    color = activeCarColor,
                    radius = 8.dp.toPx(),
                    center = pos
                )
            }

            // Destination pin
            drawCircle(
                color = routeColor.copy(alpha = 0.20f),
                radius = 18.dp.toPx(),
                center = destination
            )
            drawCircle(
                color = Color.White,
                radius = 10.dp.toPx(),
                center = destination
            )
            drawCircle(
                color = routeColor,
                radius = 6.dp.toPx(),
                center = destination
            )
        }

        // User pickup radar pulse
        val radarRadius = if (matchingActive) {
            24.dp.toPx() + pulse * 72.dp.toPx()
        } else {
            18.dp.toPx() + pulse * 26.dp.toPx()
        }
        drawCircle(
            color = (if (matchingActive) routeColor else safeColor).copy(alpha = (1f - pulse) * 0.35f),
            radius = radarRadius,
            center = pickup
        )
        drawCircle(
            color = Color.White,
            radius = 11.dp.toPx(),
            center = pickup
        )
        drawCircle(
            color = safeColor,
            radius = 7.dp.toPx(),
            center = pickup
        )
    }
}

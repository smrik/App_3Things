package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.random.Random

data class ConfettiParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var size: Float,
    var color: Color,
    var rotation: Float,
    var rotationSpeed: Float,
    var alpha: Float = 1f,
    val type: Int = Random.nextInt(3) // 0: circle, 1: rect, 2: triangle
)

@Composable
fun ConfettiOverlay(
    triggerCount: Int,
    modifier: Modifier = Modifier
) {
    if (triggerCount == 0) return

    val particles = remember { mutableStateListOf<ConfettiParticle>() }

    // Spawn burst when triggerCount changes
    LaunchedEffect(triggerCount) {
        if (triggerCount > 0) {
            // Spawn 60 particles from left and right bottom corners of the screen
            repeat(30) {
                // Left corner burst, spraying up-right
                particles.add(
                    ConfettiParticle(
                        x = 100f,
                        y = 1800f, // Fallback bottom-left coordinates (will be adjusted dynamically relative to canvas size)
                        vx = Random.nextFloat() * 18f + 8f,
                        vy = -(Random.nextFloat() * 25f + 15f),
                        size = Random.nextFloat() * 15f + 10f,
                        color = generatePastelColor(),
                        rotation = Random.nextFloat() * 360f,
                        rotationSpeed = Random.nextFloat() * 10f - 5f
                    )
                )
                // Right corner burst, spraying up-left
                particles.add(
                    ConfettiParticle(
                        x = 900f, // Fallback bottom-right
                        y = 1800f,
                        vx = -(Random.nextFloat() * 18f + 8f),
                        vy = -(Random.nextFloat() * 25f + 15f),
                        size = Random.nextFloat() * 15f + 10f,
                        color = generatePastelColor(),
                        rotation = Random.nextFloat() * 360f,
                        rotationSpeed = Random.nextFloat() * 10f - 5f
                    )
                )
            }
        }
    }

    // Animation loop using frames
    if (particles.isNotEmpty()) {
        LaunchedEffect(particles) {
            val gravity = 0.5f
            val drag = 0.98f
            while (particles.isNotEmpty()) {
                withFrameMillis { _ ->
                    val iterator = particles.iterator()
                    while (iterator.hasNext()) {
                        val p = iterator.next()
                        p.x += p.vx
                        p.y += p.vy
                        p.vx *= drag
                        p.vy = (p.vy + gravity) * drag
                        p.rotation += p.rotationSpeed
                        p.alpha -= 0.015f // gradually fade out

                        if (p.alpha <= 0f || p.y > 2500f) {
                            iterator.remove()
                        }
                    }
                }
            }
        }

        Canvas(modifier = modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            // Dynamically reposition starting locations if they are at the initial fallbacks
            particles.forEach { p ->
                if (p.x == 100f && p.y == 1800f) {
                    p.x = 50f
                    p.y = canvasHeight - 50f
                } else if (p.x == 900f && p.y == 1800f) {
                    p.x = canvasWidth - 50f
                    p.y = canvasHeight - 50f
                }

                drawParticle(p)
            }
        }
    }
}

private fun DrawScope.drawParticle(p: ConfettiParticle) {
    withTransform({
        rotate(p.rotation, Offset(p.x + p.size / 2, p.y + p.size / 2))
    }) {
        val colorWithAlpha = p.color.copy(alpha = p.alpha)
        when (p.type) {
            0 -> { // Circle
                drawCircle(
                    color = colorWithAlpha,
                    radius = p.size / 2,
                    center = Offset(p.x, p.y)
                )
            }
            1 -> { // Rect
                drawRect(
                    color = colorWithAlpha,
                    topLeft = Offset(p.x, p.y),
                    size = Size(p.size, p.size * 0.6f)
                )
            }
            2 -> { // Triangle
                val path = Path().apply {
                    moveTo(p.x + p.size / 2, p.y)
                    lineTo(p.x, p.y + p.size)
                    lineTo(p.x + p.size, p.y + p.size)
                    close()
                }
                drawPath(
                    path = path,
                    color = colorWithAlpha
                )
            }
        }
    }
}

private fun generatePastelColor(): Color {
    val hue = Random.nextFloat() * 360f
    // Pastel colors have high value and medium saturation
    val saturation = 0.65f + Random.nextFloat() * 0.2f
    val value = 0.85f + Random.nextFloat() * 0.1f
    return hsvToColor(hue, saturation, value)
}

// Simple conversions to avoid importing complex external library
private fun hsvToColor(h: Float, s: Float, v: Float): Color {
    val hDiv = h / 60f
    val i = hDiv.toInt() % 6
    val f = hDiv - i.toInt()
    val p = v * (1 - s)
    val q = v * (1 - f * s)
    val t = v * (1 - (1 - f) * s)

    val (r, g, b) = when (i) {
        0 -> Triple(v, t, p)
        1 -> Triple(q, v, p)
        2 -> Triple(p, v, t)
        3 -> Triple(p, q, v)
        4 -> Triple(t, p, v)
        else -> Triple(v, p, q)
    }
    return Color(r, g, b)
}

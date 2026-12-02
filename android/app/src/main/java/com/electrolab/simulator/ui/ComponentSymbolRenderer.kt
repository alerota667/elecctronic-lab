package com.electrolab.simulator.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.electrolab.simulator.model.*
import com.electrolab.simulator.ui.theme.ElectroLabPalette
import com.electrolab.simulator.util.UnitFormatter
import kotlin.math.PI
import kotlin.math.sin

object ComponentSymbolRenderer {

    private fun DrawScope.drawCenteredText(
        text: String,
        x: Float,
        y: Float,
        color: Color,
        textSize: Float = 11f,
        bold: Boolean = false,
        mono: Boolean = false,
        align: Paint.Align = Paint.Align.CENTER
    ) {
        val paint = Paint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            this.textSize = textSize
            this.textAlign = align
            this.typeface = when {
                mono && bold -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                mono -> Typeface.MONOSPACE
                bold -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                else -> Typeface.DEFAULT
            }
        }
        val fm = paint.fontMetrics
        val baseline = y - (fm.ascent + fm.descent) / 2f
        drawContext.canvas.nativeCanvas.drawText(text, x, baseline, paint)
    }

    fun DrawScope.drawComponentSymbol(
        comp: CircuitComponent,
        palette: ElectroLabPalette,
        result: ComponentResult?,
        isSelected: Boolean,
        isHighlighted: Boolean,
        isDark: Boolean
    ) {
        val baseStroke = if (isSelected) palette.cyan else if (isHighlighted) palette.amber else palette.textPrimary
        val subColor = palette.textSecondary
        val strokeWidth = if (isSelected || isHighlighted) 2.6f else 2.0f
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val thinStroke = Stroke(width = 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        withTransform({
            translate(comp.x, comp.y)
            rotate(comp.rotation.toFloat(), Offset.Zero)
            scale(
                scaleX = if (comp.flipX) -1f else 1f,
                scaleY = if (comp.flipY) -1f else 1f,
                pivot = Offset.Zero
            )
        }) {
            when (comp.type) {
                ComponentType.JUNCTION -> {
                    drawCircle(
                        color = if (isSelected) palette.cyan else palette.emerald,
                        radius = 4.5f,
                        center = Offset.Zero
                    )
                    return@withTransform
                }

                ComponentType.GROUND -> {
                    drawLine(baseStroke, Offset(0f, -20f), Offset(0f, 0f), strokeWidth)
                    drawLine(palette.emerald, Offset(-14f, 0f), Offset(14f, 0f), 2.5f)
                    drawLine(palette.emerald, Offset(-9f, 6f), Offset(9f, 6f), 2.5f)
                    drawLine(palette.emerald, Offset(-4f, 12f), Offset(4f, 12f), 2.5f)
                }

                ComponentType.DC_BATTERY -> {
                    val rev = comp.properties["polarity"] == "reversed"
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-10f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(10f, 0f), Offset(40f, 0f), strokeWidth)
                    val leftLong = !rev
                    // Left plate
                    drawLine(
                        if (leftLong) palette.rose else palette.blue,
                        Offset(-10f, if (leftLong) -16f else -9f),
                        Offset(-10f, if (leftLong) 16f else 9f),
                        if (leftLong) 2.5f else 4f
                    )
                    // Mid plates
                    drawLine(baseStroke, Offset(-3f, if (leftLong) -9f else -16f), Offset(-3f, if (leftLong) 9f else 16f), if (leftLong) 4f else 2.5f)
                    drawLine(baseStroke, Offset(4f, if (leftLong) -16f else -9f), Offset(4f, if (leftLong) 16f else 9f), if (leftLong) 2.5f else 4f)
                    // Right plate
                    drawLine(
                        if (!leftLong) palette.rose else palette.blue,
                        Offset(10f, if (!leftLong) -16f else -9f),
                        Offset(10f, if (!leftLong) 16f else 9f),
                        if (!leftLong) 2.5f else 4f
                    )
                    drawCenteredText(if (leftLong) "+" else "-", -20f, -12f, if (leftLong) palette.rose else palette.blue, 11f, bold = true)
                    drawCenteredText(if (leftLong) "-" else "+", 20f, -12f, if (leftLong) palette.blue else palette.rose, 11f, bold = true)
                }

                ComponentType.DC_VOLTAGE_SOURCE -> {
                    val rev = comp.properties["polarity"] == "reversed"
                    drawLine(baseStroke, Offset(0f, -40f), Offset(0f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(0f, 20f), Offset(0f, 40f), strokeWidth)
                    drawCircle(palette.surfaceElevated, 20f, Offset.Zero)
                    drawCircle(baseStroke, 20f, Offset.Zero, style = stroke)
                    drawCenteredText(if (rev) "-" else "+", 0f, -7f, palette.rose, 13f, bold = true)
                    drawCenteredText(if (rev) "+" else "-", 0f, 9f, palette.blue, 13f, bold = true)
                }

                ComponentType.AC_VOLTAGE_SOURCE -> {
                    drawLine(baseStroke, Offset(0f, -40f), Offset(0f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(0f, 20f), Offset(0f, 40f), strokeWidth)
                    drawCircle(palette.surfaceElevated, 20f, Offset.Zero)
                    drawCircle(palette.amber, 20f, Offset.Zero, style = stroke)
                    val path = Path()
                    for (i in 0..24) {
                        val x = -11f + (22f * i / 24f)
                        val y = -sin((i / 24f) * 2f * PI.toFloat()) * 7f
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, palette.amber, style = stroke)
                }

                ComponentType.CURRENT_SOURCE -> {
                    val rev = comp.properties["polarity"] == "reversed"
                    drawLine(baseStroke, Offset(0f, -40f), Offset(0f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(0f, 20f), Offset(0f, 40f), strokeWidth)
                    drawCircle(palette.surfaceElevated, 20f, Offset.Zero)
                    drawCircle(palette.violet, 20f, Offset.Zero, style = stroke)
                    drawLine(palette.violet, Offset(0f, -11f), Offset(0f, 11f), 2.2f)
                    val arrowY = if (rev) 11f else -11f
                    val dir = if (rev) -1f else 1f
                    val arrow = Path().apply {
                        moveTo(0f, arrowY)
                        lineTo(-5f, arrowY + dir * 7f)
                        lineTo(5f, arrowY + dir * 7f)
                        close()
                    }
                    drawPath(arrow, palette.violet)
                }

                ComponentType.ADJUSTABLE_PSU -> {
                    drawLine(baseStroke, Offset(0f, -40f), Offset(0f, -22f), strokeWidth)
                    drawLine(baseStroke, Offset(0f, 22f), Offset(0f, 40f), strokeWidth)
                    drawRoundRect(
                        color = palette.surfaceElevated,
                        topLeft = Offset(-24f, -22f),
                        size = Size(48f, 44f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = palette.cyan,
                        topLeft = Offset(-24f, -22f),
                        size = Size(48f, 44f),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = stroke
                    )
                    drawCenteredText("PSU", 0f, -8f, palette.cyan, 9.5f, bold = true, mono = true)
                    val vStr = "${comp.properties["voltage"] ?: 5.0}V"
                    drawCenteredText(vStr, 0f, 7f, palette.textPrimary, 10f, bold = true, mono = true)
                }

                ComponentType.RESISTOR -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-24f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(24f, 0f), Offset(40f, 0f), strokeWidth)
                    val zig = Path().apply {
                        moveTo(-24f, 0f)
                        lineTo(-20f, -8f)
                        lineTo(-12f, 8f)
                        lineTo(-4f, -8f)
                        lineTo(4f, 8f)
                        lineTo(12f, -8f)
                        lineTo(20f, 8f)
                        lineTo(24f, 0f)
                    }
                    drawPath(zig, baseStroke, style = stroke)
                }

                ComponentType.VARIABLE_RESISTOR -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-24f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(24f, 0f), Offset(40f, 0f), strokeWidth)
                    val zig = Path().apply {
                        moveTo(-24f, 0f)
                        lineTo(-20f, -8f)
                        lineTo(-12f, 8f)
                        lineTo(-4f, -8f)
                        lineTo(4f, 8f)
                        lineTo(12f, -8f)
                        lineTo(20f, 8f)
                        lineTo(24f, 0f)
                    }
                    drawPath(zig, baseStroke, style = stroke)
                    drawLine(palette.amber, Offset(-16f, 15f), Offset(18f, -15f), 2.2f)
                    val tip = Path().apply {
                        moveTo(18f, -15f); lineTo(10f, -14f); lineTo(15f, -7f); close()
                    }
                    drawPath(tip, palette.amber)
                }

                ComponentType.POTENTIOMETER -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-24f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(24f, 0f), Offset(40f, 0f), strokeWidth)
                    val zig = Path().apply {
                        moveTo(-24f, 0f)
                        lineTo(-20f, -8f)
                        lineTo(-12f, 8f)
                        lineTo(-4f, -8f)
                        lineTo(4f, 8f)
                        lineTo(12f, -8f)
                        lineTo(20f, 8f)
                        lineTo(24f, 0f)
                    }
                    drawPath(zig, baseStroke, style = stroke)
                    val wiperPct = ((comp.properties["wiper"] as? Number)?.toFloat() ?: 50f).coerceIn(5f, 95f)
                    val wx = -20f + (wiperPct / 100f) * 40f
                    drawLine(palette.amber, Offset(0f, -40f), Offset(0f, -22f), strokeWidth)
                    drawLine(palette.amber, Offset(0f, -22f), Offset(wx, -22f), strokeWidth)
                    drawLine(palette.amber, Offset(wx, -22f), Offset(wx, -9f), strokeWidth)
                    val arrow = Path().apply {
                        moveTo(wx, -8f); lineTo(wx - 4f, -15f); lineTo(wx + 4f, -15f); close()
                    }
                    drawPath(arrow, palette.amber)
                }

                ComponentType.CAPACITOR -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-5f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(5f, 0f), Offset(40f, 0f), strokeWidth)
                    drawLine(palette.cyan, Offset(-5f, -15f), Offset(-5f, 15f), 2.8f)
                    drawLine(palette.cyan, Offset(5f, -15f), Offset(5f, 15f), 2.8f)
                }

                ComponentType.POLARIZED_CAPACITOR -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-6f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(6f, 0f), Offset(40f, 0f), strokeWidth)
                    drawLine(palette.rose, Offset(-6f, -15f), Offset(-6f, 15f), 3f)
                    val curve = Path().apply {
                        moveTo(8f, -15f)
                        quadraticTo(1f, 0f, 8f, 15f)
                    }
                    drawPath(curve, palette.cyan, style = Stroke(2.8f, cap = StrokeCap.Round))
                    drawCenteredText("+", -16f, -12f, palette.rose, 11f, bold = true)
                }

                ComponentType.INDUCTOR -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-24f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(24f, 0f), Offset(40f, 0f), strokeWidth)
                    val path = Path().apply {
                        moveTo(-24f, 0f)
                        for (i in 0 until 4) {
                            val sx = -24f + i * 12f
                            quadraticTo(sx + 6f, -15f, sx + 12f, 0f)
                        }
                    }
                    drawPath(path, palette.amber, style = stroke)
                }

                ComponentType.TRANSFORMER -> {
                    drawLine(baseStroke, Offset(-40f, -20f), Offset(-14f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(-40f, 20f), Offset(-14f, 20f), strokeWidth)
                    drawLine(baseStroke, Offset(14f, -20f), Offset(40f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(14f, 20f), Offset(40f, 20f), strokeWidth)
                    // Primary coil
                    val pCoil = Path().apply {
                        moveTo(-14f, -20f)
                        for (i in 0 until 4) {
                            val sy = -20f + i * 10f
                            quadraticTo(-4f, sy + 5f, -14f, sy + 10f)
                        }
                    }
                    drawPath(pCoil, palette.amber, style = stroke)
                    // Secondary coil
                    val sCoil = Path().apply {
                        moveTo(14f, -20f)
                        for (i in 0 until 4) {
                            val sy = -20f + i * 10f
                            quadraticTo(4f, sy + 5f, 14f, sy + 10f)
                        }
                    }
                    drawPath(sCoil, palette.cyan, style = stroke)
                    // Core lines
                    drawLine(subColor, Offset(-2f, -22f), Offset(-2f, 22f), 2f)
                    drawLine(subColor, Offset(2f, -22f), Offset(2f, 22f), 2f)
                }

                ComponentType.DIODE, ComponentType.ZENER_DIODE, ComponentType.SCHOTTKY_DIODE, ComponentType.LED -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-10f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(10f, 0f), Offset(40f, 0f), strokeWidth)

                    val conducting = result?.extra?.conducting == true
                    val ledColor = when (comp.properties["color"]?.toString()) {
                        "green" -> Color(0xFF22C55E)
                        "blue" -> Color(0xFF3B82F6)
                        "amber" -> Color(0xFFF59E0B)
                        "white" -> Color(0xFFF8FAFC)
                        else -> Color(0xFFEF4444)
                    }
                    val fillCol = when {
                        comp.type == ComponentType.LED -> {
                            val bright = (result?.extra?.ledBrightness ?: 0.0).toFloat().coerceIn(0f, 1f)
                            if (bright > 0.05f) {
                                drawCircle(
                                    color = ledColor.copy(alpha = 0.22f + 0.45f * bright),
                                    radius = 18f + 10f * bright,
                                    center = Offset.Zero
                                )
                            }
                            if (bright > 0.05f) ledColor else ledColor.copy(alpha = 0.45f)
                        }
                        conducting -> palette.emerald
                        else -> baseStroke
                    }

                    val tri = Path().apply {
                        moveTo(-10f, -12f)
                        lineTo(-10f, 12f)
                        lineTo(10f, 0f)
                        close()
                    }
                    drawPath(tri, fillCol.copy(alpha = 0.25f))
                    drawPath(tri, fillCol, style = stroke)

                    when (comp.type) {
                        ComponentType.ZENER_DIODE -> {
                            val zPath = Path().apply {
                                moveTo(5f, -14f); lineTo(10f, -12f); lineTo(10f, 12f); lineTo(15f, 14f)
                            }
                            drawPath(zPath, fillCol, style = stroke)
                        }
                        ComponentType.SCHOTTKY_DIODE -> {
                            val sPath = Path().apply {
                                moveTo(5f, -12f); lineTo(5f, -14f); lineTo(10f, -14f)
                                lineTo(10f, 14f); lineTo(15f, 14f); lineTo(15f, 12f)
                            }
                            drawPath(sPath, fillCol, style = stroke)
                        }
                        else -> {
                            drawLine(fillCol, Offset(10f, -12f), Offset(10f, 12f), 2.8f)
                        }
                    }

                    if (comp.type == ComponentType.LED) {
                        drawLine(ledColor, Offset(4f, -16f), Offset(13f, -25f), 1.8f)
                        drawLine(ledColor, Offset(11f, -13f), Offset(20f, -22f), 1.8f)
                    }
                }

                ComponentType.BRIDGE_RECTIFIER -> {
                    drawLine(baseStroke, Offset(-40f, -20f), Offset(-22f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(-40f, 20f), Offset(-22f, 20f), strokeWidth)
                    drawLine(baseStroke, Offset(22f, -20f), Offset(40f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(22f, 20f), Offset(40f, 20f), strokeWidth)
                    val diamond = Path().apply {
                        moveTo(0f, -28f); lineTo(28f, 0f); lineTo(0f, 28f); lineTo(-28f, 0f); close()
                    }
                    drawPath(diamond, palette.surfaceElevated)
                    drawPath(diamond, baseStroke, style = stroke)
                    drawCenteredText("~", -15f, -12f, palette.amber, 10f, bold = true)
                    drawCenteredText("~", -15f, 12f, palette.amber, 10f, bold = true)
                    drawCenteredText("+", 15f, -12f, palette.rose, 10f, bold = true)
                    drawCenteredText("-", 15f, 12f, palette.blue, 10f, bold = true)
                }

                ComponentType.NPN_TRANSISTOR, ComponentType.PNP_TRANSISTOR -> {
                    val isNpn = comp.type == ComponentType.NPN_TRANSISTOR
                    drawCircle(palette.surfaceElevated, 22f, Offset(4f, 0f))
                    drawCircle(baseStroke, 22f, Offset(4f, 0f), style = stroke)
                    // Base lead & bar
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-6f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(-6f, -13f), Offset(-6f, 13f), 3f)
                    // Top & Bottom leads
                    drawLine(baseStroke, Offset(-6f, -6f), Offset(20f, -24f), strokeWidth)
                    drawLine(baseStroke, Offset(20f, -24f), Offset(20f, -40f), strokeWidth)
                    drawLine(baseStroke, Offset(-6f, 6f), Offset(20f, 24f), strokeWidth)
                    drawLine(baseStroke, Offset(20f, 24f), Offset(20f, 40f), strokeWidth)
                    // Emitter arrow
                    val arrow = if (isNpn) {
                        Path().apply {
                            moveTo(20f, 24f); lineTo(10f, 22f); lineTo(15f, 15f); close()
                        }
                    } else {
                        Path().apply {
                            moveTo(-4f, -7f); lineTo(6f, -16f); lineTo(9f, -9f); close()
                        }
                    }
                    drawPath(arrow, palette.cyan)
                }

                ComponentType.N_MOSFET, ComponentType.P_MOSFET, ComponentType.N_JFET, ComponentType.P_JFET -> {
                    drawCircle(palette.surfaceElevated, 22f, Offset(4f, 0f))
                    drawCircle(baseStroke, 22f, Offset(4f, 0f), style = stroke)
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-10f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(-10f, -12f), Offset(-10f, 12f), 2.4f)
                    drawLine(baseStroke, Offset(-3f, -14f), Offset(-3f, -6f), 2.5f)
                    drawLine(baseStroke, Offset(-3f, -4f), Offset(-3f, 4f), 2.5f)
                    drawLine(baseStroke, Offset(-3f, 6f), Offset(-3f, 14f), 2.5f)
                    drawLine(baseStroke, Offset(-3f, -10f), Offset(20f, -10f), strokeWidth)
                    drawLine(baseStroke, Offset(20f, -10f), Offset(20f, -40f), strokeWidth)
                    drawLine(baseStroke, Offset(-3f, 10f), Offset(20f, 10f), strokeWidth)
                    drawLine(baseStroke, Offset(20f, 10f), Offset(20f, 40f), strokeWidth)
                }

                ComponentType.SCR, ComponentType.TRIAC -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-12f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(12f, 0f), Offset(40f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(0f, 40f), Offset(10f, 10f), strokeWidth)
                    val tri = Path().apply {
                        moveTo(-12f, -12f); lineTo(-12f, 12f); lineTo(12f, 0f); close()
                    }
                    drawPath(tri, palette.amber.copy(alpha = 0.25f))
                    drawPath(tri, baseStroke, style = stroke)
                    drawLine(baseStroke, Offset(12f, -12f), Offset(12f, 12f), 2.8f)
                }

                ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON -> {
                    val closed = comp.properties["closed"] as? Boolean == true
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-16f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(16f, 0f), Offset(40f, 0f), strokeWidth)
                    drawCircle(if (closed) palette.emerald else palette.amber, 3.8f, Offset(-16f, 0f))
                    drawCircle(if (closed) palette.emerald else palette.amber, 3.8f, Offset(16f, 0f))
                    if (closed) {
                        drawLine(palette.emerald, Offset(-16f, 0f), Offset(16f, 0f), 3f)
                    } else {
                        drawLine(palette.amber, Offset(-16f, 0f), Offset(14f, -15f), 2.8f)
                    }
                }

                ComponentType.SPDT_SWITCH -> {
                    val posB = comp.properties["position"] == "B"
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-16f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(16f, -20f), Offset(40f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(16f, 20f), Offset(40f, 20f), strokeWidth)
                    drawCircle(palette.cyan, 3.5f, Offset(-16f, 0f))
                    drawCircle(if (!posB) palette.emerald else subColor, 3.5f, Offset(16f, -20f))
                    drawCircle(if (posB) palette.emerald else subColor, 3.5f, Offset(16f, 20f))
                    drawLine(palette.emerald, Offset(-16f, 0f), Offset(16f, if (posB) 20f else -20f), 2.8f)
                }

                ComponentType.RELAY -> {
                    drawRoundRect(
                        color = palette.surfaceElevated,
                        topLeft = Offset(-32f, -34f),
                        size = Size(64f, 68f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = baseStroke,
                        topLeft = Offset(-32f, -34f),
                        size = Size(64f, 68f),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = thinStroke
                    )
                    drawLine(baseStroke, Offset(-40f, -20f), Offset(-24f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(-40f, 20f), Offset(-24f, 20f), strokeWidth)
                    drawRect(palette.amber.copy(alpha = 0.25f), Offset(-24f, -20f), Size(14f, 40f))
                    drawRect(palette.amber, Offset(-24f, -20f), Size(14f, 40f), style = thinStroke)
                    drawLine(baseStroke, Offset(40f, 0f), Offset(16f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(40f, -40f), Offset(24f, -40f), strokeWidth)
                    drawLine(baseStroke, Offset(40f, 40f), Offset(24f, 40f), strokeWidth)
                    val energized = result?.extra?.coilEnergized == true
                    drawLine(
                        if (energized) palette.emerald else palette.amber,
                        Offset(16f, 0f),
                        Offset(24f, if (energized) -30f else 30f),
                        2.5f
                    )
                }

                ComponentType.FUSE -> {
                    val blown = (comp.properties["blown"] as? Boolean == true) || (result?.extra?.blown == true)
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-22f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(22f, 0f), Offset(40f, 0f), strokeWidth)
                    drawRoundRect(palette.surfaceElevated, Offset(-22f, -10f), Size(44f, 20f), CornerRadius(3f, 3f))
                    drawRoundRect(if (blown) palette.rose else baseStroke, Offset(-22f, -10f), Size(44f, 20f), CornerRadius(3f, 3f), style = stroke)
                    if (!blown) {
                        val sPath = Path().apply {
                            moveTo(-22f, 0f)
                            cubicTo(-10f, -12f, 0f, -12f, 0f, 0f)
                            cubicTo(0f, 12f, 10f, 12f, 22f, 0f)
                        }
                        drawPath(sPath, palette.amber, style = thinStroke)
                    } else {
                        drawLine(palette.rose, Offset(-8f, -6f), Offset(8f, 6f), 2.2f)
                        drawLine(palette.rose, Offset(8f, -6f), Offset(-8f, 6f), 2.2f)
                    }
                }

                ComponentType.VOLTMETER, ComponentType.AMMETER, ComponentType.OHMMETER -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-22f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(22f, 0f), Offset(40f, 0f), strokeWidth)
                    val ringCol = when (comp.type) {
                        ComponentType.VOLTMETER -> palette.cyan
                        ComponentType.AMMETER -> palette.amber
                        else -> palette.emerald
                    }
                    drawCircle(palette.surfaceElevated, 22f, Offset.Zero)
                    drawCircle(ringCol, 22f, Offset.Zero, style = stroke)
                    val readout = when {
                        result == null -> when (comp.type) {
                            ComponentType.VOLTMETER -> "V"
                            ComponentType.AMMETER -> "A"
                            else -> "Ω"
                        }
                        comp.type == ComponentType.VOLTMETER -> UnitFormatter.formatVoltage(result.voltage)
                        comp.type == ComponentType.AMMETER -> UnitFormatter.formatCurrent(result.current)
                        else -> result.extra.ohmReading?.let { UnitFormatter.formatResistance(it) } ?: "OL"
                    }
                    drawCenteredText(readout, 0f, 0f, ringCol, if (result == null) 14f else 9.5f, bold = true, mono = true)
                }

                ComponentType.DIGITAL_MULTIMETER -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-30f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(30f, 0f), Offset(40f, 0f), strokeWidth)
                    drawRoundRect(palette.surfaceElevated, Offset(-30f, -22f), Size(60f, 44f), CornerRadius(6f, 6f))
                    drawRoundRect(palette.cyan, Offset(-30f, -22f), Size(60f, 44f), CornerRadius(6f, 6f), style = stroke)
                    val isCurr = comp.properties["measureMode"] == "current"
                    drawCenteredText(if (isCurr) "DMM · A" else "DMM · V", 0f, -10f, palette.textMuted, 8.5f, bold = true, mono = true)
                    val readout = when {
                        result == null -> "---"
                        isCurr -> UnitFormatter.formatCurrent(result.current)
                        else -> UnitFormatter.formatVoltage(result.voltage)
                    }
                    drawCenteredText(readout, 0f, 7f, palette.emerald, 10.5f, bold = true, mono = true)
                }

                ComponentType.OSCILLOSCOPE -> {
                    drawLine(baseStroke, Offset(-40f, -20f), Offset(-30f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(-40f, 20f), Offset(-30f, 20f), strokeWidth)
                    drawLine(baseStroke, Offset(30f, 0f), Offset(40f, 0f), strokeWidth)
                    drawRoundRect(palette.surfaceElevated, Offset(-30f, -28f), Size(60f, 56f), CornerRadius(6f, 6f))
                    drawRoundRect(palette.cyan, Offset(-30f, -28f), Size(60f, 56f), CornerRadius(6f, 6f), style = stroke)
                    val wave = Path().apply {
                        for (i in 0..20) {
                            val x = -22f + i * 2.2f
                            val y = -sin((i / 20f) * 2f * PI.toFloat()) * 11f
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    drawPath(wave, palette.emerald, style = thinStroke)
                    drawCenteredText("SCOPE", 0f, 19f, palette.cyan, 8f, bold = true, mono = true)
                }

                ComponentType.WATTMETER -> {
                    drawLine(baseStroke, Offset(-40f, -20f), Offset(-26f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(26f, -20f), Offset(40f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(0f, 24f), Offset(0f, 40f), strokeWidth)
                    drawRoundRect(palette.surfaceElevated, Offset(-26f, -26f), Size(52f, 50f), CornerRadius(6f, 6f))
                    drawRoundRect(palette.amber, Offset(-26f, -26f), Size(52f, 50f), CornerRadius(6f, 6f), style = stroke)
                    val readout = if (result != null) UnitFormatter.formatPower(result.power) else "W"
                    drawCenteredText(readout, 0f, 0f, palette.amber, if (result != null) 9.5f else 13f, bold = true, mono = true)
                }

                ComponentType.FUNCTION_GENERATOR -> {
                    drawLine(baseStroke, Offset(-40f, 0f), Offset(-30f, 0f), strokeWidth)
                    drawLine(baseStroke, Offset(30f, 0f), Offset(40f, 0f), strokeWidth)
                    drawRoundRect(palette.surfaceElevated, Offset(-30f, -24f), Size(60f, 48f), CornerRadius(6f, 6f))
                    drawRoundRect(palette.amber, Offset(-30f, -24f), Size(60f, 48f), CornerRadius(6f, 6f), style = stroke)
                    drawCenteredText("FUNC GEN", 0f, -11f, palette.amber, 8.5f, bold = true, mono = true)
                    val freq = "${comp.properties["frequency"] ?: 100} Hz"
                    drawCenteredText(freq, 0f, 6f, palette.textPrimary, 9.5f, bold = true, mono = true)
                }

                ComponentType.LOGIC_AND, ComponentType.LOGIC_OR, ComponentType.LOGIC_NOT,
                ComponentType.LOGIC_NAND, ComponentType.LOGIC_NOR, ComponentType.LOGIC_XOR, ComponentType.LOGIC_XNOR -> {
                    val isNot = comp.type == ComponentType.LOGIC_NOT
                    if (isNot) {
                        drawLine(baseStroke, Offset(-40f, 0f), Offset(-20f, 0f), strokeWidth)
                    } else {
                        drawLine(baseStroke, Offset(-40f, -20f), Offset(-22f, -20f), strokeWidth)
                        drawLine(baseStroke, Offset(-40f, 20f), Offset(-22f, 20f), strokeWidth)
                    }
                    val hasBubble = comp.type in setOf(
                        ComponentType.LOGIC_NOT, ComponentType.LOGIC_NAND,
                        ComponentType.LOGIC_NOR, ComponentType.LOGIC_XNOR
                    )
                    drawLine(baseStroke, Offset(if (hasBubble) 27f else 22f, 0f), Offset(40f, 0f), strokeWidth)
                    val outHigh = result?.extra?.logicOutput == true
                    val gateCol = if (result != null && outHigh) palette.emerald else baseStroke
                    drawRoundRect(palette.surfaceElevated, Offset(-22f, -24f), Size(44f, 48f), CornerRadius(if (isNot) 4f else 12f, if (isNot) 4f else 12f))
                    drawRoundRect(gateCol, Offset(-22f, -24f), Size(44f, 48f), CornerRadius(if (isNot) 4f else 12f, if (isNot) 4f else 12f), style = stroke)
                    if (hasBubble) {
                        drawCircle(palette.surfaceElevated, 4.5f, Offset(25f, 0f))
                        drawCircle(gateCol, 4.5f, Offset(25f, 0f), style = thinStroke)
                    }
                    val tag = when (comp.type) {
                        ComponentType.LOGIC_AND -> "&"
                        ComponentType.LOGIC_OR -> "≥1"
                        ComponentType.LOGIC_NOT -> "1"
                        ComponentType.LOGIC_NAND -> "&"
                        ComponentType.LOGIC_NOR -> "≥1"
                        ComponentType.LOGIC_XOR -> "=1"
                        ComponentType.LOGIC_XNOR -> "=1"
                        else -> "U"
                    }
                    drawCenteredText(tag, 0f, 0f, gateCol, 13f, bold = true, mono = true)
                }

                ComponentType.IC_555 -> {
                    drawLine(baseStroke, Offset(0f, -60f), Offset(0f, -38f), strokeWidth)
                    drawLine(baseStroke, Offset(0f, 60f), Offset(0f, 38f), strokeWidth)
                    drawLine(baseStroke, Offset(-40f, -20f), Offset(-28f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(-40f, 20f), Offset(-28f, 20f), strokeWidth)
                    drawLine(baseStroke, Offset(28f, -20f), Offset(40f, -20f), strokeWidth)
                    drawLine(baseStroke, Offset(28f, 20f), Offset(40f, 20f), strokeWidth)
                    drawRoundRect(palette.surfaceElevated, Offset(-28f, -38f), Size(56f, 76f), CornerRadius(5f, 5f))
                    drawRoundRect(palette.violet, Offset(-28f, -38f), Size(56f, 76f), CornerRadius(5f, 5f), style = stroke)
                    drawCenteredText("NE555", 0f, -4f, palette.violet, 11f, bold = true, mono = true)
                    drawCenteredText("TIMER", 0f, 10f, palette.textMuted, 8.5f, bold = true, mono = true)
                }
            }
        }

        // Unrotated crisp label badge outside symbol (reference name & value)
        if (comp.type != ComponentType.JUNCTION) {
            val isVert = comp.rotation == 90 || comp.rotation == 270
            val labelY = if (isVert) -50f else -32f
            val valY = if (isVert) 52f else 33f

            drawCenteredText(
                text = comp.refName,
                x = comp.x,
                y = comp.y + labelY,
                color = if (isSelected) palette.cyan else palette.textPrimary,
                textSize = 11.5f,
                bold = true,
                mono = true
            )

            if (comp.type != ComponentType.GROUND) {
                val dispVal = result?.displayValue ?: com.electrolab.simulator.engine.MnaSolver.formatComponentDisplayValue(comp)
                drawCenteredText(
                    text = dispVal,
                    x = comp.x,
                    y = comp.y + valY,
                    color = palette.textSecondary,
                    textSize = 10f,
                    mono = true
                )
            }
        }
    }
}

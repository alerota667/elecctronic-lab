package com.electrolab.simulator.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.electrolab.simulator.model.CircuitComponent
import com.electrolab.simulator.model.ComponentType
import com.electrolab.simulator.model.SimulationMode
import com.electrolab.simulator.model.SimulationResult
import com.electrolab.simulator.ui.theme.LocalElectroPalette
import com.electrolab.simulator.util.UnitFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class TraceDef(
    val key: String,
    val label: String,
    val color: Color,
    val unit: String
)

private val TraceColors = listOf(
    Color(0xFF22D3EE),
    Color(0xFFF59E0B),
    Color(0xFF10B981),
    Color(0xFFF43F5E),
    Color(0xFFA78BFA),
    Color(0xFF38BDF8)
)

@Composable
fun WaveformViewer(
    simResult: SimulationResult?,
    components: List<CircuitComponent>,
    onShareCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalElectroPalette.current

    if (simResult == null || !simResult.converged) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(220.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Run simulation in Transient or AC Sweep mode to view waveforms.",
                color = palette.textSecondary,
                fontSize = 13.sp
            )
        }
        return
    }

    if (simResult.mode == SimulationMode.DC) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(200.dp)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "DC Operating Point Active",
                    fontWeight = FontWeight.Bold,
                    color = palette.cyan,
                    fontSize = 14.sp
                )
                Text(
                    text = "Switch to Transient (Oscilloscope) or AC Sweep (Bode) mode in the top bar to plot time or frequency waveforms.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
        }
        return
    }

    var acPlotMetric by remember { mutableStateOf("dB") } // "dB", "V", "deg"
    var xZoom by remember { mutableFloatStateOf(1f) }
    var cursorFraction by remember { mutableStateOf<Float?>(null) }

    val availableTraces = remember(simResult, components, acPlotMetric) {
        val list = mutableListOf<TraceDef>()
        var cIdx = 0
        val nodes = simResult.nodeResults.keys.filter { it != "0" }.sorted()
        for (nId in nodes) {
            val unit = if (simResult.mode == SimulationMode.AC) acPlotMetric else "V"
            list.add(TraceDef("node:$nId", "V($nId)", TraceColors[cIdx++ % TraceColors.size], unit))
        }
        if (simResult.mode == SimulationMode.TRANSIENT) {
            for (comp in components.filter { it.type != ComponentType.JUNCTION && it.type != ComponentType.GROUND }) {
                list.add(TraceDef("curr:${comp.id}", "I(${comp.refName})", TraceColors[cIdx++ % TraceColors.size], "A"))
            }
        }
        list
    }

    var selectedKeys by remember(availableTraces) {
        mutableStateOf(availableTraces.take(2).map { it.key }.toSet())
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (simResult.mode == SimulationMode.TRANSIENT) "TRANSIENT OSCILLOSCOPE" else "AC FREQUENCY SWEEP",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = palette.cyan
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (simResult.mode == SimulationMode.AC) {
                    listOf("dB", "V", "deg").forEach { m ->
                        val active = acPlotMetric == m
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = if (active) palette.cyan.copy(alpha = 0.2f) else palette.surfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (active) palette.cyan else palette.panelBorder),
                            modifier = Modifier.clickable { acPlotMetric = m }
                        ) {
                            Text(
                                text = m,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (active) palette.cyan else palette.textSecondary
                            )
                        }
                    }
                }
                IconButton(onClick = { xZoom = (xZoom * 1.3f).coerceIn(1f, 8f) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom X In", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { xZoom = (xZoom / 1.3f).coerceIn(1f, 8f) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom X Out", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onShareCsv, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Share, contentDescription = "Export CSV", tint = palette.emerald, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Trace chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (tr in availableTraces) {
                val active = tr.key in selectedKeys
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (active) tr.color.copy(alpha = 0.16f) else palette.surfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (active) tr.color else palette.panelBorder),
                    modifier = Modifier.clickable {
                        selectedKeys = if (active) selectedKeys - tr.key else selectedKeys + tr.key
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(tr.color))
                        Text(
                            text = tr.label,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (active) palette.textPrimary else palette.textMuted
                        )
                    }
                }
            }
        }

        // Plot Canvas
        val activeTraces = availableTraces.filter { it.key in selectedKeys }
        val seriesMap = remember(simResult, activeTraces, acPlotMetric, xZoom) {
            val map = mutableMapOf<String, List<Pair<Double, Double>>>()
            if (simResult.mode == SimulationMode.TRANSIENT) {
                val samples = simResult.transientSamples
                val visibleCount = max(2, (samples.size / xZoom).roundToInt())
                val sliced = samples.take(visibleCount)
                for (tr in activeTraces) {
                    val pts = sliced.map { s ->
                        val y = when {
                            tr.key.startsWith("node:") -> s.nodeVoltages[tr.key.removePrefix("node:")] ?: 0.0
                            tr.key.startsWith("curr:") -> s.componentCurrents[tr.key.removePrefix("curr:")] ?: 0.0
                            else -> 0.0
                        }
                        s.time to y
                    }
                    map[tr.key] = pts
                }
            } else {
                val pts = simResult.acPoints
                val visibleCount = max(2, (pts.size / xZoom).roundToInt())
                val sliced = pts.take(visibleCount)
                for (tr in activeTraces) {
                    val nId = tr.key.removePrefix("node:")
                    val series = sliced.map { p ->
                        val y = when (acPlotMetric) {
                            "dB" -> p.nodeGainDb[nId] ?: -120.0
                            "deg" -> p.nodePhasesDeg[nId] ?: 0.0
                            else -> p.nodeMagnitudes[nId] ?: 0.0
                        }
                        log10(max(0.1, p.frequency)) to y
                    }
                    map[tr.key] = series
                }
            }
            map
        }

        val allValues = seriesMap.values.flatten().map { it.second }
        val minYRaw = allValues.minOrNull() ?: -1.0
        val maxYRaw = allValues.maxOrNull() ?: 1.0
        val spanY = max(1e-6, maxYRaw - minYRaw)
        val minY = minYRaw - spanY * 0.1
        val maxY = maxYRaw + spanY * 0.1

        val xMin = seriesMap.values.firstOrNull()?.firstOrNull()?.first ?: 0.0
        val xMax = seriesMap.values.firstOrNull()?.lastOrNull()?.first ?: 1.0
        val xSpan = max(1e-12, xMax - xMin)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.canvasBg)
                .border(1.dp, palette.panelBorder, RoundedCornerShape(8.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { off ->
                            cursorFraction = (off.x / size.width).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            cursorFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        }
                    }
            ) {
                val padL = 54f
                val padR = 14f
                val padT = 14f
                val padB = 26f
                val plotW = (size.width - padL - padR).coerceAtLeast(10f)
                val plotH = (size.height - padT - padB).coerceAtLeast(10f)

                val textPaint = Paint().apply {
                    isAntiAlias = true
                    color = palette.textMuted.toArgb()
                    textSize = 24f
                    typeface = Typeface.MONOSPACE
                }

                // Grid lines (4 rows, 4 cols)
                for (r in 0..4) {
                    val frac = r / 4f
                    val yPx = padT + frac * plotH
                    drawLine(palette.gridMajor, Offset(padL, yPx), Offset(padL + plotW, yPx), 1f)
                    val vVal = maxY - frac * (maxY - minY)
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format(Locale.US, "%.2g", vVal),
                        6f,
                        yPx + 8f,
                        textPaint
                    )
                }
                for (c in 0..4) {
                    val frac = c / 4f
                    val xPx = padL + frac * plotW
                    drawLine(palette.gridMinor, Offset(xPx, padT), Offset(xPx, padT + plotH), 1f)
                }

                // Zero line
                if (minY < 0.0 && maxY > 0.0) {
                    val zeroY = padT + ((maxY - 0.0) / (maxY - minY)).toFloat() * plotH
                    drawLine(
                        palette.textMuted.copy(alpha = 0.6f),
                        Offset(padL, zeroY),
                        Offset(padL + plotW, zeroY),
                        1.4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                // Draw traces
                for (tr in activeTraces) {
                    val pts = seriesMap[tr.key] ?: continue
                    if (pts.size < 2) continue
                    val path = Path()
                    pts.forEachIndexed { idx, (xv, yv) ->
                        val xp = padL + (((xv - xMin) / xSpan).toFloat() * plotW)
                        val yp = padT + (((maxY - yv) / (maxY - minY)).toFloat() * plotH)
                        if (idx == 0) path.moveTo(xp, yp) else path.lineTo(xp, yp)
                    }
                    drawPath(path, tr.color, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                }

                // Crosshair cursor
                val cf = cursorFraction
                if (cf != null) {
                    val cx = padL + cf * plotW
                    drawLine(palette.amber, Offset(cx, padT), Offset(cx, padT + plotH), 2f)
                }
            }

            // Cursor Readout Pill
            val cf = cursorFraction
            val firstSeries = seriesMap.values.firstOrNull()
            if (cf != null && firstSeries != null && firstSeries.isNotEmpty()) {
                val idx = (cf * (firstSeries.size - 1)).roundToInt().coerceIn(0, firstSeries.lastIndex)
                val xVal = firstSeries[idx].first
                val xLabel = if (simResult.mode == SimulationMode.TRANSIENT) {
                    "t=${UnitFormatter.formatTime(xVal)}"
                } else {
                    "f=${UnitFormatter.formatFrequency(Math.pow(10.0, xVal))}"
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = palette.surfaceElevated.copy(alpha = 0.92f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.amber)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(xLabel, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = palette.amber, fontWeight = FontWeight.Bold)
                        for (tr in activeTraces.take(3)) {
                            val valY = seriesMap[tr.key]?.getOrNull(idx)?.second ?: continue
                            val txt = if (tr.unit == "V") UnitFormatter.formatVoltage(valY)
                            else if (tr.unit == "A") UnitFormatter.formatCurrent(valY)
                            else "${String.format(Locale.US, "%.2f", valY)} ${tr.unit}"
                            Text("${tr.label}: $txt", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = tr.color)
                        }
                    }
                }
            }
        }
    }
}

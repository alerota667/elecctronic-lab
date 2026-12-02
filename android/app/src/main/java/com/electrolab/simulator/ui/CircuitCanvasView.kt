package com.electrolab.simulator.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.electrolab.simulator.data.ComponentCatalog
import com.electrolab.simulator.engine.TopologyEngine
import com.electrolab.simulator.model.*
import com.electrolab.simulator.ui.ComponentSymbolRenderer.drawComponentSymbol
import com.electrolab.simulator.ui.theme.LocalElectroPalette
import com.electrolab.simulator.util.Geometry
import com.electrolab.simulator.util.UnitFormatter
import com.electrolab.simulator.viewmodel.ElectroLabUiState
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

@Composable
fun CircuitCanvasView(
    state: ElectroLabUiState,
    onSelectSingle: (String?) -> Unit,
    onAddComponent: (ComponentType, Float, Float) -> Unit,
    onBeginDrag: () -> CircuitDocument,
    onDragComponent: (String, Float, Float) -> Unit,
    onFinishDrag: (CircuitDocument) -> Unit,
    onRotateComponent: (String) -> Unit,
    onDeleteComponent: (String) -> Unit,
    onDeleteWire: (String) -> Unit,
    onDeleteLabel: (String) -> Unit,
    onSetPendingWire: (WireEndpoint?) -> Unit,
    onAddWire: (WireEndpoint, WireEndpoint) -> Unit,
    onSplitWire: (String, Float, Float, WireEndpoint?) -> Unit,
    onRequestTextLabel: (Float, Float) -> Unit,
    onToggleSwitch: (String) -> Unit,
    onMeasureNodeTap: (String) -> Unit,
    onClearMeasure: () -> Unit,
    onViewportChange: (Float, Float, Float) -> Unit,
    onFitToScreen: (Float, Float) -> Unit,
    onOpenProperties: () -> Unit,
    onFlipSelected: () -> Unit,
    onCopySelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRotateSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalElectroPalette.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var didInitialFit by remember { mutableStateOf(false) }

    // Rubber-band wire drag preview in world coordinates
    var wireDragPreviewEnd by remember { mutableStateOf<PointF2?>(null) }
    var wireDragStart by remember { mutableStateOf<WireEndpoint?>(null) }

    // Animated dash phase for live current flow
    var animPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isRunning, state.isPaused, state.overlays.currentAnimation, state.simConfig.speedMultiplier) {
        if (state.isRunning && !state.isPaused && state.overlays.currentAnimation) {
            var lastTime = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                val dt = ((now - lastTime) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastTime = now
                animPhase = (animPhase + dt * 42f * state.simConfig.speedMultiplier) % 1000f
            }
        }
    }

    // Keep latest state inside pointerInput without restarting gesture detector
    val latestState by rememberUpdatedState(state)
    val latestCanvasSize by rememberUpdatedState(canvasSize)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBg)
            .onSizeChanged { size ->
                canvasSize = size
                if (!didInitialFit && size.width > 0 && size.height > 0 && state.doc.components.isNotEmpty()) {
                    didInitialFit = true
                    onFitToScreen(size.width.toFloat(), size.height.toFloat())
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        var totalMove = 0f
                        var isTwoFinger = false

                        val s = latestState
                        val worldDown = PointF2(
                            (downPos.x - s.panX) / s.zoom,
                            (downPos.y - s.panY) / s.zoom
                        )

                        // Helper hit testers in world space
                        fun hitTerminal(wx: Float, wy: Float, maxDist: Float = 24f): Pair<WireEndpoint, PointF2>? {
                            var best: Pair<WireEndpoint, PointF2>? = null
                            var bestD = maxDist
                            for (c in latestState.doc.components) {
                                for (wt in Geometry.getAllTerminalsWorld(c)) {
                                    val d = hypot(wx - wt.worldX, wy - wt.worldY)
                                    if (d < bestD) {
                                        bestD = d
                                        best = WireEndpoint(c.id, wt.terminal.id) to PointF2(wt.worldX, wt.worldY)
                                    }
                                }
                            }
                            return best
                        }

                        fun hitComponent(wx: Float, wy: Float): CircuitComponent? {
                            val comps = latestState.doc.components
                            for (i in comps.indices.reversed()) {
                                val c = comps[i]
                                val def = ComponentCatalog.definitions[c.type] ?: continue
                                val halfW = max(28f, def.width / 2f + 8f)
                                val halfH = max(28f, def.height / 2f + 8f)
                                val local = Geometry.transformPoint(wx - c.x, wy - c.y, -c.rotation, false, false)
                                if (abs(local.x) <= halfW && abs(local.y) <= halfH) return c
                            }
                            return null
                        }

                        fun hitWire(wx: Float, wy: Float, maxDist: Float = 16f): Pair<Wire, PointF2>? {
                            val compMap = latestState.doc.components.associateBy { it.id }
                            for (w in latestState.doc.wires) {
                                val c1 = compMap[w.from.componentId] ?: continue
                                val c2 = compMap[w.to.componentId] ?: continue
                                val p1 = Geometry.getTerminalWorldPosition(c1, w.from.terminalId)
                                val p2 = Geometry.getTerminalWorldPosition(c2, w.to.terminalId)
                                val pts = Geometry.buildOrthogonalWirePath(p1, p2, w.waypoints)
                                for (i in 0 until pts.size - 1) {
                                    val (dist, closest) = Geometry.pointToSegmentDistance(PointF2(wx, wy), pts[i], pts[i + 1])
                                    if (dist <= maxDist) return w to closest
                                }
                            }
                            return null
                        }

                        fun hitLabel(wx: Float, wy: Float): TextLabel? {
                            return latestState.doc.labels.lastOrNull {
                                abs(wx - it.x) < 55f && abs(wy - it.y) < 20f
                            }
                        }

                        var draggingCompId: String? = null
                        var dragCompOffset = PointF2(0f, 0f)
                        var dragSnapshot: CircuitDocument? = null
                        var panMode = false

                        if (s.tool == EditorTool.SELECT) {
                            val hitC = hitComponent(worldDown.x, worldDown.y)
                            if (hitC != null) {
                                draggingCompId = hitC.id
                                dragCompOffset = PointF2(hitC.x - worldDown.x, hitC.y - worldDown.y)
                                onSelectSingle(hitC.id)
                            } else {
                                panMode = true
                            }
                        } else if (s.tool == EditorTool.PAN) {
                            panMode = true
                        } else if (s.tool == EditorTool.WIRE) {
                            val hitTerm = hitTerminal(worldDown.x, worldDown.y)
                            if (hitTerm != null && s.pendingWireFrom == null) {
                                wireDragStart = hitTerm.first
                                wireDragPreviewEnd = hitTerm.second
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount == 0) break

                            if (pressedCount >= 2) {
                                isTwoFinger = true
                                if (dragSnapshot != null) {
                                    onFinishDrag(dragSnapshot!!)
                                    dragSnapshot = null
                                }
                                draggingCompId = null
                                wireDragStart = null
                                wireDragPreviewEnd = null

                                val zoomFactor = event.calculateZoom()
                                val panDelta = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val cur = latestState
                                val newZoom = (cur.zoom * zoomFactor).coerceIn(0.35f, 4.5f)
                                val scaleRatio = newZoom / cur.zoom
                                val newPanX = centroid.x - (centroid.x - cur.panX) * scaleRatio + panDelta.x
                                val newPanY = centroid.y - (centroid.y - cur.panY) * scaleRatio + panDelta.y
                                onViewportChange(newZoom, newPanX, newPanY)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                continue
                            }

                            if (isTwoFinger) continue
                            val ch = event.changes.firstOrNull() ?: continue
                            val delta = ch.position - ch.previousPosition
                            totalMove += hypot(delta.x, delta.y)

                            val cur = latestState
                            val worldCur = PointF2(
                                (ch.position.x - cur.panX) / cur.zoom,
                                (ch.position.y - cur.panY) / cur.zoom
                            )

                            if (draggingCompId != null && totalMove > 6f) {
                                if (dragSnapshot == null) {
                                    dragSnapshot = onBeginDrag()
                                }
                                onDragComponent(
                                    draggingCompId!!,
                                    worldCur.x + dragCompOffset.x,
                                    worldCur.y + dragCompOffset.y
                                )
                                ch.consume()
                            } else if (wireDragStart != null && totalMove > 6f) {
                                wireDragPreviewEnd = worldCur
                                ch.consume()
                            } else if (panMode && totalMove > 4f) {
                                onViewportChange(cur.zoom, cur.panX + delta.x, cur.panY + delta.y)
                                ch.consume()
                            }
                        }

                        // Gesture ended
                        if (dragSnapshot != null) {
                            onFinishDrag(dragSnapshot!!)
                            wireDragStart = null
                            wireDragPreviewEnd = null
                            continue
                        }

                        val cur = latestState
                        if (wireDragStart != null && totalMove > 14f && wireDragPreviewEnd != null) {
                            val endWorld = wireDragPreviewEnd!!
                            val endTerm = hitTerminal(endWorld.x, endWorld.y)
                            if (endTerm != null && endTerm.first != wireDragStart) {
                                onAddWire(wireDragStart!!, endTerm.first)
                            } else {
                                val hitW = hitWire(endWorld.x, endWorld.y)
                                if (hitW != null) {
                                    onSplitWire(hitW.first.id, hitW.second.x, hitW.second.y, wireDragStart)
                                }
                            }
                            wireDragStart = null
                            wireDragPreviewEnd = null
                            continue
                        }
                        wireDragStart = null
                        wireDragPreviewEnd = null

                        // Handle tap (< 12px movement and not multi-touch)
                        if (!isTwoFinger && totalMove <= 12f) {
                            val wx = worldDown.x
                            val wy = worldDown.y
                            when (cur.tool) {
                                EditorTool.SELECT -> {
                                    val c = hitComponent(wx, wy)
                                    if (c != null) {
                                        if (c.id in cur.selectedIds && c.type in setOf(
                                                ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH,
                                                ComponentType.PUSH_BUTTON, ComponentType.SPDT_SWITCH
                                            )
                                        ) {
                                            onToggleSwitch(c.id)
                                        } else {
                                            onSelectSingle(c.id)
                                        }
                                    } else {
                                        val w = hitWire(wx, wy)
                                        if (w != null) {
                                            onSelectSingle(w.first.id)
                                        } else {
                                            val lbl = hitLabel(wx, wy)
                                            onSelectSingle(lbl?.id)
                                        }
                                    }
                                }

                                EditorTool.RESISTOR -> onAddComponent(ComponentType.RESISTOR, wx, wy)
                                EditorTool.BATTERY -> onAddComponent(ComponentType.DC_BATTERY, wx, wy)
                                EditorTool.GROUND -> onAddComponent(ComponentType.GROUND, wx, wy)
                                EditorTool.COMPONENT -> onAddComponent(cur.pendingPlaceType, wx, wy)

                                EditorTool.ROTATE -> {
                                    hitComponent(wx, wy)?.let { onRotateComponent(it.id) }
                                }

                                EditorTool.DELETE -> {
                                    val c = hitComponent(wx, wy)
                                    if (c != null) {
                                        onDeleteComponent(c.id)
                                    } else {
                                        val w = hitWire(wx, wy)
                                        if (w != null) {
                                            onDeleteWire(w.first.id)
                                        } else {
                                            hitLabel(wx, wy)?.let { onDeleteLabel(it.id) }
                                        }
                                    }
                                }

                                EditorTool.WIRE -> {
                                    val term = hitTerminal(wx, wy)
                                    val pending = cur.pendingWireFrom
                                    if (term != null) {
                                        if (pending == null) {
                                            onSetPendingWire(term.first)
                                        } else if (pending != term.first) {
                                            onAddWire(pending, term.first)
                                        } else {
                                            onSetPendingWire(null)
                                        }
                                    } else {
                                        val wHit = hitWire(wx, wy)
                                        if (wHit != null) {
                                            onSplitWire(wHit.first.id, wHit.second.x, wHit.second.y, pending)
                                        } else {
                                            onSetPendingWire(null)
                                        }
                                    }
                                }

                                EditorTool.TEXT -> onRequestTextLabel(wx, wy)

                                EditorTool.MEASURE -> {
                                    val term = hitTerminal(wx, wy)
                                    if (term != null) {
                                        val key = TopologyEngine.terminalKey(term.first.componentId, term.first.terminalId)
                                        cur.topology.terminalToNode[key]?.let { onMeasureNodeTap(it) }
                                    } else {
                                        val wHit = hitWire(wx, wy)
                                        if (wHit != null) {
                                            cur.topology.wireToNode[wHit.first.id]?.let { onMeasureNodeTap(it) }
                                        }
                                    }
                                }

                                EditorTool.PAN -> {}
                            }
                        }
                    }
                }
        ) {
            val wPx = size.width
            val hPx = size.height

            // 1. Grid Background in screen/world coords
            if (state.showGrid) {
                val leftW = -state.panX / state.zoom
                val topW = -state.panY / state.zoom
                val rightW = (wPx - state.panX) / state.zoom
                val bottomW = (hPx - state.panY) / state.zoom

                val step = Geometry.GRID_SIZE
                val startX = floor(leftW / step).toInt() * step
                val endX = ceil(rightW / step).toInt() * step
                val startY = floor(topW / step).toInt() * step
                val endY = ceil(bottomW / step).toInt() * step

                var x = startX
                while (x <= endX) {
                    val sx = x * state.zoom + state.panX
                    val isMajor = (round(x / step).toInt() % 5) == 0
                    drawLine(
                        color = if (isMajor) palette.gridMajor else palette.gridMinor,
                        start = Offset(sx, 0f),
                        end = Offset(sx, hPx),
                        strokeWidth = if (isMajor) 1.4f else 0.8f
                    )
                    x += step
                }
                var y = startY
                while (y <= endY) {
                    val sy = y * state.zoom + state.panY
                    val isMajor = (round(y / step).toInt() % 5) == 0
                    drawLine(
                        color = if (isMajor) palette.gridMajor else palette.gridMinor,
                        start = Offset(0f, sy),
                        end = Offset(wPx, sy),
                        strokeWidth = if (isMajor) 1.4f else 0.8f
                    )
                    y += step
                }
            }

            // World-space transform for schematic elements
            withTransform({
                translate(state.panX, state.panY)
                scale(state.zoom, state.zoom, Offset.Zero)
            }) {
                val compMap = state.doc.components.associateBy { it.id }
                val sim = state.simResult

                // 2. Wires + current flow animation
                for (w in state.doc.wires) {
                    val c1 = compMap[w.from.componentId] ?: continue
                    val c2 = compMap[w.to.componentId] ?: continue
                    val p1 = Geometry.getTerminalWorldPosition(c1, w.from.terminalId)
                    val p2 = Geometry.getTerminalWorldPosition(c2, w.to.terminalId)
                    val pts = Geometry.buildOrthogonalWirePath(p1, p2, w.waypoints)

                    val nodeId = state.topology.wireToNode[w.id]
                    val nodeV = if (sim != null && nodeId != null) sim.nodeResults[nodeId]?.voltage else null
                    val isWireSelected = w.id in state.selectedIds
                    val isNodeHighlighted = nodeId != null && nodeId == state.highlightedNodeId

                    val wireCol = when {
                        isWireSelected -> palette.cyan
                        isNodeHighlighted -> palette.amber
                        nodeId == "0" -> palette.wireGround
                        nodeV != null && nodeV > 0.3 -> palette.wirePositive
                        nodeV != null && nodeV < -0.3 -> palette.wireNegative
                        else -> palette.wireDefault
                    }

                    val path = Path().apply {
                        pts.forEachIndexed { idx, pt ->
                            if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                        }
                    }

                    drawPath(
                        path = path,
                        color = wireCol,
                        style = Stroke(
                            width = if (isWireSelected || isNodeHighlighted) 3.4f else 2.2f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Animated current flow dots
                    val wCurrent = sim?.wireCurrents?.get(w.id) ?: 0.0
                    if (state.isRunning && !state.isPaused && state.overlays.currentAnimation && abs(wCurrent) > 1e-6) {
                        val flowDir = if (wCurrent >= 0.0) -1f else 1f
                        val speedScale = (abs(wCurrent).toFloat() * 4f).coerceIn(0.4f, 3.0f)
                        drawPath(
                            path = path,
                            color = palette.amber,
                            style = Stroke(
                                width = 2.6f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(
                                    intervals = floatArrayOf(4f, 12f),
                                    phase = animPhase * speedScale * flowDir
                                )
                            )
                        )
                    }
                }

                // Rubber-band wire preview
                val activeStart = wireDragStart ?: state.pendingWireFrom
                if (activeStart != null && wireDragPreviewEnd != null) {
                    val c1 = compMap[activeStart.componentId]
                    if (c1 != null) {
                        val p1 = Geometry.getTerminalWorldPosition(c1, activeStart.terminalId)
                        val pts = Geometry.buildOrthogonalWirePath(p1, wireDragPreviewEnd!!)
                        val p = Path().apply {
                            pts.forEachIndexed { i, pt -> if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
                        }
                        drawPath(
                            path = p,
                            color = palette.cyan,
                            style = Stroke(
                                width = 2.2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            )
                        )
                    }
                }

                // 3. Components
                for (comp in state.doc.components) {
                    val isSel = comp.id in state.selectedIds
                    val isHigh = comp.id == state.highlightedId
                    val cRes = sim?.componentResults?.get(comp.id)

                    if (isSel || isHigh) {
                        val def = ComponentCatalog.definitions[comp.type]
                        val bw = (def?.width ?: 60f) + 16f
                        val bh = (def?.height ?: 60f) + 16f
                        withTransform({
                            translate(comp.x, comp.y)
                            rotate(comp.rotation.toFloat(), Offset.Zero)
                        }) {
                            drawRect(
                                color = (if (isHigh) palette.amber else palette.cyan).copy(alpha = 0.08f),
                                topLeft = Offset(-bw / 2f, -bh / 2f),
                                size = Size(bw, bh)
                            )
                            drawRect(
                                color = if (isHigh) palette.amber else palette.cyan,
                                topLeft = Offset(-bw / 2f, -bh / 2f),
                                size = Size(bw, bh),
                                style = Stroke(
                                    width = 1.6f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
                                )
                            )
                        }
                    }

                    drawComponentSymbol(
                        comp = comp,
                        palette = palette,
                        result = cRes,
                        isSelected = isSel,
                        isHighlighted = isHigh,
                        isDark = state.isDark
                    )

                    // Terminals
                    for (wt in Geometry.getAllTerminalsWorld(comp)) {
                        val ep = WireEndpoint(comp.id, wt.terminal.id)
                        val isPending = ep == state.pendingWireFrom || ep == wireDragStart
                        val termKey = TopologyEngine.terminalKey(comp.id, wt.terminal.id)
                        val nId = state.topology.terminalToNode[termKey]
                        val isProbeA = nId != null && nId == state.measureNodeA
                        val isProbeB = nId != null && nId == state.measureNodeB

                        val dotCol = when {
                            isPending -> palette.amber
                            isProbeA -> palette.rose
                            isProbeB -> palette.emerald
                            state.tool == EditorTool.WIRE || state.tool == EditorTool.MEASURE -> palette.terminalRing
                            else -> palette.terminalRing.copy(alpha = 0.7f)
                        }

                        if (isPending || isProbeA || isProbeB) {
                            drawCircle(dotCol.copy(alpha = 0.25f), radius = 9f, center = Offset(wt.worldX, wt.worldY))
                        }
                        if (comp.type != ComponentType.JUNCTION) {
                            drawCircle(palette.canvasBg, radius = 3.8f, center = Offset(wt.worldX, wt.worldY))
                            drawCircle(dotCol, radius = 3.8f, center = Offset(wt.worldX, wt.worldY), style = Stroke(1.6f))
                        }
                    }

                    // Live Current & Power telemetry below/above component
                    if (sim != null && cRes != null && comp.type != ComponentType.JUNCTION && comp.type != ComponentType.GROUND) {
                        val parts = mutableListOf<String>()
                        if (state.overlays.branchCurrents && abs(cRes.current) > 1e-9) {
                            parts.add(UnitFormatter.formatCurrent(cRes.current))
                        }
                        if (state.overlays.powerValues && abs(cRes.power) > 1e-7) {
                            parts.add(UnitFormatter.formatPower(cRes.power))
                        }
                        if (parts.isNotEmpty()) {
                            val telemetry = parts.joinToString(" · ")
                            val yOff = if (comp.rotation == 90 || comp.rotation == 270) 64f else 46f
                            val paint = Paint().apply {
                                isAntiAlias = true
                                color = palette.emerald.toArgb()
                                textSize = 9.5f
                                textAlign = Paint.Align.CENTER
                                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                            }
                            drawContext.canvas.nativeCanvas.drawText(telemetry, comp.x, comp.y + yOff, paint)
                        }
                    }
                }

                // 4. Node Voltage Badges
                if (sim != null && state.overlays.nodeVoltages) {
                    val nodeAnchor = mutableMapOf<String, PointF2>()
                    for (node in state.topology.nodes) {
                        if (node.isGround) continue
                        val firstEp = node.terminals.firstOrNull() ?: continue
                        val c = compMap[firstEp.componentId] ?: continue
                        val pt = Geometry.getTerminalWorldPosition(c, firstEp.terminalId)
                        nodeAnchor[node.id] = pt
                    }
                    for ((nId, pt) in nodeAnchor) {
                        val v = sim.nodeResults[nId]?.voltage ?: continue
                        val txt = "$nId: ${UnitFormatter.formatVoltage(v)}"
                        val paint = Paint().apply {
                            isAntiAlias = true
                            color = palette.cyan.toArgb()
                            textSize = 9.5f
                            textAlign = Paint.Align.LEFT
                            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        }
                        val wText = paint.measureText(txt)
                        drawRoundRect(
                            color = palette.surfaceElevated.copy(alpha = 0.9f),
                            topLeft = Offset(pt.x + 6f, pt.y - 20f),
                            size = Size(wText + 8f, 15f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f)
                        )
                        drawContext.canvas.nativeCanvas.drawText(txt, pt.x + 10f, pt.y - 9f, paint)
                    }
                }

                // 5. Text Annotations
                for (lbl in state.doc.labels) {
                    val isSel = lbl.id in state.selectedIds
                    val paint = Paint().apply {
                        isAntiAlias = true
                        color = (if (isSel) palette.cyan else palette.amber).toArgb()
                        textSize = 13f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    drawContext.canvas.nativeCanvas.drawText(lbl.text, lbl.x, lbl.y, paint)
                }
            }
        }

        // Top-left live status chip + wire prompt
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusColor = when {
                state.diagnostics.any { it.severity == DiagnosticSeverity.ERROR } -> palette.rose
                state.isRunning && !state.isPaused -> palette.emerald
                state.isPaused -> palette.amber
                else -> palette.textMuted
            }
            val statusLabel = when {
                state.diagnostics.any { it.severity == DiagnosticSeverity.ERROR } -> "ERR"
                state.isRunning && !state.isPaused -> "LIVE · ${state.simConfig.mode.label}"
                state.isPaused -> "PAUSED"
                else -> "READY"
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.surfaceElevated.copy(alpha = 0.92f),
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = statusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = palette.textPrimary
                    )
                }
            }

            if (state.tool == EditorTool.WIRE) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.cyan.copy(alpha = 0.16f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.cyan)
                ) {
                    Text(
                        text = if (state.pendingWireFrom == null) "Tap terminal or drag to wire" else "Tap destination terminal or wire",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 11.sp,
                        color = palette.cyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (state.tool in setOf(EditorTool.RESISTOR, EditorTool.BATTERY, EditorTool.GROUND, EditorTool.COMPONENT)) {
                val name = ComponentCatalog.definitions[state.pendingPlaceType]?.shortName ?: "Part"
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.amber.copy(alpha = 0.16f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.amber)
                ) {
                    Text(
                        text = "Tap canvas to place $name",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 11.sp,
                        color = palette.amber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Top-right differential probe HUD (Measure mode)
        if (state.tool == EditorTool.MEASURE || state.measureNodeA != null) {
            val vA = state.measureNodeA?.let { state.simResult?.nodeResults?.get(it)?.voltage ?: if (it == "0") 0.0 else null }
            val vB = state.measureNodeB?.let { state.simResult?.nodeResults?.get(it)?.voltage ?: if (it == "0") 0.0 else null }
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                shape = RoundedCornerShape(8.dp),
                color = palette.surfaceElevated.copy(alpha = 0.95f),
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.cyan)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("PROBE ΔV", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.cyan)
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear probe",
                            tint = palette.textMuted,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onClearMeasure() }
                        )
                    }
                    Text(
                        text = "A (${state.measureNodeA ?: "—"}): ${vA?.let { UnitFormatter.formatVoltage(it) } ?: "Tap node"}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.rose
                    )
                    Text(
                        text = "B (${state.measureNodeB ?: "—"}): ${vB?.let { UnitFormatter.formatVoltage(it) } ?: "Tap 2nd node"}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.emerald
                    )
                    if (vA != null && vB != null) {
                        Text(
                            text = "ΔV = ${UnitFormatter.formatVoltage(vA - vB)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = palette.amber
                        )
                    }
                }
            }
        }

        // Bottom-right Zoom & Fit controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(
                onClick = { onViewportChange((state.zoom * 1.2f).coerceIn(0.35f, 4.5f), state.panX, state.panY) },
                containerColor = palette.surfaceElevated,
                contentColor = palette.textPrimary,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Zoom In", modifier = Modifier.size(18.dp))
            }
            SmallFloatingActionButton(
                onClick = { onViewportChange((state.zoom / 1.2f).coerceIn(0.35f, 4.5f), state.panX, state.panY) },
                containerColor = palette.surfaceElevated,
                contentColor = palette.textPrimary,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom Out", modifier = Modifier.size(18.dp))
            }
            SmallFloatingActionButton(
                onClick = {
                    if (canvasSize.width > 0 && canvasSize.height > 0) {
                        onFitToScreen(canvasSize.width.toFloat(), canvasSize.height.toFloat())
                    }
                },
                containerColor = palette.surfaceElevated,
                contentColor = palette.cyan,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.CenterFocusStrong, contentDescription = "Fit to Screen", modifier = Modifier.size(18.dp))
            }
        }

        // Bottom-center floating selection quick actions
        val selectedComp = state.selectedIds.singleOrNull()?.let { id ->
            state.doc.components.firstOrNull { it.id == id }
        }
        if (state.selectedIds.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                shape = RoundedCornerShape(10.dp),
                color = palette.surfaceElevated.copy(alpha = 0.95f),
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.cyan.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (selectedComp != null) {
                        Text(
                            text = selectedComp.refName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = palette.cyan,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        if (selectedComp.type in setOf(
                                ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH,
                                ComponentType.PUSH_BUTTON, ComponentType.SPDT_SWITCH, ComponentType.FUSE
                            )
                        ) {
                            IconButton(onClick = { onToggleSwitch(selectedComp.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.ToggleOn, contentDescription = "Toggle", tint = palette.emerald, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = onOpenProperties, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Tune, contentDescription = "Edit Properties", tint = palette.cyan, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onRotateSelected, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.RotateRight, contentDescription = "Rotate", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onFlipSelected, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Flip, contentDescription = "Flip", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onCopySelected, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                        }
                    }
                    IconButton(onClick = onDeleteSelected, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = palette.rose, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

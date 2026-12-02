package com.electrolab.simulator.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.electrolab.simulator.data.ComponentCatalog
import com.electrolab.simulator.data.LearningExamples
import com.electrolab.simulator.data.ProjectStorage
import com.electrolab.simulator.engine.MnaSolver
import com.electrolab.simulator.engine.TopologyEngine
import com.electrolab.simulator.engine.TopologyGraph
import com.electrolab.simulator.model.*
import com.electrolab.simulator.util.Geometry
import com.electrolab.simulator.util.SpiceNetlist
import com.electrolab.simulator.util.UnitFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

data class LogEntry(
    val id: String,
    val time: String,
    val level: String, // "info", "success", "warn", "error"
    val message: String
)

data class ElectroLabUiState(
    val doc: CircuitDocument,
    val activeExample: LearningExample?,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val tool: EditorTool = EditorTool.SELECT,
    val pendingPlaceType: ComponentType = ComponentType.RESISTOR,
    val selectedIds: Set<String> = emptySet(),
    val highlightedId: String? = null,
    val highlightedNodeId: String? = null,
    val zoom: Float = 1.0f,
    val panX: Float = 40f,
    val panY: Float = 40f,
    val gridSnap: Boolean = true,
    val showGrid: Boolean = true,
    val isDark: Boolean = true,
    val simConfig: SimulationConfig = SimulationConfig(),
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val simResult: SimulationResult? = null,
    val stepIndex: Int = 0,
    val overlays: OverlayVisibility = OverlayVisibility(),
    val topology: TopologyGraph,
    val diagnostics: List<DiagnosticIssue> = emptyList(),
    val logs: List<LogEntry> = emptyList(),
    val savedProjects: List<CircuitDocument> = emptyList(),
    val pendingWireFrom: WireEndpoint? = null,
    val measureNodeA: String? = null,
    val measureNodeB: String? = null,
    val hasClipboard: Boolean = false,
    val toastMessage: String? = null
)

class CircuitViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val undoStack = ArrayDeque<CircuitDocument>()
    private val redoStack = ArrayDeque<CircuitDocument>()
    private var clipboard: List<CircuitComponent> = emptyList()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _uiState: MutableStateFlow<ElectroLabUiState>
    val uiState: StateFlow<ElectroLabUiState>

    init {
        val savedActive = ProjectStorage.loadActiveWorkspace(appContext)
        val initialExample = if (savedActive == null) LearningExamples.examples.first() else null
        val initialDoc = savedActive ?: initialExample!!.circuit
        val savedList = ProjectStorage.loadSavedProjects(appContext)
        val initialTopo = TopologyEngine.buildTopology(initialDoc.components, initialDoc.wires)
        val initialDiag = TopologyEngine.validateCircuit(initialDoc.components, initialDoc.wires, initialTopo)
        val initialConfig = SimulationConfig(
            mode = initialExample?.recommendedMode ?: SimulationMode.DC,
            transientDuration = initialExample?.recommendedDuration ?: 0.05,
            transientStep = initialExample?.recommendedStep ?: 0.0002
        )
        val initialSim = if (initialDiag.none { it.severity == DiagnosticSeverity.ERROR }) {
            MnaSolver.runSimulation(initialDoc.components, initialDoc.wires, initialConfig)
        } else null

        _uiState = MutableStateFlow(
            ElectroLabUiState(
                doc = initialDoc,
                activeExample = initialExample,
                simConfig = initialConfig,
                isRunning = initialSim?.converged == true,
                simResult = initialSim,
                topology = initialTopo,
                diagnostics = initialDiag,
                savedProjects = savedList,
                logs = listOf(
                    LogEntry(
                        id = UUID.randomUUID().toString(),
                        time = timeFmt.format(Date()),
                        level = "info",
                        message = "ELECTRO LAB initialized with ${initialDoc.name}"
                    )
                )
            )
        )
        uiState = _uiState.asStateFlow()
    }

    private fun pushLog(level: String, message: String) {
        val entry = LogEntry(UUID.randomUUID().toString(), timeFmt.format(Date()), level, message)
        _uiState.update { state ->
            state.copy(logs = (listOf(entry) + state.logs).take(60))
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    private fun pushUndoSnapshot(doc: CircuitDocument) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(doc)
        redoStack.clear()
    }

    private fun commitDocument(
        newDoc: CircuitDocument,
        recordHistory: Boolean = true,
        reSimulateIfRunning: Boolean = true
    ) {
        val stamped = newDoc.copy(updatedAt = System.currentTimeMillis())
        if (recordHistory) {
            pushUndoSnapshot(_uiState.value.doc)
        }
        ProjectStorage.saveActiveWorkspace(appContext, stamped)

        val topo = TopologyEngine.buildTopology(stamped.components, stamped.wires)
        val diag = TopologyEngine.validateCircuit(stamped.components, stamped.wires, topo)

        val current = _uiState.value
        val nextSim = if (reSimulateIfRunning && current.isRunning && !current.isPaused) {
            if (diag.any { it.severity == DiagnosticSeverity.ERROR }) {
                null
            } else {
                MnaSolver.runSimulation(stamped.components, stamped.wires, current.simConfig)
            }
        } else if (!current.isRunning) {
            null
        } else {
            current.simResult
        }

        _uiState.update {
            it.copy(
                doc = stamped,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                topology = topo,
                diagnostics = diag,
                simResult = nextSim
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStack.addLast(_uiState.value.doc)
        applyRestoredDoc(prev)
        pushLog("info", "Undid last circuit edit")
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_uiState.value.doc)
        applyRestoredDoc(next)
        pushLog("info", "Redid circuit edit")
    }

    private fun applyRestoredDoc(restored: CircuitDocument) {
        ProjectStorage.saveActiveWorkspace(appContext, restored)
        val topo = TopologyEngine.buildTopology(restored.components, restored.wires)
        val diag = TopologyEngine.validateCircuit(restored.components, restored.wires, topo)
        val curr = _uiState.value
        val nextSim = if (curr.isRunning && !curr.isPaused && diag.none { it.severity == DiagnosticSeverity.ERROR }) {
            MnaSolver.runSimulation(restored.components, restored.wires, curr.simConfig)
        } else curr.simResult

        _uiState.update {
            it.copy(
                doc = restored,
                selectedIds = emptySet(),
                pendingWireFrom = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                topology = topo,
                diagnostics = diag,
                simResult = nextSim
            )
        }
    }

    // ======================== TOOLS & NAVIGATION ========================

    fun setTool(tool: EditorTool, placeType: ComponentType? = null) {
        _uiState.update {
            it.copy(
                tool = tool,
                pendingPlaceType = placeType ?: when (tool) {
                    EditorTool.RESISTOR -> ComponentType.RESISTOR
                    EditorTool.BATTERY -> ComponentType.DC_BATTERY
                    EditorTool.GROUND -> ComponentType.GROUND
                    else -> it.pendingPlaceType
                },
                pendingWireFrom = null
            )
        }
    }

    fun selectSingle(id: String?) {
        _uiState.update {
            it.copy(
                selectedIds = if (id != null) setOf(id) else emptySet(),
                highlightedId = null,
                highlightedNodeId = null
            )
        }
    }

    fun toggleSelection(id: String) {
        _uiState.update { s ->
            val next = if (id in s.selectedIds) s.selectedIds - id else s.selectedIds + id
            s.copy(selectedIds = next)
        }
    }

    fun highlightComponent(id: String?) {
        _uiState.update {
            it.copy(
                highlightedId = id,
                selectedIds = if (id != null) setOf(id) else it.selectedIds
            )
        }
    }

    fun highlightNode(nodeId: String?) {
        _uiState.update { it.copy(highlightedNodeId = nodeId) }
    }

    fun setViewport(zoom: Float, panX: Float, panY: Float) {
        _uiState.update {
            it.copy(
                zoom = zoom.coerceIn(0.35f, 4.5f),
                panX = panX,
                panY = panY
            )
        }
    }

    fun zoomBy(factor: Float) {
        _uiState.update { s ->
            s.copy(zoom = (s.zoom * factor).coerceIn(0.35f, 4.5f))
        }
    }

    fun fitToScreen(viewportWidthPx: Float, viewportHeightPx: Float) {
        val comps = _uiState.value.doc.components
        if (comps.isEmpty() || viewportWidthPx <= 0f || viewportHeightPx <= 0f) {
            setViewport(1.0f, 40f, 40f)
            return
        }
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (c in comps) {
            minX = min(minX, c.x - 70f)
            maxX = max(maxX, c.x + 70f)
            minY = min(minY, c.y - 70f)
            maxY = max(maxY, c.y + 70f)
        }
        val bw = max(160f, maxX - minX)
        val bh = max(160f, maxY - minY)
        val pad = 0.84f
        val newZoom = min(viewportWidthPx * pad / bw, viewportHeightPx * pad / bh).coerceIn(0.45f, 2.2f)
        val centerX = (minX + maxX) / 2f
        val centerY = (minY + maxY) / 2f
        val panX = viewportWidthPx / 2f - centerX * newZoom
        val panY = viewportHeightPx / 2f - centerY * newZoom
        setViewport(newZoom, panX, panY)
    }

    fun toggleGridSnap() {
        _uiState.update { it.copy(gridSnap = !it.gridSnap) }
    }

    fun toggleShowGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDark = !it.isDark) }
    }

    fun updateOverlays(transform: (OverlayVisibility) -> OverlayVisibility) {
        _uiState.update { it.copy(overlays = transform(it.overlays)) }
    }

    // ======================== CIRCUIT EDITING ========================

    private fun snap(v: Float): Float =
        if (_uiState.value.gridSnap) UnitFormatter.snapToGrid(v, Geometry.GRID_SIZE) else v

    fun addComponentAt(type: ComponentType, worldX: Float, worldY: Float): CircuitComponent {
        val doc = _uiState.value.doc
        val newComp = Geometry.createComponentInstance(type, snap(worldX), snap(worldY), doc.components)
        commitDocument(doc.copy(components = doc.components + newComp))
        _uiState.update {
            it.copy(
                selectedIds = setOf(newComp.id),
                tool = EditorTool.SELECT
            )
        }
        pushLog("info", "Added ${newComp.refName} (${ComponentCatalog.definitions[type]?.shortName ?: type.wireName})")
        return newComp
    }

    fun beginDragHistorySnapshot(): CircuitDocument = _uiState.value.doc

    fun moveComponentLive(id: String, worldX: Float, worldY: Float) {
        val sx = snap(worldX)
        val sy = snap(worldY)
        _uiState.update { s ->
            val updatedComps = s.doc.components.map { c ->
                if (c.id == id) c.copy(x = sx, y = sy) else c
            }
            val nextDoc = s.doc.copy(components = updatedComps)
            val topo = TopologyEngine.buildTopology(nextDoc.components, nextDoc.wires)
            s.copy(doc = nextDoc, topology = topo)
        }
    }

    fun finishDragCommit(snapshotBeforeDrag: CircuitDocument) {
        val currentDoc = _uiState.value.doc
        if (currentDoc.components != snapshotBeforeDrag.components) {
            pushUndoSnapshot(snapshotBeforeDrag)
            commitDocument(currentDoc, recordHistory = false, reSimulateIfRunning = true)
        }
    }

    fun rotateComponent(id: String) {
        val doc = _uiState.value.doc
        val next = doc.copy(
            components = doc.components.map { c ->
                if (c.id == id) c.copy(rotation = (c.rotation + 90) % 360) else c
            }
        )
        commitDocument(next)
    }

    fun rotateSelected() {
        val sel = _uiState.value.selectedIds
        if (sel.isEmpty()) return
        val doc = _uiState.value.doc
        val next = doc.copy(
            components = doc.components.map { c ->
                if (c.id in sel) c.copy(rotation = (c.rotation + 90) % 360) else c
            }
        )
        commitDocument(next)
    }

    fun flipSelected(horizontal: Boolean) {
        val sel = _uiState.value.selectedIds
        if (sel.isEmpty()) return
        val doc = _uiState.value.doc
        val next = doc.copy(
            components = doc.components.map { c ->
                if (c.id in sel) {
                    if (horizontal) c.copy(flipX = !c.flipX) else c.copy(flipY = !c.flipY)
                } else c
            }
        )
        commitDocument(next)
    }

    fun deleteComponent(id: String) {
        val doc = _uiState.value.doc
        val next = doc.copy(
            components = doc.components.filter { it.id != id },
            wires = doc.wires.filter { it.from.componentId != id && it.to.componentId != id }
        )
        commitDocument(next)
        _uiState.update { it.copy(selectedIds = it.selectedIds - id) }
    }

    fun deleteWire(id: String) {
        val doc = _uiState.value.doc
        commitDocument(doc.copy(wires = doc.wires.filter { it.id != id }))
        _uiState.update { it.copy(selectedIds = it.selectedIds - id) }
    }

    fun deleteLabel(id: String) {
        val doc = _uiState.value.doc
        commitDocument(doc.copy(labels = doc.labels.filter { it.id != id }))
        _uiState.update { it.copy(selectedIds = it.selectedIds - id) }
    }

    fun deleteSelected() {
        val sel = _uiState.value.selectedIds
        if (sel.isEmpty()) return
        val doc = _uiState.value.doc
        val next = doc.copy(
            components = doc.components.filter { it.id !in sel },
            wires = doc.wires.filter { it.id !in sel && it.from.componentId !in sel && it.to.componentId !in sel },
            labels = doc.labels.filter { it.id !in sel }
        )
        commitDocument(next)
        _uiState.update { it.copy(selectedIds = emptySet()) }
        pushLog("info", "Deleted ${sel.size} selected item(s)")
    }

    fun copySelected() {
        val sel = _uiState.value.selectedIds
        val copied = _uiState.value.doc.components.filter { it.id in sel }
        if (copied.isEmpty()) return
        clipboard = copied
        _uiState.update { it.copy(hasClipboard = true) }
        showToast("Copied ${copied.size} component(s)")
    }

    fun pasteClipboard() {
        if (clipboard.isEmpty()) return
        val doc = _uiState.value.doc
        var acc = doc.components.toMutableList()
        val pastedIds = mutableSetOf<String>()
        for (src in clipboard) {
            val newComp = Geometry.createComponentInstance(src.type, snap(src.x + 40f), snap(src.y + 40f), acc)
                .copy(
                    rotation = src.rotation,
                    flipX = src.flipX,
                    flipY = src.flipY,
                    properties = src.properties.toMap(),
                    units = src.units.toMap()
                )
            acc.add(newComp)
            pastedIds.add(newComp.id)
        }
        commitDocument(doc.copy(components = acc))
        _uiState.update { it.copy(selectedIds = pastedIds) }
        showToast("Pasted ${pastedIds.size} component(s)")
    }

    fun updateComponentProperty(compId: String, key: String, value: Any, unit: String? = null) {
        val doc = _uiState.value.doc
        val next = doc.copy(
            components = doc.components.map { c ->
                if (c.id == compId) {
                    val newProps = c.properties.toMutableMap().apply { put(key, value) }
                    val newUnits = if (unit != null) c.units.toMutableMap().apply { put(key, unit) } else c.units
                    c.copy(properties = newProps, units = newUnits)
                } else c
            }
        )
        commitDocument(next)
    }

    fun updateComponentRefName(compId: String, newRef: String) {
        val clean = newRef.trim()
        if (clean.isEmpty()) return
        val doc = _uiState.value.doc
        val next = doc.copy(
            components = doc.components.map { c ->
                if (c.id == compId) c.copy(refName = clean) else c
            }
        )
        commitDocument(next)
    }

    fun toggleInteractiveComponent(compId: String) {
        val comp = _uiState.value.doc.components.firstOrNull { it.id == compId } ?: return
        when (comp.type) {
            ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON -> {
                val curr = comp.properties["closed"] as? Boolean ?: false
                updateComponentProperty(compId, "closed", !curr)
                pushLog("info", "${comp.refName} switched ${if (!curr) "CLOSED" else "OPEN"}")
            }
            ComponentType.SPDT_SWITCH -> {
                val curr = comp.properties["position"]?.toString() ?: "A"
                val nxt = if (curr == "A") "B" else "A"
                updateComponentProperty(compId, "position", nxt)
                pushLog("info", "${comp.refName} toggled to Position $nxt")
            }
            ComponentType.FUSE -> {
                val blown = comp.properties["blown"] as? Boolean ?: false
                if (blown) {
                    updateComponentProperty(compId, "blown", false)
                    pushLog("info", "${comp.refName} replaced (intact)")
                }
            }
            else -> {}
        }
    }

    fun setPendingWireFrom(endpoint: WireEndpoint?) {
        _uiState.update { it.copy(pendingWireFrom = endpoint) }
    }

    fun addWire(from: WireEndpoint, to: WireEndpoint) {
        if (from.componentId == to.componentId && from.terminalId == to.terminalId) return
        val doc = _uiState.value.doc
        val dup = doc.wires.any {
            (it.from == from && it.to == to) || (it.from == to && it.to == from)
        }
        if (dup) return
        val w = Wire(
            id = "w_${UUID.randomUUID().toString().take(8)}",
            from = from,
            to = to
        )
        commitDocument(doc.copy(wires = doc.wires + w))
        _uiState.update { it.copy(pendingWireFrom = null) }
    }

    fun splitWireWithJunction(wireId: String, worldX: Float, worldY: Float, connectFrom: WireEndpoint?) {
        val doc = _uiState.value.doc
        val targetWire = doc.wires.firstOrNull { it.id == wireId } ?: return
        val junc = Geometry.createComponentInstance(ComponentType.JUNCTION, snap(worldX), snap(worldY), doc.components)
        val jEp = WireEndpoint(junc.id, "node")
        val w1 = Wire("w_${UUID.randomUUID().toString().take(8)}", targetWire.from, jEp)
        val w2 = Wire("w_${UUID.randomUUID().toString().take(8)}", jEp, targetWire.to)
        val newWires = doc.wires.filter { it.id != wireId }.toMutableList().apply {
            add(w1)
            add(w2)
            if (connectFrom != null && connectFrom.componentId != junc.id) {
                add(Wire("w_${UUID.randomUUID().toString().take(8)}", connectFrom, jEp))
            }
        }
        commitDocument(
            doc.copy(
                components = doc.components + junc,
                wires = newWires
            )
        )
        _uiState.update { it.copy(pendingWireFrom = null) }
    }

    fun addTextLabel(worldX: Float, worldY: Float, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val doc = _uiState.value.doc
        val lbl = TextLabel("lbl_${UUID.randomUUID().toString().take(8)}", snap(worldX), snap(worldY), clean)
        commitDocument(doc.copy(labels = doc.labels + lbl))
        _uiState.update { it.copy(tool = EditorTool.SELECT, selectedIds = setOf(lbl.id)) }
    }

    fun autoAlignComponents() {
        val doc = _uiState.value.doc
        val aligned = doc.components.map { c ->
            c.copy(
                x = round(c.x / 40f) * 40f,
                y = round(c.y / 40f) * 40f
            )
        }
        commitDocument(doc.copy(components = aligned))
        showToast("Aligned components to 40px major grid")
    }

    fun autoAddGround() {
        val doc = _uiState.value.doc
        val candidate = doc.components.firstOrNull {
            it.type in setOf(
                ComponentType.DC_BATTERY,
                ComponentType.DC_VOLTAGE_SOURCE,
                ComponentType.AC_VOLTAGE_SOURCE,
                ComponentType.ADJUSTABLE_PSU,
                ComponentType.FUNCTION_GENERATOR
            )
        }
        if (candidate != null) {
            val negPos = Geometry.getTerminalWorldPosition(candidate, "neg")
            val gnd = Geometry.createComponentInstance(ComponentType.GROUND, snap(negPos.x), snap(negPos.y + 60f), doc.components)
            val w = Wire("w_${UUID.randomUUID().toString().take(8)}", WireEndpoint(candidate.id, "neg"), WireEndpoint(gnd.id, "gnd"))
            commitDocument(doc.copy(components = doc.components + gnd, wires = doc.wires + w))
            pushLog("success", "Auto-placed Ground ${gnd.refName} on ${candidate.refName} (-)")
        } else {
            val gnd = Geometry.createComponentInstance(ComponentType.GROUND, 240f, 320f, doc.components)
            commitDocument(doc.copy(components = doc.components + gnd))
            pushLog("info", "Placed Ground ${gnd.refName} on canvas")
        }
    }

    fun handleMeasureTap(nodeId: String) {
        _uiState.update { s ->
            when {
                s.measureNodeA == null -> s.copy(measureNodeA = nodeId, measureNodeB = null)
                s.measureNodeB == null -> s.copy(measureNodeB = nodeId)
                else -> s.copy(measureNodeA = nodeId, measureNodeB = null)
            }
        }
    }

    fun clearMeasureProbe() {
        _uiState.update { it.copy(measureNodeA = null, measureNodeB = null) }
    }

    // ======================== SIMULATION CONTROLS ========================

    fun runSimulation() {
        val doc = _uiState.value.doc
        val topo = TopologyEngine.buildTopology(doc.components, doc.wires)
        val diag = TopologyEngine.validateCircuit(doc.components, doc.wires, topo)
        val errors = diag.filter { it.severity == DiagnosticSeverity.ERROR }
        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    topology = topo,
                    diagnostics = diag,
                    isRunning = false,
                    isPaused = false,
                    simResult = null
                )
            }
            pushLog("error", "Simulation blocked: ${errors.first().title}")
            showToast("Fix error: ${errors.first().title}")
            return
        }

        val res = MnaSolver.runSimulation(doc.components, doc.wires, _uiState.value.simConfig)
        _uiState.update {
            it.copy(
                topology = topo,
                diagnostics = diag,
                isRunning = res.converged,
                isPaused = false,
                simResult = res,
                stepIndex = res.transientSamples.lastIndex.coerceAtLeast(0)
            )
        }
        if (res.converged) {
            pushLog("success", "${res.mode.label} solved in ${res.iterations} iter(s)")
        } else {
            pushLog("error", res.errorMessage ?: "Simulation failed to converge")
        }
    }

    fun togglePause() {
        _uiState.update { s ->
            if (!s.isRunning) s else s.copy(isPaused = !s.isPaused)
        }
    }

    fun stopSimulation() {
        _uiState.update { it.copy(isRunning = false, isPaused = false, simResult = null) }
        pushLog("info", "Simulation stopped")
    }

    fun stepSimulation() {
        val s = _uiState.value
        val samples = s.simResult?.transientSamples
        if (samples != null && samples.isNotEmpty()) {
            _uiState.update {
                it.copy(isPaused = true, stepIndex = (it.stepIndex + 1) % samples.size)
            }
        } else {
            runSimulation()
            _uiState.update { it.copy(isPaused = true) }
        }
    }

    fun resetSimulation() {
        val doc = _uiState.value.doc
        val resetComps = doc.components.map { c ->
            if (c.type == ComponentType.FUSE && (c.properties["blown"] as? Boolean == true)) {
                c.copy(properties = c.properties + ("blown" to false))
            } else c
        }
        commitDocument(doc.copy(components = resetComps), recordHistory = false, reSimulateIfRunning = false)
        _uiState.update { it.copy(isRunning = false, isPaused = false, simResult = null, stepIndex = 0) }
        pushLog("info", "Simulation state reset")
    }

    fun clearWorkspace() {
        val blank = CircuitDocument(
            id = "proj_${UUID.randomUUID().toString().take(8)}",
            name = "Untitled Circuit",
            description = ""
        )
        commitDocument(blank, recordHistory = true, reSimulateIfRunning = false)
        _uiState.update {
            it.copy(
                activeExample = null,
                selectedIds = emptySet(),
                isRunning = false,
                isPaused = false,
                simResult = null,
                pendingWireFrom = null
            )
        }
        pushLog("info", "Workspace cleared")
    }

    fun setSimMode(mode: SimulationMode) {
        _uiState.update { it.copy(simConfig = it.simConfig.copy(mode = mode)) }
        if (_uiState.value.isRunning) {
            runSimulation()
        }
    }

    fun updateSimConfig(config: SimulationConfig) {
        _uiState.update { it.copy(simConfig = config) }
        if (_uiState.value.isRunning) {
            runSimulation()
        }
    }

    // ======================== EXAMPLES, PROJECTS & SPICE ========================

    fun loadExample(example: LearningExample) {
        undoStack.clear()
        redoStack.clear()
        val newConfig = _uiState.value.simConfig.copy(
            mode = example.recommendedMode,
            transientDuration = example.recommendedDuration,
            transientStep = example.recommendedStep
        )
        val topo = TopologyEngine.buildTopology(example.circuit.components, example.circuit.wires)
        val diag = TopologyEngine.validateCircuit(example.circuit.components, example.circuit.wires, topo)
        val res = if (diag.none { it.severity == DiagnosticSeverity.ERROR }) {
            MnaSolver.runSimulation(example.circuit.components, example.circuit.wires, newConfig)
        } else null

        ProjectStorage.saveActiveWorkspace(appContext, example.circuit)
        _uiState.update {
            it.copy(
                doc = example.circuit,
                activeExample = example,
                selectedIds = emptySet(),
                highlightedId = null,
                highlightedNodeId = null,
                pendingWireFrom = null,
                canUndo = false,
                canRedo = false,
                simConfig = newConfig,
                isRunning = res?.converged == true,
                isPaused = false,
                simResult = res,
                topology = topo,
                diagnostics = diag
            )
        }
        pushLog("success", "Loaded Example #${example.number}: ${example.title}")
    }

    fun renameDocument(newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        commitDocument(_uiState.value.doc.copy(name = clean), recordHistory = false, reSimulateIfRunning = false)
    }

    fun saveCurrentProject(customName: String? = null) {
        val curr = _uiState.value.doc
        val toSave = if (!customName.isNullOrBlank()) curr.copy(name = customName.trim()) else curr
        val updatedList = ProjectStorage.upsertProject(appContext, toSave)
        _uiState.update { it.copy(doc = toSave, savedProjects = updatedList) }
        showToast("Saved '${toSave.name}'")
        pushLog("success", "Saved project '${toSave.name}'")
    }

    fun openProject(project: CircuitDocument) {
        undoStack.clear()
        redoStack.clear()
        ProjectStorage.saveActiveWorkspace(appContext, project)
        val topo = TopologyEngine.buildTopology(project.components, project.wires)
        val diag = TopologyEngine.validateCircuit(project.components, project.wires, topo)
        _uiState.update {
            it.copy(
                doc = project,
                activeExample = null,
                selectedIds = emptySet(),
                canUndo = false,
                canRedo = false,
                isRunning = false,
                isPaused = false,
                simResult = null,
                topology = topo,
                diagnostics = diag
            )
        }
        pushLog("info", "Opened project '${project.name}'")
    }

    fun duplicateProject(project: CircuitDocument) {
        val copy = project.copy(
            id = "proj_${UUID.randomUUID().toString().take(8)}",
            name = "${project.name} (Copy)",
            updatedAt = System.currentTimeMillis()
        )
        val list = ProjectStorage.upsertProject(appContext, copy)
        _uiState.update { it.copy(savedProjects = list) }
        showToast("Duplicated '${project.name}'")
    }

    fun deleteProject(id: String) {
        val list = ProjectStorage.deleteProject(appContext, id)
        _uiState.update { it.copy(savedProjects = list) }
    }

    fun exportSpice(): String = SpiceNetlist.export(_uiState.value.doc, _uiState.value.simConfig)

    fun importSpice(text: String) {
        val res = SpiceNetlist.import(text)
        if (res.components.isEmpty()) {
            showToast("No valid SPICE components found")
            return
        }
        val importedDoc = CircuitDocument(
            id = "spice_${UUID.randomUUID().toString().take(8)}",
            name = "Imported SPICE Circuit",
            components = res.components,
            wires = res.wires
        )
        commitDocument(importedDoc, recordHistory = true, reSimulateIfRunning = false)
        _uiState.update { it.copy(activeExample = null, isRunning = false, simResult = null) }
        pushLog("success", "Imported ${res.components.size} component(s) from SPICE")
        showToast("Imported ${res.components.size} components")
    }

    fun buildCsvReport(): String {
        val state = _uiState.value
        val res = state.simResult ?: return "No simulation results available. Run simulation first."
        val sb = StringBuilder()
        sb.appendLine("# ELECTRO LAB Simulation Report: ${state.doc.name}")
        sb.appendLine("# Mode: ${res.mode.label}")
        sb.appendLine()
        sb.appendLine("Type,Ref/Node,Value,Voltage(V),Current(A),Power(W)")
        for ((_, n) in res.nodeResults.entries.sortedBy { it.key }) {
            sb.appendLine("NODE,${n.nodeId},,${String.format(Locale.US, "%.6f", n.voltage)},,")
        }
        for ((_, c) in res.componentResults.entries.sortedBy { it.value.refName }) {
            sb.appendLine(
                "COMP,${c.refName},\"${c.displayValue}\",${String.format(Locale.US, "%.6f", c.voltage)},${String.format(Locale.US, "%.6f", c.current)},${String.format(Locale.US, "%.6f", c.power)}"
            )
        }
        return sb.toString()
    }
}

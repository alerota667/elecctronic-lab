package com.electrolab.simulator.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.electrolab.simulator.model.*
import com.electrolab.simulator.ui.theme.ElectroLabTheme
import com.electrolab.simulator.ui.theme.LocalElectroPalette
import com.electrolab.simulator.util.UnitFormatter
import com.electrolab.simulator.viewmodel.CircuitViewModel

private enum class ActiveSheet {
    NONE,
    LIBRARY,
    PROPERTIES,
    ANALYSIS,
    WAVEFORM,
    DIAGNOSTICS,
    GUIDE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElectroLabApp(
    vm: CircuitViewModel = viewModel()
) {
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var showSpiceDialog by remember { mutableStateOf(false) }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var pendingTextWorldPos by remember { mutableStateOf<PointF2?>(null) }
    var canvasWidthPx by remember { mutableFloatStateOf(1080f) }
    var canvasHeightPx by remember { mutableFloatStateOf(1200f) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearToast()
        }
    }

    fun shareText(title: String, text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, title))
    }

    fun copyToClipboard(label: String, text: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    ElectroLabTheme(isDark = state.isDark) {
        val palette = LocalElectroPalette.current

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = palette.canvasBg
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // 1. TOP ENGINEERING HEADER & SIMULATION CONTROLS
                Surface(
                    color = palette.surfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showRenameDialog = true }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ElectricBolt,
                                    contentDescription = null,
                                    tint = palette.cyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "ELECTRO LAB",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = palette.cyan
                                    )
                                    Text(
                                        text = state.doc.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Transport controls
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // Mode selector chips
                                Row(
                                    modifier = Modifier
                                        .background(palette.canvasBg, RoundedCornerShape(6.dp))
                                        .border(1.dp, palette.panelBorder, RoundedCornerShape(6.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    SimulationMode.entries.forEach { mode ->
                                        val sel = state.simConfig.mode == mode
                                        val short = when (mode) {
                                            SimulationMode.DC -> "DC"
                                            SimulationMode.TRANSIENT -> "TRAN"
                                            SimulationMode.AC -> "AC"
                                        }
                                        Text(
                                            text = short,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            color = if (sel) palette.canvasBg else palette.textSecondary,
                                            modifier = Modifier
                                                .background(
                                                    if (sel) palette.cyan else androidx.compose.ui.graphics.Color.Transparent,
                                                    RoundedCornerShape(4.dp)
                                                )
                                                .clickable { vm.setSimMode(mode) }
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // Run / Pause / Stop
                                FilledIconButton(
                                    onClick = {
                                        if (state.isRunning && !state.isPaused) vm.togglePause()
                                        else vm.runSimulation()
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (state.isRunning && !state.isPaused) palette.amber else palette.emerald,
                                        contentColor = palette.canvasBg
                                    ),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isRunning && !state.isPaused) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Run/Pause",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                if (state.isRunning) {
                                    IconButton(onClick = { vm.stopSimulation() }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = palette.rose, modifier = Modifier.size(18.dp))
                                    }
                                }

                                Box {
                                    IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Save Project") },
                                            leadingIcon = { Icon(Icons.Default.Save, null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                vm.saveCurrentProject()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Step Simulation") },
                                            leadingIcon = { Icon(Icons.Default.SkipNext, null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                vm.stepSimulation()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Reset Simulation") },
                                            leadingIcon = { Icon(Icons.Default.RestartAlt, null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                vm.resetSimulation()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Sim Settings & Overlays") },
                                            leadingIcon = { Icon(Icons.Default.Settings, null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showConfigDialog = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("SPICE Netlist Import/Export") },
                                            leadingIcon = { Icon(Icons.Default.Code, null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showSpiceDialog = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share CSV Report") },
                                            leadingIcon = { Icon(Icons.Default.Share, null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                shareText("ELECTRO LAB CSV: ${state.doc.name}", vm.buildCsvReport())
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (state.isDark) "Switch to Light Theme" else "Switch to Dark Theme") },
                                            leadingIcon = { Icon(if (state.isDark) Icons.Default.LightMode else Icons.Default.DarkMode, null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                vm.toggleTheme()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Clear Workspace", color = palette.rose) },
                                            leadingIcon = { Icon(Icons.Default.DeleteSweep, null, tint = palette.rose) },
                                            onClick = {
                                                showOverflowMenu = false
                                                vm.clearWorkspace()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // 2. SCROLLABLE EDITING TOOLBAR
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ToolPill("Parts", Icons.Default.Memory, false) { activeSheet = ActiveSheet.LIBRARY }
                            ToolPill("Select", Icons.Default.NearMe, state.tool == EditorTool.SELECT) { vm.setTool(EditorTool.SELECT) }
                            ToolPill("Wire", Icons.Default.Timeline, state.tool == EditorTool.WIRE) { vm.setTool(EditorTool.WIRE) }
                            ToolPill("Pan", Icons.Default.PanTool, state.tool == EditorTool.PAN) { vm.setTool(EditorTool.PAN) }
                            ToolPill("R", Icons.Default.LinearScale, state.tool == EditorTool.RESISTOR) { vm.setTool(EditorTool.RESISTOR, ComponentType.RESISTOR) }
                            ToolPill("Batt", Icons.Default.BatteryChargingFull, state.tool == EditorTool.BATTERY) { vm.setTool(EditorTool.BATTERY, ComponentType.DC_BATTERY) }
                            ToolPill("GND", Icons.Default.ArrowDownward, state.tool == EditorTool.GROUND) { vm.setTool(EditorTool.GROUND, ComponentType.GROUND) }
                            ToolPill("Probe", Icons.Default.Speed, state.tool == EditorTool.MEASURE) { vm.setTool(EditorTool.MEASURE) }
                            ToolPill("Rotate", Icons.Default.RotateRight, state.tool == EditorTool.ROTATE) { vm.setTool(EditorTool.ROTATE) }
                            ToolPill("Text", Icons.Default.Title, state.tool == EditorTool.TEXT) { vm.setTool(EditorTool.TEXT) }
                            ToolPill("Erase", Icons.Default.DeleteOutline, state.tool == EditorTool.DELETE) { vm.setTool(EditorTool.DELETE) }
                            ToolPill("Undo", Icons.AutoMirrored.Filled.Undo, false, enabled = state.canUndo) { vm.undo() }
                            ToolPill("Redo", Icons.AutoMirrored.Filled.Redo, false, enabled = state.canRedo) { vm.redo() }
                            if (state.hasClipboard) {
                                ToolPill("Paste", Icons.Default.ContentPaste, false) { vm.pasteClipboard() }
                            }
                            ToolPill("Align", Icons.Default.GridOn, false) { vm.autoAlignComponents() }
                            ToolPill(if (state.gridSnap) "Snap:On" else "Snap:Off", Icons.Default.Grid4x4, state.gridSnap) { vm.toggleGridSnap() }
                        }
                    }
                }

                // 3. CENTRAL INTERACTIVE CIRCUIT CANVAS
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    CircuitCanvasView(
                        state = state,
                        onSelectSingle = { vm.selectSingle(it) },
                        onAddComponent = { type, wx, wy -> vm.addComponentAt(type, wx, wy) },
                        onBeginDrag = { vm.beginDragHistorySnapshot() },
                        onDragComponent = { id, wx, wy -> vm.moveComponentLive(id, wx, wy) },
                        onFinishDrag = { snap -> vm.finishDragCommit(snap) },
                        onRotateComponent = { vm.rotateComponent(it) },
                        onDeleteComponent = { vm.deleteComponent(it) },
                        onDeleteWire = { vm.deleteWire(it) },
                        onDeleteLabel = { vm.deleteLabel(it) },
                        onSetPendingWire = { vm.setPendingWireFrom(it) },
                        onAddWire = { a, b -> vm.addWire(a, b) },
                        onSplitWire = { wId, wx, wy, from -> vm.splitWireWithJunction(wId, wx, wy, from) },
                        onRequestTextLabel = { wx, wy -> pendingTextWorldPos = PointF2(wx, wy) },
                        onToggleSwitch = { vm.toggleInteractiveComponent(it) },
                        onMeasureNodeTap = { vm.handleMeasureTap(it) },
                        onClearMeasure = { vm.clearMeasureProbe() },
                        onViewportChange = { z, px, py -> vm.setViewport(z, px, py) },
                        onFitToScreen = { w, h ->
                            canvasWidthPx = w
                            canvasHeightPx = h
                            vm.fitToScreen(w, h)
                        },
                        onOpenProperties = { activeSheet = ActiveSheet.PROPERTIES },
                        onFlipSelected = { vm.flipSelected(true) },
                        onCopySelected = { vm.copySelected() },
                        onDeleteSelected = { vm.deleteSelected() },
                        onRotateSelected = { vm.rotateSelected() }
                    )
                }

                // 4. BOTTOM STATUS & PANEL LAUNCHER BAR
                Surface(
                    color = palette.surfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                        // Quick numeric summary strip
                        val ov = state.simResult?.overview
                        if (ov != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Vs: ${UnitFormatter.formatVoltage(ov.totalSourceVoltage)}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.cyan
                                )
                                Text(
                                    "Is: ${UnitFormatter.formatCurrent(ov.totalSourceCurrent)}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.amber
                                )
                                Text(
                                    "P: ${UnitFormatter.formatPower(ov.totalPowerDissipated)}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.emerald
                                )
                                Text(
                                    "${ov.componentCount}P · ${ov.nodeCount}N",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.textSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BottomTabChip("Parts / Learn", Icons.Default.Widgets) { activeSheet = ActiveSheet.LIBRARY }
                            BottomTabChip("Properties", Icons.Default.Tune) { activeSheet = ActiveSheet.PROPERTIES }
                            BottomTabChip("Analysis", Icons.Default.Analytics) { activeSheet = ActiveSheet.ANALYSIS }
                            BottomTabChip("Waveforms", Icons.Default.ShowChart) { activeSheet = ActiveSheet.WAVEFORM }
                            val errCount = state.diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
                            val warnCount = state.diagnostics.size - errCount
                            val alertLabel = if (state.diagnostics.isEmpty()) "Checks ✓" else "Alerts (${state.diagnostics.size})"
                            BottomTabChip(
                                label = alertLabel,
                                icon = if (errCount > 0) Icons.Default.ErrorOutline else if (warnCount > 0) Icons.Default.WarningAmber else Icons.Default.CheckCircleOutline,
                                highlightColor = if (errCount > 0) palette.rose else if (warnCount > 0) palette.amber else null
                            ) { activeSheet = ActiveSheet.DIAGNOSTICS }
                            if (state.activeExample != null) {
                                BottomTabChip("Lesson #${state.activeExample!!.number}", Icons.Default.MenuBook, palette.cyan) {
                                    activeSheet = ActiveSheet.GUIDE
                                }
                            }
                        }
                    }
                }
            }
        }

        // MODAL BOTTOM SHEETS
        if (activeSheet != ActiveSheet.NONE) {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = ActiveSheet.NONE },
                containerColor = palette.surfaceElevated
            ) {
                when (activeSheet) {
                    ActiveSheet.LIBRARY -> {
                        LibraryBrowserSheet(
                            state = state,
                            onSelectPartToPlace = { type -> vm.setTool(EditorTool.COMPONENT, type) },
                            onQuickAddPart = { type ->
                                val cx = (canvasWidthPx / 2f - state.panX) / state.zoom
                                val cy = (canvasHeightPx / 2f - state.panY) / state.zoom
                                vm.addComponentAt(type, cx, cy)
                            },
                            onLoadExample = { ex ->
                                vm.loadExample(ex)
                                vm.fitToScreen(canvasWidthPx, canvasHeightPx)
                            },
                            onSaveProject = { name -> vm.saveCurrentProject(name) },
                            onOpenProject = { proj ->
                                vm.openProject(proj)
                                vm.fitToScreen(canvasWidthPx, canvasHeightPx)
                            },
                            onDuplicateProject = { proj -> vm.duplicateProject(proj) },
                            onDeleteProject = { id -> vm.deleteProject(id) },
                            onNewBlank = { vm.clearWorkspace() },
                            onClose = { activeSheet = ActiveSheet.NONE }
                        )
                    }

                    ActiveSheet.PROPERTIES -> {
                        val comp = state.selectedIds.singleOrNull()?.let { id ->
                            state.doc.components.firstOrNull { it.id == id }
                        }
                        if (comp == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Tap any component on the canvas first to edit its properties and inspect live telemetry.", color = palette.textSecondary, fontSize = 13.sp)
                            }
                        } else {
                            PropertiesSheet(
                                comp = comp,
                                result = state.simResult?.componentResults?.get(comp.id),
                                onUpdateRef = { vm.updateComponentRefName(comp.id, it) },
                                onUpdateProperty = { k, v, u -> vm.updateComponentProperty(comp.id, k, v, u) },
                                onRotate = { vm.rotateComponent(comp.id) },
                                onFlip = { vm.flipSelected(true) },
                                onDelete = {
                                    vm.deleteComponent(comp.id)
                                    activeSheet = ActiveSheet.NONE
                                }
                            )
                        }
                    }

                    ActiveSheet.ANALYSIS -> {
                        AnalysisSheet(
                            state = state,
                            onHighlightComponent = { id ->
                                vm.highlightComponent(id)
                                activeSheet = ActiveSheet.NONE
                            },
                            onHighlightNode = { nId -> vm.highlightNode(nId) },
                            onShareCsv = { shareText("ELECTRO LAB CSV: ${state.doc.name}", vm.buildCsvReport()) }
                        )
                    }

                    ActiveSheet.WAVEFORM -> {
                        WaveformViewer(
                            simResult = state.simResult,
                            components = state.doc.components,
                            onShareCsv = { shareText("ELECTRO LAB CSV: ${state.doc.name}", vm.buildCsvReport()) },
                            modifier = Modifier.padding(bottom = 18.dp)
                        )
                    }

                    ActiveSheet.DIAGNOSTICS -> {
                        DiagnosticsSheet(
                            state = state,
                            onLocateComponent = { id -> vm.highlightComponent(id) },
                            onAutoAddGround = { vm.autoAddGround() },
                            onClose = { activeSheet = ActiveSheet.NONE }
                        )
                    }

                    ActiveSheet.GUIDE -> {
                        state.activeExample?.let { ex ->
                            LearningGuideSheet(example = ex)
                        }
                    }

                    ActiveSheet.NONE -> {}
                }
            }
        }

        // DIALOGS
        if (showSpiceDialog) {
            SpiceModalDialog(
                initialNetlist = vm.exportSpice(),
                onImportSpice = {
                    vm.importSpice(it)
                    vm.fitToScreen(canvasWidthPx, canvasHeightPx)
                },
                onCopySpice = { net ->
                    copyToClipboard("SPICE Netlist", net)
                    shareText("SPICE Netlist: ${state.doc.name}", net)
                },
                onDismiss = { showSpiceDialog = false }
            )
        }

        if (showConfigDialog) {
            SimConfigDialog(
                config = state.simConfig,
                overlays = state.overlays,
                onUpdateConfig = { vm.updateSimConfig(it) },
                onUpdateOverlays = { vm.updateOverlays(it) },
                onDismiss = { showConfigDialog = false }
            )
        }

        if (showRenameDialog) {
            var draftName by remember(state.doc.name) { mutableStateOf(state.doc.name) }
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                title = { Text("Rename Circuit") },
                text = {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        singleLine = true,
                        label = { Text("Circuit Name") }
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        vm.renameDocument(draftName)
                        showRenameDialog = false
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
                }
            )
        }

        pendingTextWorldPos?.let { pos ->
            var labelDraft by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { pendingTextWorldPos = null },
                title = { Text("Add Schematic Label") },
                text = {
                    OutlinedTextField(
                        value = labelDraft,
                        onValueChange = { labelDraft = it },
                        singleLine = true,
                        label = { Text("Annotation Text") }
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        vm.addTextLabel(pos.x, pos.y, labelDraft)
                        pendingTextWorldPos = null
                    }) { Text("Place") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingTextWorldPos = null }) { Text("Cancel") }
                }
            )
        }
    }
}

@Composable
private fun ToolPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val palette = LocalElectroPalette.current
    val borderCol = if (selected) palette.cyan else palette.panelBorder
    val bgCol = if (selected) palette.cyan.copy(alpha = 0.16f) else palette.canvasBg
    val fgCol = when {
        !enabled -> palette.textMuted.copy(alpha = 0.4f)
        selected -> palette.cyan
        else -> palette.textPrimary
    }

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = bgCol,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderCol),
        modifier = Modifier.clickable(enabled = enabled) { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = fgCol, modifier = Modifier.size(14.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fgCol)
        }
    }
}

@Composable
private fun BottomTabChip(
    label: String,
    icon: ImageVector,
    highlightColor: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalElectroPalette.current
    val fg = highlightColor ?: palette.textPrimary
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.canvasBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, highlightColor ?: palette.panelBorder),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(15.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg)
        }
    }
}

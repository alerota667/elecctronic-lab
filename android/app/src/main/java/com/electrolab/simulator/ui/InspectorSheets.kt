package com.electrolab.simulator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.electrolab.simulator.data.ComponentCatalog
import com.electrolab.simulator.data.LearningExamples
import com.electrolab.simulator.model.*
import com.electrolab.simulator.ui.theme.LocalElectroPalette
import com.electrolab.simulator.util.UnitFormatter
import com.electrolab.simulator.viewmodel.ElectroLabUiState
import java.util.Locale
import kotlin.math.abs

// ======================== 1. PARTS / LEARN / PROJECTS BROWSER ========================

@Composable
fun LibraryBrowserSheet(
    state: ElectroLabUiState,
    onSelectPartToPlace: (ComponentType) -> Unit,
    onQuickAddPart: (ComponentType) -> Unit,
    onLoadExample: (LearningExample) -> Unit,
    onSaveProject: (String?) -> Unit,
    onOpenProject: (CircuitDocument) -> Unit,
    onDuplicateProject: (CircuitDocument) -> Unit,
    onDeleteProject: (String) -> Unit,
    onNewBlank: () -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalElectroPalette.current
    var tab by remember { mutableIntStateOf(0) } // 0=Parts, 1=Learn(14), 2=Projects
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ComponentCategory.POWER) }
    var saveNameInput by remember(state.doc.name) { mutableStateOf(state.doc.name) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 380.dp, max = 560.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        TabRow(selectedTabIndex = tab, containerColor = palette.surfaceElevated) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Parts (46+)", fontSize = 12.sp) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Learn (14)", fontSize = 12.sp) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Projects", fontSize = 12.sp) })
        }

        Spacer(Modifier.height(10.dp))

        when (tab) {
            0 -> {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search components (resistor, MOSFET, 555...)", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                if (search.isBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (cat in ComponentCatalog.libraryCategories) {
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                val list = remember(search, selectedCategory) {
                    if (search.isNotBlank()) {
                        ComponentCatalog.definitions.values.filter {
                            it.type != ComponentType.JUNCTION &&
                                (it.name.contains(search, true) || it.shortName.contains(search, true) || it.description.contains(search, true))
                        }
                    } else {
                        ComponentCatalog.getComponentsByCategory(selectedCategory)
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(list, key = { it.type.name }) { def ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.surfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectPartToPlace(def.type)
                                    onClose()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(def.refPrefix, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = palette.cyan, fontWeight = FontWeight.Bold)
                                        Text(def.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                    }
                                    Text(def.description, fontSize = 11.sp, color = palette.textSecondary, maxLines = 2)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onQuickAddPart(def.type)
                                        onClose()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Drop", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LearningExamples.examples, key = { it.id }) { ex ->
                        val active = state.activeExample?.id == ex.id
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) palette.cyan.copy(alpha = 0.12f) else palette.surfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (active) palette.cyan else palette.panelBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onLoadExample(ex)
                                    onClose()
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${ex.number} · ${ex.title}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = ex.difficulty,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = palette.amber
                                    )
                                }
                                Text(ex.summary, fontSize = 11.sp, color = palette.textSecondary)
                                Text(
                                    text = "${ex.category} · ${ex.recommendedMode.label}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.cyan
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = saveNameInput,
                        onValueChange = { saveNameInput = it },
                        label = { Text("Project Name", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onSaveProject(saveNameInput) }) {
                        Text("Save", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = {
                        onNewBlank()
                        onClose()
                    }) {
                        Text("New", fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (state.savedProjects.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("No saved projects yet. Tap Save above to store the current circuit locally.", color = palette.textSecondary, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.savedProjects, key = { it.id }) { proj ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surfaceElevated,
                                border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clickable {
                                            onOpenProject(proj)
                                            onClose()
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(proj.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = palette.textPrimary)
                                        Text(
                                            "${proj.components.size} parts · ${proj.wires.size} wires",
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = palette.textSecondary
                                        )
                                    }
                                    IconButton(onClick = { onDuplicateProject(proj) }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", tint = palette.cyan, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteProject(proj.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = palette.rose, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ======================== 2. COMPONENT PROPERTIES EDITOR ========================

@Composable
fun PropertiesSheet(
    comp: CircuitComponent,
    result: ComponentResult?,
    onUpdateRef: (String) -> Unit,
    onUpdateProperty: (String, Any, String?) -> Unit,
    onRotate: () -> Unit,
    onFlip: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalElectroPalette.current
    val def = ComponentCatalog.definitions[comp.type]
    var refInput by remember(comp.id, comp.refName) { mutableStateOf(comp.refName) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(def?.name ?: comp.type.wireName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Text(def?.description ?: "", fontSize = 11.sp, color = palette.textSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onRotate) { Icon(Icons.Default.RotateRight, contentDescription = "Rotate", tint = palette.cyan) }
                IconButton(onClick = onFlip) { Icon(Icons.Default.Flip, contentDescription = "Flip", tint = palette.cyan) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.rose) }
            }
        }

        OutlinedTextField(
            value = refInput,
            onValueChange = {
                refInput = it
                if (it.isNotBlank()) onUpdateRef(it)
            },
            label = { Text("Reference Designator") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Dynamic schema fields
        for (schema in def?.properties.orEmpty()) {
            when (schema.type) {
                PropertyFieldType.NUMBER -> {
                    val currentRaw = comp.properties[schema.key]?.toString() ?: schema.defaultValue.toString()
                    var textVal by remember(comp.id, schema.key, currentRaw) { mutableStateOf(currentRaw) }
                    val currentUnit = comp.units[schema.key] ?: schema.defaultUnit

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = textVal,
                            onValueChange = { txt ->
                                textVal = txt
                                txt.toDoubleOrNull()?.let { num ->
                                    onUpdateProperty(schema.key, num, currentUnit)
                                }
                            },
                            label = { Text(schema.label) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (schema.unitOptions != null) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (u in schema.unitOptions) {
                                    FilterChip(
                                        selected = currentUnit == u.label,
                                        onClick = {
                                            val num = textVal.toDoubleOrNull() ?: (schema.defaultValue as? Number)?.toDouble() ?: 1.0
                                            onUpdateProperty(schema.key, num, u.label)
                                        },
                                        label = { Text(u.label, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                                    )
                                }
                            }
                        }
                    }
                }

                PropertyFieldType.SLIDER -> {
                    val minV = (schema.min ?: 0.0).toFloat()
                    val maxV = (schema.max ?: 100.0).toFloat()
                    val curr = (comp.properties[schema.key] as? Number)?.toFloat() ?: (schema.defaultValue as? Number)?.toFloat() ?: minV
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(schema.label, fontSize = 12.sp, color = palette.textPrimary)
                            Text(String.format(Locale.US, "%.1f", curr), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = palette.cyan)
                        }
                        Slider(
                            value = curr.coerceIn(minV, maxV),
                            onValueChange = { onUpdateProperty(schema.key, it.toDouble(), null) },
                            valueRange = minV..maxV
                        )
                    }
                }

                PropertyFieldType.BOOLEAN -> {
                    val checked = comp.properties[schema.key] as? Boolean ?: (schema.defaultValue as? Boolean ?: false)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(schema.label, fontSize = 13.sp, color = palette.textPrimary)
                        Switch(
                            checked = checked,
                            onCheckedChange = { onUpdateProperty(schema.key, it, null) }
                        )
                    }
                }

                PropertyFieldType.SELECT -> {
                    val curr = comp.properties[schema.key]?.toString() ?: schema.defaultValue.toString()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(schema.label, fontSize = 12.sp, color = palette.textSecondary)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (opt in schema.options.orEmpty()) {
                                FilterChip(
                                    selected = curr == opt.value,
                                    onClick = { onUpdateProperty(schema.key, opt.value, null) },
                                    label = { Text(opt.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live electrical readout card
        if (result != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.canvasBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LIVE TELEMETRY", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = palette.emerald)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Voltage Drop", fontSize = 12.sp, color = palette.textSecondary)
                        Text(UnitFormatter.formatVoltage(result.voltage), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = palette.cyan)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Current", fontSize = 12.sp, color = palette.textSecondary)
                        Text(UnitFormatter.formatCurrent(result.current), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = palette.amber)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Power", fontSize = 12.sp, color = palette.textSecondary)
                        Text(UnitFormatter.formatPower(result.power), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = palette.emerald)
                    }
                    for ((pin, pv) in result.terminalVoltages) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pin $pin Voltage", fontSize = 11.sp, color = palette.textMuted)
                            Text(UnitFormatter.formatVoltage(pv), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = palette.textPrimary)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

// ======================== 3. ANALYSIS & TELEMETRY SHEET ========================

@Composable
fun AnalysisSheet(
    state: ElectroLabUiState,
    onHighlightComponent: (String) -> Unit,
    onHighlightNode: (String) -> Unit,
    onShareCsv: () -> Unit
) {
    val palette = LocalElectroPalette.current
    var tab by remember { mutableIntStateOf(0) }
    var diffA by remember { mutableStateOf<String?>(null) }
    var diffB by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 340.dp, max = 520.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        TabRow(selectedTabIndex = tab, containerColor = palette.surfaceElevated) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Overview", fontSize = 12.sp) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Components", fontSize = 12.sp) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Nodes", fontSize = 12.sp) })
        }

        val sim = state.simResult
        if (sim == null) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Run simulation to inspect circuit metrics, component telemetry, and node voltages.", color = palette.textSecondary, fontSize = 13.sp)
            }
            return
        }

        Spacer(Modifier.height(10.dp))

        when (tab) {
            0 -> {
                val ov = sim.overview
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatRow("Topology Hint", ov.topologyHint)
                    StatRow("Source Voltage", UnitFormatter.formatVoltage(ov.totalSourceVoltage))
                    StatRow("Total Source Current", UnitFormatter.formatCurrent(ov.totalSourceCurrent))
                    StatRow("Equivalent Resistance (Req)", ov.equivalentResistance?.let { UnitFormatter.formatResistance(it) } ?: "—")
                    StatRow("Series Resistance Estimate", ov.seriesResistance?.let { UnitFormatter.formatResistance(it) } ?: "—")
                    StatRow("Parallel Resistance Estimate", ov.parallelResistance?.let { UnitFormatter.formatResistance(it) } ?: "—")
                    StatRow("Power Supplied", UnitFormatter.formatPower(ov.totalPowerSupplied))
                    StatRow("Power Dissipated", UnitFormatter.formatPower(ov.totalPowerDissipated))
                    StatRow("Active Parts / Nodes / Wires", "${ov.componentCount} / ${ov.nodeCount} / ${ov.wireCount}")
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = onShareCsv, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Simulation CSV Report")
                    }
                }
            }

            1 -> {
                val list = sim.componentResults.values.sortedBy { it.refName }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(list, key = { it.componentId }) { cr ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.surfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onHighlightComponent(cr.componentId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("${cr.refName} · ${cr.displayValue}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = palette.textPrimary)
                                    Text("Tap to locate on canvas", fontSize = 10.sp, color = palette.textMuted)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        "V=${UnitFormatter.formatVoltage(cr.voltage)}  I=${UnitFormatter.formatCurrent(cr.current)}",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = palette.cyan
                                    )
                                    Text(
                                        "P=${UnitFormatter.formatPower(cr.power)}",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = palette.emerald
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val nodes = sim.nodeResults.values.sortedBy { it.nodeId }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (diffA != null || diffB != null) {
                        val va = diffA?.let { sim.nodeResults[it]?.voltage } ?: 0.0
                        val vb = diffB?.let { sim.nodeResults[it]?.voltage } ?: 0.0
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.cyan.copy(alpha = 0.12f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, palette.cyan),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ΔV(${diffA ?: "?"} - ${diffB ?: "?"})", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = palette.cyan)
                                Text(
                                    if (diffA != null && diffB != null) UnitFormatter.formatVoltage(va - vb) else "Pick 2 nodes",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.amber
                                )
                            }
                        }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(nodes, key = { it.nodeId }) { nr ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surfaceElevated,
                                border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onHighlightNode(nr.nodeId)
                                        when {
                                            diffA == null -> diffA = nr.nodeId
                                            diffB == null -> diffB = nr.nodeId
                                            else -> {
                                                diffA = nr.nodeId; diffB = null
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            if (nr.nodeId == "0") "Node 0 (GND)" else "Node ${nr.nodeId}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (nr.nodeId == "0") palette.emerald else palette.textPrimary
                                        )
                                        Text(nr.connectedRefs.joinToString(", "), fontSize = 11.sp, color = palette.textSecondary)
                                    }
                                    Text(
                                        UnitFormatter.formatVoltage(nr.voltage),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = palette.cyan
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    val palette = LocalElectroPalette.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.surfaceElevated,
        border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, color = palette.textSecondary)
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = palette.textPrimary)
        }
    }
}

// ======================== 4. DIAGNOSTICS & LOGS SHEET ========================

@Composable
fun DiagnosticsSheet(
    state: ElectroLabUiState,
    onLocateComponent: (String) -> Unit,
    onAutoAddGround: () -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalElectroPalette.current
    var tab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 320.dp, max = 500.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        TabRow(selectedTabIndex = tab, containerColor = palette.surfaceElevated) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Diagnostics (${state.diagnostics.size})", fontSize = 12.sp) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Logs (${state.logs.size})", fontSize = 12.sp) })
        }
        Spacer(Modifier.height(10.dp))

        if (tab == 0) {
            if (state.diagnostics.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("No circuit errors or warnings detected. Topology is valid!", color = palette.emerald, fontWeight = FontWeight.SemiBold)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.diagnostics, key = { it.id }) { issue ->
                        val col = when (issue.severity) {
                            DiagnosticSeverity.ERROR -> palette.rose
                            DiagnosticSeverity.WARNING -> palette.amber
                            DiagnosticSeverity.INFO -> palette.cyan
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = col.copy(alpha = 0.08f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, col.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${issue.severity.name}: ${issue.title}", fontWeight = FontWeight.Bold, color = col, fontSize = 13.sp)
                                Text("What: ${issue.whatIsWrong}", fontSize = 11.sp, color = palette.textPrimary)
                                Text("Where: ${issue.whereItIs}", fontSize = 11.sp, color = palette.textSecondary)
                                Text("Fix: ${issue.howToFix}", fontSize = 11.sp, color = palette.emerald)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (issue.componentIds.isNotEmpty()) {
                                        OutlinedButton(onClick = {
                                            onLocateComponent(issue.componentIds.first())
                                            onClose()
                                        }) {
                                            Text("Locate", fontSize = 11.sp)
                                        }
                                    }
                                    if (issue.quickFixAddGround) {
                                        Button(onClick = {
                                            onAutoAddGround()
                                            onClose()
                                        }) {
                                            Text("Auto-Add GND", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(state.logs, key = { it.id }) { log ->
                    val col = when (log.level) {
                        "error" -> palette.rose
                        "warn" -> palette.amber
                        "success" -> palette.emerald
                        else -> palette.textSecondary
                    }
                    Text(
                        text = "[${log.time}] ${log.message}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = col,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

// ======================== 5. LEARNING GUIDE SHEET ========================

@Composable
fun LearningGuideSheet(example: LearningExample) {
    val palette = LocalElectroPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("EXAMPLE #${example.number} · ${example.category.uppercase(Locale.US)}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = palette.cyan, fontWeight = FontWeight.Bold)
        Text(example.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Text(example.summary, fontSize = 13.sp, color = palette.textSecondary)

        Text("How It Works", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.amber)
        example.howItWorks.forEachIndexed { i, step ->
            Text("${i + 1}. $step", fontSize = 12.sp, color = palette.textPrimary)
        }

        Text("Current Flow", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.emerald)
        Text(example.currentFlow, fontSize = 12.sp, color = palette.textPrimary)

        Text("Key Formulas", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.cyan)
        for (kf in example.keyFormulas) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.surfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.panelBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("${kf.name}: ${kf.formula}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = palette.cyan)
                    Text(kf.note, fontSize = 11.sp, color = palette.textSecondary)
                }
            }
        }

        Text("Expected Observations", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.violet)
        example.expectedObservations.forEach { obs ->
            Text("• $obs", fontSize = 12.sp, color = palette.textPrimary)
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ======================== 6. SPICE & SETTINGS DIALOGS ========================

@Composable
fun SpiceModalDialog(
    initialNetlist: String,
    onImportSpice: (String) -> Unit,
    onCopySpice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var importText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SPICE Netlist (.cir)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Export") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Import") })
                }
                if (tab == 0) {
                    OutlinedTextField(
                        value = initialNetlist,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    )
                } else {
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        placeholder = { Text("Paste SPICE lines, e.g.:\nV1 N1 0 DC 12\nR1 N1 N2 100\nR2 N2 0 200", fontSize = 11.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    )
                }
            }
        },
        confirmButton = {
            if (tab == 0) {
                Button(onClick = { onCopySpice(initialNetlist) }) { Text("Copy / Share") }
            } else {
                Button(onClick = {
                    onImportSpice(importText)
                    onDismiss()
                }) { Text("Import Circuit") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun SimConfigDialog(
    config: SimulationConfig,
    overlays: OverlayVisibility,
    onUpdateConfig: (SimulationConfig) -> Unit,
    onUpdateOverlays: ((OverlayVisibility) -> OverlayVisibility) -> Unit,
    onDismiss: () -> Unit
) {
    var durationMs by remember(config) { mutableStateOf((config.transientDuration * 1000.0).toString()) }
    var stepUs by remember(config) { mutableStateOf((config.transientStep * 1e6).toString()) }
    var acStart by remember(config) { mutableStateOf(config.acStartFreq.toString()) }
    var acStop by remember(config) { mutableStateOf(config.acStopFreq.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simulation & Overlays") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = durationMs,
                    onValueChange = { durationMs = it },
                    label = { Text("Transient Duration (ms)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = stepUs,
                    onValueChange = { stepUs = it },
                    label = { Text("Transient Time Step (µs)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = acStart,
                    onValueChange = { acStart = it },
                    label = { Text("AC Start Frequency (Hz)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = acStop,
                    onValueChange = { acStop = it },
                    label = { Text("AC Stop Frequency (Hz)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("Canvas Overlays", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                OverlayToggleRow("Node Voltage Tags", overlays.nodeVoltages) { v -> onUpdateOverlays { it.copy(nodeVoltages = v) } }
                OverlayToggleRow("Branch Currents", overlays.branchCurrents) { v -> onUpdateOverlays { it.copy(branchCurrents = v) } }
                OverlayToggleRow("Power Dissipation", overlays.powerValues) { v -> onUpdateOverlays { it.copy(powerValues = v) } }
                OverlayToggleRow("Animated Current Flow", overlays.currentAnimation) { v -> onUpdateOverlays { it.copy(currentAnimation = v) } }
            }
        },
        confirmButton = {
            Button(onClick = {
                val d = (durationMs.toDoubleOrNull() ?: 50.0) / 1000.0
                val dt = (stepUs.toDoubleOrNull() ?: 200.0) / 1e6
                val f1 = acStart.toDoubleOrNull() ?: 1.0
                val f2 = acStop.toDoubleOrNull() ?: 100000.0
                onUpdateConfig(
                    config.copy(
                        transientDuration = d.coerceIn(1e-4, 5.0),
                        transientStep = dt.coerceIn(1e-6, 0.1),
                        acStartFreq = f1.coerceAtLeast(0.1),
                        acStopFreq = f2.coerceAtLeast(f1 * 2.0)
                    )
                )
                onDismiss()
            }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun OverlayToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

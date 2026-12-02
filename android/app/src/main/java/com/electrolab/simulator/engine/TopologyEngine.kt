package com.electrolab.simulator.engine

import com.electrolab.simulator.data.ComponentCatalog
import com.electrolab.simulator.model.*
import com.electrolab.simulator.util.Geometry
import com.electrolab.simulator.util.UnitFormatter
import kotlin.math.roundToInt

data class DisconnectedTerminal(
    val component: CircuitComponent,
    val terminalId: String,
    val label: String
)

data class TopologyGraph(
    val nodes: List<ElectricalNode>,
    val terminalToNode: Map<String, String>,
    val wireToNode: Map<String, String>,
    val hasGround: Boolean,
    val disconnectedTerminals: List<DisconnectedTerminal>
)

object TopologyEngine {

    fun terminalKey(componentId: String, terminalId: String): String = "$componentId:$terminalId"

    fun buildTopology(
        components: List<CircuitComponent>,
        wires: List<Wire>
    ): TopologyGraph {
        val parent = mutableMapOf<String, String>()
        val allKeys = mutableListOf<String>()
        val keyToEndpoint = mutableMapOf<String, WireEndpoint>()
        val coordBuckets = mutableMapOf<String, MutableList<String>>()

        for (comp in components) {
            val terms = Geometry.getAllTerminalsWorld(comp)
            for (wt in terms) {
                val k = terminalKey(comp.id, wt.terminal.id)
                parent[k] = k
                allKeys.add(k)
                keyToEndpoint[k] = WireEndpoint(comp.id, wt.terminal.id)

                val coordKey = "${wt.worldX.roundToInt()}_${wt.worldY.roundToInt()}"
                coordBuckets.getOrPut(coordKey) { mutableListOf() }.add(k)
            }
        }

        fun find(x: String): String {
            val p = parent[x] ?: return x
            if (p != x) {
                parent[x] = find(p)
            }
            return parent[x]!!
        }

        fun union(a: String, b: String) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb && parent.containsKey(ra) && parent.containsKey(rb)) {
                parent[rb] = ra
            }
        }

        for (bucket in coordBuckets.values) {
            if (bucket.size > 1) {
                for (i in 1 until bucket.size) {
                    union(bucket[0], bucket[i])
                }
            }
        }

        for (w in wires) {
            val k1 = terminalKey(w.from.componentId, w.from.terminalId)
            val k2 = terminalKey(w.to.componentId, w.to.terminalId)
            if (parent.containsKey(k1) && parent.containsKey(k2)) {
                union(k1, k2)
            }
        }

        val groups = mutableMapOf<String, MutableList<String>>()
        for (k in allKeys) {
            val r = find(k)
            groups.getOrPut(r) { mutableListOf() }.add(k)
        }

        val groundCompIds = components
            .filter { it.type == ComponentType.GROUND }
            .map { it.id }
            .toSet()

        val groundRoots = mutableSetOf<String>()
        for ((root, keys) in groups) {
            for (k in keys) {
                val ep = keyToEndpoint[k]
                if (ep != null && ep.componentId in groundCompIds) {
                    groundRoots.add(root)
                }
            }
        }

        val nodes = mutableListOf<ElectricalNode>()
        val terminalToNode = mutableMapOf<String, String>()
        val groundTerminals = mutableListOf<WireEndpoint>()

        var nodeCounter = 1
        for (root in groups.keys.sorted()) {
            val keys = groups[root] ?: continue
            if (root in groundRoots) {
                for (k in keys) {
                    terminalToNode[k] = "0"
                    keyToEndpoint[k]?.let { groundTerminals.add(it) }
                }
            } else {
                val nodeId = "N${nodeCounter++}"
                val eps = keys.mapNotNull { keyToEndpoint[it] }
                for (k in keys) {
                    terminalToNode[k] = nodeId
                }
                nodes.add(ElectricalNode(nodeId, false, eps))
            }
        }

        if (groundTerminals.isNotEmpty()) {
            nodes.add(0, ElectricalNode("0", true, groundTerminals))
        }

        val wireToNode = mutableMapOf<String, String>()
        for (w in wires) {
            val k = terminalKey(w.from.componentId, w.from.terminalId)
            terminalToNode[k]?.let { wireToNode[w.id] = it }
        }

        val nodeCounts = mutableMapOf<String, Int>()
        for (nId in terminalToNode.values) {
            nodeCounts[nId] = (nodeCounts[nId] ?: 0) + 1
        }

        val disconnected = mutableListOf<DisconnectedTerminal>()
        for (comp in components) {
            if (comp.type == ComponentType.GROUND || comp.type == ComponentType.JUNCTION) continue
            val def = ComponentCatalog.definitions[comp.type] ?: continue
            for (t in def.terminals) {
                val k = terminalKey(comp.id, t.id)
                val nId = terminalToNode[k]
                if (nId != "0" && (nodeCounts[nId] ?: 0) <= 1) {
                    disconnected.add(DisconnectedTerminal(comp, t.id, t.label))
                }
            }
        }

        return TopologyGraph(
            nodes = nodes,
            terminalToNode = terminalToNode,
            wireToNode = wireToNode,
            hasGround = groundTerminals.isNotEmpty(),
            disconnectedTerminals = disconnected
        )
    }

    fun validateCircuit(
        components: List<CircuitComponent>,
        wires: List<Wire>,
        topology: TopologyGraph
    ): List<DiagnosticIssue> {
        val issues = mutableListOf<DiagnosticIssue>()
        val activeComps = components.filter { it.type != ComponentType.JUNCTION }

        if (activeComps.isEmpty()) {
            issues.add(
                DiagnosticIssue(
                    id = "empty_circuit",
                    severity = DiagnosticSeverity.ERROR,
                    title = "Empty Workspace",
                    whatIsWrong = "There are no components placed in the circuit.",
                    whereItIs = "Main Circuit Canvas",
                    howToFix = "Add components from the Parts library or load an example from Learning Lab."
                )
            )
            return issues
        }

        if (!topology.hasGround) {
            issues.add(
                DiagnosticIssue(
                    id = "missing_ground",
                    severity = DiagnosticSeverity.ERROR,
                    title = "Missing Ground (0 V Reference)",
                    whatIsWrong = "Circuit nodal analysis requires a Ground (GND) reference node to define 0 V.",
                    whereItIs = "Global Circuit Topology",
                    howToFix = "Place a Ground (GND) symbol and wire it to the negative rail, or tap Auto-Add GND.",
                    quickFixAddGround = true
                )
            )
        }

        // Check numeric properties
        for (comp in activeComps) {
            val def = ComponentCatalog.definitions[comp.type] ?: continue
            for (prop in def.properties) {
                if (prop.type == PropertyFieldType.NUMBER || prop.type == PropertyFieldType.SLIDER) {
                    val raw = comp.properties[prop.key] ?: prop.defaultValue
                    val num = when (raw) {
                        is Number -> raw.toDouble()
                        is String -> raw.toDoubleOrNull() ?: Double.NaN
                        else -> Double.NaN
                    }
                    if (!num.isFinite()) {
                        issues.add(
                            DiagnosticIssue(
                                id = "invalid_num_${comp.id}_${prop.key}",
                                severity = DiagnosticSeverity.ERROR,
                                title = "Invalid Parameter on ${comp.refName}",
                                whatIsWrong = "${prop.label} on ${comp.refName} is not a valid finite number.",
                                whereItIs = "${comp.refName} (${def.name})",
                                howToFix = "Select ${comp.refName} and enter a valid numerical ${prop.label.lowercase()}.",
                                componentIds = listOf(comp.id)
                            )
                        )
                    } else if (
                        prop.key in setOf("resistance", "capacitance", "inductance", "frequency") &&
                        num <= 0.0
                    ) {
                        issues.add(
                            DiagnosticIssue(
                                id = "nonpos_${comp.id}_${prop.key}",
                                severity = DiagnosticSeverity.ERROR,
                                title = "Non-Positive ${prop.label} on ${comp.refName}",
                                whatIsWrong = "${prop.label} must be strictly greater than zero (current: $num).",
                                whereItIs = "${comp.refName} (${def.name})",
                                howToFix = "Set ${prop.label} on ${comp.refName} to a positive value.",
                                componentIds = listOf(comp.id)
                            )
                        )
                    }
                }
            }
        }

        // Same-node short circuit check on sources
        for (comp in activeComps) {
            val def = ComponentCatalog.definitions[comp.type] ?: continue
            if (comp.type in setOf(
                    ComponentType.DC_BATTERY,
                    ComponentType.DC_VOLTAGE_SOURCE,
                    ComponentType.AC_VOLTAGE_SOURCE,
                    ComponentType.ADJUSTABLE_PSU,
                    ComponentType.FUNCTION_GENERATOR
                )
            ) {
                val nPos = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)]
                val nNeg = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)]
                val rIntProp = def.properties.firstOrNull { it.key == "internalResistance" }
                val rInt = UnitFormatter.getSIValue(
                    comp.properties["internalResistance"] ?: 0.0,
                    comp.units["internalResistance"],
                    rIntProp?.unitOptions,
                    0.0
                )
                if (nPos != null && nNeg != null && nPos == nNeg) {
                    issues.add(
                        DiagnosticIssue(
                            id = "short_source_${comp.id}",
                            severity = if (rInt <= 1e-4) DiagnosticSeverity.ERROR else DiagnosticSeverity.WARNING,
                            title = "Short Circuit Across ${comp.refName}",
                            whatIsWrong = "Both terminals of ${comp.refName} connect to the same node ($nPos).",
                            whereItIs = "Node $nPos across ${comp.refName}",
                            howToFix = "Remove the shorting wire and insert a load resistor between the terminals of ${comp.refName}.",
                            componentIds = listOf(comp.id),
                            nodeIds = listOf(nPos)
                        )
                    )
                }
            }
        }

        // Zero-impedance short loop check
        data class ZeroEdge(val to: String, val via: String)
        val zeroAdj = mutableMapOf<String, MutableList<ZeroEdge>>()
        fun addZeroEdge(a: String?, b: String?, via: String) {
            if (a == null || b == null) return
            zeroAdj.getOrPut(a) { mutableListOf() }.add(ZeroEdge(b, via))
            zeroAdj.getOrPut(b) { mutableListOf() }.add(ZeroEdge(a, via))
        }

        for (comp in activeComps) {
            val isShortElem = comp.type == ComponentType.AMMETER ||
                (comp.type == ComponentType.DIGITAL_MULTIMETER && comp.properties["measureMode"] == "current") ||
                (comp.type in setOf(ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON) &&
                    (comp.properties["closed"] as? Boolean == true)) ||
                (comp.type == ComponentType.FUSE && (comp.properties["blown"] as? Boolean != true))

            if (isShortElem) {
                val def = ComponentCatalog.definitions[comp.type] ?: continue
                val n1 = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)]
                val n2 = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)]
                addZeroEdge(n1, n2, comp.refName)
            }
            if (comp.type == ComponentType.SPDT_SWITCH) {
                val nCom = topology.terminalToNode[terminalKey(comp.id, "com")]
                val target = if (comp.properties["position"] == "B") "nc" else "no"
                val nT = topology.terminalToNode[terminalKey(comp.id, target)]
                addZeroEdge(nCom, nT, comp.refName)
            }
        }

        for (comp in activeComps) {
            if (comp.type in setOf(
                    ComponentType.DC_BATTERY,
                    ComponentType.DC_VOLTAGE_SOURCE,
                    ComponentType.AC_VOLTAGE_SOURCE,
                    ComponentType.ADJUSTABLE_PSU,
                    ComponentType.FUNCTION_GENERATOR
                )
            ) {
                val def = ComponentCatalog.definitions[comp.type] ?: continue
                val rIntProp = def.properties.firstOrNull { it.key == "internalResistance" }
                val rInt = UnitFormatter.getSIValue(
                    comp.properties["internalResistance"] ?: 0.0,
                    comp.units["internalResistance"],
                    rIntProp?.unitOptions,
                    0.0
                )
                if (rInt > 0.01) continue
                val nPos = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)]
                val nNeg = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)]
                if (nPos != null && nNeg != null && nPos != nNeg) {
                    val visited = mutableSetOf(nPos)
                    val queue = ArrayDeque<Pair<String, List<String>>>()
                    queue.add(nPos to emptyList())
                    while (queue.isNotEmpty()) {
                        val (cur, path) = queue.removeFirst()
                        if (cur == nNeg) {
                            issues.add(
                                DiagnosticIssue(
                                    id = "zero_loop_${comp.id}",
                                    severity = DiagnosticSeverity.ERROR,
                                    title = "Zero-Impedance Short Circuit on ${comp.refName}",
                                    whatIsWrong = "Zero-resistance path across ideal source ${comp.refName} via ${path.joinToString(", ").ifEmpty { "wires" }}.",
                                    whereItIs = "Loop across ${comp.refName} ($nPos → $nNeg)",
                                    howToFix = "Add a load resistor in series or set a non-zero internal resistance on ${comp.refName}.",
                                    componentIds = listOf(comp.id),
                                    nodeIds = listOf(nPos, nNeg)
                                )
                            )
                            break
                        }
                        for (edge in zeroAdj[cur].orEmpty()) {
                            if (edge.to !in visited) {
                                visited.add(edge.to)
                                queue.add(edge.to to (path + edge.via))
                            }
                        }
                    }
                }
            }
        }

        // Unconnected terminals
        val disconnectedByComp = mutableMapOf<String, MutableList<String>>()
        for (item in topology.disconnectedTerminals) {
            if (item.component.type == ComponentType.OSCILLOSCOPE && item.terminalId == "ch2") continue
            if (item.component.type == ComponentType.RELAY && item.terminalId in setOf("nc", "no")) continue
            if (item.component.type == ComponentType.SPDT_SWITCH && item.terminalId in setOf("no", "nc")) continue
            disconnectedByComp.getOrPut(item.component.id) { mutableListOf() }.add(item.label)
        }

        for ((compId, pinLabels) in disconnectedByComp) {
            val comp = activeComps.firstOrNull { it.id == compId } ?: continue
            val def = ComponentCatalog.definitions[comp.type] ?: continue
            issues.add(
                DiagnosticIssue(
                    id = "floating_${comp.id}",
                    severity = DiagnosticSeverity.WARNING,
                    title = "Unconnected Terminal${if (pinLabels.size > 1) "s" else ""} on ${comp.refName}",
                    whatIsWrong = "Terminal ${pinLabels.joinToString(", ")} of ${comp.refName} is floating.",
                    whereItIs = "${comp.refName} (${def.name})",
                    howToFix = "Use the Wire tool to connect ${comp.refName}'s floating terminal(s) to the circuit.",
                    componentIds = listOf(comp.id)
                )
            )
        }

        // Power source check
        val hasSource = activeComps.any {
            it.type in setOf(
                ComponentType.DC_BATTERY,
                ComponentType.DC_VOLTAGE_SOURCE,
                ComponentType.AC_VOLTAGE_SOURCE,
                ComponentType.CURRENT_SOURCE,
                ComponentType.ADJUSTABLE_PSU,
                ComponentType.FUNCTION_GENERATOR,
                ComponentType.OHMMETER
            )
        }
        if (!hasSource && activeComps.isNotEmpty()) {
            issues.add(
                DiagnosticIssue(
                    id = "no_power_source",
                    severity = DiagnosticSeverity.WARNING,
                    title = "No Power Source Detected",
                    whatIsWrong = "The circuit contains no voltage source, battery, current source, or generator.",
                    whereItIs = "Global Circuit",
                    howToFix = "Add a DC Battery, Voltage Source, or Function Generator."
                )
            )
        }

        // Open circuit loop check
        val fullAdj = mutableMapOf<String, MutableList<String>>()
        fun addFullEdge(a: String, b: String) {
            if (a == b) return
            fullAdj.getOrPut(a) { mutableListOf() }.add(b)
            fullAdj.getOrPut(b) { mutableListOf() }.add(a)
        }

        for (comp in activeComps) {
            if (comp.type in setOf(
                    ComponentType.DC_BATTERY,
                    ComponentType.DC_VOLTAGE_SOURCE,
                    ComponentType.AC_VOLTAGE_SOURCE,
                    ComponentType.ADJUSTABLE_PSU,
                    ComponentType.FUNCTION_GENERATOR,
                    ComponentType.GROUND
                )
            ) continue
            if (comp.type in setOf(ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON) &&
                (comp.properties["closed"] as? Boolean != true)
            ) continue
            if (comp.type == ComponentType.FUSE && (comp.properties["blown"] as? Boolean == true)) continue

            val def = ComponentCatalog.definitions[comp.type] ?: continue
            val nodesList = def.terminals.mapNotNull { topology.terminalToNode[terminalKey(comp.id, it.id)] }
            for (i in nodesList.indices) {
                for (j in i + 1 until nodesList.size) {
                    addFullEdge(nodesList[i], nodesList[j])
                }
            }
        }

        for (comp in activeComps) {
            if (comp.type in setOf(
                    ComponentType.DC_BATTERY,
                    ComponentType.DC_VOLTAGE_SOURCE,
                    ComponentType.AC_VOLTAGE_SOURCE,
                    ComponentType.ADJUSTABLE_PSU,
                    ComponentType.FUNCTION_GENERATOR
                )
            ) {
                val def = ComponentCatalog.definitions[comp.type] ?: continue
                val nPos = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)]
                val nNeg = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)]
                if (nPos != null && nNeg != null && nPos != nNeg) {
                    val visited = mutableSetOf(nPos)
                    val q = ArrayDeque<String>()
                    q.add(nPos)
                    var reachesNeg = false
                    while (q.isNotEmpty()) {
                        val cur = q.removeFirst()
                        if (cur == nNeg) {
                            reachesNeg = true
                            break
                        }
                        for (nxt in fullAdj[cur].orEmpty()) {
                            if (nxt !in visited) {
                                visited.add(nxt)
                                q.add(nxt)
                            }
                        }
                    }
                    if (!reachesNeg) {
                        issues.add(
                            DiagnosticIssue(
                                id = "open_loop_${comp.id}",
                                severity = DiagnosticSeverity.WARNING,
                                title = "Open Circuit Loop on ${comp.refName}",
                                whatIsWrong = "No complete conductive return path exists from '+' to '-' of ${comp.refName}.",
                                whereItIs = "Source ${comp.refName}",
                                howToFix = "Ensure switches are closed and both terminals of ${comp.refName} form a closed loop.",
                                componentIds = listOf(comp.id)
                            )
                        )
                    }
                }
            }
        }

        return issues
    }
}

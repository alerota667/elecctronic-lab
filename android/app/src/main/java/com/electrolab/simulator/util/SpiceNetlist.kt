package com.electrolab.simulator.util

import com.electrolab.simulator.data.ComponentCatalog
import com.electrolab.simulator.engine.TopologyEngine
import com.electrolab.simulator.engine.TopologyEngine.terminalKey
import com.electrolab.simulator.model.*
import java.util.Locale
import java.util.UUID
import kotlin.math.round

object SpiceNetlist {

    private fun parseSpiceNumber(raw: String): Double {
        val s = raw.trim().uppercase(Locale.US)
        val regex = Regex("^([+-]?\\d*\\.?\\d+(?:E[+-]?\\d+)?)(MEG|G|K|M|U|N|P|F)?")
        val match = regex.find(s) ?: return 100.0
        val valNum = match.groupValues[1].toDoubleOrNull() ?: 100.0
        val mult = when (match.groupValues[2]) {
            "G" -> 1e9
            "MEG" -> 1e6
            "K" -> 1e3
            "M" -> 1e-3
            "U" -> 1e-6
            "N" -> 1e-9
            "P" -> 1e-12
            "F" -> 1e-15
            else -> 1.0
        }
        return valNum * mult
    }

    fun export(doc: CircuitDocument, config: SimulationConfig): String {
        val topology = TopologyEngine.buildTopology(doc.components, doc.wires)
        val lines = mutableListOf(
            "* ELECTRO LAB SPICE Netlist — ${doc.name}",
            ""
        )

        fun getNode(compId: String, termId: String): String =
            topology.terminalToNode[terminalKey(compId, termId)] ?: "NC"

        for (comp in doc.components) {
            if (comp.type == ComponentType.JUNCTION || comp.type == ComponentType.GROUND) continue
            val def = ComponentCatalog.definitions[comp.type] ?: continue

            when (comp.type) {
                ComponentType.DC_BATTERY, ComponentType.DC_VOLTAGE_SOURCE, ComponentType.ADJUSTABLE_PSU -> {
                    val v = UnitFormatter.getSIValue(comp.properties["voltage"] ?: 12.0, comp.units["voltage"], def.properties.firstOrNull()?.unitOptions, 12.0)
                    val signedV = if (comp.properties["polarity"] == "reversed") -v else v
                    lines.add("V_${comp.refName} ${getNode(comp.id, "pos")} ${getNode(comp.id, "neg")} DC $signedV")
                }
                ComponentType.AC_VOLTAGE_SOURCE, ComponentType.FUNCTION_GENERATOR -> {
                    val amp = UnitFormatter.getSIValue(comp.properties["amplitude"] ?: 10.0, comp.units["amplitude"], def.properties.getOrNull(0)?.unitOptions, 10.0)
                    val freq = UnitFormatter.getSIValue(comp.properties["frequency"] ?: 60.0, comp.units["frequency"], def.properties.getOrNull(1)?.unitOptions, 60.0)
                    val off = UnitFormatter.getSIValue(comp.properties["offset"] ?: 0.0, comp.units["offset"], def.properties.getOrNull(2)?.unitOptions, 0.0)
                    lines.add("V_${comp.refName} ${getNode(comp.id, "pos")} ${getNode(comp.id, "neg")} SIN($off $amp $freq) AC $amp")
                }
                ComponentType.CURRENT_SOURCE -> {
                    val iVal = UnitFormatter.getSIValue(comp.properties["current"] ?: 0.1, comp.units["current"], def.properties.firstOrNull()?.unitOptions, 0.1)
                    lines.add("I_${comp.refName} ${getNode(comp.id, "in")} ${getNode(comp.id, "out")} DC $iVal")
                }
                ComponentType.RESISTOR -> {
                    val r = UnitFormatter.getSIValue(comp.properties["resistance"] ?: 100.0, comp.units["resistance"], def.properties.firstOrNull()?.unitOptions, 100.0)
                    lines.add("${comp.refName} ${getNode(comp.id, "p1")} ${getNode(comp.id, "p2")} $r")
                }
                ComponentType.CAPACITOR, ComponentType.POLARIZED_CAPACITOR -> {
                    val c = UnitFormatter.getSIValue(comp.properties["capacitance"] ?: 1e-4, comp.units["capacitance"], def.properties.firstOrNull()?.unitOptions, 1e-4)
                    lines.add("${comp.refName} ${getNode(comp.id, def.terminals[0].id)} ${getNode(comp.id, def.terminals[1].id)} $c")
                }
                ComponentType.INDUCTOR -> {
                    val l = UnitFormatter.getSIValue(comp.properties["inductance"] ?: 1e-2, comp.units["inductance"], def.properties.firstOrNull()?.unitOptions, 1e-2)
                    lines.add("${comp.refName} ${getNode(comp.id, "p1")} ${getNode(comp.id, "p2")} $l")
                }
                ComponentType.DIODE, ComponentType.LED, ComponentType.SCHOTTKY_DIODE, ComponentType.ZENER_DIODE -> {
                    lines.add("${comp.refName} ${getNode(comp.id, "anode")} ${getNode(comp.id, "cathode")} D_${comp.type.name}")
                }
                ComponentType.NPN_TRANSISTOR, ComponentType.PNP_TRANSISTOR -> {
                    lines.add("${comp.refName} ${getNode(comp.id, "collector")} ${getNode(comp.id, "base")} ${getNode(comp.id, "emitter")} ${if (comp.type == ComponentType.NPN_TRANSISTOR) "Q2N2222" else "Q2N2907"}")
                }
                else -> {
                    val pins = def.terminals.joinToString(" ") { getNode(comp.id, it.id) }
                    lines.add("X_${comp.refName} $pins ${comp.type.name}")
                }
            }
        }

        lines.add("")
        when (config.mode) {
            SimulationMode.DC -> lines.add(".op")
            SimulationMode.TRANSIENT -> lines.add(".tran ${config.transientStep} ${config.transientDuration}")
            SimulationMode.AC -> lines.add(".ac dec ${config.acPointsPerDecade} ${config.acStartFreq} ${config.acStopFreq}")
        }
        lines.add(".end")
        return lines.joinToString("\n")
    }

    data class ImportResult(
        val components: List<CircuitComponent>,
        val wires: List<Wire>,
        val warnings: List<String>
    )

    fun import(text: String): ImportResult {
        val lines = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("*") && !it.startsWith(".") }

        val components = mutableListOf<CircuitComponent>()
        val wires = mutableListOf<Wire>()
        val warnings = mutableListOf<String>()
        val nodeEndpoints = mutableMapOf<String, MutableList<WireEndpoint>>()

        fun recordNode(nodeName: String, compId: String, termId: String) {
            val clean = if (nodeName.equals("GND", ignoreCase = true)) "0" else nodeName
            nodeEndpoints.getOrPut(clean) { mutableListOf() }.add(WireEndpoint(compId, termId))
        }

        var col = 0
        var row = 0
        fun nextPos(): Pair<Float, Float> {
            val x = 180f + col * 160f
            val y = 160f + row * 140f
            col++
            if (col >= 3) {
                col = 0
                row++
            }
            return x to y
        }

        for (line in lines) {
            val tokens = line.split(Regex("\\s+"))
            if (tokens.size < 3) continue
            val ref = tokens[0]
            val prefix = ref.first().uppercaseChar()
            val (px, py) = nextPos()

            when {
                prefix == 'R' && tokens.size >= 4 -> {
                    val c = Geometry.createComponentInstance(ComponentType.RESISTOR, px, py, components).copy(
                        refName = ref,
                        properties = Geometry.getDefaultProperties(ComponentType.RESISTOR).first + ("resistance" to parseSpiceNumber(tokens[3])),
                        units = mapOf("resistance" to "Ω")
                    )
                    components.add(c)
                    recordNode(tokens[1], c.id, "p1")
                    recordNode(tokens[2], c.id, "p2")
                }
                prefix == 'C' && tokens.size >= 4 -> {
                    val c = Geometry.createComponentInstance(ComponentType.CAPACITOR, px, py, components).copy(
                        refName = ref,
                        properties = Geometry.getDefaultProperties(ComponentType.CAPACITOR).first + ("capacitance" to parseSpiceNumber(tokens[3]) * 1e6),
                        units = mapOf("capacitance" to "µF")
                    )
                    components.add(c)
                    recordNode(tokens[1], c.id, "p1")
                    recordNode(tokens[2], c.id, "p2")
                }
                prefix == 'L' && tokens.size >= 4 -> {
                    val c = Geometry.createComponentInstance(ComponentType.INDUCTOR, px, py, components).copy(
                        refName = ref,
                        properties = Geometry.getDefaultProperties(ComponentType.INDUCTOR).first + ("inductance" to parseSpiceNumber(tokens[3]) * 1e3),
                        units = mapOf("inductance" to "mH")
                    )
                    components.add(c)
                    recordNode(tokens[1], c.id, "p1")
                    recordNode(tokens[2], c.id, "p2")
                }
                prefix == 'V' && tokens.size >= 4 -> {
                    val rest = tokens.drop(3).joinToString(" ").uppercase(Locale.US)
                    val sinMatch = Regex("SIN\\(\\s*([^ ]+)\\s+([^ ]+)\\s+([^ )]+)").find(rest)
                    if (sinMatch != null) {
                        val c = Geometry.createComponentInstance(ComponentType.AC_VOLTAGE_SOURCE, px, py, components).copy(
                            refName = ref,
                            properties = Geometry.getDefaultProperties(ComponentType.AC_VOLTAGE_SOURCE).first + mapOf(
                                "offset" to parseSpiceNumber(sinMatch.groupValues[1]),
                                "amplitude" to parseSpiceNumber(sinMatch.groupValues[2]),
                                "frequency" to parseSpiceNumber(sinMatch.groupValues[3])
                            )
                        )
                        components.add(c)
                        recordNode(tokens[1], c.id, "pos")
                        recordNode(tokens[2], c.id, "neg")
                    } else {
                        val valToken = if (tokens[3].equals("DC", true) && tokens.size >= 5) tokens[4] else tokens[3]
                        val c = Geometry.createComponentInstance(ComponentType.DC_VOLTAGE_SOURCE, px, py, components).copy(
                            refName = ref,
                            properties = Geometry.getDefaultProperties(ComponentType.DC_VOLTAGE_SOURCE).first + ("voltage" to parseSpiceNumber(valToken))
                        )
                        components.add(c)
                        recordNode(tokens[1], c.id, "pos")
                        recordNode(tokens[2], c.id, "neg")
                    }
                }
                prefix == 'D' && tokens.size >= 3 -> {
                    val c = Geometry.createComponentInstance(ComponentType.DIODE, px, py, components).copy(refName = ref)
                    components.add(c)
                    recordNode(tokens[1], c.id, "anode")
                    recordNode(tokens[2], c.id, "cathode")
                }
                else -> warnings.add("Ignored statement: $line")
            }
        }

        if (nodeEndpoints["0"]?.isNotEmpty() == true) {
            val gnd = Geometry.createComponentInstance(ComponentType.GROUND, 180f, 160f + (row + 1) * 140f, components)
            components.add(gnd)
            nodeEndpoints["0"]!!.add(WireEndpoint(gnd.id, "gnd"))
        }

        for ((_, eps) in nodeEndpoints) {
            for (i in 1 until eps.size) {
                wires.add(Wire("w_imp_${UUID.randomUUID().toString().take(6)}", eps[0], eps[i]))
            }
        }

        val snappedComps = components.map {
            it.copy(
                x = round(it.x / Geometry.GRID_SIZE) * Geometry.GRID_SIZE,
                y = round(it.y / Geometry.GRID_SIZE) * Geometry.GRID_SIZE
            )
        }
        return ImportResult(snappedComps, wires, warnings)
    }
}

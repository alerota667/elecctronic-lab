package com.electrolab.simulator.engine

import com.electrolab.simulator.data.ComponentCatalog
import com.electrolab.simulator.engine.TopologyEngine.terminalKey
import com.electrolab.simulator.model.*
import com.electrolab.simulator.util.UnitFormatter
import java.util.Locale
import kotlin.math.*

object MnaSolver {

    private const val VT = 0.02585

    // ======================== LINEAR ALGEBRA ========================

    private fun solveLinearSystem(A: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        if (n == 0) return DoubleArray(0)
        val M = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) A[r][c] else b[r] } }

        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = abs(M[col][col])
            for (row in col + 1 until n) {
                val v = abs(M[row][col])
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = row
                }
            }
            if (maxVal < 1e-15) return null
            if (pivotRow != col) {
                val tmp = M[col]
                M[col] = M[pivotRow]
                M[pivotRow] = tmp
            }

            val pivot = M[col][col]
            for (row in col + 1 until n) {
                val factor = M[row][col] / pivot
                if (factor == 0.0) continue
                for (j in col..n) {
                    M[row][j] -= factor * M[col][j]
                }
            }
        }

        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var sum = M[i][n]
            for (j in i + 1 until n) {
                sum -= M[i][j] * x[j]
            }
            x[i] = sum / M[i][i]
            if (!x[i].isFinite()) return null
        }
        return x
    }

    private data class Complex(var re: Double = 0.0, var im: Double = 0.0) {
        operator fun plus(o: Complex) = Complex(re + o.re, im + o.im)
        operator fun minus(o: Complex) = Complex(re - o.re, im - o.im)
        operator fun times(o: Complex) = Complex(re * o.re - im * o.im, re * o.im + im * o.re)
        operator fun div(o: Complex): Complex {
            val d = o.re * o.re + o.im * o.im
            return if (d < 1e-30) Complex() else Complex((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d)
        }
        fun absVal(): Double = hypot(re, im)
    }

    private fun solveComplexSystem(A: Array<Array<Complex>>, b: Array<Complex>): Array<Complex>? {
        val n = b.size
        if (n == 0) return emptyArray()
        val M = Array(n) { r ->
            Array(n + 1) { c -> if (c < n) A[r][c].copy() else b[r].copy() }
        }

        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = M[col][col].absVal()
            for (row in col + 1 until n) {
                val v = M[row][col].absVal()
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = row
                }
            }
            if (maxVal < 1e-15) return null
            if (pivotRow != col) {
                val tmp = M[col]
                M[col] = M[pivotRow]
                M[pivotRow] = tmp
            }

            val pivot = M[col][col]
            for (row in col + 1 until n) {
                val factor = M[row][col] / pivot
                if (factor.re == 0.0 && factor.im == 0.0) continue
                for (j in col..n) {
                    M[row][j] = M[row][j] - (factor * M[col][j])
                }
            }
        }

        val x = Array(n) { Complex() }
        for (i in n - 1 downTo 0) {
            var sum = M[i][n]
            for (j in i + 1 until n) {
                sum -= M[i][j] * x[j]
            }
            x[i] = sum / M[i][i]
        }
        return x
    }

    // ======================== PARAMETER EXTRACTION ========================

    private fun getPropSI(comp: CircuitComponent, key: String, fallback: Double): Double {
        val def = ComponentCatalog.definitions[comp.type]
        val schema = def?.properties?.firstOrNull { it.key == key }
        return UnitFormatter.getSIValue(
            comp.properties[key] ?: fallback,
            comp.units[key],
            schema?.unitOptions,
            fallback
        )
    }

    private fun propDouble(comp: CircuitComponent, key: String, fallback: Double): Double {
        val v = comp.properties[key] ?: return fallback
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: fallback
            else -> fallback
        }
    }

    private fun propBool(comp: CircuitComponent, key: String, fallback: Boolean = false): Boolean {
        val v = comp.properties[key] ?: return fallback
        return v as? Boolean ?: fallback
    }

    private fun evalWaveform(comp: CircuitComponent, time: Double): Double {
        if (comp.type == ComponentType.AC_VOLTAGE_SOURCE) {
            val amp = getPropSI(comp, "amplitude", 10.0)
            val freq = max(1e-3, getPropSI(comp, "frequency", 60.0))
            val offset = getPropSI(comp, "offset", 0.0)
            val phaseRad = Math.toRadians(propDouble(comp, "phase", 0.0))
            return offset + amp * sin(2.0 * PI * freq * time + phaseRad)
        }
        if (comp.type == ComponentType.FUNCTION_GENERATOR) {
            val wf = comp.properties["waveform"]?.toString() ?: "sine"
            val amp = getPropSI(comp, "amplitude", 5.0)
            val freq = max(1e-3, getPropSI(comp, "frequency", 100.0))
            val offset = getPropSI(comp, "offset", 0.0)
            val phase = (freq * time) % 1.0
            val v = when (wf) {
                "sine" -> sin(2.0 * PI * phase)
                "square" -> if (phase < 0.5) 1.0 else -1.0
                "triangle" -> when {
                    phase < 0.25 -> 4.0 * phase
                    phase < 0.75 -> 2.0 - 4.0 * phase
                    else -> 4.0 * phase - 4.0
                }
                "sawtooth" -> 2.0 * phase - 1.0
                else -> 0.0
            }
            return offset + amp * v
        }
        return 0.0
    }

    fun formatComponentDisplayValue(comp: CircuitComponent): String {
        return when (comp.type) {
            ComponentType.DC_BATTERY, ComponentType.DC_VOLTAGE_SOURCE, ComponentType.ADJUSTABLE_PSU ->
                UnitFormatter.formatVoltage(getPropSI(comp, "voltage", 12.0))
            ComponentType.AC_VOLTAGE_SOURCE, ComponentType.FUNCTION_GENERATOR ->
                "${UnitFormatter.formatVoltage(getPropSI(comp, "amplitude", 10.0))} @ ${UnitFormatter.formatFrequency(getPropSI(comp, "frequency", 60.0))}"
            ComponentType.CURRENT_SOURCE ->
                UnitFormatter.formatCurrent(getPropSI(comp, "current", 0.1))
            ComponentType.RESISTOR ->
                UnitFormatter.formatResistance(getPropSI(comp, "resistance", 100.0))
            ComponentType.VARIABLE_RESISTOR -> {
                val rMax = getPropSI(comp, "resistance", 10000.0)
                val wiper = max(1.0, propDouble(comp, "wiper", 50.0)) / 100.0
                UnitFormatter.formatResistance(rMax * wiper)
            }
            ComponentType.POTENTIOMETER ->
                "${UnitFormatter.formatResistance(getPropSI(comp, "resistance", 10000.0))} (${propDouble(comp, "wiper", 50.0).toInt()}%)"
            ComponentType.CAPACITOR, ComponentType.POLARIZED_CAPACITOR -> {
                val c = getPropSI(comp, "capacitance", 100e-6)
                when {
                    c >= 1e-3 -> "${String.format(Locale.US, "%.1f", c * 1e3)} mF"
                    c >= 1e-6 -> "${String.format(Locale.US, "%.1f", c * 1e6)} µF"
                    c >= 1e-9 -> "${String.format(Locale.US, "%.1f", c * 1e9)} nF"
                    else -> "${String.format(Locale.US, "%.1f", c * 1e12)} pF"
                }
            }
            ComponentType.INDUCTOR -> {
                val l = getPropSI(comp, "inductance", 10e-3)
                when {
                    l >= 1.0 -> "${String.format(Locale.US, "%.2f", l)} H"
                    l >= 1e-3 -> "${String.format(Locale.US, "%.1f", l * 1e3)} mH"
                    else -> "${String.format(Locale.US, "%.1f", l * 1e6)} µH"
                }
            }
            ComponentType.TRANSFORMER ->
                "${propDouble(comp, "primaryTurns", 10.0).toInt()}:${propDouble(comp, "secondaryTurns", 2.0).toInt()}"
            ComponentType.ZENER_DIODE ->
                "Vz=${String.format(Locale.US, "%.1f", propDouble(comp, "zenerVoltage", 5.1))}V"
            ComponentType.LED ->
                "${(comp.properties["color"]?.toString() ?: "red").uppercase(Locale.US)} LED"
            ComponentType.DIODE, ComponentType.SCHOTTKY_DIODE, ComponentType.BRIDGE_RECTIFIER ->
                "Vf=${String.format(Locale.US, "%.2f", propDouble(comp, "forwardVoltage", 0.7))}V"
            ComponentType.NPN_TRANSISTOR, ComponentType.PNP_TRANSISTOR ->
                "β=${propDouble(comp, "beta", 100.0).toInt()}"
            ComponentType.N_MOSFET, ComponentType.P_MOSFET ->
                "Vth=${propDouble(comp, "vth", 2.0)}V"
            ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON ->
                if (propBool(comp, "closed")) "Closed" else "Open"
            ComponentType.SPDT_SWITCH ->
                "Pos ${comp.properties["position"] ?: "A"}"
            ComponentType.FUSE ->
                if (propBool(comp, "blown")) "BLOWN" else UnitFormatter.formatCurrent(getPropSI(comp, "rating", 1.0))
            else -> ComponentCatalog.definitions[comp.type]?.shortName ?: comp.type.wireName
        }
    }

    // ======================== NONLINEAR DEVICE HELPERS ========================

    private fun diodeParams(vf: Double, n: Double = 1.6): Pair<Double, Double> {
        val nVt = n * VT
        val clampedVf = vf.coerceIn(0.15, 4.5)
        val isSat = 0.01 / (exp(clampedVf / nVt) - 1.0)
        return max(1e-22, isSat) to nVt
    }

    private fun limitDiodeStep(vNewIn: Double, vOld: Double, nVt: Double): Double {
        var vNew = vNewIn
        val vCrit = nVt * ln(nVt / (sqrt(2.0) * 1e-12))
        if (vNew > vCrit && abs(vNew - vOld) > 2.0 * nVt) {
            if (vOld > 0.0) {
                val arg = (vNew - vOld) / nVt
                vNew = if (arg > 0.0) {
                    vOld + nVt * (2.0 + ln(if (arg - 2.0 > 0.0) arg - 2.0 else 1.0))
                } else {
                    max(0.0, vOld - 2.0 * nVt)
                }
            } else {
                vNew = nVt * ln(max(1e-12, vNew / nVt))
            }
        }
        return vNew.coerceIn(-200.0, 20.0)
    }

    private fun evalDiodeIV(vd: Double, vf: Double, n: Double, zenerVz: Double? = null): Pair<Double, Double> {
        val (isSat, nVt) = diodeParams(vf, n)
        val expArg = min(40.0, vd / nVt)
        val expVal = exp(expArg)
        var id = isSat * (expVal - 1.0) + 1e-11 * vd
        var gd = (isSat / nVt) * expVal + 1e-11

        if (zenerVz != null && zenerVz > 0.0) {
            val vRev = -vd - zenerVz
            val revArg = min(40.0, vRev / (1.4 * VT))
            if (revArg > -20.0) {
                val iz0 = 0.005
                val revExp = exp(revArg)
                id -= iz0 * revExp
                gd += (iz0 / (1.4 * VT)) * revExp
            }
        }
        return id to gd
    }

    private class DynamicMemory {
        val capVoltages = mutableMapOf<String, Double>()
        val indCurrents = mutableMapOf<String, Double>()
        val scrLatched = mutableMapOf<String, Boolean>()
        val timer555State = mutableMapOf<String, Boolean>()
        val fuseBlown = mutableMapOf<String, Boolean>()
        val relayEnergized = mutableMapOf<String, Boolean>()
    }

    private data class StepSolveOutput(
        val converged: Boolean,
        val iterations: Int,
        val nodeVoltages: Map<String, Double>,
        val solutionVector: DoubleArray,
        val componentResults: Map<String, ComponentResult>,
        val wireCurrents: Map<String, Double>,
        val diodeSmallSignalGd: Map<String, Double>
    )

    private fun solveOperatingStep(
        components: List<CircuitComponent>,
        wires: List<Wire>,
        topology: TopologyGraph,
        isTransient: Boolean,
        time: Double,
        dt: Double,
        memory: DynamicMemory,
        initialGuess: DoubleArray? = null,
        maxNRIterations: Int = 60
    ): StepSolveOutput? {
        val activeComps = components.filter {
            it.type != ComponentType.JUNCTION && it.type != ComponentType.GROUND
        }

        val nodeIndex = mutableMapOf<String, Int>()
        var numNodes = 0
        for (n in topology.nodes) {
            if (!n.isGround) nodeIndex[n.id] = numNodes++
        }

        val internalNodeIndex = mutableMapOf<String, Int>()
        for (comp in activeComps) {
            if (comp.type in setOf(
                    ComponentType.DC_BATTERY,
                    ComponentType.DC_VOLTAGE_SOURCE,
                    ComponentType.ADJUSTABLE_PSU
                )
            ) {
                val rInt = getPropSI(comp, "internalResistance", 0.0)
                if (rInt > 1e-6) internalNodeIndex[comp.id] = numNodes++
            }
        }

        val branchIndex = mutableMapOf<String, Int>()
        var numBranches = 0
        for (comp in activeComps) {
            if (comp.type in setOf(
                    ComponentType.DC_BATTERY,
                    ComponentType.DC_VOLTAGE_SOURCE,
                    ComponentType.AC_VOLTAGE_SOURCE,
                    ComponentType.ADJUSTABLE_PSU,
                    ComponentType.FUNCTION_GENERATOR,
                    ComponentType.AMMETER,
                    ComponentType.WATTMETER,
                    ComponentType.INDUCTOR
                ) || (comp.type == ComponentType.DIGITAL_MULTIMETER && comp.properties["measureMode"] == "current")
            ) {
                branchIndex[comp.id] = numNodes + numBranches++
            } else if (comp.type == ComponentType.TRANSFORMER) {
                branchIndex[comp.id] = numNodes + numBranches
                numBranches += 2
            }
        }

        val dim = numNodes + numBranches
        if (dim == 0) {
            return StepSolveOutput(
                converged = true,
                iterations = 1,
                nodeVoltages = mapOf("0" to 0.0),
                solutionVector = DoubleArray(0),
                componentResults = emptyMap(),
                wireCurrents = emptyMap(),
                diodeSmallSignalGd = emptyMap()
            )
        }

        fun getNodeIdx(compId: String, termId: String): Int {
            val nId = topology.terminalToNode[terminalKey(compId, termId)] ?: return -1
            if (nId == "0") return -1
            return nodeIndex[nId] ?: -1
        }

        var xPrev = if (initialGuess != null && initialGuess.size == dim) {
            initialGuess.copyOf()
        } else {
            DoubleArray(dim)
        }

        var converged = false
        var iter = 0
        val diodeSmallSignalGd = mutableMapOf<String, Double>()

        fun stampG(A: Array<DoubleArray>, a: Int, b: Int, g: Double) {
            if (a >= 0) A[a][a] += g
            if (b >= 0) A[b][b] += g
            if (a >= 0 && b >= 0) {
                A[a][b] -= g
                A[b][a] -= g
            }
        }

        fun stampI(z: DoubleArray, fromIdx: Int, toIdx: Int, current: Double) {
            if (fromIdx >= 0) z[fromIdx] -= current
            if (toIdx >= 0) z[toIdx] += current
        }

        fun stampVSource(A: Array<DoubleArray>, z: DoubleArray, pIdx: Int, nIdx: Int, brIdx: Int, voltage: Double) {
            if (pIdx >= 0) {
                A[pIdx][brIdx] += 1.0
                A[brIdx][pIdx] += 1.0
            }
            if (nIdx >= 0) {
                A[nIdx][brIdx] -= 1.0
                A[brIdx][nIdx] -= 1.0
            }
            z[brIdx] += voltage
        }

        var xCurr = xPrev.copyOf()

        val hasNonlinear = activeComps.any {
            it.type in setOf(
                ComponentType.DIODE, ComponentType.ZENER_DIODE, ComponentType.LED,
                ComponentType.SCHOTTKY_DIODE, ComponentType.BRIDGE_RECTIFIER,
                ComponentType.NPN_TRANSISTOR, ComponentType.PNP_TRANSISTOR,
                ComponentType.N_MOSFET, ComponentType.P_MOSFET,
                ComponentType.N_JFET, ComponentType.P_JFET,
                ComponentType.SCR, ComponentType.TRIAC
            )
        }

        for (stepIter in 1..maxNRIterations) {
            iter = stepIter
            val A = Array(dim) { DoubleArray(dim) }
            val z = DoubleArray(dim)

            for (i in 0 until numNodes) {
                A[i][i] += 1e-11
            }

            for (comp in activeComps) {
                val def = ComponentCatalog.definitions[comp.type] ?: continue
                when (comp.type) {
                    ComponentType.DC_BATTERY, ComponentType.DC_VOLTAGE_SOURCE, ComponentType.ADJUSTABLE_PSU -> {
                        val vRaw = getPropSI(comp, "voltage", 12.0)
                        val v = if (comp.properties["polarity"] == "reversed") -vRaw else vRaw
                        val pIdx = getNodeIdx(comp.id, "pos")
                        val nIdx = getNodeIdx(comp.id, "neg")
                        val brIdx = branchIndex[comp.id]!!
                        val rInt = getPropSI(comp, "internalResistance", if (comp.type == ComponentType.ADJUSTABLE_PSU) 0.05 else 0.0)
                        val intIdx = internalNodeIndex[comp.id]
                        if (rInt > 1e-6 && intIdx != null) {
                            stampVSource(A, z, intIdx, nIdx, brIdx, v)
                            stampG(A, intIdx, pIdx, 1.0 / rInt)
                        } else {
                            stampVSource(A, z, pIdx, nIdx, brIdx, v)
                        }
                    }

                    ComponentType.AC_VOLTAGE_SOURCE, ComponentType.FUNCTION_GENERATOR -> {
                        val pIdx = getNodeIdx(comp.id, "pos")
                        val nIdx = getNodeIdx(comp.id, "neg")
                        val brIdx = branchIndex[comp.id]!!
                        val v = if (isTransient) evalWaveform(comp, time) else getPropSI(comp, "offset", 0.0)
                        stampVSource(A, z, pIdx, nIdx, brIdx, v)
                    }

                    ComponentType.CURRENT_SOURCE -> {
                        val iRaw = getPropSI(comp, "current", 0.1)
                        val iVal = if (comp.properties["polarity"] == "reversed") -iRaw else iRaw
                        stampI(z, getNodeIdx(comp.id, "in"), getNodeIdx(comp.id, "out"), iVal)
                    }

                    ComponentType.RESISTOR -> {
                        val r = max(1e-4, getPropSI(comp, "resistance", 100.0))
                        stampG(A, getNodeIdx(comp.id, "p1"), getNodeIdx(comp.id, "p2"), 1.0 / r)
                    }

                    ComponentType.VARIABLE_RESISTOR -> {
                        val rMax = max(1e-3, getPropSI(comp, "resistance", 10000.0))
                        val wiper = (propDouble(comp, "wiper", 50.0) / 100.0).coerceIn(0.005, 1.0)
                        stampG(A, getNodeIdx(comp.id, "p1"), getNodeIdx(comp.id, "p2"), 1.0 / max(1e-3, rMax * wiper))
                    }

                    ComponentType.POTENTIOMETER -> {
                        val rTotal = max(1e-2, getPropSI(comp, "resistance", 10000.0))
                        val wFrac = (propDouble(comp, "wiper", 50.0) / 100.0).coerceIn(0.01, 0.99)
                        val a = getNodeIdx(comp.id, "p1")
                        val w = getNodeIdx(comp.id, "wiper")
                        val b = getNodeIdx(comp.id, "p2")
                        stampG(A, a, w, 1.0 / (rTotal * wFrac))
                        stampG(A, w, b, 1.0 / (rTotal * (1.0 - wFrac)))
                    }

                    ComponentType.CAPACITOR, ComponentType.POLARIZED_CAPACITOR -> {
                        val c = max(1e-15, getPropSI(comp, "capacitance", 100e-6))
                        val a = getNodeIdx(comp.id, def.terminals[0].id)
                        val b = getNodeIdx(comp.id, def.terminals[1].id)
                        if (isTransient && dt > 0.0) {
                            val gEq = c / dt
                            val vPrev = memory.capVoltages[comp.id] ?: propDouble(comp, "initialVoltage", 0.0)
                            stampG(A, a, b, gEq)
                            stampI(z, b, a, gEq * vPrev)
                        } else {
                            stampG(A, a, b, 1e-11)
                        }
                    }

                    ComponentType.INDUCTOR -> {
                        val l = max(1e-12, getPropSI(comp, "inductance", 10e-3))
                        val rDcr = max(1e-4, getPropSI(comp, "seriesResistance", 0.1))
                        val a = getNodeIdx(comp.id, "p1")
                        val b = getNodeIdx(comp.id, "p2")
                        val brIdx = branchIndex[comp.id]!!
                        if (a >= 0) {
                            A[a][brIdx] += 1.0
                            A[brIdx][a] += 1.0
                        }
                        if (b >= 0) {
                            A[b][brIdx] -= 1.0
                            A[brIdx][b] -= 1.0
                        }
                        if (isTransient && dt > 0.0) {
                            val reqL = l / dt
                            val iPrev = memory.indCurrents[comp.id] ?: propDouble(comp, "initialCurrent", 0.0)
                            A[brIdx][brIdx] -= reqL + rDcr
                            z[brIdx] -= reqL * iPrev
                        } else {
                            A[brIdx][brIdx] -= rDcr
                        }
                    }

                    ComponentType.TRANSFORMER -> {
                        val np = max(1.0, propDouble(comp, "primaryTurns", 10.0))
                        val ns = max(1.0, propDouble(comp, "secondaryTurns", 2.0))
                        val ratio = ns / np
                        val p1 = getNodeIdx(comp.id, "p1")
                        val p2 = getNodeIdx(comp.id, "p2")
                        val s1 = getNodeIdx(comp.id, "s1")
                        val s2 = getNodeIdx(comp.id, "s2")
                        val brP = branchIndex[comp.id]!!
                        val brS = brP + 1
                        if (p1 >= 0) A[p1][brP] += 1.0
                        if (p2 >= 0) A[p2][brP] -= 1.0
                        if (s1 >= 0) A[s1][brS] += 1.0
                        if (s2 >= 0) A[s2][brS] -= 1.0

                        if (s1 >= 0) A[brP][s1] += 1.0
                        if (s2 >= 0) A[brP][s2] -= 1.0
                        if (p1 >= 0) A[brP][p1] -= ratio
                        if (p2 >= 0) A[brP][p2] += ratio
                        A[brP][brS] -= 0.05

                        A[brS][brP] += 1.0
                        A[brS][brS] += ratio
                        stampG(A, p1, p2, 1e-4)
                        stampG(A, s1, s2, 1e-4)
                    }

                    ComponentType.DIODE, ComponentType.LED, ComponentType.SCHOTTKY_DIODE, ComponentType.ZENER_DIODE -> {
                        val a = getNodeIdx(comp.id, "anode")
                        val k = getNodeIdx(comp.id, "cathode")
                        val va = if (a >= 0) xPrev[a] else 0.0
                        val vk = if (k >= 0) xPrev[k] else 0.0
                        val vd = va - vk
                        val (vf, n) = when (comp.type) {
                            ComponentType.SCHOTTKY_DIODE -> propDouble(comp, "forwardVoltage", 0.3) to 1.2
                            ComponentType.LED -> {
                                val col = comp.properties["color"]?.toString() ?: "red"
                                val defVf = when (col) {
                                    "blue" -> 3.2; "white" -> 3.3; "green" -> 2.2; "amber" -> 2.1; else -> 2.0
                                }
                                propDouble(comp, "forwardVoltage", defVf) to 2.0
                            }
                            else -> propDouble(comp, "forwardVoltage", 0.7) to 1.6
                        }
                        val vz = if (comp.type == ComponentType.ZENER_DIODE) propDouble(comp, "zenerVoltage", 5.1) else null
                        val (id, gd) = evalDiodeIV(vd, vf, n, vz)
                        stampG(A, a, k, gd)
                        stampI(z, a, k, id - gd * vd)
                        diodeSmallSignalGd[comp.id] = gd
                    }

                    ComponentType.BRIDGE_RECTIFIER -> {
                        val ac1 = getNodeIdx(comp.id, "ac1")
                        val ac2 = getNodeIdx(comp.id, "ac2")
                        val pos = getNodeIdx(comp.id, "pos")
                        val neg = getNodeIdx(comp.id, "neg")
                        val vf = propDouble(comp, "forwardVoltage", 0.7)
                        val pairs = listOf(ac1 to pos, ac2 to pos, neg to ac1, neg to ac2)
                        for ((dA, dK) in pairs) {
                            val va = if (dA >= 0) xPrev[dA] else 0.0
                            val vk = if (dK >= 0) xPrev[dK] else 0.0
                            val vd = va - vk
                            val (id, gd) = evalDiodeIV(vd, vf, 1.6)
                            stampG(A, dA, dK, gd)
                            stampI(z, dA, dK, id - gd * vd)
                        }
                    }

                    ComponentType.NPN_TRANSISTOR, ComponentType.PNP_TRANSISTOR -> {
                        val isNpn = comp.type == ComponentType.NPN_TRANSISTOR
                        val c = getNodeIdx(comp.id, "collector")
                        val b = getNodeIdx(comp.id, "base")
                        val e = getNodeIdx(comp.id, "emitter")
                        val beta = max(5.0, propDouble(comp, "beta", 100.0))
                        val vbeOn = propDouble(comp, "vbe", 0.7)

                        val vc = if (c >= 0) xPrev[c] else 0.0
                        val vb = if (b >= 0) xPrev[b] else 0.0
                        val ve = if (e >= 0) xPrev[e] else 0.0
                        val pol = if (isNpn) 1.0 else -1.0
                        val vbe = pol * (vb - ve)
                        val vbc = pol * (vb - vc)
                        val alphaF = beta / (beta + 1.0)
                        val alphaR = 0.5
                        val (isSat, nVt) = diodeParams(vbeOn, 1.4)
                        val expBE = exp(min(38.0, vbe / nVt))
                        val expBC = exp(min(38.0, vbc / nVt))
                        val iF = isSat * (expBE - 1.0)
                        val iR = isSat * (expBC - 1.0)
                        val gBe = (isSat / nVt) * expBE + 1e-10
                        val gBc = (isSat / nVt) * expBC + 1e-10

                        val icVal = pol * (alphaF * iF - iR)
                        val ieOutVal = pol * (iF - alphaR * iR)
                        val ibVal = pol * ((1.0 - alphaF) * iF + (1.0 - alphaR) * iR)

                        if (c >= 0) {
                            A[c][c] += gBc
                            if (b >= 0) A[c][b] += alphaF * gBe - gBc
                            if (e >= 0) A[c][e] -= alphaF * gBe
                            val iLinC = (alphaF * gBe - gBc) * vb - alphaF * gBe * ve + gBc * vc
                            z[c] -= icVal - iLinC
                        }
                        if (b >= 0) {
                            val gBbe = (1.0 - alphaF) * gBe
                            val gBbc = (1.0 - alphaR) * gBc
                            A[b][b] += gBbe + gBbc
                            if (e >= 0) A[b][e] -= gBbe
                            if (c >= 0) A[b][c] -= gBbc
                            val iLinB = (gBbe + gBbc) * vb - gBbe * ve - gBbc * vc
                            z[b] -= ibVal - iLinB
                        }
                        if (e >= 0) {
                            A[e][e] += gBe
                            if (b >= 0) A[e][b] -= gBe - alphaR * gBc
                            if (c >= 0) A[e][c] -= alphaR * gBc
                            val iLinE = gBe * ve - (gBe - alphaR * gBc) * vb - alphaR * gBc * vc
                            z[e] += ieOutVal - iLinE
                        }
                    }

                    ComponentType.N_MOSFET, ComponentType.P_MOSFET -> {
                        val isN = comp.type == ComponentType.N_MOSFET
                        val d = getNodeIdx(comp.id, "drain")
                        val g = getNodeIdx(comp.id, "gate")
                        val s = getNodeIdx(comp.id, "source")
                        val vth = abs(propDouble(comp, "vth", 2.0))
                        val kp = max(1e-4, propDouble(comp, "kp", 0.5))
                        val lambda = 0.02

                        val vd0 = if (d >= 0) xPrev[d] else 0.0
                        val vg0 = if (g >= 0) xPrev[g] else 0.0
                        val vs0 = if (s >= 0) xPrev[s] else 0.0
                        val pol = if (isN) 1.0 else -1.0
                        var vgs = pol * (vg0 - vs0)
                        var vds = pol * (vd0 - vs0)
                        var swapped = false
                        if (vds < 0.0) {
                            swapped = true
                            vgs = pol * (vg0 - vd0)
                            vds = -vds
                        }
                        var idVal = 0.0
                        var gm = 0.0
                        var gds = 1e-8
                        val vov = vgs - vth
                        if (vov > 0.0) {
                            if (vds < vov) {
                                idVal = kp * (vov * vds - 0.5 * vds * vds) * (1.0 + lambda * vds)
                                gm = kp * vds * (1.0 + lambda * vds)
                                gds = kp * (vov - vds) * (1.0 + lambda * vds) + kp * (vov * vds - 0.5 * vds * vds) * lambda + 1e-8
                            } else {
                                idVal = 0.5 * kp * vov * vov * (1.0 + lambda * vds)
                                gm = kp * vov * (1.0 + lambda * vds)
                                gds = 0.5 * kp * vov * vov * lambda + 1e-8
                            }
                        }
                        stampG(A, g, s, 1e-10)
                        val effD = if (swapped) s else d
                        val effS = if (swapped) d else s
                        val sign = (if (swapped) -1.0 else 1.0) * pol
                        val signedId = sign * idVal
                        stampG(A, effD, effS, gds)
                        if (effD >= 0) {
                            if (g >= 0) A[effD][g] += gm
                            if (effS >= 0) A[effD][effS] -= gm
                        }
                        if (effS >= 0) {
                            if (g >= 0) A[effS][g] -= gm
                            A[effS][effS] += gm
                        }
                        val vGPrev = if (g >= 0) xPrev[g] else 0.0
                        val vDPrev = if (effD >= 0) xPrev[effD] else 0.0
                        val vSPrev = if (effS >= 0) xPrev[effS] else 0.0
                        val iEq = signedId - gm * pol * (vGPrev - vSPrev) - gds * (vDPrev - vSPrev)
                        stampI(z, effD, effS, iEq)
                    }

                    ComponentType.N_JFET, ComponentType.P_JFET -> {
                        val isN = comp.type == ComponentType.N_JFET
                        val d = getNodeIdx(comp.id, "drain")
                        val g = getNodeIdx(comp.id, "gate")
                        val s = getNodeIdx(comp.id, "source")
                        val vp = abs(propDouble(comp, "vp", 3.0))
                        val idss = max(1e-4, propDouble(comp, "idss", 10.0) * 1e-3)
                        val vd0 = if (d >= 0) xPrev[d] else 0.0
                        val vg0 = if (g >= 0) xPrev[g] else 0.0
                        val vs0 = if (s >= 0) xPrev[s] else 0.0
                        val pol = if (isN) 1.0 else -1.0
                        val vgs = pol * (vg0 - vs0)
                        val vds = max(0.0, pol * (vd0 - vs0))
                        var idVal = 0.0
                        var gm = 0.0
                        var gds = 1e-8
                        val factor = 1.0 + vgs / vp
                        if (factor > 0.0) {
                            val vpinch = vp * factor
                            if (vds < vpinch) {
                                idVal = (idss / (vp * vp)) * (2.0 * vpinch * vds - vds * vds)
                                gm = (2.0 * idss / vp) * (vds / vp)
                                gds = (2.0 * idss / (vp * vp)) * (vpinch - vds) + 1e-8
                            } else {
                                idVal = idss * factor * factor
                                gm = (2.0 * idss / vp) * factor
                                gds = 1e-6
                            }
                        }
                        stampG(A, g, s, 1e-9)
                        stampG(A, d, s, gds)
                        if (d >= 0) {
                            if (g >= 0) A[d][g] += gm
                            if (s >= 0) A[d][s] -= gm
                        }
                        if (s >= 0) {
                            if (g >= 0) A[s][g] -= gm
                            A[s][s] += gm
                        }
                        val iEq = pol * idVal - gm * (vg0 - vs0) - gds * (vd0 - vs0)
                        stampI(z, d, s, iEq)
                    }

                    ComponentType.SCR, ComponentType.TRIAC -> {
                        val t1 = getNodeIdx(comp.id, if (comp.type == ComponentType.SCR) "anode" else "mt1")
                        val t2 = getNodeIdx(comp.id, if (comp.type == ComponentType.SCR) "cathode" else "mt2")
                        val g = getNodeIdx(comp.id, "gate")
                        val v1 = if (t1 >= 0) xPrev[t1] else 0.0
                        val v2 = if (t2 >= 0) xPrev[t2] else 0.0
                        val vg = if (g >= 0) xPrev[g] else 0.0
                        val vgt = propDouble(comp, "gateThreshold", 0.8)
                        val triggered = (vg - v2) >= vgt || (memory.scrLatched[comp.id] == true && (comp.type == ComponentType.TRIAC || v1 > v2))
                        if (triggered) {
                            memory.scrLatched[comp.id] = true
                            stampG(A, t1, t2, if (comp.type == ComponentType.SCR && v1 < v2) 1e-9 else 5.0)
                        } else {
                            stampG(A, t1, t2, 1e-9)
                        }
                        stampG(A, g, t2, 1e-3)
                    }

                    ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON -> {
                        val closed = propBool(comp, "closed", true)
                        stampG(A, getNodeIdx(comp.id, "p1"), getNodeIdx(comp.id, "p2"), if (closed) 1000.0 else 1e-11)
                    }

                    ComponentType.SPDT_SWITCH -> {
                        val posB = comp.properties["position"] == "B"
                        val com = getNodeIdx(comp.id, "com")
                        stampG(A, com, getNodeIdx(comp.id, "no"), if (!posB) 1000.0 else 1e-11)
                        stampG(A, com, getNodeIdx(comp.id, "nc"), if (posB) 1000.0 else 1e-11)
                    }

                    ComponentType.RELAY -> {
                        val c1 = getNodeIdx(comp.id, "coil1")
                        val c2 = getNodeIdx(comp.id, "coil2")
                        val rCoil = max(1.0, getPropSI(comp, "coilResistance", 100.0))
                        val vPull = propDouble(comp, "coilVoltage", 5.0)
                        stampG(A, c1, c2, 1.0 / rCoil)
                        val vCoil = abs((if (c1 >= 0) xPrev[c1] else 0.0) - (if (c2 >= 0) xPrev[c2] else 0.0))
                        val energized = vCoil >= vPull
                        memory.relayEnergized[comp.id] = energized
                        val com = getNodeIdx(comp.id, "com")
                        stampG(A, com, getNodeIdx(comp.id, "no"), if (energized) 1000.0 else 1e-11)
                        stampG(A, com, getNodeIdx(comp.id, "nc"), if (energized) 1e-11 else 1000.0)
                    }

                    ComponentType.FUSE -> {
                        val blown = propBool(comp, "blown", false) || (memory.fuseBlown[comp.id] == true)
                        stampG(A, getNodeIdx(comp.id, "p1"), getNodeIdx(comp.id, "p2"), if (blown) 1e-11 else 20.0)
                    }

                    ComponentType.VOLTMETER ->
                        stampG(A, getNodeIdx(comp.id, "pos"), getNodeIdx(comp.id, "neg"), 1e-7)

                    ComponentType.DIGITAL_MULTIMETER -> {
                        val a = getNodeIdx(comp.id, "pos")
                        val b = getNodeIdx(comp.id, "neg")
                        if (comp.properties["measureMode"] == "current") {
                            stampVSource(A, z, a, b, branchIndex[comp.id]!!, 0.0)
                        } else {
                            stampG(A, a, b, 1e-7)
                        }
                    }

                    ComponentType.AMMETER ->
                        stampVSource(A, z, getNodeIdx(comp.id, "pos"), getNodeIdx(comp.id, "neg"), branchIndex[comp.id]!!, 0.0)

                    ComponentType.OHMMETER -> {
                        val a = getNodeIdx(comp.id, "pos")
                        val b = getNodeIdx(comp.id, "neg")
                        stampI(z, b, a, 0.001)
                        stampG(A, a, b, 1e-10)
                    }

                    ComponentType.OSCILLOSCOPE -> {
                        val ref = getNodeIdx(comp.id, "ref")
                        stampG(A, getNodeIdx(comp.id, "ch1"), ref, 1e-7)
                        stampG(A, getNodeIdx(comp.id, "ch2"), ref, 1e-7)
                    }

                    ComponentType.WATTMETER -> {
                        val iIn = getNodeIdx(comp.id, "in")
                        val iOut = getNodeIdx(comp.id, "out")
                        stampVSource(A, z, iIn, iOut, branchIndex[comp.id]!!, 0.0)
                        stampG(A, iOut, getNodeIdx(comp.id, "ref"), 1e-7)
                    }

                    ComponentType.LOGIC_AND, ComponentType.LOGIC_OR, ComponentType.LOGIC_NOT,
                    ComponentType.LOGIC_NAND, ComponentType.LOGIC_NOR, ComponentType.LOGIC_XOR, ComponentType.LOGIC_XNOR -> {
                        val vcc = propDouble(comp, "vcc", 5.0)
                        val vth = propDouble(comp, "threshold", 2.5)
                        val inA = getNodeIdx(comp.id, "inA")
                        val inB = if (comp.type == ComponentType.LOGIC_NOT) -1 else getNodeIdx(comp.id, "inB")
                        val out = getNodeIdx(comp.id, "out")
                        if (inA >= 0) A[inA][inA] += 1e-6
                        if (inB >= 0) A[inB][inB] += 1e-6
                        val aHigh = (if (inA >= 0) xPrev[inA] else 0.0) >= vth
                        val bHigh = (if (inB >= 0) xPrev[inB] else 0.0) >= vth
                        val outHigh = when (comp.type) {
                            ComponentType.LOGIC_AND -> aHigh && bHigh
                            ComponentType.LOGIC_OR -> aHigh || bHigh
                            ComponentType.LOGIC_NOT -> !aHigh
                            ComponentType.LOGIC_NAND -> !(aHigh && bHigh)
                            ComponentType.LOGIC_NOR -> !(aHigh || bHigh)
                            ComponentType.LOGIC_XOR -> aHigh != bHigh
                            ComponentType.LOGIC_XNOR -> aHigh == bHigh
                            else -> false
                        }
                        val vTarget = if (outHigh) vcc else 0.05
                        if (out >= 0) {
                            A[out][out] += 1.0 / 50.0
                            z[out] += vTarget / 50.0
                        }
                    }

                    ComponentType.IC_555 -> {
                        val vccIdx = getNodeIdx(comp.id, "vcc")
                        val gndIdx = getNodeIdx(comp.id, "gnd")
                        val trigIdx = getNodeIdx(comp.id, "trig")
                        val thresIdx = getNodeIdx(comp.id, "thres")
                        val dischIdx = getNodeIdx(comp.id, "disch")
                        val outIdx = getNodeIdx(comp.id, "out")

                        val vVcc = if (vccIdx >= 0) xPrev[vccIdx] else propDouble(comp, "supplyDefault", 5.0)
                        val vGnd = if (gndIdx >= 0) xPrev[gndIdx] else 0.0
                        val vSup = max(1.0, vVcc - vGnd)
                        val vTrig = (if (trigIdx >= 0) xPrev[trigIdx] else vSup / 2.0) - vGnd
                        val vThres = (if (thresIdx >= 0) xPrev[thresIdx] else vSup / 2.0) - vGnd

                        var q = memory.timer555State[comp.id] ?: true
                        if (vTrig < vSup / 3.0) q = true else if (vThres > (2.0 * vSup) / 3.0) q = false
                        memory.timer555State[comp.id] = q

                        stampG(A, vccIdx, gndIdx, 1e-3)
                        if (trigIdx >= 0) A[trigIdx][trigIdx] += 1e-7
                        if (thresIdx >= 0) A[thresIdx][thresIdx] += 1e-7
                        val vTarget = if (q) vGnd + max(0.0, vSup - 0.2) else vGnd + 0.1
                        if (outIdx >= 0) {
                            A[outIdx][outIdx] += 1.0 / 50.0
                            z[outIdx] += vTarget / 50.0
                        }
                        stampG(A, dischIdx, gndIdx, if (q) 1e-9 else 0.1)
                    }

                    else -> {}
                }
            }

            val sol = solveLinearSystem(A, z) ?: return null

            var maxDelta = 0.0
            for (i in 0 until numNodes) {
                maxDelta = max(maxDelta, abs(sol[i] - xPrev[i]))
            }

            if (hasNonlinear && maxDelta > 0.8 && stepIter < maxNRIterations - 5) {
                val damp = min(1.0, 0.8 / maxDelta)
                for (i in 0 until dim) {
                    xCurr[i] = xPrev[i] + damp * (sol[i] - xPrev[i])
                }
            } else {
                xCurr = sol
            }

            for (comp in activeComps) {
                if (comp.type in setOf(ComponentType.DIODE, ComponentType.LED, ComponentType.SCHOTTKY_DIODE, ComponentType.ZENER_DIODE)) {
                    val a = getNodeIdx(comp.id, "anode")
                    val k = getNodeIdx(comp.id, "cathode")
                    val vNew = (if (a >= 0) xCurr[a] else 0.0) - (if (k >= 0) xCurr[k] else 0.0)
                    val vOld = (if (a >= 0) xPrev[a] else 0.0) - (if (k >= 0) xPrev[k] else 0.0)
                    val limited = limitDiodeStep(vNew, vOld, 1.6 * VT)
                    if (abs(limited - vNew) > 0.05 && a >= 0 && k < 0) {
                        xCurr[a] = limited
                    }
                }
            }

            var deltaAfter = 0.0
            for (i in 0 until dim) {
                deltaAfter = max(deltaAfter, abs(xCurr[i] - xPrev[i]))
            }
            xPrev = xCurr.copyOf()

            if (deltaAfter < 1e-6 && (!hasNonlinear || maxDelta < 1e-5)) {
                converged = true
                break
            }
            if (!hasNonlinear && stepIter >= 2) {
                converged = true
                break
            }
        }

        val nodeVoltages = mutableMapOf("0" to 0.0)
        for ((nId, idx) in nodeIndex) {
            nodeVoltages[nId] = xPrev[idx]
        }

        fun getV(compId: String, termId: String): Double {
            val nId = topology.terminalToNode[terminalKey(compId, termId)] ?: return 0.0
            return nodeVoltages[nId] ?: 0.0
        }

        val componentResults = mutableMapOf<String, ComponentResult>()
        val terminalCurrentLeavingNode = mutableMapOf<String, Double>()

        for (comp in activeComps) {
            val def = ComponentCatalog.definitions[comp.type] ?: continue
            val tVoltages = mutableMapOf<String, Double>()
            val tCurrents = mutableMapOf<String, Double>()
            for (t in def.terminals) {
                tVoltages[t.id] = getV(comp.id, t.id)
                tCurrents[t.id] = 0.0
            }

            var voltage = 0.0
            var current = 0.0
            var power = 0.0
            var extra = ComponentExtraResult()

            when (comp.type) {
                ComponentType.DC_BATTERY, ComponentType.DC_VOLTAGE_SOURCE, ComponentType.ADJUSTABLE_PSU,
                ComponentType.AC_VOLTAGE_SOURCE, ComponentType.FUNCTION_GENERATOR -> {
                    val vPos = tVoltages["pos"] ?: 0.0
                    val vNeg = tVoltages["neg"] ?: 0.0
                    voltage = vPos - vNeg
                    val iOutOfPos = -xPrev[branchIndex[comp.id]!!]
                    current = iOutOfPos
                    power = -voltage * iOutOfPos
                    tCurrents["pos"] = -iOutOfPos
                    tCurrents["neg"] = iOutOfPos
                }

                ComponentType.CURRENT_SOURCE -> {
                    val iRaw = getPropSI(comp, "current", 0.1)
                    val iOut = if (comp.properties["polarity"] == "reversed") -iRaw else iRaw
                    voltage = (tVoltages["out"] ?: 0.0) - (tVoltages["in"] ?: 0.0)
                    current = iOut
                    power = -voltage * iOut
                    tCurrents["out"] = -iOut
                    tCurrents["in"] = iOut
                }

                ComponentType.RESISTOR -> {
                    val r = max(1e-4, getPropSI(comp, "resistance", 100.0))
                    voltage = (tVoltages["p1"] ?: 0.0) - (tVoltages["p2"] ?: 0.0)
                    current = voltage / r
                    power = voltage * current
                    tCurrents["p1"] = current
                    tCurrents["p2"] = -current
                }

                ComponentType.VARIABLE_RESISTOR -> {
                    val rMax = max(1e-3, getPropSI(comp, "resistance", 10000.0))
                    val wiper = (propDouble(comp, "wiper", 50.0) / 100.0).coerceIn(0.005, 1.0)
                    val r = max(1e-3, rMax * wiper)
                    voltage = (tVoltages["p1"] ?: 0.0) - (tVoltages["p2"] ?: 0.0)
                    current = voltage / r
                    power = voltage * current
                    tCurrents["p1"] = current
                    tCurrents["p2"] = -current
                }

                ComponentType.POTENTIOMETER -> {
                    val rTotal = max(1e-2, getPropSI(comp, "resistance", 10000.0))
                    val wFrac = (propDouble(comp, "wiper", 50.0) / 100.0).coerceIn(0.01, 0.99)
                    val vA = tVoltages["p1"] ?: 0.0
                    val vW = tVoltages["wiper"] ?: 0.0
                    val vB = tVoltages["p2"] ?: 0.0
                    val iA = (vA - vW) / (rTotal * wFrac)
                    val iB = (vB - vW) / (rTotal * (1.0 - wFrac))
                    voltage = vA - vB
                    current = iA
                    power = (vA - vW) * iA + (vB - vW) * iB
                    tCurrents["p1"] = iA
                    tCurrents["p2"] = iB
                    tCurrents["wiper"] = -(iA + iB)
                }

                ComponentType.CAPACITOR, ComponentType.POLARIZED_CAPACITOR -> {
                    val c = max(1e-15, getPropSI(comp, "capacitance", 100e-6))
                    val t1 = def.terminals[0].id
                    val t2 = def.terminals[1].id
                    voltage = (tVoltages[t1] ?: 0.0) - (tVoltages[t2] ?: 0.0)
                    if (isTransient && dt > 0.0) {
                        val vPrev = memory.capVoltages[comp.id] ?: propDouble(comp, "initialVoltage", 0.0)
                        current = (c * (voltage - vPrev)) / dt
                        memory.capVoltages[comp.id] = voltage
                    } else {
                        current = 0.0
                    }
                    power = voltage * current
                    tCurrents[t1] = current
                    tCurrents[t2] = -current
                }

                ComponentType.INDUCTOR -> {
                    val iBr = xPrev[branchIndex[comp.id]!!]
                    voltage = (tVoltages["p1"] ?: 0.0) - (tVoltages["p2"] ?: 0.0)
                    current = iBr
                    if (isTransient) memory.indCurrents[comp.id] = iBr
                    power = voltage * current
                    tCurrents["p1"] = iBr
                    tCurrents["p2"] = -iBr
                }

                ComponentType.TRANSFORMER -> {
                    val iP = xPrev[branchIndex[comp.id]!!]
                    val iS = xPrev[branchIndex[comp.id]!! + 1]
                    val vp = (tVoltages["p1"] ?: 0.0) - (tVoltages["p2"] ?: 0.0)
                    val vs = (tVoltages["s1"] ?: 0.0) - (tVoltages["s2"] ?: 0.0)
                    voltage = vs
                    current = -iS
                    power = vp * iP + vs * iS
                    tCurrents["p1"] = iP
                    tCurrents["p2"] = -iP
                    tCurrents["s1"] = iS
                    tCurrents["s2"] = -iS
                }

                ComponentType.DIODE, ComponentType.LED, ComponentType.SCHOTTKY_DIODE, ComponentType.ZENER_DIODE -> {
                    voltage = (tVoltages["anode"] ?: 0.0) - (tVoltages["cathode"] ?: 0.0)
                    val (vf, n) = when (comp.type) {
                        ComponentType.SCHOTTKY_DIODE -> propDouble(comp, "forwardVoltage", 0.3) to 1.2
                        ComponentType.LED -> {
                            val col = comp.properties["color"]?.toString() ?: "red"
                            val defVf = when (col) {
                                "blue" -> 3.2; "white" -> 3.3; "green" -> 2.2; "amber" -> 2.1; else -> 2.0
                            }
                            propDouble(comp, "forwardVoltage", defVf) to 2.0
                        }
                        else -> propDouble(comp, "forwardVoltage", 0.7) to 1.6
                    }
                    val vz = if (comp.type == ComponentType.ZENER_DIODE) propDouble(comp, "zenerVoltage", 5.1) else null
                    current = evalDiodeIV(voltage, vf, n, vz).first
                    power = voltage * current
                    tCurrents["anode"] = current
                    tCurrents["cathode"] = -current
                    val bright = if (comp.type == ComponentType.LED) {
                        val iRated = max(1e-4, getPropSI(comp, "ratedCurrent", 0.02))
                        (current / iRated).coerceIn(0.0, 1.5)
                    } else 0.0
                    extra = extra.copy(conducting = abs(current) > 1e-4, ledBrightness = bright)
                }

                ComponentType.BRIDGE_RECTIFIER -> {
                    val vf = propDouble(comp, "forwardVoltage", 0.7)
                    val vAc1 = tVoltages["ac1"] ?: 0.0
                    val vAc2 = tVoltages["ac2"] ?: 0.0
                    val vPos = tVoltages["pos"] ?: 0.0
                    val vNeg = tVoltages["neg"] ?: 0.0
                    val d1 = evalDiodeIV(vAc1 - vPos, vf, 1.6).first
                    val d2 = evalDiodeIV(vAc2 - vPos, vf, 1.6).first
                    val d3 = evalDiodeIV(vNeg - vAc1, vf, 1.6).first
                    val d4 = evalDiodeIV(vNeg - vAc2, vf, 1.6).first
                    voltage = vPos - vNeg
                    current = d1 + d2
                    power = (vAc1 - vPos) * d1 + (vAc2 - vPos) * d2 + (vNeg - vAc1) * d3 + (vNeg - vAc2) * d4
                    tCurrents["ac1"] = d1 - d3
                    tCurrents["ac2"] = d2 - d4
                    tCurrents["pos"] = -(d1 + d2)
                    tCurrents["neg"] = d3 + d4
                }

                ComponentType.NPN_TRANSISTOR, ComponentType.PNP_TRANSISTOR -> {
                    val isNpn = comp.type == ComponentType.NPN_TRANSISTOR
                    val beta = max(5.0, propDouble(comp, "beta", 100.0))
                    val vbeOn = propDouble(comp, "vbe", 0.7)
                    val vc = tVoltages["collector"] ?: 0.0
                    val vb = tVoltages["base"] ?: 0.0
                    val ve = tVoltages["emitter"] ?: 0.0
                    val pol = if (isNpn) 1.0 else -1.0
                    val vbe = pol * (vb - ve)
                    val vbc = pol * (vb - vc)
                    val alphaF = beta / (beta + 1.0)
                    val (isSat, nVt) = diodeParams(vbeOn, 1.4)
                    val iF = isSat * (exp(min(38.0, vbe / nVt)) - 1.0)
                    val iR = isSat * (exp(min(38.0, vbc / nVt)) - 1.0)
                    val ic = pol * (alphaF * iF - iR)
                    val ib = pol * ((1.0 - alphaF) * iF + 0.5 * iR)
                    val ie = -(ic + ib)
                    voltage = vc - ve
                    current = ic
                    power = vc * ic + vb * ib + ve * ie
                    tCurrents["collector"] = ic
                    tCurrents["base"] = ib
                    tCurrents["emitter"] = ie
                    extra = extra.copy(vbe = vbe, conducting = abs(ic) > 1e-4)
                }

                ComponentType.N_MOSFET, ComponentType.P_MOSFET -> {
                    val isN = comp.type == ComponentType.N_MOSFET
                    val vth = abs(propDouble(comp, "vth", 2.0))
                    val kp = max(1e-4, propDouble(comp, "kp", 0.5))
                    val vd = tVoltages["drain"] ?: 0.0
                    val vg = tVoltages["gate"] ?: 0.0
                    val vs = tVoltages["source"] ?: 0.0
                    val pol = if (isN) 1.0 else -1.0
                    var vgs = pol * (vg - vs)
                    var vds = pol * (vd - vs)
                    var swapped = false
                    if (vds < 0.0) {
                        swapped = true
                        vgs = pol * (vg - vd)
                        vds = -vds
                    }
                    val idVal = if (vgs > vth) {
                        val vov = vgs - vth
                        if (vds < vov) kp * (vov * vds - 0.5 * vds * vds) * (1.0 + 0.02 * vds)
                        else 0.5 * kp * vov * vov * (1.0 + 0.02 * vds)
                    } else 0.0
                    val signedId = (if (swapped) -1.0 else 1.0) * pol * idVal
                    voltage = vd - vs
                    current = signedId
                    power = voltage * current
                    tCurrents["drain"] = signedId
                    tCurrents["source"] = -signedId
                    extra = extra.copy(vgs = vgs, conducting = abs(signedId) > 1e-4)
                }

                ComponentType.N_JFET, ComponentType.P_JFET -> {
                    val isN = comp.type == ComponentType.N_JFET
                    val vp = abs(propDouble(comp, "vp", 3.0))
                    val idss = max(1e-4, propDouble(comp, "idss", 10.0) * 1e-3)
                    val vd = tVoltages["drain"] ?: 0.0
                    val vg = tVoltages["gate"] ?: 0.0
                    val vs = tVoltages["source"] ?: 0.0
                    val pol = if (isN) 1.0 else -1.0
                    val vgs = pol * (vg - vs)
                    val vds = max(0.0, pol * (vd - vs))
                    val factor = 1.0 + vgs / vp
                    val idVal = if (factor > 0.0) {
                        val vp2 = vp * factor
                        if (vds < vp2) (idss / (vp * vp)) * (2.0 * vp2 * vds - vds * vds) else idss * factor * factor
                    } else 0.0
                    val signedId = pol * idVal
                    voltage = vd - vs
                    current = signedId
                    power = voltage * current
                    tCurrents["drain"] = signedId
                    tCurrents["source"] = -signedId
                }

                ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON -> {
                    val closed = propBool(comp, "closed", true)
                    voltage = (tVoltages["p1"] ?: 0.0) - (tVoltages["p2"] ?: 0.0)
                    current = if (closed) voltage / 1e-3 else 0.0
                    power = voltage * current
                    tCurrents["p1"] = current
                    tCurrents["p2"] = -current
                    extra = extra.copy(conducting = closed)
                }

                ComponentType.SPDT_SWITCH -> {
                    val posB = comp.properties["position"] == "B"
                    val vCom = tVoltages["com"] ?: 0.0
                    val vNo = tVoltages["no"] ?: 0.0
                    val vNc = tVoltages["nc"] ?: 0.0
                    val iNo = if (!posB) (vCom - vNo) / 1e-3 else 0.0
                    val iNc = if (posB) (vCom - vNc) / 1e-3 else 0.0
                    voltage = if (!posB) vCom - vNo else vCom - vNc
                    current = iNo + iNc
                    power = abs(voltage * current)
                    tCurrents["com"] = current
                    tCurrents["no"] = -iNo
                    tCurrents["nc"] = -iNc
                }

                ComponentType.RELAY -> {
                    val vCoil = (tVoltages["coil1"] ?: 0.0) - (tVoltages["coil2"] ?: 0.0)
                    val rCoil = max(1.0, getPropSI(comp, "coilResistance", 100.0))
                    val iCoil = vCoil / rCoil
                    val energized = memory.relayEnergized[comp.id] == true
                    val vCom = tVoltages["com"] ?: 0.0
                    val vNo = tVoltages["no"] ?: 0.0
                    val vNc = tVoltages["nc"] ?: 0.0
                    val iNo = if (energized) (vCom - vNo) / 1e-3 else 0.0
                    val iNc = if (!energized) (vCom - vNc) / 1e-3 else 0.0
                    voltage = vCoil
                    current = iCoil
                    power = vCoil * iCoil
                    tCurrents["coil1"] = iCoil
                    tCurrents["coil2"] = -iCoil
                    tCurrents["com"] = iNo + iNc
                    tCurrents["no"] = -iNo
                    tCurrents["nc"] = -iNc
                    extra = extra.copy(coilEnergized = energized)
                }

                ComponentType.FUSE -> {
                    val rating = max(1e-3, getPropSI(comp, "rating", 1.0))
                    val blown = propBool(comp, "blown", false) || (memory.fuseBlown[comp.id] == true)
                    voltage = (tVoltages["p1"] ?: 0.0) - (tVoltages["p2"] ?: 0.0)
                    current = if (blown) 0.0 else voltage / 0.05
                    val tripped = if (!blown && abs(current) > rating * 1.001) {
                        memory.fuseBlown[comp.id] = true
                        true
                    } else blown
                    power = voltage * current
                    tCurrents["p1"] = current
                    tCurrents["p2"] = -current
                    extra = extra.copy(blown = tripped)
                }

                ComponentType.VOLTMETER, ComponentType.DIGITAL_MULTIMETER -> {
                    voltage = (tVoltages["pos"] ?: 0.0) - (tVoltages["neg"] ?: 0.0)
                    current = if (comp.type == ComponentType.DIGITAL_MULTIMETER && comp.properties["measureMode"] == "current") {
                        xPrev[branchIndex[comp.id]!!]
                    } else voltage / 1e7
                    power = voltage * current
                    tCurrents["pos"] = current
                    tCurrents["neg"] = -current
                }

                ComponentType.AMMETER -> {
                    voltage = (tVoltages["pos"] ?: 0.0) - (tVoltages["neg"] ?: 0.0)
                    current = xPrev[branchIndex[comp.id]!!]
                    tCurrents["pos"] = current
                    tCurrents["neg"] = -current
                }

                ComponentType.OHMMETER -> {
                    voltage = (tVoltages["pos"] ?: 0.0) - (tVoltages["neg"] ?: 0.0)
                    current = 0.001
                    tCurrents["pos"] = -0.001
                    tCurrents["neg"] = 0.001
                    extra = extra.copy(ohmReading = max(0.0, voltage / 0.001))
                }

                ComponentType.WATTMETER -> {
                    val iBr = xPrev[branchIndex[comp.id]!!]
                    val vLoad = (tVoltages["out"] ?: 0.0) - (tVoltages["ref"] ?: 0.0)
                    voltage = vLoad
                    current = iBr
                    power = vLoad * iBr
                    tCurrents["in"] = iBr
                    tCurrents["out"] = -iBr
                }

                ComponentType.OSCILLOSCOPE -> {
                    voltage = (tVoltages["ch1"] ?: 0.0) - (tVoltages["ref"] ?: 0.0)
                }

                ComponentType.LOGIC_AND, ComponentType.LOGIC_OR, ComponentType.LOGIC_NOT,
                ComponentType.LOGIC_NAND, ComponentType.LOGIC_NOR, ComponentType.LOGIC_XOR, ComponentType.LOGIC_XNOR -> {
                    val vcc = propDouble(comp, "vcc", 5.0)
                    val vth = propDouble(comp, "threshold", 2.5)
                    val aHigh = (tVoltages["inA"] ?: 0.0) >= vth
                    val bHigh = (tVoltages["inB"] ?: 0.0) >= vth
                    val outHigh = when (comp.type) {
                        ComponentType.LOGIC_AND -> aHigh && bHigh
                        ComponentType.LOGIC_OR -> aHigh || bHigh
                        ComponentType.LOGIC_NOT -> !aHigh
                        ComponentType.LOGIC_NAND -> !(aHigh && bHigh)
                        ComponentType.LOGIC_NOR -> !(aHigh || bHigh)
                        ComponentType.LOGIC_XOR -> aHigh != bHigh
                        ComponentType.LOGIC_XNOR -> aHigh == bHigh
                        else -> false
                    }
                    val vTarget = if (outHigh) vcc else 0.05
                    val vOut = tVoltages["out"] ?: 0.0
                    val iOut = (vTarget - vOut) / 50.0
                    voltage = vOut
                    current = iOut
                    power = abs(vOut * iOut)
                    tCurrents["out"] = -iOut
                    extra = extra.copy(logicOutput = outHigh)
                }

                ComponentType.IC_555 -> {
                    val q = memory.timer555State[comp.id] == true
                    val vOut = tVoltages["out"] ?: 0.0
                    val vVcc = tVoltages["vcc"] ?: 5.0
                    val vGnd = tVoltages["gnd"] ?: 0.0
                    val vTarget = if (q) max(vGnd, vVcc - 0.2) else vGnd + 0.1
                    val iOut = (vTarget - vOut) / 50.0
                    voltage = vOut
                    current = iOut
                    tCurrents["out"] = -iOut
                    extra = extra.copy(logicOutput = q)
                }

                ComponentType.SCR, ComponentType.TRIAC -> {
                    val t1Id = if (comp.type == ComponentType.SCR) "anode" else "mt1"
                    val t2Id = if (comp.type == ComponentType.SCR) "cathode" else "mt2"
                    voltage = (tVoltages[t1Id] ?: 0.0) - (tVoltages[t2Id] ?: 0.0)
                    val latched = memory.scrLatched[comp.id] == true
                    current = if (latched) voltage / 0.2 else 0.0
                    power = voltage * current
                    tCurrents[t1Id] = current
                    tCurrents[t2Id] = -current
                    extra = extra.copy(conducting = latched)
                }

                else -> {}
            }

            for ((tId, cur) in tCurrents) {
                terminalCurrentLeavingNode[terminalKey(comp.id, tId)] = cur
            }

            componentResults[comp.id] = ComponentResult(
                componentId = comp.id,
                refName = comp.refName,
                type = comp.type,
                displayValue = formatComponentDisplayValue(comp),
                voltage = voltage,
                current = current,
                power = power,
                terminalVoltages = tVoltages,
                terminalCurrents = tCurrents,
                extra = extra
            )
        }

        val wireCurrents = computeWireCurrents(topology, wires, terminalCurrentLeavingNode)

        return StepSolveOutput(
            converged = converged,
            iterations = iter,
            nodeVoltages = nodeVoltages,
            solutionVector = xPrev,
            componentResults = componentResults,
            wireCurrents = wireCurrents,
            diodeSmallSignalGd = diodeSmallSignalGd
        )
    }

    private fun computeWireCurrents(
        topology: TopologyGraph,
        wires: List<Wire>,
        terminalCurrentLeavingNode: Map<String, Double>
    ): Map<String, Double> {
        val wireCurrents = mutableMapOf<String, Double>()
        val wiresByNode = mutableMapOf<String, MutableList<Wire>>()

        for (w in wires) {
            val nId = topology.wireToNode[w.id] ?: continue
            wiresByNode.getOrPut(nId) { mutableListOf() }.add(w)
            wireCurrents[w.id] = 0.0
        }

        data class WireEdge(val neighbor: String, val wire: Wire, val dir: Int)

        for (node in topology.nodes) {
            val nodeWires = wiresByNode[node.id] ?: continue
            val adj = mutableMapOf<String, MutableList<WireEdge>>()
            for (w in nodeWires) {
                val k1 = terminalKey(w.from.componentId, w.from.terminalId)
                val k2 = terminalKey(w.to.componentId, w.to.terminalId)
                adj.getOrPut(k1) { mutableListOf() }.add(WireEdge(k2, w, 1))
                adj.getOrPut(k2) { mutableListOf() }.add(WireEdge(k1, w, -1))
            }

            val visited = mutableSetOf<String>()
            fun dfs(u: String): Double {
                visited.add(u)
                var netIn = -(terminalCurrentLeavingNode[u] ?: 0.0)
                for (edge in adj[u].orEmpty()) {
                    if (edge.neighbor !in visited) {
                        val childNet = dfs(edge.neighbor)
                        val flowFromU = -childNet
                        wireCurrents[edge.wire.id] = if (edge.dir == 1) flowFromU else -flowFromU
                        netIn += childNet
                    }
                }
                return netIn
            }

            for (startKey in adj.keys) {
                if (startKey !in visited) dfs(startKey)
            }
        }

        return wireCurrents
    }

    private fun computeOverview(
        components: List<CircuitComponent>,
        wires: List<Wire>,
        topology: TopologyGraph,
        compResults: Map<String, ComponentResult>
    ): CircuitOverviewStats {
        val activeComps = components.filter { it.type != ComponentType.JUNCTION && it.type != ComponentType.GROUND }
        var totalSourceVoltage = 0.0
        var totalSourceCurrent = 0.0
        var totalPowerSupplied = 0.0
        var totalPowerDissipated = 0.0

        for (res in compResults.values) {
            val isSource = res.type in setOf(
                ComponentType.DC_BATTERY, ComponentType.DC_VOLTAGE_SOURCE, ComponentType.AC_VOLTAGE_SOURCE,
                ComponentType.CURRENT_SOURCE, ComponentType.ADJUSTABLE_PSU, ComponentType.FUNCTION_GENERATOR
            )
            if (isSource) {
                totalSourceVoltage += abs(res.voltage)
                if (res.power < 0.0) {
                    totalPowerSupplied += -res.power
                    totalSourceCurrent += abs(res.current)
                } else {
                    totalPowerDissipated += res.power
                }
            } else {
                if (res.power > 0.0) totalPowerDissipated += res.power
            }
        }

        val resistors = activeComps.filter { it.type == ComponentType.RESISTOR }
        var seriesR: Double? = null
        var parallelR: Double? = null
        val eqR: Double? = if (totalSourceCurrent > 1e-9 && totalSourceVoltage > 0.0) {
            totalSourceVoltage / totalSourceCurrent
        } else null

        if (resistors.isNotEmpty()) {
            val rVals = resistors.map { getPropSI(it, "resistance", 100.0) }
            seriesR = rVals.sum()
            val invSum = rVals.sumOf { 1.0 / max(1e-6, it) }
            parallelR = if (invSum > 0.0) 1.0 / invSum else null
        }

        val hint = when {
            resistors.size == 1 -> "Single Load Circuit"
            eqR != null && seriesR != null && abs(eqR - seriesR) / seriesR < 0.05 -> "Series Topology"
            eqR != null && parallelR != null && abs(eqR - parallelR) / max(1e-6, parallelR) < 0.05 -> "Parallel Topology"
            else -> "Mixed Network"
        }

        return CircuitOverviewStats(
            totalSourceVoltage = totalSourceVoltage,
            totalSourceCurrent = totalSourceCurrent,
            equivalentResistance = eqR,
            seriesResistance = seriesR,
            parallelResistance = parallelR,
            totalPowerSupplied = totalPowerSupplied,
            totalPowerDissipated = totalPowerDissipated,
            componentCount = activeComps.size,
            nodeCount = topology.nodes.size,
            wireCount = wires.size,
            topologyHint = hint
        )
    }

    // ======================== PUBLIC SOLVER ENTRY ========================

    fun runSimulation(
        components: List<CircuitComponent>,
        wires: List<Wire>,
        config: SimulationConfig
    ): SimulationResult {
        val topology = TopologyEngine.buildTopology(components, wires)
        val activeComps = components.filter { it.type != ComponentType.JUNCTION && it.type != ComponentType.GROUND }

        if (activeComps.isEmpty() || !topology.hasGround) {
            return SimulationResult(
                mode = config.mode,
                converged = false,
                iterations = 0,
                timestamp = System.currentTimeMillis(),
                errorMessage = if (!topology.hasGround) {
                    "Missing Ground (GND) reference node. Add a Ground symbol before simulating."
                } else {
                    "Add circuit components to run simulation."
                },
                overview = CircuitOverviewStats(
                    0.0, 0.0, null, null, null, 0.0, 0.0,
                    activeComps.size, topology.nodes.size, wires.size, "Incomplete"
                )
            )
        }

        val dcMem = DynamicMemory()
        for (c in activeComps) {
            if (c.type == ComponentType.CAPACITOR || c.type == ComponentType.POLARIZED_CAPACITOR) {
                dcMem.capVoltages[c.id] = propDouble(c, "initialVoltage", 0.0)
            }
            if (c.type == ComponentType.INDUCTOR) {
                dcMem.indCurrents[c.id] = propDouble(c, "initialCurrent", 0.0)
            }
        }

        val dcOut = solveOperatingStep(components, wires, topology, false, 0.0, 0.0, dcMem)
        if (dcOut == null || !dcOut.converged) {
            return SimulationResult(
                mode = config.mode,
                converged = false,
                iterations = dcOut?.iterations ?: 0,
                timestamp = System.currentTimeMillis(),
                errorMessage = "Solver failed to converge (possible singular matrix, short-circuited voltage source, or floating node).",
                overview = computeOverview(components, wires, topology, emptyMap())
            )
        }

        fun buildNodeResults(nodeVoltages: Map<String, Double>): Map<String, NodeResult> {
            val res = mutableMapOf<String, NodeResult>()
            for (n in topology.nodes) {
                val refs = n.terminals.mapNotNull { ep ->
                    components.firstOrNull { it.id == ep.componentId }
                        ?.takeIf { it.type != ComponentType.JUNCTION }
                        ?.refName
                }.distinct()
                res[n.id] = NodeResult(n.id, nodeVoltages[n.id] ?: 0.0, refs, n.terminals)
            }
            return res
        }

        if (config.mode == SimulationMode.DC) {
            return SimulationResult(
                mode = SimulationMode.DC,
                converged = true,
                iterations = dcOut.iterations,
                timestamp = System.currentTimeMillis(),
                nodeResults = buildNodeResults(dcOut.nodeVoltages),
                componentResults = dcOut.componentResults,
                wireCurrents = dcOut.wireCurrents,
                overview = computeOverview(components, wires, topology, dcOut.componentResults)
            )
        }

        if (config.mode == SimulationMode.TRANSIENT) {
            val duration = max(1e-5, config.transientDuration)
            val rawDt = max(1e-7, config.transientStep)
            val steps = (duration / rawDt).roundToInt().coerceIn(40, 320)
            val dt = duration / steps

            val tranMem = DynamicMemory()
            for (c in activeComps) {
                if (c.type == ComponentType.CAPACITOR || c.type == ComponentType.POLARIZED_CAPACITOR) {
                    tranMem.capVoltages[c.id] = propDouble(c, "initialVoltage", 0.0)
                }
                if (c.type == ComponentType.INDUCTOR) {
                    tranMem.indCurrents[c.id] = propDouble(c, "initialCurrent", 0.0)
                }
            }

            val samples = mutableListOf<TransientSample>()
            var lastStepOut = dcOut
            var prevGuess = dcOut.solutionVector

            for (k in 0..steps) {
                val t = k * dt
                val stepOut = solveOperatingStep(
                    components, wires, topology, true, t, if (k == 0) dt * 0.1 else dt,
                    tranMem, prevGuess, 35
                ) ?: break
                lastStepOut = stepOut
                prevGuess = stepOut.solutionVector

                samples.add(
                    TransientSample(
                        time = t,
                        nodeVoltages = stepOut.nodeVoltages.toMap(),
                        componentVoltages = stepOut.componentResults.mapValues { it.value.voltage },
                        componentCurrents = stepOut.componentResults.mapValues { it.value.current },
                        componentPowers = stepOut.componentResults.mapValues { it.value.power }
                    )
                )
            }

            return SimulationResult(
                mode = SimulationMode.TRANSIENT,
                converged = true,
                iterations = lastStepOut.iterations,
                timestamp = System.currentTimeMillis(),
                nodeResults = buildNodeResults(lastStepOut.nodeVoltages),
                componentResults = lastStepOut.componentResults,
                wireCurrents = lastStepOut.wireCurrents,
                overview = computeOverview(components, wires, topology, lastStepOut.componentResults),
                transientSamples = samples
            )
        }

        // AC FREQUENCY SWEEP
        val fStart = max(0.1, config.acStartFreq)
        val fStop = max(fStart * 2.0, config.acStopFreq)
        val ppd = config.acPointsPerDecade.coerceIn(5, 40)
        val totalPts = (log10(fStop / fStart) * ppd).roundToInt().coerceIn(15, 180)

        val nodeIndex = mutableMapOf<String, Int>()
        var numNodes = 0
        for (n in topology.nodes) {
            if (!n.isGround) nodeIndex[n.id] = numNodes++
        }

        val branchIndex = mutableMapOf<String, Int>()
        var numBranches = 0
        for (comp in activeComps) {
            if (comp.type in setOf(
                    ComponentType.DC_BATTERY, ComponentType.DC_VOLTAGE_SOURCE, ComponentType.AC_VOLTAGE_SOURCE,
                    ComponentType.ADJUSTABLE_PSU, ComponentType.FUNCTION_GENERATOR, ComponentType.AMMETER,
                    ComponentType.INDUCTOR, ComponentType.WATTMETER
                )
            ) {
                branchIndex[comp.id] = numNodes + numBranches++
            } else if (comp.type == ComponentType.TRANSFORMER) {
                branchIndex[comp.id] = numNodes + numBranches
                numBranches += 2
            }
        }

        val dim = numNodes + numBranches
        val acPoints = mutableListOf<ACFrequencyPoint>()

        fun getNodeIdx(compId: String, termId: String): Int {
            val nId = topology.terminalToNode[terminalKey(compId, termId)] ?: return -1
            if (nId == "0") return -1
            return nodeIndex[nId] ?: -1
        }

        val acSrc = activeComps.firstOrNull {
            it.type == ComponentType.AC_VOLTAGE_SOURCE || it.type == ComponentType.FUNCTION_GENERATOR
        }
        val refAmp = if (acSrc != null) max(1e-6, getPropSI(acSrc, "amplitude", 10.0)) else 1.0

        for (i in 0..totalPts) {
            val freq = fStart * (fStop / fStart).pow(i.toDouble() / totalPts)
            val omega = 2.0 * PI * freq
            val A = Array(dim) { Array(dim) { Complex() } }
            val z = Array(dim) { Complex() }

            for (r in 0 until numNodes) {
                A[r][r] = A[r][r] + Complex(1e-11, 0.0)
            }

            fun stampCY(a: Int, b: Int, y: Complex) {
                if (a >= 0) A[a][a] = A[a][a] + y
                if (b >= 0) A[b][b] = A[b][b] + y
                if (a >= 0 && b >= 0) {
                    A[a][b] = A[a][b] - y
                    A[b][a] = A[b][a] - y
                }
            }

            for (comp in activeComps) {
                val def = ComponentCatalog.definitions[comp.type] ?: continue
                when (comp.type) {
                    ComponentType.AC_VOLTAGE_SOURCE, ComponentType.FUNCTION_GENERATOR -> {
                        val amp = getPropSI(comp, "amplitude", 10.0)
                        val phaseRad = Math.toRadians(propDouble(comp, "phase", 0.0))
                        val p = getNodeIdx(comp.id, "pos")
                        val n = getNodeIdx(comp.id, "neg")
                        val br = branchIndex[comp.id]!!
                        if (p >= 0) { A[p][br].re += 1.0; A[br][p].re += 1.0 }
                        if (n >= 0) { A[n][br].re -= 1.0; A[br][n].re -= 1.0 }
                        z[br] = Complex(amp * cos(phaseRad), amp * sin(phaseRad))
                    }
                    ComponentType.DC_BATTERY, ComponentType.DC_VOLTAGE_SOURCE, ComponentType.ADJUSTABLE_PSU -> {
                        val p = getNodeIdx(comp.id, "pos")
                        val n = getNodeIdx(comp.id, "neg")
                        val br = branchIndex[comp.id]!!
                        val rInt = getPropSI(comp, "internalResistance", 0.0)
                        if (p >= 0) { A[p][br].re += 1.0; A[br][p].re += 1.0 }
                        if (n >= 0) { A[n][br].re -= 1.0; A[br][n].re -= 1.0 }
                        A[br][br].re -= rInt
                    }
                    ComponentType.RESISTOR, ComponentType.VARIABLE_RESISTOR -> {
                        val rMax = max(1e-4, getPropSI(comp, "resistance", 100.0))
                        val r = if (comp.type == ComponentType.VARIABLE_RESISTOR) {
                            rMax * max(0.01, propDouble(comp, "wiper", 50.0) / 100.0)
                        } else rMax
                        stampCY(getNodeIdx(comp.id, "p1"), getNodeIdx(comp.id, "p2"), Complex(1.0 / r, 0.0))
                    }
                    ComponentType.POTENTIOMETER -> {
                        val rTotal = max(1e-2, getPropSI(comp, "resistance", 10000.0))
                        val wFrac = (propDouble(comp, "wiper", 50.0) / 100.0).coerceIn(0.01, 0.99)
                        val a = getNodeIdx(comp.id, "p1")
                        val w = getNodeIdx(comp.id, "wiper")
                        val b = getNodeIdx(comp.id, "p2")
                        stampCY(a, w, Complex(1.0 / (rTotal * wFrac), 0.0))
                        stampCY(w, b, Complex(1.0 / (rTotal * (1.0 - wFrac)), 0.0))
                    }
                    ComponentType.CAPACITOR, ComponentType.POLARIZED_CAPACITOR -> {
                        val c = max(1e-15, getPropSI(comp, "capacitance", 100e-6))
                        stampCY(
                            getNodeIdx(comp.id, def.terminals[0].id),
                            getNodeIdx(comp.id, def.terminals[1].id),
                            Complex(0.0, omega * c)
                        )
                    }
                    ComponentType.INDUCTOR -> {
                        val l = max(1e-12, getPropSI(comp, "inductance", 10e-3))
                        val rDcr = max(1e-4, getPropSI(comp, "seriesResistance", 0.1))
                        val a = getNodeIdx(comp.id, "p1")
                        val b = getNodeIdx(comp.id, "p2")
                        val br = branchIndex[comp.id]!!
                        if (a >= 0) { A[a][br].re += 1.0; A[br][a].re += 1.0 }
                        if (b >= 0) { A[b][br].re -= 1.0; A[br][b].re -= 1.0 }
                        A[br][br] = A[br][br] - Complex(rDcr, omega * l)
                    }
                    ComponentType.DIODE, ComponentType.LED, ComponentType.SCHOTTKY_DIODE, ComponentType.ZENER_DIODE -> {
                        val gd = dcOut.diodeSmallSignalGd[comp.id] ?: 1e-6
                        stampCY(getNodeIdx(comp.id, "anode"), getNodeIdx(comp.id, "cathode"), Complex(gd, 0.0))
                    }
                    ComponentType.SPST_SWITCH, ComponentType.TOGGLE_SWITCH, ComponentType.PUSH_BUTTON -> {
                        val closed = propBool(comp, "closed", true)
                        stampCY(getNodeIdx(comp.id, "p1"), getNodeIdx(comp.id, "p2"), Complex(if (closed) 1000.0 else 1e-11, 0.0))
                    }
                    ComponentType.VOLTMETER, ComponentType.OSCILLOSCOPE -> {
                        stampCY(
                            getNodeIdx(comp.id, def.terminals[0].id),
                            getNodeIdx(comp.id, def.terminals[1].id),
                            Complex(1e-7, 0.0)
                        )
                    }
                    ComponentType.AMMETER -> {
                        val p = getNodeIdx(comp.id, "pos")
                        val n = getNodeIdx(comp.id, "neg")
                        val br = branchIndex[comp.id]!!
                        if (p >= 0) { A[p][br].re += 1.0; A[br][p].re += 1.0 }
                        if (n >= 0) { A[n][br].re -= 1.0; A[br][n].re -= 1.0 }
                    }
                    else -> {}
                }
            }

            val x = solveComplexSystem(A, z) ?: continue
            val nodeMags = mutableMapOf("0" to 0.0)
            val nodePhases = mutableMapOf("0" to 0.0)
            val nodeDb = mutableMapOf("0" to -120.0)

            for ((nId, idx) in nodeIndex) {
                val cv = x[idx]
                val mag = cv.absVal()
                nodeMags[nId] = mag
                nodePhases[nId] = Math.toDegrees(atan2(cv.im, cv.re))
                nodeDb[nId] = 20.0 * log10(max(1e-9, mag / refAmp))
            }

            acPoints.add(
                ACFrequencyPoint(
                    frequency = freq,
                    nodeMagnitudes = nodeMags,
                    nodePhasesDeg = nodePhases,
                    nodeGainDb = nodeDb,
                    componentCurrentMag = emptyMap(),
                    componentCurrentPhaseDeg = emptyMap()
                )
            )
        }

        return SimulationResult(
            mode = SimulationMode.AC,
            converged = true,
            iterations = dcOut.iterations,
            timestamp = System.currentTimeMillis(),
            nodeResults = buildNodeResults(dcOut.nodeVoltages),
            componentResults = dcOut.componentResults,
            wireCurrents = dcOut.wireCurrents,
            overview = computeOverview(components, wires, topology, dcOut.componentResults),
            acPoints = acPoints
        )
    }
}

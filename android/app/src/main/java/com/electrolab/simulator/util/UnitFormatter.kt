package com.electrolab.simulator.util

import com.electrolab.simulator.model.UnitOption
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

object UnitFormatter {

    val RESISTANCE_UNITS = listOf(
        UnitOption("mΩ", 1e-3),
        UnitOption("Ω", 1.0),
        UnitOption("kΩ", 1e3),
        UnitOption("MΩ", 1e6)
    )

    val CAPACITANCE_UNITS = listOf(
        UnitOption("pF", 1e-12),
        UnitOption("nF", 1e-9),
        UnitOption("µF", 1e-6),
        UnitOption("mF", 1e-3)
    )

    val INDUCTANCE_UNITS = listOf(
        UnitOption("µH", 1e-6),
        UnitOption("mH", 1e-3),
        UnitOption("H", 1.0)
    )

    val VOLTAGE_UNITS = listOf(
        UnitOption("mV", 1e-3),
        UnitOption("V", 1.0),
        UnitOption("kV", 1e3)
    )

    val CURRENT_UNITS = listOf(
        UnitOption("µA", 1e-6),
        UnitOption("mA", 1e-3),
        UnitOption("A", 1.0)
    )

    val FREQUENCY_UNITS = listOf(
        UnitOption("Hz", 1.0),
        UnitOption("kHz", 1e3),
        UnitOption("MHz", 1e6)
    )

    fun getUnitMultiplier(unitLabel: String?, unitOptions: List<UnitOption>?): Double {
        if (unitLabel == null || unitOptions == null) return 1.0
        return unitOptions.firstOrNull { it.label == unitLabel }?.multiplier ?: 1.0
    }

    fun getSIValue(
        value: Any?,
        unitLabel: String?,
        unitOptions: List<UnitOption>?,
        fallback: Double = 0.0
    ): Double {
        val num = when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: fallback
            else -> fallback
        }
        if (!num.isFinite()) return fallback
        return num * getUnitMultiplier(unitLabel, unitOptions)
    }

    fun formatSI(value: Double, unit: String, decimals: Int = 2): String {
        if (!value.isFinite()) return "— $unit"
        val a = abs(value)
        if (a == 0.0) return "0 $unit"
        val fmt = "%.${decimals}f"
        return when {
            a >= 1e9 -> "${String.format(Locale.US, fmt, value / 1e9)} G$unit"
            a >= 1e6 -> "${String.format(Locale.US, fmt, value / 1e6)} M$unit"
            a >= 1e3 -> "${String.format(Locale.US, fmt, value / 1e3)} k$unit"
            a >= 1.0 -> {
                val d = if (a >= 100.0) 1 else decimals
                "${String.format(Locale.US, "%.${d}f", value)} $unit"
            }
            a >= 1e-3 -> "${String.format(Locale.US, fmt, value * 1e3)} m$unit"
            a >= 1e-6 -> "${String.format(Locale.US, fmt, value * 1e6)} µ$unit"
            a >= 1e-9 -> "${String.format(Locale.US, fmt, value * 1e9)} n$unit"
            a >= 1e-12 -> "${String.format(Locale.US, fmt, value * 1e12)} p$unit"
            else -> "${String.format(Locale.US, "%.2e", value)} $unit"
        }
    }

    fun formatVoltage(v: Double): String = formatSI(v, "V", 2)
    fun formatCurrent(a: Double): String = formatSI(a, "A", 2)
    fun formatPower(w: Double): String = formatSI(w, "W", 2)
    fun formatResistance(r: Double): String = formatSI(r, "Ω", 2)
    fun formatFrequency(f: Double): String = formatSI(f, "Hz", 2)
    fun formatTime(t: Double): String = formatSI(t, "s", 2)

    fun snapToGrid(value: Float, gridSize: Float = 20f): Float =
        round(value / gridSize) * gridSize
}

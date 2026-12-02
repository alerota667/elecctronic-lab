package com.electrolab.simulator.util

import com.electrolab.simulator.data.ComponentCatalog
import com.electrolab.simulator.model.CircuitComponent
import com.electrolab.simulator.model.ComponentType
import com.electrolab.simulator.model.PointF2
import com.electrolab.simulator.model.TerminalDef
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin

object Geometry {
    const val GRID_SIZE = 20f

    fun transformPoint(
        dx: Float,
        dy: Float,
        rotation: Int,
        flipX: Boolean = false,
        flipY: Boolean = false
    ): PointF2 {
        val sx = if (flipX) -dx else dx
        val sy = if (flipY) -dy else dy
        val rad = Math.toRadians((rotation % 360).toDouble())
        val c = round(cos(rad)).toFloat()
        val s = round(sin(rad)).toFloat()
        return PointF2(
            x = sx * c - sy * s,
            y = sx * s + sy * c
        )
    }

    fun getTerminalWorldPosition(comp: CircuitComponent, terminalId: String): PointF2 {
        val def = ComponentCatalog.definitions[comp.type] ?: return PointF2(comp.x, comp.y)
        val term = def.terminals.firstOrNull { it.id == terminalId } ?: return PointF2(comp.x, comp.y)
        val off = transformPoint(term.dx, term.dy, comp.rotation, comp.flipX, comp.flipY)
        return PointF2(comp.x + off.x, comp.y + off.y)
    }

    data class WorldTerminal(
        val terminal: TerminalDef,
        val worldX: Float,
        val worldY: Float
    )

    fun getAllTerminalsWorld(comp: CircuitComponent): List<WorldTerminal> {
        val def = ComponentCatalog.definitions[comp.type] ?: return emptyList()
        return def.terminals.map { t ->
            val off = transformPoint(t.dx, t.dy, comp.rotation, comp.flipX, comp.flipY)
            WorldTerminal(t, comp.x + off.x, comp.y + off.y)
        }
    }

    fun getDefaultProperties(type: ComponentType): Pair<Map<String, Any>, Map<String, String>> {
        val def = ComponentCatalog.definitions[type] ?: return emptyMap<String, Any>() to emptyMap()
        val props = mutableMapOf<String, Any>()
        val units = mutableMapOf<String, String>()
        for (p in def.properties) {
            props[p.key] = p.defaultValue
            if (p.defaultUnit != null) {
                units[p.key] = p.defaultUnit
            }
        }
        return props to units
    }

    fun getNextRefName(type: ComponentType, existing: List<CircuitComponent>): String {
        val prefix = ComponentCatalog.definitions[type]?.refPrefix ?: "X"
        val used = mutableSetOf<Int>()
        val regex = Regex("^${Regex.escape(prefix)}(\\d+)$")
        for (c in existing) {
            val m = regex.matchEntire(c.refName)
            if (m != null) {
                m.groupValues[1].toIntOrNull()?.let { used.add(it) }
            }
        }
        var idx = 1
        while (idx in used) idx++
        return "$prefix$idx"
    }

    fun createComponentInstance(
        type: ComponentType,
        x: Float,
        y: Float,
        existing: List<CircuitComponent>,
        idOverride: String? = null
    ): CircuitComponent {
        val (props, units) = getDefaultProperties(type)
        return CircuitComponent(
            id = idOverride ?: "comp_${UUID.randomUUID().toString().take(8)}",
            type = type,
            refName = getNextRefName(type, existing),
            x = x,
            y = y,
            rotation = 0,
            flipX = false,
            flipY = false,
            properties = props,
            units = units
        )
    }

    fun buildOrthogonalWirePath(
        p1: PointF2,
        p2: PointF2,
        waypoints: List<PointF2> = emptyList()
    ): List<PointF2> {
        if (waypoints.isNotEmpty()) {
            return listOf(p1) + waypoints + listOf(p2)
        }
        if (abs(p1.x - p2.x) < 1f || abs(p1.y - p2.y) < 1f) {
            return listOf(p1, p2)
        }
        val midX = round(((p1.x + p2.x) / 2f) / GRID_SIZE) * GRID_SIZE
        return listOf(
            p1,
            PointF2(midX, p1.y),
            PointF2(midX, p2.y),
            p2
        )
    }

    fun pointToSegmentDistance(p: PointF2, a: PointF2, b: PointF2): Pair<Float, PointF2> {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq == 0f) {
            return hypot(p.x - a.x, p.y - a.y) to a
        }
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val closest = PointF2(a.x + t * dx, a.y + t * dy)
        return hypot(p.x - closest.x, p.y - closest.y) to closest
    }
}

package com.electrolab.simulator.data

import android.content.Context
import com.electrolab.simulator.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ProjectStorage {

    private const val PROJECTS_FILE = "electrolab_projects.json"
    private const val ACTIVE_FILE = "electrolab_active.json"

    private fun serializeDoc(doc: CircuitDocument): JSONObject {
        val obj = JSONObject()
        obj.put("id", doc.id)
        obj.put("name", doc.name)
        obj.put("description", doc.description)
        obj.put("updatedAt", doc.updatedAt)

        val compsArr = JSONArray()
        for (c in doc.components) {
            val cObj = JSONObject()
            cObj.put("id", c.id)
            cObj.put("type", c.type.wireName)
            cObj.put("refName", c.refName)
            cObj.put("x", c.x.toDouble())
            cObj.put("y", c.y.toDouble())
            cObj.put("rotation", c.rotation)
            cObj.put("flipX", c.flipX)
            cObj.put("flipY", c.flipY)

            val propsObj = JSONObject()
            for ((k, v) in c.properties) {
                propsObj.put(k, v)
            }
            cObj.put("properties", propsObj)

            val unitsObj = JSONObject()
            for ((k, v) in c.units) {
                unitsObj.put(k, v)
            }
            cObj.put("units", unitsObj)
            compsArr.put(cObj)
        }
        obj.put("components", compsArr)

        val wiresArr = JSONArray()
        for (w in doc.wires) {
            val wObj = JSONObject()
            wObj.put("id", w.id)
            wObj.put("fromComp", w.from.componentId)
            wObj.put("fromTerm", w.from.terminalId)
            wObj.put("toComp", w.to.componentId)
            wObj.put("toTerm", w.to.terminalId)
            val wpArr = JSONArray()
            for (pt in w.waypoints) {
                wpArr.put(JSONObject().apply {
                    put("x", pt.x.toDouble())
                    put("y", pt.y.toDouble())
                })
            }
            wObj.put("waypoints", wpArr)
            wiresArr.put(wObj)
        }
        obj.put("wires", wiresArr)

        val lblArr = JSONArray()
        for (l in doc.labels) {
            lblArr.put(JSONObject().apply {
                put("id", l.id)
                put("x", l.x.toDouble())
                put("y", l.y.toDouble())
                put("text", l.text)
            })
        }
        obj.put("labels", lblArr)
        return obj
    }

    private fun deserializeDoc(obj: JSONObject): CircuitDocument? {
        return try {
            val comps = mutableListOf<CircuitComponent>()
            val compsArr = obj.optJSONArray("components") ?: JSONArray()
            for (i in 0 until compsArr.length()) {
                val cObj = compsArr.getJSONObject(i)
                val type = ComponentType.fromWireName(cObj.getString("type")) ?: continue
                val propsObj = cObj.optJSONObject("properties") ?: JSONObject()
                val props = mutableMapOf<String, Any>()
                for (k in propsObj.keys()) {
                    props[k] = propsObj.get(k)
                }
                val unitsObj = cObj.optJSONObject("units") ?: JSONObject()
                val units = mutableMapOf<String, String>()
                for (k in unitsObj.keys()) {
                    units[k] = unitsObj.getString(k)
                }
                comps.add(
                    CircuitComponent(
                        id = cObj.getString("id"),
                        type = type,
                        refName = cObj.getString("refName"),
                        x = cObj.getDouble("x").toFloat(),
                        y = cObj.getDouble("y").toFloat(),
                        rotation = cObj.optInt("rotation", 0),
                        flipX = cObj.optBoolean("flipX", false),
                        flipY = cObj.optBoolean("flipY", false),
                        properties = props,
                        units = units
                    )
                )
            }

            val wires = mutableListOf<Wire>()
            val wiresArr = obj.optJSONArray("wires") ?: JSONArray()
            for (i in 0 until wiresArr.length()) {
                val wObj = wiresArr.getJSONObject(i)
                val wpArr = wObj.optJSONArray("waypoints") ?: JSONArray()
                val wps = mutableListOf<PointF2>()
                for (j in 0 until wpArr.length()) {
                    val p = wpArr.getJSONObject(j)
                    wps.add(PointF2(p.getDouble("x").toFloat(), p.getDouble("y").toFloat()))
                }
                wires.add(
                    Wire(
                        id = wObj.getString("id"),
                        from = WireEndpoint(wObj.getString("fromComp"), wObj.getString("fromTerm")),
                        to = WireEndpoint(wObj.getString("toComp"), wObj.getString("toTerm")),
                        waypoints = wps
                    )
                )
            }

            val labels = mutableListOf<TextLabel>()
            val lblArr = obj.optJSONArray("labels") ?: JSONArray()
            for (i in 0 until lblArr.length()) {
                val lObj = lblArr.getJSONObject(i)
                labels.add(
                    TextLabel(
                        id = lObj.getString("id"),
                        x = lObj.getDouble("x").toFloat(),
                        y = lObj.getDouble("y").toFloat(),
                        text = lObj.getString("text")
                    )
                )
            }

            CircuitDocument(
                id = obj.getString("id"),
                name = obj.getString("name"),
                description = obj.optString("description", ""),
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                components = comps,
                wires = wires,
                labels = labels
            )
        } catch (_: Exception) {
            null
        }
    }

    fun loadSavedProjects(context: Context): List<CircuitDocument> {
        return try {
            val file = File(context.filesDir, PROJECTS_FILE)
            if (!file.exists()) return emptyList()
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { deserializeDoc(arr.getJSONObject(it)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveProjectsList(context: Context, projects: List<CircuitDocument>) {
        try {
            val arr = JSONArray()
            for (p in projects) arr.put(serializeDoc(p))
            File(context.filesDir, PROJECTS_FILE).writeText(arr.toString())
        } catch (_: Exception) {
        }
    }

    fun upsertProject(context: Context, doc: CircuitDocument): List<CircuitDocument> {
        val existing = loadSavedProjects(context)
        val updated = doc.copy(updatedAt = System.currentTimeMillis())
        val idx = existing.indexOfFirst { it.id == doc.id }
        val next = if (idx >= 0) {
            existing.mapIndexed { i, item -> if (i == idx) updated else item }
        } else {
            listOf(updated) + existing
        }
        saveProjectsList(context, next)
        saveActiveWorkspace(context, updated)
        return next
    }

    fun deleteProject(context: Context, id: String): List<CircuitDocument> {
        val next = loadSavedProjects(context).filter { it.id != id }
        saveProjectsList(context, next)
        return next
    }

    fun loadActiveWorkspace(context: Context): CircuitDocument? {
        return try {
            val file = File(context.filesDir, ACTIVE_FILE)
            if (!file.exists()) return null
            deserializeDoc(JSONObject(file.readText()))
        } catch (_: Exception) {
            null
        }
    }

    fun saveActiveWorkspace(context: Context, doc: CircuitDocument) {
        try {
            File(context.filesDir, ACTIVE_FILE).writeText(serializeDoc(doc).toString())
        } catch (_: Exception) {
        }
    }
}

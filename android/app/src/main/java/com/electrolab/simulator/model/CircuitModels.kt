package com.electrolab.simulator.model

enum class ComponentCategory(val label: String) {
    POWER("Power Sources"),
    PASSIVE("Passive Components"),
    SEMICONDUCTOR("Semiconductors"),
    SWITCHING("Switches & Protection"),
    INSTRUMENT("Instruments"),
    DIGITAL("Digital & ICs")
}

enum class ComponentType(val wireName: String) {
    // Power Sources
    DC_BATTERY("dc_battery"),
    DC_VOLTAGE_SOURCE("dc_voltage_source"),
    AC_VOLTAGE_SOURCE("ac_voltage_source"),
    CURRENT_SOURCE("current_source"),
    ADJUSTABLE_PSU("adjustable_psu"),
    GROUND("ground"),

    // Passive Components
    RESISTOR("resistor"),
    VARIABLE_RESISTOR("variable_resistor"),
    POTENTIOMETER("potentiometer"),
    CAPACITOR("capacitor"),
    POLARIZED_CAPACITOR("polarized_capacitor"),
    INDUCTOR("inductor"),
    TRANSFORMER("transformer"),

    // Semiconductor Components
    DIODE("diode"),
    ZENER_DIODE("zener_diode"),
    LED("led"),
    SCHOTTKY_DIODE("schottky_diode"),
    BRIDGE_RECTIFIER("bridge_rectifier"),
    NPN_TRANSISTOR("npn_transistor"),
    PNP_TRANSISTOR("pnp_transistor"),
    N_MOSFET("n_mosfet"),
    P_MOSFET("p_mosfet"),
    N_JFET("n_jfet"),
    P_JFET("p_jfet"),
    SCR("scr"),
    TRIAC("triac"),

    // Switching Components
    SPST_SWITCH("spst_switch"),
    SPDT_SWITCH("spdt_switch"),
    PUSH_BUTTON("push_button"),
    RELAY("relay"),
    TOGGLE_SWITCH("toggle_switch"),
    FUSE("fuse"),

    // Measurement Instruments
    DIGITAL_MULTIMETER("digital_multimeter"),
    VOLTMETER("voltmeter"),
    AMMETER("ammeter"),
    OHMMETER("ohmmeter"),
    OSCILLOSCOPE("oscilloscope"),
    WATTMETER("wattmeter"),
    FUNCTION_GENERATOR("function_generator"),

    // Digital Electronics
    LOGIC_AND("logic_and"),
    LOGIC_OR("logic_or"),
    LOGIC_NOT("logic_not"),
    LOGIC_NAND("logic_nand"),
    LOGIC_NOR("logic_nor"),
    LOGIC_XOR("logic_xor"),
    LOGIC_XNOR("logic_xnor"),
    IC_555("ic_555"),

    // Structural
    JUNCTION("junction");

    companion object {
        fun fromWireName(name: String): ComponentType? =
            entries.firstOrNull { it.wireName == name }
    }
}

data class TerminalDef(
    val id: String,
    val label: String,
    val dx: Float,
    val dy: Float,
    val polarity: String = "none"
)

enum class PropertyFieldType {
    NUMBER,
    SELECT,
    BOOLEAN,
    SLIDER
}

data class UnitOption(
    val label: String,
    val multiplier: Double
)

data class SelectOption(
    val value: String,
    val label: String
)

data class PropertySchema(
    val key: String,
    val label: String,
    val type: PropertyFieldType,
    val unitOptions: List<UnitOption>? = null,
    val options: List<SelectOption>? = null,
    val min: Double? = null,
    val max: Double? = null,
    val step: Double = 1.0,
    val defaultValue: Any,
    val defaultUnit: String? = null
)

data class ComponentDefinition(
    val type: ComponentType,
    val name: String,
    val shortName: String,
    val category: ComponentCategory,
    val refPrefix: String,
    val description: String,
    val terminals: List<TerminalDef>,
    val properties: List<PropertySchema>,
    val width: Float,
    val height: Float
)

data class CircuitComponent(
    val id: String,
    val type: ComponentType,
    val refName: String,
    val x: Float,
    val y: Float,
    val rotation: Int = 0,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val properties: Map<String, Any> = emptyMap(),
    val units: Map<String, String> = emptyMap()
)

data class WireEndpoint(
    val componentId: String,
    val terminalId: String
)

data class PointF2(
    val x: Float,
    val y: Float
)

data class Wire(
    val id: String,
    val from: WireEndpoint,
    val to: WireEndpoint,
    val waypoints: List<PointF2> = emptyList()
)

data class TextLabel(
    val id: String,
    val x: Float,
    val y: Float,
    val text: String
)

data class CircuitDocument(
    val id: String,
    val name: String,
    val description: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val components: List<CircuitComponent> = emptyList(),
    val wires: List<Wire> = emptyList(),
    val labels: List<TextLabel> = emptyList()
)

enum class EditorTool {
    SELECT,
    PAN,
    WIRE,
    RESISTOR,
    BATTERY,
    GROUND,
    COMPONENT,
    DELETE,
    ROTATE,
    TEXT,
    MEASURE
}

enum class SimulationMode(val label: String) {
    DC("DC"),
    TRANSIENT("Transient"),
    AC("AC Sweep")
}

data class SimulationConfig(
    val mode: SimulationMode = SimulationMode.DC,
    val transientDuration: Double = 0.05,
    val transientStep: Double = 0.0002,
    val acStartFreq: Double = 1.0,
    val acStopFreq: Double = 100000.0,
    val acPointsPerDecade: Int = 15,
    val speedMultiplier: Float = 1f
)

data class ElectricalNode(
    val id: String,
    val isGround: Boolean,
    val terminals: List<WireEndpoint>
)

data class ComponentExtraResult(
    val conducting: Boolean = false,
    val ledBrightness: Double = 0.0,
    val blown: Boolean = false,
    val coilEnergized: Boolean = false,
    val vgs: Double = 0.0,
    val vbe: Double = 0.0,
    val logicOutput: Boolean = false,
    val ohmReading: Double? = null
)

data class ComponentResult(
    val componentId: String,
    val refName: String,
    val type: ComponentType,
    val displayValue: String,
    val voltage: Double,
    val current: Double,
    val power: Double,
    val terminalVoltages: Map<String, Double>,
    val terminalCurrents: Map<String, Double>,
    val extra: ComponentExtraResult = ComponentExtraResult()
)

data class NodeResult(
    val nodeId: String,
    val voltage: Double,
    val connectedRefs: List<String>,
    val terminals: List<WireEndpoint>
)

data class TransientSample(
    val time: Double,
    val nodeVoltages: Map<String, Double>,
    val componentVoltages: Map<String, Double>,
    val componentCurrents: Map<String, Double>,
    val componentPowers: Map<String, Double>
)

data class ACFrequencyPoint(
    val frequency: Double,
    val nodeMagnitudes: Map<String, Double>,
    val nodePhasesDeg: Map<String, Double>,
    val nodeGainDb: Map<String, Double>,
    val componentCurrentMag: Map<String, Double>,
    val componentCurrentPhaseDeg: Map<String, Double>
)

data class CircuitOverviewStats(
    val totalSourceVoltage: Double,
    val totalSourceCurrent: Double,
    val equivalentResistance: Double?,
    val seriesResistance: Double?,
    val parallelResistance: Double?,
    val totalPowerSupplied: Double,
    val totalPowerDissipated: Double,
    val componentCount: Int,
    val nodeCount: Int,
    val wireCount: Int,
    val topologyHint: String
)

data class SimulationResult(
    val mode: SimulationMode,
    val converged: Boolean,
    val iterations: Int,
    val timestamp: Long,
    val errorMessage: String? = null,
    val nodeResults: Map<String, NodeResult> = emptyMap(),
    val componentResults: Map<String, ComponentResult> = emptyMap(),
    val wireCurrents: Map<String, Double> = emptyMap(),
    val overview: CircuitOverviewStats,
    val transientSamples: List<TransientSample> = emptyList(),
    val acPoints: List<ACFrequencyPoint> = emptyList()
)

enum class DiagnosticSeverity {
    ERROR,
    WARNING,
    INFO
}

data class DiagnosticIssue(
    val id: String,
    val severity: DiagnosticSeverity,
    val title: String,
    val whatIsWrong: String,
    val whereItIs: String,
    val howToFix: String,
    val componentIds: List<String> = emptyList(),
    val nodeIds: List<String> = emptyList(),
    val quickFixAddGround: Boolean = false
)

data class OverlayVisibility(
    val nodeVoltages: Boolean = true,
    val branchCurrents: Boolean = true,
    val powerValues: Boolean = true,
    val polarityMarkers: Boolean = true,
    val currentAnimation: Boolean = true
)

data class KeyFormula(
    val name: String,
    val formula: String,
    val note: String
)

data class LearningExample(
    val id: String,
    val number: Int,
    val title: String,
    val category: String,
    val difficulty: String,
    val summary: String,
    val howItWorks: List<String>,
    val currentFlow: String,
    val keyFormulas: List<KeyFormula>,
    val expectedObservations: List<String>,
    val recommendedMode: SimulationMode,
    val recommendedDuration: Double = 0.05,
    val recommendedStep: Double = 0.0002,
    val circuit: CircuitDocument
)

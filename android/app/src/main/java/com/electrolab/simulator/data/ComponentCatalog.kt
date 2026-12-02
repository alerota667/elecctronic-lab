package com.electrolab.simulator.data

import com.electrolab.simulator.model.*
import com.electrolab.simulator.util.UnitFormatter

object ComponentCatalog {

    val libraryCategories: List<ComponentCategory> = listOf(
        ComponentCategory.POWER,
        ComponentCategory.PASSIVE,
        ComponentCategory.SEMICONDUCTOR,
        ComponentCategory.SWITCHING,
        ComponentCategory.INSTRUMENT,
        ComponentCategory.DIGITAL
    )

    val definitions: Map<ComponentType, ComponentDefinition> = listOf(
        // ======================== POWER SOURCES ========================
        ComponentDefinition(
            type = ComponentType.DC_BATTERY,
            name = "DC Battery",
            shortName = "Battery",
            category = ComponentCategory.POWER,
            refPrefix = "B",
            description = "Electrochemical DC cell with configurable voltage, internal resistance, and polarity.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("pos", "+", -40f, 0f, "+"),
                TerminalDef("neg", "-", 40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema("voltage", "Voltage", PropertyFieldType.NUMBER, UnitFormatter.VOLTAGE_UNITS, min = 0.0, step = 0.5, defaultValue = 12.0, defaultUnit = "V"),
                PropertySchema("internalResistance", "Internal Resistance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 0.0, step = 0.1, defaultValue = 0.1, defaultUnit = "Ω"),
                PropertySchema(
                    "polarity", "Polarity", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("normal", "Positive (+ Left / - Right)"),
                        SelectOption("reversed", "Reversed (- Left / + Right)")
                    ),
                    defaultValue = "normal"
                )
            )
        ),
        ComponentDefinition(
            type = ComponentType.DC_VOLTAGE_SOURCE,
            name = "DC Voltage Source",
            shortName = "DC Source",
            category = ComponentCategory.POWER,
            refPrefix = "V",
            description = "Ideal regulated DC voltage source.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("pos", "+", 0f, -40f, "+"),
                TerminalDef("neg", "-", 0f, 40f, "-")
            ),
            properties = listOf(
                PropertySchema("voltage", "DC Voltage", PropertyFieldType.NUMBER, UnitFormatter.VOLTAGE_UNITS, step = 0.5, defaultValue = 9.0, defaultUnit = "V"),
                PropertySchema("internalResistance", "Series Resistance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 0.0, step = 0.1, defaultValue = 0.0, defaultUnit = "Ω"),
                PropertySchema(
                    "polarity", "Polarity", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("normal", "Positive (+ Top)"),
                        SelectOption("reversed", "Negative (+ Bottom)")
                    ),
                    defaultValue = "normal"
                )
            )
        ),
        ComponentDefinition(
            type = ComponentType.AC_VOLTAGE_SOURCE,
            name = "AC Voltage Source",
            shortName = "AC Source",
            category = ComponentCategory.POWER,
            refPrefix = "VAC",
            description = "Sinusoidal alternating voltage source with frequency, amplitude, and phase.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("pos", "~+", 0f, -40f, "+"),
                TerminalDef("neg", "~-", 0f, 40f, "-")
            ),
            properties = listOf(
                PropertySchema("amplitude", "Peak Amplitude", PropertyFieldType.NUMBER, UnitFormatter.VOLTAGE_UNITS, min = 0.0, step = 0.5, defaultValue = 10.0, defaultUnit = "V"),
                PropertySchema("frequency", "Frequency", PropertyFieldType.NUMBER, UnitFormatter.FREQUENCY_UNITS, min = 0.1, step = 1.0, defaultValue = 60.0, defaultUnit = "Hz"),
                PropertySchema("offset", "DC Offset", PropertyFieldType.NUMBER, UnitFormatter.VOLTAGE_UNITS, step = 0.5, defaultValue = 0.0, defaultUnit = "V"),
                PropertySchema("phase", "Phase (deg)", PropertyFieldType.NUMBER, step = 15.0, defaultValue = 0.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.CURRENT_SOURCE,
            name = "Current Source",
            shortName = "I Source",
            category = ComponentCategory.POWER,
            refPrefix = "I",
            description = "Constant independent DC current source.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("out", "Out", 0f, -40f, "+"),
                TerminalDef("in", "In", 0f, 40f, "-")
            ),
            properties = listOf(
                PropertySchema("current", "Current", PropertyFieldType.NUMBER, UnitFormatter.CURRENT_UNITS, step = 5.0, defaultValue = 100.0, defaultUnit = "mA"),
                PropertySchema(
                    "polarity", "Direction", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("normal", "Upward (Bottom → Top)"),
                        SelectOption("reversed", "Downward (Top → Bottom)")
                    ),
                    defaultValue = "normal"
                )
            )
        ),
        ComponentDefinition(
            type = ComponentType.ADJUSTABLE_PSU,
            name = "Adjustable Power Supply",
            shortName = "Bench PSU",
            category = ComponentCategory.POWER,
            refPrefix = "PSU",
            description = "Variable bench power supply with live voltage slider and current limit.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("pos", "+", 0f, -40f, "+"),
                TerminalDef("neg", "-", 0f, 40f, "-")
            ),
            properties = listOf(
                PropertySchema("voltage", "Output Voltage (V)", PropertyFieldType.SLIDER, min = 0.0, max = 30.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("currentLimit", "Current Limit", PropertyFieldType.NUMBER, UnitFormatter.CURRENT_UNITS, min = 0.01, step = 0.1, defaultValue = 2.0, defaultUnit = "A"),
                PropertySchema("internalResistance", "Output Impedance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 0.0, step = 0.05, defaultValue = 0.05, defaultUnit = "Ω")
            )
        ),
        ComponentDefinition(
            type = ComponentType.GROUND,
            name = "Ground (GND)",
            shortName = "GND",
            category = ComponentCategory.POWER,
            refPrefix = "GND",
            description = "0 V reference node required for nodal analysis.",
            width = 40f,
            height = 40f,
            terminals = listOf(TerminalDef("gnd", "0V", 0f, -20f)),
            properties = emptyList()
        ),

        // ======================== PASSIVE COMPONENTS ========================
        ComponentDefinition(
            type = ComponentType.RESISTOR,
            name = "Resistor",
            shortName = "Resistor",
            category = ComponentCategory.PASSIVE,
            refPrefix = "R",
            description = "Linear ohmic resistor following V = I × R.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("resistance", "Resistance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 0.001, step = 10.0, defaultValue = 100.0, defaultUnit = "Ω"),
                PropertySchema(
                    "tolerance", "Tolerance (%)", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("1", "1%"),
                        SelectOption("2", "2%"),
                        SelectOption("5", "5%"),
                        SelectOption("10", "10%")
                    ),
                    defaultValue = "5"
                ),
                PropertySchema("powerRating", "Power Rating (W)", PropertyFieldType.NUMBER, min = 0.05, step = 0.25, defaultValue = 0.25)
            )
        ),
        ComponentDefinition(
            type = ComponentType.VARIABLE_RESISTOR,
            name = "Variable Resistor",
            shortName = "Var Resistor",
            category = ComponentCategory.PASSIVE,
            refPrefix = "RV",
            description = "Two-terminal rheostat with interactive wiper percentage.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("resistance", "Max Resistance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 1.0, step = 1.0, defaultValue = 10.0, defaultUnit = "kΩ"),
                PropertySchema("wiper", "Setting (%)", PropertyFieldType.SLIDER, min = 1.0, max = 100.0, step = 1.0, defaultValue = 50.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.POTENTIOMETER,
            name = "Potentiometer",
            shortName = "Potentiometer",
            category = ComponentCategory.PASSIVE,
            refPrefix = "POT",
            description = "Three-terminal adjustable resistive voltage divider.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("p1", "A", -40f, 0f),
                TerminalDef("wiper", "W", 0f, -40f),
                TerminalDef("p2", "B", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("resistance", "Total Resistance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 1.0, step = 1.0, defaultValue = 10.0, defaultUnit = "kΩ"),
                PropertySchema("wiper", "Wiper Position (%)", PropertyFieldType.SLIDER, min = 1.0, max = 99.0, step = 1.0, defaultValue = 50.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.CAPACITOR,
            name = "Capacitor",
            shortName = "Capacitor",
            category = ComponentCategory.PASSIVE,
            refPrefix = "C",
            description = "Non-polarized capacitor storing electrostatic energy (I = C·dV/dt).",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("capacitance", "Capacitance", PropertyFieldType.NUMBER, UnitFormatter.CAPACITANCE_UNITS, min = 0.001, step = 10.0, defaultValue = 100.0, defaultUnit = "µF"),
                PropertySchema("initialVoltage", "Initial Voltage (V)", PropertyFieldType.NUMBER, step = 0.5, defaultValue = 0.0),
                PropertySchema(
                    "tolerance", "Tolerance (%)", PropertyFieldType.SELECT,
                    options = listOf(SelectOption("5", "5%"), SelectOption("10", "10%"), SelectOption("20", "20%")),
                    defaultValue = "10"
                )
            )
        ),
        ComponentDefinition(
            type = ComponentType.POLARIZED_CAPACITOR,
            name = "Polarized Capacitor",
            shortName = "Electrolytic Cap",
            category = ComponentCategory.PASSIVE,
            refPrefix = "CP",
            description = "Polarized electrolytic capacitor.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("pos", "+", -40f, 0f, "+"),
                TerminalDef("neg", "-", 40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema("capacitance", "Capacitance", PropertyFieldType.NUMBER, UnitFormatter.CAPACITANCE_UNITS, min = 0.1, step = 10.0, defaultValue = 470.0, defaultUnit = "µF"),
                PropertySchema("initialVoltage", "Initial Voltage (V)", PropertyFieldType.NUMBER, step = 0.5, defaultValue = 0.0),
                PropertySchema("maxVoltage", "Rated Voltage (V)", PropertyFieldType.NUMBER, min = 1.0, step = 5.0, defaultValue = 25.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.INDUCTOR,
            name = "Inductor",
            shortName = "Inductor",
            category = ComponentCategory.PASSIVE,
            refPrefix = "L",
            description = "Magnetic coil inductor storing energy in flux (V = L·dI/dt).",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("inductance", "Inductance", PropertyFieldType.NUMBER, UnitFormatter.INDUCTANCE_UNITS, min = 0.001, step = 1.0, defaultValue = 10.0, defaultUnit = "mH"),
                PropertySchema("initialCurrent", "Initial Current (A)", PropertyFieldType.NUMBER, step = 0.05, defaultValue = 0.0),
                PropertySchema("seriesResistance", "DCR Resistance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 0.0, step = 0.1, defaultValue = 0.1, defaultUnit = "Ω")
            )
        ),
        ComponentDefinition(
            type = ComponentType.TRANSFORMER,
            name = "Transformer",
            shortName = "Transformer",
            category = ComponentCategory.PASSIVE,
            refPrefix = "T",
            description = "Coupled magnetic transformer stepping AC voltage by turns ratio.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("p1", "P1", -40f, -20f),
                TerminalDef("p2", "P2", -40f, 20f),
                TerminalDef("s1", "S1", 40f, -20f),
                TerminalDef("s2", "S2", 40f, 20f)
            ),
            properties = listOf(
                PropertySchema("primaryTurns", "Primary Turns (Np)", PropertyFieldType.NUMBER, min = 1.0, step = 1.0, defaultValue = 10.0),
                PropertySchema("secondaryTurns", "Secondary Turns (Ns)", PropertyFieldType.NUMBER, min = 1.0, step = 1.0, defaultValue = 2.0)
            )
        ),

        // ======================== SEMICONDUCTORS ========================
        ComponentDefinition(
            type = ComponentType.DIODE,
            name = "Standard Diode",
            shortName = "Diode",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "D",
            description = "Silicon PN junction diode (Vf ≈ 0.7 V).",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("anode", "A", -40f, 0f, "+"),
                TerminalDef("cathode", "K", 40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema("forwardVoltage", "Forward Drop Vf (V)", PropertyFieldType.NUMBER, min = 0.1, max = 5.0, step = 0.05, defaultValue = 0.7),
                PropertySchema("maxCurrent", "Max Forward Current (A)", PropertyFieldType.NUMBER, min = 0.01, step = 0.1, defaultValue = 1.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.ZENER_DIODE,
            name = "Zener Diode",
            shortName = "Zener",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "DZ",
            description = "Voltage-regulating diode conducting in reverse above Zener breakdown Vz.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("anode", "A", -40f, 0f, "+"),
                TerminalDef("cathode", "K", 40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema("zenerVoltage", "Zener Voltage Vz (V)", PropertyFieldType.NUMBER, min = 1.2, max = 100.0, step = 0.1, defaultValue = 5.1),
                PropertySchema("forwardVoltage", "Forward Drop Vf (V)", PropertyFieldType.NUMBER, min = 0.2, step = 0.05, defaultValue = 0.7)
            )
        ),
        ComponentDefinition(
            type = ComponentType.LED,
            name = "LED",
            shortName = "LED",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "LED",
            description = "Light-emitting diode with live glow intensity proportional to forward current.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("anode", "A", -40f, 0f, "+"),
                TerminalDef("cathode", "K", 40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema(
                    "color", "Color", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("red", "Red (2.0 V)"),
                        SelectOption("amber", "Amber (2.1 V)"),
                        SelectOption("green", "Green (2.2 V)"),
                        SelectOption("blue", "Blue (3.2 V)"),
                        SelectOption("white", "White (3.3 V)")
                    ),
                    defaultValue = "red"
                ),
                PropertySchema("forwardVoltage", "Forward Voltage Vf (V)", PropertyFieldType.NUMBER, min = 1.2, max = 4.5, step = 0.1, defaultValue = 2.0),
                PropertySchema("ratedCurrent", "Nominal Current", PropertyFieldType.NUMBER, UnitFormatter.CURRENT_UNITS, min = 1.0, step = 1.0, defaultValue = 20.0, defaultUnit = "mA")
            )
        ),
        ComponentDefinition(
            type = ComponentType.SCHOTTKY_DIODE,
            name = "Schottky Diode",
            shortName = "Schottky",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "DS",
            description = "Low-forward-drop fast-switching Schottky barrier diode (Vf ≈ 0.3 V).",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("anode", "A", -40f, 0f, "+"),
                TerminalDef("cathode", "K", 40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema("forwardVoltage", "Forward Drop Vf (V)", PropertyFieldType.NUMBER, min = 0.1, max = 1.5, step = 0.05, defaultValue = 0.3)
            )
        ),
        ComponentDefinition(
            type = ComponentType.BRIDGE_RECTIFIER,
            name = "Bridge Rectifier",
            shortName = "Bridge Rect.",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "BR",
            description = "Full-wave 4-diode bridge rectifier converting AC input to pulsating DC.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("ac1", "AC1", -40f, -20f),
                TerminalDef("ac2", "AC2", -40f, 20f),
                TerminalDef("pos", "+", 40f, -20f, "+"),
                TerminalDef("neg", "-", 40f, 20f, "-")
            ),
            properties = listOf(
                PropertySchema("forwardVoltage", "Diode Drop Vf (V)", PropertyFieldType.NUMBER, min = 0.2, max = 2.0, step = 0.05, defaultValue = 0.7)
            )
        ),
        ComponentDefinition(
            type = ComponentType.NPN_TRANSISTOR,
            name = "NPN Transistor",
            shortName = "NPN BJT",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "Q",
            description = "Bipolar NPN transistor (Ebers-Moll active/cutoff/saturation model).",
            width = 60f,
            height = 80f,
            terminals = listOf(
                TerminalDef("collector", "C", 20f, -40f),
                TerminalDef("base", "B", -40f, 0f),
                TerminalDef("emitter", "E", 20f, 40f)
            ),
            properties = listOf(
                PropertySchema("beta", "Current Gain (β / hFE)", PropertyFieldType.NUMBER, min = 10.0, max = 1000.0, step = 10.0, defaultValue = 100.0),
                PropertySchema("vbe", "Turn-On Vbe (V)", PropertyFieldType.NUMBER, min = 0.3, max = 1.2, step = 0.05, defaultValue = 0.7)
            )
        ),
        ComponentDefinition(
            type = ComponentType.PNP_TRANSISTOR,
            name = "PNP Transistor",
            shortName = "PNP BJT",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "Q",
            description = "Bipolar PNP transistor (Ebers-Moll model).",
            width = 60f,
            height = 80f,
            terminals = listOf(
                TerminalDef("emitter", "E", 20f, -40f),
                TerminalDef("base", "B", -40f, 0f),
                TerminalDef("collector", "C", 20f, 40f)
            ),
            properties = listOf(
                PropertySchema("beta", "Current Gain (β / hFE)", PropertyFieldType.NUMBER, min = 10.0, max = 1000.0, step = 10.0, defaultValue = 100.0),
                PropertySchema("vbe", "Turn-On |Veb| (V)", PropertyFieldType.NUMBER, min = 0.3, max = 1.2, step = 0.05, defaultValue = 0.7)
            )
        ),
        ComponentDefinition(
            type = ComponentType.N_MOSFET,
            name = "N-MOSFET",
            shortName = "N-MOSFET",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "M",
            description = "Enhancement-mode N-channel MOSFET switch/amplifier.",
            width = 60f,
            height = 80f,
            terminals = listOf(
                TerminalDef("drain", "D", 20f, -40f),
                TerminalDef("gate", "G", -40f, 0f),
                TerminalDef("source", "S", 20f, 40f)
            ),
            properties = listOf(
                PropertySchema("vth", "Threshold Vth (V)", PropertyFieldType.NUMBER, min = 0.3, max = 10.0, step = 0.1, defaultValue = 2.0),
                PropertySchema("kp", "Transconductance Kp (A/V²)", PropertyFieldType.NUMBER, min = 0.001, step = 0.05, defaultValue = 0.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.P_MOSFET,
            name = "P-MOSFET",
            shortName = "P-MOSFET",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "M",
            description = "Enhancement-mode P-channel MOSFET.",
            width = 60f,
            height = 80f,
            terminals = listOf(
                TerminalDef("source", "S", 20f, -40f),
                TerminalDef("gate", "G", -40f, 0f),
                TerminalDef("drain", "D", 20f, 40f)
            ),
            properties = listOf(
                PropertySchema("vth", "Threshold |Vth| (V)", PropertyFieldType.NUMBER, min = 0.3, max = 10.0, step = 0.1, defaultValue = 2.0),
                PropertySchema("kp", "Transconductance Kp (A/V²)", PropertyFieldType.NUMBER, min = 0.001, step = 0.05, defaultValue = 0.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.N_JFET,
            name = "N-Channel JFET",
            shortName = "N-JFET",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "J",
            description = "Depletion-mode N-channel junction field-effect transistor.",
            width = 60f,
            height = 80f,
            terminals = listOf(
                TerminalDef("drain", "D", 20f, -40f),
                TerminalDef("gate", "G", -40f, 0f),
                TerminalDef("source", "S", 20f, 40f)
            ),
            properties = listOf(
                PropertySchema("vp", "Pinch-Off Vp (V)", PropertyFieldType.NUMBER, min = -15.0, max = -0.5, step = 0.5, defaultValue = -3.0),
                PropertySchema("idss", "Idss (mA)", PropertyFieldType.NUMBER, min = 0.5, step = 1.0, defaultValue = 10.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.P_JFET,
            name = "P-Channel JFET",
            shortName = "P-JFET",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "J",
            description = "Depletion-mode P-channel junction field-effect transistor.",
            width = 60f,
            height = 80f,
            terminals = listOf(
                TerminalDef("source", "S", 20f, -40f),
                TerminalDef("gate", "G", -40f, 0f),
                TerminalDef("drain", "D", 20f, 40f)
            ),
            properties = listOf(
                PropertySchema("vp", "Pinch-Off Vp (V)", PropertyFieldType.NUMBER, min = 0.5, max = 15.0, step = 0.5, defaultValue = 3.0),
                PropertySchema("idss", "Idss (mA)", PropertyFieldType.NUMBER, min = 0.5, step = 1.0, defaultValue = 10.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.SCR,
            name = "SCR Thyristor",
            shortName = "SCR",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "SCR",
            description = "Silicon controlled rectifier latching on gate trigger pulse.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("anode", "A", -40f, 0f),
                TerminalDef("cathode", "K", 40f, 0f),
                TerminalDef("gate", "G", 0f, 40f)
            ),
            properties = listOf(
                PropertySchema("gateThreshold", "Gate Trigger Vgt (V)", PropertyFieldType.NUMBER, min = 0.2, step = 0.1, defaultValue = 0.8),
                PropertySchema("holdingCurrent", "Holding Current (mA)", PropertyFieldType.NUMBER, min = 0.1, step = 1.0, defaultValue = 5.0)
            )
        ),
        ComponentDefinition(
            type = ComponentType.TRIAC,
            name = "TRIAC",
            shortName = "TRIAC",
            category = ComponentCategory.SEMICONDUCTOR,
            refPrefix = "TR",
            description = "Bidirectional AC thyristor switch.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("mt1", "MT1", -40f, 0f),
                TerminalDef("mt2", "MT2", 40f, 0f),
                TerminalDef("gate", "G", 0f, 40f)
            ),
            properties = listOf(
                PropertySchema("gateThreshold", "Gate Trigger Vgt (V)", PropertyFieldType.NUMBER, min = 0.2, step = 0.1, defaultValue = 1.0)
            )
        ),

        // ======================== SWITCHING COMPONENTS ========================
        ComponentDefinition(
            type = ComponentType.SPST_SWITCH,
            name = "SPST Switch",
            shortName = "SPST Switch",
            category = ComponentCategory.SWITCHING,
            refPrefix = "SW",
            description = "Single-pole single-throw switch. Tap toggle to open/close.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("closed", "Closed", PropertyFieldType.BOOLEAN, defaultValue = true)
            )
        ),
        ComponentDefinition(
            type = ComponentType.SPDT_SWITCH,
            name = "SPDT Switch",
            shortName = "SPDT Switch",
            category = ComponentCategory.SWITCHING,
            refPrefix = "SW",
            description = "Single-pole double-throw changeover switch.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("com", "COM", -40f, 0f),
                TerminalDef("no", "A", 40f, -20f),
                TerminalDef("nc", "B", 40f, 20f)
            ),
            properties = listOf(
                PropertySchema(
                    "position", "Active Throw", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("A", "Position A (Top)"),
                        SelectOption("B", "Position B (Bottom)")
                    ),
                    defaultValue = "A"
                )
            )
        ),
        ComponentDefinition(
            type = ComponentType.PUSH_BUTTON,
            name = "Push Button",
            shortName = "Push Button",
            category = ComponentCategory.SWITCHING,
            refPrefix = "PB",
            description = "Momentary / toggle push-button contact.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("closed", "Pressed", PropertyFieldType.BOOLEAN, defaultValue = false)
            )
        ),
        ComponentDefinition(
            type = ComponentType.RELAY,
            name = "Relay",
            shortName = "Relay",
            category = ComponentCategory.SWITCHING,
            refPrefix = "RLY",
            description = "Electromechanical relay: energizing coil switches COM from NC to NO.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("coil1", "A1", -40f, -20f),
                TerminalDef("coil2", "A2", -40f, 20f),
                TerminalDef("com", "COM", 40f, 0f),
                TerminalDef("no", "NO", 40f, -40f),
                TerminalDef("nc", "NC", 40f, 40f)
            ),
            properties = listOf(
                PropertySchema("coilVoltage", "Pull-In Voltage (V)", PropertyFieldType.NUMBER, min = 1.0, step = 1.0, defaultValue = 5.0),
                PropertySchema("coilResistance", "Coil Resistance", PropertyFieldType.NUMBER, UnitFormatter.RESISTANCE_UNITS, min = 10.0, step = 10.0, defaultValue = 100.0, defaultUnit = "Ω")
            )
        ),
        ComponentDefinition(
            type = ComponentType.TOGGLE_SWITCH,
            name = "Toggle Switch",
            shortName = "Toggle",
            category = ComponentCategory.SWITCHING,
            refPrefix = "SW",
            description = "Latching panel toggle switch.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("closed", "On / Closed", PropertyFieldType.BOOLEAN, defaultValue = true)
            )
        ),
        ComponentDefinition(
            type = ComponentType.FUSE,
            name = "Fuse",
            shortName = "Fuse",
            category = ComponentCategory.SWITCHING,
            refPrefix = "F",
            description = "Overcurrent protection fuse; opens circuit when current exceeds rating.",
            width = 80f,
            height = 40f,
            terminals = listOf(
                TerminalDef("p1", "1", -40f, 0f),
                TerminalDef("p2", "2", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("rating", "Trip Current", PropertyFieldType.NUMBER, UnitFormatter.CURRENT_UNITS, min = 0.01, step = 0.1, defaultValue = 1.0, defaultUnit = "A"),
                PropertySchema("blown", "Blown (Reset)", PropertyFieldType.BOOLEAN, defaultValue = false)
            )
        ),

        // ======================== MEASUREMENT INSTRUMENTS ========================
        ComponentDefinition(
            type = ComponentType.DIGITAL_MULTIMETER,
            name = "Digital Multimeter",
            shortName = "DMM",
            category = ComponentCategory.INSTRUMENT,
            refPrefix = "DMM",
            description = "Multi-mode instrument measuring DC/AC voltage or current.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("pos", "+", -40f, 0f, "+"),
                TerminalDef("neg", "-", 40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema(
                    "measureMode", "Mode", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("voltage", "Voltmeter (High-Z)"),
                        SelectOption("current", "Ammeter (Low-Z)")
                    ),
                    defaultValue = "voltage"
                )
            )
        ),
        ComponentDefinition(
            type = ComponentType.VOLTMETER,
            name = "Voltmeter",
            shortName = "Voltmeter",
            category = ComponentCategory.INSTRUMENT,
            refPrefix = "VM",
            description = "High-impedance parallel voltage probe (10 MΩ).",
            width = 60f,
            height = 60f,
            terminals = listOf(
                TerminalDef("pos", "+", -40f, 0f, "+"),
                TerminalDef("neg", "-", 40f, 0f, "-")
            ),
            properties = emptyList()
        ),
        ComponentDefinition(
            type = ComponentType.AMMETER,
            name = "Ammeter",
            shortName = "Ammeter",
            category = ComponentCategory.INSTRUMENT,
            refPrefix = "AM",
            description = "Zero-drop series current meter.",
            width = 60f,
            height = 60f,
            terminals = listOf(
                TerminalDef("pos", "+", -40f, 0f, "+"),
                TerminalDef("neg", "-", 40f, 0f, "-")
            ),
            properties = emptyList()
        ),
        ComponentDefinition(
            type = ComponentType.OHMMETER,
            name = "Ohmmeter",
            shortName = "Ohmmeter",
            category = ComponentCategory.INSTRUMENT,
            refPrefix = "OM",
            description = "Injects 1 mA test current to measure passive resistance.",
            width = 60f,
            height = 60f,
            terminals = listOf(
                TerminalDef("pos", "+", -40f, 0f, "+"),
                TerminalDef("neg", "-", 40f, 0f, "-")
            ),
            properties = emptyList()
        ),
        ComponentDefinition(
            type = ComponentType.OSCILLOSCOPE,
            name = "Oscilloscope",
            shortName = "Scope",
            category = ComponentCategory.INSTRUMENT,
            refPrefix = "OSC",
            description = "2-channel waveform probe plotting CH1 & CH2 vs reference GND.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("ch1", "CH1", -40f, -20f),
                TerminalDef("ch2", "CH2", -40f, 20f),
                TerminalDef("ref", "REF", 40f, 0f)
            ),
            properties = emptyList()
        ),
        ComponentDefinition(
            type = ComponentType.WATTMETER,
            name = "Wattmeter",
            shortName = "Wattmeter",
            category = ComponentCategory.INSTRUMENT,
            refPrefix = "WM",
            description = "Measures inline real power P = V × I delivered to a load.",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("in", "IN", -40f, -20f),
                TerminalDef("out", "OUT", 40f, -20f),
                TerminalDef("ref", "REF", 0f, 40f)
            ),
            properties = emptyList()
        ),
        ComponentDefinition(
            type = ComponentType.FUNCTION_GENERATOR,
            name = "Function Generator",
            shortName = "Func Gen",
            category = ComponentCategory.INSTRUMENT,
            refPrefix = "FG",
            description = "Multi-waveform signal source (Sine, Square, Triangle, Sawtooth).",
            width = 80f,
            height = 80f,
            terminals = listOf(
                TerminalDef("pos", "OUT", 40f, 0f, "+"),
                TerminalDef("neg", "GND", -40f, 0f, "-")
            ),
            properties = listOf(
                PropertySchema(
                    "waveform", "Waveform", PropertyFieldType.SELECT,
                    options = listOf(
                        SelectOption("sine", "Sine Wave"),
                        SelectOption("square", "Square Wave"),
                        SelectOption("triangle", "Triangle Wave"),
                        SelectOption("sawtooth", "Sawtooth Wave")
                    ),
                    defaultValue = "sine"
                ),
                PropertySchema("amplitude", "Amplitude", PropertyFieldType.NUMBER, UnitFormatter.VOLTAGE_UNITS, min = 0.1, step = 0.5, defaultValue = 5.0, defaultUnit = "V"),
                PropertySchema("frequency", "Frequency", PropertyFieldType.NUMBER, UnitFormatter.FREQUENCY_UNITS, min = 0.1, step = 10.0, defaultValue = 100.0, defaultUnit = "Hz"),
                PropertySchema("offset", "DC Offset", PropertyFieldType.NUMBER, UnitFormatter.VOLTAGE_UNITS, step = 0.5, defaultValue = 0.0, defaultUnit = "V")
            )
        ),

        // ======================== DIGITAL ELECTRONICS ========================
        ComponentDefinition(
            type = ComponentType.LOGIC_AND,
            name = "AND Gate",
            shortName = "AND",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "2-input digital AND gate.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("inA", "A", -40f, -20f),
                TerminalDef("inB", "B", -40f, 20f),
                TerminalDef("out", "Y", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("vcc", "Logic High Voltage (V)", PropertyFieldType.NUMBER, min = 1.8, max = 15.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("threshold", "Input Threshold (V)", PropertyFieldType.NUMBER, min = 0.5, max = 10.0, step = 0.1, defaultValue = 2.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.LOGIC_OR,
            name = "OR Gate",
            shortName = "OR",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "2-input digital OR gate.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("inA", "A", -40f, -20f),
                TerminalDef("inB", "B", -40f, 20f),
                TerminalDef("out", "Y", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("vcc", "Logic High Voltage (V)", PropertyFieldType.NUMBER, min = 1.8, max = 15.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("threshold", "Input Threshold (V)", PropertyFieldType.NUMBER, min = 0.5, max = 10.0, step = 0.1, defaultValue = 2.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.LOGIC_NOT,
            name = "NOT Gate (Inverter)",
            shortName = "NOT",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "Single-input digital logic inverter.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("inA", "A", -40f, 0f),
                TerminalDef("out", "Y", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("vcc", "Logic High Voltage (V)", PropertyFieldType.NUMBER, min = 1.8, max = 15.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("threshold", "Input Threshold (V)", PropertyFieldType.NUMBER, min = 0.5, max = 10.0, step = 0.1, defaultValue = 2.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.LOGIC_NAND,
            name = "NAND Gate",
            shortName = "NAND",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "2-input universal NAND gate.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("inA", "A", -40f, -20f),
                TerminalDef("inB", "B", -40f, 20f),
                TerminalDef("out", "Y", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("vcc", "Logic High Voltage (V)", PropertyFieldType.NUMBER, min = 1.8, max = 15.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("threshold", "Input Threshold (V)", PropertyFieldType.NUMBER, min = 0.5, max = 10.0, step = 0.1, defaultValue = 2.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.LOGIC_NOR,
            name = "NOR Gate",
            shortName = "NOR",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "2-input universal NOR gate.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("inA", "A", -40f, -20f),
                TerminalDef("inB", "B", -40f, 20f),
                TerminalDef("out", "Y", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("vcc", "Logic High Voltage (V)", PropertyFieldType.NUMBER, min = 1.8, max = 15.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("threshold", "Input Threshold (V)", PropertyFieldType.NUMBER, min = 0.5, max = 10.0, step = 0.1, defaultValue = 2.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.LOGIC_XOR,
            name = "XOR Gate",
            shortName = "XOR",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "2-input exclusive OR gate.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("inA", "A", -40f, -20f),
                TerminalDef("inB", "B", -40f, 20f),
                TerminalDef("out", "Y", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("vcc", "Logic High Voltage (V)", PropertyFieldType.NUMBER, min = 1.8, max = 15.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("threshold", "Input Threshold (V)", PropertyFieldType.NUMBER, min = 0.5, max = 10.0, step = 0.1, defaultValue = 2.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.LOGIC_XNOR,
            name = "XNOR Gate",
            shortName = "XNOR",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "2-input exclusive NOR equivalence gate.",
            width = 80f,
            height = 60f,
            terminals = listOf(
                TerminalDef("inA", "A", -40f, -20f),
                TerminalDef("inB", "B", -40f, 20f),
                TerminalDef("out", "Y", 40f, 0f)
            ),
            properties = listOf(
                PropertySchema("vcc", "Logic High Voltage (V)", PropertyFieldType.NUMBER, min = 1.8, max = 15.0, step = 0.5, defaultValue = 5.0),
                PropertySchema("threshold", "Input Threshold (V)", PropertyFieldType.NUMBER, min = 0.5, max = 10.0, step = 0.1, defaultValue = 2.5)
            )
        ),
        ComponentDefinition(
            type = ComponentType.IC_555,
            name = "555 Timer IC",
            shortName = "555 Timer",
            category = ComponentCategory.DIGITAL,
            refPrefix = "U",
            description = "Mixed-signal 555 timer IC supporting astable & monostable RC oscillation.",
            width = 80f,
            height = 100f,
            terminals = listOf(
                TerminalDef("vcc", "VCC", 0f, -60f),
                TerminalDef("gnd", "GND", 0f, 60f),
                TerminalDef("trig", "TRIG", -40f, -20f),
                TerminalDef("thres", "THRS", -40f, 20f),
                TerminalDef("disch", "DISC", 40f, -20f),
                TerminalDef("out", "OUT", 40f, 20f)
            ),
            properties = listOf(
                PropertySchema("supplyDefault", "Nominal VCC (V)", PropertyFieldType.NUMBER, min = 4.5, max = 15.0, step = 0.5, defaultValue = 5.0)
            )
        ),

        // ======================== STRUCTURAL JUNCTION ========================
        ComponentDefinition(
            type = ComponentType.JUNCTION,
            name = "Wire Junction",
            shortName = "Junction",
            category = ComponentCategory.PASSIVE,
            refPrefix = "JNC",
            description = "Electrical connection node joining multiple wires.",
            width = 16f,
            height = 16f,
            terminals = listOf(TerminalDef("node", "N", 0f, 0f)),
            properties = emptyList()
        )
    ).associateBy { it.type }

    fun getComponentsByCategory(category: ComponentCategory): List<ComponentDefinition> =
        definitions.values.filter { it.category == category && it.type != ComponentType.JUNCTION }
}

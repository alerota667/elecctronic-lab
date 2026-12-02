package com.electrolab.simulator.data

import com.electrolab.simulator.model.*
import com.electrolab.simulator.util.Geometry

object LearningExamples {

    private fun comp(
        id: String,
        type: ComponentType,
        refName: String,
        x: Float,
        y: Float,
        rotation: Int = 0,
        properties: Map<String, Any> = emptyMap(),
        units: Map<String, String> = emptyMap()
    ): CircuitComponent {
        val (defProps, defUnits) = Geometry.getDefaultProperties(type)
        return CircuitComponent(
            id = id,
            type = type,
            refName = refName,
            x = x,
            y = y,
            rotation = rotation,
            properties = defProps + properties,
            units = defUnits + units
        )
    }

    private fun wire(id: String, c1: String, t1: String, c2: String, t2: String) =
        Wire(id, WireEndpoint(c1, t1), WireEndpoint(c2, t2))

    val examples: List<LearningExample> = listOf(
        // 1
        LearningExample(
            id = "ex_01_simple_dc",
            number = 1,
            title = "Simple Battery and Resistor Circuit",
            category = "DC Fundamentals",
            difficulty = "Beginner",
            summary = "Explore Ohm's Law (V = I × R) with a 12 V DC battery and a 100 Ω resistor.",
            howItWorks = listOf(
                "A 12 V DC battery creates an electrical potential difference between its positive (+) and negative (-) terminals.",
                "When connected through resistor R1 (100 Ω) in a closed loop with a 0 V Ground reference, steady DC current flows.",
                "All 12 V drops across R1, converting electrical energy into heat (P = V × I = 1.44 W)."
            ),
            currentFlow = "Conventional current leaves B1 (+), flows clockwise through R1, and returns to B1 (-) and Ground.",
            keyFormulas = listOf(
                KeyFormula("Ohm's Law", "I = V / R", "12 V / 100 Ω = 120 mA"),
                KeyFormula("Power Dissipation", "P = V × I = I²R", "12 V × 0.12 A = 1.44 W")
            ),
            expectedObservations = listOf(
                "Node N1 sits at +12.00 V; Ground node 0 is at 0.00 V.",
                "Current through R1 is 120.0 mA; power is 1.44 W."
            ),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex1",
                name = "01 · Simple Battery & Resistor",
                components = listOf(
                    comp("b1", ComponentType.DC_BATTERY, "B1", 240f, 240f, 90, mapOf("voltage" to 12.0, "internalResistance" to 0.0, "polarity" to "normal"), mapOf("voltage" to "V", "internalResistance" to "Ω")),
                    comp("r1", ComponentType.RESISTOR, "R1", 440f, 240f, 90, mapOf("resistance" to 100.0, "powerRating" to 2.0), mapOf("resistance" to "Ω")),
                    comp("j1", ComponentType.JUNCTION, "J1", 240f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 240f, 380f)
                ),
                wires = listOf(
                    wire("w1", "b1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "j1", "node"),
                    wire("w3", "b1", "neg", "j1", "node"),
                    wire("w4", "j1", "node", "g1", "gnd")
                )
            )
        ),

        // 2
        LearningExample(
            id = "ex_02_series",
            number = 2,
            title = "Series Resistor Circuit",
            category = "DC Fundamentals",
            difficulty = "Beginner",
            summary = "Observe how resistance adds in series and how the same current flows through every resistor.",
            howItWorks = listOf(
                "Resistors R1 (100 Ω) and R2 (200 Ω) are connected end-to-end in a single loop.",
                "Total equivalent resistance is R_total = R1 + R2 = 300 Ω.",
                "By KVL, 12 V splits proportionally across R1 (4 V) and R2 (8 V)."
            ),
            currentFlow = "A single uniform current of I = 12 V / 300 Ω = 40 mA circulates clockwise.",
            keyFormulas = listOf(
                KeyFormula("Series Resistance", "R_eq = R1 + R2", "100 Ω + 200 Ω = 300 Ω"),
                KeyFormula("Total Current", "I = V / R_eq", "12 V / 300 Ω = 40 mA"),
                KeyFormula("Voltage Drops", "V1 = I·R1, V2 = I·R2", "V1 = 4 V, V2 = 8 V")
            ),
            expectedObservations = listOf(
                "Current in B1, R1, and R2 is identical: 40.0 mA.",
                "R1 drops 4.00 V (160 mW) and R2 drops 8.00 V (320 mW)."
            ),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex2",
                name = "02 · Series Resistor Circuit",
                components = listOf(
                    comp("b1", ComponentType.DC_BATTERY, "B1", 220f, 240f, 90, mapOf("voltage" to 12.0, "internalResistance" to 0.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 360f, 140f, 0, mapOf("resistance" to 100.0)),
                    comp("r2", ComponentType.RESISTOR, "R2", 500f, 240f, 90, mapOf("resistance" to 200.0)),
                    comp("j1", ComponentType.JUNCTION, "J1", 220f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 220f, 380f)
                ),
                wires = listOf(
                    wire("w1", "b1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "r2", "p1"),
                    wire("w3", "r2", "p2", "j1", "node"),
                    wire("w4", "b1", "neg", "j1", "node"),
                    wire("w5", "j1", "node", "g1", "gnd")
                )
            )
        ),

        // 3
        LearningExample(
            id = "ex_03_parallel",
            number = 3,
            title = "Parallel Resistor Circuit",
            category = "DC Fundamentals",
            difficulty = "Beginner",
            summary = "See how voltage remains identical across parallel branches while total current splits.",
            howItWorks = listOf(
                "Both R1 (100 Ω) and R2 (200 Ω) are connected across the 12 V supply rails.",
                "Each branch sees 12 V independently: I1 = 120 mA and I2 = 60 mA.",
                "By KCL, total source current is 120 mA + 60 mA = 180 mA."
            ),
            currentFlow = "180 mA leaves B1 (+), splits at J1 into 120 mA (R1) and 60 mA (R2), and recombines at J2.",
            keyFormulas = listOf(
                KeyFormula("Parallel Resistance", "1/R_eq = 1/R1 + 1/R2", "R_eq = 66.67 Ω"),
                KeyFormula("KCL Current Sum", "I_total = I1 + I2", "120 mA + 60 mA = 180 mA")
            ),
            expectedObservations = listOf(
                "Equivalent resistance is 66.67 Ω.",
                "Total power supplied is 2.16 W (1.44 W + 0.72 W)."
            ),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex3",
                name = "03 · Parallel Resistor Circuit",
                components = listOf(
                    comp("b1", ComponentType.DC_BATTERY, "B1", 200f, 240f, 90, mapOf("voltage" to 12.0, "internalResistance" to 0.0)),
                    comp("j1", ComponentType.JUNCTION, "J1", 360f, 140f),
                    comp("j2", ComponentType.JUNCTION, "J2", 360f, 340f),
                    comp("r1", ComponentType.RESISTOR, "R1", 360f, 240f, 90, mapOf("resistance" to 100.0)),
                    comp("r2", ComponentType.RESISTOR, "R2", 520f, 240f, 90, mapOf("resistance" to 200.0)),
                    comp("j3", ComponentType.JUNCTION, "J3", 200f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 200f, 380f)
                ),
                wires = listOf(
                    wire("w1", "b1", "pos", "j1", "node"),
                    wire("w2", "j1", "node", "r1", "p1"),
                    wire("w3", "j1", "node", "r2", "p1"),
                    wire("w4", "r1", "p2", "j2", "node"),
                    wire("w5", "r2", "p2", "j2", "node"),
                    wire("w6", "j2", "node", "j3", "node"),
                    wire("w7", "b1", "neg", "j3", "node"),
                    wire("w8", "j3", "node", "g1", "gnd")
                )
            )
        ),

        // 4
        LearningExample(
            id = "ex_04_mixed",
            number = 4,
            title = "Mixed Series-Parallel Circuit",
            category = "DC Fundamentals",
            difficulty = "Intermediate",
            summary = "Analyze a series resistor R1 feeding a parallel combination of R2 and R3.",
            howItWorks = listOf(
                "R2 (200 Ω) and R3 (200 Ω) in parallel form a 100 Ω equivalent block.",
                "In series with R1 (100 Ω), R_total = 200 Ω.",
                "Total current is 12 V / 200 Ω = 60 mA, splitting 30 mA each into R2 and R3."
            ),
            currentFlow = "60 mA flows through R1, splits into 30 mA through R2 and 30 mA through R3, then returns to Ground.",
            keyFormulas = listOf(
                KeyFormula("Parallel Block", "R_p = (R2 × R3) / (R2 + R3)", "200 || 200 = 100 Ω"),
                KeyFormula("Total Resistance", "R_eq = R1 + R_p", "100 + 100 = 200 Ω")
            ),
            expectedObservations = listOf(
                "R1 drops 6.00 V; R2 and R3 sit at 6.00 V.",
                "Equivalent resistance is 200 Ω."
            ),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex4",
                name = "04 · Mixed Series-Parallel",
                components = listOf(
                    comp("b1", ComponentType.DC_BATTERY, "B1", 180f, 240f, 90, mapOf("voltage" to 12.0, "internalResistance" to 0.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 300f, 140f, 0, mapOf("resistance" to 100.0)),
                    comp("j1", ComponentType.JUNCTION, "J1", 420f, 140f),
                    comp("r2", ComponentType.RESISTOR, "R2", 420f, 240f, 90, mapOf("resistance" to 200.0)),
                    comp("r3", ComponentType.RESISTOR, "R3", 560f, 240f, 90, mapOf("resistance" to 200.0)),
                    comp("j2", ComponentType.JUNCTION, "J2", 420f, 340f),
                    comp("j3", ComponentType.JUNCTION, "J3", 180f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 180f, 380f)
                ),
                wires = listOf(
                    wire("w1", "b1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "j1", "node"),
                    wire("w3", "j1", "node", "r2", "p1"),
                    wire("w4", "j1", "node", "r3", "p1"),
                    wire("w5", "r2", "p2", "j2", "node"),
                    wire("w6", "r3", "p2", "j2", "node"),
                    wire("w7", "j2", "node", "j3", "node"),
                    wire("w8", "b1", "neg", "j3", "node"),
                    wire("w9", "j3", "node", "g1", "gnd")
                )
            )
        ),

        // 5
        LearningExample(
            id = "ex_05_voltage_divider",
            number = 5,
            title = "Voltage Divider",
            category = "Dividers & Networks",
            difficulty = "Beginner",
            summary = "Step down a 10 V supply to an exact 3.33 V reference using two series resistors.",
            howItWorks = listOf(
                "A voltage divider scales down Vin using R1 (2 kΩ) and R2 (1 kΩ) in series.",
                "Vout is tapped at the junction between R1 and R2 and read by Voltmeter VM1."
            ),
            currentFlow = "3.33 mA flows down through R1 and R2 to Ground.",
            keyFormulas = listOf(
                KeyFormula("Voltage Divider Rule", "V_out = V_in × R2 / (R1 + R2)", "10 V × 1k / 3k = 3.333 V")
            ),
            expectedObservations = listOf("Voltmeter VM1 reads +3.33 V."),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex5",
                name = "05 · Voltage Divider",
                components = listOf(
                    comp("v1", ComponentType.DC_VOLTAGE_SOURCE, "V1", 220f, 240f, 0, mapOf("voltage" to 10.0, "internalResistance" to 0.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 380f, 180f, 90, mapOf("resistance" to 2.0), mapOf("resistance" to "kΩ")),
                    comp("j1", ComponentType.JUNCTION, "J1", 380f, 240f),
                    comp("r2", ComponentType.RESISTOR, "R2", 380f, 300f, 90, mapOf("resistance" to 1.0), mapOf("resistance" to "kΩ")),
                    comp("vm1", ComponentType.VOLTMETER, "VM1", 540f, 240f, 90),
                    comp("j2", ComponentType.JUNCTION, "J2", 220f, 360f),
                    comp("g1", ComponentType.GROUND, "GND1", 220f, 400f)
                ),
                wires = listOf(
                    wire("w1", "v1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "j1", "node"),
                    wire("w3", "j1", "node", "r2", "p1"),
                    wire("w4", "j1", "node", "vm1", "pos"),
                    wire("w5", "r2", "p2", "j2", "node"),
                    wire("w6", "vm1", "neg", "j2", "node"),
                    wire("w7", "v1", "neg", "j2", "node"),
                    wire("w8", "j2", "node", "g1", "gnd")
                )
            )
        ),

        // 6
        LearningExample(
            id = "ex_06_current_divider",
            number = 6,
            title = "Current Divider",
            category = "Dividers & Networks",
            difficulty = "Intermediate",
            summary = "Divide a 100 mA constant current source inversely between parallel 100 Ω and 300 Ω branches.",
            howItWorks = listOf(
                "A 100 mA current source drives R1 (100 Ω) and R2 (300 Ω) in parallel.",
                "Ammeters AM1 and AM2 read 75 mA and 25 mA respectively."
            ),
            currentFlow = "100 mA splits into 75 mA through R1 and 25 mA through R2.",
            keyFormulas = listOf(
                KeyFormula("Current Divider", "I1 = I_s × R2 / (R1 + R2)", "100 mA × 300/400 = 75 mA")
            ),
            expectedObservations = listOf("AM1 reads 75.0 mA; AM2 reads 25.0 mA; node voltage is 7.50 V."),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex6",
                name = "06 · Current Divider",
                components = listOf(
                    comp("i1", ComponentType.CURRENT_SOURCE, "I1", 200f, 240f, 0, mapOf("current" to 100.0), mapOf("current" to "mA")),
                    comp("j1", ComponentType.JUNCTION, "J1", 340f, 140f),
                    comp("am1", ComponentType.AMMETER, "AM1", 340f, 200f, 90),
                    comp("r1", ComponentType.RESISTOR, "R1", 340f, 300f, 90, mapOf("resistance" to 100.0)),
                    comp("am2", ComponentType.AMMETER, "AM2", 500f, 200f, 90),
                    comp("r2", ComponentType.RESISTOR, "R2", 500f, 300f, 90, mapOf("resistance" to 300.0)),
                    comp("j2", ComponentType.JUNCTION, "J2", 340f, 380f),
                    comp("j3", ComponentType.JUNCTION, "J3", 200f, 380f),
                    comp("g1", ComponentType.GROUND, "GND1", 200f, 420f)
                ),
                wires = listOf(
                    wire("w1", "i1", "out", "j1", "node"),
                    wire("w2", "j1", "node", "am1", "pos"),
                    wire("w3", "am1", "neg", "r1", "p1"),
                    wire("w4", "j1", "node", "am2", "pos"),
                    wire("w5", "am2", "neg", "r2", "p1"),
                    wire("w6", "r1", "p2", "j2", "node"),
                    wire("w7", "r2", "p2", "j2", "node"),
                    wire("w8", "j2", "node", "j3", "node"),
                    wire("w9", "i1", "in", "j3", "node"),
                    wire("w10", "j3", "node", "g1", "gnd")
                )
            )
        ),

        // 7
        LearningExample(
            id = "ex_07_led",
            number = 7,
            title = "LED Circuit",
            category = "Semiconductors",
            difficulty = "Beginner",
            summary = "Drive a Red LED safely from a 5 V supply using a 150 Ω current-limiting resistor.",
            howItWorks = listOf(
                "An LED drops ~2.0 V when forward biased.",
                "Series resistor R1 (150 Ω) limits current to (5 - 2) / 150 ≈ 20 mA."
            ),
            currentFlow = "Current flows from 5 V source through R1 and forward through LED1 to Ground.",
            keyFormulas = listOf(
                KeyFormula("Current-Limiting R", "R = (V_s - V_f) / I_LED", "(5 V - 2 V) / 20 mA = 150 Ω")
            ),
            expectedObservations = listOf("LED1 glows brightly at ~19.8 mA."),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex7",
                name = "07 · LED & Limiting Resistor",
                components = listOf(
                    comp("v1", ComponentType.DC_VOLTAGE_SOURCE, "V1", 200f, 240f, 0, mapOf("voltage" to 5.0, "internalResistance" to 0.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 340f, 160f, 0, mapOf("resistance" to 150.0)),
                    comp("d1", ComponentType.LED, "LED1", 500f, 240f, 90, mapOf("color" to "red", "forwardVoltage" to 2.0, "ratedCurrent" to 20.0), mapOf("ratedCurrent" to "mA")),
                    comp("j1", ComponentType.JUNCTION, "J1", 200f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 200f, 380f)
                ),
                wires = listOf(
                    wire("w1", "v1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "d1", "anode"),
                    wire("w3", "d1", "cathode", "j1", "node"),
                    wire("w4", "v1", "neg", "j1", "node"),
                    wire("w5", "j1", "node", "g1", "gnd")
                )
            )
        ),

        // 8
        LearningExample(
            id = "ex_08_diode_rectifier",
            number = 8,
            title = "Diode Rectifier",
            category = "Semiconductors",
            difficulty = "Intermediate",
            summary = "Observe half-wave AC-to-DC rectification using a silicon diode and resistive load.",
            howItWorks = listOf(
                "AC source generates a 10 V peak, 60 Hz sine wave.",
                "During positive half-cycles D1 conducts (Vout ≈ Vin - 0.7 V); negative half-cycles are blocked."
            ),
            currentFlow = "Current pulses through D1 and R1 only during positive half-cycles.",
            keyFormulas = listOf(
                KeyFormula("Peak Output", "V_out,pk = V_in,pk - V_f", "10 V - 0.7 V = 9.3 V")
            ),
            expectedObservations = listOf("Transient graph shows half-wave rectified positive pulses peaking near 9.3 V."),
            recommendedMode = SimulationMode.TRANSIENT,
            recommendedDuration = 0.04,
            recommendedStep = 0.0002,
            circuit = CircuitDocument(
                id = "ex8",
                name = "08 · Half-Wave Diode Rectifier",
                components = listOf(
                    comp("vac1", ComponentType.AC_VOLTAGE_SOURCE, "VAC1", 200f, 240f, 0, mapOf("amplitude" to 10.0, "frequency" to 60.0)),
                    comp("d1", ComponentType.DIODE, "D1", 360f, 160f, 0, mapOf("forwardVoltage" to 0.7)),
                    comp("r1", ComponentType.RESISTOR, "R1", 500f, 240f, 90, mapOf("resistance" to 1.0), mapOf("resistance" to "kΩ")),
                    comp("j1", ComponentType.JUNCTION, "J1", 200f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 200f, 380f)
                ),
                wires = listOf(
                    wire("w1", "vac1", "pos", "d1", "anode"),
                    wire("w2", "d1", "cathode", "r1", "p1"),
                    wire("w3", "r1", "p2", "j1", "node"),
                    wire("w4", "vac1", "neg", "j1", "node"),
                    wire("w5", "j1", "node", "g1", "gnd")
                )
            )
        ),

        // 9
        LearningExample(
            id = "ex_09_cap_charging",
            number = 9,
            title = "Capacitor Charging Circuit",
            category = "Transient & AC",
            difficulty = "Beginner",
            summary = "Watch a 100 µF capacitor charge exponentially toward 10 V through a 1 kΩ resistor.",
            howItWorks = listOf(
                "At t = 0, C1 starts at 0 V, so charging current starts at 10 mA.",
                "With τ = R × C = 100 ms, C1 reaches 63.2% (6.32 V) at t = 100 ms."
            ),
            currentFlow = "Charging current decays exponentially from 10 mA toward 0 as C1 charges.",
            keyFormulas = listOf(
                KeyFormula("Time Constant", "τ = R × C", "1 kΩ × 100 µF = 100 ms"),
                KeyFormula("Charging Curve", "V_C(t) = V_s (1 - e^(-t/τ))", "6.32 V at 1τ, 9.93 V at 5τ")
            ),
            expectedObservations = listOf("Transient curve rises smoothly to 9.93 V over 0.5 s."),
            recommendedMode = SimulationMode.TRANSIENT,
            recommendedDuration = 0.5,
            recommendedStep = 0.002,
            circuit = CircuitDocument(
                id = "ex9",
                name = "09 · Capacitor Charging (RC)",
                components = listOf(
                    comp("v1", ComponentType.DC_VOLTAGE_SOURCE, "V1", 200f, 240f, 0, mapOf("voltage" to 10.0, "internalResistance" to 0.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 360f, 160f, 0, mapOf("resistance" to 1.0), mapOf("resistance" to "kΩ")),
                    comp("c1", ComponentType.CAPACITOR, "C1", 500f, 240f, 90, mapOf("capacitance" to 100.0, "initialVoltage" to 0.0), mapOf("capacitance" to "µF")),
                    comp("j1", ComponentType.JUNCTION, "J1", 200f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 200f, 380f)
                ),
                wires = listOf(
                    wire("w1", "v1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "c1", "p1"),
                    wire("w3", "c1", "p2", "j1", "node"),
                    wire("w4", "v1", "neg", "j1", "node"),
                    wire("w5", "j1", "node", "g1", "gnd")
                )
            )
        ),

        // 10
        LearningExample(
            id = "ex_10_rc_circuit",
            number = 10,
            title = "RC Circuit",
            category = "Transient & AC",
            difficulty = "Intermediate",
            summary = "Examine an RC low-pass filter in AC Frequency Sweep.",
            howItWorks = listOf(
                "1 kΩ and 1 µF form a low-pass filter with cutoff fc = 1/(2πRC) ≈ 159.15 Hz.",
                "Above fc, output gain rolls off at -20 dB/decade."
            ),
            currentFlow = "Alternating current flows through R1 and C1 at the generator frequency.",
            keyFormulas = listOf(
                KeyFormula("Cutoff Frequency", "f_c = 1 / (2π R C)", "≈ 159.15 Hz (-3.01 dB)")
            ),
            expectedObservations = listOf("AC Sweep shows -3 dB corner near 159 Hz and -45° phase."),
            recommendedMode = SimulationMode.AC,
            circuit = CircuitDocument(
                id = "ex10",
                name = "10 · RC Low-Pass Filter",
                components = listOf(
                    comp("vac1", ComponentType.AC_VOLTAGE_SOURCE, "VAC1", 200f, 240f, 0, mapOf("amplitude" to 5.0, "frequency" to 160.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 360f, 160f, 0, mapOf("resistance" to 1.0), mapOf("resistance" to "kΩ")),
                    comp("c1", ComponentType.CAPACITOR, "C1", 500f, 240f, 90, mapOf("capacitance" to 1.0), mapOf("capacitance" to "µF")),
                    comp("j1", ComponentType.JUNCTION, "J1", 200f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 200f, 380f)
                ),
                wires = listOf(
                    wire("w1", "vac1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "c1", "p1"),
                    wire("w3", "c1", "p2", "j1", "node"),
                    wire("w4", "vac1", "neg", "j1", "node"),
                    wire("w5", "j1", "node", "g1", "gnd")
                )
            )
        ),

        // 11
        LearningExample(
            id = "ex_11_rl_circuit",
            number = 11,
            title = "RL Circuit",
            category = "Transient & AC",
            difficulty = "Intermediate",
            summary = "Observe inductor current ramp-up with time constant τ = L / R.",
            howItWorks = listOf(
                "Inductor L1 (500 mH) opposes sudden current changes.",
                "Current ramps exponentially toward 10 V / 100 Ω = 100 mA with τ = 5 ms."
            ),
            currentFlow = "Current ramps from 0 mA to 100 mA as magnetic energy builds in L1.",
            keyFormulas = listOf(
                KeyFormula("RL Time Constant", "τ = L / R", "500 mH / 100 Ω = 5 ms")
            ),
            expectedObservations = listOf("I(L1) reaches ~63.2 mA at t = 5 ms."),
            recommendedMode = SimulationMode.TRANSIENT,
            recommendedDuration = 0.025,
            recommendedStep = 0.00015,
            circuit = CircuitDocument(
                id = "ex11",
                name = "11 · RL Transient Circuit",
                components = listOf(
                    comp("v1", ComponentType.DC_VOLTAGE_SOURCE, "V1", 200f, 240f, 0, mapOf("voltage" to 10.0, "internalResistance" to 0.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 360f, 160f, 0, mapOf("resistance" to 100.0)),
                    comp("l1", ComponentType.INDUCTOR, "L1", 500f, 240f, 90, mapOf("inductance" to 500.0, "seriesResistance" to 0.1), mapOf("inductance" to "mH", "seriesResistance" to "Ω")),
                    comp("j1", ComponentType.JUNCTION, "J1", 200f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 200f, 380f)
                ),
                wires = listOf(
                    wire("w1", "v1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "l1", "p1"),
                    wire("w3", "l1", "p2", "j1", "node"),
                    wire("w4", "v1", "neg", "j1", "node"),
                    wire("w5", "j1", "node", "g1", "gnd")
                )
            )
        ),

        // 12
        LearningExample(
            id = "ex_12_transistor_switch",
            number = 12,
            title = "Transistor Switching Circuit",
            category = "Semiconductors",
            difficulty = "Intermediate",
            summary = "Use a small base current through an NPN BJT to switch a higher-current LED load.",
            howItWorks = listOf(
                "With SW1 closed, ~0.43 mA flows through RB (10 kΩ) into Q1 Base.",
                "Q1 saturates, conducting ~13 mA through RC (220 Ω) and LED1."
            ),
            currentFlow = "Small base current controls larger collector load current through LED1.",
            keyFormulas = listOf(
                KeyFormula("Base Current", "I_B = (V_in - V_BE) / R_B", "(5 - 0.7) / 10k = 0.43 mA")
            ),
            expectedObservations = listOf("Toggle SW1 to turn LED1 ON and OFF cleanly."),
            recommendedMode = SimulationMode.DC,
            circuit = CircuitDocument(
                id = "ex12",
                name = "12 · NPN Transistor Switch",
                components = listOf(
                    comp("v1", ComponentType.DC_VOLTAGE_SOURCE, "V1", 160f, 260f, 0, mapOf("voltage" to 5.0, "internalResistance" to 0.0)),
                    comp("j_vcc", ComponentType.JUNCTION, "J_VCC", 160f, 120f),
                    comp("sw1", ComponentType.SPST_SWITCH, "SW1", 240f, 260f, 0, mapOf("closed" to true)),
                    comp("rb", ComponentType.RESISTOR, "RB", 340f, 260f, 0, mapOf("resistance" to 10.0), mapOf("resistance" to "kΩ")),
                    comp("q1", ComponentType.NPN_TRANSISTOR, "Q1", 460f, 260f, 0, mapOf("beta" to 100.0, "vbe" to 0.7)),
                    comp("rc", ComponentType.RESISTOR, "RC", 480f, 140f, 90, mapOf("resistance" to 220.0)),
                    comp("led1", ComponentType.LED, "LED1", 480f, 180f, 90, mapOf("color" to "green", "forwardVoltage" to 2.0, "ratedCurrent" to 20.0), mapOf("ratedCurrent" to "mA")),
                    comp("j_gnd", ComponentType.JUNCTION, "J_GND", 160f, 360f),
                    comp("g1", ComponentType.GROUND, "GND1", 160f, 400f)
                ),
                wires = listOf(
                    wire("w1", "v1", "pos", "j_vcc", "node"),
                    wire("w2", "j_vcc", "node", "sw1", "p1"),
                    wire("w3", "sw1", "p2", "rb", "p1"),
                    wire("w4", "rb", "p2", "q1", "base"),
                    wire("w5", "j_vcc", "node", "rc", "p1"),
                    wire("w6", "rc", "p2", "led1", "anode"),
                    wire("w7", "led1", "cathode", "q1", "collector"),
                    wire("w8", "q1", "emitter", "j_gnd", "node"),
                    wire("w9", "v1", "neg", "j_gnd", "node"),
                    wire("w10", "j_gnd", "node", "g1", "gnd")
                )
            )
        ),

        // 13
        LearningExample(
            id = "ex_13_bridge_rectifier",
            number = 13,
            title = "Bridge Rectifier",
            category = "Semiconductors",
            difficulty = "Advanced",
            summary = "Convert AC into smoothed DC using a full-wave bridge and 470 µF filter capacitor.",
            howItWorks = listOf(
                "BR1 steers both AC half-cycles in the same direction into R1.",
                "C1 smooths the rectified pulses to ~10.4 V DC."
            ),
            currentFlow = "Both positive and negative AC half-cycles deliver positive current to R1.",
            keyFormulas = listOf(
                KeyFormula("Peak DC Output", "V_DC,pk = V_AC,pk - 2 V_f", "12 V - 1.4 V = 10.6 V")
            ),
            expectedObservations = listOf("Transient waveform stabilizes near +10.4 V DC."),
            recommendedMode = SimulationMode.TRANSIENT,
            recommendedDuration = 0.05,
            recommendedStep = 0.0002,
            circuit = CircuitDocument(
                id = "ex13",
                name = "13 · Full-Wave Bridge Rectifier",
                components = listOf(
                    comp("vac1", ComponentType.AC_VOLTAGE_SOURCE, "VAC1", 180f, 240f, 0, mapOf("amplitude" to 12.0, "frequency" to 60.0)),
                    comp("br1", ComponentType.BRIDGE_RECTIFIER, "BR1", 340f, 240f, 0, mapOf("forwardVoltage" to 0.7)),
                    comp("c1", ComponentType.POLARIZED_CAPACITOR, "C1", 480f, 240f, 90, mapOf("capacitance" to 470.0), mapOf("capacitance" to "µF")),
                    comp("r1", ComponentType.RESISTOR, "R1", 600f, 240f, 90, mapOf("resistance" to 1.0), mapOf("resistance" to "kΩ")),
                    comp("j_pos", ComponentType.JUNCTION, "J_POS", 480f, 160f),
                    comp("j_neg", ComponentType.JUNCTION, "J_NEG", 480f, 320f),
                    comp("g1", ComponentType.GROUND, "GND1", 480f, 380f)
                ),
                wires = listOf(
                    wire("w1", "vac1", "pos", "br1", "ac1"),
                    wire("w2", "vac1", "neg", "br1", "ac2"),
                    wire("w3", "br1", "pos", "j_pos", "node"),
                    wire("w4", "j_pos", "node", "c1", "pos"),
                    wire("w5", "j_pos", "node", "r1", "p1"),
                    wire("w6", "br1", "neg", "j_neg", "node"),
                    wire("w7", "c1", "neg", "j_neg", "node"),
                    wire("w8", "r1", "p2", "j_neg", "node"),
                    wire("w9", "j_neg", "node", "g1", "gnd")
                )
            )
        ),

        // 14
        LearningExample(
            id = "ex_14_basic_ac",
            number = 14,
            title = "Basic AC Circuit",
            category = "Transient & AC",
            difficulty = "Beginner",
            summary = "Visualize sinusoidal alternating voltage and current across a resistive load.",
            howItWorks = listOf(
                "AC source oscillates as V(t) = 10 sin(2π·60·t).",
                "Across 100 Ω, peak current is 100 mA in phase with voltage."
            ),
            currentFlow = "Current reverses direction every half-cycle (8.33 ms) at 60 Hz.",
            keyFormulas = listOf(
                KeyFormula("RMS Voltage", "V_rms = V_peak / √2", "10 / 1.414 = 7.07 Vrms"),
                KeyFormula("Peak Current", "I_peak = V_peak / R", "10 V / 100 Ω = 100 mA")
            ),
            expectedObservations = listOf("Transient viewer shows clean 60 Hz sine waves."),
            recommendedMode = SimulationMode.TRANSIENT,
            recommendedDuration = 0.035,
            recommendedStep = 0.00015,
            circuit = CircuitDocument(
                id = "ex14",
                name = "14 · Basic AC Sine Circuit",
                components = listOf(
                    comp("vac1", ComponentType.AC_VOLTAGE_SOURCE, "VAC1", 220f, 240f, 0, mapOf("amplitude" to 10.0, "frequency" to 60.0)),
                    comp("r1", ComponentType.RESISTOR, "R1", 420f, 240f, 90, mapOf("resistance" to 100.0)),
                    comp("j1", ComponentType.JUNCTION, "J1", 220f, 340f),
                    comp("g1", ComponentType.GROUND, "GND1", 220f, 380f)
                ),
                wires = listOf(
                    wire("w1", "vac1", "pos", "r1", "p1"),
                    wire("w2", "r1", "p2", "j1", "node"),
                    wire("w3", "vac1", "neg", "j1", "node"),
                    wire("w4", "j1", "node", "g1", "gnd")
                )
            )
        )
    )
}

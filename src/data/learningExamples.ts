import { CircuitComponent, LearningExample, Wire } from '../types/circuit';
import { getDefaultProperties } from '../utils/geometry';

function comp(
  id: string,
  type: CircuitComponent['type'],
  refName: string,
  x: number,
  y: number,
  rotation = 0,
  properties: Record<string, number | string | boolean> = {},
  units: Record<string, string> = {}
): CircuitComponent {
  const defaults = getDefaultProperties(type);
  return {
    id,
    type,
    refName,
    x,
    y,
    rotation,
    properties: { ...defaults.properties, ...properties },
    units: { ...defaults.units, ...units },
  };
}

function wire(
  id: string,
  c1: string,
  t1: string,
  c2: string,
  t2: string
): Wire {
  return {
    id,
    from: { componentId: c1, terminalId: t1 },
    to: { componentId: c2, terminalId: t2 },
  };
}

export const LEARNING_EXAMPLES: LearningExample[] = [
  // 1. Simple Battery and Resistor Circuit
  {
    id: 'ex_01_simple_dc',
    number: 1,
    title: 'Simple Battery and Resistor Circuit',
    category: 'DC Fundamentals',
    difficulty: 'Beginner',
    summary: 'Explore Ohm’s Law (V = I × R) with a 12 V DC battery and a 100 Ω resistor.',
    howItWorks: [
      'A 12 V DC battery creates an electrical potential difference between its positive (+) and negative (-) terminals.',
      'When connected through resistor R1 (100 Ω) in a closed loop with a 0 V Ground reference, steady DC current flows.',
      'All 12 V of electrical potential drops across R1, converting electrical energy into heat (P = V × I = 1.44 W).',
    ],
    currentFlow: 'Conventional current leaves B1 (+), flows clockwise through R1 from left to right, and returns to B1 (-) and Ground.',
    keyFormulas: [
      { name: "Ohm's Law", formula: 'I = V / R', note: '12 V / 100 Ω = 120 mA' },
      { name: 'Power Dissipation', formula: 'P = V × I = I²R', note: '12 V × 0.12 A = 1.44 W' },
    ],
    expectedObservations: [
      'Node N1 sits at +12.00 V; Ground node 0 is at 0.00 V.',
      'Current through R1 is exactly 120.0 mA (with internal R = 0 Ω).',
      'Power dissipated in R1 is 1.44 W.',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '01 · Simple Battery & Resistor',
      description: 'Ohm’s Law verification: 12 V battery driving a 100 Ω load.',
      components: [
        comp('b1', 'dc_battery', 'B1', 240, 240, 90, { voltage: 12, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('r1', 'resistor', 'R1', 440, 240, 90, { resistance: 100, tolerance: '5', powerRating: 2 }, { resistance: 'Ω' }),
        comp('j1', 'junction', 'J1', 240, 340, 0),
        comp('g1', 'ground', 'GND1', 240, 380, 0),
      ],
      wires: [
        wire('w1', 'b1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'j1', 'node'),
        wire('w3', 'b1', 'neg', 'j1', 'node'),
        wire('w4', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 2. Series Resistor Circuit
  {
    id: 'ex_02_series',
    number: 2,
    title: 'Series Resistor Circuit',
    category: 'DC Fundamentals',
    difficulty: 'Beginner',
    summary: 'Observe how resistance adds in series and how the same current flows through every resistor.',
    howItWorks: [
      'Resistors R1 (100 Ω) and R2 (200 Ω) are connected end-to-end in a single loop, so every electron passes through both.',
      'Total equivalent resistance is the sum: R_total = R1 + R2 = 300 Ω.',
      'By Kirchhoff’s Voltage Law (KVL), the 12 V source splits proportionally across R1 (4 V) and R2 (8 V).',
    ],
    currentFlow: 'A single uniform current of I = 12 V / 300 Ω = 40 mA circulates clockwise around the loop.',
    keyFormulas: [
      { name: 'Series Resistance', formula: 'R_eq = R1 + R2', note: '100 Ω + 200 Ω = 300 Ω' },
      { name: 'Total Current', formula: 'I = V / R_eq', note: '12 V / 300 Ω = 40 mA' },
      { name: 'Voltage Drops', formula: 'V1 = I·R1, V2 = I·R2', note: 'V1 = 4 V, V2 = 8 V (Sum = 12 V)' },
    ],
    expectedObservations: [
      'Current in B1, R1, and R2 is identical: 40.0 mA.',
      'Voltage between R1 and R2 is 8.00 V.',
      'R1 drops 4.00 V (160 mW) and R2 drops 8.00 V (320 mW).',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '02 · Series Resistor Circuit',
      components: [
        comp('b1', 'dc_battery', 'B1', 220, 240, 90, { voltage: 12, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('r1', 'resistor', 'R1', 360, 140, 0, { resistance: 100, tolerance: '5', powerRating: 0.5 }, { resistance: 'Ω' }),
        comp('r2', 'resistor', 'R2', 500, 240, 90, { resistance: 200, tolerance: '5', powerRating: 0.5 }, { resistance: 'Ω' }),
        comp('j1', 'junction', 'J1', 220, 340, 0),
        comp('g1', 'ground', 'GND1', 220, 380, 0),
      ],
      wires: [
        wire('w1', 'b1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'r2', 'p1'),
        wire('w3', 'r2', 'p2', 'j1', 'node'),
        wire('w4', 'b1', 'neg', 'j1', 'node'),
        wire('w5', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 3. Parallel Resistor Circuit
  {
    id: 'ex_03_parallel',
    number: 3,
    title: 'Parallel Resistor Circuit',
    category: 'DC Fundamentals',
    difficulty: 'Beginner',
    summary: 'See how voltage remains identical across parallel branches while total current splits.',
    howItWorks: [
      'Both R1 (100 Ω) and R2 (200 Ω) are connected directly across the 12 V supply rails.',
      'Each branch sees the full 12 V independently, drawing I1 = 120 mA and I2 = 60 mA.',
      'Total source current equals the sum of branch currents (KCL): I_total = 120 mA + 60 mA = 180 mA.',
    ],
    currentFlow: 'Total current of 180 mA leaves B1 (+), splits at junction J1 into 120 mA (R1) and 60 mA (R2), and recombines at J2.',
    keyFormulas: [
      { name: 'Parallel Resistance', formula: '1/R_eq = 1/R1 + 1/R2', note: 'R_eq = (100×200)/(100+200) = 66.67 Ω' },
      { name: 'KCL Current Sum', formula: 'I_total = I1 + I2', note: '120 mA + 60 mA = 180 mA' },
    ],
    expectedObservations: [
      'Equivalent resistance is 66.67 Ω — smaller than either resistor alone.',
      'Both resistors drop 12.00 V.',
      'Total power supplied is 2.16 W (1.44 W in R1 + 0.72 W in R2).',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '03 · Parallel Resistor Circuit',
      components: [
        comp('b1', 'dc_battery', 'B1', 200, 240, 90, { voltage: 12, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('j1', 'junction', 'J1', 360, 140, 0),
        comp('j2', 'junction', 'J2', 360, 340, 0),
        comp('r1', 'resistor', 'R1', 360, 240, 90, { resistance: 100, tolerance: '5', powerRating: 2 }, { resistance: 'Ω' }),
        comp('r2', 'resistor', 'R2', 520, 240, 90, { resistance: 200, tolerance: '5', powerRating: 1 }, { resistance: 'Ω' }),
        comp('j3', 'junction', 'J3', 200, 340, 0),
        comp('g1', 'ground', 'GND1', 200, 380, 0),
      ],
      wires: [
        wire('w1', 'b1', 'pos', 'j1', 'node'),
        wire('w2', 'j1', 'node', 'r1', 'p1'),
        wire('w3', 'j1', 'node', 'r2', 'p1'),
        wire('w4', 'r1', 'p2', 'j2', 'node'),
        wire('w5', 'r2', 'p2', 'j2', 'node'),
        wire('w6', 'j2', 'node', 'j3', 'node'),
        wire('w7', 'b1', 'neg', 'j3', 'node'),
        wire('w8', 'j3', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 4. Mixed Series-Parallel Circuit
  {
    id: 'ex_04_mixed',
    number: 4,
    title: 'Mixed Series-Parallel Circuit',
    category: 'DC Fundamentals',
    difficulty: 'Intermediate',
    summary: 'Analyze a series resistor R1 feeding a parallel combination of R2 and R3.',
    howItWorks: [
      'Resistors R2 (200 Ω) and R3 (200 Ω) are wired in parallel, creating an equivalent block of R2||R3 = 100 Ω.',
      'That 100 Ω parallel block is in series with R1 (100 Ω), making R_total = 100 + 100 = 200 Ω.',
      'From the 12 V battery, total current is 12 V / 200 Ω = 60 mA, splitting evenly (30 mA each) between R2 and R3.',
    ],
    currentFlow: '60 mA flows through R1, then splits into 30 mA through R2 and 30 mA through R3 before returning to Ground.',
    keyFormulas: [
      { name: 'Parallel Block', formula: 'R_p = (R2 × R3) / (R2 + R3)', note: '200 || 200 = 100 Ω' },
      { name: 'Total Resistance', formula: 'R_eq = R1 + R_p', note: '100 + 100 = 200 Ω' },
      { name: 'Branch Currents', formula: 'I2 = I3 = I_total / 2', note: '30 mA each' },
    ],
    expectedObservations: [
      'Voltage across R1 is 6.00 V; voltage at the R2/R3 node is 6.00 V.',
      'R1 carries 60 mA; R2 and R3 each carry 30 mA.',
      'Equivalent circuit resistance is exactly 200 Ω.',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '04 · Mixed Series-Parallel',
      components: [
        comp('b1', 'dc_battery', 'B1', 180, 240, 90, { voltage: 12, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('r1', 'resistor', 'R1', 300, 140, 0, { resistance: 100 }, { resistance: 'Ω' }),
        comp('j1', 'junction', 'J1', 420, 140, 0),
        comp('r2', 'resistor', 'R2', 420, 240, 90, { resistance: 200 }, { resistance: 'Ω' }),
        comp('r3', 'resistor', 'R3', 560, 240, 90, { resistance: 200 }, { resistance: 'Ω' }),
        comp('j2', 'junction', 'J2', 420, 340, 0),
        comp('j3', 'junction', 'J3', 180, 340, 0),
        comp('g1', 'ground', 'GND1', 180, 380, 0),
      ],
      wires: [
        wire('w1', 'b1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'j1', 'node'),
        wire('w3', 'j1', 'node', 'r2', 'p1'),
        wire('w4', 'j1', 'node', 'r3', 'p1'),
        wire('w5', 'r2', 'p2', 'j2', 'node'),
        wire('w6', 'r3', 'p2', 'j2', 'node'),
        wire('w7', 'j2', 'node', 'j3', 'node'),
        wire('w8', 'b1', 'neg', 'j3', 'node'),
        wire('w9', 'j3', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 5. Voltage Divider
  {
    id: 'ex_05_voltage_divider',
    number: 5,
    title: 'Voltage Divider',
    category: 'Dividers & Networks',
    difficulty: 'Beginner',
    summary: 'Step down a 10 V supply to an exact 3.33 V reference using two series resistors.',
    howItWorks: [
      'A voltage divider scales down an input voltage Vin using two resistors R1 (2 kΩ) and R2 (1 kΩ) in series.',
      'The output voltage Vout is tapped at the junction between R1 and R2, measured against Ground by a Voltmeter.',
      'Changing the ratio of R2 / (R1 + R2) directly adjusts the output voltage.',
    ],
    currentFlow: 'A small bias current I = 10 V / 3 kΩ = 3.33 mA flows down through R1 and R2 to Ground.',
    keyFormulas: [
      { name: 'Voltage Divider Rule', formula: 'V_out = V_in × R2 / (R1 + R2)', note: '10 V × 1k / (2k + 1k) = 3.333 V' },
      { name: 'Divider Current', formula: 'I = V_in / (R1 + R2)', note: '3.33 mA' },
    ],
    expectedObservations: [
      'Voltmeter VM1 reads +3.33 V at the divider midpoint.',
      'R1 drops 6.67 V; R2 drops 3.33 V.',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '05 · Voltage Divider',
      components: [
        comp('v1', 'dc_voltage_source', 'V1', 220, 240, 0, { voltage: 10, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('r1', 'resistor', 'R1', 380, 180, 90, { resistance: 2, tolerance: '1' }, { resistance: 'kΩ' }),
        comp('j1', 'junction', 'J1', 380, 240, 0),
        comp('r2', 'resistor', 'R2', 380, 300, 90, { resistance: 1, tolerance: '1' }, { resistance: 'kΩ' }),
        comp('vm1', 'voltmeter', 'VM1', 540, 240, 90, {}),
        comp('j2', 'junction', 'J2', 220, 360, 0),
        comp('g1', 'ground', 'GND1', 220, 400, 0),
      ],
      wires: [
        wire('w1', 'v1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'j1', 'node'),
        wire('w3', 'j1', 'node', 'r2', 'p1'),
        wire('w4', 'j1', 'node', 'vm1', 'pos'),
        wire('w5', 'r2', 'p2', 'j2', 'node'),
        wire('w6', 'vm1', 'neg', 'j2', 'node'),
        wire('w7', 'v1', 'neg', 'j2', 'node'),
        wire('w8', 'j2', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 6. Current Divider
  {
    id: 'ex_06_current_divider',
    number: 6,
    title: 'Current Divider',
    category: 'Dividers & Networks',
    difficulty: 'Intermediate',
    summary: 'Divide a 100 mA constant current source inversely between parallel 100 Ω and 300 Ω branches.',
    howItWorks: [
      'A 100 mA constant current source drives two parallel resistors R1 (100 Ω) and R2 (300 Ω).',
      'More current takes the path of lower resistance: R1 receives 3× as much current as R2.',
      'Series Ammeters AM1 and AM2 measure the exact current in each branch.',
    ],
    currentFlow: '100 mA enters junction J1: 75 mA takes branch R1 (100 Ω) and 25 mA takes branch R2 (300 Ω).',
    keyFormulas: [
      { name: 'Current Divider R1', formula: 'I1 = I_s × R2 / (R1 + R2)', note: '100 mA × 300 / 400 = 75 mA' },
      { name: 'Current Divider R2', formula: 'I2 = I_s × R1 / (R1 + R2)', note: '100 mA × 100 / 400 = 25 mA' },
    ],
    expectedObservations: [
      'Ammeter AM1 reads 75.0 mA; Ammeter AM2 reads 25.0 mA.',
      'Node voltage across both branches is 7.50 V (75 mA × 100 Ω).',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '06 · Current Divider',
      components: [
        comp('i1', 'current_source', 'I1', 200, 240, 0, { current: 100, polarity: 'normal' }, { current: 'mA' }),
        comp('j1', 'junction', 'J1', 340, 140, 0),
        comp('am1', 'ammeter', 'AM1', 340, 200, 90, {}),
        comp('r1', 'resistor', 'R1', 340, 300, 90, { resistance: 100 }, { resistance: 'Ω' }),
        comp('am2', 'ammeter', 'AM2', 500, 200, 90, {}),
        comp('r2', 'resistor', 'R2', 500, 300, 90, { resistance: 300 }, { resistance: 'Ω' }),
        comp('j2', 'junction', 'J2', 340, 380, 0),
        comp('j3', 'junction', 'J3', 200, 380, 0),
        comp('g1', 'ground', 'GND1', 200, 420, 0),
      ],
      wires: [
        wire('w1', 'i1', 'out', 'j1', 'node'),
        wire('w2', 'j1', 'node', 'am1', 'pos'),
        wire('w3', 'am1', 'neg', 'r1', 'p1'),
        wire('w4', 'j1', 'node', 'am2', 'pos'),
        wire('w5', 'am2', 'neg', 'r2', 'p1'),
        wire('w6', 'r1', 'p2', 'j2', 'node'),
        wire('w7', 'r2', 'p2', 'j2', 'node'),
        wire('w8', 'j2', 'node', 'j3', 'node'),
        wire('w9', 'i1', 'in', 'j3', 'node'),
        wire('w10', 'j3', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 7. LED Circuit
  {
    id: 'ex_07_led',
    number: 7,
    title: 'LED Circuit',
    category: 'Semiconductors',
    difficulty: 'Beginner',
    summary: 'Drive a Red LED safely from a 5 V supply using a current-limiting resistor.',
    howItWorks: [
      'An LED is a semiconductor diode that drops approximately Vf ≈ 2.0 V when forward biased.',
      'Connecting an LED directly to 5 V would draw destructive current; series resistor R1 (150 Ω) limits current.',
      'The remaining voltage (5 V - 2.0 V = 3.0 V) drops across R1, setting I = 3.0 V / 150 Ω = 20 mA.',
    ],
    currentFlow: 'Current flows from 5 V source through R1, forward through the LED anode-to-cathode, and into Ground.',
    keyFormulas: [
      { name: 'Current-Limiting Resistor', formula: 'R = (V_s - V_f) / I_LED', note: '(5 V - 2 V) / 20 mA = 150 Ω' },
      { name: 'LED Power', formula: 'P_LED = V_f × I_LED', note: '2.0 V × 20 mA = 40 mW' },
    ],
    expectedObservations: [
      'LED1 illuminates brightly at ~20 mA forward current.',
      'Voltage across LED1 is ~2.00 V; voltage across R1 is ~3.00 V.',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '07 · LED & Limiting Resistor',
      components: [
        comp('v1', 'dc_voltage_source', 'V1', 200, 240, 0, { voltage: 5, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('r1', 'resistor', 'R1', 340, 160, 0, { resistance: 150 }, { resistance: 'Ω' }),
        comp('d1', 'led', 'LED1', 500, 240, 90, { color: 'red', forwardVoltage: 2.0, ratedCurrent: 20 }, { ratedCurrent: 'mA' }),
        comp('j1', 'junction', 'J1', 200, 340, 0),
        comp('g1', 'ground', 'GND1', 200, 380, 0),
      ],
      wires: [
        wire('w1', 'v1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'd1', 'anode'),
        wire('w3', 'd1', 'cathode', 'j1', 'node'),
        wire('w4', 'v1', 'neg', 'j1', 'node'),
        wire('w5', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 8. Diode Rectifier
  {
    id: 'ex_08_diode_rectifier',
    number: 8,
    title: 'Diode Rectifier',
    category: 'Semiconductors',
    difficulty: 'Intermediate',
    summary: 'Observe half-wave AC-to-DC rectification using a silicon diode and resistive load.',
    howItWorks: [
      'An AC source generates a 10 V peak, 60 Hz sine wave alternating positive and negative.',
      'During the positive half-cycle (V_in > 0.7 V), diode D1 conducts, delivering V_in - 0.7 V to load R1.',
      'During the negative half-cycle, D1 is reverse-biased and blocks current, keeping the load at 0 V.',
    ],
    currentFlow: 'Pulses of current flow through D1 and R1 only during the positive half of each 60 Hz cycle.',
    keyFormulas: [
      { name: 'Peak Output Voltage', formula: 'V_out,pk = V_in,pk - V_f', note: '10 V - 0.7 V = 9.3 V' },
      { name: 'Half-Wave DC Average', formula: 'V_avg ≈ V_out,pk / π', note: '≈ 2.96 V DC' },
    ],
    expectedObservations: [
      'Run Transient Analysis to see positive half-wave pulses peaking near +9.3 V and flat 0 V negative half-cycles.',
    ],
    recommendedMode: 'transient',
    recommendedDuration: 0.04,
    recommendedStep: 0.0002,
    circuit: {
      name: '08 · Half-Wave Diode Rectifier',
      components: [
        comp('vac1', 'ac_voltage_source', 'VAC1', 200, 240, 0, { amplitude: 10, frequency: 60, offset: 0, phase: 0 }, { amplitude: 'V', frequency: 'Hz', offset: 'V' }),
        comp('d1', 'diode', 'D1', 360, 160, 0, { forwardVoltage: 0.7, maxCurrent: 1 }),
        comp('r1', 'resistor', 'R1', 500, 240, 90, { resistance: 1, tolerance: '5' }, { resistance: 'kΩ' }),
        comp('j1', 'junction', 'J1', 200, 340, 0),
        comp('g1', 'ground', 'GND1', 200, 380, 0),
      ],
      wires: [
        wire('w1', 'vac1', 'pos', 'd1', 'anode'),
        wire('w2', 'd1', 'cathode', 'r1', 'p1'),
        wire('w3', 'r1', 'p2', 'j1', 'node'),
        wire('w4', 'vac1', 'neg', 'j1', 'node'),
        wire('w5', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 9. Capacitor Charging Circuit
  {
    id: 'ex_09_cap_charging',
    number: 9,
    title: 'Capacitor Charging Circuit',
    category: 'Transient & AC',
    difficulty: 'Beginner',
    summary: 'Watch a 100 µF capacitor charge exponentially toward 10 V through a 1 kΩ resistor.',
    howItWorks: [
      'Initially (t = 0), capacitor C1 is uncharged (0 V), so all 10 V drops across resistor R1 and initial current is I0 = 10 V / 1 kΩ = 10 mA.',
      'As charge accumulates on C1, its voltage rises exponentially while charging current decays toward zero.',
      'The RC time constant τ = R × C = 1 kΩ × 100 µF = 100 ms.',
    ],
    currentFlow: 'Charging current starts at 10 mA at t = 0 and decays exponentially as V_C approaches 10 V.',
    keyFormulas: [
      { name: 'Time Constant', formula: 'τ = R × C', note: '1 kΩ × 100 µF = 0.1 s (100 ms)' },
      { name: 'Charging Curve', formula: 'V_C(t) = V_s (1 - e^(-t/τ))', note: 'Reaches 63.2% (6.32 V) at t = 100 ms, 99.3% at 5τ = 500 ms' },
    ],
    expectedObservations: [
      'In Transient mode (0.5 s), V(C1) rises smoothly from 0 V to 6.32 V at 0.1 s and ~9.93 V at 0.5 s.',
    ],
    recommendedMode: 'transient',
    recommendedDuration: 0.5,
    recommendedStep: 0.002,
    circuit: {
      name: '09 · Capacitor Charging (RC)',
      components: [
        comp('v1', 'dc_voltage_source', 'V1', 200, 240, 0, { voltage: 10, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('r1', 'resistor', 'R1', 360, 160, 0, { resistance: 1 }, { resistance: 'kΩ' }),
        comp('c1', 'capacitor', 'C1', 500, 240, 90, { capacitance: 100, initialVoltage: 0 }, { capacitance: 'µF' }),
        comp('j1', 'junction', 'J1', 200, 340, 0),
        comp('g1', 'ground', 'GND1', 200, 380, 0),
      ],
      wires: [
        wire('w1', 'v1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'c1', 'p1'),
        wire('w3', 'c1', 'p2', 'j1', 'node'),
        wire('w4', 'v1', 'neg', 'j1', 'node'),
        wire('w5', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 10. RC Circuit (Low-Pass Filter)
  {
    id: 'ex_10_rc_circuit',
    number: 10,
    title: 'RC Circuit',
    category: 'Transient & AC',
    difficulty: 'Intermediate',
    summary: 'Examine an RC low-pass filter in AC Frequency Sweep and Transient time domain.',
    howItWorks: [
      'A 1 kΩ resistor and 1 µF capacitor form a first-order RC low-pass filter.',
      'At low frequencies, the capacitor has high reactance Xc = 1/(2πfC), so most input voltage appears at the output.',
      'Above the cutoff frequency fc = 1/(2πRC) ≈ 159.15 Hz, output amplitude rolls off at -20 dB/decade with -45° phase shift at fc.',
    ],
    currentFlow: 'Alternating current flows back and forth through R1 and C1 at the generator frequency.',
    keyFormulas: [
      { name: 'Cutoff Frequency', formula: 'f_c = 1 / (2π R C)', note: '1 / (2π × 1kΩ × 1µF) ≈ 159.15 Hz' },
      { name: 'Transfer Gain', formula: '|H(f)| = 1 / √(1 + (f / f_c)²)', note: '-3.01 dB at f = f_c' },
    ],
    expectedObservations: [
      'Switch to AC Analysis to see the Bode magnitude roll-off at ~159 Hz (-3 dB) and phase shift reaching -45°.',
    ],
    recommendedMode: 'ac',
    circuit: {
      name: '10 · RC Low-Pass Filter',
      components: [
        comp('vac1', 'ac_voltage_source', 'VAC1', 200, 240, 0, { amplitude: 5, frequency: 160, offset: 0, phase: 0 }, { amplitude: 'V', frequency: 'Hz', offset: 'V' }),
        comp('r1', 'resistor', 'R1', 360, 160, 0, { resistance: 1 }, { resistance: 'kΩ' }),
        comp('c1', 'capacitor', 'C1', 500, 240, 90, { capacitance: 1, initialVoltage: 0 }, { capacitance: 'µF' }),
        comp('j1', 'junction', 'J1', 200, 340, 0),
        comp('g1', 'ground', 'GND1', 200, 380, 0),
      ],
      wires: [
        wire('w1', 'vac1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'c1', 'p1'),
        wire('w3', 'c1', 'p2', 'j1', 'node'),
        wire('w4', 'vac1', 'neg', 'j1', 'node'),
        wire('w5', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 11. RL Circuit
  {
    id: 'ex_11_rl_circuit',
    number: 11,
    title: 'RL Circuit',
    category: 'Transient & AC',
    difficulty: 'Intermediate',
    summary: 'Observe inductor current ramp-up with time constant τ = L / R.',
    howItWorks: [
      'An inductor resists sudden changes in current (V = L·dI/dt).',
      'At t = 0 when 10 V is applied across R1 (100 Ω) and L1 (500 mH), initial current is 0 A and full 10 V appears across L1.',
      'Current rises exponentially toward steady-state I_max = 10 V / 100 Ω = 100 mA with time constant τ = L / R = 5 ms.',
    ],
    currentFlow: 'Current ramps smoothly from 0 mA up to 100 mA as magnetic energy builds in L1.',
    keyFormulas: [
      { name: 'RL Time Constant', formula: 'τ = L / R', note: '500 mH / 100 Ω = 5 ms' },
      { name: 'Current Growth', formula: 'I(t) = (V/R)(1 - e^(-t/τ))', note: 'Reaches 63.2 mA at t = 5 ms' },
    ],
    expectedObservations: [
      'In Transient mode (25 ms), inductor current rises exponentially to 100 mA while V(L1) decays from 10 V toward 0 V.',
    ],
    recommendedMode: 'transient',
    recommendedDuration: 0.025,
    recommendedStep: 0.00015,
    circuit: {
      name: '11 · RL Transient Circuit',
      components: [
        comp('v1', 'dc_voltage_source', 'V1', 200, 240, 0, { voltage: 10, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('r1', 'resistor', 'R1', 360, 160, 0, { resistance: 100 }, { resistance: 'Ω' }),
        comp('l1', 'inductor', 'L1', 500, 240, 90, { inductance: 500, initialCurrent: 0, seriesResistance: 0.1 }, { inductance: 'mH', seriesResistance: 'Ω' }),
        comp('j1', 'junction', 'J1', 200, 340, 0),
        comp('g1', 'ground', 'GND1', 200, 380, 0),
      ],
      wires: [
        wire('w1', 'v1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'l1', 'p1'),
        wire('w3', 'l1', 'p2', 'j1', 'node'),
        wire('w4', 'v1', 'neg', 'j1', 'node'),
        wire('w5', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 12. Transistor Switching Circuit
  {
    id: 'ex_12_transistor_switch',
    number: 12,
    title: 'Transistor Switching Circuit',
    category: 'Semiconductors',
    difficulty: 'Intermediate',
    summary: 'Use a small base current through an NPN BJT to switch a higher-current LED load.',
    howItWorks: [
      'A 5 V control signal passes through switch SW1 and base resistor R_B (10 kΩ) into the Base of NPN transistor Q1.',
      'With SW1 closed, V_BE ≈ 0.7 V and base current I_B ≈ 0.43 mA saturates Q1, turning ON the collector-emitter path.',
      'Collector current (~13.5 mA) flows through R_C (220 Ω) and LED1, illuminating LED1.',
    ],
    currentFlow: 'Small ~0.43 mA base current controls ~13.5 mA collector load current through LED1.',
    keyFormulas: [
      { name: 'Base Current', formula: 'I_B = (V_in - V_BE) / R_B', note: '(5 V - 0.7 V) / 10 kΩ ≈ 0.43 mA' },
      { name: 'Saturation Load Current', formula: 'I_C ≈ (V_CC - V_LED - V_CEsat) / R_C', note: '(5 - 2.0 - 0.15) / 220 ≈ 13 mA' },
    ],
    expectedObservations: [
      'Toggle SW1 open and closed on the canvas: LED1 turns ON/OFF cleanly via transistor Q1.',
    ],
    recommendedMode: 'dc',
    circuit: {
      name: '12 · NPN Transistor Switch',
      components: [
        comp('v1', 'dc_voltage_source', 'V1', 160, 260, 0, { voltage: 5, internalResistance: 0, polarity: 'normal' }, { voltage: 'V', internalResistance: 'Ω' }),
        comp('j_vcc', 'junction', 'J_VCC', 160, 120, 0),
        comp('sw1', 'spst_switch', 'SW1', 240, 260, 0, { closed: true }),
        comp('rb', 'resistor', 'RB', 340, 260, 0, { resistance: 10 }, { resistance: 'kΩ' }),
        comp('q1', 'npn_transistor', 'Q1', 460, 260, 0, { beta: 100, vbe: 0.7 }),
        comp('rc', 'resistor', 'RC', 480, 140, 90, { resistance: 220 }, { resistance: 'Ω' }),
        comp('led1', 'led', 'LED1', 480, 180, 90, { color: 'green', forwardVoltage: 2.0, ratedCurrent: 20 }, { ratedCurrent: 'mA' }),
        comp('j_gnd', 'junction', 'J_GND', 160, 360, 0),
        comp('g1', 'ground', 'GND1', 160, 400, 0),
      ],
      wires: [
        wire('w1', 'v1', 'pos', 'j_vcc', 'node'),
        wire('w2', 'j_vcc', 'node', 'sw1', 'p1'),
        wire('w3', 'sw1', 'p2', 'rb', 'p1'),
        wire('w4', 'rb', 'p2', 'q1', 'base'),
        wire('w5', 'j_vcc', 'node', 'rc', 'p1'),
        wire('w6', 'rc', 'p2', 'led1', 'anode'),
        wire('w7', 'led1', 'cathode', 'q1', 'collector'),
        wire('w8', 'q1', 'emitter', 'j_gnd', 'node'),
        wire('w9', 'v1', 'neg', 'j_gnd', 'node'),
        wire('w10', 'j_gnd', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 13. Bridge Rectifier
  {
    id: 'ex_13_bridge_rectifier',
    number: 13,
    title: 'Bridge Rectifier',
    category: 'Semiconductors',
    difficulty: 'Advanced',
    summary: 'Convert both halves of an AC sine wave into smoothed DC using a full-wave bridge and filter capacitor.',
    howItWorks: [
      'Four diodes inside BR1 steer both positive and negative AC half-cycles in the same direction into load R1.',
      'Filter capacitor C1 (470 µF) charges to the peak rectified voltage (~12 V - 1.4 V = 10.6 V) and supplies R1 between peaks.',
      'This produces low-ripple DC output across load R1.',
    ],
    currentFlow: 'On positive AC peaks current flows AC1 → (+) → Load → (-) → AC2; on negative peaks AC2 → (+) → Load → (-) → AC1.',
    keyFormulas: [
      { name: 'Peak DC Output', formula: 'V_DC,pk = V_AC,pk - 2 V_f', note: '12 V - 1.4 V = 10.6 V' },
      { name: 'Ripple Voltage', formula: 'V_ripple ≈ I_load / (2 f C)', note: 'Full-wave doubles ripple frequency to 120 Hz' },
    ],
    expectedObservations: [
      'In Transient mode, observe full-wave rectified DC voltage across R1 stabilized near +10.5 V with small ripple.',
    ],
    recommendedMode: 'transient',
    recommendedDuration: 0.05,
    recommendedStep: 0.0002,
    circuit: {
      name: '13 · Full-Wave Bridge Rectifier',
      components: [
        comp('vac1', 'ac_voltage_source', 'VAC1', 180, 240, 0, { amplitude: 12, frequency: 60, offset: 0, phase: 0 }, { amplitude: 'V', frequency: 'Hz', offset: 'V' }),
        comp('br1', 'bridge_rectifier', 'BR1', 340, 240, 0, { forwardVoltage: 0.7 }),
        comp('c1', 'polarized_capacitor', 'C1', 480, 240, 90, { capacitance: 470, initialVoltage: 0, maxVoltage: 25 }, { capacitance: 'µF' }),
        comp('r1', 'resistor', 'R1', 600, 240, 90, { resistance: 1 }, { resistance: 'kΩ' }),
        comp('j_pos', 'junction', 'J_POS', 480, 160, 0),
        comp('j_neg', 'junction', 'J_NEG', 480, 320, 0),
        comp('g1', 'ground', 'GND1', 480, 380, 0),
      ],
      wires: [
        wire('w1', 'vac1', 'pos', 'br1', 'ac1'),
        wire('w2', 'vac1', 'neg', 'br1', 'ac2'),
        wire('w3', 'br1', 'pos', 'j_pos', 'node'),
        wire('w4', 'j_pos', 'node', 'c1', 'pos'),
        wire('w5', 'j_pos', 'node', 'r1', 'p1'),
        wire('w6', 'br1', 'neg', 'j_neg', 'node'),
        wire('w7', 'c1', 'neg', 'j_neg', 'node'),
        wire('w8', 'r1', 'p2', 'j_neg', 'node'),
        wire('w9', 'j_neg', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },

  // 14. Basic AC Circuit
  {
    id: 'ex_14_basic_ac',
    number: 14,
    title: 'Basic AC Circuit',
    category: 'Transient & AC',
    difficulty: 'Beginner',
    summary: 'Visualize sinusoidal alternating voltage and current across a resistive load.',
    howItWorks: [
      'An AC source oscillates smoothly as V(t) = 10 sin(2π · 60 · t), reversing polarity 120 times per second (60 Hz).',
      'In a purely resistive load R1 (100 Ω), current is strictly in phase with voltage: I(t) = V(t) / R.',
      'Peak current is 100 mA, RMS voltage is 7.07 V, and average power is P_avg = V_rms × I_rms = 0.50 W.',
    ],
    currentFlow: 'Current alternates direction every half-cycle (8.33 ms) at 60 Hz, peaking at ±100 mA.',
    keyFormulas: [
      { name: 'RMS Voltage', formula: 'V_rms = V_peak / √2', note: '10 V / 1.414 = 7.07 Vrms' },
      { name: 'Peak Current', formula: 'I_peak = V_peak / R', note: '10 V / 100 Ω = 100 mA' },
      { name: 'Average Power', formula: 'P_avg = V_peak² / (2R)', note: '100 / 200 = 0.50 W' },
    ],
    expectedObservations: [
      'In Transient mode (33 ms ≈ 2 full 60 Hz cycles), see clean sine waveforms for V(N1) (±10 V) and I(R1) (±100 mA).',
    ],
    recommendedMode: 'transient',
    recommendedDuration: 0.035,
    recommendedStep: 0.00015,
    circuit: {
      name: '14 · Basic AC Sine Circuit',
      components: [
        comp('vac1', 'ac_voltage_source', 'VAC1', 220, 240, 0, { amplitude: 10, frequency: 60, offset: 0, phase: 0 }, { amplitude: 'V', frequency: 'Hz', offset: 'V' }),
        comp('r1', 'resistor', 'R1', 420, 240, 90, { resistance: 100 }, { resistance: 'Ω' }),
        comp('j1', 'junction', 'J1', 220, 340, 0),
        comp('g1', 'ground', 'GND1', 220, 380, 0),
      ],
      wires: [
        wire('w1', 'vac1', 'pos', 'r1', 'p1'),
        wire('w2', 'r1', 'p2', 'j1', 'node'),
        wire('w3', 'vac1', 'neg', 'j1', 'node'),
        wire('w4', 'j1', 'node', 'g1', 'gnd'),
      ],
      labels: [],
    },
  },
];

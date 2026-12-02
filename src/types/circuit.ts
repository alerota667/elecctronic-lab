export type ComponentCategory =
  | 'power'
  | 'passive'
  | 'semiconductor'
  | 'switching'
  | 'instrument'
  | 'digital';

export type ComponentType =
  // Power Sources
  | 'dc_battery'
  | 'dc_voltage_source'
  | 'ac_voltage_source'
  | 'current_source'
  | 'adjustable_psu'
  | 'ground'
  // Passive Components
  | 'resistor'
  | 'variable_resistor'
  | 'potentiometer'
  | 'capacitor'
  | 'polarized_capacitor'
  | 'inductor'
  | 'transformer'
  // Semiconductor Components
  | 'diode'
  | 'zener_diode'
  | 'led'
  | 'schottky_diode'
  | 'bridge_rectifier'
  | 'npn_transistor'
  | 'pnp_transistor'
  | 'n_mosfet'
  | 'p_mosfet'
  | 'n_jfet'
  | 'p_jfet'
  | 'scr'
  | 'triac'
  // Switching Components
  | 'spst_switch'
  | 'spdt_switch'
  | 'push_button'
  | 'relay'
  | 'toggle_switch'
  | 'fuse'
  // Measurement Instruments
  | 'digital_multimeter'
  | 'voltmeter'
  | 'ammeter'
  | 'ohmmeter'
  | 'oscilloscope'
  | 'wattmeter'
  | 'function_generator'
  // Digital Electronics
  | 'logic_and'
  | 'logic_or'
  | 'logic_not'
  | 'logic_nand'
  | 'logic_nor'
  | 'logic_xor'
  | 'logic_xnor'
  | 'ic_555'
  // Structural Node
  | 'junction';

export interface TerminalDef {
  id: string;
  label: string;
  dx: number; // offset from center at 0° rotation (in px, grid multiple)
  dy: number;
  polarity?: '+' | '-' | 'none';
}

export type PropertyFieldType = 'number' | 'select' | 'boolean' | 'text' | 'slider';

export interface UnitOption {
  label: string;
  multiplier: number;
}

export interface PropertySchema {
  key: string;
  label: string;
  type: PropertyFieldType;
  unitKey?: string;
  unitOptions?: UnitOption[];
  options?: { value: string; label: string }[];
  min?: number;
  max?: number;
  step?: number;
  defaultValue: number | string | boolean;
  defaultUnit?: string;
}

export interface ComponentDefinition {
  type: ComponentType;
  name: string;
  shortName: string;
  category: ComponentCategory;
  refPrefix: string;
  description: string;
  terminals: TerminalDef[];
  properties: PropertySchema[];
  width: number;
  height: number;
}

export interface CircuitComponent {
  id: string;
  type: ComponentType;
  refName: string;
  x: number;
  y: number;
  rotation: number; // 0 | 90 | 180 | 270
  flipX?: boolean;
  flipY?: boolean;
  properties: Record<string, number | string | boolean>;
  units?: Record<string, string>; // stores selected display unit per property key
}

export interface WireEndpoint {
  componentId: string;
  terminalId: string;
}

export interface Point {
  x: number;
  y: number;
}

export interface Wire {
  id: string;
  from: WireEndpoint;
  to: WireEndpoint;
  waypoints?: Point[];
}

export interface TextLabel {
  id: string;
  x: number;
  y: number;
  text: string;
  color?: string;
}

export interface CircuitDocument {
  id: string;
  name: string;
  description?: string;
  updatedAt: number;
  components: CircuitComponent[];
  wires: Wire[];
  labels: TextLabel[];
}

export type EditorTool =
  | 'select'
  | 'pan'
  | 'wire'
  | 'resistor'
  | 'battery'
  | 'ground'
  | 'component'
  | 'delete'
  | 'rotate'
  | 'text'
  | 'measure';

export type SimulationMode = 'dc' | 'transient' | 'ac';

export interface SimulationConfig {
  mode: SimulationMode;
  transientDuration: number; // seconds, e.g. 0.05
  transientStep: number; // seconds, e.g. 0.0002
  acStartFreq: number; // Hz
  acStopFreq: number; // Hz
  acPointsPerDecade: number;
  speedMultiplier: number;
}

export interface ElectricalNode {
  id: string; // '0' for GND, 'N1', 'N2'...
  isGround: boolean;
  terminals: WireEndpoint[];
}

export interface ComponentResult {
  componentId: string;
  refName: string;
  type: ComponentType;
  displayValue: string;
  voltage: number; // V across main terminals (or Vce/Vds/etc)
  current: number; // A through main path (positive from terminal 0 -> terminal 1)
  power: number; // W (positive = dissipating, negative = supplying)
  terminalVoltages: Record<string, number>;
  terminalCurrents: Record<string, number>;
  extra?: {
    conducting?: boolean;
    ledBrightness?: number; // 0..1
    blown?: boolean;
    coilEnergized?: boolean;
    vgs?: number;
    vbe?: number;
    logicOutput?: boolean;
    ohmReading?: number;
  };
}

export interface NodeResult {
  nodeId: string;
  voltage: number;
  connectedRefs: string[];
  terminals: WireEndpoint[];
}

export interface TransientSample {
  time: number;
  nodeVoltages: Record<string, number>;
  componentVoltages: Record<string, number>;
  componentCurrents: Record<string, number>;
  componentPowers: Record<string, number>;
}

export interface ACFrequencyPoint {
  frequency: number;
  nodeMagnitudes: Record<string, number>;
  nodePhasesDeg: Record<string, number>;
  nodeGainDb: Record<string, number>;
  componentCurrentMag: Record<string, number>;
  componentCurrentPhaseDeg: Record<string, number>;
}

export interface CircuitOverviewStats {
  totalSourceVoltage: number;
  totalSourceCurrent: number;
  equivalentResistance: number | null;
  seriesResistance: number | null;
  parallelResistance: number | null;
  totalPowerSupplied: number;
  totalPowerDissipated: number;
  componentCount: number;
  nodeCount: number;
  wireCount: number;
  topologyHint: string;
}

export interface SimulationResult {
  mode: SimulationMode;
  converged: boolean;
  iterations: number;
  timestamp: number;
  errorMessage?: string;
  nodeResults: Record<string, NodeResult>;
  componentResults: Record<string, ComponentResult>;
  wireCurrents: Record<string, number>; // signed A flowing from -> to
  overview: CircuitOverviewStats;
  transientSamples?: TransientSample[];
  acPoints?: ACFrequencyPoint[];
}

export interface DiagnosticIssue {
  id: string;
  severity: 'error' | 'warning' | 'info';
  title: string;
  whatIsWrong: string;
  whereItIs: string;
  howToFix: string;
  componentIds?: string[];
  nodeIds?: string[];
  quickFix?: 'add_ground';
}

export interface OverlayVisibility {
  nodeVoltages: boolean;
  branchCurrents: boolean;
  powerValues: boolean;
  polarityMarkers: boolean;
  currentAnimation: boolean;
}

export interface LearningExample {
  id: string;
  number: number;
  title: string;
  category: 'DC Fundamentals' | 'Dividers & Networks' | 'Semiconductors' | 'Transient & AC';
  difficulty: 'Beginner' | 'Intermediate' | 'Advanced';
  summary: string;
  howItWorks: string[];
  currentFlow: string;
  keyFormulas: { name: string; formula: string; note: string }[];
  expectedObservations: string[];
  recommendedMode: SimulationMode;
  recommendedDuration?: number;
  recommendedStep?: number;
  circuit: Omit<CircuitDocument, 'id' | 'updatedAt'>;
}

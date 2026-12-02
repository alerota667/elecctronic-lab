import { COMPONENT_DEFINITIONS } from '../data/componentCatalog';
import {
  ACFrequencyPoint,
  CircuitComponent,
  CircuitOverviewStats,
  ComponentResult,
  NodeResult,
  SimulationConfig,
  SimulationResult,
  TransientSample,
  Wire,
} from '../types/circuit';
import { getSIValue, formatResistance, formatVoltage, formatCurrent, formatFrequency } from '../utils/units';
import { buildTopology, terminalKey, TopologyGraph } from './topology';

// ======================== LINEAR ALGEBRA (REAL & COMPLEX) ========================

function solveLinearSystem(A: number[][], b: number[]): number[] | null {
  const n = b.length;
  if (n === 0) return [];
  const M = A.map((row, i) => [...row, b[i]]);

  for (let col = 0; col < n; col++) {
    let pivotRow = col;
    let maxVal = Math.abs(M[col][col]);
    for (let row = col + 1; row < n; row++) {
      const val = Math.abs(M[row][col]);
      if (val > maxVal) {
        maxVal = val;
        pivotRow = row;
      }
    }
    if (maxVal < 1e-15) {
      return null; // Singular matrix
    }
    if (pivotRow !== col) {
      const tmp = M[col];
      M[col] = M[pivotRow];
      M[pivotRow] = tmp;
    }

    const pivot = M[col][col];
    for (let row = col + 1; row < n; row++) {
      const factor = M[row][col] / pivot;
      if (factor === 0) continue;
      for (let j = col; j <= n; j++) {
        M[row][j] -= factor * M[col][j];
      }
    }
  }

  const x = new Array<number>(n).fill(0);
  for (let i = n - 1; i >= 0; i--) {
    let sum = M[i][n];
    for (let j = i + 1; j < n; j++) {
      sum -= M[i][j] * x[j];
    }
    x[i] = sum / M[i][i];
    if (!Number.isFinite(x[i])) return null;
  }
  return x;
}

interface Complex {
  re: number;
  im: number;
}

const C0: Complex = { re: 0, im: 0 };
const cAdd = (a: Complex, b: Complex): Complex => ({ re: a.re + b.re, im: a.im + b.im });
const cSub = (a: Complex, b: Complex): Complex => ({ re: a.re - b.re, im: a.im - b.im });
const cMul = (a: Complex, b: Complex): Complex => ({
  re: a.re * b.re - a.im * b.im,
  im: a.re * b.im + a.im * b.re,
});
const cDiv = (a: Complex, b: Complex): Complex => {
  const d = b.re * b.re + b.im * b.im;
  if (d < 1e-30) return C0;
  return { re: (a.re * b.re + a.im * b.im) / d, im: (a.im * b.re - a.re * b.im) / d };
};
const cAbs = (a: Complex): number => Math.hypot(a.re, a.im);

function solveComplexSystem(A: Complex[][], b: Complex[]): Complex[] | null {
  const n = b.length;
  if (n === 0) return [];
  const M: Complex[][] = A.map((row, i) => [...row.map((c) => ({ ...c })), { ...b[i] }]);

  for (let col = 0; col < n; col++) {
    let pivotRow = col;
    let maxVal = cAbs(M[col][col]);
    for (let row = col + 1; row < n; row++) {
      const val = cAbs(M[row][col]);
      if (val > maxVal) {
        maxVal = val;
        pivotRow = row;
      }
    }
    if (maxVal < 1e-15) return null;
    if (pivotRow !== col) {
      const tmp = M[col];
      M[col] = M[pivotRow];
      M[pivotRow] = tmp;
    }
    const pivot = M[col][col];
    for (let row = col + 1; row < n; row++) {
      const factor = cDiv(M[row][col], pivot);
      if (factor.re === 0 && factor.im === 0) continue;
      for (let j = col; j <= n; j++) {
        M[row][j] = cSub(M[row][j], cMul(factor, M[col][j]));
      }
    }
  }

  const x = new Array<Complex>(n).fill(C0);
  for (let i = n - 1; i >= 0; i--) {
    let sum = M[i][n];
    for (let j = i + 1; j < n; j++) {
      sum = cSub(sum, cMul(M[i][j], x[j]));
    }
    x[i] = cDiv(sum, M[i][i]);
  }
  return x;
}

// ======================== PARAMETER EXTRACTION ========================

function getPropSI(comp: CircuitComponent, key: string, fallback: number): number {
  const def = COMPONENT_DEFINITIONS[comp.type];
  const schema = def?.properties.find((p) => p.key === key);
  return getSIValue(comp.properties[key] ?? fallback, comp.units?.[key], schema?.unitOptions, fallback);
}

function evalWaveform(comp: CircuitComponent, time: number): number {
  if (comp.type === 'ac_voltage_source') {
    const amp = getPropSI(comp, 'amplitude', 10);
    const freq = Math.max(1e-3, getPropSI(comp, 'frequency', 60));
    const offset = getPropSI(comp, 'offset', 0);
    const phaseDeg = Number(comp.properties.phase ?? 0);
    const phaseRad = (phaseDeg * Math.PI) / 180;
    return offset + amp * Math.sin(2 * Math.PI * freq * time + phaseRad);
  }
  if (comp.type === 'function_generator') {
    const wf = String(comp.properties.waveform ?? 'sine');
    const amp = getPropSI(comp, 'amplitude', 5);
    const freq = Math.max(1e-3, getPropSI(comp, 'frequency', 100));
    const offset = getPropSI(comp, 'offset', 0);
    const phase = (freq * time) % 1;
    let val = 0;
    if (wf === 'sine') {
      val = Math.sin(2 * Math.PI * phase);
    } else if (wf === 'square') {
      val = phase < 0.5 ? 1 : -1;
    } else if (wf === 'triangle') {
      val = phase < 0.25 ? 4 * phase : phase < 0.75 ? 2 - 4 * phase : 4 * phase - 4;
    } else if (wf === 'sawtooth') {
      val = 2 * phase - 1;
    }
    return offset + amp * val;
  }
  return 0;
}

function formatComponentDisplayValue(comp: CircuitComponent): string {
  switch (comp.type) {
    case 'dc_battery':
    case 'dc_voltage_source':
    case 'adjustable_psu':
      return formatVoltage(getPropSI(comp, 'voltage', 12));
    case 'ac_voltage_source':
    case 'function_generator':
      return `${formatVoltage(getPropSI(comp, 'amplitude', 10))} @ ${formatFrequency(getPropSI(comp, 'frequency', 60))}`;
    case 'current_source':
      return formatCurrent(getPropSI(comp, 'current', 0.1));
    case 'resistor':
      return formatResistance(getPropSI(comp, 'resistance', 100));
    case 'variable_resistor': {
      const rMax = getPropSI(comp, 'resistance', 10000);
      const wiper = Math.max(1, Number(comp.properties.wiper ?? 50)) / 100;
      return formatResistance(rMax * wiper);
    }
    case 'potentiometer':
      return `${formatResistance(getPropSI(comp, 'resistance', 10000))} (${comp.properties.wiper ?? 50}%)`;
    case 'capacitor':
    case 'polarized_capacitor': {
      const c = getPropSI(comp, 'capacitance', 100e-6);
      if (c >= 1e-3) return `${(c * 1e3).toFixed(1)} mF`;
      if (c >= 1e-6) return `${(c * 1e6).toFixed(1)} µF`;
      if (c >= 1e-9) return `${(c * 1e9).toFixed(1)} nF`;
      return `${(c * 1e12).toFixed(1)} pF`;
    }
    case 'inductor': {
      const l = getPropSI(comp, 'inductance', 10e-3);
      if (l >= 1) return `${l.toFixed(2)} H`;
      if (l >= 1e-3) return `${(l * 1e3).toFixed(1)} mH`;
      return `${(l * 1e6).toFixed(1)} µH`;
    }
    case 'transformer':
      return `${comp.properties.primaryTurns ?? 10}:${comp.properties.secondaryTurns ?? 2}`;
    case 'zener_diode':
      return `Vz=${Number(comp.properties.zenerVoltage ?? 5.1).toFixed(1)}V`;
    case 'led':
      return `${String(comp.properties.color ?? 'red').toUpperCase()} LED`;
    case 'diode':
    case 'schottky_diode':
    case 'bridge_rectifier':
      return `Vf=${Number(comp.properties.forwardVoltage ?? 0.7).toFixed(2)}V`;
    case 'npn_transistor':
    case 'pnp_transistor':
      return `β=${comp.properties.beta ?? 100}`;
    case 'n_mosfet':
    case 'p_mosfet':
      return `Vth=${comp.properties.vth ?? 2}V`;
    case 'spst_switch':
    case 'toggle_switch':
    case 'push_button':
      return comp.properties.closed ? 'Closed' : 'Open';
    case 'spdt_switch':
      return `Pos ${comp.properties.position ?? 'A'}`;
    case 'fuse':
      return comp.properties.blown ? 'BLOWN' : `${formatCurrent(getPropSI(comp, 'rating', 1))}`;
    default:
      return COMPONENT_DEFINITIONS[comp.type]?.shortName || comp.type;
  }
}

// ======================== DIODE & NONLINEAR HELPERS ========================

const VT = 0.02585; // Thermal voltage at ~300K

function diodeParams(vf: number, n = 1.6): { is: number; nVt: number } {
  const nVt = n * VT;
  const clampedVf = Math.max(0.15, Math.min(4.5, vf));
  const is = 0.01 / (Math.exp(clampedVf / nVt) - 1);
  return { is: Math.max(1e-22, is), nVt };
}

function limitDiodeStep(vNew: number, vOld: number, nVt: number): number {
  const vCrit = nVt * Math.log(nVt / (Math.SQRT2 * 1e-12));
  if (vNew > vCrit && Math.abs(vNew - vOld) > 2 * nVt) {
    if (vOld > 0) {
      const arg = (vNew - vOld) / nVt;
      if (arg > 0) {
        vNew = vOld + nVt * (2 + Math.log(arg - 2 > 0 ? arg - 2 : 1));
      } else {
        vNew = Math.max(0, vOld - 2 * nVt);
      }
    } else {
      vNew = nVt * Math.log(Math.max(1e-12, vNew / nVt));
    }
  }
  return Math.max(-200, Math.min(20, vNew));
}

function evalDiodeIV(
  vd: number,
  vf: number,
  n: number,
  zenerVz?: number
): { id: number; gd: number } {
  const { is, nVt } = diodeParams(vf, n);
  const expArg = Math.min(40, vd / nVt);
  const expVal = Math.exp(expArg);
  let id = is * (expVal - 1) + 1e-11 * vd;
  let gd = (is / nVt) * expVal + 1e-11;

  if (zenerVz !== undefined && zenerVz > 0) {
    // Reverse breakdown when vd < -zenerVz
    const vRev = -vd - zenerVz;
    const revArg = Math.min(40, vRev / (1.4 * VT));
    if (revArg > -20) {
      const iz0 = 0.005; // 5mA at exact Vz
      const revExp = Math.exp(revArg);
      id -= iz0 * revExp;
      gd += (iz0 / (1.4 * VT)) * revExp;
    }
  }
  return { id, gd };
}

// ======================== MNA SOLVER STATE ========================

interface DynamicMemory {
  capVoltages: Record<string, number>;
  indCurrents: Record<string, number>;
  scrLatched: Record<string, boolean>;
  timer555State: Record<string, boolean>; // Q output high/low
  fuseBlown: Record<string, boolean>;
  relayEnergized: Record<string, boolean>;
}

interface SolveStepOptions {
  isTransient: boolean;
  time: number;
  dt: number;
  memory: DynamicMemory;
  initialGuess?: number[];
  maxNRIterations?: number;
}

interface StepSolveOutput {
  converged: boolean;
  iterations: number;
  nodeVoltages: Record<string, number>;
  solutionVector: number[];
  componentResults: Record<string, ComponentResult>;
  wireCurrents: Record<string, number>;
  diodeSmallSignalGd: Record<string, number>;
  mosfetSmallSignal: Record<string, { gm: number; gds: number }>;
  bjtSmallSignal: Record<string, { gm: number; rpi: number; ro: number }>;
}

function solveOperatingStep(
  components: CircuitComponent[],
  wires: Wire[],
  topology: TopologyGraph,
  opts: SolveStepOptions
): StepSolveOutput | null {
  const activeComps = components.filter((c) => c.type !== 'junction' && c.type !== 'ground');

  // Build list of node indices (excluding '0')
  const nodeIndex: Record<string, number> = {};
  let numNodes = 0;
  for (const n of topology.nodes) {
    if (!n.isGround) {
      nodeIndex[n.id] = numNodes++;
    }
  }

  // Internal nodes for batteries/PSUs with internal resistance, bridge rectifier internal? No, bridge rectifier uses its 4 terminals directly!
  const internalNodeIndex: Record<string, number> = {};
  for (const comp of activeComps) {
    if (
      comp.type === 'dc_battery' ||
      comp.type === 'dc_voltage_source' ||
      comp.type === 'adjustable_psu'
    ) {
      const rInt = getPropSI(comp, 'internalResistance', 0);
      if (rInt > 1e-6) {
        internalNodeIndex[comp.id] = numNodes++;
      }
    }
  }

  // Assign MNA voltage/branch current indices
  const branchIndex: Record<string, number> = {};
  let numBranches = 0;

  for (const comp of activeComps) {
    if (
      comp.type === 'dc_battery' ||
      comp.type === 'dc_voltage_source' ||
      comp.type === 'ac_voltage_source' ||
      comp.type === 'adjustable_psu' ||
      comp.type === 'function_generator' ||
      comp.type === 'ammeter' ||
      (comp.type === 'digital_multimeter' && comp.properties.measureMode === 'current') ||
      comp.type === 'wattmeter' ||
      comp.type === 'inductor'
    ) {
      branchIndex[comp.id] = numNodes + numBranches++;
    } else if (comp.type === 'transformer') {
      branchIndex[comp.id] = numNodes + numBranches;
      numBranches += 2; // primary + secondary
    }
  }

  const dim = numNodes + numBranches;
  if (dim === 0) {
    return {
      converged: true,
      iterations: 1,
      nodeVoltages: { '0': 0 },
      solutionVector: [],
      componentResults: {},
      wireCurrents: {},
      diodeSmallSignalGd: {},
      mosfetSmallSignal: {},
      bjtSmallSignal: {},
    };
  }

  const getNodeIdx = (compId: string, termId: string): number => {
    const nId = topology.terminalToNode[terminalKey(compId, termId)];
    if (!nId || nId === '0') return -1;
    return nodeIndex[nId] ?? -1;
  };

  let xPrev =
    opts.initialGuess && opts.initialGuess.length === dim
      ? [...opts.initialGuess]
      : new Array<number>(dim).fill(0);

  const maxIter = opts.maxNRIterations ?? 60;
  let converged = false;
  let iter = 0;

  // Store small signal params from final NR iteration
  const diodeSmallSignalGd: Record<string, number> = {};
  const mosfetSmallSignal: Record<string, { gm: number; gds: number }> = {};
  const bjtSmallSignal: Record<string, { gm: number; rpi: number; ro: number }> = {};

  // Helper to stamp linear conductance between matrix indices a, b (-1 = ground)
  const stampG = (A: number[][], a: number, b: number, g: number) => {
    if (a >= 0) A[a][a] += g;
    if (b >= 0) A[b][b] += g;
    if (a >= 0 && b >= 0) {
      A[a][b] -= g;
      A[b][a] -= g;
    }
  };

  const stampI = (z: number[], fromIdx: number, toIdx: number, current: number) => {
    // Current flowing from `fromIdx` to `toIdx` leaves fromIdx (-) and enters toIdx (+)
    if (fromIdx >= 0) z[fromIdx] -= current;
    if (toIdx >= 0) z[toIdx] += current;
  };

  const stampVSource = (A: number[][], z: number[], pIdx: number, nIdx: number, brIdx: number, voltage: number) => {
    if (pIdx >= 0) {
      A[pIdx][brIdx] += 1;
      A[brIdx][pIdx] += 1;
    }
    if (nIdx >= 0) {
      A[nIdx][brIdx] -= 1;
      A[brIdx][nIdx] -= 1;
    }
    z[brIdx] += voltage;
  };

  let xCurr = [...xPrev];

  for (iter = 1; iter <= maxIter; iter++) {
    const A: number[][] = Array.from({ length: dim }, () => new Array<number>(dim).fill(0));
    const z: number[] = new Array<number>(dim).fill(0);

    // Gmin stabilization to prevent floating node singularity
    for (let i = 0; i < numNodes; i++) {
      A[i][i] += 1e-11;
    }

    for (const comp of activeComps) {
      const def = COMPONENT_DEFINITIONS[comp.type];
      if (!def) continue;

      switch (comp.type) {
        case 'dc_battery':
        case 'dc_voltage_source':
        case 'adjustable_psu': {
          const vRaw = getPropSI(comp, 'voltage', 12);
          const reversed = comp.properties.polarity === 'reversed';
          const v = reversed ? -vRaw : vRaw;
          const pIdx = getNodeIdx(comp.id, 'pos');
          const nIdx = getNodeIdx(comp.id, 'neg');
          const brIdx = branchIndex[comp.id];
          const rInt = comp.type === 'adjustable_psu' ? getPropSI(comp, 'internalResistance', 0.05) : getPropSI(comp, 'internalResistance', 0);

          if (rInt > 1e-6 && internalNodeIndex[comp.id] !== undefined) {
            const intIdx = internalNodeIndex[comp.id];
            stampVSource(A, z, intIdx, nIdx, brIdx, v);
            stampG(A, intIdx, pIdx, 1 / rInt);
          } else {
            stampVSource(A, z, pIdx, nIdx, brIdx, v);
          }
          break;
        }

        case 'ac_voltage_source':
        case 'function_generator': {
          const pIdx = getNodeIdx(comp.id, 'pos');
          const nIdx = getNodeIdx(comp.id, 'neg');
          const brIdx = branchIndex[comp.id];
          const v = opts.isTransient
            ? evalWaveform(comp, opts.time)
            : getPropSI(comp, 'offset', 0);
          stampVSource(A, z, pIdx, nIdx, brIdx, v);
          break;
        }

        case 'current_source': {
          const iRaw = getPropSI(comp, 'current', 0.1);
          const reversed = comp.properties.polarity === 'reversed';
          const iVal = reversed ? -iRaw : iRaw;
          const outIdx = getNodeIdx(comp.id, 'out');
          const inIdx = getNodeIdx(comp.id, 'in');
          // Flows from 'in' -> 'out' internally
          stampI(z, inIdx, outIdx, iVal);
          break;
        }

        case 'resistor': {
          const r = Math.max(1e-4, getPropSI(comp, 'resistance', 100));
          const a = getNodeIdx(comp.id, 'p1');
          const b = getNodeIdx(comp.id, 'p2');
          stampG(A, a, b, 1 / r);
          break;
        }

        case 'variable_resistor': {
          const rMax = Math.max(1e-3, getPropSI(comp, 'resistance', 10000));
          const wiper = Math.max(0.005, Math.min(1, Number(comp.properties.wiper ?? 50) / 100));
          const r = Math.max(1e-3, rMax * wiper);
          const a = getNodeIdx(comp.id, 'p1');
          const b = getNodeIdx(comp.id, 'p2');
          stampG(A, a, b, 1 / r);
          break;
        }

        case 'potentiometer': {
          const rTotal = Math.max(1e-2, getPropSI(comp, 'resistance', 10000));
          const wFrac = Math.max(0.01, Math.min(0.99, Number(comp.properties.wiper ?? 50) / 100));
          const r1 = rTotal * wFrac;
          const r2 = rTotal * (1 - wFrac);
          const a = getNodeIdx(comp.id, 'p1');
          const w = getNodeIdx(comp.id, 'wiper');
          const b = getNodeIdx(comp.id, 'p2');
          stampG(A, a, w, 1 / r1);
          stampG(A, w, b, 1 / r2);
          break;
        }

        case 'capacitor':
        case 'polarized_capacitor': {
          const c = Math.max(1e-15, getPropSI(comp, 'capacitance', 100e-6));
          const a = getNodeIdx(comp.id, def.terminals[0].id);
          const b = getNodeIdx(comp.id, def.terminals[1].id);
          if (opts.isTransient && opts.dt > 0) {
            const gEq = c / opts.dt;
            const vPrev = opts.memory.capVoltages[comp.id] ?? Number(comp.properties.initialVoltage ?? 0);
            const iEq = gEq * vPrev;
            stampG(A, a, b, gEq);
            // Current source iEq points from b -> a (into a, out of b)
            stampI(z, b, a, iEq);
          } else {
            // DC open circuit with tiny stabilizing conductance
            stampG(A, a, b, 1e-11);
          }
          break;
        }

        case 'inductor': {
          const l = Math.max(1e-12, getPropSI(comp, 'inductance', 10e-3));
          const rDcr = Math.max(1e-4, getPropSI(comp, 'seriesResistance', 0.1));
          const a = getNodeIdx(comp.id, 'p1');
          const b = getNodeIdx(comp.id, 'p2');
          const brIdx = branchIndex[comp.id];

          if (a >= 0) {
            A[a][brIdx] += 1;
            A[brIdx][a] += 1;
          }
          if (b >= 0) {
            A[b][brIdx] -= 1;
            A[brIdx][b] -= 1;
          }

          if (opts.isTransient && opts.dt > 0) {
            const reqL = l / opts.dt;
            const iPrev = opts.memory.indCurrents[comp.id] ?? Number(comp.properties.initialCurrent ?? 0);
            A[brIdx][brIdx] -= reqL + rDcr;
            z[brIdx] -= reqL * iPrev;
          } else {
            // DC short with DCR
            A[brIdx][brIdx] -= rDcr;
          }
          break;
        }

        case 'transformer': {
          const np = Math.max(1, Number(comp.properties.primaryTurns ?? 10));
          const ns = Math.max(1, Number(comp.properties.secondaryTurns ?? 2));
          const ratio = ns / np; // Vs = ratio * Vp, Ip = -ratio * Is
          const p1 = getNodeIdx(comp.id, 'p1');
          const p2 = getNodeIdx(comp.id, 'p2');
          const s1 = getNodeIdx(comp.id, 's1');
          const s2 = getNodeIdx(comp.id, 's2');
          const brP = branchIndex[comp.id];
          const brS = brP + 1;

          // KCL primary current I_p enters p1, leaves p2; secondary I_s enters s1, leaves s2
          if (p1 >= 0) A[p1][brP] += 1;
          if (p2 >= 0) A[p2][brP] -= 1;
          if (s1 >= 0) A[s1][brS] += 1;
          if (s2 >= 0) A[s2][brS] -= 1;

          // Branch eq 1: Vs - ratio * Vp = (s1 - s2) - ratio*(p1 - p2) - Rw*Is = 0
          if (s1 >= 0) A[brP][s1] += 1;
          if (s2 >= 0) A[brP][s2] -= 1;
          if (p1 >= 0) A[brP][p1] -= ratio;
          if (p2 >= 0) A[brP][p2] += ratio;
          A[brP][brS] -= 0.05; // tiny winding impedance

          // Branch eq 2: Ip + ratio * Is = 0 (with tiny magnetizing conductance for DC stability)
          A[brS][brP] += 1;
          A[brS][brS] += ratio;
          stampG(A, p1, p2, 1e-4);
          stampG(A, s1, s2, 1e-4);
          break;
        }

        case 'diode':
        case 'led':
        case 'schottky_diode':
        case 'zener_diode': {
          const a = getNodeIdx(comp.id, 'anode');
          const k = getNodeIdx(comp.id, 'cathode');
          const va = a >= 0 ? xPrev[a] : 0;
          const vk = k >= 0 ? xPrev[k] : 0;
          const vd = va - vk;

          let vf = Number(comp.properties.forwardVoltage ?? 0.7);
          let n = 1.6;
          if (comp.type === 'schottky_diode') {
            vf = Number(comp.properties.forwardVoltage ?? 0.3);
            n = 1.2;
          } else if (comp.type === 'led') {
            const color = String(comp.properties.color ?? 'red');
            const defaultVf = color === 'blue' ? 3.2 : color === 'white' ? 3.3 : color === 'green' ? 2.2 : color === 'amber' ? 2.1 : 2.0;
            vf = Number(comp.properties.forwardVoltage ?? defaultVf);
            n = 2.0;
          }
          const vz = comp.type === 'zener_diode' ? Number(comp.properties.zenerVoltage ?? 5.1) : undefined;
          const { id, gd } = evalDiodeIV(vd, vf, n, vz);
          const iEq = id - gd * vd;
          stampG(A, a, k, gd);
          stampI(z, a, k, iEq);
          diodeSmallSignalGd[comp.id] = gd;
          break;
        }

        case 'bridge_rectifier': {
          const ac1 = getNodeIdx(comp.id, 'ac1');
          const ac2 = getNodeIdx(comp.id, 'ac2');
          const pos = getNodeIdx(comp.id, 'pos');
          const neg = getNodeIdx(comp.id, 'neg');
          const vf = Number(comp.properties.forwardVoltage ?? 0.7);
          const pairs: Array<[number, number]> = [
            [ac1, pos],
            [ac2, pos],
            [neg, ac1],
            [neg, ac2],
          ];
          for (const [dA, dK] of pairs) {
            const va = dA >= 0 ? xPrev[dA] : 0;
            const vk = dK >= 0 ? xPrev[dK] : 0;
            const vd = va - vk;
            const { id, gd } = evalDiodeIV(vd, vf, 1.6);
            stampG(A, dA, dK, gd);
            stampI(z, dA, dK, id - gd * vd);
          }
          break;
        }

        case 'npn_transistor':
        case 'pnp_transistor': {
          const isNpn = comp.type === 'npn_transistor';
          const c = getNodeIdx(comp.id, 'collector');
          const b = getNodeIdx(comp.id, 'base');
          const e = getNodeIdx(comp.id, 'emitter');
          const beta = Math.max(5, Number(comp.properties.beta ?? 100));
          const vbeOn = Number(comp.properties.vbe ?? 0.7);

          const vc = c >= 0 ? xPrev[c] : 0;
          const vb = b >= 0 ? xPrev[b] : 0;
          const ve = e >= 0 ? xPrev[e] : 0;

          const pol = isNpn ? 1 : -1;
          const vbe = pol * (vb - ve);
          const vbc = pol * (vb - vc);

          const alphaF = beta / (beta + 1);
          const alphaR = 0.5;
          const { is, nVt } = diodeParams(vbeOn, 1.4);

          const expBE = Math.exp(Math.min(38, vbe / nVt));
          const expBC = Math.exp(Math.min(38, vbc / nVt));

          const iF = is * (expBE - 1);
          const iR = is * (expBC - 1);
          const gF = (is / nVt) * expBE + 1e-10;
          const gR = (is / nVt) * expBC + 1e-10;

          // Terminal currents leaving/entering in NPN polarity:
          // Ic = alphaF * iF - iR
          // Ib = (1 - alphaF)*iF + (1 - alphaR)*iR
          // Ie = -iF + alphaR * iR (into E is -Ie)
          // Linearized:
          // dIc/dVbe = alphaF*gF, dIc/dVbc = -gR
          // dIe_out/dVbe = gF, dIe_out/dVbc = -alphaR*gR
          const icVal = pol * (alphaF * iF - iR);
          const ieOutVal = pol * (iF - alphaR * iR);
          const ibVal = icVal === 0 ? 0 : pol * ((1 - alphaF) * iF + (1 - alphaR) * iR);

          // Stamp equivalent conductances for BE diode, BC diode, and transconductance Ic = alphaF*If - Ir
          // BE branch conductance (1-alphaF)*gF + alphaF*gF = gF
          // Using full Jacobian matrix directly:
          // KCL at C: +Ic; KCL at B: +Ib; KCL at E: -Ie_out
          const g_be = gF;
          const g_bc = gR;

          // Derivatives wrt (Vc, Vb, Ve):
          // d(Ic)/dVb = alphaF*gF - gR, d(Ic)/dVe = -alphaF*gF, d(Ic)/dVc = gR
          if (c >= 0) {
            A[c][c] += g_bc;
            if (b >= 0) A[c][b] += alphaF * g_be - g_bc;
            if (e >= 0) A[c][e] -= alphaF * g_be;
            const iLinC = (alphaF * g_be - g_bc) * vb - alphaF * g_be * ve + g_bc * vc;
            z[c] -= icVal - iLinC;
          }
          if (b >= 0) {
            const gB_be = (1 - alphaF) * g_be;
            const gB_bc = (1 - alphaR) * g_bc;
            A[b][b] += gB_be + gB_bc;
            if (e >= 0) A[b][e] -= gB_be;
            if (c >= 0) A[b][c] -= gB_bc;
            const iLinB = (gB_be + gB_bc) * vb - gB_be * ve - gB_bc * vc;
            z[b] -= ibVal - iLinB;
          }
          if (e >= 0) {
            A[e][e] += g_be;
            if (b >= 0) A[e][b] -= g_be - alphaR * g_bc;
            if (c >= 0) A[e][c] -= alphaR * g_bc;
            const iLinE = g_be * ve - (g_be - alphaR * g_bc) * vb - alphaR * g_bc * vc;
            z[e] += ieOutVal - iLinE;
          }

          bjtSmallSignal[comp.id] = {
            gm: alphaF * g_be,
            rpi: 1 / Math.max(1e-9, (1 - alphaF) * g_be),
            ro: 1 / Math.max(1e-9, g_bc),
          };
          break;
        }

        case 'n_mosfet':
        case 'p_mosfet': {
          const isN = comp.type === 'n_mosfet';
          const d = getNodeIdx(comp.id, 'drain');
          const g = getNodeIdx(comp.id, 'gate');
          const s = getNodeIdx(comp.id, 'source');
          const vth = Math.abs(Number(comp.properties.vth ?? 2.0));
          const kp = Math.max(1e-4, Number(comp.properties.kp ?? 0.5));
          const lambda = 0.02;

          const vd0 = d >= 0 ? xPrev[d] : 0;
          const vg0 = g >= 0 ? xPrev[g] : 0;
          const vs0 = s >= 0 ? xPrev[s] : 0;

          const pol = isN ? 1 : -1;
          let vgs = pol * (vg0 - vs0);
          let vds = pol * (vd0 - vs0);
          let swapped = false;
          if (vds < 0) {
            swapped = true;
            vgs = pol * (vg0 - vd0);
            vds = -vds;
          }

          let idVal = 0;
          let gm = 0;
          let gds = 1e-8;
          const vov = vgs - vth;
          if (vov > 0) {
            if (vds < vov) {
              // Triode
              idVal = kp * (vov * vds - 0.5 * vds * vds) * (1 + lambda * vds);
              gm = kp * vds * (1 + lambda * vds);
              gds = kp * (vov - vds) * (1 + lambda * vds) + kp * (vov * vds - 0.5 * vds * vds) * lambda + 1e-8;
            } else {
              // Saturation
              idVal = 0.5 * kp * vov * vov * (1 + lambda * vds);
              gm = kp * vov * (1 + lambda * vds);
              gds = 0.5 * kp * vov * vov * lambda + 1e-8;
            }
          }

          // Gate input leakage
          stampG(A, g, s, 1e-10);

          const effD = swapped ? s : d;
          const effS = swapped ? d : s;
          const sign = (swapped ? -1 : 1) * pol;
          const signedId = sign * idVal;

          // Linearized drain-to-source current: Id ≈ signedId + gm*(vgs_cur - vgs) + gds*(vds_cur - vds)
          stampG(A, effD, effS, gds);
          if (effD >= 0) {
            if (g >= 0) A[effD][g] += gm;
            if (effS >= 0) A[effD][effS] -= gm;
          }
          if (effS >= 0) {
            if (g >= 0) A[effS][g] -= gm;
            if (effS >= 0) A[effS][effS] += gm;
          }
          const iEq = signedId - gm * pol * ((g >= 0 ? xPrev[g] : 0) - (effS >= 0 ? xPrev[effS] : 0)) - gds * ((effD >= 0 ? xPrev[effD] : 0) - (effS >= 0 ? xPrev[effS] : 0));
          stampI(z, effD, effS, iEq);
          mosfetSmallSignal[comp.id] = { gm, gds };
          break;
        }

        case 'n_jfet':
        case 'p_jfet': {
          const isN = comp.type === 'n_jfet';
          const d = getNodeIdx(comp.id, 'drain');
          const g = getNodeIdx(comp.id, 'gate');
          const s = getNodeIdx(comp.id, 'source');
          const vp = Math.abs(Number(comp.properties.vp ?? 3.0));
          const idss = Math.max(1e-4, Number(comp.properties.idss ?? 10) * 1e-3);

          const vd0 = d >= 0 ? xPrev[d] : 0;
          const vg0 = g >= 0 ? xPrev[g] : 0;
          const vs0 = s >= 0 ? xPrev[s] : 0;
          const pol = isN ? 1 : -1;
          const vgs = pol * (vg0 - vs0);
          const vds = Math.max(0, pol * (vd0 - vs0));

          let idVal = 0;
          let gm = 0;
          let gds = 1e-8;
          const factor = 1 + vgs / vp;
          if (factor > 0) {
            const vpinch = vp * factor;
            if (vds < vpinch) {
              idVal = (idss / (vp * vp)) * (2 * vpinch * vds - vds * vds);
              gm = (2 * idss / vp) * (vds / vp);
              gds = (2 * idss / (vp * vp)) * (vpinch - vds) + 1e-8;
            } else {
              idVal = idss * factor * factor;
              gm = (2 * idss / vp) * factor;
              gds = 1e-6;
            }
          }
          stampG(A, g, s, 1e-9);
          stampG(A, d, s, gds);
          if (d >= 0) {
            if (g >= 0) A[d][g] += gm;
            if (s >= 0) A[d][s] -= gm;
          }
          if (s >= 0) {
            if (g >= 0) A[s][g] -= gm;
            if (s >= 0) A[s][s] += gm;
          }
          const iEq = pol * idVal - gm * (vg0 - vs0) - gds * (vd0 - vs0);
          stampI(z, d, s, iEq);
          break;
        }

        case 'scr':
        case 'triac': {
          const t1 = getNodeIdx(comp.id, comp.type === 'scr' ? 'anode' : 'mt1');
          const t2 = getNodeIdx(comp.id, comp.type === 'scr' ? 'cathode' : 'mt2');
          const g = getNodeIdx(comp.id, 'gate');
          const v1 = t1 >= 0 ? xPrev[t1] : 0;
          const v2 = t2 >= 0 ? xPrev[t2] : 0;
          const vg = g >= 0 ? xPrev[g] : 0;
          const vgt = Number(comp.properties.gateThreshold ?? 0.8);
          const triggered = (vg - v2) >= vgt || (opts.memory.scrLatched[comp.id] && (comp.type === 'triac' || v1 > v2));
          if (triggered) {
            opts.memory.scrLatched[comp.id] = true;
            stampG(A, t1, t2, comp.type === 'scr' && v1 < v2 ? 1e-9 : 1 / 0.2);
          } else {
            stampG(A, t1, t2, 1e-9);
          }
          stampG(A, g, t2, 1 / 1000);
          break;
        }

        case 'spst_switch':
        case 'toggle_switch':
        case 'push_button': {
          const closed = Boolean(comp.properties.closed);
          const a = getNodeIdx(comp.id, 'p1');
          const b = getNodeIdx(comp.id, 'p2');
          stampG(A, a, b, closed ? 1 / 1e-3 : 1e-11);
          break;
        }

        case 'spdt_switch': {
          const pos = comp.properties.position === 'B' ? 'B' : 'A';
          const com = getNodeIdx(comp.id, 'com');
          const no = getNodeIdx(comp.id, 'no');
          const nc = getNodeIdx(comp.id, 'nc');
          stampG(A, com, no, pos === 'A' ? 1 / 1e-3 : 1e-11);
          stampG(A, com, nc, pos === 'B' ? 1 / 1e-3 : 1e-11);
          break;
        }

        case 'relay': {
          const c1 = getNodeIdx(comp.id, 'coil1');
          const c2 = getNodeIdx(comp.id, 'coil2');
          const com = getNodeIdx(comp.id, 'com');
          const no = getNodeIdx(comp.id, 'no');
          const nc = getNodeIdx(comp.id, 'nc');
          const rCoil = Math.max(1, getPropSI(comp, 'coilResistance', 100));
          const vPull = Number(comp.properties.coilVoltage ?? 5);
          stampG(A, c1, c2, 1 / rCoil);

          const vCoil = Math.abs((c1 >= 0 ? xPrev[c1] : 0) - (c2 >= 0 ? xPrev[c2] : 0));
          const energized = vCoil >= vPull;
          opts.memory.relayEnergized[comp.id] = energized;
          stampG(A, com, no, energized ? 1 / 1e-3 : 1e-11);
          stampG(A, com, nc, energized ? 1e-11 : 1 / 1e-3);
          break;
        }

        case 'fuse': {
          const blown = Boolean(comp.properties.blown) || Boolean(opts.memory.fuseBlown[comp.id]);
          const a = getNodeIdx(comp.id, 'p1');
          const b = getNodeIdx(comp.id, 'p2');
          stampG(A, a, b, blown ? 1e-11 : 1 / 0.05);
          break;
        }

        case 'voltmeter': {
          const a = getNodeIdx(comp.id, 'pos');
          const b = getNodeIdx(comp.id, 'neg');
          stampG(A, a, b, 1 / 1e7); // 10 MOhm
          break;
        }

        case 'digital_multimeter': {
          const a = getNodeIdx(comp.id, 'pos');
          const b = getNodeIdx(comp.id, 'neg');
          if (comp.properties.measureMode === 'current') {
            stampVSource(A, z, a, b, branchIndex[comp.id], 0);
          } else {
            stampG(A, a, b, 1 / 1e7);
          }
          break;
        }

        case 'ammeter': {
          const a = getNodeIdx(comp.id, 'pos');
          const b = getNodeIdx(comp.id, 'neg');
          stampVSource(A, z, a, b, branchIndex[comp.id], 0);
          break;
        }

        case 'ohmmeter': {
          const a = getNodeIdx(comp.id, 'pos');
          const b = getNodeIdx(comp.id, 'neg');
          // Inject 1 mA test current from neg -> pos internally (out of pos, into neg)
          stampI(z, b, a, 0.001);
          stampG(A, a, b, 1e-10);
          break;
        }

        case 'oscilloscope': {
          const ch1 = getNodeIdx(comp.id, 'ch1');
          const ch2 = getNodeIdx(comp.id, 'ch2');
          const ref = getNodeIdx(comp.id, 'ref');
          stampG(A, ch1, ref, 1e-7);
          stampG(A, ch2, ref, 1e-7);
          break;
        }

        case 'wattmeter': {
          const iIn = getNodeIdx(comp.id, 'in');
          const iOut = getNodeIdx(comp.id, 'out');
          const ref = getNodeIdx(comp.id, 'ref');
          stampVSource(A, z, iIn, iOut, branchIndex[comp.id], 0);
          stampG(A, iOut, ref, 1e-7);
          break;
        }

        case 'logic_and':
        case 'logic_or':
        case 'logic_not':
        case 'logic_nand':
        case 'logic_nor':
        case 'logic_xor':
        case 'logic_xnor': {
          const vcc = Number(comp.properties.vcc ?? 5);
          const vth = Number(comp.properties.threshold ?? 2.5);
          const inA = getNodeIdx(comp.id, 'inA');
          const inB = comp.type === 'logic_not' ? -1 : getNodeIdx(comp.id, 'inB');
          const out = getNodeIdx(comp.id, 'out');

          // High input impedance to GND
          if (inA >= 0) A[inA][inA] += 1e-6;
          if (inB >= 0) A[inB][inB] += 1e-6;

          const va = inA >= 0 ? xPrev[inA] : 0;
          const vb = inB >= 0 ? xPrev[inB] : 0;
          const aHigh = va >= vth;
          const bHigh = vb >= vth;

          let outHigh = false;
          if (comp.type === 'logic_and') outHigh = aHigh && bHigh;
          else if (comp.type === 'logic_or') outHigh = aHigh || bHigh;
          else if (comp.type === 'logic_not') outHigh = !aHigh;
          else if (comp.type === 'logic_nand') outHigh = !(aHigh && bHigh);
          else if (comp.type === 'logic_nor') outHigh = !(aHigh || bHigh);
          else if (comp.type === 'logic_xor') outHigh = aHigh !== bHigh;
          else if (comp.type === 'logic_xnor') outHigh = aHigh === bHigh;

          const vOutTarget = outHigh ? vcc : 0.05;
          const rOut = 50;
          if (out >= 0) {
            A[out][out] += 1 / rOut;
            z[out] += vOutTarget / rOut;
          }
          break;
        }

        case 'ic_555': {
          const vccIdx = getNodeIdx(comp.id, 'vcc');
          const gndIdx = getNodeIdx(comp.id, 'gnd');
          const trigIdx = getNodeIdx(comp.id, 'trig');
          const thresIdx = getNodeIdx(comp.id, 'thres');
          const dischIdx = getNodeIdx(comp.id, 'disch');
          const outIdx = getNodeIdx(comp.id, 'out');

          const vVcc = vccIdx >= 0 ? xPrev[vccIdx] : Number(comp.properties.supplyDefault ?? 5);
          const vGnd = gndIdx >= 0 ? xPrev[gndIdx] : 0;
          const vSup = Math.max(1, vVcc - vGnd);
          const vTrig = (trigIdx >= 0 ? xPrev[trigIdx] : vSup / 2) - vGnd;
          const vThres = (thresIdx >= 0 ? xPrev[thresIdx] : vSup / 2) - vGnd;

          let q = opts.memory.timer555State[comp.id] ?? true;
          if (vTrig < vSup / 3) q = true;
          else if (vThres > (2 * vSup) / 3) q = false;
          opts.memory.timer555State[comp.id] = q;

          // Quiescent supply current ~5mA
          stampG(A, vccIdx, gndIdx, 1 / 1000);
          if (trigIdx >= 0) A[trigIdx][trigIdx] += 1e-7;
          if (thresIdx >= 0) A[thresIdx][thresIdx] += 1e-7;

          // Output driver
          const vTarget = q ? vGnd + Math.max(0, vSup - 0.2) : vGnd + 0.1;
          if (outIdx >= 0) {
            A[outIdx][outIdx] += 1 / 50;
            z[outIdx] += vTarget / 50;
          }
          // Discharge transistor (open when Q high, pulls to GND when Q low)
          stampG(A, dischIdx, gndIdx, q ? 1e-9 : 1 / 10);
          break;
        }
      }
    }

    const sol = solveLinearSystem(A, z);
    if (!sol) {
      return null;
    }

    // Apply diode/BJT voltage step damping on nonlinear steps
    let maxDelta = 0;
    for (let i = 0; i < numNodes; i++) {
      const diff = Math.abs(sol[i] - xPrev[i]);
      if (diff > maxDelta) maxDelta = diff;
    }

    // Gentle damping if huge nonlinear jump
    const hasNonlinear = activeComps.some((c) =>
      [
        'diode',
        'zener_diode',
        'led',
        'schottky_diode',
        'bridge_rectifier',
        'npn_transistor',
        'pnp_transistor',
        'n_mosfet',
        'p_mosfet',
        'n_jfet',
        'p_jfet',
        'scr',
        'triac',
      ].includes(c.type)
    );

    if (hasNonlinear && maxDelta > 0.8 && iter < maxIter - 5) {
      const damp = Math.min(1, 0.8 / maxDelta);
      for (let i = 0; i < dim; i++) {
        xCurr[i] = xPrev[i] + damp * (sol[i] - xPrev[i]);
      }
    } else {
      xCurr = sol;
    }

    // Extra check: ensure diode junction steps don't overshoot wildly
    for (const comp of activeComps) {
      if (comp.type === 'diode' || comp.type === 'led' || comp.type === 'schottky_diode' || comp.type === 'zener_diode') {
        const a = getNodeIdx(comp.id, 'anode');
        const k = getNodeIdx(comp.id, 'cathode');
        const vNew = (a >= 0 ? xCurr[a] : 0) - (k >= 0 ? xCurr[k] : 0);
        const vOld = (a >= 0 ? xPrev[a] : 0) - (k >= 0 ? xPrev[k] : 0);
        const limited = limitDiodeStep(vNew, vOld, 1.6 * VT);
        if (Math.abs(limited - vNew) > 0.05 && a >= 0 && k < 0) {
          xCurr[a] = limited;
        }
      }
    }

    let deltaAfter = 0;
    for (let i = 0; i < dim; i++) {
      deltaAfter = Math.max(deltaAfter, Math.abs(xCurr[i] - xPrev[i]));
    }
    xPrev = [...xCurr];

    if (deltaAfter < 1e-6 && (!hasNonlinear || maxDelta < 1e-5)) {
      converged = true;
      break;
    }
    if (!hasNonlinear && iter >= 2) {
      converged = true;
      break;
    }
  }

  // Reconstruct nodeVoltages map
  const nodeVoltages: Record<string, number> = { '0': 0 };
  for (const [nId, idx] of Object.entries(nodeIndex)) {
    nodeVoltages[nId] = xPrev[idx] ?? 0;
  }

  const getV = (compId: string, termId: string): number => {
    const nId = topology.terminalToNode[terminalKey(compId, termId)];
    if (!nId) return 0;
    return nodeVoltages[nId] ?? 0;
  };

  // Compute component results & terminal currents (entering component = positive)
  const componentResults: Record<string, ComponentResult> = {};
  const terminalCurrentLeavingNode: Record<string, number> = {}; // "compId:termId" -> A leaving node into component

  for (const comp of activeComps) {
    const def = COMPONENT_DEFINITIONS[comp.type];
    if (!def) continue;
    const tVoltages: Record<string, number> = {};
    const tCurrents: Record<string, number> = {};
    for (const t of def.terminals) {
      tVoltages[t.id] = getV(comp.id, t.id);
      tCurrents[t.id] = 0;
    }

    let voltage = 0;
    let current = 0;
    let power = 0;
    const extra: ComponentResult['extra'] = {};

    switch (comp.type) {
      case 'dc_battery':
      case 'dc_voltage_source':
      case 'adjustable_psu': {
        const vPos = tVoltages['pos'] ?? 0;
        const vNeg = tVoltages['neg'] ?? 0;
        voltage = vPos - vNeg;
        // Branch current in MNA: current flows from neg -> pos inside source, leaves pos (+), enters neg (-)
        const iBranch = xPrev[branchIndex[comp.id]] ?? 0;
        // Conventional current leaving '+' terminal is iBranch (Wait: in stampVSource: A[pIdx][brIdx] += 1 means +I_br leaves pIdx, enters nIdx!)
        // Wait: KCL sum of currents LEAVING node = 0!
        // Since A[pIdx][brIdx] = +1, I_br is current LEAVING pIdx into the voltage source, which means INTO '+' terminal!
        // Let's verify: for a source with V+ = 12V, resistor R=100 from V+ to GND:
        // At V+: (V+)/R + I_br = 0 -> I_br = -V+/R = -0.12A.
        // So current COMING OUT of '+' terminal into the external resistor is -I_br = +0.12A!
        const iOutOfPos = -iBranch;
        current = iOutOfPos;
        power = -voltage * iOutOfPos; // Negative = supplying power to circuit!
        tCurrents['pos'] = -iOutOfPos; // entering component at pos
        tCurrents['neg'] = iOutOfPos;
        break;
      }

      case 'ac_voltage_source':
      case 'function_generator': {
        const vPos = tVoltages['pos'] ?? 0;
        const vNeg = tVoltages['neg'] ?? 0;
        voltage = vPos - vNeg;
        const iOutOfPos = -(xPrev[branchIndex[comp.id]] ?? 0);
        current = iOutOfPos;
        power = -voltage * iOutOfPos;
        tCurrents['pos'] = -iOutOfPos;
        tCurrents['neg'] = iOutOfPos;
        break;
      }

      case 'current_source': {
        const iRaw = getPropSI(comp, 'current', 0.1);
        const reversed = comp.properties.polarity === 'reversed';
        const iOut = reversed ? -iRaw : iRaw;
        voltage = (tVoltages['out'] ?? 0) - (tVoltages['in'] ?? 0);
        current = iOut;
        power = -voltage * iOut;
        tCurrents['out'] = -iOut;
        tCurrents['in'] = iOut;
        break;
      }

      case 'resistor': {
        const r = Math.max(1e-4, getPropSI(comp, 'resistance', 100));
        voltage = (tVoltages['p1'] ?? 0) - (tVoltages['p2'] ?? 0);
        current = voltage / r;
        power = voltage * current;
        tCurrents['p1'] = current;
        tCurrents['p2'] = -current;
        break;
      }

      case 'variable_resistor': {
        const rMax = Math.max(1e-3, getPropSI(comp, 'resistance', 10000));
        const wiper = Math.max(0.005, Math.min(1, Number(comp.properties.wiper ?? 50) / 100));
        const r = Math.max(1e-3, rMax * wiper);
        voltage = (tVoltages['p1'] ?? 0) - (tVoltages['p2'] ?? 0);
        current = voltage / r;
        power = voltage * current;
        tCurrents['p1'] = current;
        tCurrents['p2'] = -current;
        break;
      }

      case 'potentiometer': {
        const rTotal = Math.max(1e-2, getPropSI(comp, 'resistance', 10000));
        const wFrac = Math.max(0.01, Math.min(0.99, Number(comp.properties.wiper ?? 50) / 100));
        const r1 = rTotal * wFrac;
        const r2 = rTotal * (1 - wFrac);
        const vA = tVoltages['p1'] ?? 0;
        const vW = tVoltages['wiper'] ?? 0;
        const vB = tVoltages['p2'] ?? 0;
        const iA = (vA - vW) / r1;
        const iB = (vB - vW) / r2;
        voltage = vA - vB;
        current = iA;
        power = (vA - vW) * iA + (vB - vW) * iB;
        tCurrents['p1'] = iA;
        tCurrents['p2'] = iB;
        tCurrents['wiper'] = -(iA + iB);
        break;
      }

      case 'capacitor':
      case 'polarized_capacitor': {
        const c = Math.max(1e-15, getPropSI(comp, 'capacitance', 100e-6));
        const t1 = def.terminals[0].id;
        const t2 = def.terminals[1].id;
        voltage = (tVoltages[t1] ?? 0) - (tVoltages[t2] ?? 0);
        if (opts.isTransient && opts.dt > 0) {
          const vPrev = opts.memory.capVoltages[comp.id] ?? Number(comp.properties.initialVoltage ?? 0);
          current = (c * (voltage - vPrev)) / opts.dt;
          opts.memory.capVoltages[comp.id] = voltage;
        } else {
          current = 0;
        }
        power = voltage * current;
        tCurrents[t1] = current;
        tCurrents[t2] = -current;
        break;
      }

      case 'inductor': {
        const iBr = xPrev[branchIndex[comp.id]] ?? 0;
        voltage = (tVoltages['p1'] ?? 0) - (tVoltages['p2'] ?? 0);
        current = iBr;
        if (opts.isTransient) {
          opts.memory.indCurrents[comp.id] = iBr;
        }
        power = voltage * current;
        tCurrents['p1'] = iBr;
        tCurrents['p2'] = -iBr;
        break;
      }

      case 'transformer': {
        const iP = xPrev[branchIndex[comp.id]] ?? 0;
        const iS = xPrev[branchIndex[comp.id] + 1] ?? 0;
        const vp = (tVoltages['p1'] ?? 0) - (tVoltages['p2'] ?? 0);
        const vs = (tVoltages['s1'] ?? 0) - (tVoltages['s2'] ?? 0);
        voltage = vs;
        current = -iS;
        power = vp * iP + vs * iS;
        tCurrents['p1'] = iP;
        tCurrents['p2'] = -iP;
        tCurrents['s1'] = iS;
        tCurrents['s2'] = -iS;
        break;
      }

      case 'diode':
      case 'led':
      case 'schottky_diode':
      case 'zener_diode': {
        voltage = (tVoltages['anode'] ?? 0) - (tVoltages['cathode'] ?? 0);
        let vf = Number(comp.properties.forwardVoltage ?? 0.7);
        let n = 1.6;
        if (comp.type === 'schottky_diode') {
          vf = Number(comp.properties.forwardVoltage ?? 0.3);
          n = 1.2;
        } else if (comp.type === 'led') {
          const color = String(comp.properties.color ?? 'red');
          const defaultVf = color === 'blue' ? 3.2 : color === 'white' ? 3.3 : color === 'green' ? 2.2 : color === 'amber' ? 2.1 : 2.0;
          vf = Number(comp.properties.forwardVoltage ?? defaultVf);
          n = 2.0;
        }
        const vz = comp.type === 'zener_diode' ? Number(comp.properties.zenerVoltage ?? 5.1) : undefined;
        const { id } = evalDiodeIV(voltage, vf, n, vz);
        current = id;
        power = voltage * current;
        tCurrents['anode'] = current;
        tCurrents['cathode'] = -current;
        extra.conducting = Math.abs(current) > 1e-4;
        if (comp.type === 'led') {
          const iRated = Math.max(1e-4, getPropSI(comp, 'ratedCurrent', 0.02));
          extra.ledBrightness = Math.max(0, Math.min(1.5, current / iRated));
        }
        break;
      }

      case 'bridge_rectifier': {
        const vf = Number(comp.properties.forwardVoltage ?? 0.7);
        const vAc1 = tVoltages['ac1'] ?? 0;
        const vAc2 = tVoltages['ac2'] ?? 0;
        const vPos = tVoltages['pos'] ?? 0;
        const vNeg = tVoltages['neg'] ?? 0;
        const d1 = evalDiodeIV(vAc1 - vPos, vf, 1.6).id;
        const d2 = evalDiodeIV(vAc2 - vPos, vf, 1.6).id;
        const d3 = evalDiodeIV(vNeg - vAc1, vf, 1.6).id;
        const d4 = evalDiodeIV(vNeg - vAc2, vf, 1.6).id;
        voltage = vPos - vNeg;
        current = d1 + d2;
        power = (vAc1 - vPos) * d1 + (vAc2 - vPos) * d2 + (vNeg - vAc1) * d3 + (vNeg - vAc2) * d4;
        tCurrents['ac1'] = d1 - d3;
        tCurrents['ac2'] = d2 - d4;
        tCurrents['pos'] = -(d1 + d2);
        tCurrents['neg'] = d3 + d4;
        break;
      }

      case 'npn_transistor':
      case 'pnp_transistor': {
        const isNpn = comp.type === 'npn_transistor';
        const beta = Math.max(5, Number(comp.properties.beta ?? 100));
        const vbeOn = Number(comp.properties.vbe ?? 0.7);
        const vc = tVoltages['collector'] ?? 0;
        const vb = tVoltages['base'] ?? 0;
        const ve = tVoltages['emitter'] ?? 0;
        const pol = isNpn ? 1 : -1;
        const vbe = pol * (vb - ve);
        const vbc = pol * (vb - vc);
        const alphaF = beta / (beta + 1);
        const alphaR = 0.5;
        const { is, nVt } = diodeParams(vbeOn, 1.4);
        const iF = is * (Math.exp(Math.min(38, vbe / nVt)) - 1);
        const iR = is * (Math.exp(Math.min(38, vbc / nVt)) - 1);
        const ic = pol * (alphaF * iF - iR);
        const ib = pol * ((1 - alphaF) * iF + (1 - alphaR) * iR);
        const ie = -(ic + ib);
        voltage = vc - ve;
        current = ic;
        power = vc * ic + vb * ib + ve * ie;
        tCurrents['collector'] = ic;
        tCurrents['base'] = ib;
        tCurrents['emitter'] = ie;
        extra.vbe = vbe;
        extra.conducting = Math.abs(ic) > 1e-4;
        break;
      }

      case 'n_mosfet':
      case 'p_mosfet': {
        const isN = comp.type === 'n_mosfet';
        const vth = Math.abs(Number(comp.properties.vth ?? 2.0));
        const kp = Math.max(1e-4, Number(comp.properties.kp ?? 0.5));
        const vd = tVoltages['drain'] ?? 0;
        const vg = tVoltages['gate'] ?? 0;
        const vs = tVoltages['source'] ?? 0;
        const pol = isN ? 1 : -1;
        let vgs = pol * (vg - vs);
        let vds = pol * (vd - vs);
        let swapped = false;
        if (vds < 0) {
          swapped = true;
          vgs = pol * (vg - vd);
          vds = -vds;
        }
        let idVal = 0;
        if (vgs > vth) {
          const vov = vgs - vth;
          idVal = vds < vov ? kp * (vov * vds - 0.5 * vds * vds) * (1 + 0.02 * vds) : 0.5 * kp * vov * vov * (1 + 0.02 * vds);
        }
        const signedId = (swapped ? -1 : 1) * pol * idVal;
        voltage = vd - vs;
        current = signedId;
        power = (vd - vs) * signedId;
        tCurrents['drain'] = signedId;
        tCurrents['source'] = -signedId;
        tCurrents['gate'] = 0;
        extra.vgs = vgs;
        extra.conducting = Math.abs(signedId) > 1e-4;
        break;
      }

      case 'n_jfet':
      case 'p_jfet': {
        const isN = comp.type === 'n_jfet';
        const vp = Math.abs(Number(comp.properties.vp ?? 3.0));
        const idss = Math.max(1e-4, Number(comp.properties.idss ?? 10) * 1e-3);
        const vd = tVoltages['drain'] ?? 0;
        const vg = tVoltages['gate'] ?? 0;
        const vs = tVoltages['source'] ?? 0;
        const pol = isN ? 1 : -1;
        const vgs = pol * (vg - vs);
        const vds = Math.max(0, pol * (vd - vs));
        const factor = 1 + vgs / vp;
        let idVal = 0;
        if (factor > 0) {
          const vpinch = vp * factor;
          idVal = vds < vpinch ? (idss / (vp * vp)) * (2 * vpinch * vds - vds * vds) : idss * factor * factor;
        }
        const signedId = pol * idVal;
        voltage = vd - vs;
        current = signedId;
        power = voltage * current;
        tCurrents['drain'] = signedId;
        tCurrents['source'] = -signedId;
        break;
      }

      case 'spst_switch':
      case 'toggle_switch':
      case 'push_button': {
        const closed = Boolean(comp.properties.closed);
        voltage = (tVoltages['p1'] ?? 0) - (tVoltages['p2'] ?? 0);
        current = closed ? voltage / 1e-3 : 0;
        power = voltage * current;
        tCurrents['p1'] = current;
        tCurrents['p2'] = -current;
        extra.conducting = closed;
        break;
      }

      case 'spdt_switch': {
        const pos = comp.properties.position === 'B' ? 'B' : 'A';
        const vCom = tVoltages['com'] ?? 0;
        const vNo = tVoltages['no'] ?? 0;
        const vNc = tVoltages['nc'] ?? 0;
        const iNo = pos === 'A' ? (vCom - vNo) / 1e-3 : 0;
        const iNc = pos === 'B' ? (vCom - vNc) / 1e-3 : 0;
        voltage = pos === 'A' ? vCom - vNo : vCom - vNc;
        current = iNo + iNc;
        power = Math.abs(voltage * current);
        tCurrents['com'] = current;
        tCurrents['no'] = -iNo;
        tCurrents['nc'] = -iNc;
        break;
      }

      case 'relay': {
        const vCoil = (tVoltages['coil1'] ?? 0) - (tVoltages['coil2'] ?? 0);
        const rCoil = Math.max(1, getPropSI(comp, 'coilResistance', 100));
        const iCoil = vCoil / rCoil;
        const energized = Boolean(opts.memory.relayEnergized[comp.id]);
        const vCom = tVoltages['com'] ?? 0;
        const vNo = tVoltages['no'] ?? 0;
        const vNc = tVoltages['nc'] ?? 0;
        const iNo = energized ? (vCom - vNo) / 1e-3 : 0;
        const iNc = !energized ? (vCom - vNc) / 1e-3 : 0;
        voltage = vCoil;
        current = iCoil;
        power = vCoil * iCoil;
        tCurrents['coil1'] = iCoil;
        tCurrents['coil2'] = -iCoil;
        tCurrents['com'] = iNo + iNc;
        tCurrents['no'] = -iNo;
        tCurrents['nc'] = -iNc;
        extra.coilEnergized = energized;
        break;
      }

      case 'fuse': {
        const rating = Math.max(1e-3, getPropSI(comp, 'rating', 1));
        const blown = Boolean(comp.properties.blown) || Boolean(opts.memory.fuseBlown[comp.id]);
        voltage = (tVoltages['p1'] ?? 0) - (tVoltages['p2'] ?? 0);
        current = blown ? 0 : voltage / 0.05;
        if (!blown && Math.abs(current) > rating * 1.001) {
          opts.memory.fuseBlown[comp.id] = true;
          extra.blown = true;
        } else {
          extra.blown = blown;
        }
        power = voltage * current;
        tCurrents['p1'] = current;
        tCurrents['p2'] = -current;
        break;
      }

      case 'voltmeter':
      case 'digital_multimeter': {
        voltage = (tVoltages['pos'] ?? 0) - (tVoltages['neg'] ?? 0);
        if (comp.type === 'digital_multimeter' && comp.properties.measureMode === 'current') {
          current = xPrev[branchIndex[comp.id]] ?? 0;
        } else {
          current = voltage / 1e7;
        }
        power = voltage * current;
        tCurrents['pos'] = current;
        tCurrents['neg'] = -current;
        break;
      }

      case 'ammeter': {
        voltage = (tVoltages['pos'] ?? 0) - (tVoltages['neg'] ?? 0);
        current = xPrev[branchIndex[comp.id]] ?? 0;
        power = 0;
        tCurrents['pos'] = current;
        tCurrents['neg'] = -current;
        break;
      }

      case 'ohmmeter': {
        voltage = (tVoltages['pos'] ?? 0) - (tVoltages['neg'] ?? 0);
        current = 0.001; // 1 mA test current
        extra.ohmReading = Math.max(0, voltage / 0.001);
        tCurrents['pos'] = -0.001;
        tCurrents['neg'] = 0.001;
        break;
      }

      case 'wattmeter': {
        const iBr = xPrev[branchIndex[comp.id]] ?? 0;
        const vLoad = (tVoltages['out'] ?? 0) - (tVoltages['ref'] ?? 0);
        voltage = vLoad;
        current = iBr;
        power = vLoad * iBr;
        tCurrents['in'] = iBr;
        tCurrents['out'] = -iBr;
        break;
      }

      case 'oscilloscope': {
        voltage = (tVoltages['ch1'] ?? 0) - (tVoltages['ref'] ?? 0);
        current = 0;
        break;
      }

      case 'logic_and':
      case 'logic_or':
      case 'logic_not':
      case 'logic_nand':
      case 'logic_nor':
      case 'logic_xor':
      case 'logic_xnor': {
        const vcc = Number(comp.properties.vcc ?? 5);
        const vth = Number(comp.properties.threshold ?? 2.5);
        const aHigh = (tVoltages['inA'] ?? 0) >= vth;
        const bHigh = (tVoltages['inB'] ?? 0) >= vth;
        let outHigh = false;
        if (comp.type === 'logic_and') outHigh = aHigh && bHigh;
        else if (comp.type === 'logic_or') outHigh = aHigh || bHigh;
        else if (comp.type === 'logic_not') outHigh = !aHigh;
        else if (comp.type === 'logic_nand') outHigh = !(aHigh && bHigh);
        else if (comp.type === 'logic_nor') outHigh = !(aHigh || bHigh);
        else if (comp.type === 'logic_xor') outHigh = aHigh !== bHigh;
        else if (comp.type === 'logic_xnor') outHigh = aHigh === bHigh;
        const vTarget = outHigh ? vcc : 0.05;
        const vOut = tVoltages['out'] ?? 0;
        const iOut = (vTarget - vOut) / 50; // current leaving gate output
        voltage = vOut;
        current = iOut;
        power = Math.abs(vOut * iOut);
        tCurrents['out'] = -iOut;
        extra.logicOutput = outHigh;
        break;
      }

      case 'ic_555': {
        const q = Boolean(opts.memory.timer555State[comp.id]);
        const vOut = tVoltages['out'] ?? 0;
        const vVcc = tVoltages['vcc'] ?? 5;
        const vGnd = tVoltages['gnd'] ?? 0;
        const vTarget = q ? Math.max(vGnd, vVcc - 0.2) : vGnd + 0.1;
        const iOut = (vTarget - vOut) / 50;
        voltage = vOut;
        current = iOut;
        tCurrents['out'] = -iOut;
        extra.logicOutput = q;
        break;
      }

      case 'scr':
      case 'triac': {
        const t1Id = comp.type === 'scr' ? 'anode' : 'mt1';
        const t2Id = comp.type === 'scr' ? 'cathode' : 'mt2';
        voltage = (tVoltages[t1Id] ?? 0) - (tVoltages[t2Id] ?? 0);
        const latched = Boolean(opts.memory.scrLatched[comp.id]);
        current = latched ? voltage / 0.2 : 0;
        power = voltage * current;
        tCurrents[t1Id] = current;
        tCurrents[t2Id] = -current;
        extra.conducting = latched;
        break;
      }
    }

    for (const [tId, cur] of Object.entries(tCurrents)) {
      terminalCurrentLeavingNode[terminalKey(comp.id, tId)] = cur;
    }

    componentResults[comp.id] = {
      componentId: comp.id,
      refName: comp.refName,
      type: comp.type,
      displayValue: formatComponentDisplayValue(comp),
      voltage,
      current,
      power,
      terminalVoltages: tVoltages,
      terminalCurrents: tCurrents,
      extra,
    };
  }

  // Solve wire currents on each electrical node using tree KCL propagation
  const wireCurrents = computeWireCurrents(topology, wires, terminalCurrentLeavingNode);

  return {
    converged,
    iterations: iter,
    nodeVoltages,
    solutionVector: xPrev,
    componentResults,
    wireCurrents,
    diodeSmallSignalGd,
    mosfetSmallSignal,
    bjtSmallSignal,
  };
}

function computeWireCurrents(
  topology: TopologyGraph,
  wires: Wire[],
  terminalCurrentLeavingNode: Record<string, number>
): Record<string, number> {
  const wireCurrents: Record<string, number> = {};
  const wiresByNode: Record<string, Wire[]> = {};

  for (const w of wires) {
    const nId = topology.wireToNode[w.id];
    if (!nId) continue;
    if (!wiresByNode[nId]) wiresByNode[nId] = [];
    wiresByNode[nId].push(w);
    wireCurrents[w.id] = 0;
  }

  // For each node, run BFS spanning tree over terminals connected by wires and accumulate KCL currents bottom-up
  for (const node of topology.nodes) {
    const nodeWires = wiresByNode[node.id];
    if (!nodeWires || nodeWires.length === 0) continue;

    // Build adjacency list of terminal keys in this node
    const adj: Record<string, Array<{ neighbor: string; wire: Wire; dir: 1 | -1 }>> = {};
    for (const w of nodeWires) {
      const k1 = terminalKey(w.from.componentId, w.from.terminalId);
      const k2 = terminalKey(w.to.componentId, w.to.terminalId);
      if (!adj[k1]) adj[k1] = [];
      if (!adj[k2]) adj[k2] = [];
      adj[k1].push({ neighbor: k2, wire: w, dir: 1 }); // wire flows k1 -> k2
      adj[k2].push({ neighbor: k1, wire: w, dir: -1 }); // wire flows k2 -> k1
    }

    const visited = new Set<string>();
    for (const startKey of Object.keys(adj)) {
      if (visited.has(startKey)) continue;
      // DFS post-order to sum currents
      const dfs = (u: string): number => {
        visited.add(u);
        // Net current injected into node at terminal u = - (current leaving node into component)
        let netIn = -(terminalCurrentLeavingNode[u] ?? 0);
        for (const edge of adj[u] || []) {
          if (!visited.has(edge.neighbor)) {
            const childNet = dfs(edge.neighbor);
            // childNet flows from child -> u, so from u -> child is -childNet
            const flowFromU = -childNet;
            wireCurrents[edge.wire.id] = edge.dir === 1 ? flowFromU : -flowFromU;
            netIn += childNet;
          }
        }
        return netIn;
      };
      dfs(startKey);
    }
  }

  return wireCurrents;
}

// ======================== OVERVIEW ANALYTICS ========================

function computeOverview(
  components: CircuitComponent[],
  wires: Wire[],
  topology: TopologyGraph,
  compResults: Record<string, ComponentResult>
): CircuitOverviewStats {
  const activeComps = components.filter((c) => c.type !== 'junction' && c.type !== 'ground');
  let totalSourceVoltage = 0;
  let totalSourceCurrent = 0;
  let totalPowerSupplied = 0;
  let totalPowerDissipated = 0;

  for (const res of Object.values(compResults)) {
    const isSource = [
      'dc_battery',
      'dc_voltage_source',
      'ac_voltage_source',
      'current_source',
      'adjustable_psu',
      'function_generator',
    ].includes(res.type);

    if (isSource) {
      totalSourceVoltage += Math.abs(res.voltage);
      if (res.power < 0) {
        totalPowerSupplied += -res.power;
        totalSourceCurrent += Math.abs(res.current);
      } else {
        totalPowerDissipated += res.power;
      }
    } else {
      if (res.power > 0) totalPowerDissipated += res.power;
    }
  }

  const resistors = activeComps.filter((c) => c.type === 'resistor');
  let seriesResistance: number | null = null;
  let parallelResistance: number | null = null;
  let equivalentResistance: number | null = null;

  if (totalSourceCurrent > 1e-9 && totalSourceVoltage > 0) {
    equivalentResistance = totalSourceVoltage / totalSourceCurrent;
  }

  if (resistors.length >= 1) {
    const rVals = resistors.map((r) => getPropSI(r, 'resistance', 100));
    seriesResistance = rVals.reduce((acc, v) => acc + v, 0);
    const invSum = rVals.reduce((acc, v) => acc + 1 / Math.max(1e-6, v), 0);
    parallelResistance = invSum > 0 ? 1 / invSum : null;
  }

  let topologyHint = 'Mixed Network';
  if (resistors.length === 1) {
    topologyHint = 'Single Load Circuit';
  } else if (equivalentResistance !== null && seriesResistance !== null && Math.abs(equivalentResistance - seriesResistance) / seriesResistance < 0.05) {
    topologyHint = 'Series Topology';
  } else if (equivalentResistance !== null && parallelResistance !== null && Math.abs(equivalentResistance - parallelResistance) / Math.max(1e-6, parallelResistance) < 0.05) {
    topologyHint = 'Parallel Topology';
  }

  return {
    totalSourceVoltage,
    totalSourceCurrent,
    equivalentResistance,
    seriesResistance,
    parallelResistance,
    totalPowerSupplied,
    totalPowerDissipated,
    componentCount: activeComps.length,
    nodeCount: topology.nodes.length,
    wireCount: wires.length,
    topologyHint,
  };
}

// ======================== PUBLIC SOLVER ENTRY POINT ========================

export function runCircuitSimulation(
  components: CircuitComponent[],
  wires: Wire[],
  config: SimulationConfig
): SimulationResult {
  const topology = buildTopology(components, wires);
  const activeComps = components.filter((c) => c.type !== 'junction' && c.type !== 'ground');

  if (activeComps.length === 0 || !topology.hasGround) {
    return {
      mode: config.mode,
      converged: false,
      iterations: 0,
      timestamp: Date.now(),
      errorMessage: !topology.hasGround
        ? 'Missing Ground (GND) reference node. Add a Ground symbol before simulating.'
        : 'Add circuit components to run simulation.',
      nodeResults: {},
      componentResults: {},
      wireCurrents: {},
      overview: {
        totalSourceVoltage: 0,
        totalSourceCurrent: 0,
        equivalentResistance: null,
        seriesResistance: null,
        parallelResistance: null,
        totalPowerSupplied: 0,
        totalPowerDissipated: 0,
        componentCount: activeComps.length,
        nodeCount: topology.nodes.length,
        wireCount: wires.length,
        topologyHint: 'Incomplete',
      },
    };
  }

  const memory: DynamicMemory = {
    capVoltages: {},
    indCurrents: {},
    scrLatched: {},
    timer555State: {},
    fuseBlown: {},
    relayEnergized: {},
  };

  for (const c of activeComps) {
    if (c.type === 'capacitor' || c.type === 'polarized_capacitor') {
      memory.capVoltages[c.id] = Number(c.properties.initialVoltage ?? 0);
    }
    if (c.type === 'inductor') {
      memory.indCurrents[c.id] = Number(c.properties.initialCurrent ?? 0);
    }
  }

  // Always compute DC Operating Point first
  const dcOut = solveOperatingStep(components, wires, topology, {
    isTransient: false,
    time: 0,
    dt: 0,
    memory: {
      capVoltages: { ...memory.capVoltages },
      indCurrents: { ...memory.indCurrents },
      scrLatched: {},
      timer555State: {},
      fuseBlown: {},
      relayEnergized: {},
    },
  });

  if (!dcOut || !dcOut.converged) {
    return {
      mode: config.mode,
      converged: false,
      iterations: dcOut?.iterations ?? 0,
      timestamp: Date.now(),
      errorMessage:
        'Solver failed to converge (possible singular matrix, short-circuited voltage source, or floating node). Check Diagnostics.',
      nodeResults: {},
      componentResults: {},
      wireCurrents: {},
      overview: computeOverview(components, wires, topology, {}),
    };
  }

  const buildNodeResults = (nodeVoltages: Record<string, number>): Record<string, NodeResult> => {
    const res: Record<string, NodeResult> = {};
    for (const n of topology.nodes) {
      const refs = new Set<string>();
      for (const ep of n.terminals) {
        const comp = components.find((c) => c.id === ep.componentId);
        if (comp && comp.type !== 'junction') refs.add(comp.refName);
      }
      res[n.id] = {
        nodeId: n.id,
        voltage: nodeVoltages[n.id] ?? 0,
        connectedRefs: Array.from(refs),
        terminals: n.terminals,
      };
    }
    return res;
  };

  // ======================== DC MODE ========================
  if (config.mode === 'dc') {
    return {
      mode: 'dc',
      converged: true,
      iterations: dcOut.iterations,
      timestamp: Date.now(),
      nodeResults: buildNodeResults(dcOut.nodeVoltages),
      componentResults: dcOut.componentResults,
      wireCurrents: dcOut.wireCurrents,
      overview: computeOverview(components, wires, topology, dcOut.componentResults),
    };
  }

  // ======================== TRANSIENT MODE ========================
  if (config.mode === 'transient') {
    const duration = Math.max(1e-5, config.transientDuration || 0.05);
    const maxSteps = 320;
    const rawDt = Math.max(1e-7, config.transientStep || duration / 200);
    const steps = Math.min(maxSteps, Math.max(40, Math.round(duration / rawDt)));
    const dt = duration / steps;

    // Reset dynamic memory to initial conditions for transient start
    const tranMem: DynamicMemory = {
      capVoltages: {},
      indCurrents: {},
      scrLatched: {},
      timer555State: {},
      fuseBlown: {},
      relayEnergized: {},
    };
    for (const c of activeComps) {
      if (c.type === 'capacitor' || c.type === 'polarized_capacitor') {
        tranMem.capVoltages[c.id] = Number(c.properties.initialVoltage ?? 0);
      }
      if (c.type === 'inductor') {
        tranMem.indCurrents[c.id] = Number(c.properties.initialCurrent ?? 0);
      }
    }

    const samples: TransientSample[] = [];
    let lastStepOut = dcOut;
    let prevGuess = dcOut.solutionVector;

    for (let k = 0; k <= steps; k++) {
      const t = k * dt;
      const stepOut = solveOperatingStep(components, wires, topology, {
        isTransient: true,
        time: t,
        dt: k === 0 ? dt * 0.1 : dt,
        memory: tranMem,
        initialGuess: prevGuess,
        maxNRIterations: 35,
      });
      if (!stepOut) break;
      lastStepOut = stepOut;
      prevGuess = stepOut.solutionVector;

      const compVoltages: Record<string, number> = {};
      const compCurrents: Record<string, number> = {};
      const compPowers: Record<string, number> = {};
      for (const [cid, cr] of Object.entries(stepOut.componentResults)) {
        compVoltages[cid] = cr.voltage;
        compCurrents[cid] = cr.current;
        compPowers[cid] = cr.power;
      }

      samples.push({
        time: t,
        nodeVoltages: { ...stepOut.nodeVoltages },
        componentVoltages: compVoltages,
        componentCurrents: compCurrents,
        componentPowers: compPowers,
      });
    }

    return {
      mode: 'transient',
      converged: true,
      iterations: lastStepOut.iterations,
      timestamp: Date.now(),
      nodeResults: buildNodeResults(lastStepOut.nodeVoltages),
      componentResults: lastStepOut.componentResults,
      wireCurrents: lastStepOut.wireCurrents,
      overview: computeOverview(components, wires, topology, lastStepOut.componentResults),
      transientSamples: samples,
    };
  }

  // ======================== AC FREQUENCY ANALYSIS MODE ========================
  const fStart = Math.max(0.1, config.acStartFreq || 1);
  const fStop = Math.max(fStart * 2, config.acStopFreq || 100000);
  const ppd = Math.max(5, Math.min(40, config.acPointsPerDecade || 15));
  const decades = Math.log10(fStop / fStart);
  const totalPts = Math.min(180, Math.max(15, Math.round(decades * ppd)));

  const nodeIndex: Record<string, number> = {};
  let numNodes = 0;
  for (const n of topology.nodes) {
    if (!n.isGround) nodeIndex[n.id] = numNodes++;
  }
  const branchIndex: Record<string, number> = {};
  let numBranches = 0;
  for (const comp of activeComps) {
    if (
      comp.type === 'dc_battery' ||
      comp.type === 'dc_voltage_source' ||
      comp.type === 'ac_voltage_source' ||
      comp.type === 'adjustable_psu' ||
      comp.type === 'function_generator' ||
      comp.type === 'ammeter' ||
      comp.type === 'inductor' ||
      comp.type === 'wattmeter'
    ) {
      branchIndex[comp.id] = numNodes + numBranches++;
    } else if (comp.type === 'transformer') {
      branchIndex[comp.id] = numNodes + numBranches;
      numBranches += 2;
    }
  }

  const dim = numNodes + numBranches;
  const acPoints: ACFrequencyPoint[] = [];

  const getNodeIdx = (compId: string, termId: string): number => {
    const nId = topology.terminalToNode[terminalKey(compId, termId)];
    if (!nId || nId === '0') return -1;
    return nodeIndex[nId] ?? -1;
  };

  // Reference AC source amplitude for dB gain calculation
  let refAmp = 1;
  const acSrc = activeComps.find((c) => c.type === 'ac_voltage_source' || c.type === 'function_generator');
  if (acSrc) {
    refAmp = Math.max(1e-6, getPropSI(acSrc, 'amplitude', 10));
  }

  for (let i = 0; i <= totalPts; i++) {
    const freq = fStart * Math.pow(fStop / fStart, i / totalPts);
    const omega = 2 * Math.PI * freq;
    const A: Complex[][] = Array.from({ length: dim }, () =>
      Array.from({ length: dim }, () => ({ re: 0, im: 0 }))
    );
    const z: Complex[] = Array.from({ length: dim }, () => ({ re: 0, im: 0 }));

    for (let r = 0; r < numNodes; r++) {
      A[r][r] = cAdd(A[r][r], { re: 1e-11, im: 0 });
    }

    const stampCY = (a: number, b: number, y: Complex) => {
      if (a >= 0) A[a][a] = cAdd(A[a][a], y);
      if (b >= 0) A[b][b] = cAdd(A[b][b], y);
      if (a >= 0 && b >= 0) {
        A[a][b] = cSub(A[a][b], y);
        A[b][a] = cSub(A[b][a], y);
      }
    };

    for (const comp of activeComps) {
      const def = COMPONENT_DEFINITIONS[comp.type];
      if (!def) continue;
      switch (comp.type) {
        case 'ac_voltage_source':
        case 'function_generator': {
          const amp = getPropSI(comp, 'amplitude', 10);
          const phaseRad = (Number(comp.properties.phase ?? 0) * Math.PI) / 180;
          const p = getNodeIdx(comp.id, 'pos');
          const n = getNodeIdx(comp.id, 'neg');
          const br = branchIndex[comp.id];
          if (p >= 0) {
            A[p][br].re += 1;
            A[br][p].re += 1;
          }
          if (n >= 0) {
            A[n][br].re -= 1;
            A[br][n].re -= 1;
          }
          z[br] = { re: amp * Math.cos(phaseRad), im: amp * Math.sin(phaseRad) };
          break;
        }
        case 'dc_battery':
        case 'dc_voltage_source':
        case 'adjustable_psu': {
          const p = getNodeIdx(comp.id, 'pos');
          const n = getNodeIdx(comp.id, 'neg');
          const br = branchIndex[comp.id];
          const rInt = getPropSI(comp, 'internalResistance', 0);
          if (p >= 0) {
            A[p][br].re += 1;
            A[br][p].re += 1;
          }
          if (n >= 0) {
            A[n][br].re -= 1;
            A[br][n].re -= 1;
          }
          A[br][br].re -= rInt;
          break;
        }
        case 'resistor':
        case 'variable_resistor': {
          const rMax = Math.max(1e-4, getPropSI(comp, 'resistance', 100));
          const r = comp.type === 'variable_resistor' ? rMax * Math.max(0.01, Number(comp.properties.wiper ?? 50) / 100) : rMax;
          stampCY(getNodeIdx(comp.id, 'p1'), getNodeIdx(comp.id, 'p2'), { re: 1 / r, im: 0 });
          break;
        }
        case 'potentiometer': {
          const rTotal = Math.max(1e-2, getPropSI(comp, 'resistance', 10000));
          const wFrac = Math.max(0.01, Math.min(0.99, Number(comp.properties.wiper ?? 50) / 100));
          const a = getNodeIdx(comp.id, 'p1');
          const w = getNodeIdx(comp.id, 'wiper');
          const b = getNodeIdx(comp.id, 'p2');
          stampCY(a, w, { re: 1 / (rTotal * wFrac), im: 0 });
          stampCY(w, b, { re: 1 / (rTotal * (1 - wFrac)), im: 0 });
          break;
        }
        case 'capacitor':
        case 'polarized_capacitor': {
          const c = Math.max(1e-15, getPropSI(comp, 'capacitance', 100e-6));
          stampCY(getNodeIdx(comp.id, def.terminals[0].id), getNodeIdx(comp.id, def.terminals[1].id), {
            re: 0,
            im: omega * c,
          });
          break;
        }
        case 'inductor': {
          const l = Math.max(1e-12, getPropSI(comp, 'inductance', 10e-3));
          const rDcr = Math.max(1e-4, getPropSI(comp, 'seriesResistance', 0.1));
          const a = getNodeIdx(comp.id, 'p1');
          const b = getNodeIdx(comp.id, 'p2');
          const br = branchIndex[comp.id];
          if (a >= 0) {
            A[a][br].re += 1;
            A[br][a].re += 1;
          }
          if (b >= 0) {
            A[b][br].re -= 1;
            A[br][b].re -= 1;
          }
          A[br][br] = cSub(A[br][br], { re: rDcr, im: omega * l });
          break;
        }
        case 'transformer': {
          const np = Math.max(1, Number(comp.properties.primaryTurns ?? 10));
          const ns = Math.max(1, Number(comp.properties.secondaryTurns ?? 2));
          const ratio = ns / np;
          const p1 = getNodeIdx(comp.id, 'p1');
          const p2 = getNodeIdx(comp.id, 'p2');
          const s1 = getNodeIdx(comp.id, 's1');
          const s2 = getNodeIdx(comp.id, 's2');
          const brP = branchIndex[comp.id];
          const brS = brP + 1;
          if (p1 >= 0) A[p1][brP].re += 1;
          if (p2 >= 0) A[p2][brP].re -= 1;
          if (s1 >= 0) A[s1][brS].re += 1;
          if (s2 >= 0) A[s2][brS].re -= 1;
          if (s1 >= 0) A[brP][s1].re += 1;
          if (s2 >= 0) A[brP][s2].re -= 1;
          if (p1 >= 0) A[brP][p1].re -= ratio;
          if (p2 >= 0) A[brP][p2].re += ratio;
          A[brP][brS].re -= 0.05;
          A[brS][brP].re += 1;
          A[brS][brS].re += ratio;
          break;
        }
        case 'diode':
        case 'led':
        case 'schottky_diode':
        case 'zener_diode': {
          const gd = dcOut.diodeSmallSignalGd[comp.id] ?? 1e-6;
          stampCY(getNodeIdx(comp.id, 'anode'), getNodeIdx(comp.id, 'cathode'), { re: gd, im: 0 });
          break;
        }
        case 'spst_switch':
        case 'toggle_switch':
        case 'push_button': {
          const closed = Boolean(comp.properties.closed);
          stampCY(getNodeIdx(comp.id, 'p1'), getNodeIdx(comp.id, 'p2'), { re: closed ? 1000 : 1e-11, im: 0 });
          break;
        }
        case 'fuse': {
          stampCY(getNodeIdx(comp.id, 'p1'), getNodeIdx(comp.id, 'p2'), {
            re: comp.properties.blown ? 1e-11 : 20,
            im: 0,
          });
          break;
        }
        case 'voltmeter':
        case 'digital_multimeter':
        case 'oscilloscope': {
          if (comp.type === 'digital_multimeter' && comp.properties.measureMode === 'current') {
            const p = getNodeIdx(comp.id, 'pos');
            const n = getNodeIdx(comp.id, 'neg');
            const br = branchIndex[comp.id];
            if (p >= 0) {
              A[p][br].re += 1;
              A[br][p].re += 1;
            }
            if (n >= 0) {
              A[n][br].re -= 1;
              A[br][n].re -= 1;
            }
          } else {
            stampCY(
              getNodeIdx(comp.id, def.terminals[0].id),
              getNodeIdx(comp.id, def.terminals[1].id),
              { re: 1e-7, im: 0 }
            );
          }
          break;
        }
        case 'ammeter': {
          const p = getNodeIdx(comp.id, 'pos');
          const n = getNodeIdx(comp.id, 'neg');
          const br = branchIndex[comp.id];
          if (p >= 0) {
            A[p][br].re += 1;
            A[br][p].re += 1;
          }
          if (n >= 0) {
            A[n][br].re -= 1;
            A[br][n].re -= 1;
          }
          break;
        }
      }
    }

    const x = solveComplexSystem(A, z);
    if (!x) continue;

    const nodeMagnitudes: Record<string, number> = { '0': 0 };
    const nodePhasesDeg: Record<string, number> = { '0': 0 };
    const nodeGainDb: Record<string, number> = { '0': -120 };

    for (const [nId, idx] of Object.entries(nodeIndex)) {
      const cVal = x[idx];
      const mag = cAbs(cVal);
      const phase = (Math.atan2(cVal.im, cVal.re) * 180) / Math.PI;
      const db = 20 * Math.log10(Math.max(1e-9, mag / refAmp));
      nodeMagnitudes[nId] = mag;
      nodePhasesDeg[nId] = phase;
      nodeGainDb[nId] = db;
    }

    const componentCurrentMag: Record<string, number> = {};
    const componentCurrentPhaseDeg: Record<string, number> = {};
    for (const comp of activeComps) {
      if (branchIndex[comp.id] !== undefined) {
        const cI = x[branchIndex[comp.id]];
        componentCurrentMag[comp.id] = cAbs(cI);
        componentCurrentPhaseDeg[comp.id] = (Math.atan2(cI.im, cI.re) * 180) / Math.PI;
      } else if (comp.type === 'resistor' || comp.type === 'capacitor' || comp.type === 'polarized_capacitor') {
        const def = COMPONENT_DEFINITIONS[comp.type];
        const i1 = getNodeIdx(comp.id, def.terminals[0].id);
        const i2 = getNodeIdx(comp.id, def.terminals[1].id);
        const v1 = i1 >= 0 ? x[i1] : C0;
        const v2 = i2 >= 0 ? x[i2] : C0;
        const dv = cSub(v1, v2);
        let cI = C0;
        if (comp.type === 'resistor') {
          const r = Math.max(1e-4, getPropSI(comp, 'resistance', 100));
          cI = { re: dv.re / r, im: dv.im / r };
        } else {
          const c = Math.max(1e-15, getPropSI(comp, 'capacitance', 100e-6));
          cI = cMul(dv, { re: 0, im: omega * c });
        }
        componentCurrentMag[comp.id] = cAbs(cI);
        componentCurrentPhaseDeg[comp.id] = (Math.atan2(cI.im, cI.re) * 180) / Math.PI;
      }
    }

    acPoints.push({
      frequency: freq,
      nodeMagnitudes,
      nodePhasesDeg,
      nodeGainDb,
      componentCurrentMag,
      componentCurrentPhaseDeg,
    });
  }

  return {
    mode: 'ac',
    converged: true,
    iterations: dcOut.iterations,
    timestamp: Date.now(),
    nodeResults: buildNodeResults(dcOut.nodeVoltages),
    componentResults: dcOut.componentResults,
    wireCurrents: dcOut.wireCurrents,
    overview: computeOverview(components, wires, topology, dcOut.componentResults),
    acPoints,
  };
}

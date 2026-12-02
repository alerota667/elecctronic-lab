import { COMPONENT_DEFINITIONS } from '../data/componentCatalog';
import { buildTopology, terminalKey } from '../engine/topology';
import { CircuitComponent, CircuitDocument, SimulationConfig, Wire } from '../types/circuit';
import { createComponentInstance, GRID_SIZE } from './geometry';
import { getSIValue } from './units';

function parseSpiceNumber(raw: string): number {
  const s = raw.trim().toUpperCase();
  const match = s.match(/^([+-]?\d*\.?\d+(?:E[+-]?\d+)?)(MEG|G|K|M|U|N|P|F)?/);
  if (!match) return 100;
  const val = parseFloat(match[1]);
  const suffix = match[2];
  const mult: Record<string, number> = {
    G: 1e9,
    MEG: 1e6,
    K: 1e3,
    M: 1e-3,
    U: 1e-6,
    N: 1e-9,
    P: 1e-12,
    F: 1e-15,
  };
  return val * (suffix ? mult[suffix] ?? 1 : 1);
}

export function exportSpiceNetlist(doc: CircuitDocument, config: SimulationConfig): string {
  const topology = buildTopology(doc.components, doc.wires);
  const lines: string[] = [
    `* ELECTRO LAB SPICE Netlist — ${doc.name}`,
    `* Generated ${new Date().toISOString()}`,
    '',
  ];

  const getNode = (compId: string, termId: string): string => {
    const n = topology.terminalToNode[terminalKey(compId, termId)];
    return n || 'NC';
  };

  for (const comp of doc.components) {
    if (comp.type === 'junction' || comp.type === 'ground') continue;
    const def = COMPONENT_DEFINITIONS[comp.type];
    if (!def) continue;

    switch (comp.type) {
      case 'dc_battery':
      case 'dc_voltage_source':
      case 'adjustable_psu': {
        const v = getSIValue(comp.properties.voltage ?? 12, comp.units?.voltage, def.properties[0]?.unitOptions, 12);
        const signedV = comp.properties.polarity === 'reversed' ? -v : v;
        lines.push(`V_${comp.refName} ${getNode(comp.id, 'pos')} ${getNode(comp.id, 'neg')} DC ${signedV}`);
        break;
      }
      case 'ac_voltage_source':
      case 'function_generator': {
        const amp = getSIValue(comp.properties.amplitude ?? 10, comp.units?.amplitude, def.properties[0]?.unitOptions, 10);
        const freq = getSIValue(comp.properties.frequency ?? 60, comp.units?.frequency, def.properties[1]?.unitOptions, 60);
        const off = getSIValue(comp.properties.offset ?? 0, comp.units?.offset, def.properties[2]?.unitOptions, 0);
        lines.push(`V_${comp.refName} ${getNode(comp.id, 'pos')} ${getNode(comp.id, 'neg')} SIN(${off} ${amp} ${freq}) AC ${amp}`);
        break;
      }
      case 'current_source': {
        const iVal = getSIValue(comp.properties.current ?? 0.1, comp.units?.current, def.properties[0]?.unitOptions, 0.1);
        lines.push(`I_${comp.refName} ${getNode(comp.id, 'in')} ${getNode(comp.id, 'out')} DC ${iVal}`);
        break;
      }
      case 'resistor': {
        const r = getSIValue(comp.properties.resistance ?? 100, comp.units?.resistance, def.properties[0]?.unitOptions, 100);
        lines.push(`${comp.refName} ${getNode(comp.id, 'p1')} ${getNode(comp.id, 'p2')} ${r}`);
        break;
      }
      case 'capacitor':
      case 'polarized_capacitor': {
        const c = getSIValue(comp.properties.capacitance ?? 1e-4, comp.units?.capacitance, def.properties[0]?.unitOptions, 1e-4);
        lines.push(`${comp.refName} ${getNode(comp.id, def.terminals[0].id)} ${getNode(comp.id, def.terminals[1].id)} ${c}`);
        break;
      }
      case 'inductor': {
        const l = getSIValue(comp.properties.inductance ?? 1e-2, comp.units?.inductance, def.properties[0]?.unitOptions, 1e-2);
        lines.push(`${comp.refName} ${getNode(comp.id, 'p1')} ${getNode(comp.id, 'p2')} ${l}`);
        break;
      }
      case 'diode':
      case 'led':
      case 'schottky_diode':
      case 'zener_diode': {
        lines.push(`${comp.refName} ${getNode(comp.id, 'anode')} ${getNode(comp.id, 'cathode')} D_${comp.type.toUpperCase()}`);
        break;
      }
      case 'npn_transistor':
      case 'pnp_transistor': {
        lines.push(
          `${comp.refName} ${getNode(comp.id, 'collector')} ${getNode(comp.id, 'base')} ${getNode(comp.id, 'emitter')} ${comp.type === 'npn_transistor' ? 'Q2N2222' : 'Q2N2907'}`
        );
        break;
      }
      case 'n_mosfet':
      case 'p_mosfet': {
        lines.push(
          `${comp.refName} ${getNode(comp.id, 'drain')} ${getNode(comp.id, 'gate')} ${getNode(comp.id, 'source')} ${getNode(comp.id, 'source')} ${comp.type === 'n_mosfet' ? 'NMOS_STD' : 'PMOS_STD'}`
        );
        break;
      }
      default: {
        const pinNodes = def.terminals.map((t) => getNode(comp.id, t.id)).join(' ');
        lines.push(`X_${comp.refName} ${pinNodes} ${comp.type.toUpperCase()}`);
      }
    }
  }

  lines.push('');
  if (config.mode === 'dc') {
    lines.push('.op');
  } else if (config.mode === 'transient') {
    lines.push(`.tran ${config.transientStep} ${config.transientDuration}`);
  } else {
    lines.push(`.ac dec ${config.acPointsPerDecade} ${config.acStartFreq} ${config.acStopFreq}`);
  }
  lines.push('.end');
  return lines.join('\n');
}

export function importSpiceNetlist(text: string): {
  components: CircuitComponent[];
  wires: Wire[];
  warnings: string[];
} {
  const lines = text
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l && !l.startsWith('*') && !l.startsWith('.'));

  const components: CircuitComponent[] = [];
  const wires: Wire[] = [];
  const warnings: string[] = [];
  const nodeEndpoints: Record<string, Array<{ componentId: string; terminalId: string }>> = {};

  const recordNode = (nodeName: string, componentId: string, terminalId: string) => {
    const clean = nodeName.toUpperCase() === 'GND' ? '0' : nodeName;
    if (!nodeEndpoints[clean]) nodeEndpoints[clean] = [];
    nodeEndpoints[clean].push({ componentId, terminalId });
  };

  let col = 0;
  let row = 0;
  const nextPos = () => {
    const x = 180 + col * 160;
    const y = 160 + row * 140;
    col++;
    if (col >= 4) {
      col = 0;
      row++;
    }
    return { x, y };
  };

  for (const line of lines) {
    const tokens = line.split(/\s+/);
    if (tokens.length < 3) continue;
    const ref = tokens[0];
    const prefix = ref[0].toUpperCase();
    const pos = nextPos();

    if (prefix === 'R' && tokens.length >= 4) {
      const c = createComponentInstance('resistor', pos.x, pos.y, components);
      c.refName = ref;
      c.properties.resistance = parseSpiceNumber(tokens[3]);
      c.units = { resistance: 'Ω' };
      components.push(c);
      recordNode(tokens[1], c.id, 'p1');
      recordNode(tokens[2], c.id, 'p2');
    } else if (prefix === 'C' && tokens.length >= 4) {
      const c = createComponentInstance('capacitor', pos.x, pos.y, components);
      c.refName = ref;
      c.properties.capacitance = parseSpiceNumber(tokens[3]) * 1e6;
      c.units = { capacitance: 'µF' };
      components.push(c);
      recordNode(tokens[1], c.id, 'p1');
      recordNode(tokens[2], c.id, 'p2');
    } else if (prefix === 'L' && tokens.length >= 4) {
      const c = createComponentInstance('inductor', pos.x, pos.y, components);
      c.refName = ref;
      c.properties.inductance = parseSpiceNumber(tokens[3]) * 1e3;
      c.units = { inductance: 'mH' };
      components.push(c);
      recordNode(tokens[1], c.id, 'p1');
      recordNode(tokens[2], c.id, 'p2');
    } else if (prefix === 'V' && tokens.length >= 4) {
      const rest = tokens.slice(3).join(' ').toUpperCase();
      const sinMatch = rest.match(/SIN\(\s*([^ ]+)\s+([^ ]+)\s+([^ )]+)/);
      if (sinMatch) {
        const c = createComponentInstance('ac_voltage_source', pos.x, pos.y, components);
        c.refName = ref;
        c.properties.offset = parseSpiceNumber(sinMatch[1]);
        c.properties.amplitude = parseSpiceNumber(sinMatch[2]);
        c.properties.frequency = parseSpiceNumber(sinMatch[3]);
        components.push(c);
        recordNode(tokens[1], c.id, 'pos');
        recordNode(tokens[2], c.id, 'neg');
      } else {
        const valToken = tokens[3].toUpperCase() === 'DC' && tokens[4] ? tokens[4] : tokens[3];
        const c = createComponentInstance('dc_voltage_source', pos.x, pos.y, components);
        c.refName = ref;
        c.properties.voltage = parseSpiceNumber(valToken);
        components.push(c);
        recordNode(tokens[1], c.id, 'pos');
        recordNode(tokens[2], c.id, 'neg');
      }
    } else if (prefix === 'I' && tokens.length >= 4) {
      const valToken = tokens[3].toUpperCase() === 'DC' && tokens[4] ? tokens[4] : tokens[3];
      const c = createComponentInstance('current_source', pos.x, pos.y, components);
      c.refName = ref;
      c.properties.current = parseSpiceNumber(valToken) * 1e3;
      c.units = { current: 'mA' };
      components.push(c);
      recordNode(tokens[1], c.id, 'in');
      recordNode(tokens[2], c.id, 'out');
    } else if (prefix === 'D' && tokens.length >= 3) {
      const c = createComponentInstance('diode', pos.x, pos.y, components);
      c.refName = ref;
      components.push(c);
      recordNode(tokens[1], c.id, 'anode');
      recordNode(tokens[2], c.id, 'cathode');
    } else if (prefix === 'Q' && tokens.length >= 4) {
      const c = createComponentInstance('npn_transistor', pos.x, pos.y, components);
      c.refName = ref;
      components.push(c);
      recordNode(tokens[1], c.id, 'collector');
      recordNode(tokens[2], c.id, 'base');
      recordNode(tokens[3], c.id, 'emitter');
    } else {
      warnings.push(`Unsupported SPICE statement ignored: ${line}`);
    }
  }

  // Add ground symbol if node '0' exists
  if (nodeEndpoints['0'] && nodeEndpoints['0'].length > 0) {
    const gnd = createComponentInstance('ground', 180, 160 + (row + 1) * 140, components);
    components.push(gnd);
    nodeEndpoints['0'].push({ componentId: gnd.id, terminalId: 'gnd' });
  }

  // Connect all terminals sharing the same net sequentially
  for (const [, eps] of Object.entries(nodeEndpoints)) {
    for (let i = 1; i < eps.length; i++) {
      wires.push({
        id: `wire_imp_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
        from: eps[0],
        to: eps[i],
      });
    }
  }

  // Snap all to grid
  for (const c of components) {
    c.x = Math.round(c.x / GRID_SIZE) * GRID_SIZE;
    c.y = Math.round(c.y / GRID_SIZE) * GRID_SIZE;
  }

  return { components, wires, warnings };
}

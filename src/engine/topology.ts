import { COMPONENT_DEFINITIONS } from '../data/componentCatalog';
import {
  CircuitComponent,
  DiagnosticIssue,
  ElectricalNode,
  Wire,
  WireEndpoint,
} from '../types/circuit';
import { getAllTerminalsWorld } from '../utils/geometry';
import { getSIValue } from '../utils/units';

export function terminalKey(componentId: string, terminalId: string): string {
  return `${componentId}:${terminalId}`;
}

export interface TopologyGraph {
  nodes: ElectricalNode[];
  terminalToNode: Record<string, string>; // "compId:termId" -> "0" | "N1" ...
  wireToNode: Record<string, string>;
  hasGround: boolean;
  disconnectedTerminals: Array<{ component: CircuitComponent; terminalId: string; label: string }>;
}

export function buildTopology(
  components: CircuitComponent[],
  wires: Wire[]
): TopologyGraph {
  const parent: Record<string, string> = {};
  const allKeys: string[] = [];
  const keyToEndpoint: Record<string, WireEndpoint> = {};
  const coordBuckets: Record<string, string[]> = {};

  for (const comp of components) {
    const terms = getAllTerminalsWorld(comp);
    for (const t of terms) {
      const k = terminalKey(comp.id, t.id);
      parent[k] = k;
      allKeys.push(k);
      keyToEndpoint[k] = { componentId: comp.id, terminalId: t.id };

      const coordKey = `${Math.round(t.worldX)}_${Math.round(t.worldY)}`;
      if (!coordBuckets[coordKey]) coordBuckets[coordKey] = [];
      coordBuckets[coordKey].push(k);
    }
  }

  const find = (x: string): string => {
    if (parent[x] === undefined) return x;
    if (parent[x] !== x) parent[x] = find(parent[x]);
    return parent[x];
  };

  const union = (a: string, b: string) => {
    const ra = find(a);
    const rb = find(b);
    if (ra !== rb && parent[ra] !== undefined && parent[rb] !== undefined) {
      parent[rb] = ra;
    }
  };

  // Union terminals sharing exact coordinates (e.g. direct pin-to-pin contact or junction placement)
  for (const bucket of Object.values(coordBuckets)) {
    if (bucket.length > 1) {
      for (let i = 1; i < bucket.length; i++) {
        union(bucket[0], bucket[i]);
      }
    }
  }

  // Union terminals connected by wires
  for (const w of wires) {
    const k1 = terminalKey(w.from.componentId, w.from.terminalId);
    const k2 = terminalKey(w.to.componentId, w.to.terminalId);
    if (parent[k1] !== undefined && parent[k2] !== undefined) {
      union(k1, k2);
    }
  }

  // Group into connected components
  const groups: Record<string, string[]> = {};
  for (const k of allKeys) {
    const r = find(k);
    if (!groups[r]) groups[r] = [];
    groups[r].push(k);
  }

  // Identify ground roots
  const groundCompIds = new Set(
    components.filter((c) => c.type === 'ground').map((c) => c.id)
  );

  const groundRoots = new Set<string>();
  for (const [root, keys] of Object.entries(groups)) {
    for (const k of keys) {
      const ep = keyToEndpoint[k];
      if (groundCompIds.has(ep.componentId)) {
        groundRoots.add(root);
      }
    }
  }

  // Merge all ground groups into single reference node '0'
  const nodes: ElectricalNode[] = [];
  const terminalToNode: Record<string, string> = {};
  const groundTerminals: WireEndpoint[] = [];

  let nodeCounter = 1;
  // Deterministic ordering by root key
  const sortedRoots = Object.keys(groups).sort();

  for (const root of sortedRoots) {
    const keys = groups[root];
    if (groundRoots.has(root)) {
      for (const k of keys) {
        terminalToNode[k] = '0';
        groundTerminals.push(keyToEndpoint[k]);
      }
    } else {
      const nodeId = `N${nodeCounter++}`;
      const endpoints = keys.map((k) => keyToEndpoint[k]);
      for (const k of keys) {
        terminalToNode[k] = nodeId;
      }
      nodes.push({
        id: nodeId,
        isGround: false,
        terminals: endpoints,
      });
    }
  }

  if (groundTerminals.length > 0) {
    nodes.unshift({
      id: '0',
      isGround: true,
      terminals: groundTerminals,
    });
  }

  const wireToNode: Record<string, string> = {};
  for (const w of wires) {
    const k = terminalKey(w.from.componentId, w.from.terminalId);
    if (terminalToNode[k]) {
      wireToNode[w.id] = terminalToNode[k];
    }
  }

  // Detect disconnected terminals (node has only 1 terminal)
  const nodeCounts: Record<string, number> = {};
  for (const nId of Object.values(terminalToNode)) {
    nodeCounts[nId] = (nodeCounts[nId] || 0) + 1;
  }

  const disconnectedTerminals: TopologyGraph['disconnectedTerminals'] = [];
  for (const comp of components) {
    if (comp.type === 'ground' || comp.type === 'junction') continue;
    const def = COMPONENT_DEFINITIONS[comp.type];
    if (!def) continue;
    for (const t of def.terminals) {
      const k = terminalKey(comp.id, t.id);
      const nId = terminalToNode[k];
      if (nId !== '0' && (nodeCounts[nId] || 0) <= 1) {
        // Optional pins on 555/oscilloscope/etc. can be floating, still note for main 2-pin parts
        disconnectedTerminals.push({
          component: comp,
          terminalId: t.id,
          label: t.label,
        });
      }
    }
  }

  return {
    nodes,
    terminalToNode,
    wireToNode,
    hasGround: groundTerminals.length > 0,
    disconnectedTerminals,
  };
}

export function validateCircuit(
  components: CircuitComponent[],
  wires: Wire[],
  topology: TopologyGraph
): DiagnosticIssue[] {
  const issues: DiagnosticIssue[] = [];
  const activeComponents = components.filter((c) => c.type !== 'junction');

  if (activeComponents.length === 0) {
    issues.push({
      id: 'empty_circuit',
      severity: 'error',
      title: 'Empty Workspace',
      whatIsWrong: 'There are no components placed in the circuit.',
      whereItIs: 'Main Circuit Canvas',
      howToFix: 'Drag components from the left Component Library or load an example from Learning Mode.',
    });
    return issues;
  }

  // 1. Check Ground Reference
  if (!topology.hasGround) {
    issues.push({
      id: 'missing_ground',
      severity: 'error',
      title: 'Missing Ground (0 V Reference)',
      whatIsWrong: 'Circuit nodal analysis requires a Ground (GND) reference node to define 0 V.',
      whereItIs: 'Global Circuit Topology',
      howToFix: 'Place a Ground (GND) symbol and wire it to the negative terminal or reference rail.',
      quickFix: 'add_ground',
    });
  }

  // 2. Check invalid component parameter values
  for (const comp of activeComponents) {
    const def = COMPONENT_DEFINITIONS[comp.type];
    if (!def) continue;
    for (const prop of def.properties) {
      if (prop.type === 'number' || prop.type === 'slider') {
        const raw = comp.properties[prop.key] ?? prop.defaultValue;
        const num = typeof raw === 'number' ? raw : Number(raw);
        if (!Number.isFinite(num)) {
          issues.push({
            id: `invalid_num_${comp.id}_${prop.key}`,
            severity: 'error',
            title: `Invalid Parameter on ${comp.refName}`,
            whatIsWrong: `${prop.label} on ${comp.refName} is not a valid finite number.`,
            whereItIs: `${comp.refName} (${def.name})`,
            howToFix: `Select ${comp.refName} and enter a valid numerical ${prop.label.toLowerCase()}.`,
            componentIds: [comp.id],
          });
        } else if (
          (prop.key === 'resistance' || prop.key === 'capacitance' || prop.key === 'inductance' || prop.key === 'frequency') &&
          num <= 0
        ) {
          issues.push({
            id: `nonpos_${comp.id}_${prop.key}`,
            severity: 'error',
            title: `Non-Positive ${prop.label} on ${comp.refName}`,
            whatIsWrong: `${prop.label} must be strictly greater than zero (current value: ${num}).`,
            whereItIs: `${comp.refName} (${def.name})`,
            howToFix: `Set ${prop.label} on ${comp.refName} to a positive value.`,
            componentIds: [comp.id],
          });
        }
      }
    }
  }

  // 3. Check short-circuited ideal voltage sources or same-node 2-terminal components
  for (const comp of activeComponents) {
    const def = COMPONENT_DEFINITIONS[comp.type];
    if (!def) continue;

    if (
      comp.type === 'dc_battery' ||
      comp.type === 'dc_voltage_source' ||
      comp.type === 'ac_voltage_source' ||
      comp.type === 'adjustable_psu' ||
      comp.type === 'function_generator'
    ) {
      const nPos = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)];
      const nNeg = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)];
      const rInt = getSIValue(
        comp.properties.internalResistance ?? 0,
        comp.units?.internalResistance,
        def.properties.find((p) => p.key === 'internalResistance')?.unitOptions,
        0
      );
      if (nPos && nNeg && nPos === nNeg) {
        issues.push({
          id: `short_source_${comp.id}`,
          severity: rInt <= 1e-4 ? 'error' : 'warning',
          title: `Short Circuit Across ${comp.refName}`,
          whatIsWrong: `Both terminals of ${comp.refName} are directly connected to the same electrical node (${nPos}).`,
          whereItIs: `Node ${nPos} across ${comp.refName}`,
          howToFix: `Remove the direct shorting wire and place a resistive load (such as a resistor) between the terminals of ${comp.refName}.`,
          componentIds: [comp.id],
          nodeIds: [nPos],
        });
      }
    }
  }

  // 4. Detect low-resistance / zero-ohm short circuits through closed switches/ammeters/wires across an ideal voltage source
  // Build conductive graph of zero-ohm edges (ammeter, closed switch, fuse, ideal wire) excluding voltage sources
  const zeroAdj: Record<string, Array<{ to: string; via: string }>> = {};
  const addZeroEdge = (a: string, b: string, via: string) => {
    if (!a || !b) return;
    if (!zeroAdj[a]) zeroAdj[a] = [];
    if (!zeroAdj[b]) zeroAdj[b] = [];
    zeroAdj[a].push({ to: b, via });
    zeroAdj[b].push({ to: a, via });
  };

  for (const comp of activeComponents) {
    if (
      comp.type === 'ammeter' ||
      (comp.type === 'digital_multimeter' && comp.properties.measureMode === 'current') ||
      (comp.type === 'spst_switch' && Boolean(comp.properties.closed)) ||
      (comp.type === 'toggle_switch' && Boolean(comp.properties.closed)) ||
      (comp.type === 'push_button' && Boolean(comp.properties.closed)) ||
      (comp.type === 'fuse' && !Boolean(comp.properties.blown))
    ) {
      const def = COMPONENT_DEFINITIONS[comp.type];
      const n1 = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)];
      const n2 = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)];
      addZeroEdge(n1, n2, comp.refName);
    }
    if (comp.type === 'spdt_switch') {
      const nCom = topology.terminalToNode[terminalKey(comp.id, 'com')];
      const target = comp.properties.position === 'B' ? 'nc' : 'no';
      const nT = topology.terminalToNode[terminalKey(comp.id, target)];
      addZeroEdge(nCom, nT, comp.refName);
    }
  }

  for (const comp of activeComponents) {
    if (
      comp.type === 'dc_voltage_source' ||
      comp.type === 'dc_battery' ||
      comp.type === 'ac_voltage_source' ||
      comp.type === 'adjustable_psu' ||
      comp.type === 'function_generator'
    ) {
      const def = COMPONENT_DEFINITIONS[comp.type];
      const rInt = getSIValue(
        comp.properties.internalResistance ?? 0,
        comp.units?.internalResistance,
        def.properties.find((p) => p.key === 'internalResistance')?.unitOptions,
        0
      );
      if (rInt > 0.01) continue; // Internal resistance limits current
      const nPos = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)];
      const nNeg = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)];
      if (nPos && nNeg && nPos !== nNeg) {
        // BFS on zeroAdj
        const visited = new Set<string>([nPos]);
        const queue: Array<{ node: string; path: string[] }> = [{ node: nPos, path: [] }];
        while (queue.length > 0) {
          const cur = queue.shift()!;
          if (cur.node === nNeg) {
            issues.push({
              id: `zero_loop_${comp.id}`,
              severity: 'error',
              title: `Zero-Impedance Short Circuit on ${comp.refName}`,
              whatIsWrong: `There is a zero-resistance path directly connecting '+' and '-' of ideal source ${comp.refName} via ${cur.path.join(', ') || 'wires'}.`,
              whereItIs: `Loop across ${comp.refName} (${nPos} → ${nNeg})`,
              howToFix: `Add a load resistor in series or set a non-zero internal resistance on ${comp.refName}.`,
              componentIds: [comp.id],
              nodeIds: [nPos, nNeg],
            });
            break;
          }
          for (const edge of zeroAdj[cur.node] || []) {
            if (!visited.has(edge.to)) {
              visited.add(edge.to);
              queue.push({ node: edge.to, path: [...cur.path, edge.via] });
            }
          }
        }
      }
    }
  }

  // 5. Check open circuits / disconnected terminals
  const disconnectedByComp: Record<string, string[]> = {};
  for (const item of topology.disconnectedTerminals) {
    // Allow optional unused oscilloscope CH2 or relay contacts without hard error
    if (item.component.type === 'oscilloscope' && item.terminalId === 'ch2') continue;
    if (item.component.type === 'relay' && (item.terminalId === 'nc' || item.terminalId === 'no')) continue;
    if (item.component.type === 'spdt_switch' && (item.terminalId === 'no' || item.terminalId === 'nc')) continue;
    if (!disconnectedByComp[item.component.id]) disconnectedByComp[item.component.id] = [];
    disconnectedByComp[item.component.id].push(item.label);
  }

  for (const [compId, pinLabels] of Object.entries(disconnectedByComp)) {
    const comp = activeComponents.find((c) => c.id === compId);
    if (!comp) continue;
    issues.push({
      id: `floating_${comp.id}`,
      severity: 'warning',
      title: `Unconnected Terminal${pinLabels.length > 1 ? 's' : ''} on ${comp.refName}`,
      whatIsWrong: `Terminal ${pinLabels.join(', ')} of ${comp.refName} is floating (not connected to any closed branch).`,
      whereItIs: `${comp.refName} (${COMPONENT_DEFINITIONS[comp.type].name})`,
      howToFix: `Use the Wire tool to connect ${comp.refName}'s floating terminal(s) to the rest of the circuit.`,
      componentIds: [comp.id],
    });
  }

  // 6. Check if any power source exists
  const hasSource = activeComponents.some((c) =>
    [
      'dc_battery',
      'dc_voltage_source',
      'ac_voltage_source',
      'current_source',
      'adjustable_psu',
      'function_generator',
      'ohmmeter',
    ].includes(c.type)
  );
  if (!hasSource && activeComponents.length > 0) {
    issues.push({
      id: 'no_power_source',
      severity: 'warning',
      title: 'No Power Source Detected',
      whatIsWrong: 'The circuit contains no voltage source, battery, current source, or signal generator.',
      whereItIs: 'Global Circuit',
      howToFix: 'Add a DC Battery, Voltage Source, or Function Generator to energize the circuit.',
    });
  }

  // 7. Check for open circuit loop on sources (if source + is not connected to source - through any passive/active path)
  const fullAdj: Record<string, string[]> = {};
  const addFullEdge = (a: string, b: string) => {
    if (!a || !b || a === b) return;
    if (!fullAdj[a]) fullAdj[a] = [];
    if (!fullAdj[b]) fullAdj[b] = [];
    fullAdj[a].push(b);
    fullAdj[b].push(a);
  };

  for (const comp of activeComponents) {
    if (
      comp.type === 'dc_battery' ||
      comp.type === 'dc_voltage_source' ||
      comp.type === 'ac_voltage_source' ||
      comp.type === 'adjustable_psu' ||
      comp.type === 'function_generator' ||
      comp.type === 'ground'
    ) {
      continue;
    }
    // Skip open switches / blown fuses
    if (
      ((comp.type === 'spst_switch' || comp.type === 'toggle_switch' || comp.type === 'push_button') &&
        !Boolean(comp.properties.closed)) ||
      (comp.type === 'fuse' && Boolean(comp.properties.blown))
    ) {
      continue;
    }
    const def = COMPONENT_DEFINITIONS[comp.type];
    const terms = def.terminals.map((t) => topology.terminalToNode[terminalKey(comp.id, t.id)]).filter(Boolean);
    for (let i = 0; i < terms.length; i++) {
      for (let j = i + 1; j < terms.length; j++) {
        addFullEdge(terms[i], terms[j]);
      }
    }
  }

  for (const comp of activeComponents) {
    if (
      comp.type === 'dc_battery' ||
      comp.type === 'dc_voltage_source' ||
      comp.type === 'ac_voltage_source' ||
      comp.type === 'adjustable_psu' ||
      comp.type === 'function_generator'
    ) {
      const def = COMPONENT_DEFINITIONS[comp.type];
      const nPos = topology.terminalToNode[terminalKey(comp.id, def.terminals[0].id)];
      const nNeg = topology.terminalToNode[terminalKey(comp.id, def.terminals[1].id)];
      if (nPos && nNeg && nPos !== nNeg) {
        const visited = new Set<string>([nPos]);
        const q = [nPos];
        let reachesNeg = false;
        while (q.length > 0) {
          const cur = q.shift()!;
          if (cur === nNeg) {
            reachesNeg = true;
            break;
          }
          for (const nxt of fullAdj[cur] || []) {
            if (!visited.has(nxt)) {
              visited.add(nxt);
              q.push(nxt);
            }
          }
        }
        if (!reachesNeg) {
          issues.push({
            id: `open_loop_${comp.id}`,
            severity: 'warning',
            title: `Open Circuit Loop on ${comp.refName}`,
            whatIsWrong: `No complete conductive return path exists from '+' to '-' of ${comp.refName} (an open switch, blown fuse, or broken wire prevents current flow).`,
            whereItIs: `Source ${comp.refName}`,
            howToFix: `Ensure switches are closed and both terminals of ${comp.refName} connect through a complete loop.`,
            componentIds: [comp.id],
          });
        }
      }
    }
  }

  return issues;
}

import { COMPONENT_DEFINITIONS } from '../data/componentCatalog';
import { CircuitComponent, ComponentType, Point, TerminalDef } from '../types/circuit';

export const GRID_SIZE = 20;

export function transformPoint(
  dx: number,
  dy: number,
  rotation: number,
  flipX?: boolean,
  flipY?: boolean
): Point {
  const sx = flipX ? -dx : dx;
  const sy = flipY ? -dy : dy;
  const rad = ((rotation % 360) * Math.PI) / 180;
  const cos = Math.round(Math.cos(rad));
  const sin = Math.round(Math.sin(rad));
  return {
    x: sx * cos - sy * sin,
    y: sx * sin + sy * cos,
  };
}

export function getTerminalWorldPosition(
  comp: CircuitComponent,
  terminalId: string
): Point {
  const def = COMPONENT_DEFINITIONS[comp.type];
  if (!def) return { x: comp.x, y: comp.y };
  const term = def.terminals.find((t) => t.id === terminalId);
  if (!term) return { x: comp.x, y: comp.y };
  const offset = transformPoint(term.dx, term.dy, comp.rotation, comp.flipX, comp.flipY);
  return {
    x: comp.x + offset.x,
    y: comp.y + offset.y,
  };
}

export function getAllTerminalsWorld(
  comp: CircuitComponent
): Array<TerminalDef & { worldX: number; worldY: number }> {
  const def = COMPONENT_DEFINITIONS[comp.type];
  if (!def) return [];
  return def.terminals.map((t) => {
    const offset = transformPoint(t.dx, t.dy, comp.rotation, comp.flipX, comp.flipY);
    return {
      ...t,
      worldX: comp.x + offset.x,
      worldY: comp.y + offset.y,
    };
  });
}

export function getDefaultProperties(type: ComponentType): {
  properties: Record<string, number | string | boolean>;
  units: Record<string, string>;
} {
  const def = COMPONENT_DEFINITIONS[type];
  const properties: Record<string, number | string | boolean> = {};
  const units: Record<string, string> = {};
  if (def) {
    for (const prop of def.properties) {
      properties[prop.key] = prop.defaultValue;
      if (prop.defaultUnit) {
        units[prop.key] = prop.defaultUnit;
      }
    }
  }
  return { properties, units };
}

export function getNextRefName(
  type: ComponentType,
  existing: CircuitComponent[]
): string {
  const def = COMPONENT_DEFINITIONS[type];
  const prefix = def ? def.refPrefix : 'X';
  const usedNumbers = new Set<number>();
  const regex = new RegExp(`^${prefix}(\\d+)$`);
  for (const c of existing) {
    const m = c.refName.match(regex);
    if (m) {
      usedNumbers.add(parseInt(m[1], 10));
    }
  }
  let idx = 1;
  while (usedNumbers.has(idx)) {
    idx++;
  }
  return `${prefix}${idx}`;
}

export function createComponentInstance(
  type: ComponentType,
  x: number,
  y: number,
  existing: CircuitComponent[],
  idOverride?: string
): CircuitComponent {
  const { properties, units } = getDefaultProperties(type);
  return {
    id: idOverride || `comp_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    type,
    refName: getNextRefName(type, existing),
    x,
    y,
    rotation: 0,
    flipX: false,
    flipY: false,
    properties,
    units,
  };
}

export function buildOrthogonalWirePath(p1: Point, p2: Point, waypoints?: Point[]): Point[] {
  if (waypoints && waypoints.length > 0) {
    return [p1, ...waypoints, p2];
  }
  if (Math.abs(p1.x - p2.x) < 1 || Math.abs(p1.y - p2.y) < 1) {
    return [p1, p2];
  }
  // Clean Manhattan L-bend or Z-bend depending on alignment
  const midX = Math.round(((p1.x + p2.x) / 2) / GRID_SIZE) * GRID_SIZE;
  return [
    p1,
    { x: midX, y: p1.y },
    { x: midX, y: p2.y },
    p2,
  ];
}

export function pointToSegmentDistance(p: Point, a: Point, b: Point): { dist: number; closest: Point } {
  const dx = b.x - a.x;
  const dy = b.y - a.y;
  const lenSq = dx * dx + dy * dy;
  if (lenSq === 0) return { dist: Math.hypot(p.x - a.x, p.y - a.y), closest: a };
  let t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq;
  t = Math.max(0, Math.min(1, t));
  const closest = { x: a.x + t * dx, y: a.y + t * dy };
  return { dist: Math.hypot(p.x - closest.x, p.y - closest.y), closest };
}

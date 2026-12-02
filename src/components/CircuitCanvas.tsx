import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { COMPONENT_DEFINITIONS } from '../data/componentCatalog';
import { terminalKey, TopologyGraph } from '../engine/topology';
import {
  CircuitComponent,
  ComponentType,
  EditorTool,
  OverlayVisibility,
  Point,
  SimulationResult,
  TextLabel,
  Wire,
  WireEndpoint,
} from '../types/circuit';
import {
  buildOrthogonalWirePath,
  getAllTerminalsWorld,
  getTerminalWorldPosition,
  GRID_SIZE,
  pointToSegmentDistance,
} from '../utils/geometry';
import { formatCurrent, formatPower, formatVoltage, snapToGrid } from '../utils/units';
import { ComponentSymbol } from './ComponentSymbol';

interface Props {
  svgRef: React.RefObject<SVGSVGElement | null>;
  components: CircuitComponent[];
  wires: Wire[];
  labels: TextLabel[];
  topology: TopologyGraph;
  activeTool: EditorTool;
  pendingPlaceType: ComponentType | null;
  selectedIds: string[];
  highlightedId: string | null;
  highlightedNodeId: string | null;
  gridSnap: boolean;
  showGrid: boolean;
  isDark: boolean;
  isRunning: boolean;
  simSpeed: number;
  simResult: SimulationResult | null;
  overlays: OverlayVisibility;
  zoom: number;
  pan: Point;
  onZoomChange: (z: number) => void;
  onPanChange: (p: Point) => void;
  onSelectIds: (ids: string[]) => void;
  onMoveComponents: (updates: Array<{ id: string; x: number; y: number }>, recordHistory: boolean) => void;
  onPlaceComponent: (type: ComponentType, x: number, y: number) => void;
  onAddWire: (from: WireEndpoint, to: WireEndpoint, waypoints?: Point[], splitWireId?: string, splitPoint?: Point) => void;
  onDeleteItems: (compIds: string[], wireIds: string[], labelIds: string[]) => void;
  onRotateComponent: (id: string) => void;
  onToggleInteractive: (id: string) => void;
  onAddLabel: (x: number, y: number, text: string) => void;
  onUpdateLabel: (id: string, text: string) => void;
  onSwitchToSelect: () => void;
}

export const CircuitCanvas: React.FC<Props> = ({
  svgRef,
  components,
  wires,
  labels,
  topology,
  activeTool,
  pendingPlaceType,
  selectedIds,
  highlightedId,
  highlightedNodeId,
  gridSnap,
  showGrid,
  isDark,
  isRunning,
  simSpeed,
  simResult,
  overlays,
  zoom,
  pan,
  onZoomChange,
  onPanChange,
  onSelectIds,
  onMoveComponents,
  onPlaceComponent,
  onAddWire,
  onDeleteItems,
  onRotateComponent,
  onToggleInteractive,
  onAddLabel,
  onUpdateLabel,
  onSwitchToSelect,
}) => {
  const containerRef = useRef<HTMLDivElement>(null);
  const [mouseWorld, setMouseWorld] = useState<Point>({ x: 0, y: 0 });
  const [hoveredTerminal, setHoveredTerminal] = useState<{
    componentId: string;
    terminalId: string;
    x: number;
    y: number;
    label: string;
  } | null>(null);
  const [hoveredWireHit, setHoveredWireHit] = useState<{
    wireId: string;
    point: Point;
  } | null>(null);

  // Wire drawing state
  const [wireStart, setWireStart] = useState<{
    endpoint: WireEndpoint;
    point: Point;
    waypoints: Point[];
  } | null>(null);

  // Dragging components state
  const [dragState, setDragState] = useState<{
    startWorld: Point;
    initialPositions: Record<string, Point>;
    moved: boolean;
  } | null>(null);

  // Panning state
  const [panState, setPanState] = useState<{
    startClient: Point;
    initialPan: Point;
  } | null>(null);
  const [spacePressed, setSpacePressed] = useState(false);

  // Marquee selection
  const [marquee, setMarquee] = useState<{ start: Point; current: Point } | null>(null);

  // Measurement probe state
  const [probeNodeA, setProbeNodeA] = useState<string | null>(null);
  const [probeNodeB, setProbeNodeB] = useState<string | null>(null);

  // Text label prompt inline editor
  const [pendingTextPos, setPendingTextPos] = useState<Point | null>(null);
  const [pendingTextValue, setPendingTextValue] = useState('');

  // Animation phase for current flow
  const [animOffset, setAnimOffset] = useState(0);
  useEffect(() => {
    if (!isRunning || !overlays.currentAnimation || !simResult?.converged) return;
    let rafId = 0;
    let last = performance.now();
    const tick = (now: number) => {
      const dt = (now - last) / 1000;
      last = now;
      setAnimOffset((prev) => (prev + dt * 40 * simSpeed) % 1000);
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [isRunning, overlays.currentAnimation, simResult?.converged, simSpeed]);

  // Spacebar pan listener
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.code === 'Space' && document.activeElement?.tagName !== 'INPUT' && document.activeElement?.tagName !== 'TEXTAREA') {
        setSpacePressed(true);
      }
      if (e.key === 'Escape') {
        setWireStart(null);
        setPendingTextPos(null);
        setProbeNodeA(null);
        setProbeNodeB(null);
      }
    };
    const onKeyUp = (e: KeyboardEvent) => {
      if (e.code === 'Space') setSpacePressed(false);
    };
    window.addEventListener('keydown', onKeyDown);
    window.addEventListener('keyup', onKeyUp);
    return () => {
      window.removeEventListener('keydown', onKeyDown);
      window.removeEventListener('keyup', onKeyUp);
    };
  }, []);

  const clientToWorld = useCallback(
    (clientX: number, clientY: number): Point => {
      const el = containerRef.current;
      if (!el) return { x: 0, y: 0 };
      const rect = el.getBoundingClientRect();
      return {
        x: (clientX - rect.left - pan.x) / zoom,
        y: (clientY - rect.top - pan.y) / zoom,
      };
    },
    [pan, zoom]
  );

  // Precompute all terminals world positions for snapping
  const allTerminals = useMemo(() => {
    const list: Array<{
      componentId: string;
      terminalId: string;
      label: string;
      x: number;
      y: number;
    }> = [];
    for (const c of components) {
      for (const t of getAllTerminalsWorld(c)) {
        list.push({
          componentId: c.id,
          terminalId: t.id,
          label: `${c.refName}.${t.label}`,
          x: t.worldX,
          y: t.worldY,
        });
      }
    }
    return list;
  }, [components]);

  // Precompute wire paths
  const wirePaths = useMemo(() => {
    const compMap = new Map(components.map((c) => [c.id, c]));
    return wires
      .map((w) => {
        const c1 = compMap.get(w.from.componentId);
        const c2 = compMap.get(w.to.componentId);
        if (!c1 || !c2) return null;
        const p1 = getTerminalWorldPosition(c1, w.from.terminalId);
        const p2 = getTerminalWorldPosition(c2, w.to.terminalId);
        const pts = buildOrthogonalWirePath(p1, p2, w.waypoints);
        return { wire: w, points: pts, p1, p2 };
      })
      .filter(Boolean) as Array<{ wire: Wire; points: Point[]; p1: Point; p2: Point }>;
  }, [components, wires]);

  const findNearestTerminal = useCallback(
    (worldPt: Point, maxDist = 14) => {
      let best: (typeof allTerminals)[number] | null = null;
      let bestD = maxDist;
      for (const t of allTerminals) {
        const d = Math.hypot(worldPt.x - t.x, worldPt.y - t.y);
        if (d < bestD) {
          bestD = d;
          best = t;
        }
      }
      return best;
    },
    [allTerminals]
  );

  const findNearestWire = useCallback(
    (worldPt: Point, maxDist = 10) => {
      let best: { wireId: string; point: Point } | null = null;
      let bestD = maxDist;
      for (const wp of wirePaths) {
        for (let i = 0; i < wp.points.length - 1; i++) {
          const { dist, closest } = pointToSegmentDistance(worldPt, wp.points[i], wp.points[i + 1]);
          if (dist < bestD) {
            bestD = dist;
            best = {
              wireId: wp.wire.id,
              point: {
                x: snapToGrid(closest.x, GRID_SIZE),
                y: snapToGrid(closest.y, GRID_SIZE),
              },
            };
          }
        }
      }
      return best;
    },
    [wirePaths]
  );

  const handlePointerMove = (e: React.PointerEvent) => {
    const world = clientToWorld(e.clientX, e.clientY);
    const snapped = gridSnap ? { x: snapToGrid(world.x, GRID_SIZE), y: snapToGrid(world.y, GRID_SIZE) } : world;
    setMouseWorld(snapped);

    if (panState) {
      onPanChange({
        x: panState.initialPan.x + (e.clientX - panState.startClient.x),
        y: panState.initialPan.y + (e.clientY - panState.startClient.y),
      });
      return;
    }

    if (dragState) {
      const dx = world.x - dragState.startWorld.x;
      const dy = world.y - dragState.startWorld.y;
      const updates: Array<{ id: string; x: number; y: number }> = [];
      for (const [id, initPos] of Object.entries(dragState.initialPositions)) {
        const nx = gridSnap ? snapToGrid(initPos.x + dx, GRID_SIZE) : initPos.x + dx;
        const ny = gridSnap ? snapToGrid(initPos.y + dy, GRID_SIZE) : initPos.y + dy;
        updates.push({ id, x: nx, y: ny });
      }
      if (!dragState.moved && (Math.abs(dx) > 2 || Math.abs(dy) > 2)) {
        setDragState({ ...dragState, moved: true });
      }
      onMoveComponents(updates, false);
      return;
    }

    if (marquee) {
      setMarquee({ ...marquee, current: world });
      return;
    }

    // Hover feedback for terminals and wires
    const nearT = findNearestTerminal(world, 14 / Math.max(0.6, zoom));
    setHoveredTerminal(nearT);
    if (!nearT && activeTool === 'wire') {
      const nearW = findNearestWire(world, 10 / Math.max(0.6, zoom));
      setHoveredWireHit(nearW);
    } else {
      setHoveredWireHit(null);
    }
  };

  const handlePointerDown = (e: React.PointerEvent) => {
    if (e.button === 1 || activeTool === 'pan' || spacePressed) {
      e.preventDefault();
      setPanState({ startClient: { x: e.clientX, y: e.clientY }, initialPan: pan });
      return;
    }

    const world = clientToWorld(e.clientX, e.clientY);
    const snapped = gridSnap ? { x: snapToGrid(world.x, GRID_SIZE), y: snapToGrid(world.y, GRID_SIZE) } : world;

    // Quick placement tools
    if (
      activeTool === 'resistor' ||
      activeTool === 'battery' ||
      activeTool === 'ground' ||
      (activeTool === 'component' && pendingPlaceType)
    ) {
      const typeToPlace: ComponentType =
        activeTool === 'resistor'
          ? 'resistor'
          : activeTool === 'battery'
            ? 'dc_battery'
            : activeTool === 'ground'
              ? 'ground'
              : pendingPlaceType!;
      onPlaceComponent(typeToPlace, snapped.x, snapped.y);
      return;
    }

    if (activeTool === 'text') {
      setPendingTextPos(snapped);
      setPendingTextValue('');
      return;
    }

    // Measure tool
    if (activeTool === 'measure') {
      const nearT = findNearestTerminal(world, 16);
      if (nearT) {
        const nId = topology.terminalToNode[terminalKey(nearT.componentId, nearT.terminalId)];
        if (nId) {
          if (!probeNodeA || (probeNodeA && probeNodeB)) {
            setProbeNodeA(nId);
            setProbeNodeB(null);
          } else {
            setProbeNodeB(nId);
          }
        }
      }
      return;
    }

    // Wire tool or clicking directly on a terminal in select mode
    const nearT = findNearestTerminal(world, 14);
    if (activeTool === 'wire' || (activeTool === 'select' && nearT && !e.shiftKey && !wireStart)) {
      if (activeTool === 'wire' || nearT) {
        if (nearT) {
          if (!wireStart) {
            setWireStart({
              endpoint: { componentId: nearT.componentId, terminalId: nearT.terminalId },
              point: { x: nearT.x, y: nearT.y },
              waypoints: [],
            });
          } else {
            if (
              wireStart.endpoint.componentId !== nearT.componentId ||
              wireStart.endpoint.terminalId !== nearT.terminalId
            ) {
              onAddWire(
                wireStart.endpoint,
                { componentId: nearT.componentId, terminalId: nearT.terminalId },
                wireStart.waypoints
              );
            }
            setWireStart(null);
          }
          return;
        }
        // Clicked on an existing wire while drawing a wire -> split wire & insert junction
        const nearW = findNearestWire(world, 10);
        if (nearW && wireStart) {
          onAddWire(
            wireStart.endpoint,
            wireStart.endpoint,
            wireStart.waypoints,
            nearW.wireId,
            nearW.point
          );
          setWireStart(null);
          return;
        }
        // Add intermediate waypoint while drawing wire
        if (wireStart) {
          setWireStart({
            ...wireStart,
            waypoints: [...wireStart.waypoints, snapped],
          });
          return;
        }
      }
    }

    if (activeTool === 'delete') {
      const nearW = findNearestWire(world, 10);
      if (nearW) {
        onDeleteItems([], [nearW.wireId], []);
        return;
      }
    }

    // Check if clicked on an existing wire in select mode
    const nearW = findNearestWire(world, 8);
    if (nearW && activeTool === 'select') {
      onSelectIds([nearW.wireId]);
      return;
    }

    // Otherwise start marquee selection on empty canvas
    if (activeTool === 'select') {
      if (!e.shiftKey) onSelectIds([]);
      setMarquee({ start: world, current: world });
    }
  };

  const handlePointerUp = () => {
    if (panState) {
      setPanState(null);
    }
    if (dragState) {
      if (dragState.moved) {
        // Commit final move to undo history
        const updates = Object.keys(dragState.initialPositions).map((id) => {
          const c = components.find((comp) => comp.id === id);
          return { id, x: c?.x ?? 0, y: c?.y ?? 0 };
        });
        onMoveComponents(updates, true);
      }
      setDragState(null);
    }
    if (marquee) {
      const minX = Math.min(marquee.start.x, marquee.current.x);
      const maxX = Math.max(marquee.start.x, marquee.current.x);
      const minY = Math.min(marquee.start.y, marquee.current.y);
      const maxY = Math.max(marquee.start.y, marquee.current.y);
      if (maxX - minX > 6 || maxY - minY > 6) {
        const hitIds = components
          .filter((c) => c.x >= minX && c.x <= maxX && c.y >= minY && c.y <= maxY)
          .map((c) => c.id);
        onSelectIds(hitIds);
      }
      setMarquee(null);
    }
  };

  const handleComponentPointerDown = (e: React.PointerEvent, comp: CircuitComponent) => {
    e.stopPropagation();
    const world = clientToWorld(e.clientX, e.clientY);

    // If user clicks near a terminal while wiring, handle terminal snap instead of component drag
    const nearT = findNearestTerminal(world, 12);
    if (activeTool === 'wire' || (wireStart && nearT)) {
      handlePointerDown(e);
      return;
    }

    if (activeTool === 'delete') {
      onDeleteItems([comp.id], [], []);
      return;
    }

    if (activeTool === 'rotate') {
      onRotateComponent(comp.id);
      return;
    }

    if (activeTool === 'measure') {
      onSelectIds([comp.id]);
      return;
    }

    if (activeTool !== 'select') {
      onSwitchToSelect();
    }

    let nextSelected = selectedIds;
    if (e.shiftKey) {
      nextSelected = selectedIds.includes(comp.id)
        ? selectedIds.filter((id) => id !== comp.id)
        : [...selectedIds, comp.id];
      onSelectIds(nextSelected);
    } else if (!selectedIds.includes(comp.id)) {
      nextSelected = [comp.id];
      onSelectIds(nextSelected);
    }

    const initialPositions: Record<string, Point> = {};
    for (const id of nextSelected) {
      const c = components.find((item) => item.id === id);
      if (c) initialPositions[id] = { x: c.x, y: c.y };
    }
    setDragState({
      startWorld: world,
      initialPositions,
      moved: false,
    });
  };

  const handleWheel = (e: React.WheelEvent) => {
    e.preventDefault();
    const factor = e.deltaY < 0 ? 1.1 : 0.9;
    const nextZoom = Math.max(0.3, Math.min(2.8, zoom * factor));
    const el = containerRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    const cx = e.clientX - rect.left;
    const cy = e.clientY - rect.top;
    const wx = (cx - pan.x) / zoom;
    const wy = (cy - pan.y) / zoom;
    onZoomChange(nextZoom);
    onPanChange({
      x: cx - wx * nextZoom,
      y: cy - wy * nextZoom,
    });
  };

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    const type = e.dataTransfer.getData('application/electrolab-component') as ComponentType;
    if (!type || !COMPONENT_DEFINITIONS[type]) return;
    const world = clientToWorld(e.clientX, e.clientY);
    const x = gridSnap ? snapToGrid(world.x, GRID_SIZE) : world.x;
    const y = gridSnap ? snapToGrid(world.y, GRID_SIZE) : world.y;
    onPlaceComponent(type, x, y);
  };

  // Helper to get voltage color on wire
  const getWireColor = (wireId: string): string => {
    if (!simResult?.converged || !overlays.polarityMarkers) {
      return isDark ? '#94a3b8' : '#334155';
    }
    const nId = topology.wireToNode[wireId];
    if (!nId) return isDark ? '#94a3b8' : '#334155';
    const v = simResult.nodeResults[nId]?.voltage ?? 0;
    if (nId === '0' || Math.abs(v) < 0.05) return isDark ? '#64748b' : '#475569';
    if (v > 0.05) return '#10b981'; // positive rail emerald
    return '#f43f5e'; // negative rail rose
  };

  // Compute measurement probe diff
  const probeReadout = useMemo(() => {
    if (!probeNodeA) return null;
    const vA = simResult?.nodeResults[probeNodeA]?.voltage ?? 0;
    const vB = probeNodeB ? simResult?.nodeResults[probeNodeB]?.voltage ?? 0 : 0;
    return {
      nodeA: probeNodeA,
      nodeB: probeNodeB,
      vA,
      vB,
      diff: vA - vB,
    };
  }, [probeNodeA, probeNodeB, simResult]);

  const cursorClass =
    panState || activeTool === 'pan' || spacePressed
      ? 'cursor-grab active:cursor-grabbing'
      : activeTool === 'wire' || activeTool === 'measure'
        ? 'cursor-crosshair'
        : activeTool === 'delete'
          ? 'cursor-not-allowed'
          : 'cursor-default';

  return (
    <div
      ref={containerRef}
      className={`relative flex-1 overflow-hidden select-none ${
        isDark ? 'bg-[#07090E]' : 'bg-[#F8FAFC]'
      } ${cursorClass}`}
      onDragOver={(e) => e.preventDefault()}
      onDrop={handleDrop}
      onWheel={handleWheel}
    >
      <svg
        ref={svgRef}
        className="w-full h-full block"
        onPointerMove={handlePointerMove}
        onPointerDown={handlePointerDown}
        onPointerUp={handlePointerUp}
      >
        <defs>
          <pattern
            id="electrolab-grid-minor"
            width={GRID_SIZE * zoom}
            height={GRID_SIZE * zoom}
            patternUnits="userSpaceOnUse"
            x={pan.x % (GRID_SIZE * zoom)}
            y={pan.y % (GRID_SIZE * zoom)}
          >
            <path
              d={`M ${GRID_SIZE * zoom} 0 L 0 0 0 ${GRID_SIZE * zoom}`}
              fill="none"
              stroke={isDark ? 'rgba(148,163,184,0.07)' : 'rgba(15,23,42,0.06)'}
              strokeWidth="1"
            />
          </pattern>
          <pattern
            id="electrolab-grid-major"
            width={GRID_SIZE * 5 * zoom}
            height={GRID_SIZE * 5 * zoom}
            patternUnits="userSpaceOnUse"
            x={pan.x % (GRID_SIZE * 5 * zoom)}
            y={pan.y % (GRID_SIZE * 5 * zoom)}
          >
            <rect width={GRID_SIZE * 5 * zoom} height={GRID_SIZE * 5 * zoom} fill="url(#electrolab-grid-minor)" />
            <path
              d={`M ${GRID_SIZE * 5 * zoom} 0 L 0 0 0 ${GRID_SIZE * 5 * zoom}`}
              fill="none"
              stroke={isDark ? 'rgba(148,163,184,0.14)' : 'rgba(15,23,42,0.12)'}
              strokeWidth="1"
            />
          </pattern>
        </defs>

        {showGrid && <rect width="100%" height="100%" fill="url(#electrolab-grid-major)" />}

        <g transform={`translate(${pan.x}, ${pan.y}) scale(${zoom})`}>
          {/* ======================== WIRES ======================== */}
          {wirePaths.map(({ wire, points }) => {
            const d = points.map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${p.x} ${p.y}`).join(' ');
            const isSelected = selectedIds.includes(wire.id);
            const wireNode = topology.wireToNode[wire.id];
            const isNodeHighlighted = highlightedNodeId && wireNode === highlightedNodeId;
            const baseColor = isSelected ? '#06b6d4' : isNodeHighlighted ? '#f59e0b' : getWireColor(wire.id);
            const current = simResult?.wireCurrents[wire.id] ?? 0;
            const absI = Math.abs(current);

            // Midpoint for branch current tag
            const midIdx = Math.floor(points.length / 2);
            const pA = points[Math.max(0, midIdx - 1)];
            const pB = points[midIdx];
            const midPt = { x: (pA.x + pB.x) / 2, y: (pA.y + pB.y) / 2 };

            return (
              <g key={wire.id}>
                {/* Hit target */}
                <path d={d} fill="none" stroke="transparent" strokeWidth={12} />
                {/* Main wire */}
                <path
                  d={d}
                  fill="none"
                  stroke={baseColor}
                  strokeWidth={isSelected || isNodeHighlighted ? 3 : 2}
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
                {/* Animated current flow dashes */}
                {isRunning && overlays.currentAnimation && simResult?.converged && absI > 1e-6 && (
                  <path
                    d={d}
                    fill="none"
                    stroke="#f59e0b"
                    strokeWidth={3}
                    strokeDasharray="4 14"
                    strokeDashoffset={
                      current >= 0
                        ? -animOffset * Math.min(3, Math.max(0.4, Math.log10(absI * 1e4 + 1)))
                        : animOffset * Math.min(3, Math.max(0.4, Math.log10(absI * 1e4 + 1)))
                    }
                    strokeLinecap="round"
                    opacity={0.9}
                  />
                )}
                {/* Wire current badge */}
                {simResult?.converged && overlays.branchCurrents && absI > 1e-6 && (
                  <g transform={`translate(${midPt.x}, ${midPt.y - 8})`}>
                    <rect
                      x={-26}
                      y={-8}
                      width={52}
                      height={14}
                      rx={3}
                      fill={isDark ? 'rgba(15,23,42,0.88)' : 'rgba(255,255,255,0.92)'}
                      stroke={isDark ? '#1e293b' : '#cbd5e1'}
                      strokeWidth={0.8}
                    />
                    <text
                      x={0}
                      y={2}
                      textAnchor="middle"
                      fontSize={8.5}
                      fill="#f59e0b"
                      className="font-mono"
                    >
                      {current >= 0 ? '→ ' : '← '}
                      {formatCurrent(absI)}
                    </text>
                  </g>
                )}
              </g>
            );
          })}

          {/* ======================== ACTIVE WIRE PREVIEW ======================== */}
          {wireStart && (
            <path
              d={buildOrthogonalWirePath(
                wireStart.point,
                hoveredTerminal ? { x: hoveredTerminal.x, y: hoveredTerminal.y } : hoveredWireHit ? hoveredWireHit.point : mouseWorld,
                wireStart.waypoints
              )
                .map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${p.x} ${p.y}`)
                .join(' ')}
              fill="none"
              stroke="#06b6d4"
              strokeWidth={2}
              strokeDasharray="5 4"
            />
          )}

          {/* ======================== COMPONENTS ======================== */}
          {components.map((comp) => {
            const isSelected = selectedIds.includes(comp.id);
            const isHighlighted = highlightedId === comp.id;
            const res = simResult?.componentResults[comp.id];
            const def = COMPONENT_DEFINITIONS[comp.type];
            const terms = getAllTerminalsWorld(comp);
            const scaleX = comp.flipX ? -1 : 1;
            const scaleY = comp.flipY ? -1 : 1;

            return (
              <g
                key={comp.id}
                transform={`translate(${comp.x}, ${comp.y})`}
                onPointerDown={(e) => handleComponentPointerDown(e, comp)}
                className="cursor-move"
              >
                {/* Selection / Highlight Box */}
                {(isSelected || isHighlighted) && comp.type !== 'junction' && (
                  <rect
                    x={-48}
                    y={-48}
                    width={96}
                    height={96}
                    rx={6}
                    fill={isHighlighted ? 'rgba(245,158,11,0.08)' : 'rgba(6,182,212,0.08)'}
                    stroke={isHighlighted ? '#f59e0b' : '#06b6d4'}
                    strokeWidth={1.5}
                    strokeDasharray="4 3"
                  />
                )}

                {/* Symbol rotated & flipped */}
                <g transform={`rotate(${comp.rotation}) scale(${scaleX}, ${scaleY})`}>
                  <ComponentSymbol
                    component={comp}
                    result={res}
                    isSimulating={Boolean(simResult?.converged)}
                    isDark={isDark}
                    onToggleInteractive={onToggleInteractive}
                  />
                </g>

                {/* Reference Name & Component Value */}
                {comp.type !== 'junction' && (
                  <g transform="translate(0, -34)">
                    <text
                      x={0}
                      y={0}
                      textAnchor="middle"
                      fontSize={10}
                      fontWeight={600}
                      fill={isDark ? '#e2e8f0' : '#0f172a'}
                    >
                      {comp.refName}
                      {comp.type === 'resistor' || comp.type === 'capacitor' || comp.type === 'inductor' || comp.type === 'dc_battery' || comp.type === 'dc_voltage_source'
                        ? ` · ${res ? res.displayValue : ''}`
                        : ''}
                    </text>
                  </g>
                )}

                {/* Live Simulation Readout under Component */}
                {simResult?.converged && res && comp.type !== 'junction' && comp.type !== 'ground' && (overlays.powerValues || overlays.branchCurrents) && (
                  <g transform="translate(0, 38)">
                    <rect
                      x={-54}
                      y={-9}
                      width={108}
                      height={15}
                      rx={3}
                      fill={isDark ? 'rgba(15,23,42,0.92)' : 'rgba(255,255,255,0.94)'}
                      stroke={isDark ? '#1e293b' : '#cbd5e1'}
                      strokeWidth={0.8}
                    />
                    <text
                      x={0}
                      y={1.5}
                      textAnchor="middle"
                      fontSize={8.5}
                      fill={isDark ? '#38bdf8' : '#0284c7'}
                      className="font-mono"
                    >
                      {formatVoltage(Math.abs(res.voltage))} · {formatCurrent(Math.abs(res.current))}
                      {overlays.powerValues ? ` · ${formatPower(Math.abs(res.power))}` : ''}
                    </text>
                  </g>
                )}

                {/* Terminal Pins & Node Voltage Tags */}
                {terms.map((t) => {
                  const rx = t.worldX - comp.x;
                  const ry = t.worldY - comp.y;
                  const isHov =
                    hoveredTerminal?.componentId === comp.id && hoveredTerminal?.terminalId === t.id;
                  const nId = topology.terminalToNode[terminalKey(comp.id, t.id)];
                  const nodeV = nId && simResult?.converged ? simResult.nodeResults[nId]?.voltage : undefined;

                  return (
                    <g key={t.id} transform={`translate(${rx}, ${ry})`}>
                      <circle
                        cx={0}
                        cy={0}
                        r={isHov ? 6 : comp.type === 'junction' ? 4 : 3.2}
                        fill={isHov ? '#06b6d4' : comp.type === 'junction' ? '#06b6d4' : isDark ? '#0f172a' : '#ffffff'}
                        stroke={isHov ? '#ffffff' : '#06b6d4'}
                        strokeWidth={1.5}
                      />
                      {simResult?.converged && overlays.nodeVoltages && nodeV !== undefined && comp.type !== 'ground' && (comp.type === 'junction' || t.id === def.terminals[0].id) && (
                        <g transform="translate(8, -10)">
                          <rect
                            x={0}
                            y={-8}
                            width={42}
                            height={13}
                            rx={2}
                            fill={isDark ? 'rgba(6,182,212,0.16)' : 'rgba(2,132,199,0.12)'}
                            stroke={isDark ? 'rgba(6,182,212,0.4)' : 'rgba(2,132,199,0.3)'}
                            strokeWidth={0.7}
                          />
                          <text
                            x={21}
                            y={1.5}
                            textAnchor="middle"
                            fontSize={8}
                            fill={isDark ? '#22d3ee' : '#0369a1'}
                            className="font-mono"
                          >
                            {formatVoltage(nodeV)}
                          </text>
                        </g>
                      )}
                    </g>
                  );
                })}
              </g>
            );
          })}

          {/* ======================== TEXT LABELS ======================== */}
          {labels.map((lbl) => (
            <g
              key={lbl.id}
              transform={`translate(${lbl.x}, ${lbl.y})`}
              onDoubleClick={(e) => {
                e.stopPropagation();
                setPendingTextPos({ x: lbl.x, y: lbl.y });
                setPendingTextValue(lbl.text);
                onDeleteItems([], [], [lbl.id]);
              }}
              onPointerDown={(e) => {
                if (activeTool === 'delete') {
                  e.stopPropagation();
                  onDeleteItems([], [], [lbl.id]);
                }
              }}
              className="cursor-pointer"
            >
              <text
                x={0}
                y={0}
                fontSize={12}
                fontWeight={500}
                fill={lbl.color || (isDark ? '#cbd5e1' : '#334155')}
              >
                {lbl.text}
              </text>
            </g>
          ))}

          {/* ======================== HOVERED WIRE SPLIT RING ======================== */}
          {hoveredWireHit && (
            <circle
              cx={hoveredWireHit.point.x}
              cy={hoveredWireHit.point.y}
              r={5}
              fill="#f59e0b"
              stroke="#ffffff"
              strokeWidth={1.5}
            />
          )}

          {/* ======================== MARQUEE SELECTION ======================== */}
          {marquee && (
            <rect
              x={Math.min(marquee.start.x, marquee.current.x)}
              y={Math.min(marquee.start.y, marquee.current.y)}
              width={Math.abs(marquee.current.x - marquee.start.x)}
              height={Math.abs(marquee.current.y - marquee.start.y)}
              fill="rgba(6,182,212,0.1)"
              stroke="#06b6d4"
              strokeWidth={1}
              strokeDasharray="4 2"
            />
          )}
        </g>
      </svg>

      {/* ======================== PLACEMENT HINT HUD ======================== */}
      {(activeTool === 'resistor' || activeTool === 'battery' || activeTool === 'ground' || (activeTool === 'component' && pendingPlaceType)) && (
        <div className="absolute top-3 left-3 px-3 py-1.5 rounded-md bg-cyan-500/15 border border-cyan-500/30 text-cyan-600 dark:text-cyan-300 text-xs font-medium flex items-center gap-2">
          <span>
            Click canvas to place{' '}
            {activeTool === 'resistor'
              ? 'Resistor'
              : activeTool === 'battery'
                ? 'DC Battery'
                : activeTool === 'ground'
                  ? 'Ground (GND)'
                  : COMPONENT_DEFINITIONS[pendingPlaceType!]?.name}
          </span>
          <button
            onClick={onSwitchToSelect}
            className="underline hover:text-cyan-200 cursor-pointer"
          >
            Done (Esc)
          </button>
        </div>
      )}

      {/* ======================== WIRE DRAWING HINT ======================== */}
      {wireStart && (
        <div className="absolute top-3 left-3 px-3 py-1.5 rounded-md bg-amber-500/15 border border-amber-500/30 text-amber-600 dark:text-amber-300 text-xs font-medium flex items-center gap-2">
          <span>Click destination terminal or wire to connect (Esc to cancel)</span>
          <button onClick={() => setWireStart(null)} className="underline cursor-pointer">
            Cancel
          </button>
        </div>
      )}

      {/* ======================== MEASUREMENT PROBE HUD ======================== */}
      {activeTool === 'measure' && (
        <div className="absolute top-3 left-3 px-3 py-2 rounded-md bg-white/95 dark:bg-slate-900/95 border border-slate-200 dark:border-slate-700 text-xs shadow-sm space-y-1">
          <div className="font-semibold text-slate-800 dark:text-slate-100">
            Differential Voltage Probe
          </div>
          {!probeReadout ? (
            <div className="text-slate-500 dark:text-slate-400">
              Click any terminal to measure node voltage, then click a second terminal for ΔV.
            </div>
          ) : (
            <div className="font-mono space-y-0.5 text-slate-700 dark:text-slate-200">
              <div>
                Node A ({probeReadout.nodeA}): {formatVoltage(probeReadout.vA)}
              </div>
              {probeReadout.nodeB && (
                <>
                  <div>
                    Node B ({probeReadout.nodeB}): {formatVoltage(probeReadout.vB)}
                  </div>
                  <div className="text-cyan-600 dark:text-cyan-400 font-semibold">
                    ΔV (A − B): {formatVoltage(probeReadout.diff)}
                  </div>
                </>
              )}
            </div>
          )}
        </div>
      )}

      {/* ======================== INLINE TEXT LABEL INPUT ======================== */}
      {pendingTextPos && (
        <div
          className="absolute z-20 p-2 rounded-md bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 shadow-lg flex items-center gap-2"
          style={{
            left: Math.max(12, Math.min(400, pendingTextPos.x * zoom + pan.x)),
            top: Math.max(12, Math.min(350, pendingTextPos.y * zoom + pan.y)),
          }}
        >
          <input
            autoFocus
            type="text"
            value={pendingTextValue}
            onChange={(e) => setPendingTextValue(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && pendingTextValue.trim()) {
                onAddLabel(pendingTextPos.x, pendingTextPos.y, pendingTextValue.trim());
                setPendingTextPos(null);
              } else if (e.key === 'Escape') {
                setPendingTextPos(null);
              }
            }}
            placeholder="Annotation text..."
            className="px-2 py-1 text-xs rounded border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-slate-900 dark:text-slate-100 outline-none focus:border-cyan-500"
          />
          <button
            onClick={() => {
              if (pendingTextValue.trim()) {
                onAddLabel(pendingTextPos.x, pendingTextPos.y, pendingTextValue.trim());
              }
              setPendingTextPos(null);
            }}
            className="px-2 py-1 text-xs rounded bg-cyan-600 text-white hover:bg-cyan-500 cursor-pointer"
          >
            Add
          </button>
        </div>
      )}

      {/* ======================== BOTTOM-RIGHT COORDINATES & ZOOM HUD ======================== */}
      <div className="no-print absolute bottom-3 right-3 flex items-center gap-3 px-2.5 py-1 rounded bg-white/90 dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 text-[11px] font-mono text-slate-500 dark:text-slate-400">
        {hoveredTerminal && <span className="text-cyan-600 dark:text-cyan-400">{hoveredTerminal.label}</span>}
        <span>
          X:{Math.round(mouseWorld.x)} Y:{Math.round(mouseWorld.y)}
        </span>
        <span>{Math.round(zoom * 100)}%</span>
      </div>
    </div>
  );
};

import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { BottomTelemetryDrawer } from './components/BottomTelemetryDrawer';
import { CircuitCanvas } from './components/CircuitCanvas';
import { ComponentLibrarySidebar } from './components/ComponentLibrarySidebar';
import { RightInspectorPanel } from './components/RightInspectorPanel';
import { SpiceModal } from './components/SpiceModal';
import { TopToolbar } from './components/TopToolbar';
import { LEARNING_EXAMPLES } from './data/learningExamples';
import { runCircuitSimulation } from './engine/mnaSolver';
import { buildTopology, validateCircuit } from './engine/topology';
import {
  CircuitComponent,
  CircuitDocument,
  ComponentType,
  EditorTool,
  LearningExample,
  OverlayVisibility,
  Point,
  SimulationConfig,
  SimulationResult,
  TextLabel,
  Wire,
  WireEndpoint,
} from './types/circuit';
import {
  exportSimulationCsv,
  exportSvgElementAsPng,
  exportSvgElementAsSvg,
  downloadTextFile,
} from './utils/exporters';
import {
  createComponentInstance,
  getNextRefName,
  GRID_SIZE,
} from './utils/geometry';
import {
  deleteSavedProject,
  loadActiveWorkspace,
  loadSavedProjects,
  saveActiveWorkspace,
  upsertSavedProject,
} from './utils/projectStorage';
import { exportSpiceNetlist, importSpiceNetlist } from './utils/spiceNetlist';
import { snapToGrid } from './utils/units';

interface CircuitSnapshot {
  components: CircuitComponent[];
  wires: Wire[];
  labels: TextLabel[];
}

function makeInitialDoc(): CircuitDocument {
  const saved = loadActiveWorkspace();
  if (saved && saved.components && saved.components.length > 0) {
    return saved;
  }
  const ex = LEARNING_EXAMPLES[0];
  return {
    id: `proj_${Date.now()}`,
    name: ex.circuit.name,
    description: ex.circuit.description,
    updatedAt: Date.now(),
    components: JSON.parse(JSON.stringify(ex.circuit.components)),
    wires: JSON.parse(JSON.stringify(ex.circuit.wires)),
    labels: JSON.parse(JSON.stringify(ex.circuit.labels)),
  };
}

export default function App() {
  const svgRef = useRef<SVGSVGElement | null>(null);

  // Theme (dark by default)
  const [isDark, setIsDark] = useState(true);
  useEffect(() => {
    const root = document.documentElement;
    if (isDark) root.classList.add('dark');
    else root.classList.remove('dark');
  }, [isDark]);

  // Document & History
  const [doc, setDoc] = useState<CircuitDocument>(makeInitialDoc);
  const [past, setPast] = useState<CircuitSnapshot[]>([]);
  const [future, setFuture] = useState<CircuitSnapshot[]>([]);
  const [savedProjects, setSavedProjects] = useState<CircuitDocument[]>(() => loadSavedProjects());

  // Editor state
  const [activeLeftTab, setActiveLeftTab] = useState<'library' | 'learn' | 'projects'>('library');
  const [activeExampleId, setActiveExampleId] = useState<string | null>(LEARNING_EXAMPLES[0].id);
  const [activeTool, setActiveTool] = useState<EditorTool>('select');
  const [pendingPlaceType, setPendingPlaceType] = useState<ComponentType | null>(null);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [highlightedId, setHighlightedId] = useState<string | null>(null);
  const [highlightedNodeId, setHighlightedNodeId] = useState<string | null>(null);
  const [clipboard, setClipboard] = useState<{
    components: CircuitComponent[];
    wires: Wire[];
  } | null>(null);

  // Canvas view state
  const [zoom, setZoom] = useState(1.1);
  const [pan, setPan] = useState<Point>({ x: 80, y: 40 });
  const [gridSnap, setGridSnap] = useState(true);
  const [showGrid, setShowGrid] = useState(true);

  // Simulation state
  const [simConfig, setSimConfig] = useState<SimulationConfig>({
    mode: 'dc',
    transientDuration: 0.05,
    transientStep: 0.0002,
    acStartFreq: 1,
    acStopFreq: 100000,
    acPointsPerDecade: 15,
    speedMultiplier: 1,
  });
  const [isRunning, setIsRunning] = useState(false);
  const [isPaused, setIsPaused] = useState(false);
  const [simResult, setSimResult] = useState<SimulationResult | null>(null);
  const [overlays, setOverlays] = useState<OverlayVisibility>({
    nodeVoltages: true,
    branchCurrents: true,
    powerValues: true,
    polarityMarkers: true,
    currentAnimation: true,
  });

  // Bottom drawer state
  const [drawerOpen, setDrawerOpen] = useState(true);
  const [bottomTab, setBottomTab] = useState<'waveforms' | 'diagnostics' | 'spice' | 'logs'>('diagnostics');
  const [logs, setLogs] = useState<string[]>([]);
  const [spiceModalOpen, setSpiceModalOpen] = useState(false);

  const appendLog = useCallback((msg: string) => {
    const timeStr = new Date().toLocaleTimeString();
    setLogs((prev) => [`[${timeStr}] ${msg}`, ...prev].slice(0, 80));
  }, []);

  // Autosave active workspace
  useEffect(() => {
    saveActiveWorkspace(doc);
  }, [doc]);

  // Initial simulation on mount so workspace starts live
  useEffect(() => {
    const initialTopo = buildTopology(doc.components, doc.wires);
    const initialDiag = validateCircuit(doc.components, doc.wires, initialTopo);
    if (!initialDiag.some((d) => d.severity === 'error')) {
      const res = runCircuitSimulation(doc.components, doc.wires, simConfig);
      if (res.converged) {
        setSimResult(res);
        setIsRunning(true);
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Topology & Pre-simulation Validation
  const topology = useMemo(() => buildTopology(doc.components, doc.wires), [doc.components, doc.wires]);
  const diagnostics = useMemo(
    () => validateCircuit(doc.components, doc.wires, topology),
    [doc.components, doc.wires, topology]
  );

  // Push snapshot helper
  const commitChange = useCallback(
    (updater: (prev: CircuitDocument) => CircuitDocument) => {
      setDoc((prev) => {
        setPast((p) => [
          ...p.slice(-49),
          {
            components: JSON.parse(JSON.stringify(prev.components)),
            wires: JSON.parse(JSON.stringify(prev.wires)),
            labels: JSON.parse(JSON.stringify(prev.labels)),
          },
        ]);
        setFuture([]);
        return { ...updater(prev), updatedAt: Date.now() };
      });
    },
    []
  );

  const handleUndo = useCallback(() => {
    setPast((p) => {
      if (p.length === 0) return p;
      const prevSnap = p[p.length - 1];
      setDoc((curr) => {
        setFuture((f) => [
          {
            components: JSON.parse(JSON.stringify(curr.components)),
            wires: JSON.parse(JSON.stringify(curr.wires)),
            labels: JSON.parse(JSON.stringify(curr.labels)),
          },
          ...f.slice(0, 49),
        ]);
        return {
          ...curr,
          components: prevSnap.components,
          wires: prevSnap.wires,
          labels: prevSnap.labels,
        };
      });
      return p.slice(0, -1);
    });
  }, []);

  const handleRedo = useCallback(() => {
    setFuture((f) => {
      if (f.length === 0) return f;
      const nextSnap = f[0];
      setDoc((curr) => {
        setPast((p) => [
          ...p.slice(-49),
          {
            components: JSON.parse(JSON.stringify(curr.components)),
            wires: JSON.parse(JSON.stringify(curr.wires)),
            labels: JSON.parse(JSON.stringify(curr.labels)),
          },
        ]);
        return {
          ...curr,
          components: nextSnap.components,
          wires: nextSnap.wires,
          labels: nextSnap.labels,
        };
      });
      return f.slice(1);
    });
  }, []);

  // Run Simulation
  const executeSimulation = useCallback(
    (overrideConfig?: SimulationConfig) => {
      const cfg = overrideConfig || simConfig;
      const errors = diagnostics.filter((d) => d.severity === 'error');
      if (errors.length > 0) {
        setSimResult(null);
        setIsRunning(false);
        setBottomTab('diagnostics');
        setDrawerOpen(true);
        appendLog(`Validation blocked simulation: ${errors[0].title}`);
        return;
      }

      const result = runCircuitSimulation(doc.components, doc.wires, cfg);
      setSimResult(result);
      if (result.converged) {
        setIsRunning(true);
        setIsPaused(false);
        if (cfg.mode !== 'dc') {
          setBottomTab('waveforms');
          setDrawerOpen(true);
        }
        appendLog(
          `${cfg.mode.toUpperCase()} simulation converged in ${result.iterations} iterations · ${result.overview.componentCount} parts · ${result.overview.nodeCount} nodes.`
        );
      } else {
        setIsRunning(false);
        setBottomTab('diagnostics');
        setDrawerOpen(true);
        appendLog(`Simulation failed: ${result.errorMessage || 'Non-convergence'}`);
      }
    },
    [simConfig, diagnostics, doc.components, doc.wires, appendLog]
  );

  // Live re-solve when editing component values while running
  useEffect(() => {
    if (!isRunning || isPaused) return;
    const errors = diagnostics.filter((d) => d.severity === 'error');
    if (errors.length > 0) return;
    const res = runCircuitSimulation(doc.components, doc.wires, simConfig);
    if (res.converged) {
      setSimResult(res);
    }
  }, [doc.components, doc.wires, simConfig, isRunning, isPaused, diagnostics]);

  // Component & Wire Mutation Handlers
  const handleMoveComponents = useCallback(
    (updates: Array<{ id: string; x: number; y: number }>, recordHistory: boolean) => {
      const map = new Map(updates.map((u) => [u.id, u]));
      if (recordHistory) {
        commitChange((prev) => ({
          ...prev,
          components: prev.components.map((c) => {
            const u = map.get(c.id);
            return u ? { ...c, x: u.x, y: u.y } : c;
          }),
        }));
      } else {
        setDoc((prev) => ({
          ...prev,
          components: prev.components.map((c) => {
            const u = map.get(c.id);
            return u ? { ...c, x: u.x, y: u.y } : c;
          }),
        }));
      }
    },
    [commitChange]
  );

  const handlePlaceComponent = useCallback(
    (type: ComponentType, x: number, y: number) => {
      commitChange((prev) => {
        const newComp = createComponentInstance(type, x, y, prev.components);
        setSelectedIds([newComp.id]);
        return {
          ...prev,
          components: [...prev.components, newComp],
        };
      });
    },
    [commitChange]
  );

  const handleAddWire = useCallback(
    (
      from: WireEndpoint,
      to: WireEndpoint,
      waypoints?: Point[],
      splitWireId?: string,
      splitPoint?: Point
    ) => {
      commitChange((prev) => {
        if (splitWireId && splitPoint) {
          const targetWire = prev.wires.find((w) => w.id === splitWireId);
          if (!targetWire) return prev;
          const junction = createComponentInstance('junction', splitPoint.x, splitPoint.y, prev.components);
          const jEp: WireEndpoint = { componentId: junction.id, terminalId: 'node' };
          const wA: Wire = {
            id: `w_${Date.now()}_a`,
            from: targetWire.from,
            to: jEp,
          };
          const wB: Wire = {
            id: `w_${Date.now()}_b`,
            from: jEp,
            to: targetWire.to,
          };
          const wNew: Wire = {
            id: `w_${Date.now()}_c`,
            from,
            to: jEp,
            waypoints,
          };
          return {
            ...prev,
            components: [...prev.components, junction],
            wires: [...prev.wires.filter((w) => w.id !== splitWireId), wA, wB, wNew],
          };
        }

        const newWire: Wire = {
          id: `w_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
          from,
          to,
          waypoints,
        };
        return {
          ...prev,
          wires: [...prev.wires, newWire],
        };
      });
    },
    [commitChange]
  );

  const handleDeleteItems = useCallback(
    (compIds: string[], wireIds: string[], labelIds: string[]) => {
      const compSet = new Set(compIds);
      const wireSet = new Set(wireIds);
      const labelSet = new Set(labelIds);
      commitChange((prev) => ({
        ...prev,
        components: prev.components.filter((c) => !compSet.has(c.id)),
        wires: prev.wires.filter(
          (w) =>
            !wireSet.has(w.id) &&
            !compSet.has(w.from.componentId) &&
            !compSet.has(w.to.componentId)
        ),
        labels: prev.labels.filter((l) => !labelSet.has(l.id)),
      }));
      setSelectedIds([]);
    },
    [commitChange]
  );

  const handleRotateComponent = useCallback(
    (id: string) => {
      commitChange((prev) => ({
        ...prev,
        components: prev.components.map((c) =>
          c.id === id ? { ...c, rotation: (c.rotation + 90) % 360 } : c
        ),
      }));
    },
    [commitChange]
  );

  const handleFlipComponent = useCallback(
    (id: string, axis: 'x' | 'y') => {
      commitChange((prev) => ({
        ...prev,
        components: prev.components.map((c) =>
          c.id === id
            ? {
                ...c,
                flipX: axis === 'x' ? !c.flipX : c.flipX,
                flipY: axis === 'y' ? !c.flipY : c.flipY,
              }
            : c
        ),
      }));
    },
    [commitChange]
  );

  const handleUpdateComponent = useCallback(
    (id: string, patch: Partial<CircuitComponent>) => {
      commitChange((prev) => ({
        ...prev,
        components: prev.components.map((c) => (c.id === id ? { ...c, ...patch } : c)),
      }));
    },
    [commitChange]
  );

  const handleToggleInteractive = useCallback(
    (id: string) => {
      commitChange((prev) => ({
        ...prev,
        components: prev.components.map((c) => {
          if (c.id !== id) return c;
          if (c.type === 'spst_switch' || c.type === 'toggle_switch' || c.type === 'push_button') {
            return { ...c, properties: { ...c.properties, closed: !Boolean(c.properties.closed) } };
          }
          if (c.type === 'spdt_switch') {
            return {
              ...c,
              properties: { ...c.properties, position: c.properties.position === 'B' ? 'A' : 'B' },
            };
          }
          return c;
        }),
      }));
    },
    [commitChange]
  );

  // Auto-align components cleanly to grid
  const handleAutoAlign = useCallback(() => {
    commitChange((prev) => ({
      ...prev,
      components: prev.components.map((c) => ({
        ...c,
        x: snapToGrid(c.x, GRID_SIZE * 2),
        y: snapToGrid(c.y, GRID_SIZE * 2),
      })),
    }));
    appendLog('Aligned components to 40px schematic grid.');
  }, [commitChange, appendLog]);

  // Fit to Screen
  const handleFitToScreen = useCallback(() => {
    if (doc.components.length === 0) {
      setZoom(1);
      setPan({ x: 80, y: 40 });
      return;
    }
    let minX = Infinity,
      maxX = -Infinity,
      minY = Infinity,
      maxY = -Infinity;
    for (const c of doc.components) {
      minX = Math.min(minX, c.x - 60);
      maxX = Math.max(maxX, c.x + 60);
      minY = Math.min(minY, c.y - 60);
      maxY = Math.max(maxY, c.y + 60);
    }
    const w = Math.max(200, maxX - minX);
    const h = Math.max(200, maxY - minY);
    const viewW = svgRef.current?.clientWidth || 800;
    const viewH = svgRef.current?.clientHeight || 500;
    const nextZoom = Math.max(0.4, Math.min(1.8, Math.min((viewW - 80) / w, (viewH - 80) / h)));
    setZoom(nextZoom);
    setPan({
      x: viewW / 2 - ((minX + maxX) / 2) * nextZoom,
      y: viewH / 2 - ((minY + maxY) / 2) * nextZoom,
    });
  }, [doc.components]);

  // Save Project
  const handleSaveProject = useCallback(() => {
    const updated = upsertSavedProject(doc);
    setSavedProjects(updated);
    appendLog(`Saved project "${doc.name}".`);
  }, [doc, appendLog]);

  // Auto-Add Ground quick-fix
  const handleAutoAddGround = useCallback(() => {
    // Attach ground to negative terminal of first power source or lowest-y terminal
    const source = doc.components.find((c) =>
      ['dc_battery', 'dc_voltage_source', 'ac_voltage_source', 'adjustable_psu', 'function_generator'].includes(c.type)
    );
    commitChange((prev) => {
      const gnd = createComponentInstance('ground', (source?.x ?? 200), (source?.y ?? 240) + 120, prev.components);
      const nextWires = [...prev.wires];
      if (source) {
        nextWires.push({
          id: `w_gnd_${Date.now()}`,
          from: { componentId: source.id, terminalId: 'neg' },
          to: { componentId: gnd.id, terminalId: 'gnd' },
        });
      }
      return {
        ...prev,
        components: [...prev.components, gnd],
        wires: nextWires,
      };
    });
    appendLog('Added Ground (GND) reference node.');
  }, [doc.components, commitChange, appendLog]);

  // Load Learning Example
  const handleLoadExample = useCallback(
    (ex: LearningExample) => {
      const newDoc: CircuitDocument = {
        id: `ex_${ex.id}_${Date.now()}`,
        name: ex.circuit.name,
        description: ex.summary,
        updatedAt: Date.now(),
        components: JSON.parse(JSON.stringify(ex.circuit.components)),
        wires: JSON.parse(JSON.stringify(ex.circuit.wires)),
        labels: JSON.parse(JSON.stringify(ex.circuit.labels)),
      };
      setDoc(newDoc);
      setPast([]);
      setFuture([]);
      setSelectedIds([]);
      setHighlightedId(null);
      setHighlightedNodeId(null);
      setActiveExampleId(ex.id);
      const nextCfg: SimulationConfig = {
        ...simConfig,
        mode: ex.recommendedMode,
        transientDuration: ex.recommendedDuration ?? 0.05,
        transientStep: ex.recommendedStep ?? 0.0002,
      };
      setSimConfig(nextCfg);
      const res = runCircuitSimulation(newDoc.components, newDoc.wires, nextCfg);
      setSimResult(res);
      setIsRunning(res.converged);
      setIsPaused(false);
      if (nextCfg.mode !== 'dc') {
        setBottomTab('waveforms');
        setDrawerOpen(true);
      }
      appendLog(`Loaded Learning Example ${ex.number}: ${ex.title}`);
    },
    [simConfig, appendLog]
  );

  // Keyboard Shortcuts: Ctrl+Z, Ctrl+Y, Ctrl+C, Ctrl+V, Ctrl+S, Delete, R
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const tag = document.activeElement?.tagName;
      if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;

      const mod = e.ctrlKey || e.metaKey;
      if (mod && e.key.toLowerCase() === 'z' && !e.shiftKey) {
        e.preventDefault();
        handleUndo();
      } else if ((mod && e.key.toLowerCase() === 'y') || (mod && e.shiftKey && e.key.toLowerCase() === 'z')) {
        e.preventDefault();
        handleRedo();
      } else if (mod && e.key.toLowerCase() === 's') {
        e.preventDefault();
        handleSaveProject();
      } else if (mod && e.key.toLowerCase() === 'c') {
        if (selectedIds.length > 0) {
          e.preventDefault();
          const selSet = new Set(selectedIds);
          const comps = doc.components.filter((c) => selSet.has(c.id));
          const wires = doc.wires.filter(
            (w) => selSet.has(w.from.componentId) && selSet.has(w.to.componentId)
          );
          setClipboard({
            components: JSON.parse(JSON.stringify(comps)),
            wires: JSON.parse(JSON.stringify(wires)),
          });
        }
      } else if (mod && e.key.toLowerCase() === 'v') {
        if (clipboard && clipboard.components.length > 0) {
          e.preventDefault();
          commitChange((prev) => {
            const idMap: Record<string, string> = {};
            const runningList = [...prev.components];
            const pastedComps = clipboard.components.map((c) => {
              const newId = `comp_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
              idMap[c.id] = newId;
              const refName = getNextRefName(c.type, runningList);
              const clone: CircuitComponent = {
                ...JSON.parse(JSON.stringify(c)),
                id: newId,
                refName,
                x: c.x + 40,
                y: c.y + 40,
              };
              runningList.push(clone);
              return clone;
            });
            const pastedWires = clipboard.wires.map((w) => ({
              id: `w_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
              from: { componentId: idMap[w.from.componentId], terminalId: w.from.terminalId },
              to: { componentId: idMap[w.to.componentId], terminalId: w.to.terminalId },
            }));
            setSelectedIds(pastedComps.map((c) => c.id));
            return {
              ...prev,
              components: [...prev.components, ...pastedComps],
              wires: [...prev.wires, ...pastedWires],
            };
          });
        }
      } else if (e.key === 'Delete' || e.key === 'Backspace') {
        if (selectedIds.length > 0) {
          e.preventDefault();
          const compIds = selectedIds.filter((id) => doc.components.some((c) => c.id === id));
          const wireIds = selectedIds.filter((id) => doc.wires.some((w) => w.id === id));
          handleDeleteItems(compIds, wireIds, []);
        }
      } else if (e.key.toLowerCase() === 'r' && !mod) {
        if (selectedIds.length === 1) {
          handleRotateComponent(selectedIds[0]);
        }
      } else if (e.key === 'Escape') {
        setActiveTool('select');
        setPendingPlaceType(null);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [
    handleUndo,
    handleRedo,
    handleSaveProject,
    handleDeleteItems,
    handleRotateComponent,
    selectedIds,
    doc.components,
    doc.wires,
    clipboard,
    commitChange,
  ]);

  const selectedComponents = useMemo(
    () => doc.components.filter((c) => selectedIds.includes(c.id)),
    [doc.components, selectedIds]
  );

  const activeExample = useMemo(
    () => LEARNING_EXAMPLES.find((ex) => ex.id === activeExampleId) || null,
    [activeExampleId]
  );

  return (
    <div className="h-screen w-screen flex flex-col overflow-hidden bg-slate-50 dark:bg-[#07090E] text-slate-900 dark:text-slate-100">
      {/* Top Editing & Simulation Toolbar */}
      <TopToolbar
        projectName={doc.name}
        onRenameProject={(name) => setDoc((prev) => ({ ...prev, name }))}
        activeTool={activeTool}
        onSelectTool={(t) => {
          setActiveTool(t);
          if (t !== 'component') setPendingPlaceType(null);
        }}
        canUndo={past.length > 0}
        canRedo={future.length > 0}
        onUndo={handleUndo}
        onRedo={handleRedo}
        onZoomIn={() => setZoom((z) => Math.min(2.8, z * 1.15))}
        onZoomOut={() => setZoom((z) => Math.max(0.3, z / 1.15))}
        onFitToScreen={handleFitToScreen}
        onAutoAlign={handleAutoAlign}
        gridSnap={gridSnap}
        onToggleGridSnap={() => setGridSnap((s) => !s)}
        showGrid={showGrid}
        onToggleShowGrid={() => setShowGrid((s) => !s)}
        isDark={isDark}
        onToggleTheme={() => setIsDark((d) => !d)}
        simConfig={simConfig}
        onUpdateSimConfig={(patch) => setSimConfig((prev) => ({ ...prev, ...patch }))}
        isRunning={isRunning}
        isPaused={isPaused}
        hasResults={Boolean(simResult)}
        onRunSimulation={() => executeSimulation()}
        onPauseSimulation={() => setIsPaused((p) => !p)}
        onStopSimulation={() => {
          setIsRunning(false);
          setIsPaused(false);
        }}
        onResetSimulation={() => {
          setSimResult(null);
          setIsRunning(false);
          setIsPaused(false);
          executeSimulation();
        }}
        onStepSimulation={() => {
          executeSimulation();
          setIsPaused(true);
        }}
        onClearResults={() => {
          setSimResult(null);
          setIsRunning(false);
          setIsPaused(false);
        }}
        overlays={overlays}
        onToggleOverlay={(key) => setOverlays((prev) => ({ ...prev, [key]: !prev[key] }))}
        onSaveProject={handleSaveProject}
        onExportPng={() => {
          if (svgRef.current) {
            exportSvgElementAsPng(
              svgRef.current,
              `${doc.name.replace(/\s+/g, '_')}.png`,
              isDark ? '#07090E' : '#FFFFFF'
            );
          }
        }}
        onExportSvg={() => {
          if (svgRef.current) {
            exportSvgElementAsSvg(svgRef.current, `${doc.name.replace(/\s+/g, '_')}.svg`);
          }
        }}
        onExportPdf={() => window.print()}
        onExportCsv={() => {
          if (simResult) exportSimulationCsv(simResult, doc.name);
        }}
        onExportSpice={() => {
          const text = exportSpiceNetlist(doc, simConfig);
          downloadTextFile(text, `${doc.name.replace(/\s+/g, '_')}.cir`);
        }}
      />

      {/* Main 3-Column Laboratory Workspace */}
      <div className="flex-1 flex overflow-hidden">
        <ComponentLibrarySidebar
          activeLeftTab={activeLeftTab}
          onTabChange={setActiveLeftTab}
          pendingPlaceType={pendingPlaceType}
          onSelectPlaceType={(type) => {
            setPendingPlaceType(type);
            setActiveTool('component');
          }}
          activeExampleId={activeExampleId}
          onLoadExample={handleLoadExample}
          savedProjects={savedProjects}
          currentProjectId={doc.id}
          onNewProject={() => {
            setDoc({
              id: `proj_${Date.now()}`,
              name: 'Untitled Circuit',
              updatedAt: Date.now(),
              components: [],
              wires: [],
              labels: [],
            });
            setPast([]);
            setFuture([]);
            setSimResult(null);
            setIsRunning(false);
            setActiveExampleId(null);
          }}
          onOpenProject={(proj) => {
            setDoc(JSON.parse(JSON.stringify(proj)));
            setPast([]);
            setFuture([]);
            setSimResult(null);
            setIsRunning(false);
            setActiveExampleId(null);
          }}
          onDuplicateProject={(proj) => {
            const copy: CircuitDocument = {
              ...JSON.parse(JSON.stringify(proj)),
              id: `proj_${Date.now()}`,
              name: `${proj.name} (Copy)`,
              updatedAt: Date.now(),
            };
            const list = upsertSavedProject(copy);
            setSavedProjects(list);
          }}
          onDeleteProject={(id) => setSavedProjects(deleteSavedProject(id))}
          onOpenSpiceModal={() => setSpiceModalOpen(true)}
        />

        {/* Center Canvas + Bottom Drawer Column */}
        <div className="flex-1 flex flex-col overflow-hidden">
          <div className="print-only-canvas flex-1 flex overflow-hidden">
            <CircuitCanvas
              svgRef={svgRef}
              components={doc.components}
              wires={doc.wires}
              labels={doc.labels}
              topology={topology}
              activeTool={activeTool}
              pendingPlaceType={pendingPlaceType}
              selectedIds={selectedIds}
              highlightedId={highlightedId}
              highlightedNodeId={highlightedNodeId}
              gridSnap={gridSnap}
              showGrid={showGrid}
              isDark={isDark}
              isRunning={isRunning && !isPaused}
              simSpeed={simConfig.speedMultiplier}
              simResult={simResult}
              overlays={overlays}
              zoom={zoom}
              pan={pan}
              onZoomChange={setZoom}
              onPanChange={setPan}
              onSelectIds={setSelectedIds}
              onMoveComponents={handleMoveComponents}
              onPlaceComponent={handlePlaceComponent}
              onAddWire={handleAddWire}
              onDeleteItems={handleDeleteItems}
              onRotateComponent={handleRotateComponent}
              onToggleInteractive={handleToggleInteractive}
              onAddLabel={(x, y, text) =>
                commitChange((prev) => ({
                  ...prev,
                  labels: [...prev.labels, { id: `lbl_${Date.now()}`, x, y, text }],
                }))
              }
              onUpdateLabel={(id, text) =>
                commitChange((prev) => ({
                  ...prev,
                  labels: prev.labels.map((l) => (l.id === id ? { ...l, text } : l)),
                }))
              }
              onSwitchToSelect={() => {
                setActiveTool('select');
                setPendingPlaceType(null);
              }}
            />
          </div>

          <BottomTelemetryDrawer
            isOpen={drawerOpen}
            onToggleOpen={() => setDrawerOpen((o) => !o)}
            activeTab={bottomTab}
            onTabChange={setBottomTab}
            components={doc.components}
            document={doc}
            simConfig={simConfig}
            simResult={simResult}
            diagnostics={diagnostics}
            logs={logs}
            isDark={isDark}
            onHighlightComponent={(id) => {
              setHighlightedId(id);
              if (id) setSelectedIds([id]);
            }}
            onAutoAddGround={handleAutoAddGround}
            onOpenSpiceModal={() => setSpiceModalOpen(true)}
          />
        </div>

        {/* Right Sidebar: Properties, Analysis, Learning Guide */}
        <RightInspectorPanel
          selectedComponents={selectedComponents}
          simResult={simResult}
          activeExample={activeExample}
          highlightedId={highlightedId}
          highlightedNodeId={highlightedNodeId}
          onHighlightComponent={(id) => {
            setHighlightedId(id);
            if (id) setSelectedIds([id]);
          }}
          onHighlightNode={setHighlightedNodeId}
          onUpdateComponent={handleUpdateComponent}
          onRotateComponent={handleRotateComponent}
          onFlipComponent={handleFlipComponent}
          onDeleteComponent={(id) => handleDeleteItems([id], [], [])}
        />
      </div>

      {/* SPICE Import/Export Modal */}
      <SpiceModal
        isOpen={spiceModalOpen}
        currentSpice={exportSpiceNetlist(doc, simConfig)}
        onClose={() => setSpiceModalOpen(false)}
        onImportSpice={(text) => {
          const { components, wires, warnings } = importSpiceNetlist(text);
          commitChange((prev) => ({
            ...prev,
            name: 'Imported SPICE Circuit',
            components,
            wires,
            labels: [],
          }));
          appendLog(
            `Imported SPICE netlist: ${components.length} components, ${wires.length} wires.${
              warnings.length > 0 ? ` (${warnings.length} warnings)` : ''
            }`
          );
          handleFitToScreen();
        }}
      />
    </div>
  );
}

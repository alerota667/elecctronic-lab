import React, { useState } from 'react';
import {
  AlignCenter,
  BatteryCharging,
  Cable,
  Download,
  Eye,
  Grid,
  Hand,
  Maximize2,
  MousePointer,
  Pause,
  Play,
  Redo2,
  RotateCcw,
  RotateCw,
  Ruler,
  Save,
  Square,
  StepForward,
  Sun,
  Moon,
  Trash2,
  Type,
  Undo2,
  ZoomIn,
  ZoomOut,
  Zap,
} from 'lucide-react';
import {
  EditorTool,
  OverlayVisibility,
  SimulationConfig,
  SimulationMode,
} from '../types/circuit';

interface Props {
  projectName: string;
  onRenameProject: (name: string) => void;
  activeTool: EditorTool;
  onSelectTool: (tool: EditorTool) => void;
  canUndo: boolean;
  canRedo: boolean;
  onUndo: () => void;
  onRedo: () => void;
  onZoomIn: () => void;
  onZoomOut: () => void;
  onFitToScreen: () => void;
  onAutoAlign: () => void;
  gridSnap: boolean;
  onToggleGridSnap: () => void;
  showGrid: boolean;
  onToggleShowGrid: () => void;
  isDark: boolean;
  onToggleTheme: () => void;
  simConfig: SimulationConfig;
  onUpdateSimConfig: (patch: Partial<SimulationConfig>) => void;
  isRunning: boolean;
  isPaused: boolean;
  hasResults: boolean;
  onRunSimulation: () => void;
  onPauseSimulation: () => void;
  onStopSimulation: () => void;
  onResetSimulation: () => void;
  onStepSimulation: () => void;
  onClearResults: () => void;
  overlays: OverlayVisibility;
  onToggleOverlay: (key: keyof OverlayVisibility) => void;
  onSaveProject: () => void;
  onExportPng: () => void;
  onExportSvg: () => void;
  onExportPdf: () => void;
  onExportCsv: () => void;
  onExportSpice: () => void;
}

export const TopToolbar: React.FC<Props> = ({
  projectName,
  onRenameProject,
  activeTool,
  onSelectTool,
  canUndo,
  canRedo,
  onUndo,
  onRedo,
  onZoomIn,
  onZoomOut,
  onFitToScreen,
  onAutoAlign,
  gridSnap,
  onToggleGridSnap,
  showGrid,
  onToggleShowGrid,
  isDark,
  onToggleTheme,
  simConfig,
  onUpdateSimConfig,
  isRunning,
  isPaused,
  hasResults,
  onRunSimulation,
  onPauseSimulation,
  onStopSimulation,
  onResetSimulation,
  onStepSimulation,
  onClearResults,
  overlays,
  onToggleOverlay,
  onSaveProject,
  onExportPng,
  onExportSvg,
  onExportPdf,
  onExportCsv,
  onExportSpice,
}) => {
  const [showOverlayMenu, setShowOverlayMenu] = useState(false);
  const [showExportMenu, setShowExportMenu] = useState(false);
  const [showSimSettings, setShowSimSettings] = useState(false);

  const toolBtn = (tool: EditorTool, label: string, icon: React.ReactNode) => {
    const active = activeTool === tool;
    return (
      <button
        onClick={() => onSelectTool(tool)}
        title={label}
        className={`h-8 px-2 rounded flex items-center gap-1 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
          active
            ? 'bg-cyan-500/15 text-cyan-600 dark:text-cyan-300 border border-cyan-500/40'
            : 'text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 border border-transparent'
        }`}
      >
        {icon}
        <span className="hidden xl:inline">{label}</span>
      </button>
    );
  };

  return (
    <header className="no-print border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0D111A] shrink-0">
      {/* Row 1: Primary Bar — Brand + Project Name + Simulation Transport + Save/Export */}
      <div className="h-12 px-4 flex items-center justify-between gap-4 border-b border-slate-200/70 dark:border-slate-800/80">
        {/* Left: Brand Wordmark & Project Name */}
        <div className="flex items-center gap-4 min-w-0">
          <span className="text-base font-bold tracking-tight text-slate-900 dark:text-white whitespace-nowrap shrink-0">
            ELECTRO LAB
          </span>
          <span className="text-slate-300 dark:text-slate-700" aria-hidden="true">/</span>
          <input
            type="text"
            value={projectName}
            onChange={(e) => onRenameProject(e.target.value)}
            aria-label="Project Name"
            className="w-48 sm:w-60 px-2 py-1 text-xs font-medium rounded border border-transparent hover:border-slate-300 dark:hover:border-slate-700 focus:border-cyan-500 bg-transparent text-slate-800 dark:text-slate-200 focus:outline-none truncate"
          />
        </div>

        {/* Center: Simulation Controls */}
        <div className="flex items-center gap-2 shrink-0">
          {/* Mode Selector */}
          <div className="flex items-center p-0.5 rounded-md bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800">
            {(['dc', 'transient', 'ac'] as SimulationMode[]).map((m) => (
              <button
                key={m}
                onClick={() => onUpdateSimConfig({ mode: m })}
                className={`px-2.5 py-1 text-xs font-medium rounded transition-colors uppercase whitespace-nowrap cursor-pointer ${
                  simConfig.mode === m
                    ? 'bg-white dark:bg-slate-800 text-cyan-600 dark:text-cyan-400 shadow-xs'
                    : 'text-slate-500 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                {m === 'dc' ? 'DC' : m === 'transient' ? 'Transient' : 'AC Sweep'}
              </button>
            ))}
          </div>

          {/* Sim Config Popover */}
          <div className="relative">
            <button
              onClick={() => setShowSimSettings((s) => !s)}
              className="h-8 px-2.5 rounded border border-slate-200 dark:border-slate-700 text-xs font-mono text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap cursor-pointer"
              title="Simulation Timing & Speed"
            >
              {simConfig.speedMultiplier}x
            </button>
            {showSimSettings && (
              <div className="absolute right-0 mt-1.5 w-64 p-3 rounded-md border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#0D111A] shadow-xl z-40 space-y-2.5 text-xs">
                <div className="font-semibold text-slate-800 dark:text-slate-100">
                  Simulation Parameters
                </div>
                <div>
                  <label className="block text-[11px] text-slate-500 mb-1">Animation Speed</label>
                  <div className="grid grid-cols-4 gap-1">
                    {[0.25, 1, 2, 4].map((spd) => (
                      <button
                        key={spd}
                        onClick={() => onUpdateSimConfig({ speedMultiplier: spd })}
                        className={`py-1 rounded border text-[11px] font-mono cursor-pointer ${
                          simConfig.speedMultiplier === spd
                            ? 'border-cyan-500 bg-cyan-500/15 text-cyan-500'
                            : 'border-slate-200 dark:border-slate-700'
                        }`}
                      >
                        {spd}x
                      </button>
                    ))}
                  </div>
                </div>
                <div>
                  <label className="block text-[11px] text-slate-500 mb-1">Transient Duration (s)</label>
                  <input
                    type="number"
                    step="0.01"
                    min="0.001"
                    value={simConfig.transientDuration}
                    onChange={(e) => onUpdateSimConfig({ transientDuration: Math.max(0.001, parseFloat(e.target.value) || 0.05) })}
                    className="w-full px-2 py-1 rounded border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-900 font-mono"
                  />
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <div>
                    <label className="block text-[11px] text-slate-500 mb-1">AC Start (Hz)</label>
                    <input
                      type="number"
                      min="0.1"
                      value={simConfig.acStartFreq}
                      onChange={(e) => onUpdateSimConfig({ acStartFreq: Math.max(0.1, parseFloat(e.target.value) || 1) })}
                      className="w-full px-2 py-1 rounded border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-900 font-mono"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] text-slate-500 mb-1">AC Stop (Hz)</label>
                    <input
                      type="number"
                      min="10"
                      value={simConfig.acStopFreq}
                      onChange={(e) => onUpdateSimConfig({ acStopFreq: Math.max(10, parseFloat(e.target.value) || 100000) })}
                      className="w-full px-2 py-1 rounded border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-900 font-mono"
                    />
                  </div>
                </div>
                <button
                  onClick={() => setShowSimSettings(false)}
                  className="w-full py-1 rounded bg-cyan-600 text-white text-xs font-medium cursor-pointer"
                >
                  Apply
                </button>
              </div>
            )}
          </div>

          {/* Primary Simulation Transport */}
          <button
            onClick={onRunSimulation}
            className="h-8 px-3.5 rounded bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Play className="w-3.5 h-3.5 fill-current" />
            <span>{isRunning && !isPaused ? 'Re-Run' : 'Run Simulation'}</span>
          </button>

          <button
            onClick={onPauseSimulation}
            disabled={!isRunning}
            title="Pause Simulation"
            className="h-8 px-2 rounded border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-40 cursor-pointer"
          >
            <Pause className="w-3.5 h-3.5" />
          </button>
          <button
            onClick={onStopSimulation}
            disabled={!isRunning && !hasResults}
            title="Stop Simulation"
            className="h-8 px-2 rounded border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-40 cursor-pointer"
          >
            <Square className="w-3.5 h-3.5" />
          </button>
          <button
            onClick={onStepSimulation}
            title="Step-by-Step Simulation"
            className="h-8 px-2 rounded border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
          >
            <StepForward className="w-3.5 h-3.5" />
          </button>
          <button
            onClick={onResetSimulation}
            title="Reset Simulation State"
            className="h-8 px-2 rounded border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
          >
            <RotateCcw className="w-3.5 h-3.5" />
          </button>
          {hasResults && (
            <button
              onClick={onClearResults}
              className="h-8 px-2.5 rounded border border-slate-200 dark:border-slate-700 text-xs text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 whitespace-nowrap cursor-pointer"
            >
              Clear
            </button>
          )}
        </div>

        {/* Right: Save, Export & Theme */}
        <div className="flex items-center gap-2 shrink-0">
          <button
            onClick={onSaveProject}
            title="Save Circuit (Ctrl+S)"
            className="h-8 px-2.5 rounded border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-1.5 whitespace-nowrap cursor-pointer"
          >
            <Save className="w-3.5 h-3.5" />
            <span>Save</span>
          </button>

          <div className="relative">
            <button
              onClick={() => setShowExportMenu((s) => !s)}
              className="h-8 px-2.5 rounded border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-1.5 whitespace-nowrap cursor-pointer"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Export</span>
            </button>
            {showExportMenu && (
              <div className="absolute right-0 mt-1.5 w-48 py-1 rounded-md border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#0D111A] shadow-xl z-40 text-xs">
                <button onClick={() => { onExportPng(); setShowExportMenu(false); }} className="w-full text-left px-3 py-1.5 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer">
                  Diagram as PNG
                </button>
                <button onClick={() => { onExportSvg(); setShowExportMenu(false); }} className="w-full text-left px-3 py-1.5 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer">
                  Diagram as SVG
                </button>
                <button onClick={() => { onExportPdf(); setShowExportMenu(false); }} className="w-full text-left px-3 py-1.5 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer">
                  Print / Save PDF
                </button>
                <div className="my-1 border-t border-slate-200 dark:border-slate-800" />
                <button onClick={() => { onExportCsv(); setShowExportMenu(false); }} className="w-full text-left px-3 py-1.5 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer">
                  Results Table (CSV)
                </button>
                <button onClick={() => { onExportSpice(); setShowExportMenu(false); }} className="w-full text-left px-3 py-1.5 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer">
                  SPICE Netlist (.cir)
                </button>
              </div>
            )}
          </div>

          <button
            onClick={onToggleTheme}
            title={isDark ? 'Switch to Light Theme' : 'Switch to Dark Theme'}
            className="h-8 w-8 rounded border border-slate-200 dark:border-slate-700 flex items-center justify-center text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
          >
            {isDark ? <Sun className="w-3.5 h-3.5" /> : <Moon className="w-3.5 h-3.5" />}
          </button>
        </div>
      </div>

      {/* Row 2: Schematic Editing Toolbar */}
      <div className="h-10 px-3 flex items-center justify-between gap-2 overflow-x-auto">
        <div className="flex items-center gap-1">
          {toolBtn('select', 'Select', <MousePointer className="w-3.5 h-3.5" />)}
          {toolBtn('pan', 'Pan', <Hand className="w-3.5 h-3.5" />)}
          {toolBtn('wire', 'Wire', <Cable className="w-3.5 h-3.5" />)}
          <div className="h-5 w-px bg-slate-200 dark:bg-slate-800 mx-1" />
          {toolBtn('resistor', 'Resistor', <Zap className="w-3.5 h-3.5" />)}
          {toolBtn('battery', 'Battery', <BatteryCharging className="w-3.5 h-3.5" />)}
          {toolBtn('ground', 'Ground', <span className="font-mono text-xs font-bold">⏚</span>)}
          <div className="h-5 w-px bg-slate-200 dark:bg-slate-800 mx-1" />
          {toolBtn('rotate', 'Rotate', <RotateCw className="w-3.5 h-3.5" />)}
          {toolBtn('delete', 'Delete', <Trash2 className="w-3.5 h-3.5" />)}
          {toolBtn('text', 'Label', <Type className="w-3.5 h-3.5" />)}
          {toolBtn('measure', 'Probe', <Ruler className="w-3.5 h-3.5" />)}
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            onClick={onUndo}
            disabled={!canUndo}
            title="Undo (Ctrl+Z)"
            className="h-7 px-2 rounded text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-35 cursor-pointer"
          >
            <Undo2 className="w-3.5 h-3.5" />
          </button>
          <button
            onClick={onRedo}
            disabled={!canRedo}
            title="Redo (Ctrl+Y)"
            className="h-7 px-2 rounded text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-35 cursor-pointer"
          >
            <Redo2 className="w-3.5 h-3.5" />
          </button>
          <div className="h-5 w-px bg-slate-200 dark:bg-slate-800 mx-1" />
          <button onClick={onZoomOut} title="Zoom Out" className="h-7 px-1.5 rounded text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer">
            <ZoomOut className="w-3.5 h-3.5" />
          </button>
          <button onClick={onZoomIn} title="Zoom In" className="h-7 px-1.5 rounded text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer">
            <ZoomIn className="w-3.5 h-3.5" />
          </button>
          <button onClick={onFitToScreen} title="Fit to Screen" className="h-7 px-2 rounded text-xs text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-1 whitespace-nowrap cursor-pointer">
            <Maximize2 className="w-3.5 h-3.5" />
            <span className="hidden lg:inline">Fit</span>
          </button>
          <button onClick={onAutoAlign} title="Auto-Align Components to Grid" className="h-7 px-2 rounded text-xs text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-1 whitespace-nowrap cursor-pointer">
            <AlignCenter className="w-3.5 h-3.5" />
            <span className="hidden lg:inline">Align</span>
          </button>
          <button
            onClick={() => {
              onToggleGridSnap();
              if (!showGrid) onToggleShowGrid();
            }}
            title="Toggle Grid Snapping"
            className={`h-7 px-2 rounded text-xs flex items-center gap-1 whitespace-nowrap cursor-pointer ${
              gridSnap
                ? 'bg-cyan-500/15 text-cyan-600 dark:text-cyan-300'
                : 'text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            <Grid className="w-3.5 h-3.5" />
            <span>Snap</span>
          </button>

          {/* Live Overlays Toggle Menu */}
          <div className="relative">
            <button
              onClick={() => setShowOverlayMenu((s) => !s)}
              className="h-7 px-2 rounded text-xs text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 flex items-center gap-1 whitespace-nowrap cursor-pointer"
            >
              <Eye className="w-3.5 h-3.5" />
              <span>Overlays</span>
            </button>
            {showOverlayMenu && (
              <div className="absolute right-0 mt-1.5 w-52 p-2 rounded-md border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#0D111A] shadow-xl z-40 space-y-1 text-xs">
                {(
                  [
                    ['nodeVoltages', 'Node Voltages (V)'],
                    ['branchCurrents', 'Branch Currents (A)'],
                    ['powerValues', 'Power Dissipation (W)'],
                    ['polarityMarkers', 'Rail Polarity Colors'],
                    ['currentAnimation', 'Animated Current Flow'],
                  ] as Array<[keyof OverlayVisibility, string]>
                ).map(([key, label]) => (
                  <label
                    key={key}
                    className="flex items-center justify-between px-2 py-1 rounded hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                  >
                    <span>{label}</span>
                    <input
                      type="checkbox"
                      checked={overlays[key]}
                      onChange={() => onToggleOverlay(key)}
                      className="accent-cyan-500"
                    />
                  </label>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </header>
  );
};

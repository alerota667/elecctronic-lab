import React, { useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  ChevronDown,
  ChevronUp,
  Download,
  Info,
  RotateCcw,
  ZoomIn,
  ZoomOut,
} from 'lucide-react';
import {
  CircuitComponent,
  CircuitDocument,
  DiagnosticIssue,
  SimulationConfig,
  SimulationResult,
} from '../types/circuit';
import { exportSvgElementAsPng, exportWaveformsCsv } from '../utils/exporters';
import { exportSpiceNetlist } from '../utils/spiceNetlist';
import { formatCurrent, formatFrequency, formatPower, formatTime, formatVoltage } from '../utils/units';

interface Props {
  isOpen: boolean;
  onToggleOpen: () => void;
  activeTab: 'waveforms' | 'diagnostics' | 'spice' | 'logs';
  onTabChange: (tab: 'waveforms' | 'diagnostics' | 'spice' | 'logs') => void;
  components: CircuitComponent[];
  document: CircuitDocument;
  simConfig: SimulationConfig;
  simResult: SimulationResult | null;
  diagnostics: DiagnosticIssue[];
  logs: string[];
  isDark: boolean;
  onHighlightComponent: (id: string | null) => void;
  onAutoAddGround: () => void;
  onOpenSpiceModal: () => void;
}

const TRACE_COLORS = ['#06b6d4', '#f59e0b', '#10b981', '#f43f5e', '#a855f7'];

export const BottomTelemetryDrawer: React.FC<Props> = ({
  isOpen,
  onToggleOpen,
  activeTab,
  onTabChange,
  components,
  document,
  simConfig,
  simResult,
  diagnostics,
  logs,
  isDark,
  onHighlightComponent,
  onAutoAddGround,
  onOpenSpiceModal,
}) => {
  const graphSvgRef = useRef<SVGSVGElement>(null);
  const [selectedSignals, setSelectedSignals] = useState<string[]>([]);
  const [xZoom, setXZoom] = useState(1);
  const [xOffset, setXOffset] = useState(0); // 0..1 fraction
  const [yScale, setYScale] = useState(1);
  const [cursorFrac, setCursorFrac] = useState<number | null>(null);
  const [acMetric, setAcMetric] = useState<'db' | 'mag' | 'phase'>('db');

  // Build available signals list
  const availableSignals = useMemo(() => {
    const list: Array<{ key: string; label: string; kind: 'V' | 'I' | 'P' | 'dB' | 'deg' }> = [];
    if (!simResult || !simResult.converged) return list;

    if (simResult.mode === 'ac') {
      for (const n of Object.values(simResult.nodeResults)) {
        if (n.nodeId === '0') continue;
        if (acMetric === 'db') list.push({ key: `db:${n.nodeId}`, label: `Gain(${n.nodeId}) [dB]`, kind: 'dB' });
        else if (acMetric === 'mag') list.push({ key: `mag:${n.nodeId}`, label: `|V(${n.nodeId})| [V]`, kind: 'V' });
        else list.push({ key: `phase:${n.nodeId}`, label: `∠V(${n.nodeId}) [°]`, kind: 'deg' });
      }
      return list;
    }

    for (const n of Object.values(simResult.nodeResults)) {
      if (n.nodeId === '0') continue;
      list.push({ key: `node:${n.nodeId}`, label: `V(${n.nodeId})`, kind: 'V' });
    }
    for (const c of components) {
      if (c.type === 'junction' || c.type === 'ground') continue;
      list.push({ key: `vcomp:${c.id}`, label: `V(${c.refName})`, kind: 'V' });
      list.push({ key: `icomp:${c.id}`, label: `I(${c.refName})`, kind: 'I' });
      list.push({ key: `pcomp:${c.id}`, label: `P(${c.refName})`, kind: 'P' });
    }
    return list;
  }, [simResult, components, acMetric]);

  // Effective signals (auto-pick first 2 meaningful traces if none manually selected)
  const activeSignals = useMemo(() => {
    const valid = selectedSignals.filter((k) => availableSignals.some((s) => s.key === k));
    if (valid.length > 0) return valid;
    if (availableSignals.length === 0) return [];
    const defaults = availableSignals.slice(0, 2).map((s) => s.key);
    return defaults;
  }, [selectedSignals, availableSignals]);

  const toggleSignal = (key: string) => {
    setSelectedSignals((prev) => {
      const base = prev.length === 0 ? activeSignals : prev;
      if (base.includes(key)) {
        return base.length > 1 ? base.filter((k) => k !== key) : base;
      }
      return [...base.slice(-4), key];
    });
  };

  // Compute chart points
  const chartData = useMemo(() => {
    if (!simResult?.converged) return null;

    if (simResult.mode === 'transient' && simResult.transientSamples && simResult.transientSamples.length > 1) {
      const all = simResult.transientSamples;
      const total = all.length;
      const windowCount = Math.max(8, Math.floor(total / xZoom));
      const startIdx = Math.min(total - windowCount, Math.floor(xOffset * (total - windowCount)));
      const sliced = all.slice(startIdx, startIdx + windowCount);

      const tMin = sliced[0].time;
      const tMax = sliced[sliced.length - 1].time;

      let yMin = Infinity;
      let yMax = -Infinity;

      const series = activeSignals.map((sigKey, sIdx) => {
        const meta = availableSignals.find((s) => s.key === sigKey);
        const pts = sliced.map((sample) => {
          let y = 0;
          if (sigKey.startsWith('node:')) y = sample.nodeVoltages[sigKey.slice(5)] ?? 0;
          else if (sigKey.startsWith('vcomp:')) y = sample.componentVoltages[sigKey.slice(6)] ?? 0;
          else if (sigKey.startsWith('icomp:')) y = sample.componentCurrents[sigKey.slice(6)] ?? 0;
          else if (sigKey.startsWith('pcomp:')) y = sample.componentPowers[sigKey.slice(6)] ?? 0;
          if (y < yMin) yMin = y;
          if (y > yMax) yMax = y;
          return { x: sample.time, y };
        });
        return {
          key: sigKey,
          label: meta?.label || sigKey,
          kind: meta?.kind || 'V',
          color: TRACE_COLORS[sIdx % TRACE_COLORS.length],
          points: pts,
        };
      });

      if (!Number.isFinite(yMin) || yMin === yMax) {
        yMin = (Number.isFinite(yMin) ? yMin : 0) - 1;
        yMax = (Number.isFinite(yMax) ? yMax : 0) + 1;
      }
      const mid = (yMin + yMax) / 2;
      const halfSpan = ((yMax - yMin) / 2) * 1.15 / yScale;
      return {
        isLogX: false,
        xMin: tMin,
        xMax: tMax,
        yMin: mid - halfSpan,
        yMax: mid + halfSpan,
        series,
      };
    }

    if (simResult.mode === 'ac' && simResult.acPoints && simResult.acPoints.length > 1) {
      const pts = simResult.acPoints;
      const fMin = pts[0].frequency;
      const fMax = pts[pts.length - 1].frequency;
      let yMin = Infinity;
      let yMax = -Infinity;

      const series = activeSignals.map((sigKey, sIdx) => {
        const meta = availableSignals.find((s) => s.key === sigKey);
        const arr = pts.map((p) => {
          let y = 0;
          if (sigKey.startsWith('db:')) y = p.nodeGainDb[sigKey.slice(3)] ?? 0;
          else if (sigKey.startsWith('mag:')) y = p.nodeMagnitudes[sigKey.slice(4)] ?? 0;
          else if (sigKey.startsWith('phase:')) y = p.nodePhasesDeg[sigKey.slice(6)] ?? 0;
          if (y < yMin) yMin = y;
          if (y > yMax) yMax = y;
          return { x: p.frequency, y };
        });
        return {
          key: sigKey,
          label: meta?.label || sigKey,
          kind: meta?.kind || 'dB',
          color: TRACE_COLORS[sIdx % TRACE_COLORS.length],
          points: arr,
        };
      });

      if (!Number.isFinite(yMin) || yMin === yMax) {
        yMin = -10;
        yMax = 5;
      }
      const mid = (yMin + yMax) / 2;
      const halfSpan = ((yMax - yMin) / 2) * 1.15 / yScale;
      return {
        isLogX: true,
        xMin: fMin,
        xMax: fMax,
        yMin: mid - halfSpan,
        yMax: mid + halfSpan,
        series,
      };
    }

    return null;
  }, [simResult, activeSignals, availableSignals, xZoom, xOffset, yScale]);

  const spiceText = useMemo(() => exportSpiceNetlist(document, simConfig), [document, simConfig]);
  const errorCount = diagnostics.filter((d) => d.severity === 'error').length;
  const warnCount = diagnostics.filter((d) => d.severity === 'warning').length;

  const formatMetric = (val: number, kind: string) => {
    if (kind === 'V') return formatVoltage(val);
    if (kind === 'I') return formatCurrent(val);
    if (kind === 'P') return formatPower(val);
    if (kind === 'dB') return `${val.toFixed(2)} dB`;
    if (kind === 'deg') return `${val.toFixed(1)}°`;
    return val.toFixed(3);
  };

  return (
    <section
      className={`no-print border-t border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0D111A] flex flex-col transition-all ${
        isOpen ? 'h-60' : 'h-9'
      }`}
    >
      {/* Header Bar */}
      <div className="h-9 shrink-0 px-3 flex items-center justify-between border-b border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/50">
        <div className="flex items-center gap-4 text-xs">
          <button
            onClick={() => {
              onTabChange('waveforms');
              if (!isOpen) onToggleOpen();
            }}
            className={`py-2 font-medium border-b-2 transition-colors cursor-pointer whitespace-nowrap ${
              activeTab === 'waveforms'
                ? 'border-cyan-500 text-cyan-600 dark:text-cyan-400'
                : 'border-transparent text-slate-500 hover:text-slate-800 dark:hover:text-slate-200'
            }`}
          >
            Waveforms & Scope
          </button>
          <button
            onClick={() => {
              onTabChange('diagnostics');
              if (!isOpen) onToggleOpen();
            }}
            className={`py-2 font-medium border-b-2 transition-colors flex items-center gap-1.5 cursor-pointer whitespace-nowrap ${
              activeTab === 'diagnostics'
                ? 'border-cyan-500 text-cyan-600 dark:text-cyan-400'
                : 'border-transparent text-slate-500 hover:text-slate-800 dark:hover:text-slate-200'
            }`}
          >
            <span>Diagnostics</span>
            {(errorCount > 0 || warnCount > 0) && (
              <span className={`font-mono text-[11px] ${errorCount > 0 ? 'text-rose-500' : 'text-amber-500'}`}>
                ({errorCount + warnCount})
              </span>
            )}
          </button>
          <button
            onClick={() => {
              onTabChange('spice');
              if (!isOpen) onToggleOpen();
            }}
            className={`py-2 font-medium border-b-2 transition-colors cursor-pointer whitespace-nowrap ${
              activeTab === 'spice'
                ? 'border-cyan-500 text-cyan-600 dark:text-cyan-400'
                : 'border-transparent text-slate-500 hover:text-slate-800 dark:hover:text-slate-200'
            }`}
          >
            SPICE Netlist
          </button>
          <button
            onClick={() => {
              onTabChange('logs');
              if (!isOpen) onToggleOpen();
            }}
            className={`py-2 font-medium border-b-2 transition-colors cursor-pointer whitespace-nowrap ${
              activeTab === 'logs'
                ? 'border-cyan-500 text-cyan-600 dark:text-cyan-400'
                : 'border-transparent text-slate-500 hover:text-slate-800 dark:hover:text-slate-200'
            }`}
          >
            Simulation Log
          </button>
        </div>

        <button
          onClick={onToggleOpen}
          className="p-1 rounded text-slate-500 hover:text-slate-800 dark:hover:text-slate-200 cursor-pointer"
          title={isOpen ? 'Collapse Panel' : 'Expand Panel'}
        >
          {isOpen ? <ChevronDown className="w-4 h-4" /> : <ChevronUp className="w-4 h-4" />}
        </button>
      </div>

      {/* Body Content */}
      {isOpen && (
        <div className="flex-1 overflow-hidden flex">
          {/* ======================== WAVEFORMS VIEWER ======================== */}
          {activeTab === 'waveforms' && (
            <div className="flex-1 flex overflow-hidden">
              {/* Left Signal Selector */}
              <div className="w-52 shrink-0 border-r border-slate-200 dark:border-slate-800 p-2 overflow-y-auto space-y-1.5">
                <div className="flex items-center justify-between text-[11px] font-semibold text-slate-500 dark:text-slate-400 px-1">
                  <span>Signals</span>
                  {simResult?.mode === 'ac' && (
                    <select
                      value={acMetric}
                      onChange={(e) => setAcMetric(e.target.value as 'db' | 'mag' | 'phase')}
                      className="text-[10px] font-mono rounded border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-1 py-0.5"
                    >
                      <option value="db">Gain (dB)</option>
                      <option value="mag">|V| Mag</option>
                      <option value="phase">Phase (°)</option>
                    </select>
                  )}
                </div>

                {availableSignals.length === 0 ? (
                  <p className="text-[11px] text-slate-500 px-1">
                    Run Transient or AC simulation to plot waveforms.
                  </p>
                ) : (
                  availableSignals.map((sig) => {
                    const idx = activeSignals.indexOf(sig.key);
                    const checked = idx >= 0;
                    return (
                      <button
                        key={sig.key}
                        onClick={() => toggleSignal(sig.key)}
                        className={`w-full flex items-center gap-2 px-2 py-1 rounded text-left text-[11px] font-mono transition-colors cursor-pointer ${
                          checked
                            ? 'bg-slate-100 dark:bg-slate-800 text-slate-900 dark:text-slate-100'
                            : 'text-slate-500 hover:bg-slate-50 dark:hover:bg-slate-900'
                        }`}
                      >
                        <span
                          className="w-2.5 h-2.5 rounded-xs shrink-0"
                          style={{
                            backgroundColor: checked ? TRACE_COLORS[idx % TRACE_COLORS.length] : 'transparent',
                            border: `1.5px solid ${checked ? TRACE_COLORS[idx % TRACE_COLORS.length] : '#64748b'}`,
                          }}
                        />
                        <span className="truncate">{sig.label}</span>
                      </button>
                    );
                  })
                )}
              </div>

              {/* Right Graph Canvas */}
              <div className="flex-1 flex flex-col overflow-hidden">
                {/* Graph Controls Bar */}
                <div className="h-8 px-3 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between text-[11px]">
                  <div className="flex items-center gap-2">
                    <button
                      onClick={() => setXZoom((z) => Math.min(8, z * 1.5))}
                      className="p-1 rounded hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-600 dark:text-slate-300 cursor-pointer"
                      title="Zoom X In"
                    >
                      <ZoomIn className="w-3.5 h-3.5" />
                    </button>
                    <button
                      onClick={() => setXZoom((z) => Math.max(1, z / 1.5))}
                      className="p-1 rounded hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-600 dark:text-slate-300 cursor-pointer"
                      title="Zoom X Out"
                    >
                      <ZoomOut className="w-3.5 h-3.5" />
                    </button>
                    {xZoom > 1 && (
                      <input
                        type="range"
                        min={0}
                        max={1}
                        step={0.02}
                        value={xOffset}
                        onChange={(e) => setXOffset(parseFloat(e.target.value))}
                        className="w-20 accent-cyan-500"
                        title="Pan X Window"
                      />
                    )}
                    <span className="text-slate-400">|</span>
                    <button
                      onClick={() => setYScale((s) => Math.min(5, s * 1.25))}
                      className="px-1.5 py-0.5 rounded border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                    >
                      Y+
                    </button>
                    <button
                      onClick={() => setYScale((s) => Math.max(0.25, s / 1.25))}
                      className="px-1.5 py-0.5 rounded border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                    >
                      Y−
                    </button>
                    <button
                      onClick={() => {
                        setXZoom(1);
                        setXOffset(0);
                        setYScale(1);
                      }}
                      className="p-1 rounded hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-500 cursor-pointer"
                      title="Reset Axes"
                    >
                      <RotateCcw className="w-3 h-3" />
                    </button>
                  </div>

                  {/* Export Buttons */}
                  <div className="flex items-center gap-2">
                    {chartData && (
                      <>
                        <button
                          onClick={() => {
                            if (graphSvgRef.current) {
                              exportSvgElementAsPng(
                                graphSvgRef.current,
                                `${document.name.replace(/\s+/g, '_')}_waveform.png`,
                                isDark ? '#07090E' : '#FFFFFF'
                              );
                            }
                          }}
                          className="flex items-center gap-1 px-2 py-0.5 rounded border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          <Download className="w-3 h-3" />
                          <span>PNG</span>
                        </button>
                        <button
                          onClick={() => {
                            if (simResult) {
                              exportWaveformsCsv(
                                simResult,
                                chartData.series.map((s) => ({ key: s.key, label: s.label })),
                                document.name
                              );
                            }
                          }}
                          className="flex items-center gap-1 px-2 py-0.5 rounded border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          <Download className="w-3 h-3" />
                          <span>CSV</span>
                        </button>
                      </>
                    )}
                  </div>
                </div>

                {/* SVG Plot */}
                <div className="flex-1 relative bg-slate-50 dark:bg-[#07090E]">
                  {!chartData ? (
                    <div className="absolute inset-0 flex items-center justify-center text-xs text-slate-500 dark:text-slate-400">
                      {simResult?.mode === 'dc'
                        ? 'DC Operating Point active — switch simulation mode to Transient or AC Sweep to plot time/frequency curves.'
                        : 'Run Transient or AC Simulation to inspect live waveforms.'}
                    </div>
                  ) : (
                    <WaveformPlotSvg
                      svgRef={graphSvgRef}
                      chartData={chartData}
                      isDark={isDark}
                      cursorFrac={cursorFrac}
                      onCursorMove={setCursorFrac}
                      formatMetric={formatMetric}
                    />
                  )}
                </div>
              </div>
            </div>
          )}

          {/* ======================== DIAGNOSTICS TAB ======================== */}
          {activeTab === 'diagnostics' && (
            <div className="flex-1 overflow-y-auto p-3 space-y-2">
              {diagnostics.length === 0 ? (
                <div className="p-4 rounded border border-emerald-500/30 bg-emerald-500/5 text-xs text-emerald-600 dark:text-emerald-400">
                  ● Circuit topology passed all pre-simulation checks (Ground present, no open loops or dead shorts detected).
                </div>
              ) : (
                diagnostics.map((d) => (
                  <div
                    key={d.id}
                    className={`p-3 rounded border text-xs flex items-start justify-between gap-4 ${
                      d.severity === 'error'
                        ? 'border-rose-500/40 bg-rose-500/5'
                        : d.severity === 'warning'
                          ? 'border-amber-500/40 bg-amber-500/5'
                          : 'border-cyan-500/30 bg-cyan-500/5'
                    }`}
                  >
                    <div className="flex items-start gap-2.5">
                      {d.severity === 'error' ? (
                        <AlertCircle className="w-4 h-4 text-rose-500 shrink-0 mt-0.5" />
                      ) : d.severity === 'warning' ? (
                        <AlertTriangle className="w-4 h-4 text-amber-500 shrink-0 mt-0.5" />
                      ) : (
                        <Info className="w-4 h-4 text-cyan-500 shrink-0 mt-0.5" />
                      )}
                      <div className="space-y-1">
                        <div className="font-semibold text-slate-900 dark:text-slate-100">
                          {d.title}
                        </div>
                        <div className="text-slate-600 dark:text-slate-300">
                          <span className="font-medium">What:</span> {d.whatIsWrong}
                        </div>
                        <div className="text-slate-500 dark:text-slate-400">
                          <span className="font-medium">Where:</span> {d.whereItIs} ·{' '}
                          <span className="font-medium">Fix:</span> {d.howToFix}
                        </div>
                      </div>
                    </div>

                    <div className="flex items-center gap-2 shrink-0">
                      {d.componentIds && d.componentIds[0] && (
                        <button
                          onClick={() => onHighlightComponent(d.componentIds![0])}
                          className="px-2.5 py-1 rounded border border-slate-300 dark:border-slate-700 text-[11px] font-medium hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          Locate
                        </button>
                      )}
                      {d.quickFix === 'add_ground' && (
                        <button
                          onClick={onAutoAddGround}
                          className="px-2.5 py-1 rounded bg-cyan-600 hover:bg-cyan-500 text-white text-[11px] font-medium cursor-pointer"
                        >
                          Auto-Add GND
                        </button>
                      )}
                    </div>
                  </div>
                ))
              )}
            </div>
          )}

          {/* ======================== SPICE NETLIST TAB ======================== */}
          {activeTab === 'spice' && (
            <div className="flex-1 flex flex-col p-3 overflow-hidden">
              <div className="flex items-center justify-between mb-2">
                <span className="text-xs font-medium text-slate-600 dark:text-slate-300">
                  Generated SPICE-Compatible Netlist
                </span>
                <div className="flex gap-2">
                  <button
                    onClick={() => navigator.clipboard?.writeText(spiceText)}
                    className="px-2.5 py-1 rounded border border-slate-300 dark:border-slate-700 text-[11px] font-medium hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                  >
                    Copy
                  </button>
                  <button
                    onClick={onOpenSpiceModal}
                    className="px-2.5 py-1 rounded bg-cyan-600 hover:bg-cyan-500 text-white text-[11px] font-medium cursor-pointer"
                  >
                    Import SPICE
                  </button>
                </div>
              </div>
              <pre className="flex-1 p-2.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#07090E] text-[11px] font-mono text-slate-700 dark:text-slate-300 overflow-auto">
                {spiceText}
              </pre>
            </div>
          )}

          {/* ======================== LOGS TAB ======================== */}
          {activeTab === 'logs' && (
            <div className="flex-1 overflow-y-auto p-3 font-mono text-[11px] space-y-1 text-slate-600 dark:text-slate-300">
              {logs.length === 0 ? (
                <div className="text-slate-400">No solver activity recorded yet.</div>
              ) : (
                logs.map((entry, idx) => (
                  <div key={idx} className="border-b border-slate-200/50 dark:border-slate-800/50 pb-1">
                    {entry}
                  </div>
                ))
              )}
            </div>
          )}
        </div>
      )}
    </section>
  );
};

interface PlotProps {
  svgRef: React.RefObject<SVGSVGElement | null>;
  chartData: {
    isLogX: boolean;
    xMin: number;
    xMax: number;
    yMin: number;
    yMax: number;
    series: Array<{
      key: string;
      label: string;
      kind: string;
      color: string;
      points: Array<{ x: number; y: number }>;
    }>;
  };
  isDark: boolean;
  cursorFrac: number | null;
  onCursorMove: (f: number | null) => void;
  formatMetric: (val: number, kind: string) => string;
}

const WaveformPlotSvg: React.FC<PlotProps> = ({
  svgRef,
  chartData,
  isDark,
  cursorFrac,
  onCursorMove,
  formatMetric,
}) => {
  const width = 820;
  const height = 165;
  const padL = 56;
  const padR = 16;
  const padT = 12;
  const padB = 24;
  const plotW = width - padL - padR;
  const plotH = height - padT - padB;

  const { isLogX, xMin, xMax, yMin, yMax, series } = chartData;

  const mapX = (x: number) => {
    if (isLogX) {
      const lMin = Math.log10(Math.max(1e-3, xMin));
      const lMax = Math.log10(Math.max(1e-2, xMax));
      const lx = Math.log10(Math.max(1e-3, x));
      return padL + ((lx - lMin) / Math.max(1e-6, lMax - lMin)) * plotW;
    }
    return padL + ((x - xMin) / Math.max(1e-12, xMax - xMin)) * plotW;
  };

  const mapY = (y: number) => {
    return padT + plotH - ((y - yMin) / Math.max(1e-12, yMax - yMin)) * plotH;
  };

  const gridStroke = isDark ? 'rgba(148,163,184,0.14)' : 'rgba(15,23,42,0.12)';
  const labelFill = isDark ? '#94a3b8' : '#475569';

  const cursorX = cursorFrac !== null ? padL + cursorFrac * plotW : null;
  const cursorSamples = useMemo(() => {
    if (cursorFrac === null || series.length === 0) return null;
    const pts = series[0].points;
    const idx = Math.min(pts.length - 1, Math.max(0, Math.round(cursorFrac * (pts.length - 1))));
    const xVal = pts[idx].x;
    return {
      xVal,
      values: series.map((s) => ({
        label: s.label,
        color: s.color,
        kind: s.kind,
        y: s.points[idx]?.y ?? 0,
      })),
    };
  }, [cursorFrac, series]);

  return (
    <div className="w-full h-full relative">
      <svg
        ref={svgRef}
        viewBox={`0 0 ${width} ${height}`}
        preserveAspectRatio="none"
        className="w-full h-full block"
        onMouseMove={(e) => {
          const rect = e.currentTarget.getBoundingClientRect();
          const frac = (e.clientX - rect.left) / rect.width;
          const mapped = Math.max(0, Math.min(1, (frac * width - padL) / plotW));
          onCursorMove(mapped);
        }}
        onMouseLeave={() => onCursorMove(null)}
      >
        {/* Horizontal grid lines */}
        {[0, 0.25, 0.5, 0.75, 1].map((f) => {
          const yPx = padT + f * plotH;
          const yVal = yMax - f * (yMax - yMin);
          return (
            <g key={f}>
              <line x1={padL} y1={yPx} x2={padL + plotW} y2={yPx} stroke={gridStroke} strokeDasharray="3 3" />
              <text x={padL - 6} y={yPx + 3} textAnchor="end" fontSize={9} fill={labelFill} className="font-mono">
                {yVal.toFixed(Math.abs(yVal) >= 10 ? 1 : 2)}
              </text>
            </g>
          );
        })}

        {/* Vertical grid lines */}
        {[0, 0.25, 0.5, 0.75, 1].map((f) => {
          const xPx = padL + f * plotW;
          const xVal = isLogX
            ? xMin * Math.pow(xMax / xMin, f)
            : xMin + f * (xMax - xMin);
          return (
            <g key={f}>
              <line x1={xPx} y1={padT} x2={xPx} y2={padT + plotH} stroke={gridStroke} strokeDasharray="3 3" />
              <text x={xPx} y={height - 6} textAnchor="middle" fontSize={9} fill={labelFill} className="font-mono">
                {isLogX ? formatFrequency(xVal) : formatTime(xVal)}
              </text>
            </g>
          );
        })}

        {/* Zero line if visible */}
        {yMin < 0 && yMax > 0 && (
          <line
            x1={padL}
            y1={mapY(0)}
            x2={padL + plotW}
            y2={mapY(0)}
            stroke={isDark ? 'rgba(255,255,255,0.2)' : 'rgba(0,0,0,0.2)'}
          />
        )}

        {/* Waveform Traces */}
        {series.map((s) => {
          const d = s.points
            .map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${mapX(p.x).toFixed(1)} ${mapY(p.y).toFixed(1)}`)
            .join(' ');
          return (
            <path
              key={s.key}
              d={d}
              fill="none"
              stroke={s.color}
              strokeWidth={1.8}
              strokeLinejoin="round"
            />
          );
        })}

        {/* Interactive Cursor */}
        {cursorX !== null && (
          <line
            x1={cursorX}
            y1={padT}
            x2={cursorX}
            y2={padT + plotH}
            stroke="#06b6d4"
            strokeWidth={1}
            strokeDasharray="3 2"
          />
        )}
      </svg>

      {/* Cursor Readout HUD */}
      {cursorSamples && (
        <div className="pointer-events-none absolute top-2 right-3 px-2.5 py-1.5 rounded bg-white/95 dark:bg-slate-900/95 border border-slate-200 dark:border-slate-700 text-[10px] font-mono space-y-0.5 shadow-sm">
          <div className="text-slate-500 dark:text-slate-400">
            {isLogX ? `f = ${formatFrequency(cursorSamples.xVal)}` : `t = ${formatTime(cursorSamples.xVal)}`}
          </div>
          {cursorSamples.values.map((v, i) => (
            <div key={i} className="flex items-center gap-2">
              <span className="w-2 h-2 rounded-xs" style={{ backgroundColor: v.color }} />
              <span className="text-slate-700 dark:text-slate-200">{v.label}:</span>
              <span className="font-semibold" style={{ color: v.color }}>
                {formatMetric(v.y, v.kind)}
              </span>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

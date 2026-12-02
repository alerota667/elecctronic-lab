import React, { useState } from 'react';
import {
  BookOpen,
  FlipHorizontal2,
  FlipVertical2,
  RotateCw,
  Sliders,
  Trash2,
} from 'lucide-react';
import { COMPONENT_DEFINITIONS } from '../data/componentCatalog';
import {
  CircuitComponent,
  LearningExample,
  SimulationResult,
} from '../types/circuit';
import {
  formatCurrent,
  formatPower,
  formatResistance,
  formatVoltage,
} from '../utils/units';

interface Props {
  selectedComponents: CircuitComponent[];
  simResult: SimulationResult | null;
  activeExample: LearningExample | null;
  highlightedId: string | null;
  highlightedNodeId: string | null;
  onHighlightComponent: (id: string | null) => void;
  onHighlightNode: (nodeId: string | null) => void;
  onUpdateComponent: (
    id: string,
    patch: Partial<CircuitComponent>
  ) => void;
  onRotateComponent: (id: string) => void;
  onFlipComponent: (id: string, axis: 'x' | 'y') => void;
  onDeleteComponent: (id: string) => void;
}

export const RightInspectorPanel: React.FC<Props> = ({
  selectedComponents,
  simResult,
  activeExample,
  highlightedId,
  highlightedNodeId,
  onHighlightComponent,
  onHighlightNode,
  onUpdateComponent,
  onRotateComponent,
  onFlipComponent,
  onDeleteComponent,
}) => {
  const [rightMode, setRightMode] = useState<'properties' | 'analysis' | 'guide'>('properties');
  const [analysisTab, setAnalysisTab] = useState<'overview' | 'components' | 'nodes'>('overview');
  const [diffNodeA, setDiffNodeA] = useState<string>('N1');
  const [diffNodeB, setDiffNodeB] = useState<string>('0');

  const selected = selectedComponents.length === 1 ? selectedComponents[0] : null;
  const def = selected ? COMPONENT_DEFINITIONS[selected.type] : null;
  const compResult = selected && simResult?.converged ? simResult.componentResults[selected.id] : null;

  const nodeList = simResult?.converged ? Object.values(simResult.nodeResults) : [];
  const vNodeA = simResult?.nodeResults[diffNodeA]?.voltage ?? 0;
  const vNodeB = simResult?.nodeResults[diffNodeB]?.voltage ?? 0;

  return (
    <aside className="no-print w-80 shrink-0 flex flex-col border-l border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0D111A] h-full overflow-hidden">
      {/* Top Panel Mode Switcher */}
      <div className="p-2 border-b border-slate-200 dark:border-slate-800">
        <div className="grid grid-cols-3 gap-1 p-1 rounded-lg bg-slate-100 dark:bg-slate-900">
          <button
            onClick={() => setRightMode('properties')}
            className={`px-2 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
              rightMode === 'properties'
                ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-cyan-400 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Properties
          </button>
          <button
            onClick={() => setRightMode('analysis')}
            className={`px-2 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
              rightMode === 'analysis'
                ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-cyan-400 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Analysis
          </button>
          <button
            onClick={() => setRightMode('guide')}
            className={`px-2 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
              rightMode === 'guide'
                ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-cyan-400 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Guide
          </button>
        </div>
      </div>

      {/* ======================== PROPERTIES INSPECTOR ======================== */}
      {rightMode === 'properties' && (
        <div className="flex-1 overflow-y-auto p-3.5 space-y-4">
          {!selected || !def ? (
            <div className="py-10 text-center space-y-2">
              <Sliders className="w-6 h-6 mx-auto text-slate-400" />
              <div className="text-xs font-medium text-slate-700 dark:text-slate-200">
                {selectedComponents.length > 1
                  ? `${selectedComponents.length} Components Selected`
                  : 'No Component Selected'}
              </div>
              <p className="text-[11px] text-slate-500 dark:text-slate-400 max-w-[220px] mx-auto">
                Click any component on the canvas to inspect and edit its electrical parameters.
              </p>
            </div>
          ) : (
            <>
              {/* Component Header */}
              <div className="pb-3 border-b border-slate-200 dark:border-slate-800">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                      {def.name}
                    </div>
                    <p className="text-[11px] text-slate-500 dark:text-slate-400 mt-0.5 leading-relaxed">
                      {def.description}
                    </p>
                  </div>
                </div>

                {/* Transform & Delete Actions */}
                <div className="mt-3 flex items-center gap-1.5">
                  <button
                    onClick={() => onRotateComponent(selected.id)}
                    className="flex-1 flex items-center justify-center gap-1 px-2 py-1.5 rounded border border-slate-200 dark:border-slate-700 text-xs text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                    title="Rotate 90°"
                  >
                    <RotateCw className="w-3.5 h-3.5" />
                    <span>Rotate</span>
                  </button>
                  <button
                    onClick={() => onFlipComponent(selected.id, 'x')}
                    className="p-1.5 rounded border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                    title="Flip Horizontal"
                  >
                    <FlipHorizontal2 className="w-3.5 h-3.5" />
                  </button>
                  <button
                    onClick={() => onFlipComponent(selected.id, 'y')}
                    className="p-1.5 rounded border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                    title="Flip Vertical"
                  >
                    <FlipVertical2 className="w-3.5 h-3.5" />
                  </button>
                  <button
                    onClick={() => onDeleteComponent(selected.id)}
                    className="p-1.5 rounded border border-rose-500/30 text-rose-500 hover:bg-rose-500/10 cursor-pointer"
                    title="Delete"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>

              {/* Reference Designator */}
              <div>
                <label className="block text-[11px] font-medium text-slate-500 dark:text-slate-400 mb-1">
                  Component Reference Name
                </label>
                <input
                  type="text"
                  value={selected.refName}
                  onChange={(e) => onUpdateComponent(selected.id, { refName: e.target.value })}
                  className="w-full px-2.5 py-1.5 text-xs font-mono rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900 text-slate-900 dark:text-slate-100 focus:outline-none focus:border-cyan-500"
                />
              </div>

              {/* Dynamic Electrical Parameters */}
              <div className="space-y-3">
                {def.properties.map((prop) => {
                  const val = selected.properties[prop.key] ?? prop.defaultValue;
                  const unit = selected.units?.[prop.key] ?? prop.defaultUnit ?? '';

                  if (prop.type === 'boolean') {
                    return (
                      <div key={prop.key} className="flex items-center justify-between py-1">
                        <span className="text-xs font-medium text-slate-700 dark:text-slate-200">
                          {prop.label}
                        </span>
                        <button
                          onClick={() =>
                            onUpdateComponent(selected.id, {
                              properties: { ...selected.properties, [prop.key]: !Boolean(val) },
                            })
                          }
                          className={`px-3 py-1 rounded text-xs font-medium transition-colors cursor-pointer ${
                            Boolean(val)
                              ? 'bg-emerald-500/20 text-emerald-600 dark:text-emerald-300 border border-emerald-500/40'
                              : 'bg-slate-200 dark:bg-slate-800 text-slate-600 dark:text-slate-400 border border-slate-300 dark:border-slate-700'
                          }`}
                        >
                          {Boolean(val) ? 'Enabled / Closed' : 'Disabled / Open'}
                        </button>
                      </div>
                    );
                  }

                  if (prop.type === 'select') {
                    return (
                      <div key={prop.key}>
                        <label className="block text-[11px] font-medium text-slate-500 dark:text-slate-400 mb-1">
                          {prop.label}
                        </label>
                        <select
                          value={String(val)}
                          onChange={(e) =>
                            onUpdateComponent(selected.id, {
                              properties: { ...selected.properties, [prop.key]: e.target.value },
                            })
                          }
                          className="w-full px-2.5 py-1.5 text-xs rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900 text-slate-900 dark:text-slate-100 focus:outline-none focus:border-cyan-500"
                        >
                          {prop.options?.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                              {opt.label}
                            </option>
                          ))}
                        </select>
                      </div>
                    );
                  }

                  if (prop.type === 'slider') {
                    return (
                      <div key={prop.key}>
                        <div className="flex items-center justify-between text-[11px] mb-1">
                          <span className="font-medium text-slate-500 dark:text-slate-400">{prop.label}</span>
                          <span className="font-mono font-semibold text-cyan-600 dark:text-cyan-400">{String(val)}</span>
                        </div>
                        <input
                          type="range"
                          min={prop.min ?? 0}
                          max={prop.max ?? 100}
                          step={prop.step ?? 1}
                          value={Number(val)}
                          onChange={(e) =>
                            onUpdateComponent(selected.id, {
                              properties: { ...selected.properties, [prop.key]: parseFloat(e.target.value) },
                            })
                          }
                          className="w-full accent-cyan-500 cursor-pointer"
                        />
                      </div>
                    );
                  }

                  return (
                    <div key={prop.key}>
                      <label className="block text-[11px] font-medium text-slate-500 dark:text-slate-400 mb-1">
                        {prop.label}
                      </label>
                      <div className="flex gap-1.5">
                        <input
                          type="number"
                          step={prop.step ?? 'any'}
                          min={prop.min}
                          max={prop.max}
                          value={Number(val)}
                          onChange={(e) => {
                            const parsed = parseFloat(e.target.value);
                            onUpdateComponent(selected.id, {
                              properties: {
                                ...selected.properties,
                                [prop.key]: Number.isNaN(parsed) ? 0 : parsed,
                              },
                            });
                          }}
                          className="flex-1 px-2.5 py-1.5 text-xs font-mono rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900 text-slate-900 dark:text-slate-100 focus:outline-none focus:border-cyan-500"
                        />
                        {prop.unitOptions && (
                          <select
                            value={unit}
                            onChange={(e) =>
                              onUpdateComponent(selected.id, {
                                units: { ...(selected.units || {}), [prop.key]: e.target.value },
                              })
                            }
                            className="w-16 px-1.5 py-1.5 text-xs font-mono rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900 text-slate-800 dark:text-slate-200 focus:outline-none focus:border-cyan-500"
                          >
                            {prop.unitOptions.map((u) => (
                              <option key={u.label} value={u.label}>
                                {u.label}
                              </option>
                            ))}
                          </select>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>

              {/* Live Measured Telemetry for Selected Component */}
              {compResult && (
                <div className="pt-3 border-t border-slate-200 dark:border-slate-800 space-y-2">
                  <div className="text-[11px] font-semibold text-slate-500 dark:text-slate-400">
                    Measured Operating Point
                  </div>
                  <div className="grid grid-cols-3 gap-2 text-center">
                    <div className="p-2 rounded bg-slate-50 dark:bg-slate-900/70 border border-slate-200 dark:border-slate-800">
                      <div className="text-[10px] text-slate-400">Voltage</div>
                      <div className="text-xs font-mono font-semibold text-cyan-600 dark:text-cyan-400 mt-0.5">
                        {formatVoltage(compResult.voltage)}
                      </div>
                    </div>
                    <div className="p-2 rounded bg-slate-50 dark:bg-slate-900/70 border border-slate-200 dark:border-slate-800">
                      <div className="text-[10px] text-slate-400">Current</div>
                      <div className="text-xs font-mono font-semibold text-amber-600 dark:text-amber-400 mt-0.5">
                        {formatCurrent(compResult.current)}
                      </div>
                    </div>
                    <div className="p-2 rounded bg-slate-50 dark:bg-slate-900/70 border border-slate-200 dark:border-slate-800">
                      <div className="text-[10px] text-slate-400">Power</div>
                      <div className="text-xs font-mono font-semibold text-emerald-600 dark:text-emerald-400 mt-0.5">
                        {formatPower(Math.abs(compResult.power))}
                      </div>
                    </div>
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      )}

      {/* ======================== DETAILED ANALYSIS PANEL ======================== */}
      {rightMode === 'analysis' && (
        <div className="flex-1 flex flex-col overflow-hidden">
          {/* Sub-tabs */}
          <div className="px-3 pt-2.5 pb-2 border-b border-slate-200 dark:border-slate-800 flex gap-3 text-xs">
            <button
              onClick={() => setAnalysisTab('overview')}
              className={`pb-1 font-medium border-b-2 transition-colors cursor-pointer ${
                analysisTab === 'overview'
                  ? 'border-cyan-500 text-cyan-600 dark:text-cyan-400'
                  : 'border-transparent text-slate-500 hover:text-slate-800 dark:hover:text-slate-200'
              }`}
            >
              Overview
            </button>
            <button
              onClick={() => setAnalysisTab('components')}
              className={`pb-1 font-medium border-b-2 transition-colors cursor-pointer ${
                analysisTab === 'components'
                  ? 'border-cyan-500 text-cyan-600 dark:text-cyan-400'
                  : 'border-transparent text-slate-500 hover:text-slate-800 dark:hover:text-slate-200'
              }`}
            >
              Components
            </button>
            <button
              onClick={() => setAnalysisTab('nodes')}
              className={`pb-1 font-medium border-b-2 transition-colors cursor-pointer ${
                analysisTab === 'nodes'
                  ? 'border-cyan-500 text-cyan-600 dark:text-cyan-400'
                  : 'border-transparent text-slate-500 hover:text-slate-800 dark:hover:text-slate-200'
              }`}
            >
              Nodes
            </button>
          </div>

          <div className="flex-1 overflow-y-auto p-3">
            {!simResult || !simResult.converged ? (
              <div className="py-10 text-center text-xs text-slate-500 dark:text-slate-400">
                Click <span className="font-semibold text-cyan-500">Run Simulation</span> to calculate live circuit values.
              </div>
            ) : analysisTab === 'overview' ? (
              <div className="space-y-3">
                <div className="grid grid-cols-2 gap-2">
                  <div className="p-2.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/50">
                    <div className="text-[11px] text-slate-500 dark:text-slate-400">Total Source Voltage</div>
                    <div className="text-sm font-mono font-semibold text-slate-900 dark:text-slate-100 mt-0.5">
                      {formatVoltage(simResult.overview.totalSourceVoltage)}
                    </div>
                  </div>
                  <div className="p-2.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/50">
                    <div className="text-[11px] text-slate-500 dark:text-slate-400">Total Current</div>
                    <div className="text-sm font-mono font-semibold text-amber-600 dark:text-amber-400 mt-0.5">
                      {formatCurrent(simResult.overview.totalSourceCurrent)}
                    </div>
                  </div>
                  <div className="p-2.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/50">
                    <div className="text-[11px] text-slate-500 dark:text-slate-400">Equivalent R_eq</div>
                    <div className="text-sm font-mono font-semibold text-cyan-600 dark:text-cyan-400 mt-0.5">
                      {simResult.overview.equivalentResistance !== null
                        ? formatResistance(simResult.overview.equivalentResistance)
                        : 'N/A'}
                    </div>
                  </div>
                  <div className="p-2.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/50">
                    <div className="text-[11px] text-slate-500 dark:text-slate-400">Total Power</div>
                    <div className="text-sm font-mono font-semibold text-emerald-600 dark:text-emerald-400 mt-0.5">
                      {formatPower(simResult.overview.totalPowerDissipated)}
                    </div>
                  </div>
                </div>

                <div className="p-3 rounded border border-slate-200 dark:border-slate-800 space-y-2 text-xs">
                  <div className="flex justify-between">
                    <span className="text-slate-500 dark:text-slate-400">Simulation Status</span>
                    <span className="font-medium text-emerald-600 dark:text-emerald-400">
                      ● Converged ({simResult.iterations} iter)
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-500 dark:text-slate-400">Detected Topology</span>
                    <span className="font-medium text-slate-800 dark:text-slate-200">
                      {simResult.overview.topologyHint}
                    </span>
                  </div>
                  {simResult.overview.seriesResistance !== null && (
                    <div className="flex justify-between">
                      <span className="text-slate-500 dark:text-slate-400">Sum Series R</span>
                      <span className="font-mono text-slate-800 dark:text-slate-200">
                        {formatResistance(simResult.overview.seriesResistance)}
                      </span>
                    </div>
                  )}
                  {simResult.overview.parallelResistance !== null && (
                    <div className="flex justify-between">
                      <span className="text-slate-500 dark:text-slate-400">Parallel Combo R</span>
                      <span className="font-mono text-slate-800 dark:text-slate-200">
                        {formatResistance(simResult.overview.parallelResistance)}
                      </span>
                    </div>
                  )}
                  <div className="flex justify-between">
                    <span className="text-slate-500 dark:text-slate-400">Components / Nodes</span>
                    <span className="font-mono text-slate-800 dark:text-slate-200">
                      {simResult.overview.componentCount} / {simResult.overview.nodeCount}
                    </span>
                  </div>
                </div>
              </div>
            ) : analysisTab === 'components' ? (
              <div className="space-y-1.5">
                <p className="text-[11px] text-slate-500 dark:text-slate-400 mb-2">
                  Click any row to highlight the component on the schematic.
                </p>
                <div className="overflow-x-auto border border-slate-200 dark:border-slate-800 rounded">
                  <table className="w-full text-[11px] text-left">
                    <thead className="bg-slate-100 dark:bg-slate-900 text-slate-600 dark:text-slate-300">
                      <tr>
                        <th className="py-1.5 px-2 font-semibold">Part</th>
                        <th className="py-1.5 px-1.5 font-semibold">Value</th>
                        <th className="py-1.5 px-1.5 font-semibold text-right">V</th>
                        <th className="py-1.5 px-1.5 font-semibold text-right">I</th>
                        <th className="py-1.5 px-2 font-semibold text-right">P</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200 dark:divide-slate-800 font-mono">
                      {Object.values(simResult.componentResults).map((cr) => {
                        const isHi = highlightedId === cr.componentId;
                        return (
                          <tr
                            key={cr.componentId}
                            onClick={() =>
                              onHighlightComponent(isHi ? null : cr.componentId)
                            }
                            className={`cursor-pointer transition-colors ${
                              isHi
                                ? 'bg-amber-500/15 text-amber-600 dark:text-amber-300'
                                : 'hover:bg-slate-50 dark:hover:bg-slate-900/60'
                            }`}
                          >
                            <td className="py-1.5 px-2 font-sans font-semibold">{cr.refName}</td>
                            <td className="py-1.5 px-1.5 truncate max-w-[68px]">{cr.displayValue}</td>
                            <td className="py-1.5 px-1.5 text-right">{formatVoltage(cr.voltage)}</td>
                            <td className="py-1.5 px-1.5 text-right">{formatCurrent(cr.current)}</td>
                            <td className="py-1.5 px-2 text-right">{formatPower(Math.abs(cr.power))}</td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              </div>
            ) : (
              <div className="space-y-3">
                {/* Node Voltage Difference Calculator */}
                <div className="p-2.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/40 space-y-2">
                  <div className="text-[11px] font-semibold text-slate-700 dark:text-slate-200">
                    Node Voltage Difference (V_A − V_B)
                  </div>
                  <div className="flex items-center gap-1.5">
                    <select
                      value={diffNodeA}
                      onChange={(e) => setDiffNodeA(e.target.value)}
                      className="flex-1 px-2 py-1 text-xs font-mono rounded border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900"
                    >
                      {nodeList.map((n) => (
                        <option key={n.nodeId} value={n.nodeId}>
                          {n.nodeId === '0' ? 'GND (0)' : n.nodeId}
                        </option>
                      ))}
                    </select>
                    <span className="text-xs text-slate-400">−</span>
                    <select
                      value={diffNodeB}
                      onChange={(e) => setDiffNodeB(e.target.value)}
                      className="flex-1 px-2 py-1 text-xs font-mono rounded border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900"
                    >
                      {nodeList.map((n) => (
                        <option key={n.nodeId} value={n.nodeId}>
                          {n.nodeId === '0' ? 'GND (0)' : n.nodeId}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="text-xs font-mono font-semibold text-cyan-600 dark:text-cyan-400">
                    ΔV = {formatVoltage(vNodeA - vNodeB)}
                  </div>
                </div>

                <div className="space-y-1.5">
                  {nodeList.map((nr) => {
                    const isHi = highlightedNodeId === nr.nodeId;
                    return (
                      <button
                        key={nr.nodeId}
                        onClick={() => onHighlightNode(isHi ? null : nr.nodeId)}
                        className={`w-full text-left p-2 rounded border transition-colors cursor-pointer ${
                          isHi
                            ? 'border-amber-500 bg-amber-500/10'
                            : 'border-slate-200 dark:border-slate-800 hover:border-cyan-500/50'
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <span className="text-xs font-mono font-semibold text-slate-800 dark:text-slate-100">
                            {nr.nodeId === '0' ? 'Node 0 (GND)' : `Node ${nr.nodeId}`}
                          </span>
                          <span className="text-xs font-mono font-semibold text-cyan-600 dark:text-cyan-400">
                            {formatVoltage(nr.voltage)}
                          </span>
                        </div>
                        <div className="text-[11px] text-slate-500 dark:text-slate-400 mt-1 truncate">
                          Connected: {nr.connectedRefs.join(', ') || 'None'}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* ======================== LEARNING GUIDE TAB ======================== */}
      {rightMode === 'guide' && (
        <div className="flex-1 overflow-y-auto p-3.5 space-y-4">
          {!activeExample ? (
            <div className="py-10 text-center space-y-2">
              <BookOpen className="w-6 h-6 mx-auto text-slate-400" />
              <div className="text-xs font-medium text-slate-700 dark:text-slate-200">
                No Active Lesson
              </div>
              <p className="text-[11px] text-slate-500 dark:text-slate-400">
                Open the <span className="font-semibold">Learn (14)</span> tab on the left sidebar to load an interactive lesson.
              </p>
            </div>
          ) : (
            <>
              <div>
                <div className="text-[11px] text-cyan-600 dark:text-cyan-400 font-medium">
                  Lesson {activeExample.number} · {activeExample.category}
                </div>
                <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100 mt-0.5">
                  {activeExample.title}
                </h3>
                <p className="text-xs text-slate-600 dark:text-slate-300 mt-1.5 leading-relaxed">
                  {activeExample.summary}
                </p>
              </div>

              <div className="space-y-1.5">
                <div className="text-xs font-semibold text-slate-800 dark:text-slate-100">
                  How It Works
                </div>
                <ol className="space-y-1.5 text-xs text-slate-600 dark:text-slate-300 list-decimal pl-4">
                  {activeExample.howItWorks.map((step, i) => (
                    <li key={i} className="leading-relaxed">
                      {step}
                    </li>
                  ))}
                </ol>
              </div>

              <div className="p-2.5 rounded border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/50 space-y-1">
                <div className="text-[11px] font-semibold text-amber-600 dark:text-amber-400">
                  Current Flow Path
                </div>
                <p className="text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
                  {activeExample.currentFlow}
                </p>
              </div>

              <div className="space-y-2">
                <div className="text-xs font-semibold text-slate-800 dark:text-slate-100">
                  Key Equations
                </div>
                {activeExample.keyFormulas.map((kf, i) => (
                  <div
                    key={i}
                    className="p-2 rounded border border-slate-200 dark:border-slate-800 space-y-0.5"
                  >
                    <div className="text-[11px] text-slate-500 dark:text-slate-400">{kf.name}</div>
                    <div className="text-xs font-mono font-semibold text-cyan-600 dark:text-cyan-400">
                      {kf.formula}
                    </div>
                    <div className="text-[11px] text-slate-600 dark:text-slate-300">{kf.note}</div>
                  </div>
                ))}
              </div>

              <div className="space-y-1.5">
                <div className="text-xs font-semibold text-slate-800 dark:text-slate-100">
                  What to Observe
                </div>
                <ul className="space-y-1 text-xs text-slate-600 dark:text-slate-300 list-disc pl-4">
                  {activeExample.expectedObservations.map((obs, i) => (
                    <li key={i}>{obs}</li>
                  ))}
                </ul>
              </div>
            </>
          )}
        </div>
      )}
    </aside>
  );
};

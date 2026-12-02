import { UnitOption } from '../types/circuit';

export const RESISTANCE_UNITS: UnitOption[] = [
  { label: 'mΩ', multiplier: 1e-3 },
  { label: 'Ω', multiplier: 1 },
  { label: 'kΩ', multiplier: 1e3 },
  { label: 'MΩ', multiplier: 1e6 },
];

export const CAPACITANCE_UNITS: UnitOption[] = [
  { label: 'pF', multiplier: 1e-12 },
  { label: 'nF', multiplier: 1e-9 },
  { label: 'µF', multiplier: 1e-6 },
  { label: 'mF', multiplier: 1e-3 },
];

export const INDUCTANCE_UNITS: UnitOption[] = [
  { label: 'µH', multiplier: 1e-6 },
  { label: 'mH', multiplier: 1e-3 },
  { label: 'H', multiplier: 1 },
];

export const VOLTAGE_UNITS: UnitOption[] = [
  { label: 'mV', multiplier: 1e-3 },
  { label: 'V', multiplier: 1 },
  { label: 'kV', multiplier: 1e3 },
];

export const CURRENT_UNITS: UnitOption[] = [
  { label: 'µA', multiplier: 1e-6 },
  { label: 'mA', multiplier: 1e-3 },
  { label: 'A', multiplier: 1 },
];

export const FREQUENCY_UNITS: UnitOption[] = [
  { label: 'Hz', multiplier: 1 },
  { label: 'kHz', multiplier: 1e3 },
  { label: 'MHz', multiplier: 1e6 },
];

export function getUnitMultiplier(unitLabel: string | undefined, unitOptions?: UnitOption[]): number {
  if (!unitLabel || !unitOptions) return 1;
  const match = unitOptions.find((u) => u.label === unitLabel);
  return match ? match.multiplier : 1;
}

export function getSIValue(
  value: number | string | boolean | undefined,
  unitLabel: string | undefined,
  unitOptions?: UnitOption[],
  fallback = 0
): number {
  const num = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(num)) return fallback;
  return num * getUnitMultiplier(unitLabel, unitOptions);
}

export function formatSI(value: number, unit: string, decimals = 2): string {
  if (!Number.isFinite(value)) return `— ${unit}`;
  const abs = Math.abs(value);
  if (abs === 0) return `0 ${unit}`;
  if (abs >= 1e9) return `${(value / 1e9).toFixed(decimals)} G${unit}`;
  if (abs >= 1e6) return `${(value / 1e6).toFixed(decimals)} M${unit}`;
  if (abs >= 1e3) return `${(value / 1e3).toFixed(decimals)} k${unit}`;
  if (abs >= 1) return `${value.toFixed(abs >= 100 ? 1 : decimals)} ${unit}`;
  if (abs >= 1e-3) return `${(value * 1e3).toFixed(decimals)} m${unit}`;
  if (abs >= 1e-6) return `${(value * 1e6).toFixed(decimals)} µ${unit}`;
  if (abs >= 1e-9) return `${(value * 1e9).toFixed(decimals)} n${unit}`;
  if (abs >= 1e-12) return `${(value * 1e12).toFixed(decimals)} p${unit}`;
  return `${value.toExponential(2)} ${unit}`;
}

export function formatVoltage(v: number): string {
  return formatSI(v, 'V', 2);
}

export function formatCurrent(a: number): string {
  return formatSI(a, 'A', 2);
}

export function formatPower(w: number): string {
  return formatSI(w, 'W', 2);
}

export function formatResistance(r: number): string {
  return formatSI(r, 'Ω', 2);
}

export function formatFrequency(f: number): string {
  return formatSI(f, 'Hz', 2);
}

export function formatTime(t: number): string {
  return formatSI(t, 's', 2);
}

export function snapToGrid(val: number, gridSize = 20): number {
  return Math.round(val / gridSize) * gridSize;
}

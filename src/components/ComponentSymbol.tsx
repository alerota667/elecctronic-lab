import React from 'react';
import { COMPONENT_DEFINITIONS } from '../data/componentCatalog';
import { CircuitComponent, ComponentResult } from '../types/circuit';
import { formatCurrent, formatResistance, formatVoltage, formatPower } from '../utils/units';

interface Props {
  component: CircuitComponent;
  result?: ComponentResult;
  isSimulating: boolean;
  isDark: boolean;
  onToggleInteractive?: (compId: string) => void;
}

const LED_COLORS: Record<string, string> = {
  red: '#ef4444',
  amber: '#f59e0b',
  green: '#10b981',
  blue: '#3b82f6',
  white: '#f8fafc',
};

export const ComponentSymbol: React.FC<Props> = ({
  component,
  result,
  isSimulating,
  isDark,
  onToggleInteractive,
}) => {
  const stroke = isDark ? '#e2e8f0' : '#0f172a';
  const mutedStroke = isDark ? '#64748b' : '#94a3b8';
  const fillPanel = isDark ? '#0f172a' : '#ffffff';
  const accentCyan = '#06b6d4';
  const accentAmber = '#f59e0b';
  const accentEmerald = '#10b981';

  const def = COMPONENT_DEFINITIONS[component.type];
  const sw = 2;

  const renderShape = () => {
    switch (component.type) {
      case 'junction':
        return <circle cx={0} cy={0} r={4.5} fill={accentCyan} stroke={fillPanel} strokeWidth={1.5} />;

      case 'ground':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={0} y1={-20} x2={0} y2={0} />
            <line x1={-14} y1={0} x2={14} y2={0} />
            <line x1={-9} y1={6} x2={9} y2={6} />
            <line x1={-4} y1={12} x2={4} y2={12} />
          </g>
        );

      case 'dc_battery': {
        const rev = component.properties.polarity === 'reversed';
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={-40} y1={0} x2={-10} y2={0} />
            <line x1={10} y1={0} x2={40} y2={0} />
            {/* Plates */}
            <line x1={-10} y1={rev ? -8 : -16} x2={-10} y2={rev ? 8 : 16} strokeWidth={rev ? 3 : 2} stroke={rev ? stroke : accentAmber} />
            <line x1={-2} y1={rev ? -16 : -8} x2={-2} y2={rev ? 16 : 8} strokeWidth={rev ? 2 : 3} />
            <line x1={4} y1={rev ? -8 : -16} x2={4} y2={rev ? 8 : 16} strokeWidth={rev ? 3 : 2} stroke={rev ? stroke : accentAmber} />
            <line x1={10} y1={rev ? -16 : -8} x2={10} y2={rev ? 16 : 8} strokeWidth={rev ? 2 : 3} />
            <text x={-19} y={-10} fontSize={10} fill={accentAmber} stroke="none" fontWeight={700}>
              {rev ? '−' : '+'}
            </text>
            <text x={15} y={-10} fontSize={10} fill={mutedStroke} stroke="none" fontWeight={700}>
              {rev ? '+' : '−'}
            </text>
          </g>
        );
      }

      case 'dc_voltage_source':
      case 'adjustable_psu': {
        const rev = component.properties.polarity === 'reversed';
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={0} y1={-40} x2={0} y2={-18} />
            <line x1={0} y1={18} x2={0} y2={40} />
            <circle
              cx={0}
              cy={0}
              r={18}
              fill={fillPanel}
              stroke={component.type === 'adjustable_psu' ? accentCyan : stroke}
            />
            <text x={0} y={rev ? 10 : -4} textAnchor="middle" fontSize={12} fill={accentAmber} stroke="none" fontWeight={700}>
              +
            </text>
            <text x={0} y={rev ? -4 : 11} textAnchor="middle" fontSize={12} fill={mutedStroke} stroke="none" fontWeight={700}>
              −
            </text>
          </g>
        );
      }

      case 'ac_voltage_source':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={0} y1={-40} x2={0} y2={-18} />
            <line x1={0} y1={18} x2={0} y2={40} />
            <circle cx={0} cy={0} r={18} fill={fillPanel} stroke={accentCyan} />
            <path
              d="M -10 0 Q -5 -10 0 0 T 10 0"
              fill="none"
              stroke={accentCyan}
              strokeWidth={2}
            />
          </g>
        );

      case 'current_source': {
        const rev = component.properties.polarity === 'reversed';
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={0} y1={-40} x2={0} y2={-18} />
            <line x1={0} y1={18} x2={0} y2={40} />
            <circle cx={0} cy={0} r={18} fill={fillPanel} stroke={accentEmerald} />
            <line x1={0} y1={10} x2={0} y2={-10} stroke={accentEmerald} />
            {rev ? (
              <path d="M -5 4 L 0 11 L 5 4" fill="none" stroke={accentEmerald} />
            ) : (
              <path d="M -5 -4 L 0 -11 L 5 -4" fill="none" stroke={accentEmerald} />
            )}
          </g>
        );
      }

      case 'resistor':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <line x1={-40} y1={0} x2={-22} y2={0} />
            <polyline
              points="-22,0 -18,-8 -11,8 -4,-8 3,8 10,-8 17,8 22,0"
              fill="none"
            />
            <line x1={22} y1={0} x2={40} y2={0} />
          </g>
        );

      case 'variable_resistor':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <line x1={-40} y1={0} x2={-22} y2={0} />
            <polyline
              points="-22,0 -18,-8 -11,8 -4,-8 3,8 10,-8 17,8 22,0"
              fill="none"
            />
            <line x1={22} y1={0} x2={40} y2={0} />
            <line x1={-12} y1={14} x2={12} y2={-14} stroke={accentCyan} />
            <polygon points="14,-16 6,-13 11,-8" fill={accentCyan} stroke="none" />
          </g>
        );

      case 'potentiometer':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <line x1={-40} y1={0} x2={-22} y2={0} />
            <polyline
              points="-22,0 -18,-8 -11,8 -4,-8 3,8 10,-8 17,8 22,0"
              fill="none"
            />
            <line x1={22} y1={0} x2={40} y2={0} />
            <line x1={0} y1={-40} x2={0} y2={-14} stroke={accentCyan} />
            <polygon points="0,-9 -4,-16 4,-16" fill={accentCyan} stroke="none" />
          </g>
        );

      case 'capacitor':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={-40} y1={0} x2={-5} y2={0} />
            <line x1={-5} y1={-14} x2={-5} y2={14} strokeWidth={2.5} />
            <line x1={5} y1={-14} x2={5} y2={14} strokeWidth={2.5} />
            <line x1={5} y1={0} x2={40} y2={0} />
          </g>
        );

      case 'polarized_capacitor':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={-40} y1={0} x2={-5} y2={0} />
            <line x1={-5} y1={-14} x2={-5} y2={14} strokeWidth={2.5} stroke={accentAmber} />
            <path d="M 8 -14 Q 2 0 8 14" fill="none" strokeWidth={2.5} />
            <line x1={5} y1={0} x2={40} y2={0} />
            <text x={-16} y={-8} fontSize={10} fill={accentAmber} stroke="none" fontWeight={700}>
              +
            </text>
          </g>
        );

      case 'inductor':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" fill="none">
            <line x1={-40} y1={0} x2={-24} y2={0} />
            <path d="M -24 0 A 6 8 0 0 1 -12 0 A 6 8 0 0 1 0 0 A 6 8 0 0 1 12 0 A 6 8 0 0 1 24 0" />
            <line x1={24} y1={0} x2={40} y2={0} />
          </g>
        );

      case 'transformer':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" fill="none">
            <line x1={-40} y1={-20} x2={-16} y2={-20} />
            <line x1={-40} y1={20} x2={-16} y2={20} />
            <path d="M -16 -20 A 6 5 0 0 1 -16 -10 A 6 5 0 0 1 -16 0 A 6 5 0 0 1 -16 10 A 6 5 0 0 1 -16 20" />
            <line x1={-2} y1={-22} x2={-2} y2={22} stroke={mutedStroke} />
            <line x1={2} y1={-22} x2={2} y2={22} stroke={mutedStroke} />
            <path d="M 16 -20 A 6 5 0 0 0 16 -10 A 6 5 0 0 0 16 0 A 6 5 0 0 0 16 10 A 6 5 0 0 0 16 20" />
            <line x1={16} y1={-20} x2={40} y2={-20} />
            <line x1={16} y1={20} x2={40} y2={20} />
          </g>
        );

      case 'diode':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <line x1={-40} y1={0} x2={-10} y2={0} />
            <polygon points="-10,-12 -10,12 10,0" fill={fillPanel} />
            <line x1={10} y1={-12} x2={10} y2={12} strokeWidth={2.5} />
            <line x1={10} y1={0} x2={40} y2={0} />
          </g>
        );

      case 'zener_diode':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <line x1={-40} y1={0} x2={-10} y2={0} />
            <polygon points="-10,-12 -10,12 10,0" fill={fillPanel} />
            <polyline points="5,-13 10,-11 10,11 15,13" fill="none" strokeWidth={2.2} />
            <line x1={10} y1={0} x2={40} y2={0} />
          </g>
        );

      case 'schottky_diode':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <line x1={-40} y1={0} x2={-10} y2={0} />
            <polygon points="-10,-12 -10,12 10,0" fill={fillPanel} />
            <polyline points="5,-12 5,-8 10,-8 10,8 15,8 15,12" fill="none" />
            <line x1={10} y1={0} x2={40} y2={0} />
          </g>
        );

      case 'led': {
        const colName = String(component.properties.color ?? 'red');
        const ledHex = LED_COLORS[colName] || '#ef4444';
        const brightness = isSimulating ? Math.min(1, result?.extra?.ledBrightness ?? 0) : 0;
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            {brightness > 0.05 && (
              <circle
                cx={0}
                cy={0}
                r={18 + brightness * 10}
                fill={ledHex}
                opacity={0.18 + brightness * 0.35}
                stroke="none"
              />
            )}
            <line x1={-40} y1={0} x2={-10} y2={0} />
            <polygon
              points="-10,-12 -10,12 10,0"
              fill={brightness > 0.05 ? ledHex : fillPanel}
              stroke={brightness > 0.05 ? ledHex : stroke}
            />
            <line x1={10} y1={-12} x2={10} y2={12} strokeWidth={2.5} />
            <line x1={10} y1={0} x2={40} y2={0} />
            {/* Light emission arrows */}
            <line x1={-2} y1={-16} x2={6} y2={-24} stroke={ledHex} strokeWidth={1.5} />
            <line x1={6} y1={-14} x2={14} y2={-22} stroke={ledHex} strokeWidth={1.5} />
          </g>
        );
      }

      case 'bridge_rectifier':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <rect x={-26} y={-28} width={52} height={56} rx={4} fill={fillPanel} />
            <line x1={-40} y1={-20} x2={-26} y2={-20} />
            <line x1={-40} y1={20} x2={-26} y2={20} />
            <line x1={26} y1={-20} x2={40} y2={-20} />
            <line x1={26} y1={20} x2={40} y2={20} />
            <polygon points="0,-16 14,0 0,16 -14,0" fill="none" stroke={accentCyan} strokeWidth={1.5} />
            <text x={-21} y={-16} fontSize={8} fill={mutedStroke} stroke="none">~</text>
            <text x={-21} y={24} fontSize={8} fill={mutedStroke} stroke="none">~</text>
            <text x={15} y={-16} fontSize={9} fill={accentAmber} stroke="none">+</text>
            <text x={16} y={24} fontSize={9} fill={mutedStroke} stroke="none">−</text>
          </g>
        );

      case 'npn_transistor':
      case 'pnp_transistor': {
        const isPnp = component.type === 'pnp_transistor';
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <circle cx={4} cy={0} r={22} fill={fillPanel} />
            <line x1={-40} y1={0} x2={-6} y2={0} />
            <line x1={-6} y1={-13} x2={-6} y2={13} strokeWidth={3} />
            <line x1={-6} y1={-6} x2={20} y2={-24} />
            <line x1={20} y1={-24} x2={20} y2={-40} />
            <line x1={-6} y1={6} x2={20} y2={24} />
            <line x1={20} y1={24} x2={20} y2={40} />
            {isPnp ? (
              <polygon points="-2,-9 4,-17 7,-9" fill={stroke} stroke="none" />
            ) : (
              <polygon points="15,20 7,19 12,12" fill={stroke} stroke="none" />
            )}
          </g>
        );
      }

      case 'n_mosfet':
      case 'p_mosfet': {
        const isP = component.type === 'p_mosfet';
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <circle cx={4} cy={0} r={22} fill={fillPanel} />
            <line x1={-40} y1={0} x2={-10} y2={0} />
            <line x1={-10} y1={-12} x2={-10} y2={12} />
            {/* Broken channel */}
            <line x1={-4} y1={-14} x2={-4} y2={-6} strokeWidth={2.5} />
            <line x1={-4} y1={-3} x2={-4} y2={3} strokeWidth={2.5} />
            <line x1={-4} y1={6} x2={-4} y2={14} strokeWidth={2.5} />
            <line x1={-4} y1={-10} x2={20} y2={-10} />
            <line x1={20} y1={-10} x2={20} y2={-40} />
            <line x1={-4} y1={10} x2={20} y2={10} />
            <line x1={20} y1={10} x2={20} y2={40} />
            <line x1={-4} y1={0} x2={20} y2={0} />
            <line x1={20} y1={0} x2={20} y2={10} />
            {isP ? (
              <polygon points="4,0 -3,-4 -3,4" fill={stroke} stroke="none" />
            ) : (
              <polygon points="-3,0 4,-4 4,4" fill={stroke} stroke="none" />
            )}
          </g>
        );
      }

      case 'n_jfet':
      case 'p_jfet': {
        const isP = component.type === 'p_jfet';
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <circle cx={4} cy={0} r={22} fill={fillPanel} />
            <line x1={-40} y1={0} x2={-4} y2={0} />
            <line x1={-4} y1={-14} x2={-4} y2={14} strokeWidth={2.5} />
            <line x1={-4} y1={-10} x2={20} y2={-10} />
            <line x1={20} y1={-10} x2={20} y2={-40} />
            <line x1={-4} y1={10} x2={20} y2={10} />
            <line x1={20} y1={10} x2={20} y2={40} />
            {isP ? (
              <polygon points="-14,0 -7,-4 -7,4" fill={stroke} stroke="none" />
            ) : (
              <polygon points="-6,0 -13,-4 -13,4" fill={stroke} stroke="none" />
            )}
          </g>
        );
      }

      case 'scr':
      case 'triac':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            <line x1={-40} y1={0} x2={-12} y2={0} />
            <polygon points="-12,-12 -12,12 10,0" fill={fillPanel} />
            {component.type === 'triac' && <polygon points="10,-12 10,12 -12,0" fill="none" opacity={0.7} />}
            <line x1={10} y1={-12} x2={10} y2={12} strokeWidth={2.5} />
            <line x1={10} y1={0} x2={40} y2={0} />
            <polyline points="0,40 0,18 10,8" fill="none" stroke={accentCyan} />
          </g>
        );

      case 'spst_switch':
      case 'toggle_switch':
      case 'push_button': {
        const closed = Boolean(component.properties.closed);
        return (
          <g
            stroke={stroke}
            strokeWidth={sw}
            strokeLinecap="round"
            className="cursor-pointer"
            onDoubleClick={(e) => {
              e.stopPropagation();
              onToggleInteractive?.(component.id);
            }}
          >
            <rect x={-24} y={-18} width={48} height={36} fill="transparent" stroke="none" />
            <line x1={-40} y1={0} x2={-16} y2={0} />
            <line x1={16} y1={0} x2={40} y2={0} />
            <circle cx={-16} cy={0} r={3} fill={fillPanel} />
            <circle cx={16} cy={0} r={3} fill={fillPanel} />
            {component.type === 'push_button' ? (
              <g>
                <line x1={-16} y1={closed ? -2 : -11} x2={16} y2={closed ? -2 : -11} stroke={closed ? accentEmerald : accentAmber} strokeWidth={2.5} />
                <line x1={0} y1={closed ? -2 : -11} x2={0} y2={closed ? -12 : -21} stroke={accentCyan} />
                <line x1={-8} y1={closed ? -12 : -21} x2={8} y2={closed ? -12 : -21} stroke={accentCyan} strokeWidth={2.5} />
              </g>
            ) : (
              <line
                x1={-16}
                y1={0}
                x2={16}
                y2={closed ? 0 : -15}
                stroke={closed ? accentEmerald : accentAmber}
                strokeWidth={2.5}
              />
            )}
          </g>
        );
      }

      case 'spdt_switch': {
        const posB = component.properties.position === 'B';
        return (
          <g
            stroke={stroke}
            strokeWidth={sw}
            strokeLinecap="round"
            className="cursor-pointer"
            onDoubleClick={(e) => {
              e.stopPropagation();
              onToggleInteractive?.(component.id);
            }}
          >
            <rect x={-26} y={-26} width={52} height={52} fill="transparent" stroke="none" />
            <line x1={-40} y1={0} x2={-16} y2={0} />
            <line x1={16} y1={-20} x2={40} y2={-20} />
            <line x1={16} y1={20} x2={40} y2={20} />
            <circle cx={-16} cy={0} r={3} fill={fillPanel} />
            <circle cx={16} cy={-20} r={3} fill={fillPanel} />
            <circle cx={16} cy={20} r={3} fill={fillPanel} />
            <line x1={-16} y1={0} x2={16} y2={posB ? 20 : -20} stroke={accentCyan} strokeWidth={2.5} />
          </g>
        );
      }

      case 'relay': {
        const energized = Boolean(result?.extra?.coilEnergized);
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <rect x={-26} y={-34} width={52} height={68} rx={4} fill={fillPanel} stroke={mutedStroke} />
            <line x1={-40} y1={-20} x2={-18} y2={-20} />
            <line x1={-40} y1={20} x2={-18} y2={20} />
            <rect x={-22} y={-20} width={10} height={40} fill="none" stroke={energized ? accentEmerald : accentAmber} />
            <line x1={16} y1={0} x2={40} y2={0} />
            <line x1={16} y1={-40} x2={40} y2={-40} />
            <line x1={16} y1={40} x2={40} y2={40} />
            <line x1={40} y1={-40} x2={40} y2={-20} />
            <line x1={40} y1={40} x2={40} y2={20} />
            <line x1={16} y1={0} x2={34} y2={energized ? -22 : 22} stroke={accentCyan} strokeWidth={2.5} />
          </g>
        );
      }

      case 'fuse': {
        const blown = Boolean(component.properties.blown) || Boolean(result?.extra?.blown);
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={-40} y1={0} x2={-18} y2={0} />
            <line x1={18} y1={0} x2={40} y2={0} />
            <rect x={-18} y={-10} width={36} height={20} rx={3} fill={fillPanel} stroke={blown ? '#f43f5e' : stroke} />
            {blown ? (
              <path d="M -14 0 L -5 -4 M 5 4 L 14 0" stroke="#f43f5e" strokeWidth={2} />
            ) : (
              <path d="M -18 0 Q -9 -9 0 0 T 18 0" fill="none" stroke={accentAmber} />
            )}
          </g>
        );
      }

      case 'voltmeter':
      case 'ammeter':
      case 'ohmmeter':
      case 'digital_multimeter': {
        const badge =
          component.type === 'voltmeter'
            ? 'V'
            : component.type === 'ammeter'
              ? 'A'
              : component.type === 'ohmmeter'
                ? 'Ω'
                : component.properties.measureMode === 'current'
                  ? 'DMM·A'
                  : 'DMM·V';

        let readout = '';
        if (isSimulating && result) {
          if (component.type === 'voltmeter' || (component.type === 'digital_multimeter' && component.properties.measureMode !== 'current')) {
            readout = formatVoltage(result.voltage);
          } else if (component.type === 'ammeter' || (component.type === 'digital_multimeter' && component.properties.measureMode === 'current')) {
            readout = formatCurrent(result.current);
          } else if (component.type === 'ohmmeter') {
            readout = formatResistance(result.extra?.ohmReading ?? 0);
          }
        }

        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <line x1={-40} y1={0} x2={-22} y2={0} />
            <line x1={22} y1={0} x2={40} y2={0} />
            <circle cx={0} cy={0} r={22} fill={fillPanel} stroke={accentCyan} />
            <text x={0} y={readout ? -3 : 4} textAnchor="middle" fontSize={badge.length > 2 ? 9 : 13} fill={accentCyan} stroke="none" fontWeight={700}>
              {badge}
            </text>
            {readout && (
              <text x={0} y={11} textAnchor="middle" fontSize={8.5} fill={stroke} stroke="none" className="font-mono">
                {readout}
              </text>
            )}
          </g>
        );
      }

      case 'oscilloscope':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <rect x={-26} y={-28} width={52} height={56} rx={4} fill={fillPanel} stroke={accentCyan} />
            <line x1={-40} y1={-20} x2={-26} y2={-20} />
            <line x1={-40} y1={20} x2={-26} y2={20} />
            <line x1={26} y1={0} x2={40} y2={0} />
            <rect x={-18} y={-18} width={36} height={24} rx={2} fill={isDark ? '#020617' : '#f1f5f9'} stroke={mutedStroke} strokeWidth={1} />
            <path d="M -14 -6 Q -7 -16 0 -6 T 14 -6" fill="none" stroke={accentEmerald} strokeWidth={1.6} />
            <text x={0} y={20} textAnchor="middle" fontSize={8} fill={accentCyan} stroke="none" fontWeight={600}>
              SCOPE
            </text>
          </g>
        );

      case 'wattmeter':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <rect x={-26} y={-28} width={52} height={46} rx={4} fill={fillPanel} stroke={accentAmber} />
            <line x1={-40} y1={-20} x2={-26} y2={-20} />
            <line x1={26} y1={-20} x2={40} y2={-20} />
            <line x1={0} y1={18} x2={0} y2={40} />
            <text x={0} y={-4} textAnchor="middle" fontSize={12} fill={accentAmber} stroke="none" fontWeight={700}>
              W
            </text>
            {isSimulating && result && (
              <text x={0} y={10} textAnchor="middle" fontSize={8.5} fill={stroke} stroke="none" className="font-mono">
                {formatPower(result.power)}
              </text>
            )}
          </g>
        );

      case 'function_generator':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <rect x={-24} y={-24} width={48} height={48} rx={4} fill={fillPanel} stroke={accentCyan} />
            <line x1={-40} y1={0} x2={-24} y2={0} />
            <line x1={24} y1={0} x2={40} y2={0} />
            <path d="M -14 0 L -7 -10 L 0 0 L 7 10 L 14 0" fill="none" stroke={accentCyan} />
          </g>
        );

      case 'logic_and':
      case 'logic_nand':
      case 'logic_or':
      case 'logic_nor':
      case 'logic_xor':
      case 'logic_xnor':
      case 'logic_not': {
        const isNot = component.type === 'logic_not';
        const hasBubble = ['logic_nand', 'logic_nor', 'logic_xnor', 'logic_not'].includes(component.type);
        const isOrLike = ['logic_or', 'logic_nor', 'logic_xor', 'logic_xnor'].includes(component.type);
        const isXor = ['logic_xor', 'logic_xnor'].includes(component.type);
        const outHigh = isSimulating ? Boolean(result?.extra?.logicOutput) : false;

        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round" strokeLinejoin="round">
            {isNot ? (
              <line x1={-40} y1={0} x2={-18} y2={0} />
            ) : (
              <>
                <line x1={-40} y1={-20} x2={-18} y2={-20} />
                <line x1={-40} y1={20} x2={-18} y2={20} />
              </>
            )}
            <line x1={hasBubble ? 26 : 20} y1={0} x2={40} y2={0} />
            {isNot ? (
              <polygon points="-18,-18 -18,18 18,0" fill={fillPanel} />
            ) : isOrLike ? (
              <path d="M -22 -24 Q -10 0 -22 24 L -2 24 Q 16 20 20 0 Q 16 -20 -2 -24 Z" fill={fillPanel} />
            ) : (
              <path d="M -20 -24 L 0 -24 A 22 24 0 0 1 0 24 L -20 24 Z" fill={fillPanel} />
            )}
            {isXor && <path d="M -28 -24 Q -16 0 -28 24" fill="none" />}
            {hasBubble && <circle cx={isNot ? 22 : 24} cy={0} r={4} fill={fillPanel} />}
            <text x={-2} y={4} textAnchor="middle" fontSize={9} fill={mutedStroke} stroke="none" fontWeight={700}>
              {def.shortName}
            </text>
            {isSimulating && (
              <circle cx={12} cy={-14} r={3.5} fill={outHigh ? accentEmerald : mutedStroke} stroke="none" />
            )}
          </g>
        );
      }

      case 'ic_555':
        return (
          <g stroke={stroke} strokeWidth={sw} strokeLinecap="round">
            <rect x={-26} y={-40} width={52} height={80} rx={3} fill={fillPanel} stroke={accentCyan} />
            <line x1={0} y1={-60} x2={0} y2={-40} />
            <line x1={0} y1={40} x2={0} y2={60} />
            <line x1={-40} y1={-20} x2={-26} y2={-20} />
            <line x1={-40} y1={20} x2={-26} y2={20} />
            <line x1={26} y1={-20} x2={40} y2={-20} />
            <line x1={26} y1={20} x2={40} y2={20} />
            <text x={0} y={4} textAnchor="middle" fontSize={12} fill={accentCyan} stroke="none" fontWeight={700}>
              555
            </text>
          </g>
        );

      default:
        return <rect x={-20} y={-20} width={40} height={40} fill={fillPanel} stroke={stroke} />;
    }
  };

  return <g>{renderShape()}</g>;
};

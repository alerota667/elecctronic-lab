import React, { useState } from 'react';
import { X } from 'lucide-react';

interface Props {
  isOpen: boolean;
  currentSpice: string;
  onClose: () => void;
  onImportSpice: (text: string) => void;
}

const SAMPLE_SPICE = `* Voltage Divider Example
V1 N1 0 DC 12
R1 N1 N2 1k
R2 N2 0 2k
.op
.end`;

export const SpiceModal: React.FC<Props> = ({
  isOpen,
  currentSpice,
  onClose,
  onImportSpice,
}) => {
  const [text, setText] = useState(SAMPLE_SPICE);
  const [tab, setTab] = useState<'import' | 'export'>('import');

  if (!isOpen) return null;

  return (
    <div className="no-print fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
      <div className="w-full max-w-xl rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0D111A] shadow-xl overflow-hidden">
        <div className="px-4 py-3 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-4">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              SPICE Netlist Import / Export
            </h3>
            <div className="flex gap-1 p-0.5 rounded bg-slate-100 dark:bg-slate-900 text-xs">
              <button
                onClick={() => setTab('import')}
                className={`px-2.5 py-1 rounded cursor-pointer ${
                  tab === 'import'
                    ? 'bg-white dark:bg-slate-800 text-cyan-600 dark:text-cyan-400 font-medium'
                    : 'text-slate-500'
                }`}
              >
                Import .cir
              </button>
              <button
                onClick={() => setTab('export')}
                className={`px-2.5 py-1 rounded cursor-pointer ${
                  tab === 'export'
                    ? 'bg-white dark:bg-slate-800 text-cyan-600 dark:text-cyan-400 font-medium'
                    : 'text-slate-500'
                }`}
              >
                Export .cir
              </button>
            </div>
          </div>
          <button
            onClick={onClose}
            className="p-1 text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-4 space-y-3">
          {tab === 'import' ? (
            <>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                Paste a SPICE netlist (`R`, `C`, `L`, `V`, `I`, `D`, `Q` statements with node names like `0`, `N1`, `N2`).
              </p>
              <textarea
                value={text}
                onChange={(e) => setText(e.target.value)}
                rows={10}
                className="w-full p-3 rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#07090E] text-xs font-mono text-slate-800 dark:text-slate-200 focus:outline-none focus:border-cyan-500"
              />
              <div className="flex justify-end gap-2">
                <button
                  onClick={onClose}
                  className="px-3 py-1.5 rounded border border-slate-300 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  onClick={() => {
                    onImportSpice(text);
                    onClose();
                  }}
                  className="px-4 py-1.5 rounded bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-medium cursor-pointer"
                >
                  Build Circuit from Netlist
                </button>
              </div>
            </>
          ) : (
            <>
              <textarea
                readOnly
                value={currentSpice}
                rows={10}
                className="w-full p-3 rounded border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-[#07090E] text-xs font-mono text-slate-800 dark:text-slate-200"
              />
              <div className="flex justify-end gap-2">
                <button
                  onClick={() => navigator.clipboard?.writeText(currentSpice)}
                  className="px-3 py-1.5 rounded border border-slate-300 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 cursor-pointer"
                >
                  Copy to Clipboard
                </button>
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
};

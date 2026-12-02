import React, { useMemo, useState } from 'react';
import {
  BookOpen,
  ChevronDown,
  ChevronRight,
  Copy,
  FilePlus2,
  FolderOpen,
  Search,
  Trash2,
} from 'lucide-react';
import {
  COMPONENT_DEFINITIONS,
  getComponentsByCategory,
  LIBRARY_CATEGORIES,
  CATEGORY_LABELS,
} from '../data/componentCatalog';
import { LEARNING_EXAMPLES } from '../data/learningExamples';
import {
  CircuitDocument,
  ComponentCategory,
  ComponentType,
  LearningExample,
} from '../types/circuit';

interface Props {
  activeLeftTab: 'library' | 'learn' | 'projects';
  onTabChange: (tab: 'library' | 'learn' | 'projects') => void;
  pendingPlaceType: ComponentType | null;
  onSelectPlaceType: (type: ComponentType) => void;
  activeExampleId: string | null;
  onLoadExample: (example: LearningExample) => void;
  savedProjects: CircuitDocument[];
  currentProjectId: string;
  onNewProject: () => void;
  onOpenProject: (doc: CircuitDocument) => void;
  onDuplicateProject: (doc: CircuitDocument) => void;
  onDeleteProject: (id: string) => void;
  onOpenSpiceModal: () => void;
}

export const ComponentLibrarySidebar: React.FC<Props> = ({
  activeLeftTab,
  onTabChange,
  pendingPlaceType,
  onSelectPlaceType,
  activeExampleId,
  onLoadExample,
  savedProjects,
  currentProjectId,
  onNewProject,
  onOpenProject,
  onDuplicateProject,
  onDeleteProject,
  onOpenSpiceModal,
}) => {
  const [search, setSearch] = useState('');
  const [openCategories, setOpenCategories] = useState<Record<ComponentCategory, boolean>>({
    power: true,
    passive: true,
    semiconductor: true,
    switching: false,
    instrument: false,
    digital: false,
  });

  const toggleCategory = (cat: ComponentCategory) => {
    setOpenCategories((prev) => ({ ...prev, [cat]: !prev[cat] }));
  };

  const filteredByCategory = useMemo(() => {
    const q = search.trim().toLowerCase();
    const map: Record<ComponentCategory, ReturnType<typeof getComponentsByCategory>> = {
      power: [],
      passive: [],
      semiconductor: [],
      switching: [],
      instrument: [],
      digital: [],
    };
    for (const cat of LIBRARY_CATEGORIES) {
      const items = getComponentsByCategory(cat);
      map[cat] = q
        ? items.filter(
            (d) =>
              d.name.toLowerCase().includes(q) ||
              d.shortName.toLowerCase().includes(q) ||
              d.description.toLowerCase().includes(q)
          )
        : items;
    }
    return map;
  }, [search]);

  return (
    <aside className="no-print w-68 shrink-0 flex flex-col border-r border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0D111A] h-full overflow-hidden">
      {/* Segmented Navigation */}
      <div className="p-2 border-b border-slate-200 dark:border-slate-800">
        <div className="grid grid-cols-3 gap-1 p-1 rounded-lg bg-slate-100 dark:bg-slate-900">
          <button
            onClick={() => onTabChange('library')}
            className={`px-2 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
              activeLeftTab === 'library'
                ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-cyan-400 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Parts
          </button>
          <button
            onClick={() => onTabChange('learn')}
            className={`px-2 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
              activeLeftTab === 'learn'
                ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-cyan-400 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Learn (14)
          </button>
          <button
            onClick={() => onTabChange('projects')}
            className={`px-2 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
              activeLeftTab === 'projects'
                ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-cyan-400 shadow-xs'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            Projects
          </button>
        </div>
      </div>

      {/* ======================== PARTS LIBRARY ======================== */}
      {activeLeftTab === 'library' && (
        <div className="flex-1 flex flex-col overflow-hidden">
          <div className="p-2.5 border-b border-slate-200 dark:border-slate-800">
            <div className="relative">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search components..."
                className="w-full pl-8 pr-2.5 py-1.5 text-xs rounded-md border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900/70 text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:border-cyan-500"
              />
            </div>
            <p className="mt-1.5 text-[11px] text-slate-500 dark:text-slate-400">
              Drag onto canvas or click to place
            </p>
          </div>

          <div className="flex-1 overflow-y-auto p-2 space-y-1">
            {LIBRARY_CATEGORIES.map((cat) => {
              const items = filteredByCategory[cat];
              if (search.trim() && items.length === 0) return null;
              const isOpen = search.trim() ? true : openCategories[cat];

              return (
                <div key={cat} className="border border-slate-200/80 dark:border-slate-800/80 rounded-md overflow-hidden">
                  <button
                    onClick={() => toggleCategory(cat)}
                    className="w-full flex items-center justify-between px-2.5 py-2 text-xs font-semibold text-slate-700 dark:text-slate-200 bg-slate-50/70 dark:bg-slate-900/40 hover:bg-slate-100 dark:hover:bg-slate-900 transition-colors cursor-pointer"
                  >
                    <span>{CATEGORY_LABELS[cat]}</span>
                    <span className="flex items-center gap-1.5 text-slate-400 font-mono text-[11px]">
                      {items.length}
                      {isOpen ? <ChevronDown className="w-3.5 h-3.5" /> : <ChevronRight className="w-3.5 h-3.5" />}
                    </span>
                  </button>

                  {isOpen && (
                    <div className="p-1.5 grid grid-cols-2 gap-1 bg-white dark:bg-[#0D111A]">
                      {items.map((def) => {
                        const isActive = pendingPlaceType === def.type;
                        return (
                          <button
                            key={def.type}
                            draggable
                            onDragStart={(e) => {
                              e.dataTransfer.setData('application/electrolab-component', def.type);
                              e.dataTransfer.effectAllowed = 'copy';
                            }}
                            onClick={() => onSelectPlaceType(def.type)}
                            title={def.description}
                            className={`text-left px-2 py-2 rounded border text-xs transition-colors cursor-grab active:cursor-grabbing ${
                              isActive
                                ? 'border-cyan-500 bg-cyan-500/10 text-cyan-600 dark:text-cyan-300'
                                : 'border-slate-200/70 dark:border-slate-800 bg-slate-50/60 dark:bg-slate-900/50 text-slate-700 dark:text-slate-200 hover:border-cyan-500/50 hover:bg-slate-100 dark:hover:bg-slate-800/70'
                            }`}
                          >
                            <div className="font-medium truncate">{def.shortName}</div>
                            <div className="text-[10px] font-mono text-slate-400 mt-0.5">
                              {def.refPrefix} · {def.terminals.length} pin{def.terminals.length > 1 ? 's' : ''}
                            </div>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* ======================== LEARNING LAB (14 EXAMPLES) ======================== */}
      {activeLeftTab === 'learn' && (
        <div className="flex-1 flex flex-col overflow-hidden">
          <div className="p-3 border-b border-slate-200 dark:border-slate-800">
            <div className="flex items-center gap-2 text-xs font-semibold text-slate-800 dark:text-slate-100">
              <BookOpen className="w-3.5 h-3.5 text-cyan-500" />
              <span>Guided Circuit Examples</span>
            </div>
            <p className="text-[11px] text-slate-500 dark:text-slate-400 mt-1">
              Click any circuit to load and simulate with step-by-step theory.
            </p>
          </div>
          <div className="flex-1 overflow-y-auto p-2 space-y-1.5">
            {LEARNING_EXAMPLES.map((ex) => {
              const active = activeExampleId === ex.id;
              return (
                <button
                  key={ex.id}
                  onClick={() => onLoadExample(ex)}
                  className={`w-full text-left p-2.5 rounded-md border transition-colors cursor-pointer ${
                    active
                      ? 'border-cyan-500 bg-cyan-500/10'
                      : 'border-slate-200 dark:border-slate-800 bg-slate-50/60 dark:bg-slate-900/40 hover:border-cyan-500/50'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-semibold text-slate-800 dark:text-slate-100 truncate">
                      {String(ex.number).padStart(2, '0')}. {ex.title}
                    </span>
                  </div>
                  <div className="mt-1 text-[11px] text-slate-500 dark:text-slate-400 flex items-center gap-1.5">
                    <span>{ex.category}</span>
                    <span aria-hidden="true">·</span>
                    <span>{ex.difficulty}</span>
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* ======================== PROJECTS MANAGER ======================== */}
      {activeLeftTab === 'projects' && (
        <div className="flex-1 flex flex-col overflow-hidden">
          <div className="p-2.5 border-b border-slate-200 dark:border-slate-800 space-y-2">
            <div className="flex gap-1.5">
              <button
                onClick={onNewProject}
                className="flex-1 flex items-center justify-center gap-1.5 px-2.5 py-1.5 rounded bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-medium cursor-pointer"
              >
                <FilePlus2 className="w-3.5 h-3.5" />
                <span>New Circuit</span>
              </button>
              <button
                onClick={onOpenSpiceModal}
                className="px-2.5 py-1.5 rounded border border-slate-300 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
              >
                SPICE
              </button>
            </div>
          </div>

          <div className="flex-1 overflow-y-auto p-2 space-y-1.5">
            {savedProjects.length === 0 ? (
              <div className="p-4 text-center text-xs text-slate-500 dark:text-slate-400">
                No saved circuits yet. Click Save in the top toolbar to store your current design.
              </div>
            ) : (
              savedProjects.map((proj) => {
                const isCurrent = proj.id === currentProjectId;
                return (
                  <div
                    key={proj.id}
                    className={`p-2.5 rounded-md border ${
                      isCurrent
                        ? 'border-cyan-500 bg-cyan-500/10'
                        : 'border-slate-200 dark:border-slate-800 bg-slate-50/50 dark:bg-slate-900/40'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <button
                        onClick={() => onOpenProject(proj)}
                        className="text-left flex-1 min-w-0 cursor-pointer"
                      >
                        <div className="text-xs font-semibold text-slate-800 dark:text-slate-100 truncate">
                          {proj.name}
                        </div>
                        <div className="text-[11px] text-slate-500 dark:text-slate-400 mt-0.5 font-mono">
                          {proj.components.filter((c) => c.type !== 'junction').length} parts · {proj.wires.length} wires
                        </div>
                      </button>
                      <div className="flex items-center gap-1 shrink-0">
                        <button
                          onClick={() => onOpenProject(proj)}
                          title="Open"
                          className="p-1 text-slate-500 hover:text-cyan-500 cursor-pointer"
                        >
                          <FolderOpen className="w-3.5 h-3.5" />
                        </button>
                        <button
                          onClick={() => onDuplicateProject(proj)}
                          title="Duplicate"
                          className="p-1 text-slate-500 hover:text-cyan-500 cursor-pointer"
                        >
                          <Copy className="w-3.5 h-3.5" />
                        </button>
                        <button
                          onClick={() => onDeleteProject(proj.id)}
                          title="Delete"
                          className="p-1 text-slate-500 hover:text-rose-500 cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  </div>
                );
              })
            )}
          </div>
        </div>
      )}
    </aside>
  );
};

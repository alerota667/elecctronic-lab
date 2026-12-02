import { CircuitDocument } from '../types/circuit';

const PROJECTS_KEY = 'electrolab_projects_v1';
const ACTIVE_KEY = 'electrolab_active_project_v1';

export function loadSavedProjects(): CircuitDocument[] {
  try {
    const raw = localStorage.getItem(PROJECTS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveProjectsList(projects: CircuitDocument[]): void {
  try {
    localStorage.setItem(PROJECTS_KEY, JSON.stringify(projects));
  } catch {
    // Ignore storage quota errors
  }
}

export function upsertSavedProject(doc: CircuitDocument): CircuitDocument[] {
  const existing = loadSavedProjects();
  const updatedDoc: CircuitDocument = {
    ...doc,
    updatedAt: Date.now(),
  };
  const idx = existing.findIndex((p) => p.id === doc.id);
  const next = idx >= 0 ? existing.map((p, i) => (i === idx ? updatedDoc : p)) : [updatedDoc, ...existing];
  saveProjectsList(next);
  try {
    localStorage.setItem(ACTIVE_KEY, JSON.stringify(updatedDoc));
  } catch {
    // ignore
  }
  return next;
}

export function deleteSavedProject(id: string): CircuitDocument[] {
  const next = loadSavedProjects().filter((p) => p.id !== id);
  saveProjectsList(next);
  return next;
}

export function loadActiveWorkspace(): CircuitDocument | null {
  try {
    const raw = localStorage.getItem(ACTIVE_KEY);
    if (!raw) return null;
    return JSON.parse(raw) as CircuitDocument;
  } catch {
    return null;
  }
}

export function saveActiveWorkspace(doc: CircuitDocument): void {
  try {
    localStorage.setItem(ACTIVE_KEY, JSON.stringify(doc));
  } catch {
    // ignore
  }
}

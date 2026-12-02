import { SimulationResult } from '../types/circuit';

function triggerDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

export function downloadTextFile(content: string, filename: string, mime = 'text/plain') {
  const blob = new Blob([content], { type: mime });
  triggerDownload(blob, filename);
}

export function exportSvgElementAsSvg(svgEl: SVGSVGElement, filename: string) {
  const serializer = new XMLSerializer();
  const clone = svgEl.cloneNode(true) as SVGSVGElement;
  clone.setAttribute('xmlns', 'http://www.w3.org/2000/svg');
  const source = serializer.serializeToString(clone);
  downloadTextFile(source, filename, 'image/svg+xml;charset=utf-8');
}

export function exportSvgElementAsPng(svgEl: SVGSVGElement, filename: string, bgHex = '#07090E') {
  const serializer = new XMLSerializer();
  const clone = svgEl.cloneNode(true) as SVGSVGElement;
  clone.setAttribute('xmlns', 'http://www.w3.org/2000/svg');
  const rect = svgEl.getBoundingClientRect();
  const width = Math.max(800, Math.round(rect.width * 2));
  const height = Math.max(500, Math.round(rect.height * 2));
  clone.setAttribute('width', String(width));
  clone.setAttribute('height', String(height));
  if (!clone.getAttribute('viewBox')) {
    clone.setAttribute('viewBox', `0 0 ${rect.width} ${rect.height}`);
  }
  const source = serializer.serializeToString(clone);
  const svgBlob = new Blob([source], { type: 'image/svg+xml;charset=utf-8' });
  const url = URL.createObjectURL(svgBlob);

  const img = new Image();
  img.onload = () => {
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (ctx) {
      ctx.fillStyle = bgHex;
      ctx.fillRect(0, 0, width, height);
      ctx.drawImage(img, 0, 0, width, height);
      canvas.toBlob((pngBlob) => {
        if (pngBlob) triggerDownload(pngBlob, filename);
        URL.revokeObjectURL(url);
      }, 'image/png');
    } else {
      URL.revokeObjectURL(url);
    }
  };
  img.onerror = () => URL.revokeObjectURL(url);
  img.src = url;
}

export function exportSimulationCsv(result: SimulationResult, projectName: string) {
  const headers = ['Component', 'Type', 'Value', 'Voltage (V)', 'Current (A)', 'Power (W)'];
  const rows = Object.values(result.componentResults).map((r) => [
    r.refName,
    r.type,
    `"${r.displayValue}"`,
    r.voltage.toFixed(6),
    r.current.toFixed(6),
    r.power.toFixed(6),
  ]);

  const nodeHeaders = ['', '', 'Node', 'Node Voltage (V)', 'Connected Components'];
  const nodeRows = Object.values(result.nodeResults).map((n) => [
    '',
    '',
    n.nodeId,
    n.voltage.toFixed(6),
    `"${n.connectedRefs.join(', ')}"`,
  ]);

  const csv = [
    headers.join(','),
    ...rows.map((r) => r.join(',')),
    '',
    nodeHeaders.join(','),
    ...nodeRows.map((r) => r.join(',')),
  ].join('\n');

  const safe = projectName.replace(/[^a-z0-9_-]+/gi, '_').toLowerCase();
  downloadTextFile(csv, `${safe}_simulation_results.csv`, 'text/csv;charset=utf-8');
}

export function exportWaveformsCsv(
  result: SimulationResult,
  selectedSignals: Array<{ key: string; label: string }>,
  projectName: string
) {
  const safe = projectName.replace(/[^a-z0-9_-]+/gi, '_').toLowerCase();
  if (result.mode === 'transient' && result.transientSamples) {
    const headers = ['Time (s)', ...selectedSignals.map((s) => `"${s.label}"`)];
    const rows = result.transientSamples.map((sample) => {
      const vals = selectedSignals.map((sig) => {
        if (sig.key.startsWith('node:')) {
          const nId = sig.key.slice(5);
          return (sample.nodeVoltages[nId] ?? 0).toFixed(6);
        }
        if (sig.key.startsWith('vcomp:')) {
          return (sample.componentVoltages[sig.key.slice(6)] ?? 0).toFixed(6);
        }
        if (sig.key.startsWith('icomp:')) {
          return (sample.componentCurrents[sig.key.slice(6)] ?? 0).toFixed(6);
        }
        if (sig.key.startsWith('pcomp:')) {
          return (sample.componentPowers[sig.key.slice(6)] ?? 0).toFixed(6);
        }
        return '0';
      });
      return [sample.time.toFixed(8), ...vals].join(',');
    });
    downloadTextFile([headers.join(','), ...rows].join('\n'), `${safe}_waveforms.csv`, 'text/csv');
  } else if (result.mode === 'ac' && result.acPoints) {
    const headers = ['Frequency (Hz)', ...selectedSignals.map((s) => `"${s.label}"`)];
    const rows = result.acPoints.map((pt) => {
      const vals = selectedSignals.map((sig) => {
        if (sig.key.startsWith('db:')) return (pt.nodeGainDb[sig.key.slice(3)] ?? 0).toFixed(4);
        if (sig.key.startsWith('mag:')) return (pt.nodeMagnitudes[sig.key.slice(4)] ?? 0).toFixed(6);
        if (sig.key.startsWith('phase:')) return (pt.nodePhasesDeg[sig.key.slice(6)] ?? 0).toFixed(3);
        return '0';
      });
      return [pt.frequency.toFixed(4), ...vals].join(',');
    });
    downloadTextFile([headers.join(','), ...rows].join('\n'), `${safe}_ac_sweep.csv`, 'text/csv');
  }
}

import JSZip from 'jszip';

export interface ProjectFileEntry {
  path: string;
  name: string;
  category: 'Android Kotlin' | 'Gradle & Manifest' | 'Android Resources' | 'Arduino Sketch' | 'Documentation';
  content: string;
  lines: number;
}

import buildApkWorkflowRaw from '/android-project/.github/workflows/build-apk.yml?raw';

const androidRawFiles = import.meta.glob('/android-project/**/*', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

const arduinoRawFiles = import.meta.glob('/arduino/**/*', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

function classifyFile(cleanPath: string): ProjectFileEntry['category'] {
  if (cleanPath.startsWith('arduino/')) return 'Arduino Sketch';
  if (cleanPath.endsWith('.kt')) return 'Android Kotlin';
  if (cleanPath.endsWith('.md')) return 'Documentation';
  if (
    cleanPath.endsWith('.gradle.kts') ||
    cleanPath.endsWith('.properties') ||
    cleanPath.endsWith('.pro') ||
    cleanPath.endsWith('.yml') ||
    cleanPath.endsWith('AndroidManifest.xml')
  ) {
    return 'Gradle & Manifest';
  }
  return 'Android Resources';
}

export function getAllProjectFiles(): ProjectFileEntry[] {
  const merged: Record<string, string> = {
    ...androidRawFiles,
    ...arduinoRawFiles,
    '/.github/workflows/build-apk.yml': buildApkWorkflowRaw,
  };

  return Object.entries(merged)
    .map(([rawPath, content]) => {
      const cleanPath = rawPath.replace(/^\//, '');
      const name = cleanPath.split('/').pop() || cleanPath;
      return {
        path: cleanPath,
        name,
        category: classifyFile(cleanPath),
        content,
        lines: content.split('\n').length,
      };
    })
    .sort((a, b) => a.path.localeCompare(b.path));
}

export async function downloadProjectBundleZip(): Promise<void> {
  const zip = new JSZip();
  const files = getAllProjectFiles();

  for (const file of files) {
    zip.file(file.path, file.content);
  }

  const blob = await zip.generateAsync({ type: 'blob' });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = 'oled-music-bridge-project.zip';
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
}

import { Check, Copy, FileCode2, Search } from 'lucide-react';
import { useMemo, useState } from 'react';
import { getAllProjectFiles, type ProjectFileEntry } from '../data/projectFiles';

export function SourceExplorer() {
  const allFiles = useMemo(() => getAllProjectFiles(), []);
  const [search, setSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState<'All' | ProjectFileEntry['category']>('All');
  const [selectedPath, setSelectedPath] = useState<string>(
    allFiles.find((f) => f.name === 'MusicNotificationListenerService.kt')?.path ||
      allFiles[0]?.path ||
      ''
  );
  const [copied, setCopied] = useState(false);

  const filteredFiles = useMemo(() => {
    return allFiles.filter((file) => {
      const matchesCat = categoryFilter === 'All' || file.category === categoryFilter;
      const q = search.trim().toLowerCase();
      const matchesQuery =
        !q || file.path.toLowerCase().includes(q) || file.content.toLowerCase().includes(q);
      return matchesCat && matchesQuery;
    });
  }, [allFiles, categoryFilter, search]);

  const activeFile =
    allFiles.find((f) => f.path === selectedPath) || filteredFiles[0] || allFiles[0];

  const handleCopy = async () => {
    if (!activeFile) return;
    await navigator.clipboard.writeText(activeFile.content);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 1600);
  };

  const categories: Array<'All' | ProjectFileEntry['category']> = [
    'All',
    'Android Kotlin',
    'Gradle & Manifest',
    'Android Resources',
    'Arduino Sketch',
  ];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1 rounded-lg border border-slate-800 bg-[#0B1120] p-1">
          {categories.map((cat) => (
            <button
              key={cat}
              type="button"
              onClick={() => setCategoryFilter(cat)}
              className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                categoryFilter === cat
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-400 hover:text-slate-100'
              }`}
            >
              {cat}
            </button>
          ))}
        </div>

        <div className="relative min-w-[240px]">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Filter files or symbols..."
            className="w-full rounded-lg border border-slate-800 bg-[#0B1120] py-2 pl-9 pr-3 text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-500 focus:outline-none"
          />
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-12">
        <div className="rounded-xl border border-slate-800 bg-[#0B1120] lg:col-span-4">
          <div className="border-b border-slate-800 px-4 py-3 text-xs font-medium text-slate-300">
            Project Files · {filteredFiles.length} of {allFiles.length}
          </div>
          <div className="max-h-[580px] divide-y divide-slate-800/60 overflow-y-auto">
            {filteredFiles.map((file) => {
              const isSelected = activeFile?.path === file.path;
              return (
                <button
                  key={file.path}
                  type="button"
                  onClick={() => setSelectedPath(file.path)}
                  className={`flex w-full items-start gap-2.5 px-4 py-2.5 text-left transition-colors ${
                    isSelected ? 'bg-blue-600/15 text-cyan-300' : 'hover:bg-slate-800/40'
                  }`}
                >
                  <FileCode2 className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                  <div className="min-w-0 flex-1">
                    <div className="truncate text-xs font-medium text-slate-100">{file.name}</div>
                    <div className="truncate font-mono text-[11px] text-slate-500">{file.path}</div>
                  </div>
                  <span className="font-mono text-[11px] text-slate-500 tabular-nums">
                    {file.lines}L
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#0B1120] lg:col-span-8">
          {activeFile ? (
            <>
              <div className="flex items-center justify-between gap-3 border-b border-slate-800 px-4 py-3">
                <div className="min-w-0">
                  <div className="truncate font-mono text-xs font-medium text-slate-100">
                    {activeFile.path}
                  </div>
                  <div className="text-xs text-slate-400">
                    {activeFile.category} · {activeFile.lines} lines
                  </div>
                </div>
                <button
                  type="button"
                  onClick={handleCopy}
                  className="flex items-center gap-1.5 rounded-lg border border-slate-700 px-3 py-1.5 text-xs font-medium text-slate-200 transition-colors hover:bg-slate-800 whitespace-nowrap shrink-0"
                >
                  {copied ? (
                    <>
                      <Check className="h-3.5 w-3.5 text-emerald-400" />
                      Copied
                    </>
                  ) : (
                    <>
                      <Copy className="h-3.5 w-3.5" />
                      Copy File
                    </>
                  )}
                </button>
              </div>
              <pre className="max-h-[580px] overflow-auto p-4 font-mono text-xs leading-relaxed text-slate-200">
                <code>{activeFile.content}</code>
              </pre>
            </>
          ) : (
            <div className="p-8 text-center text-sm text-slate-400">
              No files match your filter.
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

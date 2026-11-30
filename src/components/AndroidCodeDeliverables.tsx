import React, { useState } from 'react';
import { Check, Code2, Copy, Download, FileCode2, FolderTree } from 'lucide-react';
import { ANDROID_KOTLIN_FILES, type AndroidCodeFile } from '../data/androidKotlinProject';

export const AndroidCodeDeliverables: React.FC = () => {
  const [selectedFile, setSelectedFile] = useState<AndroidCodeFile>(ANDROID_KOTLIN_FILES[0]);
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(selectedFile.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    }
  };

  const handleDownloadSingle = (file: AndroidCodeFile) => {
    const blob = new Blob([file.content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = file.name;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  };

  const handleDownloadAllBundle = () => {
    const bundle = ANDROID_KOTLIN_FILES.map(
      (f) =>
        `${'='.repeat(78)}\nFILE: ${f.path}\nDESCRIPTION: ${f.summary}\n${'='.repeat(78)}\n\n${f.content}\n\n`
    ).join('\n');
    const blob = new Blob([bundle], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'DiamondPlus-AndroidTV-Kotlin-Complete-Source.txt';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  };

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-8">
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-medium text-[#38BDF8]">
            100% Kotlin · Jetpack Compose for TV · AndroidX Media3 · Room · Retrofit2
          </div>
          <h1 className="text-3xl font-bold text-white tracking-tight">
            Architecture & Code Natif Android / Android TV
          </h1>
          <p className="text-sm text-slate-400 max-w-2xl">
            Livrables complets MVVM + Clean Architecture : structure des dossiers,{' '}
            <span className="font-mono text-slate-200">AndroidManifest.xml</span> Leanback,{' '}
            <span className="font-mono text-slate-200">build.gradle.kts</span>, générateur MAC
            virtuelle / Device Key, parseur M3U + client Xtream API, écran Live TV 3 colonnes D-Pad
            et lecteur Media3 ExoPlayer plein écran avec OSD.
          </p>
        </div>

        <button
          type="button"
          onClick={handleDownloadAllBundle}
          className="inline-flex items-center gap-2 px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
        >
          <Download className="w-4 h-4" />
          Télécharger tous les fichiers Kotlin
        </button>
      </div>

      {/* Stack Summary Strip */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 divide-y sm:divide-y-0 sm:divide-x divide-[#1F2433] border border-[#1F2433] rounded-xl bg-[#12151E]">
        <div className="p-4">
          <div className="text-xs text-[#38BDF8] font-medium">UI & Focus D-Pad</div>
          <div className="text-sm font-semibold text-white mt-1">Jetpack Compose + TV Material</div>
        </div>
        <div className="p-4">
          <div className="text-xs text-[#38BDF8] font-medium">Moteur Vidéo</div>
          <div className="text-sm font-semibold text-white mt-1">AndroidX Media3 (ExoPlayer 1.5)</div>
        </div>
        <div className="p-4">
          <div className="text-xs text-[#38BDF8] font-medium">Réseau & Parsing</div>
          <div className="text-sm font-semibold text-white mt-1">Retrofit2 + OkHttp3 + Coroutines</div>
        </div>
        <div className="p-4">
          <div className="text-xs text-[#38BDF8] font-medium">Cache & Sync</div>
          <div className="text-sm font-semibold text-white mt-1">Room DB + Firestore KTX</div>
        </div>
      </div>

      {/* IDE Explorer Layout */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* File Tree Sidebar */}
        <aside className="lg:col-span-4 rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
          <div className="px-5 py-4 border-b border-[#1F2433] flex items-center gap-2 text-xs font-semibold text-white">
            <FolderTree className="w-4 h-4 text-[#38BDF8]" />
            Livrables du projet ({ANDROID_KOTLIN_FILES.length} fichiers)
          </div>
          <div className="divide-y divide-[#1F2433]">
            {ANDROID_KOTLIN_FILES.map((file) => {
              const active = selectedFile.id === file.id;
              return (
                <button
                  key={file.id}
                  type="button"
                  onClick={() => setSelectedFile(file)}
                  className={`w-full text-left px-5 py-3.5 transition-colors flex items-start gap-3 cursor-pointer ${
                    active ? 'bg-[#1A2236] text-white' : 'hover:bg-[#171B27] text-slate-300'
                  }`}
                >
                  <FileCode2
                    className={`w-4 h-4 mt-0.5 shrink-0 ${
                      active ? 'text-[#38BDF8]' : 'text-slate-500'
                    }`}
                  />
                  <div className="min-w-0 space-y-0.5">
                    <div className="text-xs font-mono font-semibold truncate">{file.name}</div>
                    <div className="text-[11px] text-slate-400 truncate">{file.category}</div>
                  </div>
                </button>
              );
            })}
          </div>
        </aside>

        {/* Code Viewer */}
        <div className="lg:col-span-8 rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
          <div className="px-6 py-4 border-b border-[#1F2433] flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="min-w-0 space-y-0.5">
              <div className="flex items-center gap-2 text-xs font-mono text-white truncate">
                <Code2 className="w-4 h-4 text-[#38BDF8] shrink-0" />
                <span className="truncate">{selectedFile.path}</span>
              </div>
              <p className="text-xs text-slate-400">{selectedFile.summary}</p>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={handleCopy}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-slate-200 rounded-lg transition-colors whitespace-nowrap cursor-pointer"
              >
                {copied ? (
                  <>
                    <Check className="w-3.5 h-3.5 text-emerald-400" />
                    Copié
                  </>
                ) : (
                  <>
                    <Copy className="w-3.5 h-3.5 text-[#38BDF8]" />
                    Copier
                  </>
                )}
              </button>
              <button
                type="button"
                onClick={() => handleDownloadSingle(selectedFile)}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-slate-200 rounded-lg transition-colors whitespace-nowrap cursor-pointer"
              >
                <Download className="w-3.5 h-3.5 text-[#38BDF8]" />
                Télécharger
              </button>
            </div>
          </div>

          <div className="bg-[#08090D] p-5 overflow-x-auto max-h-[640px] overflow-y-auto">
            <pre className="text-xs leading-relaxed font-mono text-slate-200 whitespace-pre">
              <code>{selectedFile.content}</code>
            </pre>
          </div>
        </div>
      </div>
    </section>
  );
};

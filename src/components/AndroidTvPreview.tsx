import React, { useState } from 'react';
import {
  ArrowUpRight,
  Check,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Copy,
  EyeOff,
  Film,
  Globe,
  HelpCircle,
  Layers,
  List,
  Lock,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Settings,
  Shield,
  SlidersHorizontal,
  Trash2,
  Tv,
  User,
  X,
} from 'lucide-react';
import {
  getLicenseLabel,
  type AppLanguage,
  type AppTheme,
  type DiamondDevice,
  type DiamondPlaylist,
  type PlayerEngine,
  type StreamFormat,
} from '../types/diamond';
import { QrCodeSvg } from './QrCodeSvg';

interface AndroidTvPreviewProps {
  device: DiamondDevice;
  playlists: DiamondPlaylist[];
  onUpdateDeviceSettings: (
    updates: Partial<{
      parentalPin: string;
      theme: AppTheme;
      streamFormat: StreamFormat;
      playerEngine: PlayerEngine;
      language: AppLanguage;
      cacheClearedAt: string;
    }>
  ) => Promise<void>;
}

type ProPreviewScreen =
  | 'splash'
  | 'home'
  | 'playlists'
  | 'upgrade'
  | 'settings'
  | 'live-tv'
  | 'replay';

type SettingsTabId = 'account' | 'language' | 'hide' | 'parental' | 'clear';

const LIVE_TV_ART = '/src/assets/images/browse_live_tv_card_1796080640481.jpg';
const MOVIES_ART = '/src/assets/images/browse_movies_card_1796080642043.jpg';
const SERIES_ART = '/src/assets/images/browse_series_card_1796080642335.jpg';
const DIAMOND_ICON = '/assets/aistudio/1796512543198_0ed14dd6.jpg';

const LANGUAGES = [
  { flag: '🇬🇧', name: 'English', sub: 'English', code: 'en' as AppLanguage },
  { flag: '🇫🇷', name: 'Français', sub: 'French', code: 'fr' as AppLanguage },
  { flag: '🇸🇦', name: 'Arabic', sub: 'Arabic', code: 'ar' as AppLanguage },
  { flag: '🇪🇸', name: 'Español', sub: 'Spanish', code: 'es' as AppLanguage },
  { flag: '🇵🇹', name: 'Português', sub: 'Portuguese', code: 'en' as AppLanguage },
  { flag: '🇷🇺', name: 'Russkiy', sub: 'Russian', code: 'en' as AppLanguage },
  { flag: '🇮🇹', name: 'Italiano', sub: 'Italian', code: 'en' as AppLanguage },
  { flag: '🇬🇷', name: 'Ellinika', sub: 'Greek', code: 'en' as AppLanguage },
];

export const AndroidTvPreview: React.FC<AndroidTvPreviewProps> = ({
  device,
  playlists,
  onUpdateDeviceSettings,
}) => {
  const [screen, setScreen] = useState<ProPreviewScreen>('home');
  const [viewportMode, setViewportMode] = useState<'tv' | 'tablet' | 'mobile'>('tv');
  const [showExitModal, setShowExitModal] = useState(false);
  const [settingsTab, setSettingsTab] = useState<SettingsTabId>('account');
  const [selectedPlan, setSelectedPlan] = useState<'yearly' | 'lifetime'>('lifetime');
  const [autoLoad, setAutoLoad] = useState(true);
  const [selectedLangName, setSelectedLangName] = useState('English');
  const [parentalEnabled, setParentalEnabled] = useState(false);
  const [copiedText, setCopiedText] = useState('');
  const [searchChannels, setSearchChannels] = useState('');

  const activePlaylist = playlists.find((p) => p.isDefault) || playlists[0] || null;
  const planBadge =
    device.licenseType === 'active_lifetime'
      ? 'Lifetime'
      : device.licenseType === 'active_yearly'
        ? '1 Year'
        : 'Free Trial';

  const handleCopy = async (label: string, val: string) => {
    try {
      await navigator.clipboard.writeText(val);
    } catch {
      // ignore
    }
    setCopiedText(label);
    setTimeout(() => setCopiedText(''), 1800);
  };

  const screenTabs: { id: ProPreviewScreen; label: string }[] = [
    { id: 'home', label: 'Accueil Browse' },
    { id: 'splash', label: 'Chargement Split' },
    { id: 'playlists', label: 'Playlists & QR' },
    { id: 'upgrade', label: 'Upgrade Plan' },
    { id: 'settings', label: 'Settings (5 onglets)' },
    { id: 'live-tv', label: 'Live TV' },
    { id: 'replay', label: 'Replay' },
  ];

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-6">
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div className="space-y-1">
          <div className="text-xs font-mono font-bold text-[#00E5FF]">
            DIAMONDPlus · Aperçu fidèle de l’APK Android & Android TV
          </div>
          <h1 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
            Interface <span className="text-white">DIAMOND</span>
            <span className="text-[#00E5FF]">Plus</span> Neon Dark
          </h1>
          <p className="text-sm text-[#94A3B8]">
            Testez chaque écran de la nouvelle application Android / Android TV avant ou après
            installation de votre APK.
          </p>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center gap-3">
          <div className="inline-flex rounded-xl diamond-glass p-1 self-start">
            {(
              [
                { id: 'tv', label: 'Android TV / Fire TV' },
                { id: 'tablet', label: 'Tablette / iPad' },
                { id: 'mobile', label: 'Mobile Portrait' },
              ] as const
            ).map((vp) => (
              <button
                key={vp.id}
                type="button"
                onClick={() => setViewportMode(vp.id)}
                className={`px-2.5 py-1.5 rounded-lg text-[11px] font-bold transition-all cursor-pointer ${
                  viewportMode === vp.id
                    ? 'bg-[#00E5FF] text-[#070B14] diamond-neon-glow'
                    : 'text-[#94A3B8] hover:text-white'
                }`}
              >
                {vp.label}
              </button>
            ))}
          </div>

          <div className="flex flex-wrap gap-2">
            {screenTabs.map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setScreen(tab.id)}
                className={`px-3 py-1.5 rounded-xl text-xs font-bold transition-all cursor-pointer ${
                  screen === tab.id
                    ? 'diamond-gradient-cta diamond-neon-glow text-white'
                    : 'diamond-glass text-[#94A3B8] hover:text-white hover:border-[#00E5FF]/50'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      {copiedText && (
        <div className="text-xs text-[#00E5FF] bg-[#0F172A] border border-[#00E5FF]/40 diamond-neon-glow rounded-xl px-4 py-2 inline-flex items-center gap-2">
          <Check className="w-3.5 h-3.5" />
          {copiedText} copié dans le presse-papiers.
        </div>
      )}

      {/* Adaptive TV / Tablet / Mobile Device Frame */}
      <div
        className={`relative rounded-3xl overflow-hidden border border-[#1E293B] bg-[#070B14] shadow-2xl min-h-[540px] flex flex-col mx-auto transition-all duration-300 ${
          viewportMode === 'mobile'
            ? 'max-w-[390px] w-full'
            : viewportMode === 'tablet'
              ? 'max-w-3xl w-full'
              : 'w-full'
        }`}
      >
        {/* =============================================================== */}
        {/* 1. SPLASH SPLIT-SCREEN LOADER ("Setting things up")             */}
        {/* =============================================================== */}
        {screen === 'splash' && (
          <div
            className={`grid flex-1 min-h-[540px] ${
              viewportMode === 'mobile' ? 'grid-cols-1' : 'grid-cols-1 lg:grid-cols-12'
            }`}
          >
            <div className="lg:col-span-5 bg-[#070B14] p-8 flex flex-col items-center justify-evenly gap-6">
              <div className="text-center space-y-2">
                <div className="inline-flex items-center gap-2.5 text-2xl font-extrabold text-white">
                  <span className="inline-flex w-11 h-11 rounded-xl overflow-hidden shrink-0 ring-1 ring-[#00E5FF]/50 diamond-neon-glow bg-[#070B14]">
                    <img
                      src={DIAMOND_ICON}
                      alt="DIAMONDPlus"
                      className="w-full h-full object-cover scale-[1.18]"
                    />
                  </span>
                  <span>
                    <span className="text-white">DIAMOND</span>
                    <span className="text-[#00E5FF]">Plus</span>
                  </span>
                </div>
                <p className="text-xs text-[#94A3B8]">Watch anywhere · anytime · any device</p>
              </div>

              <div className="w-full max-w-sm rounded-2xl diamond-glass p-5 space-y-3">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-bold tracking-wider text-[#00E5FF]">
                    DEVICE ACCESS
                  </span>
                  <span className="px-2.5 py-0.5 rounded-full border border-[#00E5FF]/40 bg-[#00E5FF]/10 text-[10px] font-bold text-[#00E5FF]">
                    VERIFIED
                  </span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#94A3B8]">MAC Address</span>
                  <span className="font-mono font-bold text-white">{device.macAddress}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#94A3B8]">Access Key</span>
                  <span className="font-mono font-bold text-white">{device.deviceKey}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#94A3B8]">Plan</span>
                  <span className="font-bold text-[#00E5FF]">{planBadge}</span>
                </div>
                <div className="pt-3 border-t border-[#1E293B]">
                  <div className="text-[10px] font-bold text-[#94A3B8]">ACTIVE PLAYLIST</div>
                  <div className="text-xs text-white font-semibold mt-0.5">
                    {activePlaylist ? activePlaylist.name : 'Loading playlist...'}
                  </div>
                </div>
              </div>
            </div>

            <div className="lg:col-span-7 diamond-gradient-cta p-8 sm:p-10 flex flex-col justify-center gap-5">
              <div>
                <h2 className="text-3xl font-extrabold text-white">Setting things up</h2>
                <p className="text-sm text-white/85 font-medium">Connecting to server...</p>
              </div>

              <div className="flex items-center gap-4">
                <div className="flex-1 h-2.5 rounded-full bg-[#070B14]/40 overflow-hidden">
                  <div className="w-[42%] h-full bg-[#00E5FF] diamond-neon-glow rounded-full" />
                </div>
                <span className="text-xs font-extrabold text-white">42%</span>
              </div>

              <div className="rounded-2xl bg-[#070B14]/90 border border-[#1E293B] p-5 divide-y divide-[#1E293B]">
                {[
                  { label: 'Verifying Device Access', state: 'done' },
                  { label: 'Authenticating Playlist', state: 'loading' },
                  { label: 'Loading Live TV', state: 'pending' },
                  { label: 'Loading Movies', state: 'pending' },
                  { label: 'Loading Series', state: 'pending' },
                ].map((step) => (
                  <div key={step.label} className="py-3 flex items-center justify-between text-xs">
                    <div className="flex items-center gap-3">
                      {step.state === 'done' && (
                        <CheckCircle2 className="w-4 h-4 text-emerald-400" />
                      )}
                      {step.state === 'loading' && (
                        <RefreshCw className="w-4 h-4 text-[#00E5FF] animate-spin" />
                      )}
                      {step.state === 'pending' && (
                        <span className="w-4 h-4 rounded-full border border-slate-600 inline-block" />
                      )}
                      <span
                        className={
                          step.state === 'done'
                            ? 'text-emerald-400 font-semibold'
                            : step.state === 'loading'
                              ? 'text-white font-semibold'
                              : 'text-[#94A3B8]'
                        }
                      >
                        {step.label}
                      </span>
                    </div>
                    {step.state === 'done' && (
                      <span className="text-emerald-400 font-semibold">Done</span>
                    )}
                    {step.state === 'loading' && (
                      <span className="text-[#00E5FF] italic">Loading...</span>
                    )}
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}

        {/* =============================================================== */}
        {/* 2. HOME BROWSE HUB (Slim Rail + Status Header + 3 Artwork Cards)*/}
        {/* =============================================================== */}
        {screen === 'home' && (
          <div
            className={`flex flex-1 min-h-[540px] ${
              viewportMode === 'mobile' ? 'flex-col' : 'flex-row'
            }`}
          >
            {/* Left Vertical Rail on TV/Tablet */}
            {viewportMode !== 'mobile' && (
              <aside className="w-24 sm:w-28 bg-[#0F172A]/85 border-r border-[#1E293B] p-3 flex flex-col items-center gap-4 shrink-0">
                <div className="pt-1">
                  <span className="inline-flex w-11 h-11 rounded-xl overflow-hidden bg-[#070B14] ring-1 ring-[#00E5FF]/50 diamond-neon-glow">
                    <img
                      src={DIAMOND_ICON}
                      alt="DIAMONDPlus"
                      className="w-full h-full object-cover scale-[1.18]"
                    />
                  </span>
                </div>

                <div className="w-full flex-1 rounded-2xl bg-[#070B14]/80 border border-[#1E293B] divide-y divide-[#1E293B] flex flex-col justify-between overflow-hidden">
                  {[
                    { icon: Tv, label: 'Device', target: 'upgrade' as ProPreviewScreen },
                    { icon: RefreshCw, label: 'Reload', target: 'splash' as ProPreviewScreen },
                    { icon: Settings, label: 'Settings', target: 'settings' as ProPreviewScreen },
                    { icon: List, label: 'Playlists', target: 'playlists' as ProPreviewScreen },
                    { icon: RotateCcw, label: 'Replay', target: 'replay' as ProPreviewScreen },
                  ].map((item) => {
                    const Icon = item.icon;
                    return (
                      <button
                        key={item.label}
                        type="button"
                        onClick={() => setScreen(item.target)}
                        className="flex-1 py-3 px-2 flex flex-col items-center justify-center gap-1 hover:bg-[#00E5FF]/15 text-[#94A3B8] hover:text-[#00E5FF] transition-colors cursor-pointer"
                      >
                        <Icon className="w-4 h-4" />
                        <span className="text-[11px] font-medium">{item.label}</span>
                      </button>
                    );
                  })}
                </div>
              </aside>
            )}

            {/* Right Main Browse Content */}
            <div className="flex-1 p-5 sm:p-6 flex flex-col gap-5">
              {/* Top Header */}
              <div className="flex flex-wrap items-center justify-between gap-3">
                <button
                  type="button"
                  onClick={() => setScreen('playlists')}
                  className="flex items-center gap-3 text-left cursor-pointer"
                >
                  <div className="w-10 h-10 rounded-full bg-[#0F172A] border border-[#1E293B] flex items-center justify-center">
                    <User className="w-5 h-5 text-[#00E5FF]" />
                  </div>
                  <div>
                    <div className="text-base sm:text-lg font-bold text-white">
                      {activePlaylist ? activePlaylist.name : 'Playlist unavailable'}
                    </div>
                    <div className="flex items-center gap-2 text-xs text-[#94A3B8]">
                      <span
                        className={`w-2 h-2 rounded-full ${
                          activePlaylist ? 'bg-emerald-400' : 'bg-red-500'
                        }`}
                      />
                      <span>{activePlaylist ? 'Active' : 'Playlist Needs attention'}</span>
                      <span className="px-2 py-0.5 rounded-full bg-[#A855F7]/20 text-[#A855F7] text-[10px] font-bold">
                        {planBadge}
                      </span>
                    </div>
                  </div>
                </button>

                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={() => setShowExitModal(true)}
                    className="px-3 py-1.5 rounded-xl bg-[#0F172A] border border-[#1E293B] text-xs text-[#94A3B8] hover:text-white cursor-pointer"
                  >
                    Quitter
                  </button>
                  <button
                    type="button"
                    onClick={() => setScreen('upgrade')}
                    className="px-4 py-1.5 rounded-xl diamond-gradient-cta diamond-neon-glow text-white text-xs font-bold cursor-pointer"
                  >
                    Upgrade Plan
                  </button>
                  <span className="px-3 py-1.5 rounded-xl bg-[#0F172A] border border-[#1E293B] text-xs font-semibold text-white">
                    {activePlaylist ? '1/1' : '0/1'}
                  </span>
                  <button
                    type="button"
                    onClick={() => setScreen('playlists')}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#0F172A] border border-[#1E293B] text-xs text-slate-200 hover:border-[#00E5FF]/50 cursor-pointer"
                  >
                    <HelpCircle className="w-3.5 h-3.5 text-[#00E5FF]" />
                    Need Help?
                  </button>
                </div>
              </div>

              <div className="text-[11px] font-bold tracking-[0.2em] text-[#00E5FF]">BROWSE</div>

              {/* 3 Full-Height Cinematic Artwork Cards */}
              <div
                className={`grid gap-4 flex-1 ${
                  viewportMode === 'mobile' ? 'grid-cols-1' : 'grid-cols-1 md:grid-cols-3'
                }`}
              >
                {[
                  {
                    title: 'Live TV',
                    sub: 'Live channels',
                    img: LIVE_TV_ART,
                    target: 'live-tv' as ProPreviewScreen,
                  },
                  {
                    title: 'Movies',
                    sub: 'Latest & hits',
                    img: MOVIES_ART,
                    target: 'live-tv' as ProPreviewScreen,
                  },
                  {
                    title: 'Series',
                    sub: 'Binge-worthy',
                    img: SERIES_ART,
                    target: 'live-tv' as ProPreviewScreen,
                  },
                ].map((card) => (
                  <button
                    key={card.title}
                    type="button"
                    onClick={() => setScreen(card.target)}
                    className={`group relative rounded-2xl overflow-hidden border border-[#1E293B] hover:border-[#00E5FF] hover:shadow-[0_0_20px_rgba(0,229,255,0.35)] text-left transition-all cursor-pointer ${
                      viewportMode === 'mobile' ? 'min-h-[150px]' : 'min-h-[340px]'
                    }`}
                  >
                    <img
                      src={card.img}
                      alt={card.title}
                      className="w-full h-full object-cover absolute inset-0 group-hover:scale-105 transition-transform duration-500"
                    />
                    <div className="absolute inset-0 bg-gradient-to-t from-[#070B14] via-[#070B14]/35 to-transparent" />
                    <div className="absolute top-3.5 right-3.5 w-8 h-8 rounded-full bg-[#070B14]/70 border border-[#00E5FF]/40 flex items-center justify-center text-[#00E5FF]">
                      <ArrowUpRight className="w-4 h-4" />
                    </div>
                    <div className="absolute bottom-5 left-5">
                      <div className="text-2xl font-extrabold text-white">{card.title}</div>
                      <div className="text-xs text-[#94A3B8]">{card.sub}</div>
                    </div>
                  </button>
                ))}
              </div>
            </div>

            {/* Mobile Portrait Bottom Navigation Bar */}
            {viewportMode === 'mobile' && (
              <nav className="bg-[#0F172A] border-t border-[#1E293B] px-2 py-2 grid grid-cols-5 gap-1">
                {[
                  { icon: Tv, label: 'Device', target: 'upgrade' as ProPreviewScreen },
                  { icon: RefreshCw, label: 'Reload', target: 'splash' as ProPreviewScreen },
                  { icon: Settings, label: 'Settings', target: 'settings' as ProPreviewScreen },
                  { icon: List, label: 'Playlists', target: 'playlists' as ProPreviewScreen },
                  { icon: RotateCcw, label: 'Replay', target: 'replay' as ProPreviewScreen },
                ].map((item) => {
                  const Icon = item.icon;
                  return (
                    <button
                      key={item.label}
                      type="button"
                      onClick={() => setScreen(item.target)}
                      className="py-1.5 flex flex-col items-center justify-center gap-1 text-[#94A3B8] hover:text-[#00E5FF] cursor-pointer"
                    >
                      <Icon className="w-4 h-4" />
                      <span className="text-[10px] font-medium">{item.label}</span>
                    </button>
                  );
                })}
              </nav>
            )}
          </div>
        )}

        {/* =============================================================== */}
        {/* 3. PLAYLISTS / GET STARTED QR SPLIT SCREEN                      */}
        {/* =============================================================== */}
        {screen === 'playlists' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 flex-1 min-h-[540px]">
            <div className="lg:col-span-5 diamond-gradient-cta p-7 flex flex-col items-center justify-between gap-4">
              <div className="flex flex-col items-center gap-2">
                <div className="p-2.5 bg-white rounded-2xl shadow-lg">
                  <QrCodeSvg
                    value={`https://diamondplus.ai.studio/playlist?mac=${device.macAddress}&key=${device.deviceKey}`}
                    size={132}
                  />
                </div>
                <span className="text-xs font-bold text-white text-center">
                  Scan or visit https://diamondplus.ai.studio/playlist
                </span>
              </div>

              <div className="w-full rounded-2xl bg-[#070B14]/90 border border-[#1E293B] p-4 space-y-2.5">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-bold text-[#00E5FF] tracking-wider">
                    DEVICE ACCESS
                  </span>
                  <span className="px-2 py-0.5 rounded-full border border-[#00E5FF]/40 text-[10px] text-[#00E5FF] font-bold">
                    VERIFIED
                  </span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#94A3B8]">MAC Address</span>
                  <span className="font-mono font-bold text-white">{device.macAddress}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#94A3B8]">Access Key</span>
                  <span className="font-mono font-bold text-white">{device.deviceKey}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#94A3B8]">Plan</span>
                  <span className="font-bold text-[#00E5FF]">{planBadge}</span>
                </div>
              </div>

              <div className="w-full space-y-2 text-center">
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() =>
                      handleCopy('URL Web Portal', 'https://diamondplus.ai.studio/playlist')
                    }
                    className="flex-1 py-2.5 rounded-xl bg-[#070B14] text-[#00E5FF] border border-[#00E5FF]/40 text-xs font-bold cursor-pointer"
                  >
                    https://diamondplus.ai.studio/playlist
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      handleCopy('URL Web Portal', 'https://diamondplus.ai.studio/playlist')
                    }
                    className="w-11 rounded-xl bg-[#070B14] text-[#00E5FF] border border-[#00E5FF]/40 flex items-center justify-center cursor-pointer"
                    aria-label="Copier"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                </div>
                <p className="text-[11px] text-white/90 font-medium">
                  DIAMONDPlus doesn&apos;t sell or provide playlists.
                </p>
              </div>
            </div>

            <div className="lg:col-span-7 bg-[#070B14] p-7 sm:p-8 flex flex-col justify-between gap-6">
              <div className="space-y-5">
                <div className="flex items-center justify-between">
                  <div className="inline-flex items-center gap-2.5 text-lg font-extrabold text-white">
                    <span className="inline-flex w-9 h-9 rounded-xl overflow-hidden shrink-0 ring-1 ring-[#00E5FF]/50 diamond-neon-glow bg-[#070B14]">
                      <img
                        src={DIAMOND_ICON}
                        alt="DIAMONDPlus"
                        className="w-full h-full object-cover scale-[1.18]"
                      />
                    </span>
                    <span>
                      <span className="text-white">DIAMOND</span>
                      <span className="text-[#00E5FF]">Plus</span>
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => setScreen('home')}
                    className="w-9 h-9 rounded-full bg-[#0F172A] border border-[#1E293B] hover:border-[#00E5FF]/60 flex items-center justify-center text-white cursor-pointer"
                  >
                    <X className="w-4 h-4" />
                  </button>
                </div>

                <div>
                  <h2 className="text-3xl font-extrabold text-white">Get Started</h2>
                  <p className="text-xs text-[#94A3B8]">Scan the QR or visit the site</p>
                </div>

                <div className="flex items-center gap-5 pt-2">
                  <div className="flex flex-col items-center gap-2">
                    <div className="w-16 h-16 rounded-2xl bg-[#0F172A] border border-dashed border-[#00E5FF]/50 flex items-center justify-center text-[#00E5FF]">
                      <Plus className="w-6 h-6" />
                    </div>
                    <span className="text-xs text-white font-medium">Add Playlist</span>
                  </div>

                  {playlists.length === 0 ? (
                    <div className="space-y-1">
                      <div className="text-sm font-semibold text-[#94A3B8]">
                        No playlists available
                      </div>
                      <div className="text-xs text-slate-500">Scan the QR to get started</div>
                    </div>
                  ) : (
                    <div className="flex-1 space-y-2">
                      {playlists.map((pl) => (
                        <div
                          key={pl.id}
                          className="rounded-xl bg-[#0F172A] border border-[#00E5FF]/50 px-4 py-2.5 flex items-center justify-between"
                        >
                          <div>
                            <div className="text-xs font-bold text-white">{pl.name}</div>
                            <div className="text-[11px] text-[#00E5FF] uppercase">{pl.type}</div>
                          </div>
                          <CheckCircle2 className="w-4 h-4 text-[#00E5FF]" />
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>

              <div className="space-y-3">
                <div className="rounded-xl bg-[#0F172A] border border-[#1E293B] px-4 py-3 flex items-center justify-between">
                  <span className="text-sm font-semibold text-white">Auto load playlist</span>
                  <button
                    type="button"
                    onClick={() => setAutoLoad((v) => !v)}
                    className={`w-11 h-6 rounded-full transition-colors p-0.5 cursor-pointer ${
                      autoLoad ? 'bg-[#00E5FF]' : 'bg-slate-700'
                    }`}
                  >
                    <div
                      className={`w-5 h-5 rounded-full bg-white transition-transform ${
                        autoLoad ? 'translate-x-5' : 'translate-x-0'
                      }`}
                    />
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() => setScreen('splash')}
                  className="w-full py-3.5 rounded-xl diamond-gradient-cta diamond-neon-glow hover:brightness-110 text-white text-sm font-extrabold inline-flex items-center justify-center gap-2 cursor-pointer"
                >
                  <RefreshCw className="w-4 h-4" />
                  Reload Playlists
                </button>
              </div>
            </div>
          </div>
        )}

        {/* =============================================================== */}
        {/* 4. UPGRADE / ACTIVATE SCREEN                                    */}
        {/* =============================================================== */}
        {screen === 'upgrade' && (
          <div className="p-7 sm:p-9 flex flex-col justify-between flex-1 gap-6 min-h-[540px]">
            <div className="flex items-center justify-between">
              <div className="inline-flex items-center gap-2.5 text-lg font-extrabold text-white">
                <span className="inline-flex w-9 h-9 rounded-xl overflow-hidden shrink-0 ring-1 ring-[#00E5FF]/50 diamond-neon-glow bg-[#070B14]">
                  <img
                    src={DIAMOND_ICON}
                    alt="DIAMONDPlus"
                    className="w-full h-full object-cover scale-[1.18]"
                  />
                </span>
                <span>
                  <span className="text-white">DIAMOND</span>
                  <span className="text-[#00E5FF]">Plus</span>
                </span>
              </div>
              <button
                type="button"
                onClick={() => setScreen('home')}
                className="w-9 h-9 rounded-full bg-[#0F172A] border border-[#1E293B] hover:border-[#00E5FF]/60 flex items-center justify-center text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
              <div className="lg:col-span-5 space-y-5">
                <span className="inline-block px-3 py-1 rounded-full bg-[#00E5FF]/15 border border-[#00E5FF]/50 text-[10px] font-bold tracking-wider text-[#00E5FF]">
                  • YOUR PLAYER, UPGRADED
                </span>
                <h2 className="text-3xl sm:text-4xl font-extrabold leading-tight">
                  <span className="text-white block">Your entertainment.</span>
                  <span className="text-[#00E5FF] block">Without limits.</span>
                </h2>
                <p className="text-sm text-[#94A3B8]">Full player access on this device</p>

                <div className="rounded-2xl diamond-glass p-4 flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[10px] text-[#94A3B8]">MAC Address</div>
                    <div className="text-xs font-mono font-bold text-white">{device.macAddress}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleCopy('MAC', device.macAddress)}
                    className="text-[#94A3B8] hover:text-[#00E5FF] cursor-pointer"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                  <div className="border-l border-[#1E293B] pl-3">
                    <div className="text-[10px] text-[#94A3B8]">Device Key</div>
                    <div className="text-xs font-mono font-bold text-white">{device.deviceKey}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleCopy('Device Key', device.deviceKey)}
                    className="text-[#94A3B8] hover:text-[#00E5FF] cursor-pointer"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() => setScreen('splash')}
                  className="inline-flex items-center gap-2 text-xs text-[#94A3B8] hover:text-[#00E5FF] cursor-pointer"
                >
                  <RefreshCw className="w-3.5 h-3.5" />
                  Already activated? Check again
                </button>
              </div>

              <div className="lg:col-span-7 rounded-2xl diamond-glass p-6 sm:p-7 space-y-5">
                <div>
                  <h3 className="text-xl font-extrabold text-white">
                    Activate <span className="text-white">DIAMOND</span>
                    <span className="text-[#00E5FF]">Plus</span>
                  </h3>
                  <p className="text-xs text-[#94A3B8]">Per-device access. Not a subscription.</p>
                </div>

                <div className="grid grid-cols-2 gap-3">
                  <button
                    type="button"
                    onClick={() => setSelectedPlan('yearly')}
                    className={`rounded-xl p-4 text-left border transition-all cursor-pointer ${
                      selectedPlan === 'yearly'
                        ? 'bg-[#00E5FF]/15 border-[#00E5FF] diamond-neon-glow'
                        : 'bg-[#070B14] border-[#1E293B]'
                    }`}
                  >
                    <div className="flex items-center gap-2 text-xs font-bold text-white mb-2">
                      {selectedPlan === 'yearly' ? (
                        <CheckCircle2 className="w-4 h-4 text-[#00E5FF]" />
                      ) : (
                        <span className="w-4 h-4 rounded-full border border-slate-600 inline-block" />
                      )}
                      1 Year
                    </div>
                    <div
                      className={`text-xl font-extrabold ${
                        selectedPlan === 'yearly' ? 'text-[#00E5FF]' : 'text-white'
                      }`}
                    >
                      40,00 MAD
                    </div>
                  </button>

                  <button
                    type="button"
                    onClick={() => setSelectedPlan('lifetime')}
                    className={`rounded-xl p-4 text-left border transition-all cursor-pointer ${
                      selectedPlan === 'lifetime'
                        ? 'bg-[#00E5FF]/15 border-[#00E5FF] diamond-neon-glow'
                        : 'bg-[#070B14] border-[#1E293B]'
                    }`}
                  >
                    <div className="flex items-center gap-2 text-xs font-bold text-white mb-2">
                      {selectedPlan === 'lifetime' ? (
                        <CheckCircle2 className="w-4 h-4 text-[#00E5FF]" />
                      ) : (
                        <span className="w-4 h-4 rounded-full border border-slate-600 inline-block" />
                      )}
                      Lifetime
                    </div>
                    <div
                      className={`text-xl font-extrabold ${
                        selectedPlan === 'lifetime' ? 'text-[#00E5FF]' : 'text-white'
                      }`}
                    >
                      114,99 MAD
                    </div>
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() =>
                    handleCopy('Portail Activation', 'https://diamondplus.ai.studio/playlist')
                  }
                  className="w-full py-3.5 rounded-xl diamond-gradient-cta diamond-neon-glow hover:brightness-110 text-white text-sm font-extrabold inline-flex items-center justify-center gap-2 cursor-pointer"
                >
                  <Globe className="w-4 h-4" />
                  https://diamondplus.ai.studio/playlist ↗
                </button>

                <button
                  type="button"
                  onClick={() => setScreen('home')}
                  className="w-full py-3 rounded-xl bg-[#070B14] border border-[#1E293B] hover:border-[#00E5FF]/50 text-white text-xs font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
                >
                  <Shield className="w-4 h-4 text-[#00E5FF]" />
                  Continue with {selectedPlan === 'lifetime' ? 'Lifetime' : '1 Year'}
                </button>
              </div>
            </div>

            <p className="text-center text-[11px] text-[#94A3B8]">
              DIAMONDPlus does not sell playlists. Activation only unlocks the player app on this
              device.
            </p>
          </div>
        )}

        {/* =============================================================== */}
        {/* 5. SETTINGS 2-PANE MODAL (All 5 Tabs)                           */}
        {/* =============================================================== */}
        {screen === 'settings' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 p-6 flex-1 min-h-[540px]">
            {/* Left Sidebar */}
            <div className="lg:col-span-4 rounded-2xl diamond-glass p-4 space-y-2.5">
              <div className="flex items-center gap-3 pb-3 border-b border-[#1E293B]">
                <div className="w-9 h-9 rounded-xl bg-[#00E5FF]/15 border border-[#00E5FF]/40 flex items-center justify-center text-[#00E5FF]">
                  <Settings className="w-4 h-4" />
                </div>
                <span className="text-lg font-extrabold text-white">Settings</span>
              </div>

              {(
                [
                  { id: 'account', label: 'Account', icon: User },
                  { id: 'language', label: 'Language', icon: Globe },
                  { id: 'hide', label: 'Hide Categories', icon: EyeOff },
                  { id: 'parental', label: 'Parental Control', icon: Shield },
                  { id: 'clear', label: 'Clear Data', icon: Trash2 },
                ] as const
              ).map((tab) => {
                const Icon = tab.icon;
                const active = settingsTab === tab.id;
                return (
                  <button
                    key={tab.id}
                    type="button"
                    onClick={() => setSettingsTab(tab.id)}
                    className={`w-full rounded-xl p-3 flex items-center gap-3 border text-left transition-all cursor-pointer ${
                      active
                        ? 'bg-[#00E5FF]/15 border-[#00E5FF] text-white diamond-neon-glow'
                        : 'bg-[#070B14]/70 border-[#1E293B] text-[#94A3B8] hover:text-white'
                    }`}
                  >
                    {active && <span className="w-1 h-5 rounded-full bg-[#00E5FF]" />}
                    <Icon className={`w-4 h-4 ${active ? 'text-[#00E5FF]' : ''}`} />
                    <span className="text-sm font-semibold">{tab.label}</span>
                  </button>
                );
              })}
            </div>

            {/* Right Settings Detail Panel */}
            <div className="lg:col-span-8 rounded-2xl diamond-glass p-6 space-y-5">
              <div className="flex items-start justify-between border-b border-[#1E293B] pb-4">
                <div>
                  <h2 className="text-xl font-extrabold text-white">
                    {settingsTab === 'account' && 'Account Info'}
                    {settingsTab === 'language' && 'Language'}
                    {settingsTab === 'hide' && 'Hide Categories'}
                    {settingsTab === 'parental' && 'Parental Control'}
                    {settingsTab === 'clear' && 'Clear Data'}
                  </h2>
                  <p className="text-xs text-[#94A3B8] mt-0.5">
                    {settingsTab === 'account' && 'Manage your device and playlist access'}
                    {settingsTab === 'language' && 'Select your preferred language'}
                    {settingsTab === 'hide' &&
                      'Open a category manager to show, hide, and reorder categories'}
                    {settingsTab === 'parental' && 'Lock adult categories and streams behind a PIN'}
                    {settingsTab === 'clear' &&
                      'Remove cached data from your device. This action cannot be undone.'}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setScreen('home')}
                  className="w-9 h-9 rounded-full bg-[#070B14] border border-[#1E293B] hover:border-[#00E5FF]/60 flex items-center justify-center text-white cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {settingsTab === 'account' && (
                <div className="space-y-4">
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-4 space-y-3">
                      <div className="text-sm font-bold text-white flex items-center gap-2">
                        <Tv className="w-4 h-4 text-[#00E5FF]" />
                        Device Info
                      </div>
                      <div className="space-y-1">
                        <div className="text-[11px] text-[#94A3B8]">MAC</div>
                        <button
                          type="button"
                          onClick={() => handleCopy('MAC', device.macAddress)}
                          className="w-full rounded-lg bg-[#0F172A] border border-[#1E293B] px-3 py-2 flex items-center justify-between text-xs font-mono text-white cursor-pointer"
                        >
                          <span>{device.macAddress}</span>
                          <span className="text-[#00E5FF] inline-flex items-center gap-1 font-sans">
                            <Copy className="w-3 h-3" /> Copy
                          </span>
                        </button>
                      </div>
                      <div className="space-y-1">
                        <div className="text-[11px] text-[#94A3B8]">Device Key</div>
                        <button
                          type="button"
                          onClick={() => handleCopy('Device Key', device.deviceKey)}
                          className="w-full rounded-lg bg-[#0F172A] border border-[#1E293B] px-3 py-2 flex items-center justify-between text-xs font-mono text-white cursor-pointer"
                        >
                          <span>{device.deviceKey}</span>
                          <span className="text-[#00E5FF] inline-flex items-center gap-1 font-sans">
                            <Copy className="w-3 h-3" /> Copy
                          </span>
                        </button>
                      </div>
                    </div>

                    <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-4 space-y-3">
                      <div className="text-sm font-bold text-white flex items-center gap-2">
                        <User className="w-4 h-4 text-emerald-400" />
                        Playlist Info
                      </div>
                      <div className="flex justify-between text-xs">
                        <span className="text-[#94A3B8]">Username</span>
                        <span className="text-white font-bold">
                          {activePlaylist?.username || activePlaylist?.name || '—'}
                        </span>
                      </div>
                      <div className="flex justify-between text-xs">
                        <span className="text-[#94A3B8]">Status</span>
                        <span className="text-emerald-400 font-bold">Active</span>
                      </div>
                      <div className="flex justify-between text-xs">
                        <span className="text-[#94A3B8]">Expires In</span>
                        <span className="text-white font-bold">Unlimited</span>
                      </div>
                    </div>
                  </div>

                  <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-4 space-y-2.5">
                    <div className="text-sm font-bold text-white flex items-center gap-2">
                      <Shield className="w-4 h-4 text-[#00E5FF]" />
                      App Info Status
                    </div>
                    <div className="flex justify-between items-center text-xs">
                      <span className="text-[#94A3B8]">Status</span>
                      <span className="px-2.5 py-1 rounded-lg bg-[#00E5FF]/15 text-[#00E5FF] font-bold">
                        {getLicenseLabel(device.licenseType)}
                      </span>
                    </div>
                    <div className="flex justify-between text-xs">
                      <span className="text-[#94A3B8]">Website</span>
                      <span className="text-[#00E5FF] underline font-bold">
                        https://diamondplus.ai.studio/playlist
                      </span>
                    </div>
                  </div>
                </div>
              )}

              {settingsTab === 'language' && (
                <div className="space-y-4">
                  <div className="rounded-xl bg-[#00E5FF]/15 border border-[#00E5FF]/60 p-4 flex items-center justify-between">
                    <div>
                      <div className="text-[10px] font-bold text-[#94A3B8]">CURRENT LANGUAGE</div>
                      <div className="text-base font-extrabold text-white">{selectedLangName}</div>
                    </div>
                    <Check className="w-5 h-5 text-[#00E5FF]" />
                  </div>
                  <div className="grid grid-cols-2 gap-3">
                    {LANGUAGES.map((lang) => {
                      const active = selectedLangName === lang.name;
                      return (
                        <button
                          key={lang.name}
                          type="button"
                          onClick={() => {
                            setSelectedLangName(lang.name);
                            void onUpdateDeviceSettings({ language: lang.code });
                          }}
                          className={`rounded-xl px-4 py-3 border flex items-center justify-between text-left cursor-pointer ${
                            active
                              ? 'bg-[#00E5FF]/15 border-[#00E5FF]'
                              : 'bg-[#070B14] border-[#1E293B]'
                          }`}
                        >
                          <div className="flex items-center gap-3">
                            <span className="text-lg">{lang.flag}</span>
                            <div>
                              <div className="text-xs font-bold text-white">{lang.name}</div>
                              <div className="text-[11px] text-[#94A3B8]">{lang.sub}</div>
                            </div>
                          </div>
                          {active ? (
                            <CheckCircle2 className="w-4 h-4 text-[#00E5FF]" />
                          ) : (
                            <span className="w-4 h-4 rounded-full border border-slate-600" />
                          )}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {settingsTab === 'hide' && (
                <div className="space-y-3">
                  {[
                    { title: 'Live TV', sub: 'Show, hide, and reorder live TV categories', icon: Tv },
                    { title: 'Movies', sub: 'Show, hide, and reorder movie categories', icon: Film },
                    { title: 'Series', sub: 'Show, hide, and reorder series categories', icon: Play },
                  ].map((row) => {
                    const Icon = row.icon;
                    return (
                      <div
                        key={row.title}
                        className="rounded-xl bg-[#070B14] border border-[#1E293B] px-4 py-3.5 flex items-center justify-between"
                      >
                        <div className="flex items-center gap-3">
                          <div className="w-9 h-9 rounded-lg bg-[#0F172A] flex items-center justify-center text-[#00E5FF]">
                            <Icon className="w-4 h-4" />
                          </div>
                          <div>
                            <div className="text-sm font-bold text-white">{row.title}</div>
                            <div className="text-xs text-[#94A3B8]">{row.sub}</div>
                          </div>
                        </div>
                        <div className="flex items-center gap-2">
                          <span className="px-2.5 py-1 rounded-lg bg-[#00E5FF]/15 text-[#00E5FF] text-xs font-bold">
                            0 categories
                          </span>
                          <ChevronRight className="w-4 h-4 text-[#94A3B8]" />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              {settingsTab === 'parental' && (
                <div className="space-y-3">
                  <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-4 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <Shield className="w-5 h-5 text-[#94A3B8]" />
                      <div>
                        <div className="text-[10px] font-bold text-[#94A3B8]">PARENTAL LOCK</div>
                        <div className="text-sm font-bold text-white">
                          {parentalEnabled ? `Enabled (PIN: ${device.parentalPin})` : 'Disabled'}
                        </div>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => setParentalEnabled((v) => !v)}
                      className={`px-3 py-1.5 rounded-lg text-xs font-bold cursor-pointer ${
                        parentalEnabled
                          ? 'bg-emerald-500/20 text-emerald-300'
                          : 'bg-[#0F172A] border border-[#1E293B] text-slate-300'
                      }`}
                    >
                      {parentalEnabled ? 'Disable' : 'Enable'}
                    </button>
                  </div>
                  <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-4 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <div className="w-9 h-9 rounded-lg bg-[#00E5FF]/15 flex items-center justify-center text-[#00E5FF]">
                        <Lock className="w-4 h-4" />
                      </div>
                      <div>
                        <div className="text-sm font-bold text-white">Setup Parental PIN</div>
                        <div className="text-xs text-[#94A3B8]">
                          Choose a PIN to secure adult streams
                        </div>
                      </div>
                    </div>
                    <ChevronRight className="w-4 h-4 text-[#94A3B8]" />
                  </div>
                </div>
              )}

              {settingsTab === 'clear' && (
                <div className="space-y-4">
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                    {[
                      {
                        title: 'Recently Watching',
                        desc: 'Clear your recently watched history for Live TV, Movies, and Series',
                      },
                      {
                        title: 'Favorites',
                        desc: 'Remove all saved favorites from Live TV, Movies, and Series',
                      },
                      {
                        title: 'Watch Progress',
                        desc: 'Clear saved playback positions for Movies and Series episodes',
                      },
                    ].map((card) => (
                      <div
                        key={card.title}
                        className="rounded-xl bg-[#0A1614] border border-emerald-500/40 p-4 flex flex-col justify-between gap-4"
                      >
                        <div className="space-y-2">
                          <div className="w-8 h-8 rounded-lg bg-emerald-500/15 flex items-center justify-center text-emerald-400">
                            <Check className="w-4 h-4" />
                          </div>
                          <div className="text-sm font-bold text-white">{card.title}</div>
                          <p className="text-[11px] text-[#94A3B8] leading-relaxed">{card.desc}</p>
                        </div>
                        <div className="w-full py-2 rounded-lg bg-emerald-500/15 text-emerald-400 text-xs font-bold text-center">
                          No Data
                        </div>
                      </div>
                    ))}
                  </div>

                  <div className="rounded-xl bg-red-500/10 border border-red-500/40 p-4 flex items-center justify-between gap-4">
                    <div className="flex items-center gap-3">
                      <div className="w-9 h-9 rounded-lg bg-red-500/20 flex items-center justify-center text-red-400">
                        <Trash2 className="w-4 h-4" />
                      </div>
                      <div>
                        <div className="text-sm font-bold text-white">Clear All Playlists Data</div>
                        <div className="text-xs text-[#94A3B8]">
                          Wipes favorites, history and progress across every playlist
                        </div>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() =>
                        void onUpdateDeviceSettings({ cacheClearedAt: new Date().toISOString() })
                      }
                      className="px-4 py-2 rounded-lg bg-red-500/20 border border-red-500/40 text-red-300 text-xs font-bold whitespace-nowrap cursor-pointer"
                    >
                      Clear All
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* =============================================================== */}
        {/* 6. LIVE TV & REPLAY 3-COLUMN SCREEN                             */}
        {/* =============================================================== */}
        {(screen === 'live-tv' || screen === 'replay') && (
          <div className="flex flex-col flex-1 min-h-[540px]">
            <div className="px-5 py-3 bg-[#0F172A]/90 border-b border-[#1E293B] flex items-center gap-4">
              <button
                type="button"
                onClick={() => setScreen('home')}
                className="inline-flex items-center gap-1 text-base font-extrabold text-white cursor-pointer"
              >
                <ChevronLeft className="w-5 h-5 text-[#00E5FF]" />
                {screen === 'replay' ? 'Replay' : 'Live TV'}
              </button>
              <span className="hidden sm:inline-flex items-center gap-2 text-xs font-extrabold text-white">
                <span className="inline-flex w-7 h-7 rounded-lg overflow-hidden shrink-0 ring-1 ring-[#00E5FF]/50 bg-[#070B14]">
                  <img
                    src={DIAMOND_ICON}
                    alt="DIAMONDPlus"
                    className="w-full h-full object-cover scale-[1.18]"
                  />
                </span>
                <span>
                  <span className="text-white">DIAMOND</span>
                  <span className="text-[#00E5FF]">Plus</span>
                </span>
              </span>
              <div className="relative flex-1 max-w-xl">
                <Search className="w-4 h-4 text-[#94A3B8] absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={searchChannels}
                  onChange={(e) => setSearchChannels(e.target.value)}
                  placeholder="Search channels..."
                  className="w-full pl-10 pr-4 py-2 rounded-xl bg-[#070B14] border border-[#1E293B] text-xs text-white placeholder:text-slate-500 focus:outline-none focus:border-[#00E5FF]"
                />
              </div>
              <div className="w-9 h-9 rounded-lg bg-[#070B14] border border-[#1E293B] flex items-center justify-center text-[#00E5FF]">
                <SlidersHorizontal className="w-4 h-4" />
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 flex-1 divide-y md:divide-y-0 md:divide-x divide-[#1E293B]">
              <div className="md:col-span-4 p-4 space-y-3">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-bold tracking-widest text-[#94A3B8]">
                    CATEGORIES
                  </span>
                  <div className="w-7 h-7 rounded-lg bg-[#00E5FF]/15 border border-[#00E5FF]/50 flex items-center justify-center text-[#00E5FF]">
                    <Layers className="w-3.5 h-3.5" />
                  </div>
                </div>
                {screen === 'live-tv' && (
                  <div className="space-y-1.5">
                    {['All Channels', 'Sports 4K', 'Cinema & Movies', 'Documentaries'].map(
                      (c, i) => (
                        <div
                          key={c}
                          className={`px-3 py-2.5 rounded-xl text-xs font-semibold ${
                            i === 0
                              ? 'bg-[#00E5FF]/15 border border-[#00E5FF] text-[#00E5FF] diamond-neon-glow'
                              : 'text-[#94A3B8]'
                          }`}
                        >
                          {c}
                        </div>
                      )
                    )}
                  </div>
                )}
              </div>

              <div className="md:col-span-4 p-4 flex flex-col items-center justify-center text-[#94A3B8] gap-2">
                <Tv className="w-8 h-8 text-[#00E5FF]/50" />
                <span className="text-xs font-semibold">
                  {screen === 'replay' ? 'No channels' : '4K HLS Channel Ready'}
                </span>
              </div>

              <div className="md:col-span-4 p-4 flex flex-col items-center justify-center text-[#94A3B8] gap-2">
                <Tv className="w-8 h-8 text-[#A855F7]/50" />
                <span className="text-xs font-semibold">Select a channel</span>
              </div>
            </div>
          </div>
        )}

        {/* Exit Application Modal Overlay */}
        {showExitModal && (
          <div className="absolute inset-0 bg-[#070B14]/80 backdrop-blur-sm flex items-center justify-center p-6 z-20">
            <div className="w-full max-w-sm rounded-2xl diamond-glass overflow-hidden shadow-2xl">
              <div className="px-5 py-4 border-b border-[#1E293B] flex items-center gap-3">
                <span className="w-8 h-8 rounded-lg bg-[#00E5FF]/15 text-[#00E5FF] flex items-center justify-center text-sm font-bold">
                  ⏻
                </span>
                <span className="text-base font-extrabold text-white">Exit Application</span>
              </div>
              <div className="p-5 space-y-5">
                <p className="text-sm text-[#94A3B8]">Are you sure you want to quit?</p>
                <div className="flex items-center justify-end gap-3">
                  <button
                    type="button"
                    onClick={() => setShowExitModal(false)}
                    className="px-4 py-2 rounded-xl border border-[#00E5FF]/60 text-xs font-bold text-white cursor-pointer"
                  >
                    Cancel
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowExitModal(false)}
                    className="px-5 py-2 rounded-xl bg-[#EF4444] text-xs font-bold text-white cursor-pointer"
                  >
                    Confirm
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}
      </div>
    </section>
  );
};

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
  Search,
  Settings,
  Shield,
  SlidersHorizontal,
  Star,
  Trash2,
  Trophy,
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
  | 'sports';

type SettingsTabId = 'account' | 'language' | 'hide' | 'parental' | 'clear';

const LIVE_TV_ART = '/src/assets/images/browse_live_tv_card_1796080640481.jpg';
const MOVIES_ART = '/src/assets/images/browse_movies_card_1796080642043.jpg';
const SERIES_ART = '/src/assets/images/browse_series_card_1796080642335.jpg';
const DIAMOND_ICON = '/assets/aistudio/1798293681493_b7d5f257.jpg';

const LANGUAGES = [
  { flag: '🇬🇧', name: 'English', sub: 'English', code: 'en' as AppLanguage },
  { flag: '🇫🇷', name: 'Français', sub: 'French', code: 'fr' as AppLanguage },
  { flag: '🇸🇦', name: 'Arabic', sub: 'Arabic', code: 'ar' as AppLanguage },
  { flag: '🇪🇸', name: 'Español', sub: 'Spanish', code: 'es' as AppLanguage },
  { flag: '🇵🇹', name: 'Português', sub: 'Portuguese', code: 'pt' as AppLanguage },
  { flag: '🇷🇺', name: 'Russkiy', sub: 'Russian', code: 'ru' as AppLanguage },
  { flag: '🇮🇹', name: 'Italiano', sub: 'Italian', code: 'it' as AppLanguage },
  { flag: '🇬🇷', name: 'Ellinika', sub: 'Greek', code: 'el' as AppLanguage },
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

  const [selectedSportCat, setSelectedSportCat] = useState<'all' | 'favorites' | 'football' | 'nba' | 'tennis' | 'combat'>('all');
  const [selectedSportDay, setSelectedSportDay] = useState<'yesterday' | 'today' | 'tomorrow' | 'mon'>('today');
  const [selectedSportLeague, setSelectedSportLeague] = useState<string | null>(null);
  const [favSportTeams, setFavSportTeams] = useState<string[]>(['Manchester City', 'Los Angeles Lakers']);
  const [favSportLeagues, setFavSportLeagues] = useState<string[]>(['English Premier League', 'NBA']);
  const [selectedMatchId, setSelectedMatchId] = useState('mci-che');
  const [sportChannelQuery, setSportChannelQuery] = useState('');

  const screenTabs: { id: ProPreviewScreen; label: string }[] = [
    { id: 'home', label: 'Accueil Browse' },
    { id: 'sports', label: 'Sports Hub' },
    { id: 'splash', label: 'Chargement Split' },
    { id: 'playlists', label: 'Playlists & QR' },
    { id: 'upgrade', label: 'Upgrade Plan' },
    { id: 'settings', label: 'Settings (5 onglets)' },
    { id: 'live-tv', label: 'Live TV' },
  ];

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-10 sm:py-12 space-y-6 animate-fade-up">
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div className="space-y-1">
          <div className="text-xs font-mono font-bold text-[#E2AF3B]">
            Diamond+ · Aperçu interactif multi-écrans (TV, Tablette & Mobile)
          </div>
          <h1 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
            Interface <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span> Obsidian &amp; Or
          </h1>
          <p className="text-sm text-[#9BA3B0]">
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
                    ? 'diamond-gold-gradient text-[#0D1017] diamond-neon-glow'
                    : 'text-[#9BA3B0] hover:text-white'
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
                    ? 'diamond-gradient-cta diamond-neon-glow text-[#0D1017]'
                    : 'diamond-glass text-[#9BA3B0] hover:text-[#0D1017] hover:border-[#E2AF3B]/50'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
        </div>
      </div>

      {copiedText && (
        <div className="text-xs text-[#E2AF3B] bg-[#1A1F29] border border-[#E2AF3B]/40 diamond-neon-glow rounded-xl px-4 py-2 inline-flex items-center gap-2">
          <Check className="w-3.5 h-3.5" />
          {copiedText} copié dans le presse-papiers.
        </div>
      )}

      {/* Adaptive TV / Tablet / Mobile Device Frame */}
      <div
        className={`relative rounded-3xl overflow-hidden border border-[#E2AF3B]/28 bg-[#0D1017] shadow-[0_28px_80px_-24px_rgba(0,0,0,0.92)] min-h-[540px] flex flex-col mx-auto transition-all duration-300 ${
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
            <div className="lg:col-span-5 bg-[#0D1017] p-8 flex flex-col items-center justify-evenly gap-6">
              <div className="text-center space-y-2">
                <div className="inline-flex items-center gap-2.5 text-2xl font-extrabold text-white">
                  <span className="inline-flex w-11 h-11 rounded-xl overflow-hidden shrink-0 ring-1 ring-[#E2AF3B]/55 diamond-neon-glow bg-[#0D1017]">
                    <img
                      src={DIAMOND_ICON}
                      alt="Diamond+"
                      className="w-full h-full object-cover object-center scale-[1.18]"
                    />
                  </span>
                  <span>
                    <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span>
                  </span>
                </div>
                <p className="text-xs text-[#9BA3B0]">Watch anywhere · anytime · any device</p>
              </div>

              <div className="w-full max-w-sm rounded-2xl diamond-glass p-5 space-y-3">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-bold tracking-wider text-[#E2AF3B]">
                    DEVICE ACCESS
                  </span>
                  <span className="px-2.5 py-0.5 rounded-full border border-[#E2AF3B]/40 bg-[#E2AF3B]/12 text-[10px] font-bold text-[#E2AF3B]">
                    VERIFIED
                  </span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#9BA3B0]">MAC Address</span>
                  <span className="font-mono font-bold text-white">{device.macAddress}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#9BA3B0]">Access Key</span>
                  <span className="font-mono font-bold text-white">{device.deviceKey}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#9BA3B0]">Plan</span>
                  <span className="font-bold text-[#E2AF3B]">{planBadge}</span>
                </div>
                <div className="pt-3 border-t border-[rgba(110,119,135,0.25)]">
                  <div className="text-[10px] font-bold text-[#9BA3B0]">ACTIVE PLAYLIST</div>
                  <div className="text-xs text-white font-semibold mt-0.5">
                    {activePlaylist ? activePlaylist.name : 'Loading playlist...'}
                  </div>
                </div>
              </div>
            </div>

            <div className="lg:col-span-7 bg-gradient-to-br from-[#1A1F29] via-[#151A23] to-[#0D1017] border-t lg:border-t-0 lg:border-l border-[#E2AF3B]/25 p-8 sm:p-10 flex flex-col justify-center gap-5">
              <div>
                <h2 className="text-3xl font-extrabold text-white">Setting things up</h2>
                <p className="text-sm text-white/85 font-medium">Connecting to server...</p>
              </div>

              <div className="flex items-center gap-4">
                <div className="flex-1 h-2.5 rounded-full bg-[#0D1017]/40 overflow-hidden">
                  <div className="w-[42%] h-full diamond-gold-gradient rounded-full" />
                </div>
                <span className="text-xs font-extrabold text-white">42%</span>
              </div>

              <div className="rounded-2xl bg-[#0D1017]/90 border border-[rgba(110,119,135,0.25)] p-5 divide-y divide-[rgba(110,119,135,0.18)]">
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
                        <RefreshCw className="w-4 h-4 text-[#E2AF3B] animate-spin" />
                      )}
                      {step.state === 'pending' && (
                        <span className="w-4 h-4 rounded-full border border-[rgba(110,119,135,0.4)] inline-block" />
                      )}
                      <span
                        className={
                          step.state === 'done'
                            ? 'text-emerald-400 font-semibold'
                            : step.state === 'loading'
                              ? 'text-white font-semibold'
                              : 'text-[#9BA3B0]'
                        }
                      >
                        {step.label}
                      </span>
                    </div>
                    {step.state === 'done' && (
                      <span className="text-emerald-400 font-semibold">Done</span>
                    )}
                    {step.state === 'loading' && (
                      <span className="text-[#E2AF3B] italic">Loading...</span>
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
              <aside className="w-24 sm:w-28 bg-[#1A1F29]/85 border-r border-[rgba(110,119,135,0.25)] p-3 flex flex-col items-center gap-4 shrink-0">
                <div className="pt-1">
                  <span className="inline-flex w-11 h-11 rounded-xl overflow-hidden bg-[#0D1017] ring-1 ring-[#E2AF3B]/55 diamond-neon-glow">
                    <img
                      src={DIAMOND_ICON}
                      alt="Diamond+"
                      className="w-full h-full object-cover object-center scale-[1.18]"
                    />
                  </span>
                </div>

                <div className="w-full flex-1 rounded-2xl bg-[#0D1017]/80 border border-[rgba(110,119,135,0.25)] divide-y divide-[rgba(110,119,135,0.18)] flex flex-col justify-between overflow-hidden">
                  {[
                    { icon: Trophy, label: 'Sports', target: 'sports' as ProPreviewScreen },
                    { icon: Tv, label: 'Device', target: 'upgrade' as ProPreviewScreen },
                    { icon: RefreshCw, label: 'Reload', target: 'splash' as ProPreviewScreen },
                    { icon: Settings, label: 'Settings', target: 'settings' as ProPreviewScreen },
                    { icon: List, label: 'Playlists', target: 'playlists' as ProPreviewScreen },
                  ].map((item) => {
                    const Icon = item.icon;
                    return (
                      <button
                        key={item.label}
                        type="button"
                        onClick={() => setScreen(item.target)}
                        className="flex-1 py-3 px-2 flex flex-col items-center justify-center gap-1 hover:bg-[#E2AF3B]/15 text-[#9BA3B0] hover:text-[#E2AF3B] transition-colors cursor-pointer"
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
                  <div className="w-10 h-10 rounded-full bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] flex items-center justify-center">
                    <User className="w-5 h-5 text-[#E2AF3B]" />
                  </div>
                  <div>
                    <div className="text-base sm:text-lg font-bold text-white">
                      {activePlaylist ? activePlaylist.name : 'Playlist unavailable'}
                    </div>
                    <div className="flex items-center gap-2 text-xs text-[#9BA3B0]">
                      <span
                        className={`w-2 h-2 rounded-full ${
                          activePlaylist ? 'bg-emerald-400' : 'bg-red-500'
                        }`}
                      />
                      <span>{activePlaylist ? 'Active' : 'Playlist Needs attention'}</span>
                      <span className="px-2 py-0.5 rounded-full bg-[#E2AF3B]/15 text-[#F8DF8C] text-[10px] font-bold">
                        {planBadge}
                      </span>
                    </div>
                  </div>
                </button>

                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={() => setShowExitModal(true)}
                    className="px-3 py-1.5 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] text-xs text-[#9BA3B0] hover:text-white cursor-pointer"
                  >
                    Quitter
                  </button>
                  <button
                    type="button"
                    onClick={() => setScreen('upgrade')}
                    className="px-4 py-1.5 rounded-xl diamond-gradient-cta diamond-neon-glow text-[#0D1017] text-xs font-bold cursor-pointer"
                  >
                    Upgrade Plan
                  </button>
                  <span className="px-3 py-1.5 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] text-xs font-semibold text-white">
                    {activePlaylist ? '1/1' : '0/1'}
                  </span>
                  <button
                    type="button"
                    onClick={() => setScreen('playlists')}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] text-xs text-[#E5E9F0] hover:border-[#E2AF3B]/50 cursor-pointer"
                  >
                    <HelpCircle className="w-3.5 h-3.5 text-[#E2AF3B]" />
                    Need Help?
                  </button>
                </div>
              </div>

              <div className="text-[11px] font-bold tracking-[0.2em] text-[#E2AF3B]">BROWSE</div>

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
                    className={`group relative rounded-2xl overflow-hidden border border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B] hover:shadow-[0_0_28px_-6px_rgba(226,175,59,0.45)] text-left transition-all cursor-pointer ${
                      viewportMode === 'mobile' ? 'min-h-[150px]' : 'min-h-[340px]'
                    }`}
                  >
                    <img
                      src={card.img}
                      alt={card.title}
                      className="w-full h-full object-cover absolute inset-0 group-hover:scale-105 transition-transform duration-500"
                    />
                    <div className="absolute inset-0 bg-gradient-to-t from-[#0D1017] via-[#0D1017]/40 to-transparent" />
                    <div className="absolute top-3.5 right-3.5 w-8 h-8 rounded-full bg-[#0D1017]/70 border border-[#E2AF3B]/40 flex items-center justify-center text-[#E2AF3B]">
                      <ArrowUpRight className="w-4 h-4" />
                    </div>
                    <div className="absolute bottom-5 left-5">
                      <div className="text-2xl font-extrabold text-white">{card.title}</div>
                      <div className="text-xs text-[#9BA3B0]">{card.sub}</div>
                    </div>
                  </button>
                ))}
              </div>
            </div>

            {/* Mobile Portrait Bottom Navigation Bar */}
            {viewportMode === 'mobile' && (
              <nav className="bg-[#1A1F29] border-t border-[rgba(110,119,135,0.25)] px-2 py-2 grid grid-cols-5 gap-1">
                {[
                  { icon: Trophy, label: 'Sports', target: 'sports' as ProPreviewScreen },
                  { icon: Tv, label: 'Device', target: 'upgrade' as ProPreviewScreen },
                  { icon: RefreshCw, label: 'Reload', target: 'splash' as ProPreviewScreen },
                  { icon: Settings, label: 'Settings', target: 'settings' as ProPreviewScreen },
                  { icon: List, label: 'Playlists', target: 'playlists' as ProPreviewScreen },
                ].map((item) => {
                  const Icon = item.icon;
                  return (
                    <button
                      key={item.label}
                      type="button"
                      onClick={() => setScreen(item.target)}
                      className="py-1.5 flex flex-col items-center justify-center gap-1 text-[#9BA3B0] hover:text-[#E2AF3B] cursor-pointer"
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
            <div className="lg:col-span-5 bg-gradient-to-b from-[#1A1F29] via-[#141923] to-[#0D1017] border-b lg:border-b-0 lg:border-r border-[#E2AF3B]/25 p-7 flex flex-col items-center justify-between gap-4">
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

              <div className="w-full rounded-2xl bg-[#0D1017]/90 border border-[rgba(110,119,135,0.25)] p-4 space-y-2.5">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-bold text-[#E2AF3B] tracking-wider">
                    DEVICE ACCESS
                  </span>
                  <span className="px-2 py-0.5 rounded-full border border-[#E2AF3B]/40 text-[10px] text-[#E2AF3B] font-bold">
                    VERIFIED
                  </span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#9BA3B0]">MAC Address</span>
                  <span className="font-mono font-bold text-white">{device.macAddress}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#9BA3B0]">Access Key</span>
                  <span className="font-mono font-bold text-white">{device.deviceKey}</span>
                </div>
                <div className="flex justify-between text-xs">
                  <span className="text-[#9BA3B0]">Plan</span>
                  <span className="font-bold text-[#E2AF3B]">{planBadge}</span>
                </div>
              </div>

              <div className="w-full space-y-2 text-center">
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() =>
                      handleCopy('URL Web Portal', 'https://diamondplus.ai.studio/playlist')
                    }
                    className="flex-1 py-2.5 rounded-xl bg-[#0D1017] text-[#E2AF3B] border border-[#E2AF3B]/40 text-xs font-bold cursor-pointer"
                  >
                    https://diamondplus.ai.studio/playlist
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      handleCopy('URL Web Portal', 'https://diamondplus.ai.studio/playlist')
                    }
                    className="w-11 rounded-xl bg-[#0D1017] text-[#E2AF3B] border border-[#E2AF3B]/40 flex items-center justify-center cursor-pointer"
                    aria-label="Copier"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                </div>
                <p className="text-[11px] text-white/90 font-medium">
                  Diamond+ doesn&apos;t sell or provide playlists.
                </p>
              </div>
            </div>

            <div className="lg:col-span-7 bg-[#0D1017] p-7 sm:p-8 flex flex-col justify-between gap-6">
              <div className="space-y-5">
                <div className="flex items-center justify-between">
                  <div className="inline-flex items-center gap-2.5 text-lg font-extrabold text-white">
                    <span className="inline-flex w-9 h-9 rounded-xl overflow-hidden shrink-0 ring-1 ring-[#E2AF3B]/55 diamond-neon-glow bg-[#0D1017]">
                      <img
                        src={DIAMOND_ICON}
                        alt="Diamond+"
                        className="w-full h-full object-cover object-center scale-[1.18]"
                      />
                    </span>
                    <span>
                      <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span>
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => setScreen('home')}
                    className="w-9 h-9 rounded-full bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/55 flex items-center justify-center text-white cursor-pointer"
                  >
                    <X className="w-4 h-4" />
                  </button>
                </div>

                <div>
                  <h2 className="text-3xl font-extrabold text-white">Get Started</h2>
                  <p className="text-xs text-[#9BA3B0]">Scan the QR or visit the site</p>
                </div>

                <div className="flex items-center gap-5 pt-2">
                  <div className="flex flex-col items-center gap-2">
                    <div className="w-16 h-16 rounded-2xl bg-[#1A1F29] border border-dashed border-[#E2AF3B]/50 flex items-center justify-center text-[#E2AF3B]">
                      <Plus className="w-6 h-6" />
                    </div>
                    <span className="text-xs text-white font-medium">Add Playlist</span>
                  </div>

                  {playlists.length === 0 ? (
                    <div className="space-y-1">
                      <div className="text-sm font-semibold text-[#9BA3B0]">
                        No playlists available
                      </div>
                      <div className="text-xs text-[#6E7787]">Scan the QR to get started</div>
                    </div>
                  ) : (
                    <div className="flex-1 space-y-2">
                      {playlists.map((pl) => (
                        <div
                          key={pl.id}
                          className="rounded-xl bg-[#1A1F29] border border-[#E2AF3B]/50 px-4 py-2.5 flex items-center justify-between"
                        >
                          <div>
                            <div className="text-xs font-bold text-white">{pl.name}</div>
                            <div className="text-[11px] text-[#E2AF3B] uppercase">{pl.type}</div>
                          </div>
                          <CheckCircle2 className="w-4 h-4 text-[#E2AF3B]" />
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>

              <div className="space-y-3">
                <div className="rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] px-4 py-3 flex items-center justify-between">
                  <span className="text-sm font-semibold text-white">Auto load playlist</span>
                  <button
                    type="button"
                    onClick={() => setAutoLoad((v) => !v)}
                    className={`w-11 h-6 rounded-full transition-colors p-0.5 cursor-pointer ${
                      autoLoad ? 'bg-[#E2AF3B]' : 'bg-[#283040]'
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
                  className="w-full py-3.5 rounded-xl diamond-gradient-cta diamond-neon-glow hover:brightness-110 text-[#0D1017] text-sm font-extrabold inline-flex items-center justify-center gap-2 cursor-pointer"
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
                <span className="inline-flex w-9 h-9 rounded-xl overflow-hidden shrink-0 ring-1 ring-[#E2AF3B]/55 diamond-neon-glow bg-[#0D1017]">
                  <img
                    src={DIAMOND_ICON}
                    alt="Diamond+"
                    className="w-full h-full object-cover object-center scale-[1.18]"
                  />
                </span>
                <span>
                  <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span>
                </span>
              </div>
              <button
                type="button"
                onClick={() => setScreen('home')}
                className="w-9 h-9 rounded-full bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/55 flex items-center justify-center text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
              <div className="lg:col-span-5 space-y-5">
                <span className="inline-block px-3 py-1 rounded-full bg-transparent border border-[#E2AF3B]/50 text-[10px] font-bold tracking-wider text-[#E2AF3B]">
                  • YOUR PLAYER, UPGRADED
                </span>
                <h2 className="text-3xl sm:text-4xl font-extrabold leading-tight">
                  <span className="text-white block">Your entertainment.</span>
                  <span className="text-[#E2AF3B] block">Without limits.</span>
                </h2>
                <p className="text-sm text-[#9BA3B0]">Full player access on this device</p>

                <div className="rounded-2xl bg-transparent border border-[rgba(110,119,135,0.25)] p-4 flex items-center justify-between gap-3">
                  <div>
                    <div className="text-[10px] text-[#9BA3B0]">MAC Address</div>
                    <div className="text-xs font-mono font-bold text-white">{device.macAddress}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleCopy('MAC', device.macAddress)}
                    className="text-[#9BA3B0] hover:text-[#E2AF3B] cursor-pointer"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                  <div className="border-l border-[rgba(110,119,135,0.25)] pl-3">
                    <div className="text-[10px] text-[#9BA3B0]">Device Key</div>
                    <div className="text-xs font-mono font-bold text-white">{device.deviceKey}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleCopy('Device Key', device.deviceKey)}
                    className="text-[#9BA3B0] hover:text-[#E2AF3B] cursor-pointer"
                  >
                    <Copy className="w-4 h-4" />
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() => setScreen('splash')}
                  className="inline-flex items-center gap-2 text-xs text-[#9BA3B0] hover:text-[#E2AF3B] cursor-pointer"
                >
                  <RefreshCw className="w-3.5 h-3.5" />
                  Already activated? Check again
                </button>
              </div>

              <div className="lg:col-span-7 rounded-2xl bg-transparent border border-[rgba(110,119,135,0.25)] p-6 sm:p-7 space-y-5">
                <div>
                  <h3 className="text-xl font-extrabold text-white">
                    Activate <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span>
                  </h3>
                  <p className="text-xs text-[#9BA3B0]">Per-device access. Not a subscription.</p>
                </div>

                <div className="grid grid-cols-2 gap-3">
                  <button
                    type="button"
                    onClick={() => setSelectedPlan('yearly')}
                    className={`rounded-xl p-4 text-left border transition-all cursor-pointer bg-transparent ${
                      selectedPlan === 'yearly'
                        ? 'border-[#E2AF3B]'
                        : 'border-[rgba(110,119,135,0.25)]'
                    }`}
                  >
                    <div className="flex items-center gap-2 text-xs font-bold text-white mb-2">
                      {selectedPlan === 'yearly' ? (
                        <CheckCircle2 className="w-4 h-4 text-[#E2AF3B]" />
                      ) : (
                        <span className="w-4 h-4 rounded-full border border-[rgba(110,119,135,0.4)] inline-block" />
                      )}
                      1 Year
                    </div>
                    <div
                      className={`text-xl font-extrabold ${
                        selectedPlan === 'yearly' ? 'text-[#E2AF3B]' : 'text-white'
                      }`}
                    >
                      4,00 $
                    </div>
                  </button>

                  <button
                    type="button"
                    onClick={() => setSelectedPlan('lifetime')}
                    className={`rounded-xl p-4 text-left border transition-all cursor-pointer bg-transparent ${
                      selectedPlan === 'lifetime'
                        ? 'border-[#E2AF3B]'
                        : 'border-[rgba(110,119,135,0.25)]'
                    }`}
                  >
                    <div className="flex items-center gap-2 text-xs font-bold text-white mb-2">
                      {selectedPlan === 'lifetime' ? (
                        <CheckCircle2 className="w-4 h-4 text-[#E2AF3B]" />
                      ) : (
                        <span className="w-4 h-4 rounded-full border border-[rgba(110,119,135,0.4)] inline-block" />
                      )}
                      Lifetime
                    </div>
                    <div
                      className={`text-xl font-extrabold ${
                        selectedPlan === 'lifetime' ? 'text-[#E2AF3B]' : 'text-white'
                      }`}
                    >
                      10,00 $
                    </div>
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() =>
                    handleCopy('Portail Activation', 'https://diamondplus.ai.studio/playlist')
                  }
                  className="w-full py-3.5 rounded-xl bg-transparent border border-[#E2AF3B] hover:border-[#F8DF8C]/80 text-[#E2AF3B] text-sm font-extrabold inline-flex items-center justify-center gap-2 cursor-pointer"
                >
                  <Globe className="w-4 h-4" />
                  https://diamondplus.ai.studio/playlist ↗
                </button>

                <button
                  type="button"
                  onClick={() => setScreen('home')}
                  className="w-full py-3 rounded-xl bg-transparent border border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/50 text-white text-xs font-semibold inline-flex items-center justify-center gap-2 cursor-pointer"
                >
                  <Shield className="w-4 h-4 text-[#E2AF3B]" />
                  Continue with {selectedPlan === 'lifetime' ? 'Lifetime' : '1 Year'}
                </button>
              </div>
            </div>

            <p className="text-center text-[11px] text-[#9BA3B0]">
              Diamond+ does not sell playlists. Activation only unlocks the player app on this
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
              <div className="flex items-center gap-3 pb-3 border-b border-[rgba(110,119,135,0.25)]">
                <div className="w-9 h-9 rounded-xl bg-[#E2AF3B]/15 border border-[#E2AF3B]/40 flex items-center justify-center text-[#E2AF3B]">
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
                        ? 'bg-[#E2AF3B]/15 border-[#E2AF3B] text-white diamond-neon-glow'
                        : 'bg-[#0D1017]/70 border-[rgba(110,119,135,0.25)] text-[#9BA3B0] hover:text-white'
                    }`}
                  >
                    {active && <span className="w-1 h-5 rounded-full bg-[#E2AF3B]" />}
                    <Icon className={`w-4 h-4 ${active ? 'text-[#E2AF3B]' : ''}`} />
                    <span className="text-sm font-semibold">{tab.label}</span>
                  </button>
                );
              })}
            </div>

            {/* Right Settings Detail Panel */}
            <div className="lg:col-span-8 rounded-2xl diamond-glass p-6 space-y-5">
              <div className="flex items-start justify-between border-b border-[rgba(110,119,135,0.25)] pb-4">
                <div>
                  <h2 className="text-xl font-extrabold text-white">
                    {settingsTab === 'account' && 'Account Info'}
                    {settingsTab === 'language' && 'Language'}
                    {settingsTab === 'hide' && 'Hide Categories'}
                    {settingsTab === 'parental' && 'Parental Control'}
                    {settingsTab === 'clear' && 'Clear Data'}
                  </h2>
                  <p className="text-xs text-[#9BA3B0] mt-0.5">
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
                  className="w-9 h-9 rounded-full bg-[#0D1017] border border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/55 flex items-center justify-center text-white cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {settingsTab === 'account' && (
                <div className="space-y-4">
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 space-y-3">
                      <div className="text-sm font-bold text-white flex items-center gap-2">
                        <Tv className="w-4 h-4 text-[#E2AF3B]" />
                        Device Info
                      </div>
                      <div className="space-y-1">
                        <div className="text-[11px] text-[#9BA3B0]">MAC</div>
                        <button
                          type="button"
                          onClick={() => handleCopy('MAC', device.macAddress)}
                          className="w-full rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] px-3 py-2 flex items-center justify-between text-xs font-mono text-white cursor-pointer"
                        >
                          <span>{device.macAddress}</span>
                          <span className="text-[#E2AF3B] inline-flex items-center gap-1 font-sans">
                            <Copy className="w-3 h-3" /> Copy
                          </span>
                        </button>
                      </div>
                      <div className="space-y-1">
                        <div className="text-[11px] text-[#9BA3B0]">Device Key</div>
                        <button
                          type="button"
                          onClick={() => handleCopy('Device Key', device.deviceKey)}
                          className="w-full rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] px-3 py-2 flex items-center justify-between text-xs font-mono text-white cursor-pointer"
                        >
                          <span>{device.deviceKey}</span>
                          <span className="text-[#E2AF3B] inline-flex items-center gap-1 font-sans">
                            <Copy className="w-3 h-3" /> Copy
                          </span>
                        </button>
                      </div>
                    </div>

                    <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 space-y-3">
                      <div className="text-sm font-bold text-white flex items-center gap-2">
                        <User className="w-4 h-4 text-emerald-400" />
                        Playlist Info
                      </div>
                      <div className="flex justify-between text-xs">
                        <span className="text-[#9BA3B0]">Username</span>
                        <span className="text-white font-bold">
                          {activePlaylist?.username || activePlaylist?.name || '—'}
                        </span>
                      </div>
                      <div className="flex justify-between text-xs">
                        <span className="text-[#9BA3B0]">Status</span>
                        <span className="text-emerald-400 font-bold">Active</span>
                      </div>
                      <div className="flex justify-between text-xs">
                        <span className="text-[#9BA3B0]">Expires In</span>
                        <span className="text-white font-bold">Unlimited</span>
                      </div>
                    </div>
                  </div>

                  <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 space-y-2.5">
                    <div className="text-sm font-bold text-white flex items-center gap-2">
                      <Shield className="w-4 h-4 text-[#E2AF3B]" />
                      App Info Status
                    </div>
                    <div className="flex justify-between items-center text-xs">
                      <span className="text-[#9BA3B0]">Status</span>
                      <span className="px-2.5 py-1 rounded-lg bg-[#E2AF3B]/15 text-[#E2AF3B] font-bold">
                        {getLicenseLabel(device.licenseType)}
                      </span>
                    </div>
                    <div className="flex justify-between text-xs">
                      <span className="text-[#9BA3B0]">Website</span>
                      <span className="text-[#E2AF3B] underline font-bold">
                        https://diamondplus.ai.studio/playlist
                      </span>
                    </div>
                  </div>
                </div>
              )}

              {settingsTab === 'language' && (
                <div className="space-y-4">
                  <div className="rounded-xl bg-[#E2AF3B]/15 border border-[#E2AF3B]/55 p-4 flex items-center justify-between">
                    <div>
                      <div className="text-[10px] font-bold text-[#9BA3B0]">CURRENT LANGUAGE</div>
                      <div className="text-base font-extrabold text-white">{selectedLangName}</div>
                    </div>
                    <Check className="w-5 h-5 text-[#E2AF3B]" />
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
                              ? 'bg-[#E2AF3B]/15 border-[#E2AF3B]'
                              : 'bg-[#0D1017] border-[rgba(110,119,135,0.25)]'
                          }`}
                        >
                          <div className="flex items-center gap-3">
                            <span className="text-lg">{lang.flag}</span>
                            <div>
                              <div className="text-xs font-bold text-white">{lang.name}</div>
                              <div className="text-[11px] text-[#9BA3B0]">{lang.sub}</div>
                            </div>
                          </div>
                          {active ? (
                            <CheckCircle2 className="w-4 h-4 text-[#E2AF3B]" />
                          ) : (
                            <span className="w-4 h-4 rounded-full border border-[rgba(110,119,135,0.4)]" />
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
                        className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] px-4 py-3.5 flex items-center justify-between"
                      >
                        <div className="flex items-center gap-3">
                          <div className="w-9 h-9 rounded-lg bg-[#1A1F29] flex items-center justify-center text-[#E2AF3B]">
                            <Icon className="w-4 h-4" />
                          </div>
                          <div>
                            <div className="text-sm font-bold text-white">{row.title}</div>
                            <div className="text-xs text-[#9BA3B0]">{row.sub}</div>
                          </div>
                        </div>
                        <div className="flex items-center gap-2">
                          <span className="px-2.5 py-1 rounded-lg bg-[#E2AF3B]/15 text-[#E2AF3B] text-xs font-bold">
                            0 categories
                          </span>
                          <ChevronRight className="w-4 h-4 text-[#9BA3B0]" />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              {settingsTab === 'parental' && (
                <div className="space-y-3">
                  <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <Shield className="w-5 h-5 text-[#9BA3B0]" />
                      <div>
                        <div className="text-[10px] font-bold text-[#9BA3B0]">PARENTAL LOCK</div>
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
                          : 'bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] text-[#D0D6E0]'
                      }`}
                    >
                      {parentalEnabled ? 'Disable' : 'Enable'}
                    </button>
                  </div>
                  <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <div className="w-9 h-9 rounded-lg bg-[#E2AF3B]/15 flex items-center justify-center text-[#E2AF3B]">
                        <Lock className="w-4 h-4" />
                      </div>
                      <div>
                        <div className="text-sm font-bold text-white">Setup Parental PIN</div>
                        <div className="text-xs text-[#9BA3B0]">
                          Choose a PIN to secure adult streams
                        </div>
                      </div>
                    </div>
                    <ChevronRight className="w-4 h-4 text-[#9BA3B0]" />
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
                          <p className="text-[11px] text-[#9BA3B0] leading-relaxed">{card.desc}</p>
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
                        <div className="text-xs text-[#9BA3B0]">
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
        {/* 6. LIVE TV 3-COLUMN SCREEN                                      */}
        {/* =============================================================== */}
        {screen === 'live-tv' && (
          <div className="flex flex-col flex-1 min-h-[540px]">
            <div className="px-5 py-3 bg-[#1A1F29]/90 border-b border-[rgba(110,119,135,0.25)] flex items-center gap-4">
              <button
                type="button"
                onClick={() => setScreen('home')}
                className="inline-flex items-center gap-1 text-base font-extrabold text-white cursor-pointer"
              >
                <ChevronLeft className="w-5 h-5 text-[#E2AF3B]" />
                Live TV
              </button>
              <span className="hidden sm:inline-flex items-center gap-2 text-xs font-extrabold text-white">
                <span className="inline-flex w-7 h-7 rounded-lg overflow-hidden shrink-0 ring-1 ring-[#E2AF3B]/55 bg-[#0D1017]">
                  <img
                    src={DIAMOND_ICON}
                    alt="Diamond+"
                    className="w-full h-full object-cover object-center scale-[1.18]"
                  />
                </span>
                <span>
                  <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span>
                </span>
              </span>
              <div className="relative flex-1 max-w-xl">
                <Search className="w-4 h-4 text-[#9BA3B0] absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={searchChannels}
                  onChange={(e) => setSearchChannels(e.target.value)}
                  placeholder="Search channels..."
                  className="w-full pl-10 pr-4 py-2 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] text-xs text-white placeholder:text-[#6E7787] focus:outline-none focus:border-[#E2AF3B]"
                />
              </div>
              <div className="w-9 h-9 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] flex items-center justify-center text-[#E2AF3B]">
                <SlidersHorizontal className="w-4 h-4" />
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 flex-1 divide-y md:divide-y-0 md:divide-x divide-[rgba(110,119,135,0.18)]">
              <div className="md:col-span-4 p-4 space-y-3">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-bold tracking-widest text-[#9BA3B0]">
                    CATEGORIES
                  </span>
                  <div className="w-7 h-7 rounded-lg bg-[#E2AF3B]/15 border border-[#E2AF3B]/50 flex items-center justify-center text-[#E2AF3B]">
                    <Layers className="w-3.5 h-3.5" />
                  </div>
                </div>
                <div className="space-y-1.5">
                  {['All Channels', 'Sports 4K', 'Cinema & Movies', 'Documentaries'].map(
                    (c, i) => (
                      <div
                        key={c}
                        className={`px-3 py-2.5 rounded-xl text-xs font-semibold ${
                          i === 0
                            ? 'bg-[#E2AF3B]/15 border border-[#E2AF3B] text-[#E2AF3B] diamond-neon-glow'
                            : 'text-[#9BA3B0]'
                        }`}
                      >
                        {c}
                      </div>
                    )
                  )}
                </div>
              </div>

              <div className="md:col-span-4 p-4 flex flex-col items-center justify-center text-[#9BA3B0] gap-2">
                <Tv className="w-8 h-8 text-[#E2AF3B]/50" />
                <span className="text-xs font-semibold">4K HLS Channel Ready</span>
              </div>

              <div className="md:col-span-4 p-4 flex flex-col items-center justify-center text-[#9BA3B0] gap-2">
                <Tv className="w-8 h-8 text-[#F8DF8C]/50" />
                <span className="text-xs font-semibold">Select a channel</span>
              </div>
            </div>
          </div>
        )}

        {/* =============================================================== */}
        {/* 7. SPORTS HUB (CALENDAR, LEAGUES, FAVORITES & CHANNELS)         */}
        {/* =============================================================== */}
        {screen === 'sports' && (() => {
          const previewMatches = [
            {
              id: 'mci-che',
              day: 'today' as const,
              cat: 'football' as const,
              leagueName: 'English Premier League',
              venue: 'Etihad Stadium',
              status: 'LIVE HT',
              isLive: true,
              home: 'Manchester City',
              away: 'Chelsea',
              homeScore: '0',
              awayScore: '1',
              highlight: "Colwill 20'",
              stats: [
                { label: 'Possession', h: '61%', a: '39%', widthClass: 'w-3/5' },
                { label: 'Shots on Goal', h: '1', a: '1', widthClass: 'w-1/2' },
                { label: 'Total Passes', h: '374', a: '187', widthClass: 'w-2/3' },
                { label: 'Corner Kicks', h: '5', a: '3', widthClass: 'w-[62%]' },
              ],
              channels: [
                { lang: 'EN', ppv: true, name: 'UK | SKY SPORT PREMIER LEAGUE 4K', reason: 'EPG Guide · Verified Match' },
                { lang: 'AR', ppv: false, name: 'AR | beIN SPORTS 1 PREMIUM FHD', reason: 'EPG Guide · Verified Match' },
                { lang: 'FR', ppv: false, name: 'FR | CANAL+ FOOT HD', reason: 'EPG Guide · Verified Match' },
                { lang: 'ES', ppv: false, name: 'ES | DAZN 1 FHD', reason: 'EPG Guide · Verified Match' },
              ],
            },
            {
              id: 'rma-bar',
              day: 'tomorrow' as const,
              cat: 'football' as const,
              leagueName: 'La Liga',
              venue: 'Santiago Bernabéu',
              status: '21:00',
              isLive: false,
              home: 'Real Madrid',
              away: 'Barcelona',
              homeScore: '-',
              awayScore: '-',
              highlight: 'El Clásico · Matchday',
              stats: [],
              channels: [
                { lang: 'EN', ppv: true, name: 'UK | PREMIER SPORTS 1 HD', reason: 'EPG Guide · Verified Match' },
                { lang: 'AR', ppv: false, name: 'AR | beIN SPORTS 1 4K', reason: 'EPG Guide · Verified Match' },
                { lang: 'FR', ppv: false, name: 'FR | beIN SPORTS 1 FHD', reason: 'EPG Guide · Verified Match' },
                { lang: 'ES', ppv: false, name: 'ES | M+ LALIGA TV FHD', reason: 'EPG Guide · Verified Match' },
              ],
            },
            {
              id: 'psg-om',
              day: 'yesterday' as const,
              cat: 'football' as const,
              leagueName: 'Ligue 1',
              venue: 'Parc des Princes',
              status: 'FT',
              isLive: false,
              home: 'Paris Saint-Germain',
              away: 'Marseille',
              homeScore: '3',
              awayScore: '1',
              highlight: 'Full Time',
              stats: [
                { label: 'Possession', h: '64%', a: '36%', widthClass: 'w-2/3' },
                { label: 'Shots on Goal', h: '7', a: '3', widthClass: 'w-[70%]' },
              ],
              channels: [
                { lang: 'EN', ppv: false, name: 'EN | beIN SPORTS USA FHD', reason: 'EPG Guide · Verified Match' },
                { lang: 'AR', ppv: false, name: 'AR | beIN SPORTS 4 HD', reason: 'EPG Guide · Verified Match' },
                { lang: 'FR', ppv: false, name: 'FR | DAZN 1 FHD', reason: 'EPG Guide · Verified Match' },
              ],
            },
            {
              id: 'lal-nba',
              day: 'today' as const,
              cat: 'nba' as const,
              leagueName: 'NBA',
              venue: 'Crypto.com Arena',
              status: 'LIVE Q3 04:18',
              isLive: true,
              home: 'Los Angeles Lakers',
              away: 'Boston Celtics',
              homeScore: '84',
              awayScore: '81',
              highlight: 'James 24 PTS · Tatum 22 PTS',
              stats: [
                { label: 'Field Goal %', h: '51%', a: '47%', widthClass: 'w-[52%]' },
                { label: '3PT Made', h: '11', a: '12', widthClass: 'w-[48%]' },
                { label: 'Rebounds', h: '34', a: '31', widthClass: 'w-[52%]' },
              ],
              channels: [
                { lang: 'EN', ppv: false, name: 'US | ESPN HD', reason: 'EPG Guide · Lakers vs Celtics' },
                { lang: 'AR', ppv: false, name: 'AR | beIN SPORTS 2 FHD', reason: 'EPG Guide · Verified Match' },
                { lang: 'FR', ppv: false, name: 'FR | beIN SPORTS 1 HD', reason: 'EPG Guide · Verified Match' },
                { lang: 'ES', ppv: false, name: 'ES | M+ DEPORTES HD', reason: 'EPG Guide · Verified Match' },
              ],
            },
            {
              id: 'atp-alc',
              day: 'today' as const,
              cat: 'tennis' as const,
              leagueName: 'ATP Tour',
              venue: 'Center Court',
              status: 'Set 2',
              isLive: true,
              home: 'Carlos Alcaraz',
              away: 'Jannik Sinner',
              homeScore: '6-4, 3',
              awayScore: '4-6, 4',
              highlight: 'Best of 3 Sets',
              stats: [
                { label: 'Aces', h: '7', a: '9', widthClass: 'w-[44%]' },
                { label: '1st Serve %', h: '68%', a: '72%', widthClass: 'w-[49%]' },
              ],
              channels: [
                { lang: 'EN', ppv: false, name: 'UK | SKY SPORTS TENNIS FHD', reason: 'EPG Guide · Verified Match' },
                { lang: 'AR', ppv: false, name: 'AR | beIN SPORTS 5 HD', reason: 'EPG Guide · Verified Match' },
                { lang: 'FR', ppv: false, name: 'FR | EUROSPORT 1 4K', reason: 'EPG Guide · ATP Tour Live' },
              ],
            },
            {
              id: 'box-main',
              day: 'mon' as const,
              cat: 'combat' as const,
              leagueName: 'UFC / Boxing Main Card',
              venue: 'Kingdom Arena',
              status: '22:00',
              isLive: false,
              home: 'Oleksandr Usyk',
              away: 'Tyson Fury',
              homeScore: '-',
              awayScore: '-',
              highlight: '12 Rounds · Heavyweight Title',
              stats: [],
              channels: [
                { lang: 'EN', ppv: true, name: 'UK | PPV 1: Usyk vs Fury 4K', reason: 'PPV / Event Channel · Verified' },
                { lang: 'AR', ppv: true, name: 'AR | DAZN PPV MENA FHD', reason: 'PPV · EPG Guide Verified' },
                { lang: 'FR', ppv: true, name: 'FR | RMC SPORT 1 PPV HD', reason: 'PPV · EPG Guide Verified' },
                { lang: 'ES', ppv: true, name: 'ES | DAZN PPV ESP FHD', reason: 'PPV · EPG Guide Verified' },
              ],
            },
          ];

          const toggleFavTeam = (team: string) =>
            setFavSportTeams((prev) =>
              prev.includes(team) ? prev.filter((x) => x !== team) : [...prev, team]
            );
          const toggleFavLeague = (lg: string) =>
            setFavSportLeagues((prev) =>
              prev.includes(lg) ? prev.filter((x) => x !== lg) : [...prev, lg]
            );

          const leaguesList = Array.from(new Set(previewMatches.map((m) => m.leagueName))).sort(
            (a, b) =>
              Number(favSportLeagues.includes(b)) - Number(favSportLeagues.includes(a))
          );

          const visibleMatches = previewMatches.filter((m) => {
            const catOk =
              selectedSportCat === 'all'
                ? true
                : selectedSportCat === 'favorites'
                  ? favSportTeams.includes(m.home) ||
                    favSportTeams.includes(m.away) ||
                    favSportLeagues.includes(m.leagueName)
                  : m.cat === selectedSportCat;
            const leagueOk = !selectedSportLeague || m.leagueName === selectedSportLeague;
            const dayOk =
              selectedSportCat === 'favorites' || selectedSportLeague
                ? true
                : m.day === selectedSportDay;
            return catOk && leagueOk && dayOk;
          });
          const currentMatch =
            visibleMatches.find((m) => m.id === selectedMatchId) || visibleMatches[0];
          const filteredChannels = (currentMatch?.channels || []).filter(
            (ch) =>
              !sportChannelQuery.trim() ||
              ch.name.toLowerCase().includes(sportChannelQuery.toLowerCase())
          );

          return (
            <div className="flex flex-col flex-1 min-h-[540px]">
              <div className="px-5 py-3 bg-[#1A1F29]/90 border-b border-[rgba(110,119,135,0.25)] space-y-2.5">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-3 flex-wrap">
                    <button
                      type="button"
                      onClick={() => setScreen('home')}
                      className="inline-flex items-center gap-1 text-base font-extrabold text-white cursor-pointer whitespace-nowrap"
                    >
                      <ChevronLeft className="w-5 h-5 text-[#E2AF3B]" />
                      Sports
                    </button>
                    <div className="flex flex-wrap items-center gap-1.5">
                      {(
                        [
                          { id: 'all', label: `All (${previewMatches.length})` },
                          { id: 'favorites', label: 'My Favorites ★' },
                          { id: 'football', label: 'Football' },
                          { id: 'nba', label: 'NBA' },
                          { id: 'tennis', label: 'Tennis' },
                          { id: 'combat', label: 'Boxing & UFC' },
                        ] as const
                      ).map((cat) => (
                        <button
                          key={cat.id}
                          type="button"
                          onClick={() => {
                            setSelectedSportCat(cat.id);
                            setSelectedSportLeague(null);
                          }}
                          className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors whitespace-nowrap cursor-pointer ${
                            selectedSportCat === cat.id
                              ? cat.id === 'favorites'
                                ? 'bg-amber-400 text-[#0D1017]'
                                : 'diamond-gold-gradient text-[#0D1017]'
                              : 'bg-[#0D1017] text-[#9BA3B0] hover:text-white border border-[rgba(110,119,135,0.25)]'
                          }`}
                        >
                          {cat.label}
                        </button>
                      ))}
                    </div>
                  </div>
                  <span className="text-xs text-[#9BA3B0]">
                    Leagues · Calendar · Favorite Teams & Leagues
                  </span>
                </div>

                {/* Calendar Day Scroller */}
                <div className="flex items-center gap-2 overflow-x-auto">
                  {(
                    [
                      { id: 'yesterday', day: 'Yesterday', date: '11 Dec' },
                      { id: 'today', day: 'Today', date: '12 Dec' },
                      { id: 'tomorrow', day: 'Tomorrow', date: '13 Dec' },
                      { id: 'mon', day: 'Mon', date: '14 Dec' },
                    ] as const
                  ).map((d) => (
                    <button
                      key={d.id}
                      type="button"
                      onClick={() => {
                        setSelectedSportDay(d.id);
                        setSelectedSportLeague(null);
                      }}
                      className={`px-3 py-1.5 rounded-lg text-left border transition-colors whitespace-nowrap cursor-pointer ${
                        selectedSportDay === d.id
                          ? 'bg-[#E2AF3B]/12 border-[#E2AF3B] text-white'
                          : 'bg-[#0D1017] border-[rgba(110,119,135,0.25)] text-[#9BA3B0] hover:text-white'
                      }`}
                    >
                      <div className="text-[11px] font-bold leading-tight">{d.day}</div>
                      <div className="text-[10px] opacity-75">{d.date}</div>
                    </button>
                  ))}
                </div>
              </div>

              <div className="grid grid-cols-1 lg:grid-cols-12 flex-1 divide-y lg:divide-y-0 lg:divide-x divide-[rgba(110,119,135,0.18)]">
                {/* Column 1: Leagues List */}
                <div className="lg:col-span-3 p-3.5 space-y-2 bg-[#0D1017]">
                  <div className="text-[11px] font-bold tracking-wider text-[#E2AF3B]">
                    LEAGUES ({leaguesList.length})
                  </div>
                  <button
                    type="button"
                    onClick={() => setSelectedSportLeague(null)}
                    className={`w-full text-left px-3 py-2 rounded-lg text-xs font-bold border cursor-pointer ${
                      selectedSportLeague === null
                        ? 'bg-[#E2AF3B]/12 border-[#E2AF3B] text-[#E2AF3B]'
                        : 'bg-[#1A1F29]/70 border-[rgba(110,119,135,0.25)] text-white'
                    }`}
                  >
                    All Leagues
                  </button>
                  {leaguesList.map((lg) => {
                    const isFav = favSportLeagues.includes(lg);
                    const isActive = selectedSportLeague === lg;
                    return (
                      <div
                        key={lg}
                        className={`flex items-center gap-2 px-2.5 py-2 rounded-lg border ${
                          isActive
                            ? 'bg-[#E2AF3B]/12 border-[#E2AF3B]'
                            : 'bg-[#1A1F29]/70 border-[rgba(110,119,135,0.25)]'
                        }`}
                      >
                        <button
                          type="button"
                          onClick={() => toggleFavLeague(lg)}
                          aria-label={`Favorite ${lg}`}
                          className="cursor-pointer shrink-0"
                        >
                          <Star
                            className={`w-3.5 h-3.5 ${
                              isFav ? 'text-amber-400 fill-amber-400' : 'text-[#6E7787]'
                            }`}
                          />
                        </button>
                        <button
                          type="button"
                          onClick={() => setSelectedSportLeague(lg)}
                          className={`flex-1 text-left text-xs font-semibold truncate cursor-pointer ${
                            isActive ? 'text-[#E2AF3B]' : 'text-white'
                          }`}
                        >
                          {lg}
                        </button>
                      </div>
                    );
                  })}
                </div>

                {/* Column 2: All Matches */}
                <div className="lg:col-span-4 p-3.5 space-y-2.5 bg-[#0D1017]">
                  {visibleMatches.map((m) => {
                    const active = m.id === currentMatch?.id;
                    return (
                      <div
                        key={m.id}
                        className={`rounded-xl p-3 border transition-colors space-y-2 ${
                          active
                            ? 'bg-[#E2AF3B]/12 border-[#E2AF3B]'
                            : 'bg-[#1A1F29]/80 border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/40'
                        }`}
                      >
                        <div className="flex items-center justify-between text-[11px]">
                          <span className="text-[#9BA3B0] truncate">{m.leagueName}</span>
                          <span
                            className={`font-bold shrink-0 ${
                              m.isLive ? 'text-rose-400' : 'text-[#E2AF3B]'
                            }`}
                          >
                            {m.status}
                          </span>
                        </div>
                        <button
                          type="button"
                          onClick={() => setSelectedMatchId(m.id)}
                          className="w-full text-left space-y-1 text-xs font-bold text-white tabular-nums cursor-pointer"
                        >
                          <div className="flex justify-between gap-2">
                            <span className="truncate">{m.home}</span>
                            <span>{m.homeScore}</span>
                          </div>
                          <div className="flex justify-between gap-2">
                            <span className="truncate">{m.away}</span>
                            <span>{m.awayScore}</span>
                          </div>
                        </button>
                        <div className="pt-1.5 border-t border-[rgba(110,119,135,0.25)] flex items-center justify-between text-[11px]">
                          <span className="text-[#E2AF3B] truncate">
                            On {m.channels[0]?.name}
                          </span>
                          <span className="text-white font-bold shrink-0">
                            {m.channels.length} ch
                          </span>
                        </div>
                      </div>
                    );
                  })}
                </div>

                {/* Column 3: Match Detail, Team Favorites & Channels */}
                {currentMatch && (
                  <div className="lg:col-span-5 p-4 space-y-4 bg-[#121620]">
                    <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 text-center space-y-2.5">
                      <div className="flex items-center justify-center gap-2 text-xs text-[#9BA3B0]">
                        <span>
                          {currentMatch.leagueName} · {currentMatch.venue}
                        </span>
                        <button
                          type="button"
                          onClick={() => toggleFavLeague(currentMatch.leagueName)}
                          className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md border border-[rgba(110,119,135,0.25)] text-[10px] font-bold text-white cursor-pointer"
                        >
                          <Star
                            className={`w-3 h-3 ${
                              favSportLeagues.includes(currentMatch.leagueName)
                                ? 'text-amber-400 fill-amber-400'
                                : 'text-[#6E7787]'
                            }`}
                          />
                          League
                        </button>
                      </div>
                      <div className="grid grid-cols-3 items-center gap-2">
                        <div className="space-y-1">
                          <div className="text-xs font-bold text-white">{currentMatch.home}</div>
                          <button
                            type="button"
                            onClick={() => toggleFavTeam(currentMatch.home)}
                            className="inline-flex items-center gap-1 text-[10px] text-amber-300 cursor-pointer"
                          >
                            <Star
                              className={`w-3 h-3 ${
                                favSportTeams.includes(currentMatch.home)
                                  ? 'text-amber-400 fill-amber-400'
                                  : 'text-[#6E7787]'
                              }`}
                            />
                            {favSportTeams.includes(currentMatch.home) ? 'Favorite' : 'Follow'}
                          </button>
                        </div>
                        <div className="text-2xl font-extrabold text-white tabular-nums">
                          {currentMatch.homeScore} - {currentMatch.awayScore}
                        </div>
                        <div className="space-y-1">
                          <div className="text-xs font-bold text-white">{currentMatch.away}</div>
                          <button
                            type="button"
                            onClick={() => toggleFavTeam(currentMatch.away)}
                            className="inline-flex items-center gap-1 text-[10px] text-amber-300 cursor-pointer"
                          >
                            <Star
                              className={`w-3 h-3 ${
                                favSportTeams.includes(currentMatch.away)
                                  ? 'text-amber-400 fill-amber-400'
                                  : 'text-[#6E7787]'
                              }`}
                            />
                            {favSportTeams.includes(currentMatch.away) ? 'Favorite' : 'Follow'}
                          </button>
                        </div>
                      </div>
                      <div className="text-xs font-semibold text-[#E2AF3B]">
                        {currentMatch.status} · {currentMatch.highlight}
                      </div>
                    </div>

                    <div className="space-y-2.5">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div>
                          <div className="text-xs font-bold text-[#E2AF3B]">
                            Verified EPG Guide & PPV Channels ({filteredChannels.length})
                          </div>
                          <div className="text-[10px] text-[#9BA3B0]">
                            Audio Order: 1. EN · 2. AR · 3. FR · 4. ES
                          </div>
                        </div>
                        <input
                          type="text"
                          value={sportChannelQuery}
                          onChange={(e) => setSportChannelQuery(e.target.value)}
                          placeholder="Filter channel..."
                          className="px-3 py-1.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] text-xs text-white placeholder:text-[#6E7787] focus:outline-none focus:border-[#E2AF3B]"
                        />
                      </div>

                      <div className="space-y-2">
                        {filteredChannels.map((ch) => (
                          <div
                            key={ch.name}
                            className="rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] px-3.5 py-2.5 flex items-center justify-between gap-3"
                          >
                            <div className="min-w-0 space-y-0.5">
                              <div className="flex items-center gap-1.5 min-w-0">
                                <span
                                  className={`px-1.5 py-0.5 rounded text-[9px] font-extrabold shrink-0 ${
                                    ch.lang === 'EN'
                                      ? 'bg-[#E2AF3B]/20 text-[#E2AF3B]'
                                      : ch.lang === 'AR'
                                        ? 'bg-emerald-500/20 text-emerald-400'
                                        : ch.lang === 'FR'
                                          ? 'bg-indigo-500/20 text-indigo-300'
                                          : 'bg-amber-500/20 text-amber-300'
                                  }`}
                                >
                                  {ch.lang}
                                </span>
                                {ch.ppv && (
                                  <span className="px-1.5 py-0.5 rounded text-[9px] font-extrabold bg-[#E2AF3B]/20 text-[#F8DF8C] shrink-0">
                                    PPV
                                  </span>
                                )}
                                <span className="text-xs font-bold text-white truncate">
                                  {ch.name}
                                </span>
                              </div>
                              <div className="text-[11px] text-emerald-400 truncate">
                                {ch.reason}
                              </div>
                            </div>
                            <button
                              type="button"
                              onClick={() => setScreen('live-tv')}
                              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg diamond-gradient-cta text-[#0D1017] text-xs font-bold whitespace-nowrap shrink-0 cursor-pointer"
                            >
                              <Play className="w-3.5 h-3.5" />
                              Watch
                            </button>
                          </div>
                        ))}
                      </div>
                    </div>

                    {currentMatch.stats.length > 0 && (
                      <div className="space-y-2 pt-2 border-t border-[rgba(110,119,135,0.25)]">
                        <div className="text-xs font-bold text-white">Live Match Stats</div>
                        {currentMatch.stats.map((st) => (
                          <div key={st.label} className="space-y-1">
                            <div className="flex justify-between text-[11px] tabular-nums">
                              <span className="font-bold text-white">{st.h}</span>
                              <span className="text-[#9BA3B0]">{st.label}</span>
                              <span className="font-bold text-white">{st.a}</span>
                            </div>
                            <div className="h-1.5 rounded-full bg-[#0D1017] overflow-hidden flex gap-0.5">
                              <div className={`h-full bg-[#E2AF3B] ${st.widthClass}`} />
                              <div className="h-full bg-[#475569] flex-1" />
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </div>
            </div>
          );
        })()}

        {/* Exit Application Modal Overlay */}
        {showExitModal && (
          <div className="absolute inset-0 bg-[#0D1017]/80 backdrop-blur-sm flex items-center justify-center p-6 z-20">
            <div className="w-full max-w-sm rounded-2xl diamond-glass overflow-hidden shadow-2xl">
              <div className="px-5 py-4 border-b border-[rgba(110,119,135,0.25)] flex items-center gap-3">
                <span className="w-8 h-8 rounded-lg bg-[#E2AF3B]/15 text-[#E2AF3B] flex items-center justify-center text-sm font-bold">
                  ⏻
                </span>
                <span className="text-base font-extrabold text-white">Exit Application</span>
              </div>
              <div className="p-5 space-y-5">
                <p className="text-sm text-[#9BA3B0]">Are you sure you want to quit?</p>
                <div className="flex items-center justify-end gap-3">
                  <button
                    type="button"
                    onClick={() => setShowExitModal(false)}
                    className="px-4 py-2 rounded-xl border border-[#E2AF3B]/55 text-xs font-bold text-white cursor-pointer"
                  >
                    Cancel
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowExitModal(false)}
                    className="px-5 py-2 rounded-xl bg-rose-600 hover:bg-rose-700 text-xs font-bold text-white cursor-pointer"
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

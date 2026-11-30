import React, { useMemo, useState } from 'react';
import {
  ArrowLeft,
  ChevronDown,
  ChevronUp,
  Clapperboard,
  Film,
  Heart,
  Lock,
  Maximize2,
  Pause,
  Play,
  RefreshCw,
  Search,
  Settings,
  SlidersHorizontal,
  Star,
  Subtitles,
  Tv,
  Volume2,
} from 'lucide-react';
import {
  getLicenseLabel,
  type AppLanguage,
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
      streamFormat: StreamFormat;
      playerEngine: PlayerEngine;
      language: AppLanguage;
    }>
  ) => Promise<void>;
}

type TvScreen = 'splash' | 'expired' | 'home' | 'livetv' | 'movies' | 'series' | 'settings';

interface SampleChannel {
  id: string;
  name: string;
  code: string;
  category: 'Sports' | 'Cinéma' | 'Documentaires' | 'Actualités';
  currentProgram: string;
  nextProgram: string;
  resolution: string;
}

interface SampleVod {
  id: string;
  title: string;
  kind: 'movies' | 'series';
  genre: string;
  year: string;
  rating: string;
  duration: string;
  cast: string;
  synopsis: string;
  seasons?: number;
  gradient: string;
}

const SAMPLE_CHANNELS: SampleChannel[] = [
  {
    id: 'ch_1',
    name: 'Studio Sport UHD',
    code: 'SS4K',
    category: 'Sports',
    currentProgram: 'Avant-match · Finale Européenne (Direct 4K HDR)',
    nextProgram: '22:45 · Débriefing & Analyses tactiques',
    resolution: '4K · 60fps',
  },
  {
    id: 'ch_2',
    name: 'Ciné Horizon Premium',
    code: 'CHP',
    category: 'Cinéma',
    currentProgram: 'L’Architecte du Nord (Version Originale STFR)',
    nextProgram: '23:10 · Making-of & Entretien réalisateur',
    resolution: '4K · Dolby 5.1',
  },
  {
    id: 'ch_3',
    name: 'Planète Sciences HD',
    code: 'PSHD',
    category: 'Documentaires',
    currentProgram: 'Les profondeurs de l’Atlantique Nord',
    nextProgram: '22:30 · Ingénierie des télescopes orbitaux',
    resolution: '1080p · 50fps',
  },
  {
    id: 'ch_4',
    name: 'Info Continue 24',
    code: 'IC24',
    category: 'Actualités',
    currentProgram: 'Le Journal du Soir · Édition Internationale',
    nextProgram: '22:00 · Économie & Technologies',
    resolution: '1080p · 50fps',
  },
  {
    id: 'ch_5',
    name: 'Arena Motorsport 4K',
    code: 'AM4K',
    category: 'Sports',
    currentProgram: 'Qualifications Grand Prix · Tour chrono',
    nextProgram: '23:00 · Rétrospective Endurance',
    resolution: '4K · 60fps',
  },
  {
    id: 'ch_6',
    name: 'Classiques du 7e Art',
    code: 'C7A',
    category: 'Cinéma',
    currentProgram: 'Nuit sur Tokyo (Restauration 4K)',
    nextProgram: '23:20 · Courts métrages primés',
    resolution: '1080p · 24fps',
  },
];

const SAMPLE_VOD: SampleVod[] = [
  {
    id: 'vod_1',
    title: 'Horizon Boréal',
    kind: 'movies',
    genre: 'Science-Fiction',
    year: '2026',
    rating: '8.7',
    duration: '2h 14m',
    cast: 'Claire Moreau, Karim Benali, Henrik Lind',
    synopsis:
      'Une équipe d’océanographes découvre une anomalie magnétique sous la banquise arctique qui redéfinit les lois des télécommunications orbitales.',
    gradient: 'from-[#1D4ED8] via-[#12151E] to-[#08090D]',
  },
  {
    id: 'vod_2',
    title: 'Le Dernier Méridien',
    kind: 'movies',
    genre: 'Thriller',
    year: '2025',
    rating: '8.3',
    duration: '1h 58m',
    cast: 'Lucas Vermeulen, Nadia El-Mansouri',
    synopsis:
      'À bord d’un train transcontinental bloqué dans les Alpes, un ingénieur acoustique intercepte un signal crypté destiné à détourner un satellite.',
    gradient: 'from-[#0369A1] via-[#12151E] to-[#08090D]',
  },
  {
    id: 'vod_3',
    title: 'Chroniques d’Obsidienne',
    kind: 'series',
    genre: 'Drame',
    year: '2026',
    rating: '9.0',
    duration: '3 Saisons',
    seasons: 3,
    cast: 'Sofia Alvarez, Thomas Laurent, Kenji Sato',
    synopsis:
      'Dans une métropole architecturale futuriste, deux générations de bâtisseurs s’affrontent autour du contrôle d’un réseau énergétique souterrain.',
    gradient: 'from-[#1E3A8A] via-[#12151E] to-[#08090D]',
  },
  {
    id: 'vod_4',
    title: 'Fréquence Zéro',
    kind: 'series',
    genre: 'Enquête',
    year: '2025',
    rating: '8.5',
    duration: '2 Saisons',
    seasons: 2,
    cast: 'Amine Haddad, Elena Rossi',
    synopsis:
      'Une unité spécialisée dans la sécurité des câbles sous-marins enquête sur des coupures synchronisées à travers la Méditerranée.',
    gradient: 'from-[#0F766E] via-[#12151E] to-[#08090D]',
  },
];

export const AndroidTvPreview: React.FC<AndroidTvPreviewProps> = ({
  device,
  playlists,
  onUpdateDeviceSettings,
}) => {
  const [screen, setScreen] = useState<TvScreen>('home');
  const [selectedCategory, setSelectedCategory] = useState<string>('Tous');
  const [channelSearch, setChannelSearch] = useState('');
  const [favoriteIds, setFavoriteIds] = useState<string[]>(['ch_1', 'vod_3']);
  const [previewChannel, setPreviewChannel] = useState<SampleChannel>(SAMPLE_CHANNELS[0]);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isPlaying, setIsPlaying] = useState(true);
  const [audioTrack, setAudioTrack] = useState('Français (Dolby 5.1)');
  const [subtitleTrack, setSubtitleTrack] = useState('Désactivés');
  const [showTracksPanel, setShowTracksPanel] = useState(false);

  // VOD state
  const [vodSearch, setVodSearch] = useState('');
  const [selectedVod, setSelectedVod] = useState<SampleVod | null>(null);
  const [selectedSeason, setSelectedSeason] = useState(1);

  // Settings portal reload state
  const [activePlaylistId, setActivePlaylistId] = useState<string>(
    playlists.find((p) => p.isDefault)?.id ?? playlists[0]?.id ?? ''
  );
  const [reloading, setReloading] = useState(false);

  const categories = ['Favoris', 'Tous', 'Sports', 'Cinéma', 'Documentaires', 'Actualités'];

  const filteredChannels = useMemo(() => {
    return SAMPLE_CHANNELS.filter((ch) => {
      const catOk =
        selectedCategory === 'Tous' ||
        (selectedCategory === 'Favoris' && favoriteIds.includes(ch.id)) ||
        ch.category === selectedCategory;
      const q = channelSearch.trim().toLowerCase();
      const searchOk = !q || ch.name.toLowerCase().includes(q);
      return catOk && searchOk;
    });
  }, [selectedCategory, favoriteIds, channelSearch]);

  const filteredVod = useMemo(() => {
    const kind = screen === 'series' ? 'series' : 'movies';
    return SAMPLE_VOD.filter(
      (item) =>
        item.kind === kind &&
        (!vodSearch.trim() || item.title.toLowerCase().includes(vodSearch.trim().toLowerCase()))
    );
  }, [screen, vodSearch]);

  const toggleFavorite = (id: string) => {
    setFavoriteIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const switchChannelByOffset = (offset: number) => {
    const idx = SAMPLE_CHANNELS.findIndex((c) => c.id === previewChannel.id);
    const nextIdx = (idx + offset + SAMPLE_CHANNELS.length) % SAMPLE_CHANNELS.length;
    setPreviewChannel(SAMPLE_CHANNELS[nextIdx]);
  };

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-6">
      {/* Screen Switcher Bar (Outside the TV bezel) */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div className="space-y-1.5">
          <div className="text-xs font-medium text-[#38BDF8]">
            Simulateur 10-Foot Jetpack Compose for TV · Synchronisé avec {device.macAddress}
          </div>
          <h1 className="text-2xl sm:text-3xl font-bold text-white tracking-tight">
            Aperçu interactif Android TV & Media3
          </h1>
        </div>

        <div className="inline-flex flex-wrap items-center gap-1 p-1 bg-[#12151E] border border-[#1F2433] rounded-xl">
          {(
            [
              ['splash', '1. Splash'],
              ['expired', 'Licence expirée'],
              ['home', '2. Hub TV'],
              ['livetv', '3. Live TV 3 Col.'],
              ['movies', '4. Films VOD'],
              ['series', '4. Séries'],
              ['settings', '5. Paramètres'],
            ] as const
          ).map(([id, label]) => (
            <button
              key={id}
              type="button"
              onClick={() => {
                setScreen(id);
                setSelectedVod(null);
                setIsFullscreen(false);
              }}
              className={`px-3 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
                screen === id ? 'bg-[#2563EB] text-white' : 'text-slate-400 hover:text-white'
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {/* =================================================================== */}
      {/* 16:9 ANDROID TV FRAME                                               */}
      {/* =================================================================== */}
      <div className="relative rounded-2xl bg-[#08090D] border-2 border-[#1F2433] overflow-hidden shadow-2xl min-h-[600px] flex flex-col">
        {/* Discreet Android TV Top Bar (Hidden on Splash & Fullscreen) */}
        {screen !== 'splash' && screen !== 'expired' && !isFullscreen && (
          <div className="px-6 py-3.5 border-b border-[#1F2433] bg-[#0B0D14] flex flex-wrap items-center justify-between gap-4 text-xs">
            <div className="flex items-center gap-4">
              {screen !== 'home' && (
                <button
                  type="button"
                  onClick={() => {
                    if (selectedVod) setSelectedVod(null);
                    else setScreen('home');
                  }}
                  className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md bg-[#12151E] border border-[#1F2433] hover:border-[#38BDF8] text-slate-200 cursor-pointer"
                >
                  <ArrowLeft className="w-3.5 h-3.5" />
                  Retour
                </button>
              )}
              <span className="font-display font-bold text-white text-sm tracking-tight">
                Diamond<span className="text-[#38BDF8]">+</span>
              </span>
              <span className="text-slate-500 hidden sm:inline">|</span>
              <span className="text-slate-400 hidden sm:inline">
                Interface UI de démonstration (aucun flux réel intégré)
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-x-4 gap-y-1 font-mono text-[11px] text-slate-400 tabular-nums">
              <span>
                MAC: <strong className="text-slate-200">{device.macAddress}</strong>
              </span>
              <span>
                Key: <strong className="text-slate-200">{device.deviceKey}</strong>
              </span>
              <span className="text-[#38BDF8]">{getLicenseLabel(device.licenseType)}</span>
            </div>
          </div>
        )}

        {/* SCREEN 1: SPLASH & LICENSE CHECK */}
        {screen === 'splash' && (
          <div className="flex-1 flex flex-col items-center justify-center p-10 text-center space-y-6 bg-[#08090D]">
            <div className="w-20 h-20 rounded-2xl bg-[#12151E] border border-[#38BDF8]/50 flex items-center justify-center">
              <svg width="42" height="42" viewBox="0 0 36 36" fill="none" aria-hidden="true">
                <path
                  d="M18 3L31 14L18 33L5 14L18 3Z"
                  stroke="#38BDF8"
                  strokeWidth="2.2"
                  fill="#2563EB"
                  fillOpacity="0.22"
                />
                <path d="M5 14H31M18 3L13 14L18 33L23 14L18 3Z" stroke="#38BDF8" strokeWidth="1.5" />
              </svg>
            </div>
            <div className="space-y-2">
              <div className="text-3xl font-bold text-white tracking-tight">
                Diamond<span className="text-[#38BDF8]">+</span>
              </div>
              <p className="text-xs text-slate-400 font-mono tabular-nums">
                Vérification de la licence pour {device.macAddress} · Chargement des playlists (
                {playlists.length})...
              </p>
            </div>
            <div className="w-64 h-1.5 bg-[#12151E] rounded-full overflow-hidden">
              <div className="w-2/3 h-full bg-[#2563EB] rounded-full" />
            </div>
            <div className="flex items-center gap-3 pt-2">
              <button
                type="button"
                onClick={() => setScreen('home')}
                className="px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg cursor-pointer"
              >
                Ouvrir le Hub Principal
              </button>
              <button
                type="button"
                onClick={() => setScreen('expired')}
                className="px-4 py-2.5 bg-[#12151E] border border-[#1F2433] hover:border-[#38BDF8] text-slate-300 text-xs font-medium rounded-lg cursor-pointer"
              >
                Simuler licence expirée
              </button>
            </div>
          </div>
        )}

        {/* SCREEN 1B: EXPIRED LICENSE LOCK SCREEN WITH QR CODE */}
        {screen === 'expired' && (
          <div className="flex-1 flex items-center justify-center p-8 sm:p-12 bg-[#08090D]">
            <div className="max-w-2xl w-full rounded-2xl bg-[#12151E] border border-[#1F2433] p-8 grid grid-cols-1 md:grid-cols-12 gap-8 items-center">
              <div className="md:col-span-7 space-y-5">
                <div className="text-xs font-medium text-amber-400">
                  Période d’essai terminée · Activation requise
                </div>
                <h2 className="text-2xl font-bold text-white tracking-tight">
                  Votre licence Diamond+ a expiré
                </h2>
                <p className="text-xs text-slate-300 leading-relaxed">
                  Rendez-vous sur le portail web Diamond+ ou scannez le QR Code ci-contre pour
                  activer votre appareil (licence 1 An ou À vie).
                </p>

                <div className="space-y-2.5 pt-2 border-t border-[#1F2433] font-mono tabular-nums">
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-slate-400">Adresse MAC :</span>
                    <span className="text-white font-semibold">{device.macAddress}</span>
                  </div>
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-slate-400">Device Key :</span>
                    <span className="text-[#38BDF8] font-semibold">{device.deviceKey}</span>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={() => setScreen('home')}
                  className="px-4 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg cursor-pointer"
                >
                  Revenir à l’accueil (Démo)
                </button>
              </div>

              <div className="md:col-span-5 flex flex-col items-center justify-center space-y-3">
                <QrCodeSvg
                  value={`https://diamondplus.app/activate?mac=${device.macAddress}&key=${device.deviceKey}`}
                  size={156}
                />
                <span className="text-[11px] text-slate-400 text-center">
                  Scannez pour activer instantanément
                </span>
              </div>
            </div>
          </div>
        )}

        {/* SCREEN 2: HOME HUB (4 Large D-Pad Tiles with Cyan Focus + Scale 1.05) */}
        {screen === 'home' && (
          <div className="flex-1 p-8 sm:p-10 flex flex-col justify-between gap-8">
            <div className="space-y-1">
              <h2 className="text-2xl font-bold text-white tracking-tight">Accueil Diamond+</h2>
              <p className="text-xs text-slate-400">
                Playlist active :{' '}
                <span className="text-slate-200 font-medium">
                  {playlists.find((p) => p.id === activePlaylistId)?.name ??
                    playlists[0]?.name ??
                    'Aucune playlist configurée'}
                </span>{' '}
                · Survol ou Tab pour visualiser le focus D-Pad cyan (#38BDF8)
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5 my-auto">
              {[
                {
                  id: 'livetv' as const,
                  title: 'Live TV',
                  subtitle: 'Vue 3 colonnes · Mini-Player PiP & EPG',
                  icon: Tv,
                },
                {
                  id: 'movies' as const,
                  title: 'Films (VOD)',
                  subtitle: 'Catalogue HD · Reprise & Favoris',
                  icon: Film,
                },
                {
                  id: 'series' as const,
                  title: 'Séries',
                  subtitle: 'Saisons & Épisodes · Multi-audio',
                  icon: Clapperboard,
                },
                {
                  id: 'settings' as const,
                  title: 'Paramètres',
                  subtitle: 'Playlists · PIN · Media3 HW/SW',
                  icon: Settings,
                },
              ].map((tile) => {
                const Icon = tile.icon;
                return (
                  <button
                    key={tile.id}
                    type="button"
                    onClick={() => setScreen(tile.id)}
                    className="group text-left rounded-2xl bg-[#12151E] border-2 border-[#1F2433] hover:border-[#38BDF8] focus-visible:border-[#38BDF8] focus-visible:outline-none hover:scale-[1.04] focus-visible:scale-[1.04] transition-transform duration-150 p-7 min-h-[210px] flex flex-col justify-between cursor-pointer"
                  >
                    <div className="w-12 h-12 rounded-xl bg-[#08090D] border border-[#1F2433] group-hover:border-[#38BDF8]/50 flex items-center justify-center text-[#38BDF8]">
                      <Icon className="w-6 h-6" />
                    </div>
                    <div className="space-y-1.5">
                      <div className="text-xl font-bold text-white">{tile.title}</div>
                      <div className="text-xs text-slate-400 leading-relaxed">{tile.subtitle}</div>
                    </div>
                  </button>
                );
              })}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-500 border-t border-[#1F2433] pt-4">
              <span>Moteur : {device.playerEngine === 'exoplayer_hw' ? 'ExoPlayer Hardware 4K' : 'ExoPlayer Software'}</span>
              <span>Format : {device.streamFormat.toUpperCase()} · Langue : {device.language.toUpperCase()}</span>
            </div>
          </div>
        )}

        {/* SCREEN 3: LIVE TV 3-COLUMN IBO STYLE + FULLSCREEN MEDIA3 OSD */}
        {screen === 'livetv' && !isFullscreen && (
          <div className="flex-1 p-5 grid grid-cols-1 lg:grid-cols-12 gap-4">
            {/* Col 1: Categories + Search */}
            <div className="lg:col-span-3 rounded-xl bg-[#12151E] border border-[#1F2433] p-4 flex flex-col space-y-3">
              <div className="text-sm font-bold text-white">Catégories</div>
              <div className="relative">
                <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={channelSearch}
                  onChange={(e) => setChannelSearch(e.target.value)}
                  placeholder="Recherche rapide..."
                  className="w-full pl-8 pr-3 py-1.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-xs text-white"
                />
              </div>
              <div className="space-y-1.5 flex-1">
                {categories.map((cat) => (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => setSelectedCategory(cat)}
                    className={`w-full text-left px-3 py-2 rounded-lg text-xs font-medium transition-all cursor-pointer border ${
                      selectedCategory === cat
                        ? 'bg-[#2563EB]/20 border-[#38BDF8] text-white scale-[1.02]'
                        : 'border-transparent text-slate-300 hover:bg-[#171B27]'
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>
            </div>

            {/* Col 2: Channel List */}
            <div className="lg:col-span-4 rounded-xl bg-[#12151E] border border-[#1F2433] p-4 flex flex-col space-y-3">
              <div className="text-sm font-bold text-white">
                Chaînes ({filteredChannels.length})
              </div>
              <div className="space-y-2 flex-1 overflow-y-auto">
                {filteredChannels.map((ch) => {
                  const active = previewChannel.id === ch.id;
                  const isFav = favoriteIds.includes(ch.id);
                  return (
                    <div
                      key={ch.id}
                      onClick={() => {
                        if (active) setIsFullscreen(true);
                        else setPreviewChannel(ch);
                      }}
                      className={`p-3 rounded-xl border transition-all flex items-center justify-between gap-3 cursor-pointer ${
                        active
                          ? 'bg-[#2563EB]/20 border-[#38BDF8] scale-[1.02]'
                          : 'bg-[#08090D]/60 border-transparent hover:border-[#1F2433]'
                      }`}
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <div className="w-10 h-10 rounded-lg bg-[#08090D] border border-[#1F2433] flex items-center justify-center font-mono text-[10px] font-bold text-[#38BDF8] shrink-0">
                          {ch.code}
                        </div>
                        <div className="min-w-0">
                          <div className="text-xs font-semibold text-white truncate">{ch.name}</div>
                          <div className="text-[11px] text-slate-400 truncate">
                            {ch.currentProgram}
                          </div>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          toggleFavorite(ch.id);
                        }}
                        aria-label="Basculer favori"
                        className="p-1.5 text-slate-400 hover:text-[#38BDF8] cursor-pointer"
                      >
                        <Heart
                          className={`w-3.5 h-3.5 ${isFav ? 'fill-[#38BDF8] text-[#38BDF8]' : ''}`}
                        />
                      </button>
                    </div>
                  );
                })}
              </div>
            </div>

            {/* Col 3: Mini-Player PiP + EPG Guide */}
            <div className="lg:col-span-5 flex flex-col gap-4">
              <div
                onClick={() => setIsFullscreen(true)}
                className="relative aspect-video rounded-xl overflow-hidden bg-gradient-to-br from-[#0F172A] via-[#08090D] to-[#12151E] border border-[#1F2433] hover:border-[#38BDF8] cursor-pointer flex flex-col justify-between p-4 group"
              >
                <div className="flex items-center justify-between text-[11px] font-mono text-slate-300">
                  <span>PiP · {previewChannel.resolution}</span>
                  <span>{device.streamFormat.toUpperCase()}</span>
                </div>
                <div className="text-center space-y-2">
                  <div className="inline-flex items-center justify-center w-12 h-12 rounded-full bg-[#2563EB]/90 text-white group-hover:scale-105 transition-transform">
                    <Maximize2 className="w-5 h-5" />
                  </div>
                  <div className="text-xs font-semibold text-white">{previewChannel.name}</div>
                  <div className="text-[11px] text-slate-400">
                    Cliquer (OK télécommande) pour le plein écran Media3
                  </div>
                </div>
                <div className="h-1 bg-[#1F2433] rounded-full overflow-hidden">
                  <div className="w-3/5 h-full bg-[#38BDF8]" />
                </div>
              </div>

              <div className="flex-1 rounded-xl bg-[#12151E] border border-[#1F2433] p-5 space-y-3">
                <div className="flex items-center justify-between">
                  <div className="text-base font-bold text-white">{previewChannel.name}</div>
                  <span className="text-xs font-mono text-slate-400">{previewChannel.category}</span>
                </div>
                <div className="space-y-1">
                  <div className="text-xs text-[#38BDF8] font-medium">Programme en cours</div>
                  <div className="text-sm text-white">{previewChannel.currentProgram}</div>
                </div>
                <div className="space-y-1 pt-2 border-t border-[#1F2433]">
                  <div className="text-xs text-slate-400">À suivre</div>
                  <div className="text-xs text-slate-300">{previewChannel.nextProgram}</div>
                </div>
              </div>
            </div>
          </div>
        )}

        {/* SCREEN 3B: FULLSCREEN MEDIA3 EXOPLAYER WITH OSD */}
        {screen === 'livetv' && isFullscreen && (
          <div className="flex-1 relative bg-gradient-to-br from-[#060B18] via-[#08090D] to-[#0B1426] p-7 flex flex-col justify-between">
            <div className="flex items-start justify-between gap-4">
              <div>
                <div className="text-xs font-mono text-[#38BDF8]">
                  Media3 ExoPlayer ·{' '}
                  {device.playerEngine === 'exoplayer_hw' ? 'Décodage Matériel' : 'Décodage Logiciel'}{' '}
                  · {previewChannel.resolution}
                </div>
                <h2 className="text-2xl font-bold text-white mt-1">{previewChannel.name}</h2>
                <p className="text-sm text-slate-300">{previewChannel.currentProgram}</p>
              </div>
              <button
                type="button"
                onClick={() => setIsFullscreen(false)}
                className="px-4 py-2 bg-[#12151E] border border-[#1F2433] hover:border-[#38BDF8] text-xs font-semibold text-white rounded-lg cursor-pointer"
              >
                Quitter plein écran
              </button>
            </div>

            <div className="my-auto text-center space-y-2 py-12">
              <div className="text-sm font-mono text-slate-400">
                {isPlaying ? 'Lecture flux démo en cours' : 'En pause'} · Audio : {audioTrack} ·
                Sous-titres : {subtitleTrack}
              </div>
            </div>

            {/* OSD Controls Bar */}
            <div className="rounded-xl bg-[#12151E]/95 border border-[#1F2433] p-4 flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setIsPlaying((p) => !p)}
                  className="inline-flex items-center gap-1.5 px-4 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg cursor-pointer"
                >
                  {isPlaying ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
                  {isPlaying ? 'Pause' : 'Lecture'}
                </button>
                <button
                  type="button"
                  onClick={() => switchChannelByOffset(-1)}
                  className="inline-flex items-center gap-1 px-3 py-2 bg-[#08090D] border border-[#1F2433] hover:border-[#38BDF8] text-xs text-white rounded-lg cursor-pointer"
                >
                  <ChevronDown className="w-3.5 h-3.5" />
                  CH-
                </button>
                <button
                  type="button"
                  onClick={() => switchChannelByOffset(1)}
                  className="inline-flex items-center gap-1 px-3 py-2 bg-[#08090D] border border-[#1F2433] hover:border-[#38BDF8] text-xs text-white rounded-lg cursor-pointer"
                >
                  <ChevronUp className="w-3.5 h-3.5" />
                  CH+
                </button>
              </div>

              <button
                type="button"
                onClick={() => setShowTracksPanel((v) => !v)}
                className="inline-flex items-center gap-2 px-3.5 py-2 bg-[#08090D] border border-[#1F2433] hover:border-[#38BDF8] text-xs text-slate-200 rounded-lg cursor-pointer"
              >
                <Volume2 className="w-3.5 h-3.5 text-[#38BDF8]" />
                <Subtitles className="w-3.5 h-3.5 text-[#38BDF8]" />
                Pistes Audio & Sous-titres
              </button>
            </div>

            {showTracksPanel && (
              <div className="absolute right-6 bottom-24 w-72 rounded-xl bg-[#12151E] border border-[#38BDF8]/50 p-4 space-y-4 shadow-2xl">
                <div className="space-y-1.5">
                  <div className="text-xs font-bold text-white">Piste Audio</div>
                  {['Français (Dolby 5.1)', 'English (Original)', 'Arabe (Stereo)'].map((t) => (
                    <button
                      key={t}
                      type="button"
                      onClick={() => setAudioTrack(t)}
                      className={`w-full text-left px-2.5 py-1.5 rounded text-xs cursor-pointer ${
                        audioTrack === t ? 'bg-[#2563EB] text-white' : 'text-slate-300 hover:bg-[#171B27]'
                      }`}
                    >
                      {t}
                    </button>
                  ))}
                </div>
                <div className="space-y-1.5 pt-2 border-t border-[#1F2433]">
                  <div className="text-xs font-bold text-white">Sous-titres</div>
                  {['Désactivés', 'Français', 'English', 'Español'].map((s) => (
                    <button
                      key={s}
                      type="button"
                      onClick={() => setSubtitleTrack(s)}
                      className={`w-full text-left px-2.5 py-1.5 rounded text-xs cursor-pointer ${
                        subtitleTrack === s ? 'bg-[#2563EB] text-white' : 'text-slate-300 hover:bg-[#171B27]'
                      }`}
                    >
                      {s}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

        {/* SCREEN 4: VOD MOVIES & SERIES */}
        {(screen === 'movies' || screen === 'series') && !selectedVod && (
          <div className="flex-1 p-6 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <h2 className="text-xl font-bold text-white">
                {screen === 'movies' ? 'Films (VOD)' : 'Séries'}
              </h2>
              <div className="relative w-full sm:w-64">
                <Search className="w-4 h-4 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={vodSearch}
                  onChange={(e) => setVodSearch(e.target.value)}
                  placeholder="Rechercher un titre..."
                  className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#12151E] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-xs text-white"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
              {filteredVod.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => {
                    setSelectedVod(item);
                    setSelectedSeason(1);
                  }}
                  className="text-left rounded-xl overflow-hidden bg-[#12151E] border-2 border-[#1F2433] hover:border-[#38BDF8] hover:scale-[1.03] transition-all cursor-pointer"
                >
                  <div
                    className={`aspect-[3/4] bg-gradient-to-br ${item.gradient} p-5 flex flex-col justify-between`}
                  >
                    <div className="flex items-center justify-between text-xs font-mono text-white/90">
                      <span>{item.year}</span>
                      <span className="inline-flex items-center gap-1">
                        <Star className="w-3 h-3 fill-[#38BDF8] text-[#38BDF8]" />
                        {item.rating}
                      </span>
                    </div>
                    <div>
                      <div className="text-xs text-[#38BDF8]">{item.genre}</div>
                      <div className="text-lg font-bold text-white mt-0.5">{item.title}</div>
                    </div>
                  </div>
                  <div className="p-3.5 text-xs text-slate-400 flex items-center justify-between">
                    <span>{item.duration}</span>
                    <span className="text-slate-200">Détails</span>
                  </div>
                </button>
              ))}
            </div>
          </div>
        )}

        {/* SCREEN 4B: VOD / SERIES DETAIL */}
        {(screen === 'movies' || screen === 'series') && selectedVod && (
          <div className="flex-1 p-8 grid grid-cols-1 md:grid-cols-12 gap-8 items-start">
            <div
              className={`md:col-span-4 aspect-[3/4] rounded-2xl bg-gradient-to-br ${selectedVod.gradient} border border-[#1F2433] p-6 flex flex-col justify-end`}
            >
              <div className="text-xs text-[#38BDF8]">{selectedVod.genre}</div>
              <div className="text-2xl font-bold text-white mt-1">{selectedVod.title}</div>
            </div>

            <div className="md:col-span-8 space-y-5">
              <div className="space-y-2">
                <div className="text-xs text-slate-400 font-mono tabular-nums">
                  {selectedVod.year} · {selectedVod.duration} · Note {selectedVod.rating}/10
                </div>
                <h2 className="text-3xl font-bold text-white">{selectedVod.title}</h2>
                <p className="text-sm text-slate-300 leading-relaxed">{selectedVod.synopsis}</p>
              </div>

              <div className="text-xs text-slate-400">
                <span className="text-slate-200 font-semibold">Casting :</span> {selectedVod.cast}
              </div>

              {selectedVod.seasons && (
                <div className="space-y-3 pt-2 border-t border-[#1F2433]">
                  <div className="flex items-center gap-2">
                    {Array.from({ length: selectedVod.seasons }, (_, i) => i + 1).map((s) => (
                      <button
                        key={s}
                        type="button"
                        onClick={() => setSelectedSeason(s)}
                        className={`px-3 py-1.5 rounded-lg text-xs font-medium cursor-pointer ${
                          selectedSeason === s
                            ? 'bg-[#2563EB] text-white'
                            : 'bg-[#12151E] border border-[#1F2433] text-slate-300'
                        }`}
                      >
                        Saison {s}
                      </button>
                    ))}
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                    {[1, 2, 3].map((ep) => (
                      <div
                        key={ep}
                        className="p-3 rounded-lg bg-[#12151E] border border-[#1F2433] text-xs text-slate-200"
                      >
                        S0{selectedSeason}E0{ep} · Épisode {ep} (48 min)
                      </div>
                    ))}
                  </div>
                </div>
              )}

              <div className="flex flex-wrap items-center gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => {
                    setScreen('livetv');
                    setIsFullscreen(true);
                  }}
                  className="inline-flex items-center gap-2 px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg cursor-pointer"
                >
                  <Play className="w-4 h-4" />
                  Lire avec Media3
                </button>
                <button
                  type="button"
                  onClick={() => toggleFavorite(selectedVod.id)}
                  className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#12151E] border border-[#1F2433] hover:border-[#38BDF8] text-white text-xs font-medium rounded-lg cursor-pointer"
                >
                  <Heart
                    className={`w-4 h-4 ${
                      favoriteIds.includes(selectedVod.id) ? 'fill-[#38BDF8] text-[#38BDF8]' : ''
                    }`}
                  />
                  {favoriteIds.includes(selectedVod.id)
                    ? 'Dans vos favoris'
                    : 'Ajouter aux favoris'}
                </button>
              </div>
            </div>
          </div>
        )}

        {/* SCREEN 5: SETTINGS */}
        {screen === 'settings' && (
          <div className="flex-1 p-6 sm:p-8 grid grid-cols-1 lg:grid-cols-2 gap-6">
            <div className="rounded-xl bg-[#12151E] border border-[#1F2433] p-6 space-y-4">
              <div className="flex items-center justify-between">
                <h2 className="text-base font-bold text-white">Playlists & Portail</h2>
                <button
                  type="button"
                  onClick={() => {
                    setReloading(true);
                    setTimeout(() => setReloading(false), 900);
                  }}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#08090D] border border-[#1F2433] hover:border-[#38BDF8] text-xs text-[#38BDF8] rounded-lg cursor-pointer"
                >
                  <RefreshCw className={`w-3.5 h-3.5 ${reloading ? 'animate-spin' : ''}`} />
                  {reloading ? 'Rechargement...' : 'Reload Portal'}
                </button>
              </div>

              <div className="space-y-2">
                {playlists.length === 0 ? (
                  <p className="text-xs text-slate-400">
                    Ajoutez une playlist depuis le portail web « Playlists » pour la voir ici.
                  </p>
                ) : (
                  playlists.map((pl) => (
                    <button
                      key={pl.id}
                      type="button"
                      onClick={() => setActivePlaylistId(pl.id)}
                      className={`w-full text-left p-3.5 rounded-lg border text-xs flex items-center justify-between cursor-pointer ${
                        activePlaylistId === pl.id
                          ? 'bg-[#2563EB]/20 border-[#38BDF8] text-white'
                          : 'bg-[#08090D] border-[#1F2433] text-slate-300'
                      }`}
                    >
                      <span>{pl.name}</span>
                      <span className="font-mono text-slate-400">{pl.type.toUpperCase()}</span>
                    </button>
                  ))
                )}
              </div>

              <div className="pt-3 border-t border-[#1F2433] flex items-center justify-between text-xs">
                <span className="text-slate-300 flex items-center gap-2">
                  <Lock className="w-3.5 h-3.5 text-[#38BDF8]" />
                  Contrôle parental (Code PIN)
                </span>
                <span className="font-mono text-white tabular-nums">{device.parentalPin}</span>
              </div>
            </div>

            <div className="rounded-xl bg-[#12151E] border border-[#1F2433] p-6 space-y-5">
              <h2 className="text-base font-bold text-white flex items-center gap-2">
                <SlidersHorizontal className="w-4 h-4 text-[#38BDF8]" />
                Lecteur Media3 & Préférences
              </h2>

              <div className="space-y-2">
                <label className="text-xs text-slate-400">Décodeur AndroidX Media3</label>
                <div className="grid grid-cols-2 gap-2">
                  {(
                    [
                      ['exoplayer_hw', 'ExoPlayer Hardware'],
                      ['exoplayer_sw', 'ExoPlayer Software'],
                    ] as const
                  ).map(([val, label]) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => void onUpdateDeviceSettings({ playerEngine: val })}
                      className={`py-2 px-3 rounded-lg text-xs font-medium border cursor-pointer ${
                        device.playerEngine === val
                          ? 'bg-[#2563EB] border-[#38BDF8] text-white'
                          : 'bg-[#08090D] border-[#1F2433] text-slate-300'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>

              <div className="space-y-2">
                <label className="text-xs text-slate-400">Format de flux</label>
                <div className="grid grid-cols-2 gap-2">
                  {(
                    [
                      ['m3u8', 'HLS (.m3u8)'],
                      ['ts', 'MPEG-TS (.ts)'],
                    ] as const
                  ).map(([val, label]) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => void onUpdateDeviceSettings({ streamFormat: val })}
                      className={`py-2 px-3 rounded-lg text-xs font-mono border cursor-pointer ${
                        device.streamFormat === val
                          ? 'bg-[#2563EB] border-[#38BDF8] text-white'
                          : 'bg-[#08090D] border-[#1F2433] text-slate-300'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>

              <div className="space-y-2">
                <label className="text-xs text-slate-400">Langue de l’application</label>
                <div className="grid grid-cols-4 gap-2">
                  {(
                    [
                      ['fr', 'FR'],
                      ['en', 'EN'],
                      ['ar', 'AR'],
                      ['es', 'ES'],
                    ] as const
                  ).map(([val, label]) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => void onUpdateDeviceSettings({ language: val })}
                      className={`py-2 rounded-lg text-xs font-mono border cursor-pointer ${
                        device.language === val
                          ? 'bg-[#2563EB] border-[#38BDF8] text-white'
                          : 'bg-[#08090D] border-[#1F2433] text-slate-300'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          </div>
        )}
      </div>
    </section>
  );
};

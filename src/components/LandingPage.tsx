import React, { useState } from 'react';
import {
  ArrowRight,
  Check,
  ChevronDown,
  Copy,
  Crown,
  Download,
  ExternalLink,
  KeyRound,
  Layers,
  MessageCircle,
  Play,
  ShieldAlert,
  Smartphone,
  Sparkles,
  Tv,
  Zap,
} from 'lucide-react';
import {
  DEMO_DEVICE_KEY,
  DEMO_MAC,
  DOWNLOADER_CODE,
  formatMacInput,
  isValidDeviceKey,
  isValidMac,
  type AppSection,
} from '../types/diamond';

interface LandingPageProps {
  onNavigate: (section: AppSection) => void;
  onQuickDeviceAction?: (
    mac: string,
    key: string,
    destination: 'portal' | 'activation'
  ) => Promise<{ ok: boolean; error?: string }>;
}

const HERO_IMAGE = '/src/assets/images/hero_tv_livingroom_1796066861848.jpg';
const CINEMA_IMAGE = '/src/assets/images/vod_cinema_backdrop_1796066862767.jpg';
const HARDWARE_IMAGE = '/src/assets/images/android_tv_hardware_1796066864134.jpg';
const DIRECT_APK_URL =
  'https://github.com/benouariakram/diamond-plus/releases/latest/download/DiamondPlus-v2.4.0.apk';
const GITHUB_ACTIONS_URL =
  'https://github.com/benouariakram/diamond-plus/actions/workflows/build-apk.yml';

const COMPATIBLE_DEVICES = [
  { name: 'Android TV & Mi Box', detail: 'Focus D-Pad Or haute visibilité · Quick-Zap OK' },
  { name: 'Google TV 4K', detail: 'Chromecast, Sony Bravia, TCL & Philips' },
  { name: 'Amazon Fire TV Stick', detail: 'Fire OS · Installation directe code 849201' },
  { name: 'Nvidia Shield TV Pro', detail: 'Décodage matériel Media3 4K HDR 60fps' },
  { name: 'Mobile & Tablette Android', detail: 'Interface tactile adaptative & mode hors-ligne' },
];

const CORE_CAPABILITIES = [
  {
    index: '01.',
    title: 'Navigation TV D-Pad Or & Quick-Zap Live TV (Touche OK)',
    description:
      'Repérage visuel instantané sur Mi Box et Android TV grâce au contour lumineux Or #F5A623 sur chaque film, série et menu. En plein écran Live TV, appuyez sur OK pour ouvrir le tiroir Quick-Zap et changer de catégorie ou de chaîne avec Haut/Bas/Gauche/Droite.',
    span: 'lg:col-span-2',
  },
  {
    index: '02.',
    title: '15 Jours d’Essai Gratuit & Activation Cloud Instantanée',
    description:
      'Chaque appareil bénéficie automatiquement de 15 jours d’essai complet dès l’installation. À l’expiration, connectez-vous simplement sur ce portail avec votre Adresse MAC et votre Device Key pour activer votre licence 1 An ou À vie.',
    span: 'lg:col-span-1',
  },
  {
    index: '03.',
    title: 'Architecture Room SQLite Anti-Crash (50 000+ Séries & Films)',
    description:
      'Indexation en flux continu par lots et pagination matérielle. Même les catalogues Xtream Codes et M3U les plus volumineux s’ouvrent instantanément sans saturation mémoire ni fermeture sur boîtiers TV.',
    span: 'lg:col-span-1',
  },
  {
    index: '04.',
    title: 'Moteur 4K / 60fps AndroidX Media3 (ExoPlayer)',
    description:
      'Bascule automatique entre décodage matériel et logiciel, sélection en direct des pistes audio et sous-titres, rattrapage Replay TV et guide EPG XMLTV en temps réel.',
    span: 'lg:col-span-1',
  },
  {
    index: '05.',
    title: 'Écran d’accueil épuré & Confidentialité MAC / Clé',
    description:
      'L’écran d’accueil TV met 100 % en valeur vos films, séries et chaînes en direct. Votre Adresse MAC et votre Device Key restent protégées dans les onglets Playlists, Activation et Paramètres.',
    span: 'lg:col-span-1',
  },
];

const PRICING_PLANS = [
  {
    index: '01 · DÉCOUVERTE',
    name: 'Essai Gratuit 15 Jours',
    priceMad: '0 MAD',
    priceEur: '0,00 €',
    period: '15 jours complets · Automatique au 1er lancement',
    highlight: false,
    ctaLabel: 'Télécharger & Essayer 15 Jours',
    action: 'download' as const,
    features: [
      'Activé automatiquement sur tout nouvel appareil Android TV / Box',
      'Accès illimité Live TV, Films, Séries, Replay & EPG 4K',
      'Synchronisation Web instantanée par MAC & Device Key',
      'Verrouillage automatique après 15 jours avec QR code d’activation',
    ],
  },
  {
    index: '02 · LICENCE ANNUELLE',
    name: 'Licence Standard 1 An',
    priceMad: '40,00 MAD',
    priceEur: '7,99 €',
    period: 'Validité 365 jours · 1 Crédit Revendeur',
    highlight: false,
    ctaLabel: 'Activer ma MAC (1 An)',
    action: 'activate' as const,
    features: [
      'Déblocage immédiat de votre téléviseur ou boîtier Android TV',
      'Playlists M3U / M3U8 & portails Xtream Codes illimités',
      'Contrôle parental par PIN & réglages TV à distance',
      'Support technique prioritaire & mises à jour Media3',
    ],
  },
  {
    index: '03 · LICENCE PRESTIGE',
    name: 'Licence À Vie (Lifetime)',
    priceMad: '114,99 MAD',
    priceEur: '14,99 €',
    period: 'Paiement unique · Aucun abonnement mensuel',
    highlight: true,
    ctaLabel: 'Activer ma MAC À Vie',
    action: 'activate' as const,
    features: [
      'Activation permanente sans aucune date d’expiration',
      'Toutes les fonctionnalités 4K HDR, Quick-Zap & Téléchargements',
      'Transfert de licence assisté en cas de changement de boîtier TV',
      'Idéal pour les clients finaux et installations clés en main',
    ],
  },
];

const FAQ_ITEMS = [
  {
    question: 'Comment fonctionne la période d’essai gratuite de 15 jours ?',
    answer:
      'Dès que vous installez et ouvrez Diamond+ sur votre Android TV, Mi Box, Fire Stick ou smartphone, votre appareil reçoit automatiquement une licence d’essai gratuite de 15 jours. À la fin des 15 jours, l’application affiche l’écran d’activation avec votre Adresse MAC et votre Device Key pour vous permettre d’activer une licence 1 An ou À vie sur ce site.',
  },
  {
    question: 'Où trouver mon Adresse MAC et ma Device Key dans l’application ?',
    answer:
      'Pour garder votre page d’accueil TV propre et élégante, l’Adresse MAC et la Device Key à 6 chiffres sont masquées sur l’écran d’accueil et accessibles à tout moment dans les menus « Playlists », « Activer » et « Paramètres » (ainsi que sur l’écran de fin d’essai 15 jours).',
  },
  {
    question: 'Comment changer de chaîne en plein écran avec la télécommande ?',
    answer:
      'Pendant la lecture d’une chaîne Live TV en plein écran, appuyez sur le bouton central OK (Entrée) de votre télécommande pour afficher le tiroir Quick-Zap. Utilisez les flèches Haut/Bas/Gauche/Droite pour naviguer entre les catégories et les chaînes avec un contour Or haute visibilité, puis appuyez sur OK pour zapper instantanément.',
  },
  {
    question: 'Diamond+ inclut-il des chaînes TV ou des abonnements ?',
    answer:
      'Non. Diamond+ est exclusivement un lecteur multimédia (Media Player) vide. Nous ne fournissons, ne vendons et n’hébergeons aucune chaîne, playlist M3U, film ou flux vidéo. Vous devez connecter vos propres listes de lecture M3U ou identifiants Xtream Codes.',
  },
  {
    question: 'Comment installer Diamond+ sur Mi Box, Android TV ou Fire Stick ?',
    answer:
      'Installez l’application gratuite Downloader depuis le Play Store ou l’Amazon Appstore, puis saisissez le code court 849201 pour télécharger et installer directement la dernière version stable de l’APK Diamond+.',
  },
  {
    question: 'Je suis revendeur, comment activer les appareils de mes clients ?',
    answer:
      'Rendez-vous dans l’onglet « Revendeur » pour activer n’importe quelle adresse MAC cliente en 1 clic (1 crédit = 1 An, 2 crédits = À vie). Les appareils de vos clients se débloquent en temps réel sans qu’ils aient besoin de saisir d’adresse e-mail.',
  },
];

export const LandingPage: React.FC<LandingPageProps> = ({
  onNavigate,
  onQuickDeviceAction,
}) => {
  const [openFaqIndex, setOpenFaqIndex] = useState<number | null>(0);
  const [copiedCode, setCopiedCode] = useState(false);
  const [heroImgFailed, setHeroImgFailed] = useState(false);
  const [cinemaImgFailed, setCinemaImgFailed] = useState(false);
  const [hardwareImgFailed, setHardwareImgFailed] = useState(false);

  // Interactive Quick MAC + Key Hub state
  const [quickMac, setQuickMac] = useState('');
  const [quickKey, setQuickKey] = useState('');
  const [quickBusy, setQuickBusy] = useState(false);
  const [quickError, setQuickError] = useState('');

  const handleCopyDownloaderCode = async () => {
    try {
      await navigator.clipboard.writeText(DOWNLOADER_CODE);
      setCopiedCode(true);
      setTimeout(() => setCopiedCode(false), 2200);
    } catch {
      setCopiedCode(true);
      setTimeout(() => setCopiedCode(false), 2200);
    }
  };

  const handleQuickSubmit = async (destination: 'portal' | 'activation') => {
    setQuickError('');
    if (!isValidMac(quickMac)) {
      setQuickError('Veuillez saisir une Adresse MAC valide (ex: 00:1A:79:11:22:33).');
      return;
    }
    if (!isValidDeviceKey(quickKey)) {
      setQuickError('Veuillez saisir votre Device Key à 6 chiffres affichée sur la TV.');
      return;
    }
    if (!onQuickDeviceAction) {
      onNavigate(destination);
      return;
    }
    setQuickBusy(true);
    try {
      const res = await onQuickDeviceAction(quickMac, quickKey, destination);
      if (!res.ok) {
        setQuickError(res.error || 'Impossible de connecter cet appareil.');
      }
    } finally {
      setQuickBusy(false);
    }
  };

  return (
    <div className="space-y-24 pb-24">
      {/* =================================================================== */}
      {/* HERO SECTION (Flagship Commercial Showcase + 15-Day Free Trial)     */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6 pt-10 lg:pt-14">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-12 items-stretch">
          <div className="lg:col-span-6 flex flex-col justify-center space-y-6">
            <div className="text-xs font-mono uppercase tracking-[0.18em] text-[#F5A623]">
              ANDROID TV · MI BOX · GOOGLE TV · FIRE STICK · ESSAI GRATUIT 15 JOURS
            </div>

            <h1 className="text-[clamp(2.35rem,4.2vw,3.65rem)] font-bold tracking-tight leading-[1.06] text-white">
              L’expérience IPTV &amp; Media Player 4K ultime sur grand écran
            </h1>

            <p className="text-base lg:text-lg text-slate-300 leading-relaxed max-w-xl">
              Conçu pour une réactivité immédiate à la télécommande. Profitez de{' '}
              <span className="text-white font-semibold">15 jours d’essai gratuit</span> dès
              l’installation, synchronisez vos playlists M3U &amp; Xtream Codes en temps réel et
              activez votre appareil à distance en un clic.
            </p>

            <div className="flex flex-wrap items-center gap-3.5 pt-1">
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center justify-center gap-2.5 px-6 py-3.5 bg-[#F5A623] hover:bg-[#D98E16] text-[#08090D] text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Connexion MAC &amp; Playlists
                <ArrowRight className="w-4 h-4" />
              </button>

              <button
                type="button"
                onClick={() => onNavigate('activation')}
                className="inline-flex items-center justify-center gap-2 px-5 py-3.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                <Zap className="w-4 h-4" />
                Activer ma Licence TV
              </button>

              <a
                href="#download-section"
                className="inline-flex items-center justify-center gap-2 px-5 py-3.5 bg-[#12151E] hover:bg-[#1A1F2E] text-slate-100 border border-[#1F2433] text-sm font-semibold rounded-xl transition-colors whitespace-nowrap shrink-0"
              >
                <Download className="w-4 h-4 text-[#38BDF8]" />
                APK v2.4.0
              </a>
            </div>

            <div className="pt-5 border-t border-[#1F2433] grid grid-cols-3 gap-6">
              <div>
                <div className="text-xl sm:text-2xl font-bold text-[#F5A623] font-mono tabular-nums">
                  15 Jours
                </div>
                <div className="text-xs text-slate-400 mt-1">Essai gratuit automatique</div>
              </div>
              <div>
                <div className="text-xl sm:text-2xl font-bold text-white font-mono tabular-nums">
                  4K 60fps
                </div>
                <div className="text-xs text-slate-400 mt-1">Moteur Media3 &amp; Quick-Zap OK</div>
              </div>
              <div>
                <div className="text-xl sm:text-2xl font-bold text-[#38BDF8] font-mono tabular-nums">
                  {DOWNLOADER_CODE}
                </div>
                <div className="text-xs text-slate-400 mt-1">Code Downloader TV</div>
              </div>
            </div>
          </div>

          <div className="lg:col-span-6 flex">
            <div className="relative w-full rounded-2xl overflow-hidden border border-[#1F2433] bg-[#12151E] min-h-[360px] lg:h-full">
              {!heroImgFailed ? (
                <img
                  src={HERO_IMAGE}
                  alt="Salon moderne équipé d'un téléviseur OLED 4K exécutant le lecteur Diamond+"
                  referrerPolicy="no-referrer"
                  onError={() => setHeroImgFailed(true)}
                  className="w-full h-full object-cover"
                />
              ) : (
                <div className="w-full h-full bg-gradient-to-br from-[#12151E] via-[#0B1224] to-[#08090D] flex items-center justify-center p-8">
                  <Tv className="w-16 h-16 text-[#F5A623]" />
                </div>
              )}

              <div className="absolute inset-0 bg-gradient-to-t from-[#08090D] via-[#08090D]/40 to-transparent" />

              <div className="absolute bottom-0 inset-x-0 p-6 flex flex-col sm:flex-row sm:items-end justify-between gap-4">
                <div className="space-y-1">
                  <div className="text-xs text-[#F5A623] font-mono font-semibold uppercase tracking-wider">
                    Interface TV 10-Foot · Focus D-Pad Or #F5A623
                  </div>
                  <p className="text-sm text-slate-200 max-w-sm">
                    Navigation télécommande ultra-visible sur Films, Séries et Live TV avec zapping
                    rapide des catégories par touche OK en plein écran.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => onNavigate('tv-preview')}
                  className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#08090D]/95 hover:bg-[#12151E] border border-[#F5A623]/60 text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <Play className="w-3.5 h-3.5 text-[#F5A623]" />
                  Simulateur Android TV
                </button>
              </div>
            </div>
          </div>
        </div>

        {/* ================================================================= */}
        {/* INTERACTIVE QUICK MAC + DEVICE KEY ACCESS TERMINAL                */}
        {/* ================================================================= */}
        <div className="mt-10 rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 sm:p-8">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-end">
            <div className="lg:col-span-4 space-y-1.5">
              <div className="text-xs font-mono uppercase tracking-wider text-[#F5A623] flex items-center gap-2">
                <KeyRound className="w-3.5 h-3.5" />
                Connexion Rapide Client (Sans e-mail)
              </div>
              <h2 className="text-lg font-bold text-white">
                Accédez à votre TV par Adresse MAC &amp; Clé
              </h2>
              <p className="text-xs text-slate-400 leading-relaxed">
                Saisissez vos identifiants affichés dans l’onglet Playlists ou sur l’écran de fin
                d’essai 15 jours de votre téléviseur.
              </p>
            </div>

            <div className="lg:col-span-3 space-y-1.5">
              <div className="flex items-center justify-between">
                <label htmlFor="quick-mac" className="text-xs font-medium text-slate-300">
                  Adresse MAC de l’appareil
                </label>
                <button
                  type="button"
                  onClick={() => {
                    setQuickMac(DEMO_MAC);
                    setQuickKey(DEMO_DEVICE_KEY);
                    setQuickError('');
                  }}
                  className="text-[11px] text-[#38BDF8] hover:text-white cursor-pointer"
                >
                  Remplir démo
                </button>
              </div>
              <input
                id="quick-mac"
                type="text"
                value={quickMac}
                onChange={(e) => setQuickMac(formatMacInput(e.target.value))}
                placeholder="00:1A:79:XX:XX:XX"
                maxLength={17}
                className="w-full px-3.5 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#F5A623] focus:outline-none text-sm font-mono text-white tracking-wider tabular-nums"
              />
            </div>

            <div className="lg:col-span-2 space-y-1.5">
              <label htmlFor="quick-key" className="text-xs font-medium text-slate-300">
                Device Key (6 chiffres)
              </label>
              <input
                id="quick-key"
                type="text"
                inputMode="numeric"
                value={quickKey}
                onChange={(e) => setQuickKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                placeholder="123456"
                maxLength={6}
                className="w-full px-3.5 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#F5A623] focus:outline-none text-sm font-mono text-white tracking-[0.22em] tabular-nums"
              />
            </div>

            <div className="lg:col-span-3 flex flex-col sm:flex-row lg:flex-col xl:flex-row gap-2.5">
              <button
                type="button"
                disabled={quickBusy}
                onClick={() => void handleQuickSubmit('portal')}
                className="flex-1 py-2.5 px-4 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-semibold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                {quickBusy ? 'Ouverture...' : 'Gérer mes Playlists'}
              </button>
              <button
                type="button"
                disabled={quickBusy}
                onClick={() => void handleQuickSubmit('activation')}
                className="flex-1 py-2.5 px-4 bg-[#08090D] hover:bg-[#1A2030] border border-[#F5A623]/50 text-[#F5A623] text-xs font-semibold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                Activer Licence
              </button>
            </div>
          </div>

          {quickError && (
            <div className="mt-4 text-xs text-red-300 bg-red-950/40 border border-red-900/60 rounded-lg px-4 py-2.5">
              {quickError}
            </div>
          )}
        </div>

        {/* Mandatory Legal Disclaimer Banner */}
        <div className="mt-6 rounded-xl bg-[#12151E] border border-[#1F2433] px-6 py-4 flex flex-col sm:flex-row sm:items-center gap-4">
          <ShieldAlert className="w-5 h-5 text-[#38BDF8] shrink-0" />
          <p className="text-xs sm:text-sm text-slate-300 leading-relaxed">
            <span className="font-semibold text-white">Avertissement légal :</span> Diamond+ est
            strictement un lecteur multimédia (Media Player). Diamond+ ne fournit, ne vend, ne
            recommande ni n’héberge aucune chaîne TV, playlist M3U, film, série ou contenu
            multimédia. Les utilisateurs doivent fournir leurs propres contenus.
          </p>
        </div>
      </section>

      {/* =================================================================== */}
      {/* COMPATIBILITY STRIP (Clean Typographic Grid, Zero Pill Clutter)     */}
      {/* =================================================================== */}
      <section className="border-y border-[#1F2433] bg-[#0B0D14]">
        <div className="max-w-7xl mx-auto px-6 py-12">
          <div className="flex flex-col md:flex-row md:items-end justify-between gap-4 mb-8">
            <div>
              <h2 className="text-2xl font-bold text-white tracking-tight">
                Compatibilité native sur tous les appareils Android &amp; TV
              </h2>
              <p className="text-sm text-slate-400 mt-1">
                Un seul APK universel optimisé pour les télécommandes D-Pad (Mi Box, Sony, TCL,
                Fire TV) et les écrans tactiles.
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('contact')}
              className="text-sm font-medium text-[#38BDF8] hover:text-white transition-colors inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              Devenir revendeur officiel Diamond+
              <ArrowRight className="w-4 h-4" />
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 divide-y sm:divide-y-0 sm:divide-x divide-[#1F2433] border border-[#1F2433] rounded-xl bg-[#12151E]">
            {COMPATIBLE_DEVICES.map((device) => (
              <div key={device.name} className="p-5 flex flex-col justify-between gap-2">
                <div className="text-sm font-semibold text-white">{device.name}</div>
                <div className="text-xs text-slate-400 leading-relaxed">{device.detail}</div>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* CORE CAPABILITIES (Asymmetric Bento Grid + Editorial Numbering)     */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6 space-y-10">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-end">
          <div className="lg:col-span-7 space-y-3">
            <div className="text-xs font-mono uppercase tracking-wider text-[#38BDF8]">
              INGÉNIERIE ANDROID TV &amp; CLOUD FIRESTORE
            </div>
            <h2 className="text-3xl lg:text-4xl font-bold text-white tracking-tight">
              Conçu pour la rapidité, la visibilité D-Pad et la stabilité sur boîtiers TV
            </h2>
            <p className="text-slate-400 text-base leading-relaxed max-w-2xl">
              Chaque détail a été pensé pour les téléviseurs et boîtiers Android TV : contour de
              sélection Or haute visibilité, zapping rapide par touche OK en plein écran et base de
              données Room paginée ultra-rapide.
            </p>
          </div>
          <div className="lg:col-span-5 flex lg:justify-end">
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="inline-flex items-center gap-2 text-sm font-medium text-[#F5A623] hover:text-white transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              Consulter les tarifs &amp; activer une MAC
              <ArrowRight className="w-4 h-4" />
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
          {CORE_CAPABILITIES.map((cap) => (
            <div
              key={cap.index}
              className={`${cap.span} rounded-2xl bg-[#12151E] border border-[#1F2433] p-7 flex flex-col justify-between space-y-4`}
            >
              <div className="space-y-3">
                <div className="text-xs font-mono text-[#F5A623] tabular-nums">{cap.index}</div>
                <h3 className="text-xl font-semibold text-white tracking-tight">{cap.title}</h3>
                <p className="text-sm text-slate-300 leading-relaxed">{cap.description}</p>
              </div>
            </div>
          ))}
        </div>

        {/* Visual rest showcase banner */}
        <div className="relative rounded-2xl overflow-hidden border border-[#1F2433] bg-[#12151E] h-64 sm:h-72">
          {!cinemaImgFailed ? (
            <img
              src={CINEMA_IMAGE}
              alt="Salle de cinéma privée moderne équipée du lecteur multimédia 4K Diamond+"
              referrerPolicy="no-referrer"
              onError={() => setCinemaImgFailed(true)}
              className="w-full h-full object-cover"
            />
          ) : (
            <div className="w-full h-full bg-gradient-to-r from-[#12151E] to-[#0B1224]" />
          )}
          <div className="absolute inset-0 bg-gradient-to-r from-[#08090D] via-[#08090D]/80 to-transparent" />
          <div className="absolute inset-0 p-8 sm:p-10 flex flex-col justify-center max-w-xl space-y-4">
            <div className="text-xs font-mono uppercase tracking-wider text-[#F5A623]">
              SYNCHRONISATION CLOUD INSTANTANÉE
            </div>
            <h3 className="text-2xl font-bold text-white tracking-tight">
              Gérez vos playlists et votre licence sans jamais taper d’URL à la télécommande
            </h3>
            <p className="text-sm text-slate-300 leading-relaxed">
              Saisissez votre Adresse MAC et votre Device Key sur votre téléphone ou ordinateur. Vos
              chaînes, films et séries apparaissent immédiatement sur votre téléviseur.
            </p>
            <div className="flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center gap-2 px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Ouvrir Manage Playlist
                <ArrowRight className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => onNavigate('activation')}
                className="inline-flex items-center gap-2 px-5 py-2.5 bg-[#08090D]/90 hover:bg-[#171B27] border border-[#1F2433] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Espace Activation &amp; Revendeurs
              </button>
            </div>
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* COMMERCIAL PRICING & 15-DAY TRIAL COMPARISON                        */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6 space-y-10">
        <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
          <div className="space-y-3">
            <div className="text-xs font-mono uppercase tracking-wider text-[#F5A623]">
              TARIFS OFFICIELS &amp; ESSAI GRATUIT 15 JOURS
            </div>
            <h2 className="text-3xl lg:text-4xl font-bold text-white tracking-tight">
              Testez gratuitement pendant 15 jours, activez en 1 clic ensuite
            </h2>
            <p className="text-sm sm:text-base text-slate-400 max-w-2xl leading-relaxed">
              Aucune carte bancaire n’est demandée pendant vos 15 jours d’essai. Lorsque votre
              période d’essai arrive à expiration, connectez-vous sur ce site avec votre MAC et
              votre Device Key pour débloquer votre appareil.
            </p>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('contact')}
            className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#12151E] hover:bg-[#1A2030] border border-[#1F2433] text-xs font-semibold text-[#38BDF8] rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Layers className="w-4 h-4" />
            Tarifs de gros &amp; Packs Crédits Revendeurs
          </button>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-stretch">
          {PRICING_PLANS.map((plan) => (
            <div
              key={plan.name}
              className={`rounded-2xl p-8 flex flex-col justify-between space-y-8 border ${
                plan.highlight
                  ? 'bg-gradient-to-b from-[#161B29] to-[#12151E] border-[#F5A623]'
                  : 'bg-[#12151E] border-[#1F2433]'
              }`}
            >
              <div className="space-y-5">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono uppercase tracking-wider text-[#38BDF8]">
                    {plan.index}
                  </span>
                  {plan.highlight ? (
                    <Crown className="w-5 h-5 text-[#F5A623]" />
                  ) : (
                    <Sparkles className="w-4 h-4 text-slate-500" />
                  )}
                </div>

                <div>
                  <h3 className="text-xl font-bold text-white">{plan.name}</h3>
                  <div className="mt-3 flex items-baseline gap-3">
                    <span className="text-3xl sm:text-4xl font-bold text-white font-mono tabular-nums">
                      {plan.priceMad}
                    </span>
                    <span className="text-sm font-mono text-[#F5A623] tabular-nums">
                      ({plan.priceEur})
                    </span>
                  </div>
                  <div className="text-xs text-slate-400 mt-1.5">{plan.period}</div>
                </div>

                <ul className="space-y-3 pt-4 border-t border-[#1F2433] text-xs sm:text-sm text-slate-300">
                  {plan.features.map((feat) => (
                    <li key={feat} className="flex items-start gap-2.5">
                      <Check className="w-4 h-4 text-[#F5A623] shrink-0 mt-0.5" />
                      <span>{feat}</span>
                    </li>
                  ))}
                </ul>
              </div>

              {plan.action === 'download' ? (
                <a
                  href="#download-section"
                  className="w-full py-3.5 px-5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-white text-sm font-semibold rounded-xl transition-colors text-center"
                >
                  {plan.ctaLabel}
                </a>
              ) : (
                <button
                  type="button"
                  onClick={() => onNavigate('activation')}
                  className={`w-full py-3.5 px-5 text-sm font-bold rounded-xl transition-colors cursor-pointer ${
                    plan.highlight
                      ? 'bg-[#F5A623] hover:bg-[#D98E16] text-[#08090D]'
                      : 'bg-[#2563EB] hover:bg-[#1D4ED8] text-white'
                  }`}
                >
                  {plan.ctaLabel}
                </button>
              )}
            </div>
          ))}
        </div>
      </section>

      {/* =================================================================== */}
      {/* DOWNLOAD APK & DOWNLOADER CODE SECTION                              */}
      {/* =================================================================== */}
      <section id="download-section" className="max-w-7xl mx-auto px-6 scroll-mt-24">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-stretch">
          <div className="lg:col-span-7 rounded-2xl bg-[#12151E] border border-[#1F2433] p-8 sm:p-10 flex flex-col justify-between space-y-8">
            <div className="space-y-4">
              <div className="text-xs font-mono uppercase tracking-wider text-[#38BDF8]">
                TÉLÉCHARGEMENT OFFICIEL · VERSION 2.4.0 (ANDROID TV &amp; MOBILE)
              </div>
              <h2 className="text-3xl font-bold text-white tracking-tight">
                Installez Diamond+ et démarrez vos 15 jours d’essai gratuit
              </h2>
              <p className="text-sm text-slate-300 leading-relaxed">
                Téléchargez directement l’APK universel Android TV / Mobile ou saisissez le code
                Downloader sur votre Mi Box, Google TV ou Amazon Fire Stick.
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="rounded-xl bg-[#08090D] border border-[#1F2433] p-5 space-y-3">
                <div className="text-xs text-slate-400">Code Downloader (Android TV / Fire TV)</div>
                <div className="flex items-center justify-between gap-3">
                  <span className="text-3xl font-bold font-mono tracking-wider text-[#F5A623] tabular-nums">
                    {DOWNLOADER_CODE}
                  </span>
                  <button
                    type="button"
                    onClick={handleCopyDownloaderCode}
                    className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#12151E] hover:bg-[#1A1F2E] border border-[#1F2433] text-xs font-medium text-slate-200 rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
                  >
                    {copiedCode ? (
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
                </div>
              </div>

              <div className="rounded-xl bg-[#08090D] border border-[#1F2433] p-5 flex flex-col justify-between space-y-3">
                <div className="text-xs text-slate-400">Installation directe Android / Clé USB</div>
                <a
                  href={DIRECT_APK_URL}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap"
                >
                  <Download className="w-4 h-4" />
                  Télécharger l’APK (.apk)
                </a>
                <a
                  href={GITHUB_ACTIONS_URL}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center justify-center gap-1.5 text-[11px] text-[#38BDF8] hover:text-white transition-colors"
                >
                  Vérifier la compilation GitHub Actions
                  <ExternalLink className="w-3 h-3" />
                </a>
              </div>
            </div>

            <div className="pt-4 border-t border-[#1F2433] grid grid-cols-1 sm:grid-cols-3 gap-5">
              <div className="space-y-1.5">
                <div className="text-xs font-mono text-[#F5A623]">01. Essai 15 Jours</div>
                <p className="text-xs text-slate-400 leading-relaxed">
                  Installez l’APK via le code {DOWNLOADER_CODE} : vos 15 jours d’essai gratuit
                  s’activent immédiatement.
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-xs font-mono text-[#F5A623]">02. Onglet Playlists</div>
                <p className="text-xs text-slate-400 leading-relaxed">
                  Ouvrez l’onglet Playlists sur la TV pour relever votre Adresse MAC et votre Device
                  Key à 6 chiffres.
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-xs font-mono text-[#F5A623]">03. Activation Web</div>
                <p className="text-xs text-slate-400 leading-relaxed">
                  Ajoutez vos listes M3U/Xtream et activez votre licence 1 An ou À vie à tout
                  moment depuis ce site.
                </p>
              </div>
            </div>
          </div>

          <div className="lg:col-span-5 rounded-2xl overflow-hidden border border-[#1F2433] bg-[#12151E] flex flex-col">
            <div className="relative flex-1 min-h-[260px]">
              {!hardwareImgFailed ? (
                <img
                  src={HARDWARE_IMAGE}
                  alt="Boîtier streaming Android TV 4K et télécommande D-Pad"
                  referrerPolicy="no-referrer"
                  onError={() => setHardwareImgFailed(true)}
                  className="w-full h-full object-cover"
                />
              ) : (
                <div className="w-full h-full bg-[#0B0D14] flex items-center justify-center">
                  <Smartphone className="w-12 h-12 text-[#38BDF8]" />
                </div>
              )}
              <div className="absolute inset-0 bg-gradient-to-t from-[#12151E] via-transparent to-transparent" />
            </div>
            <div className="p-6 space-y-2 border-t border-[#1F2433]">
              <div className="text-sm font-semibold text-white">
                Télécommande D-Pad 100 % prise en charge
              </div>
              <p className="text-xs text-slate-400 leading-relaxed">
                Contour de sélection Or #F5A623 ultra-visible sur chaque carte Film/Série, tiroir
                Quick-Zap des catégories en plein écran avec la touche OK et navigation fluide
                Haut/Bas/Gauche/Droite.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* FAQ ACCORDION & WHATSAPP SUPPORT                                    */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-10">
          <div className="lg:col-span-4 space-y-5">
            <h2 className="text-3xl font-bold text-white tracking-tight">Questions fréquentes</h2>
            <p className="text-sm text-slate-400 leading-relaxed">
              Tout savoir sur l’essai gratuit de 15 jours, la navigation télécommande Android TV,
              l’activation MAC et le programme revendeur.
            </p>

            <div className="rounded-xl bg-[#12151E] border border-[#1F2433] p-6 space-y-4">
              <div className="text-sm font-semibold text-white">Support Client &amp; Revendeurs</div>
              <p className="text-xs text-slate-400 leading-relaxed">
                Notre équipe vous accompagne pour l’activation de votre téléviseur ou l’ouverture
                d’un compte revendeur avec pack de crédits.
              </p>
              <div className="space-y-2.5">
                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="inline-flex items-center justify-center gap-2 w-full px-4 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  Nous contacter / Devenir Revendeur
                  <ArrowRight className="w-4 h-4" />
                </button>
                <a
                  href="https://wa.me/33600000000?text=Bonjour%2C%20je%20souhaite%20activer%20mon%20appareil%20ou%20obtenir%20un%20pack%20revendeur%20Diamond%2B."
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center justify-center gap-2 w-full px-4 py-2.5 bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap"
                >
                  <MessageCircle className="w-4 h-4" />
                  Assistance WhatsApp Directe
                  <ExternalLink className="w-3.5 h-3.5 opacity-80" />
                </a>
              </div>
            </div>
          </div>

          <div className="lg:col-span-8 divide-y divide-[#1F2433] border border-[#1F2433] rounded-2xl bg-[#12151E] overflow-hidden">
            {FAQ_ITEMS.map((item, idx) => {
              const isOpen = openFaqIndex === idx;
              return (
                <div key={item.question}>
                  <button
                    type="button"
                    onClick={() => setOpenFaqIndex(isOpen ? null : idx)}
                    aria-expanded={isOpen}
                    className="w-full px-6 py-5 flex items-center justify-between gap-4 text-left hover:bg-[#171B27] transition-colors cursor-pointer"
                  >
                    <span className="text-sm sm:text-base font-medium text-white">
                      {item.question}
                    </span>
                    <ChevronDown
                      className={`w-4 h-4 text-slate-400 shrink-0 transition-transform duration-200 ${
                        isOpen ? 'rotate-180 text-[#F5A623]' : ''
                      }`}
                    />
                  </button>
                  {isOpen && (
                    <div className="px-6 pb-5 text-sm text-slate-300 leading-relaxed">
                      {item.answer}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      </section>
    </div>
  );
};

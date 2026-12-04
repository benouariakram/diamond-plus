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
  DEFAULT_PORTAL_SETTINGS,
  DEMO_DEVICE_KEY,
  DEMO_MAC,
  formatMacInput,
  isValidDeviceKey,
  isValidMac,
  type AppSection,
  type PortalSettings,
} from '../types/diamond';

interface LandingPageProps {
  portalSettings?: PortalSettings;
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
const GITHUB_ACTIONS_URL =
  'https://github.com/benouariakram/diamond-plus/actions/workflows/build-apk.yml';

const CORE_CAPABILITIES = [
  {
    index: '01.',
    title: 'Identité Permanente MAC & Device Key + Playlists Conservées',
    description:
      'Votre Adresse MAC et votre Device Key sont liées de façon permanente à l’empreinte matérielle de votre appareil. Même si votre client désinstalle et réinstalle l’application, il retrouve exactement la même MAC, la même Device Key et toutes ses playlists.',
    span: 'lg:col-span-2',
  },
  {
    index: '02.',
    title: 'Synchronisation Bidirectionnelle App TV ↔ Site Web',
    description:
      'Ajoutez une playlist M3U ou Xtream Codes directement depuis l’application Android TV ou depuis ce site web : elle est synchronisée instantanément dans les deux sens sur votre compte MAC + Device Key.',
    span: 'lg:col-span-1',
  },
  {
    index: '03.',
    title: 'Navigation TV D-Pad Or & Quick-Zap Live TV (Touche OK)',
    description:
      'Repérage visuel instantané sur Mi Box et Android TV grâce au contour lumineux Or #F5A623 sur chaque film, série et menu. En plein écran Live TV, appuyez sur OK pour ouvrir le tiroir Quick-Zap et changer de catégorie ou de chaîne.',
    span: 'lg:col-span-1',
  },
  {
    index: '04.',
    title: 'Architecture Room SQLite Anti-Crash (50 000+ Séries & Films)',
    description:
      'Indexation en flux continu par lots et pagination matérielle. Même les catalogues Xtream Codes et M3U les plus volumineux s’ouvrent instantanément sans saturation mémoire ni fermeture sur boîtiers TV.',
    span: 'lg:col-span-1',
  },
  {
    index: '05.',
    title: 'Moteur 4K / 60fps AndroidX Media3 & Accueil Épuré',
    description:
      'Écran d’accueil TV épuré avec l’emblème diamant seul, bascule automatique décodage matériel/logiciel, pistes audio et sous-titres en direct, Replay TV et guide EPG XMLTV en temps réel.',
    span: 'lg:col-span-1',
  },
];

export const LandingPage: React.FC<LandingPageProps> = ({
  portalSettings = DEFAULT_PORTAL_SETTINGS,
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

  const compatibleDevices = [
    { name: 'Android TV & Mi Box', detail: 'Focus D-Pad Or haute visibilité · Quick-Zap OK' },
    { name: 'Google TV 4K', detail: 'Chromecast, Sony Bravia, TCL & Philips' },
    {
      name: 'Amazon Fire TV Stick',
      detail: `Fire OS · Installation directe code ${portalSettings.downloaderCode}`,
    },
    { name: 'Nvidia Shield TV Pro', detail: 'Décodage matériel Media3 4K HDR 60fps' },
    {
      name: 'Mobile & Tablette Android',
      detail: 'Interface tactile adaptative & mode hors-ligne',
    },
  ];

  const pricingPlans = [
    {
      index: '01 · DÉCOUVERTE',
      name: `Essai Gratuit ${portalSettings.trialDays} Jours`,
      priceMad: '0 MAD',
      priceEur: '0,00 €',
      period: `${portalSettings.trialDays} jours complets · Automatique au 1er lancement`,
      highlight: false,
      ctaLabel: `Télécharger & Essayer ${portalSettings.trialDays} Jours`,
      action: 'download' as const,
      features: [
        'Activé automatiquement sur tout nouvel appareil Android TV / Box',
        'MAC Address, Device Key & playlists conservées même après réinstallation',
        'Synchronisation bidirectionnelle Application TV ↔ Portail Web',
        `Verrouillage automatique après ${portalSettings.trialDays} jours avec QR code d’activation`,
      ],
    },
    {
      index: '02 · LICENCE ANNUELLE',
      name: 'Licence Standard 1 An',
      priceMad: portalSettings.priceYearlyMad,
      priceEur: portalSettings.priceYearlyEur,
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
      priceMad: portalSettings.priceLifetimeMad,
      priceEur: portalSettings.priceLifetimeEur,
      period: 'Paiement unique · 2 Crédits Revendeur',
      highlight: true,
      ctaLabel: 'Activer ma MAC À Vie',
      action: 'activate' as const,
      features: [
        'Activation permanente sans aucune date d’expiration',
        'Conservation garantie de votre MAC, Device Key et playlists',
        'Toutes les fonctionnalités 4K HDR, Quick-Zap & Téléchargements',
        'Idéal pour les clients finaux et installations clés en main',
      ],
    },
  ];

  const faqItems = [
    {
      question:
        'Si je désinstalle et réinstalle l’application, est-ce que je garde ma MAC, ma Device Key et mes playlists ?',
      answer:
        'Oui, à 100 %. L’Adresse MAC et la Device Key sont générées de manière permanente à partir de l’identifiant matériel unique de votre téléviseur ou boîtier Android. Même après une désinstallation et une réinstallation, vous retrouvez exactement la même Adresse MAC, la même Device Key et toutes vos playlists sauvegardées dans le Cloud.',
    },
    {
      question:
        'Les playlists ajoutées depuis l’application TV sont-elles synchronisées sur le site web ?',
      answer:
        'Oui. La synchronisation est bidirectionnelle : toute playlist ajoutée depuis l’application Android TV est automatiquement synchronisée sur votre espace Web (MAC + Device Key), et toute playlist ajoutée sur le site Web apparaît instantanément dans l’application.',
    },
    {
      question: `Comment fonctionne la période d’essai gratuite de ${portalSettings.trialDays} jours ?`,
      answer: `Dès l’installation de Diamond+ (version v${portalSettings.appVersion}), votre appareil bénéficie automatiquement de ${portalSettings.trialDays} jours d’essai gratuit. À l’expiration, connectez-vous sur ce site avec votre Adresse MAC et votre Device Key pour activer une licence 1 An (${portalSettings.priceYearlyMad} / ${portalSettings.priceYearlyEur}) ou À vie (${portalSettings.priceLifetimeMad} / ${portalSettings.priceLifetimeEur}).`,
    },
    {
      question: 'Comment installer Diamond+ sur Mi Box, Android TV ou Fire Stick ?',
      answer: `Ouvrez l’application gratuite Downloader sur votre téléviseur ou boîtier et entrez le code ${portalSettings.downloaderCode} pour télécharger directement la version v${portalSettings.appVersion} de l’APK Diamond+.`,
    },
    {
      question: 'Comment fonctionne la connexion Revendeur par Adresse MAC et Device Key ?',
      answer:
        'Dans l’onglet « Revendeur », chaque revendeur peut se connecter directement avec son Adresse MAC revendeur et sa Device Key à 6 chiffres pour activer les appareils de ses clients ou vendre/transférer des crédits.',
    },
  ];

  const handleCopyDownloaderCode = async () => {
    try {
      await navigator.clipboard.writeText(portalSettings.downloaderCode);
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

  const whatsappDigits = portalSettings.supportWhatsapp.replace(/[^0-9]/g, '') || '212600000000';

  return (
    <div className="space-y-24 pb-24 bg-white text-[#0F172A]">
      {/* =================================================================== */}
      {/* HERO SECTION (Clean White Background + High-Legibility Typography)  */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6 pt-10 lg:pt-14">
        {portalSettings.announcementText && (
          <div className="mb-8 rounded-2xl bg-[#F8FAFC] border border-slate-200 px-5 py-3.5 flex flex-wrap items-center justify-between gap-3">
            <div className="text-sm sm:text-base font-semibold text-[#0F172A]">
              <span className="text-[#1D4ED8] font-bold mr-2">Information :</span>
              {portalSettings.announcementText}
            </div>
            <span className="text-xs font-mono font-bold text-[#D97706] tabular-nums">
              APK v{portalSettings.appVersion} · Code Downloader {portalSettings.downloaderCode}
            </span>
          </div>
        )}

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-12 items-stretch">
          <div className="lg:col-span-6 flex flex-col justify-center space-y-6">
            <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-[0.15em] text-[#1D4ED8]">
              ANDROID TV · MI BOX · GOOGLE TV · FIRE STICK · ESSAI GRATUIT{' '}
              {portalSettings.trialDays} JOURS
            </div>

            <h1 className="text-[clamp(2.4rem,4.3vw,3.75rem)] font-extrabold tracking-tight leading-[1.08] text-[#0F172A]">
              L’expérience IPTV &amp; Media Player 4K ultime sur grand écran
            </h1>

            <p className="text-lg text-slate-600 leading-relaxed max-w-xl">
              Conçu pour une réactivité immédiate à la télécommande. Profitez de{' '}
              <span className="text-[#0F172A] font-bold">
                {portalSettings.trialDays} jours d’essai gratuit
              </span>{' '}
              dès l’installation, conservez la même Adresse MAC et Device Key même après
              réinstallation et synchronisez vos playlists entre l’application et le site web.
            </p>

            <div className="flex flex-wrap items-center gap-3.5 pt-1">
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center justify-center gap-2.5 px-6 py-4 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-base font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer shadow-xs"
              >
                Connexion MAC &amp; Playlists
                <ArrowRight className="w-4 h-4" />
              </button>

              <button
                type="button"
                onClick={() => onNavigate('activation')}
                className="inline-flex items-center justify-center gap-2 px-6 py-4 bg-[#D97706] hover:bg-[#B45309] text-white text-base font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer shadow-xs"
              >
                <Zap className="w-4 h-4" />
                Activer Licence / Revendeur
              </button>

              <a
                href="#download-section"
                className="inline-flex items-center justify-center gap-2 px-5 py-4 bg-[#F8FAFC] hover:bg-slate-100 text-[#0F172A] border border-slate-300 text-base font-bold rounded-xl transition-colors whitespace-nowrap shrink-0"
              >
                <Download className="w-4 h-4 text-[#1D4ED8]" />
                APK v{portalSettings.appVersion}
              </a>
            </div>

            <div className="pt-6 border-t border-slate-200 grid grid-cols-3 gap-6">
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold text-[#D97706] font-mono tabular-nums">
                  {portalSettings.trialDays} Jours
                </div>
                <div className="text-sm text-slate-600 mt-1 font-medium">
                  Essai gratuit automatique
                </div>
              </div>
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                  4K 60fps
                </div>
                <div className="text-sm text-slate-600 mt-1 font-medium">
                  MAC &amp; Playlists permanentes
                </div>
              </div>
              <div>
                <div className="text-2xl sm:text-3xl font-extrabold text-[#1D4ED8] font-mono tabular-nums">
                  {portalSettings.downloaderCode}
                </div>
                <div className="text-sm text-slate-600 mt-1 font-medium">Code Downloader TV</div>
              </div>
            </div>
          </div>

          <div className="lg:col-span-6 flex">
            <div className="relative w-full rounded-2xl overflow-hidden border border-slate-200 bg-slate-900 min-h-[380px] lg:h-full shadow-sm">
              {!heroImgFailed ? (
                <img
                  src={HERO_IMAGE}
                  alt="Salon moderne équipé d'un téléviseur OLED 4K exécutant le lecteur Diamond+"
                  referrerPolicy="no-referrer"
                  onError={() => setHeroImgFailed(true)}
                  className="w-full h-full object-cover"
                />
              ) : (
                <div className="w-full h-full bg-slate-900 flex items-center justify-center p-8">
                  <Tv className="w-16 h-16 text-[#F59E0B]" />
                </div>
              )}

              <div className="absolute inset-0 bg-gradient-to-t from-slate-950/90 via-slate-950/35 to-transparent" />

              <div className="absolute bottom-0 inset-x-0 p-6 flex flex-col sm:flex-row sm:items-end justify-between gap-4">
                <div className="space-y-1.5">
                  <div className="text-xs text-[#FBBF24] font-mono font-bold uppercase tracking-wider">
                    Interface TV 10-Foot · Logo Diamant Épuré
                  </div>
                  <p className="text-sm sm:text-base text-white/95 max-w-md font-medium">
                    Navigation télécommande ultra-visible sur Films, Séries et Live TV avec zapping
                    rapide des catégories par touche OK en plein écran.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => onNavigate('tv-preview')}
                  className="inline-flex items-center gap-2 px-4 py-3 bg-white hover:bg-slate-100 text-[#0F172A] text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer shadow-sm"
                >
                  <Play className="w-4 h-4 text-[#D97706]" />
                  Simulateur Android TV
                </button>
              </div>
            </div>
          </div>
        </div>

        {/* ================================================================= */}
        {/* INTERACTIVE QUICK MAC + DEVICE KEY ACCESS TERMINAL                */}
        {/* ================================================================= */}
        <div className="mt-12 rounded-2xl bg-[#F8FAFC] border border-slate-200 p-6 sm:p-8 shadow-xs">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-end">
            <div className="lg:col-span-4 space-y-2">
              <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#1D4ED8] flex items-center gap-2">
                <KeyRound className="w-4 h-4" />
                Connexion Rapide Client (Sans e-mail)
              </div>
              <h2 className="text-xl font-extrabold text-[#0F172A]">
                Accédez à vos Playlists synchronisées
              </h2>
              <p className="text-sm text-slate-600 leading-relaxed">
                Retrouvez les playlists ajoutées depuis votre application TV ou ajoutez-en de
                nouvelles en saisissant votre Adresse MAC et votre Device Key.
              </p>
            </div>

            <div className="lg:col-span-3 space-y-2">
              <div className="flex items-center justify-between">
                <label htmlFor="quick-mac" className="text-sm font-bold text-[#0F172A]">
                  Adresse MAC de l’appareil
                </label>
                <button
                  type="button"
                  onClick={() => {
                    setQuickMac(DEMO_MAC);
                    setQuickKey(DEMO_DEVICE_KEY);
                    setQuickError('');
                  }}
                  className="text-xs font-bold text-[#1D4ED8] hover:underline cursor-pointer"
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
                className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base font-mono font-bold text-[#0F172A] tracking-wider tabular-nums"
              />
            </div>

            <div className="lg:col-span-2 space-y-2">
              <label htmlFor="quick-key" className="text-sm font-bold text-[#0F172A]">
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
                className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base font-mono font-bold text-[#0F172A] tracking-[0.22em] tabular-nums"
              />
            </div>

            <div className="lg:col-span-3 flex flex-col sm:flex-row lg:flex-col xl:flex-row gap-2.5">
              <button
                type="button"
                disabled={quickBusy}
                onClick={() => void handleQuickSubmit('portal')}
                className="flex-1 py-3 px-4 bg-[#1D4ED8] hover:bg-[#1E40AF] disabled:opacity-50 text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                {quickBusy ? 'Ouverture...' : 'Mes Playlists'}
              </button>
              <button
                type="button"
                disabled={quickBusy}
                onClick={() => void handleQuickSubmit('activation')}
                className="flex-1 py-3 px-4 bg-white hover:bg-slate-100 border-2 border-[#D97706] text-[#B45309] text-sm font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                Activer Licence
              </button>
            </div>
          </div>

          {quickError && (
            <div className="mt-4 text-sm font-semibold text-red-700 bg-red-50 border border-red-200 rounded-xl px-4 py-3">
              {quickError}
            </div>
          )}
        </div>

        {/* Mandatory Legal Disclaimer Banner */}
        <div className="mt-6 rounded-xl bg-[#F8FAFC] border border-slate-200 px-6 py-4 flex flex-col sm:flex-row sm:items-center gap-4">
          <ShieldAlert className="w-5 h-5 text-[#1D4ED8] shrink-0" />
          <p className="text-sm text-slate-600 leading-relaxed">
            <span className="font-bold text-[#0F172A]">Avertissement légal :</span> Diamond+ est
            strictement un lecteur multimédia (Media Player). Diamond+ ne fournit, ne vend, ne
            recommande ni n’héberge aucune chaîne TV, playlist M3U, film, série ou contenu
            multimédia. Les utilisateurs doivent fournir leurs propres contenus.
          </p>
        </div>
      </section>

      {/* =================================================================== */}
      {/* COMPATIBILITY STRIP                                                 */}
      {/* =================================================================== */}
      <section className="border-y border-slate-200 bg-[#F8FAFC]">
        <div className="max-w-7xl mx-auto px-6 py-14">
          <div className="flex flex-col md:flex-row md:items-end justify-between gap-4 mb-8">
            <div>
              <h2 className="text-2xl sm:text-3xl font-extrabold text-[#0F172A] tracking-tight">
                Compatibilité native sur tous les appareils Android &amp; TV
              </h2>
              <p className="text-base text-slate-600 mt-1">
                Un seul APK universel optimisé pour les télécommandes D-Pad (Mi Box, Sony, TCL,
                Fire TV) et les écrans tactiles.
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="text-base font-bold text-[#1D4ED8] hover:text-[#1E40AF] transition-colors inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              Accéder à l’interface Revendeur (Login MAC + Key)
              <ArrowRight className="w-4 h-4" />
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 divide-y sm:divide-y-0 sm:divide-x divide-slate-200 border border-slate-200 rounded-2xl bg-white shadow-xs">
            {compatibleDevices.map((device) => (
              <div key={device.name} className="p-6 flex flex-col justify-between gap-2">
                <div className="text-base font-bold text-[#0F172A]">{device.name}</div>
                <div className="text-sm text-slate-600 leading-relaxed">{device.detail}</div>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* CORE CAPABILITIES                                                   */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6 space-y-10">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-end">
          <div className="lg:col-span-7 space-y-3">
            <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#1D4ED8]">
              INGÉNIERIE ANDROID TV &amp; SYNCHRONISATION CLOUD
            </div>
            <h2 className="text-3xl lg:text-4xl font-extrabold text-[#0F172A] tracking-tight">
              MAC et Device Key permanentes, playlists synchronisées et stabilité totale
            </h2>
            <p className="text-slate-600 text-base sm:text-lg leading-relaxed max-w-2xl">
              Chaque détail est conçu pour une expérience commerciale irréprochable : identifiants
              matériels fixes après réinstallation, synchronisation bidirectionnelle des playlists
              et navigation D-Pad ultra-fluide.
            </p>
          </div>
          <div className="lg:col-span-5 flex lg:justify-end">
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="inline-flex items-center gap-2 text-base font-bold text-[#D97706] hover:text-[#B45309] transition-colors whitespace-nowrap shrink-0 cursor-pointer"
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
              className={`${cap.span} rounded-2xl bg-[#F8FAFC] border border-slate-200 p-7 flex flex-col justify-between space-y-4`}
            >
              <div className="space-y-3">
                <div className="text-sm font-mono font-bold text-[#D97706] tabular-nums">
                  {cap.index}
                </div>
                <h3 className="text-xl font-extrabold text-[#0F172A] tracking-tight">
                  {cap.title}
                </h3>
                <p className="text-base text-slate-600 leading-relaxed">{cap.description}</p>
              </div>
            </div>
          ))}
        </div>

        {/* Visual rest showcase banner */}
        <div className="relative rounded-2xl overflow-hidden border border-slate-200 bg-slate-900 h-72 sm:h-80 shadow-sm">
          {!cinemaImgFailed ? (
            <img
              src={CINEMA_IMAGE}
              alt="Salle de cinéma privée moderne équipée du lecteur multimédia 4K Diamond+"
              referrerPolicy="no-referrer"
              onError={() => setCinemaImgFailed(true)}
              className="w-full h-full object-cover"
            />
          ) : (
            <div className="w-full h-full bg-slate-900" />
          )}
          <div className="absolute inset-0 bg-gradient-to-r from-slate-950/95 via-slate-950/80 to-transparent" />
          <div className="absolute inset-0 p-8 sm:p-10 flex flex-col justify-center max-w-xl space-y-4">
            <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#FBBF24]">
              SYNCHRONISATION BIDIRECTIONNELLE APPLICATION ↔ SITE WEB
            </div>
            <h3 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
              Ajoutez vos playlists sur la TV ou sur le Web : tout est synchronisé
            </h3>
            <p className="text-base text-slate-200 leading-relaxed">
              Que le client ajoute sa playlist dans l’application Android TV ou depuis ce portail
              web, il la retrouve automatiquement synchronisée sur son compte MAC + Device Key.
            </p>
            <div className="flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center gap-2 px-5 py-3 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Ouvrir Manage Playlist
                <ArrowRight className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => onNavigate('activation')}
                className="inline-flex items-center gap-2 px-5 py-3 bg-white hover:bg-slate-100 text-[#0F172A] text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Espace Activation &amp; Revendeurs
              </button>
            </div>
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* COMMERCIAL PRICING & TRIAL COMPARISON                               */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6 space-y-10">
        <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
          <div className="space-y-3">
            <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#D97706]">
              TARIFS OFFICIELS &amp; ESSAI GRATUIT {portalSettings.trialDays} JOURS
            </div>
            <h2 className="text-3xl lg:text-4xl font-extrabold text-[#0F172A] tracking-tight">
              Testez gratuitement pendant {portalSettings.trialDays} jours, activez en 1 clic
            </h2>
            <p className="text-base sm:text-lg text-slate-600 max-w-2xl leading-relaxed">
              Aucune carte bancaire n’est demandée pendant vos {portalSettings.trialDays} jours
              d’essai. Lorsque votre période d’essai arrive à expiration, connectez-vous sur ce site
              avec votre MAC et votre Device Key pour débloquer votre appareil.
            </p>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('activation')}
            className="inline-flex items-center gap-2 px-5 py-3 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-300 text-sm font-bold text-[#1D4ED8] rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Layers className="w-4 h-4" />
            Connexion Revendeur (MAC + Device Key)
          </button>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-stretch">
          {pricingPlans.map((plan) => (
            <div
              key={plan.name}
              className={`rounded-2xl p-8 flex flex-col justify-between space-y-8 border ${
                plan.highlight
                  ? 'bg-[#F8FAFC] border-2 border-[#D97706] shadow-sm'
                  : 'bg-white border-slate-200 shadow-xs'
              }`}
            >
              <div className="space-y-5">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold uppercase tracking-wider text-[#1D4ED8]">
                    {plan.index}
                  </span>
                  {plan.highlight ? (
                    <Crown className="w-5 h-5 text-[#D97706]" />
                  ) : (
                    <Sparkles className="w-4 h-4 text-slate-400" />
                  )}
                </div>

                <div>
                  <h3 className="text-2xl font-extrabold text-[#0F172A]">{plan.name}</h3>
                  <div className="mt-3 flex items-baseline gap-3">
                    <span className="text-3xl sm:text-4xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                      {plan.priceMad}
                    </span>
                    <span className="text-base font-mono font-bold text-[#D97706] tabular-nums">
                      ({plan.priceEur})
                    </span>
                  </div>
                  <div className="text-sm text-slate-600 mt-1.5 font-medium">{plan.period}</div>
                </div>

                <ul className="space-y-3.5 pt-5 border-t border-slate-200 text-sm sm:text-base text-slate-700">
                  {plan.features.map((feat) => (
                    <li key={feat} className="flex items-start gap-2.5">
                      <Check className="w-5 h-5 text-[#D97706] shrink-0 mt-0.5" />
                      <span>{feat}</span>
                    </li>
                  ))}
                </ul>
              </div>

              {plan.action === 'download' ? (
                <a
                  href="#download-section"
                  className="w-full py-4 px-5 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-300 text-[#0F172A] text-base font-bold rounded-xl transition-colors text-center"
                >
                  {plan.ctaLabel}
                </a>
              ) : (
                <button
                  type="button"
                  onClick={() => onNavigate('activation')}
                  className={`w-full py-4 px-5 text-base font-bold rounded-xl transition-colors cursor-pointer ${
                    plan.highlight
                      ? 'bg-[#D97706] hover:bg-[#B45309] text-white'
                      : 'bg-[#1D4ED8] hover:bg-[#1E40AF] text-white'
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
          <div className="lg:col-span-7 rounded-2xl bg-[#F8FAFC] border border-slate-200 p-8 sm:p-10 flex flex-col justify-between space-y-8">
            <div className="space-y-4">
              <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#1D4ED8]">
                TÉLÉCHARGEMENT OFFICIEL · VERSION {portalSettings.appVersion} (ANDROID TV &amp;
                MOBILE)
              </div>
              <h2 className="text-3xl font-extrabold text-[#0F172A] tracking-tight">
                Installez Diamond+ et démarrez vos {portalSettings.trialDays} jours d’essai gratuit
              </h2>
              <p className="text-base text-slate-600 leading-relaxed">
                Téléchargez directement l’APK universel Android TV / Mobile ou saisissez le code
                Downloader sur votre Mi Box, Google TV ou Amazon Fire Stick.
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="rounded-xl bg-white border border-slate-200 p-5 space-y-3 shadow-2xs">
                <div className="text-sm font-bold text-slate-600">
                  Code Downloader (Android TV / Fire TV)
                </div>
                <div className="flex items-center justify-between gap-3">
                  <span className="text-3xl font-extrabold font-mono tracking-wider text-[#D97706] tabular-nums">
                    {portalSettings.downloaderCode}
                  </span>
                  <button
                    type="button"
                    onClick={handleCopyDownloaderCode}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-300 text-xs font-bold text-[#0F172A] rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
                  >
                    {copiedCode ? (
                      <>
                        <Check className="w-4 h-4 text-emerald-600" />
                        Copié
                      </>
                    ) : (
                      <>
                        <Copy className="w-4 h-4 text-[#1D4ED8]" />
                        Copier
                      </>
                    )}
                  </button>
                </div>
              </div>

              <div className="rounded-xl bg-white border border-slate-200 p-5 flex flex-col justify-between space-y-3 shadow-2xs">
                <div className="text-sm font-bold text-slate-600">
                  Installation directe Android / Clé USB
                </div>
                <a
                  href={portalSettings.apkDownloadUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="w-full inline-flex items-center justify-center gap-2 px-4 py-3 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-lg transition-colors whitespace-nowrap"
                >
                  <Download className="w-4 h-4" />
                  Télécharger l’APK v{portalSettings.appVersion}
                </a>
                <a
                  href={GITHUB_ACTIONS_URL}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center justify-center gap-1.5 text-xs font-bold text-[#1D4ED8] hover:underline transition-colors"
                >
                  Vérifier la compilation GitHub Actions
                  <ExternalLink className="w-3.5 h-3.5" />
                </a>
              </div>
            </div>

            <div className="pt-4 border-t border-slate-200 grid grid-cols-1 sm:grid-cols-3 gap-5">
              <div className="space-y-1.5">
                <div className="text-sm font-mono font-bold text-[#D97706]">
                  01. Essai {portalSettings.trialDays} Jours
                </div>
                <p className="text-sm text-slate-600 leading-relaxed">
                  Installez l’APK via le code {portalSettings.downloaderCode} : vos{' '}
                  {portalSettings.trialDays} jours d’essai gratuit s’activent immédiatement.
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-sm font-mono font-bold text-[#D97706]">
                  02. MAC Permanente
                </div>
                <p className="text-sm text-slate-600 leading-relaxed">
                  Votre Adresse MAC et votre Device Key ne changent jamais, même si vous
                  réinstallez l’application.
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-sm font-mono font-bold text-[#D97706]">
                  03. Playlists Synchronisées
                </div>
                <p className="text-sm text-slate-600 leading-relaxed">
                  Ajoutez vos listes depuis l’application TV ou depuis ce site web : tout est
                  synchronisé automatiquement.
                </p>
              </div>
            </div>
          </div>

          <div className="lg:col-span-5 rounded-2xl overflow-hidden border border-slate-200 bg-[#F8FAFC] flex flex-col">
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
                <div className="w-full h-full bg-slate-100 flex items-center justify-center">
                  <Smartphone className="w-12 h-12 text-[#1D4ED8]" />
                </div>
              )}
            </div>
            <div className="p-6 space-y-2 border-t border-slate-200 bg-white">
              <div className="text-base font-extrabold text-[#0F172A]">
                Télécommande D-Pad 100 % prise en charge
              </div>
              <p className="text-sm text-slate-600 leading-relaxed">
                Contour de sélection Or #F5A623 ultra-visible sur chaque carte Film/Série, tiroir
                Quick-Zap des catégories en plein écran avec la touche OK et logo diamant épuré sur
                la page d’accueil.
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
            <h2 className="text-3xl font-extrabold text-[#0F172A] tracking-tight">
              Questions fréquentes
            </h2>
            <p className="text-base text-slate-600 leading-relaxed">
              Tout savoir sur la conservation permanente de la MAC et des playlists, la
              synchronisation TV ↔ Web et l’espace revendeur.
            </p>

            <div className="rounded-2xl bg-[#F8FAFC] border border-slate-200 p-6 space-y-4">
              <div className="text-base font-extrabold text-[#0F172A]">
                Support Client &amp; Revendeurs
              </div>
              <p className="text-sm text-slate-600 leading-relaxed">
                Notre équipe vous accompagne pour l’activation de votre téléviseur ou l’ouverture
                d’un terminal revendeur MAC + Device Key avec pack de crédits.
              </p>
              <div className="space-y-2.5">
                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="inline-flex items-center justify-center gap-2 w-full px-4 py-3 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
                >
                  Nous contacter / Devenir Revendeur
                  <ArrowRight className="w-4 h-4" />
                </button>
                <a
                  href={`https://wa.me/${whatsappDigits}?text=Bonjour%2C%20je%20souhaite%20activer%20mon%20appareil%20ou%20obtenir%20un%20pack%20revendeur%20Diamond%2B.`}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center justify-center gap-2 w-full px-4 py-3 bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap"
                >
                  <MessageCircle className="w-4 h-4" />
                  Assistance WhatsApp Directe
                  <ExternalLink className="w-3.5 h-3.5 opacity-80" />
                </a>
              </div>
            </div>
          </div>

          <div className="lg:col-span-8 divide-y divide-slate-200 border border-slate-200 rounded-2xl bg-white overflow-hidden shadow-xs">
            {faqItems.map((item, idx) => {
              const isOpen = openFaqIndex === idx;
              return (
                <div key={item.question}>
                  <button
                    type="button"
                    onClick={() => setOpenFaqIndex(isOpen ? null : idx)}
                    aria-expanded={isOpen}
                    className="w-full px-6 py-5 flex items-center justify-between gap-4 text-left hover:bg-[#F8FAFC] transition-colors cursor-pointer"
                  >
                    <span className="text-base sm:text-lg font-bold text-[#0F172A]">
                      {item.question}
                    </span>
                    <ChevronDown
                      className={`w-5 h-5 text-slate-500 shrink-0 transition-transform duration-200 ${
                        isOpen ? 'rotate-180 text-[#1D4ED8]' : ''
                      }`}
                    />
                  </button>
                  {isOpen && (
                    <div className="px-6 pb-6 text-base text-slate-600 leading-relaxed">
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

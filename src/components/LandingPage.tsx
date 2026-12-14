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
  formatMacInput,
  isValidDeviceKey,
  isValidMac,
  type AppSection,
  type PortalSettings,
} from '../types/diamond';
import { t, type WebLanguage } from '../lib/i18n';

interface LandingPageProps {
  lang?: WebLanguage;
  portalSettings?: PortalSettings;
  onNavigate: (
    section: AppSection,
    options?: { activationTab?: 'activate' | 'reseller' }
  ) => void;
  onQuickDeviceAction?: (
    mac: string,
    key: string,
    destination: 'portal' | 'activation'
  ) => Promise<{ ok: boolean; error?: string }>;
}

const HERO_IMAGE = '/src/assets/images/hero_tv_livingroom_1796066861848.jpg';
const CINEMA_IMAGE = '/src/assets/images/vod_cinema_backdrop_1796066862767.jpg';
const HARDWARE_IMAGE = '/src/assets/images/android_tv_hardware_1796066864134.jpg';
const DIAMOND_ICON = '/assets/aistudio/Gemini_Generated_Image_jngqnzjngqnzjngq_1a9b0047.jpeg';
const GITHUB_ACTIONS_URL =
  'https://github.com/benouariakram/diamond-plus/actions/workflows/build-apk.yml';

export const LandingPage: React.FC<LandingPageProps> = ({
  lang = 'en',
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

  const coreCapabilities = [
    {
      index: '01.',
      title: t(
        lang,
        'Permanent MAC & Device Key Identity + Retained Playlists',
        'Identité Permanente MAC & Device Key + Playlists Conservées'
      ),
      description: t(
        lang,
        'Your MAC Address and Device Key are permanently bound to your hardware fingerprint. Even if your customer uninstalls and reinstalls the app, they keep the exact same MAC, Device Key, and all saved playlists.',
        'Votre Adresse MAC et votre Device Key sont liées de façon permanente à l’empreinte matérielle de votre appareil. Même si votre client désinstalle et réinstalle l’application, il retrouve exactement la même MAC, la même Device Key et toutes ses playlists.'
      ),
      span: 'lg:col-span-2',
    },
    {
      index: '02.',
      title: t(
        lang,
        'Two-Way Sync: TV App ↔ Web Portal',
        'Synchronisation Bidirectionnelle App TV ↔ Site Web'
      ),
      description: t(
        lang,
        'Add an M3U or Xtream Codes playlist directly from the Android TV app or from this website: it syncs instantaneously both ways on your MAC + Device Key account.',
        'Ajoutez une playlist M3U ou Xtream Codes directement depuis l’application Android TV ou depuis ce site web : elle est synchronisée instantanément dans les deux sens sur votre compte MAC + Device Key.'
      ),
      span: 'lg:col-span-1',
    },
    {
      index: '03.',
      title: t(
        lang,
        'Neon Cyan D-Pad TV Focus & Live TV Quick-Zap (OK Key)',
        'Focus TV D-Pad Cyan Néon & Quick-Zap Live TV (Touche OK)'
      ),
      description: t(
        lang,
        'Instant visual tracking on Mi Box and Android TV with a luminous Neon Cyan #00E5FF glow ring on every movie, series, and menu item. In fullscreen Live TV, press OK to open the Quick-Zap drawer and switch categories or channels.',
        'Repérage visuel instantané sur Mi Box et Android TV grâce à l’anneau lumineux Cyan Néon #00E5FF sur chaque film, série et menu. En plein écran Live TV, appuyez sur OK pour ouvrir le tiroir Quick-Zap et changer de catégorie ou de chaîne.'
      ),
      span: 'lg:col-span-1',
    },
    {
      index: '04.',
      title: t(
        lang,
        'Crash-Free Room SQLite Engine (50,000+ Movies & Series)',
        'Architecture Room SQLite Anti-Crash (50 000+ Séries & Films)'
      ),
      description: t(
        lang,
        'Streaming batch indexing and hardware pagination. Even the largest Xtream Codes and M3U catalogs load instantaneously without memory overflow or app crashes on TV boxes.',
        'Indexation en flux continu par lots et pagination matérielle. Même les catalogues Xtream Codes et M3U les plus volumineux s’ouvrent instantanément sans saturation mémoire ni fermeture sur boîtiers TV.'
      ),
      span: 'lg:col-span-1',
    },
    {
      index: '05.',
      title: t(
        lang,
        '4K / 60fps AndroidX Media3 Engine & Live Sports Hub',
        'Moteur 4K / 60fps AndroidX Media3 & Hub Sports en Direct'
      ),
      description: t(
        lang,
        'Clean Neon Dark TV home screen with live Sports Hub (Football, NBA, Tennis, Boxing & UFC scores that list all playlist channels broadcasting each match), automatic hardware/software decoding switch, live audio & subtitle tracks, Live TV DVR recording, and XMLTV EPG guide.',
        'Écran d’accueil TV Neon Dark avec Hub Sports en direct (scores Football, NBA, Tennis, Boxe & UFC affichant toutes les chaînes de votre playlist diffusant chaque match), bascule automatique décodage matériel/logiciel, enregistrement Live TV et guide EPG XMLTV.'
      ),
      span: 'lg:col-span-1',
    },
  ];

  const compatibleDevices = [
    {
      name: 'Android TV & Mi Box',
      detail: t(
        lang,
        'High-visibility Neon Cyan #00E5FF D-Pad focus · Quick-Zap OK',
        'Focus D-Pad Cyan Néon #00E5FF haute visibilité · Quick-Zap OK'
      ),
    },
    {
      name: 'Google TV 4K',
      detail: 'Chromecast, Sony Bravia, TCL & Philips',
    },
    {
      name: 'Amazon Fire TV Stick',
      detail: t(
        lang,
        `Fire OS · Direct install code ${portalSettings.downloaderCode}`,
        `Fire OS · Installation directe code ${portalSettings.downloaderCode}`
      ),
    },
    {
      name: 'Nvidia Shield TV Pro',
      detail: t(
        lang,
        'Media3 4K HDR 60fps hardware decoding',
        'Décodage matériel Media3 4K HDR 60fps'
      ),
    },
    {
      name: t(lang, 'Android Mobile & Tablet', 'Mobile & Tablette Android'),
      detail: t(
        lang,
        'Adaptive touch interface & offline mode',
        'Interface tactile adaptative & mode hors-ligne'
      ),
    },
  ];

  const pricingPlans = [
    {
      index: t(lang, '01 · DISCOVERY', '01 · DÉCOUVERTE'),
      name: t(
        lang,
        `${portalSettings.trialDays}-Day Free Trial`,
        `Essai Gratuit ${portalSettings.trialDays} Jours`
      ),
      priceMad: '0 MAD',
      priceEur: '0,00 €',
      period: t(
        lang,
        `${portalSettings.trialDays} full days · Automatic on first launch`,
        `${portalSettings.trialDays} jours complets · Automatique au 1er lancement`
      ),
      highlight: false,
      ctaLabel: t(
        lang,
        `Download & Try ${portalSettings.trialDays} Days`,
        `Télécharger & Essayer ${portalSettings.trialDays} Jours`
      ),
      action: 'download' as const,
      features: [
        t(
          lang,
          'Activated automatically on any new Android TV / Box device',
          'Activé automatiquement sur tout nouvel appareil Android TV / Box'
        ),
        t(
          lang,
          'MAC Address, Device Key & playlists retained even after reinstall',
          'MAC Address, Device Key & playlists conservées même après réinstallation'
        ),
        t(
          lang,
          'Two-way synchronization: TV Application ↔ Web Portal',
          'Synchronisation bidirectionnelle Application TV ↔ Portail Web'
        ),
        t(
          lang,
          `Automatic lock after ${portalSettings.trialDays} days with activation QR code`,
          `Verrouillage automatique après ${portalSettings.trialDays} jours avec QR code d’activation`
        ),
      ],
    },
    {
      index: t(lang, '02 · ANNUAL LICENSE', '02 · LICENCE ANNUELLE'),
      name: t(lang, 'Standard 1-Year License', 'Licence Standard 1 An'),
      priceMad: portalSettings.priceYearlyMad,
      priceEur: portalSettings.priceYearlyEur,
      period: t(
        lang,
        'Valid for 365 days · 1 Reseller Credit',
        'Validité 365 jours · 1 Crédit Revendeur'
      ),
      highlight: false,
      ctaLabel: t(lang, 'Activate My MAC (1 Year)', 'Activer ma MAC (1 An)'),
      action: 'activate' as const,
      features: [
        t(
          lang,
          'Immediate unlock of your TV or Android TV box',
          'Déblocage immédiat de votre téléviseur ou boîtier Android TV'
        ),
        t(
          lang,
          'Unlimited M3U / M3U8 playlists & Xtream Codes portals',
          'Playlists M3U / M3U8 & portails Xtream Codes illimités'
        ),
        t(
          lang,
          'PIN parental control & remote TV settings',
          'Contrôle parental par PIN & réglages TV à distance'
        ),
        t(
          lang,
          'Priority technical support & Media3 updates',
          'Support technique prioritaire & mises à jour Media3'
        ),
      ],
    },
    {
      index: t(lang, '03 · PRESTIGE LICENSE', '03 · LICENCE PRESTIGE'),
      name: t(lang, 'Lifetime License', 'Licence À Vie (Lifetime)'),
      priceMad: portalSettings.priceLifetimeMad,
      priceEur: portalSettings.priceLifetimeEur,
      period: t(
        lang,
        'One-time payment · 2 Reseller Credits',
        'Paiement unique · 2 Crédits Revendeur'
      ),
      highlight: true,
      ctaLabel: t(lang, 'Activate My MAC Lifetime', 'Activer ma MAC À Vie'),
      action: 'activate' as const,
      features: [
        t(
          lang,
          'Permanent activation with no expiration date',
          'Activation permanente sans aucune date d’expiration'
        ),
        t(
          lang,
          'Guaranteed retention of your MAC, Device Key, and playlists',
          'Conservation garantie de votre MAC, Device Key et playlists'
        ),
        t(
          lang,
          'All 4K HDR, Quick-Zap & Offline Download features',
          'Toutes les fonctionnalités 4K HDR, Quick-Zap & Téléchargements'
        ),
        t(
          lang,
          'Ideal for end customers and turnkey installations',
          'Idéal pour les clients finaux et installations clés en main'
        ),
      ],
    },
  ];

  const faqItems = [
    {
      question: t(
        lang,
        'If I uninstall and reinstall the app, do I keep my MAC, Device Key, and playlists?',
        'Si je désinstalle et réinstalle l’application, est-ce que je garde ma MAC, ma Device Key et mes playlists ?'
      ),
      answer: t(
        lang,
        'Yes, 100%. Your MAC Address and Device Key are permanently generated from the unique hardware fingerprint of your Android TV or box. Even after uninstalling and reinstalling, you recover the exact same MAC Address, Device Key, and all cloud-synced playlists.',
        'Oui, à 100 %. L’Adresse MAC et la Device Key sont générées de manière permanente à partir de l’identifiant matériel unique de votre téléviseur ou boîtier Android. Même après une désinstallation et une réinstallation, vous retrouvez exactement la même Adresse MAC, la même Device Key et toutes vos playlists sauvegardées dans le Cloud.'
      ),
    },
    {
      question: t(
        lang,
        'Are playlists added inside the TV app synced to the website?',
        'Les playlists ajoutées depuis l’application TV sont-elles synchronisées sur le site web ?'
      ),
      answer: t(
        lang,
        'Yes. Synchronization is two-way: any playlist added inside the Android TV app is automatically synced to your Web space (MAC + Device Key), and any playlist added on the website appears immediately inside the app.',
        'Oui. La synchronisation est bidirectionnelle : toute playlist ajoutée depuis l’application Android TV est automatiquement synchronisée sur votre espace Web (MAC + Device Key), et toute playlist ajoutée sur le site Web apparaît instantanément dans l’application.'
      ),
    },
    {
      question: t(
        lang,
        `How does the ${portalSettings.trialDays}-day free trial work?`,
        `Comment fonctionne la période d’essai gratuite de ${portalSettings.trialDays} jours ?`
      ),
      answer: t(
        lang,
        `As soon as you install DIAMONDPlus (version v${portalSettings.appVersion}), your device automatically receives a ${portalSettings.trialDays}-day free trial. When it expires, log in on this website with your MAC Address and Device Key to activate a 1-Year (${portalSettings.priceYearlyMad}${portalSettings.priceYearlyEur && portalSettings.priceYearlyEur !== portalSettings.priceYearlyMad ? ` / ${portalSettings.priceYearlyEur}` : ''}) or Lifetime (${portalSettings.priceLifetimeMad}${portalSettings.priceLifetimeEur && portalSettings.priceLifetimeEur !== portalSettings.priceLifetimeMad ? ` / ${portalSettings.priceLifetimeEur}` : ''}) license.`,
        `Dès l’installation de DIAMONDPlus (version v${portalSettings.appVersion}), votre appareil bénéficie automatiquement de ${portalSettings.trialDays} jours d’essai gratuit. À l’expiration, connectez-vous sur ce site avec votre Adresse MAC et votre Device Key pour activer une licence 1 An (${portalSettings.priceYearlyMad}${portalSettings.priceYearlyEur && portalSettings.priceYearlyEur !== portalSettings.priceYearlyMad ? ` / ${portalSettings.priceYearlyEur}` : ''}) ou À vie (${portalSettings.priceLifetimeMad}${portalSettings.priceLifetimeEur && portalSettings.priceLifetimeEur !== portalSettings.priceLifetimeMad ? ` / ${portalSettings.priceLifetimeEur}` : ''}).`
      ),
    },
    {
      question: t(
        lang,
        'How do I install DIAMONDPlus on Mi Box, Android TV, or Fire Stick?',
        'Comment installer DIAMONDPlus sur Mi Box, Android TV ou Fire Stick ?'
      ),
      answer: t(
        lang,
        `Open the free Downloader app on your TV or box and enter the code ${portalSettings.downloaderCode} to directly download version v${portalSettings.appVersion} of the DIAMONDPlus APK.`,
        `Ouvrez l’application gratuite Downloader sur votre téléviseur ou boîtier et entrez le code ${portalSettings.downloaderCode} pour télécharger directement la version v${portalSettings.appVersion} de l’APK DIAMONDPlus.`
      ),
    },
    {
      question: t(
        lang,
        'How does Reseller login by MAC Address and Device Key work?',
        'Comment fonctionne la connexion Revendeur par Adresse MAC et Device Key ?'
      ),
      answer: t(
        lang,
        'In the "Reseller" tab, each reseller can log in directly with their reseller MAC Address and 6-digit Device Key to activate customer devices or sell/transfer credits.',
        'Dans l’onglet « Revendeur », chaque revendeur peut se connecter directement avec son Adresse MAC revendeur et sa Device Key à 6 chiffres pour activer les appareils de ses clients ou vendre/transférer des crédits.'
      ),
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
      setQuickError(
        t(
          lang,
          'Please enter a valid MAC Address (e.g. 00:1A:79:11:22:33).',
          'Veuillez saisir une Adresse MAC valide (ex: 00:1A:79:11:22:33).'
        )
      );
      return;
    }
    if (!isValidDeviceKey(quickKey)) {
      setQuickError(
        t(
          lang,
          'Please enter your 6-digit Device Key shown on your TV.',
          'Veuillez saisir votre Device Key à 6 chiffres affichée sur la TV.'
        )
      );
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
        setQuickError(
          res.error ||
            t(lang, 'Unable to connect this device.', 'Impossible de connecter cet appareil.')
        );
      }
    } finally {
      setQuickBusy(false);
    }
  };

  const whatsappDigits = portalSettings.supportWhatsapp.replace(/[^0-9]/g, '') || '212600000000';

  return (
    <div className="space-y-16 sm:space-y-24 pb-16 sm:pb-24 bg-[#070B14] text-white animate-fade-up">
      {/* =================================================================== */}
      {/* HERO SECTION (DiamondPlus Neon Dark + Glassmorphism)                */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 pt-6 sm:pt-10 lg:pt-14">
        {portalSettings.announcementText && (
          <div className="mb-8 rounded-2xl diamond-glass px-4 sm:px-5 py-3.5 flex flex-wrap items-center justify-between gap-3">
            <div className="text-sm sm:text-base font-semibold text-white">
              <span className="text-[#00E5FF] font-bold mr-2">
                {t(lang, 'Notice:', 'Information :')}
              </span>
              {portalSettings.announcementText}
            </div>
            <span className="text-xs font-mono font-bold text-[#A855F7] tabular-nums">
              APK v{portalSettings.appVersion} ·{' '}
              {t(lang, 'Downloader Code', 'Code Downloader')} {portalSettings.downloaderCode}
            </span>
          </div>
        )}

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 items-stretch">
          <div className="lg:col-span-6 flex flex-col justify-center space-y-6 animate-fade-up-delay-1">
            <div className="flex items-center gap-3">
              <span className="inline-flex w-10 h-10 rounded-xl overflow-hidden shrink-0 ring-1 ring-[#00E5FF]/50 diamond-neon-glow bg-black">
                <img
                  src={DIAMOND_ICON}
                  alt="DIAMONDPlus Emblem"
                  className="w-full h-full object-cover object-[50%_18%] scale-[1.32]"
                />
              </span>
              <div className="space-y-0.5">
                <div className="text-base font-extrabold tracking-tight leading-none">
                  <span className="text-white">DIAMOND</span>
                  <span className="text-[#00E5FF]">Plus</span>
                </div>
                <div className="text-[11px] sm:text-xs font-mono font-bold uppercase tracking-[0.14em] text-[#00E5FF]">
                  {t(
                    lang,
                    `ANDROID TV · MI BOX · GOOGLE TV · FIRE STICK · ${portalSettings.trialDays}-DAY TRIAL`,
                    `ANDROID TV · MI BOX · GOOGLE TV · FIRE STICK · ESSAI ${portalSettings.trialDays} JOURS`
                  )}
                </div>
              </div>
            </div>

            <h1 className="text-3xl sm:text-5xl lg:text-[3.5rem] font-extrabold tracking-tight leading-[1.08] text-white">
              {t(
                lang,
                'The Ultimate 4K IPTV & Media Player Experience on the Big Screen',
                'L’expérience IPTV & Media Player 4K ultime sur grand écran'
              )}
            </h1>

            <p className="text-base sm:text-lg text-[#94A3B8] leading-relaxed max-w-xl">
              {t(
                lang,
                `Engineered for instant remote-control responsiveness. Enjoy a ${portalSettings.trialDays}-day free trial right from installation, keep your exact MAC Address and Device Key even after reinstalling, and sync playlists effortlessly between the TV app and web portal.`,
                `Conçu pour une réactivité immédiate à la télécommande. Profitez de ${portalSettings.trialDays} jours d’essai gratuit dès l’installation, conservez la même Adresse MAC et Device Key même après réinstallation et synchronisez vos playlists entre l’application et le site web.`
              )}
            </p>

            <div className="flex flex-col sm:flex-row flex-wrap items-stretch sm:items-center gap-3 pt-1">
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center justify-center gap-2.5 px-6 py-4 diamond-gradient-cta diamond-neon-glow text-white text-base font-bold rounded-xl transition-all hover:brightness-110 whitespace-nowrap cursor-pointer"
              >
                {t(lang, 'MAC Login & Playlists', 'Connexion MAC & Playlists')}
                <ArrowRight className="w-4 h-4" />
              </button>

              <button
                type="button"
                onClick={() => onNavigate('activation', { activationTab: 'activate' })}
                className="inline-flex items-center justify-center gap-2 px-6 py-4 bg-gradient-to-r from-[#A855F7] to-[#EC4899] hover:brightness-110 text-white text-base font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer shadow-[0_0_15px_rgba(168,85,247,0.35)]"
              >
                <Zap className="w-4 h-4" />
                {t(lang, 'Activate License', 'Activer Licence')}
              </button>

              <a
                href="#download-section"
                className="inline-flex items-center justify-center gap-2 px-5 py-4 diamond-glass hover:border-[#00E5FF]/60 text-white text-base font-bold rounded-xl transition-all whitespace-nowrap"
              >
                <Download className="w-4 h-4 text-[#00E5FF]" />
                APK v{portalSettings.appVersion}
              </a>
            </div>

            <div className="pt-6 border-t border-[#1E293B] grid grid-cols-3 gap-4 sm:gap-6">
              <div>
                <div className="text-xl sm:text-3xl font-extrabold text-[#00E5FF] font-mono tabular-nums">
                  {portalSettings.trialDays} {t(lang, 'Days', 'Jours')}
                </div>
                <div className="text-xs sm:text-sm text-[#94A3B8] mt-1 font-medium">
                  {t(lang, 'Automatic free trial', 'Essai gratuit automatique')}
                </div>
              </div>
              <div>
                <div className="text-xl sm:text-3xl font-extrabold text-white font-mono tabular-nums">
                  4K 60fps
                </div>
                <div className="text-xs sm:text-sm text-[#94A3B8] mt-1 font-medium">
                  {t(lang, 'Permanent MAC & Playlists', 'MAC & Playlists permanentes')}
                </div>
              </div>
              <div>
                <div className="text-xl sm:text-3xl font-extrabold bg-gradient-to-r from-[#A855F7] to-[#EC4899] bg-clip-text text-transparent font-mono tabular-nums">
                  {portalSettings.downloaderCode}
                </div>
                <div className="text-xs sm:text-sm text-[#94A3B8] mt-1 font-medium">
                  {t(lang, 'TV Downloader Code', 'Code Downloader TV')}
                </div>
              </div>
            </div>
          </div>

          <div className="lg:col-span-6 flex animate-fade-up-delay-2">
            <div className="relative w-full rounded-2xl overflow-hidden border border-[#1E293B] bg-[#0F172A] min-h-[320px] sm:min-h-[380px] lg:h-full card-interactive">
              {!heroImgFailed ? (
                <img
                  src={HERO_IMAGE}
                  alt={t(
                    lang,
                    'Modern living room equipped with a 4K OLED TV running DIAMONDPlus media player',
                    'Salon moderne équipé d’un téléviseur OLED 4K exécutant le lecteur DIAMONDPlus'
                  )}
                  referrerPolicy="no-referrer"
                  onError={() => setHeroImgFailed(true)}
                  className="w-full h-full object-cover"
                />
              ) : (
                <div className="w-full h-full bg-[#0F172A] flex items-center justify-center p-8">
                  <Tv className="w-16 h-16 text-[#00E5FF]" />
                </div>
              )}

              <div className="absolute inset-0 bg-gradient-to-t from-[#070B14] via-[#070B14]/45 to-transparent" />

              <div className="absolute bottom-0 inset-x-0 p-5 sm:p-6 flex flex-col sm:flex-row sm:items-end justify-between gap-4">
                <div className="space-y-1.5">
                  <div className="text-xs text-[#00E5FF] font-mono font-bold uppercase tracking-wider">
                    {t(
                      lang,
                      '10-Foot TV Interface · Pure Neon Diamond Emblem',
                      'Interface TV 10-Foot · Logo Diamant Néon Épuré'
                    )}
                  </div>
                  <p className="text-sm sm:text-base text-white/95 max-w-md font-medium">
                    {t(
                      lang,
                      'Ultra-visible remote focus on Movies, Series, and Live TV with quick category zapping via the OK key in fullscreen.',
                      'Navigation télécommande ultra-visible sur Films, Séries et Live TV avec zapping rapide des catégories par touche OK en plein écran.'
                    )}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => onNavigate('tv-preview')}
                  className="inline-flex items-center justify-center gap-2 px-4 py-3 diamond-gradient-cta diamond-neon-glow text-white text-sm font-bold rounded-xl transition-all hover:brightness-110 whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <Play className="w-4 h-4 text-white" />
                  {t(lang, 'Android TV Simulator', 'Simulateur Android TV')}
                </button>
              </div>
            </div>
          </div>
        </div>

        {/* ================================================================= */}
        {/* INTERACTIVE QUICK MAC + DEVICE KEY ACCESS TERMINAL                */}
        {/* ================================================================= */}
        <div className="mt-10 sm:mt-12 rounded-2xl diamond-glass p-5 sm:p-8 glow-card animate-fade-up-delay-3">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 sm:gap-6 items-end">
            <div className="lg:col-span-4 space-y-2">
              <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF] flex items-center gap-2">
                <KeyRound className="w-4 h-4" />
                {t(
                  lang,
                  'Quick Client Login (No Email Required)',
                  'Connexion Rapide Client (Sans e-mail)'
                )}
              </div>
              <h2 className="text-xl font-extrabold text-white">
                {t(lang, 'Access Your Synced Playlists', 'Accédez à vos Playlists synchronisées')}
              </h2>
              <p className="text-sm text-[#94A3B8] leading-relaxed">
                {t(
                  lang,
                  'Find playlists added from your TV app or add new ones remotely by entering your MAC Address and Device Key.',
                  'Retrouvez les playlists ajoutées depuis votre application TV ou ajoutez-en de nouvelles en saisissant votre Adresse MAC et votre Device Key.'
                )}
              </p>
            </div>

            <div className="lg:col-span-3 space-y-2">
              <label htmlFor="quick-mac" className="block text-sm font-bold text-white">
                {t(lang, 'Device MAC Address', 'Adresse MAC de l’appareil')}
              </label>
              <input
                id="quick-mac"
                type="text"
                value={quickMac}
                onChange={(e) => setQuickMac(formatMacInput(e.target.value))}
                placeholder="00:1A:79:XX:XX:XX"
                maxLength={17}
                className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base font-mono font-bold text-white placeholder:text-slate-600 tracking-wider tabular-nums"
              />
            </div>

            <div className="lg:col-span-2 space-y-2">
              <label htmlFor="quick-key" className="block text-sm font-bold text-white">
                {t(lang, 'Device Key (6 digits)', 'Device Key (6 chiffres)')}
              </label>
              <input
                id="quick-key"
                type="text"
                inputMode="numeric"
                value={quickKey}
                onChange={(e) => setQuickKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                placeholder="123456"
                maxLength={6}
                className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base font-mono font-bold text-white placeholder:text-slate-600 tracking-[0.22em] tabular-nums"
              />
            </div>

            <div className="lg:col-span-3 flex">
              <button
                type="button"
                disabled={quickBusy}
                onClick={() => void handleQuickSubmit('portal')}
                className="w-full py-3.5 px-4 diamond-gradient-cta diamond-neon-glow hover:brightness-110 disabled:opacity-50 text-white text-sm font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer"
              >
                {quickBusy
                  ? t(lang, 'Opening...', 'Ouverture...')
                  : t(lang, 'My Playlists', 'Mes Playlists')}
              </button>
            </div>
          </div>

          {quickError && (
            <div className="mt-4 text-sm font-semibold text-red-300 bg-red-950/50 border border-red-500/40 rounded-xl px-4 py-3">
              {quickError}
            </div>
          )}
        </div>

        {/* Mandatory Legal Disclaimer Banner */}
        <div className="mt-6 rounded-xl diamond-glass px-5 sm:px-6 py-4 flex flex-col sm:flex-row sm:items-center gap-4">
          <ShieldAlert className="w-5 h-5 text-[#00E5FF] shrink-0" />
          <p className="text-sm text-[#94A3B8] leading-relaxed">
            <span className="font-bold text-white">
              {t(lang, 'Legal Notice:', 'Avertissement légal :')}
            </span>{' '}
            {t(
              lang,
              'DIAMONDPlus is strictly a Media Player. DIAMONDPlus does not provide, sell, recommend, or host any TV channels, M3U playlists, movies, series, or media content. Users must supply their own content.',
              'DIAMONDPlus est strictement un lecteur multimédia (Media Player). DIAMONDPlus ne fournit, ne vend, ne recommande ni n’héberge aucune chaîne TV, playlist M3U, film, série ou contenu multimédia. Les utilisateurs doivent fournir leurs propres contenus.'
            )}
          </p>
        </div>
      </section>

      {/* =================================================================== */}
      {/* COMPATIBILITY STRIP                                                 */}
      {/* =================================================================== */}
      <section className="border-y border-[#1E293B] bg-[#0F172A]/45">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 py-12 sm:py-14">
          <div className="flex flex-col md:flex-row md:items-end justify-between gap-4 mb-8">
            <div>
              <h2 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
                {t(
                  lang,
                  'Native Compatibility Across All Android & TV Devices',
                  'Compatibilité native sur tous les appareils Android & TV'
                )}
              </h2>
              <p className="text-sm sm:text-base text-[#94A3B8] mt-1">
                {t(
                  lang,
                  'A single universal APK optimized for D-Pad remotes (Mi Box, Sony, TCL, Fire TV) and touchscreens.',
                  'Un seul APK universel optimisé pour les télécommandes D-Pad (Mi Box, Sony, TCL, Fire TV) et les écrans tactiles.'
                )}
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('activation', { activationTab: 'reseller' })}
              className="text-sm sm:text-base font-bold text-[#00E5FF] hover:text-white transition-colors inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              {t(
                lang,
                'Open Reseller Portal (MAC + Key Login)',
                'Accéder à l’interface Revendeur (Login MAC + Key)'
              )}
              <ArrowRight className="w-4 h-4" />
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 divide-y sm:divide-y-0 sm:divide-x divide-[#1E293B] rounded-2xl diamond-glass overflow-hidden">
            {compatibleDevices.map((device) => (
              <div key={device.name} className="p-5 sm:p-6 flex flex-col justify-between gap-2">
                <div className="text-base font-bold text-white">{device.name}</div>
                <div className="text-sm text-[#94A3B8] leading-relaxed">{device.detail}</div>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* CORE CAPABILITIES                                                   */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 space-y-10">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-end">
          <div className="lg:col-span-7 space-y-3">
            <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
              {t(
                lang,
                'ANDROID TV ENGINEERING & CLOUD SYNCHRONIZATION',
                'INGÉNIERIE ANDROID TV & SYNCHRONISATION CLOUD'
              )}
            </div>
            <h2 className="text-2xl sm:text-3xl lg:text-4xl font-extrabold text-white tracking-tight">
              {t(
                lang,
                'Permanent MAC & Device Key, Synced Playlists, and Total Stability',
                'MAC et Device Key permanentes, playlists synchronisées et stabilité totale'
              )}
            </h2>
            <p className="text-[#94A3B8] text-base sm:text-lg leading-relaxed max-w-2xl">
              {t(
                lang,
                'Every detail is built for commercial reliability: fixed hardware identifiers after reinstallation, two-way playlist sync, and ultra-smooth D-Pad navigation.',
                'Chaque détail est conçu pour une expérience commerciale irréprochable : identifiants matériels fixes après réinstallation, synchronisation bidirectionnelle des playlists et navigation D-Pad ultra-fluide.'
              )}
            </p>
          </div>
          <div className="lg:col-span-5 flex lg:justify-end">
            <button
              type="button"
              onClick={() => onNavigate('activation', { activationTab: 'activate' })}
              className="inline-flex items-center gap-2 text-base font-bold text-[#00E5FF] hover:text-[#A855F7] transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              {t(
                lang,
                'View pricing & activate a MAC',
                'Consulter les tarifs & activer une MAC'
              )}
              <ArrowRight className="w-4 h-4" />
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
          {coreCapabilities.map((cap) => (
            <div
              key={cap.index}
              className={`${cap.span} rounded-2xl diamond-glass p-6 sm:p-7 flex flex-col justify-between space-y-4 card-interactive`}
            >
              <div className="space-y-3">
                <div className="text-sm font-mono font-bold text-[#00E5FF] tabular-nums">
                  {cap.index}
                </div>
                <h3 className="text-xl font-extrabold text-white tracking-tight">
                  {cap.title}
                </h3>
                <p className="text-sm sm:text-base text-[#94A3B8] leading-relaxed">
                  {cap.description}
                </p>
              </div>
            </div>
          ))}
        </div>

        {/* Visual rest showcase banner */}
        <div className="relative rounded-2xl overflow-hidden border border-[#1E293B] bg-[#0F172A] min-h-[280px] sm:h-80">
          {!cinemaImgFailed ? (
            <img
              src={CINEMA_IMAGE}
              alt={t(
                lang,
                'Modern private home theater equipped with DIAMONDPlus 4K media player',
                'Salle de cinéma privée moderne équipée du lecteur multimédia 4K DIAMONDPlus'
              )}
              referrerPolicy="no-referrer"
              onError={() => setCinemaImgFailed(true)}
              className="w-full h-full object-cover absolute inset-0"
            />
          ) : (
            <div className="w-full h-full bg-[#0F172A] absolute inset-0" />
          )}
          <div className="absolute inset-0 bg-gradient-to-r from-[#070B14]/95 via-[#070B14]/80 to-[#070B14]/40" />
          <div className="relative z-10 p-6 sm:p-10 flex flex-col justify-center max-w-xl space-y-4">
            <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
              {t(
                lang,
                'TWO-WAY SYNC: TV APP ↔ WEBSITE',
                'SYNCHRONISATION BIDIRECTIONNELLE APPLICATION ↔ SITE WEB'
              )}
            </div>
            <h3 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
              {t(
                lang,
                'Add your playlists on TV or on the Web: everything stays in sync',
                'Ajoutez vos playlists sur la TV ou sur le Web : tout est synchronisé'
              )}
            </h3>
            <p className="text-sm sm:text-base text-slate-200 leading-relaxed">
              {t(
                lang,
                'Whether the customer adds their playlist inside the Android TV app or from this web portal, they find it automatically synced to their MAC + Device Key account.',
                'Que le client ajoute sa playlist dans l’application Android TV ou depuis ce portail web, il la retrouve automatiquement synchronisée sur son compte MAC + Device Key.'
              )}
            </p>
            <div className="flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center gap-2 px-5 py-3 diamond-gradient-cta diamond-neon-glow hover:brightness-110 text-white text-sm font-bold rounded-xl transition-all whitespace-nowrap shrink-0 cursor-pointer"
              >
                {t(lang, 'Open Manage Playlist', 'Ouvrir Manage Playlist')}
                <ArrowRight className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => onNavigate('activation', { activationTab: 'activate' })}
                className="inline-flex items-center gap-2 px-5 py-3 diamond-glass hover:border-[#00E5FF]/60 text-white text-sm font-bold rounded-xl transition-all whitespace-nowrap shrink-0 cursor-pointer"
              >
                {t(lang, 'Activate Client MAC', 'Activer ma MAC Client')}
              </button>
            </div>
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* COMMERCIAL PRICING & TRIAL COMPARISON                               */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 space-y-10">
        <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
          <div className="space-y-3">
            <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#A855F7]">
              {t(
                lang,
                `OFFICIAL PRICING & ${portalSettings.trialDays}-DAY FREE TRIAL`,
                `TARIFS OFFICIELS & ESSAI GRATUIT ${portalSettings.trialDays} JOURS`
              )}
            </div>
            <h2 className="text-2xl sm:text-3xl lg:text-4xl font-extrabold text-white tracking-tight">
              {t(
                lang,
                `Try Free for ${portalSettings.trialDays} Days, Activate in 1 Click`,
                `Testez gratuitement pendant ${portalSettings.trialDays} jours, activez en 1 clic`
              )}
            </h2>
            <p className="text-base sm:text-lg text-[#94A3B8] max-w-2xl leading-relaxed">
              {t(
                lang,
                `No credit card is required during your ${portalSettings.trialDays}-day trial. When your trial period expires, log in on this website with your MAC and Device Key to unlock your device.`,
                `Aucune carte bancaire n’est demandée pendant vos ${portalSettings.trialDays} jours d’essai. Lorsque votre période d’essai arrive à expiration, connectez-vous sur ce site avec votre MAC et votre Device Key pour débloquer votre appareil.`
              )}
            </p>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('activation', { activationTab: 'reseller' })}
            className="inline-flex items-center gap-2 px-5 py-3 diamond-glass hover:border-[#00E5FF]/60 text-sm font-bold text-[#00E5FF] rounded-xl transition-all whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Layers className="w-4 h-4" />
            {t(
              lang,
              'Reseller Login (MAC + Device Key)',
              'Connexion Revendeur (MAC + Device Key)'
            )}
          </button>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-stretch">
          {pricingPlans.map((plan) => (
            <div
              key={plan.name}
              className={`rounded-2xl p-6 sm:p-8 flex flex-col justify-between space-y-8 card-interactive ${
                plan.highlight
                  ? 'bg-[#0F172A]/95 border-2 border-[#00E5FF] diamond-neon-glow'
                  : 'diamond-glass'
              }`}
            >
              <div className="space-y-5">
                <div className="flex items-center justify-between">
                  <span
                    className={`text-xs font-mono font-bold uppercase tracking-wider ${
                      plan.highlight ? 'text-[#00E5FF]' : 'text-[#A855F7]'
                    }`}
                  >
                    {plan.index}
                  </span>
                  {plan.highlight ? (
                    <Crown className="w-5 h-5 text-[#00E5FF]" />
                  ) : (
                    <Sparkles className="w-4 h-4 text-[#94A3B8]" />
                  )}
                </div>

                <div>
                  <h3 className="text-2xl font-extrabold text-white">{plan.name}</h3>
                  <div className="mt-3 flex items-baseline gap-3">
                    <span className="text-3xl sm:text-4xl font-extrabold text-white font-mono tabular-nums">
                      {plan.priceMad}
                    </span>
                    {plan.priceEur && plan.priceEur !== plan.priceMad && (
                      <span className="text-base font-mono font-bold text-[#00E5FF] tabular-nums">
                        ({plan.priceEur})
                      </span>
                    )}
                  </div>
                  <div className="text-sm text-[#94A3B8] mt-1.5 font-medium">{plan.period}</div>
                </div>

                <ul className="space-y-3.5 pt-5 border-t border-[#1E293B] text-sm sm:text-base text-slate-200">
                  {plan.features.map((feat) => (
                    <li key={feat} className="flex items-start gap-2.5">
                      <Check className="w-5 h-5 text-[#00E5FF] shrink-0 mt-0.5" />
                      <span>{feat}</span>
                    </li>
                  ))}
                </ul>
              </div>

              {plan.action === 'download' ? (
                <a
                  href="#download-section"
                  className="w-full py-4 px-5 bg-[#070B14] hover:border-[#00E5FF]/60 border border-[#1E293B] text-white text-base font-bold rounded-xl transition-all text-center"
                >
                  {plan.ctaLabel}
                </a>
              ) : (
                <button
                  type="button"
                  onClick={() => onNavigate('activation', { activationTab: 'activate' })}
                  className={`w-full py-4 px-5 text-base font-bold rounded-xl transition-all cursor-pointer ${
                    plan.highlight
                      ? 'diamond-gradient-cta diamond-neon-glow hover:brightness-110 text-white'
                      : 'bg-gradient-to-r from-[#A855F7] to-[#EC4899] hover:brightness-110 text-white shadow-[0_0_15px_rgba(168,85,247,0.3)]'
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
      <section id="download-section" className="max-w-7xl mx-auto px-4 sm:px-6 scroll-mt-24">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-stretch">
          <div className="lg:col-span-7 rounded-2xl diamond-glass p-6 sm:p-10 flex flex-col justify-between space-y-8">
            <div className="space-y-4">
              <div className="flex items-center gap-3.5">
                <span className="inline-flex w-14 h-14 rounded-2xl overflow-hidden shrink-0 ring-1 ring-[#00E5FF]/50 diamond-neon-glow bg-black">
                  <img
                    src={DIAMOND_ICON}
                    alt="DIAMONDPlus App Icon"
                    className="w-full h-full object-cover object-[50%_18%] scale-[1.32]"
                  />
                </span>
                <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
                  {t(
                    lang,
                    `OFFICIAL DOWNLOAD · VERSION ${portalSettings.appVersion} (ANDROID TV & MOBILE)`,
                    `TÉLÉCHARGEMENT OFFICIEL · VERSION ${portalSettings.appVersion} (ANDROID TV & MOBILE)`
                  )}
                </div>
              </div>
              <h2 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
                {t(
                  lang,
                  `Install DIAMONDPlus and start your ${portalSettings.trialDays}-day free trial`,
                  `Installez DIAMONDPlus et démarrez vos ${portalSettings.trialDays} jours d’essai gratuit`
                )}
              </h2>
              <p className="text-sm sm:text-base text-[#94A3B8] leading-relaxed">
                {t(
                  lang,
                  'Download the universal Android TV / Mobile APK directly or enter the Downloader code on your Mi Box, Google TV, or Amazon Fire Stick.',
                  'Téléchargez directement l’APK universel Android TV / Mobile ou saisissez le code Downloader sur votre Mi Box, Google TV ou Amazon Fire Stick.'
                )}
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-5 space-y-3">
                <div className="text-sm font-bold text-[#94A3B8]">
                  {t(
                    lang,
                    'Downloader Code (Android TV / Fire TV)',
                    'Code Downloader (Android TV / Fire TV)'
                  )}
                </div>
                <div className="flex items-center justify-between gap-3">
                  <span className="text-2xl sm:text-3xl font-extrabold font-mono tracking-wider text-[#00E5FF] tabular-nums">
                    {portalSettings.downloaderCode}
                  </span>
                  <button
                    type="button"
                    onClick={handleCopyDownloaderCode}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#0F172A] hover:border-[#00E5FF]/60 border border-[#1E293B] text-xs font-bold text-white rounded-lg transition-all whitespace-nowrap shrink-0 cursor-pointer"
                  >
                    {copiedCode ? (
                      <>
                        <Check className="w-4 h-4 text-emerald-400" />
                        {t(lang, 'Copied', 'Copié')}
                      </>
                    ) : (
                      <>
                        <Copy className="w-4 h-4 text-[#00E5FF]" />
                        {t(lang, 'Copy', 'Copier')}
                      </>
                    )}
                  </button>
                </div>
              </div>

              <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-5 flex flex-col justify-between space-y-3">
                <div className="text-sm font-bold text-[#94A3B8]">
                  {t(
                    lang,
                    'Direct Android / USB Flash Install',
                    'Installation directe Android / Clé USB'
                  )}
                </div>
                <a
                  href={portalSettings.apkDownloadUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="w-full inline-flex items-center justify-center gap-2 px-4 py-3 diamond-gradient-cta diamond-neon-glow hover:brightness-110 text-white text-sm font-bold rounded-xl transition-all whitespace-nowrap"
                >
                  <Download className="w-4 h-4" />
                  {t(lang, 'Download APK', 'Télécharger l’APK')} v{portalSettings.appVersion}
                </a>
                <a
                  href={GITHUB_ACTIONS_URL}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center justify-center gap-1.5 text-xs font-bold text-[#00E5FF] hover:underline transition-colors"
                >
                  {t(lang, 'Check GitHub Actions build', 'Vérifier la compilation GitHub Actions')}
                  <ExternalLink className="w-3.5 h-3.5" />
                </a>
              </div>
            </div>

            <div className="pt-4 border-t border-[#1E293B] grid grid-cols-1 sm:grid-cols-3 gap-5">
              <div className="space-y-1.5">
                <div className="text-sm font-mono font-bold text-[#00E5FF]">
                  01. {t(lang, `${portalSettings.trialDays}-Day Trial`, `Essai ${portalSettings.trialDays} Jours`)}
                </div>
                <p className="text-sm text-[#94A3B8] leading-relaxed">
                  {t(
                    lang,
                    `Install the APK via code ${portalSettings.downloaderCode}: your ${portalSettings.trialDays}-day free trial activates immediately.`,
                    `Installez l’APK via le code ${portalSettings.downloaderCode} : vos ${portalSettings.trialDays} jours d’essai gratuit s’activent immédiatement.`
                  )}
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-sm font-mono font-bold text-[#A855F7]">
                  02. {t(lang, 'Permanent MAC', 'MAC Permanente')}
                </div>
                <p className="text-sm text-[#94A3B8] leading-relaxed">
                  {t(
                    lang,
                    'Your MAC Address and Device Key never change, even if you reinstall the application.',
                    'Votre Adresse MAC et votre Device Key ne changent jamais, même si vous réinstallez l’application.'
                  )}
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-sm font-mono font-bold text-[#EC4899]">
                  03. {t(lang, 'Synced Playlists', 'Playlists Synchronisées')}
                </div>
                <p className="text-sm text-[#94A3B8] leading-relaxed">
                  {t(
                    lang,
                    'Add your playlists from the TV app or from this website: everything is synced automatically.',
                    'Ajoutez vos listes depuis l’application TV ou depuis ce site web : tout est synchronisé automatiquement.'
                  )}
                </p>
              </div>
            </div>
          </div>

          <div className="lg:col-span-5 rounded-2xl overflow-hidden diamond-glass flex flex-col">
            <div className="relative flex-1 min-h-[240px]">
              {!hardwareImgFailed ? (
                <img
                  src={HARDWARE_IMAGE}
                  alt={t(
                    lang,
                    '4K Android TV streaming box and D-Pad remote control',
                    'Boîtier streaming Android TV 4K et télécommande D-Pad'
                  )}
                  referrerPolicy="no-referrer"
                  onError={() => setHardwareImgFailed(true)}
                  className="w-full h-full object-cover"
                />
              ) : (
                <div className="w-full h-full bg-[#070B14] flex items-center justify-center">
                  <Smartphone className="w-12 h-12 text-[#00E5FF]" />
                </div>
              )}
            </div>
            <div className="p-6 space-y-2 border-t border-[#1E293B] bg-[#0F172A]/90">
              <div className="text-base font-extrabold text-white">
                {t(
                  lang,
                  '100% D-Pad Remote Control Support',
                  'Télécommande D-Pad 100 % prise en charge'
                )}
              </div>
              <p className="text-sm text-[#94A3B8] leading-relaxed">
                {t(
                  lang,
                  'Ultra-visible Neon Cyan #00E5FF glow border on every Movie/Series card, fullscreen Quick-Zap category drawer with the OK button, and clean glowing diamond emblem on the home screen.',
                  'Contour lumineux Cyan Néon #00E5FF ultra-visible sur chaque carte Film/Série, tiroir Quick-Zap des catégories en plein écran avec la touche OK et logo diamant lumineux sur la page d’accueil.'
                )}
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* FAQ ACCORDION & WHATSAPP SUPPORT                                    */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 sm:gap-10">
          <div className="lg:col-span-4 space-y-5">
            <h2 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
              {t(lang, 'Frequently Asked Questions', 'Questions fréquentes')}
            </h2>
            <p className="text-sm sm:text-base text-[#94A3B8] leading-relaxed">
              {t(
                lang,
                'Everything you need to know about permanent MAC & playlist retention, TV ↔ Web sync, and the reseller portal.',
                'Tout savoir sur la conservation permanente de la MAC et des playlists, la synchronisation TV ↔ Web et l’espace revendeur.'
              )}
            </p>

            <div className="rounded-2xl diamond-glass p-6 space-y-4">
              <div className="text-base font-extrabold text-white">
                {t(lang, 'Customer & Reseller Support', 'Support Client & Revendeurs')}
              </div>
              <p className="text-sm text-[#94A3B8] leading-relaxed">
                {t(
                  lang,
                  'Our team assists you with activating your TV or opening a MAC + Device Key reseller terminal with a credit package.',
                  'Notre équipe vous accompagne pour l’activation de votre téléviseur ou l’ouverture d’un terminal revendeur MAC + Device Key avec pack de crédits.'
                )}
              </p>
              <div className="space-y-2.5">
                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="inline-flex items-center justify-center gap-2 w-full px-4 py-3 diamond-gradient-cta diamond-neon-glow hover:brightness-110 text-white text-sm font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer"
                >
                  {t(lang, 'Contact Us / Become a Reseller', 'Nous contacter / Devenir Revendeur')}
                  <ArrowRight className="w-4 h-4" />
                </button>
                <a
                  href={`https://wa.me/${whatsappDigits}?text=${encodeURIComponent(
                    t(
                      lang,
                      'Hello, I would like to activate my device or get a DIAMONDPlus reseller credit pack.',
                      'Bonjour, je souhaite activer mon appareil ou obtenir un pack revendeur DIAMONDPlus.'
                    )
                  )}`}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center justify-center gap-2 w-full px-4 py-3 bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap"
                >
                  <MessageCircle className="w-4 h-4" />
                  {t(lang, 'Direct WhatsApp Support', 'Assistance WhatsApp Directe')}
                  <ExternalLink className="w-3.5 h-3.5 opacity-80" />
                </a>
              </div>
            </div>
          </div>

          <div className="lg:col-span-8 divide-y divide-[#1E293B] rounded-2xl diamond-glass overflow-hidden">
            {faqItems.map((item, idx) => {
              const isOpen = openFaqIndex === idx;
              return (
                <div key={item.question}>
                  <button
                    type="button"
                    onClick={() => setOpenFaqIndex(isOpen ? null : idx)}
                    aria-expanded={isOpen}
                    className="w-full px-5 sm:px-6 py-5 flex items-center justify-between gap-4 text-left hover:bg-[#00E5FF]/5 transition-colors cursor-pointer"
                  >
                    <span className="text-base sm:text-lg font-bold text-white">
                      {item.question}
                    </span>
                    <ChevronDown
                      className={`w-5 h-5 text-[#94A3B8] shrink-0 transition-transform duration-200 ${
                        isOpen ? 'rotate-180 text-[#00E5FF]' : ''
                      }`}
                    />
                  </button>
                  {isOpen && (
                    <div className="px-5 sm:px-6 pb-6 text-sm sm:text-base text-[#94A3B8] leading-relaxed">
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

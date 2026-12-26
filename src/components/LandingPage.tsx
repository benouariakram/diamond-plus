import React, { useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import {
  ArrowRight,
  CalendarClock,
  Check,
  ChevronLeft,
  ChevronRight,
  Cloud,
  Copy,
  Cpu,
  Download,
  FileCode2,
  Flame,
  Layers,
  Monitor,
  Play,
  Plus,
  Shield,
  SlidersHorizontal,
  Smartphone,
  Tablet,
  Tv,
  Users,
  Volume2,
} from 'lucide-react';
import { DEFAULT_PORTAL_SETTINGS, type AppSection, type PortalSettings } from '../types/diamond';
import { t, type WebLanguage } from '../lib/i18n';
import { CheckoutModal, type CheckoutPlan } from './CheckoutModal';

interface LandingPageProps {
  lang?: WebLanguage;
  portalSettings?: PortalSettings;
  onNavigate: (section: AppSection, options?: { activationTab?: 'activate' | 'reseller' }) => void;
  onQuickDeviceAction: (
    mac: string,
    key: string,
    destination: 'portal' | 'activation'
  ) => Promise<{ ok: boolean; error?: string }>;
}

const DIAMOND_ICON = '/assets/aistudio/1798293681493_b7d5f257.jpg';
const GITHUB_RELEASES_URL = 'https://github.com/benouariakram/diamond-plus/releases/latest';

type DeviceTabId = 'android_tv' | 'fire_tv' | 'smartphone' | 'tablet';

const fadeUpViewport = {
  initial: { opacity: 0, y: 18 },
  whileInView: { opacity: 1, y: 0 },
  viewport: { once: true, amount: 0.2 },
  transition: { duration: 0.45, ease: [0.16, 1, 0.3, 1] as const },
};

export const LandingPage: React.FC<LandingPageProps> = ({
  lang = 'fr',
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  onNavigate,
}) => {
  const [activeSlide, setActiveSlide] = useState(0);
  const [sliderPaused, setSliderPaused] = useState(false);
  const [activeDeviceTab, setActiveDeviceTab] = useState<DeviceTabId>('android_tv');
  const [openFaqIndex, setOpenFaqIndex] = useState<number | null>(0);
  const [copiedCode, setCopiedCode] = useState(false);
  const [checkoutPlan, setCheckoutPlan] = useState<CheckoutPlan | null>(null);

  const apkUrl = portalSettings.apkDownloadUrl || GITHUB_RELEASES_URL;

  const showcaseSlides = [
    {
      id: 'home',
      title: t(lang, 'Modern Cinema Home', 'Accueil moderne'),
      tags: [
        t(lang, '4K UHD Interface', 'Interface 4K UHD'),
        t(lang, 'Instant Launch', 'Lancement instantané'),
        t(lang, 'Obsidian Gold UI', 'Mode Sombre Luxe'),
      ],
    },
    {
      id: 'player',
      title: t(lang, 'Fluid 4K Player', 'Lecteur 4K fluide'),
      tags: [
        t(lang, 'Hardware Decoding', 'Décodage matériel'),
        t(lang, 'HDR & 60 FPS', 'HDR & 60 FPS'),
        t(lang, 'Audio & Subtitles', 'Audio & sous-titres'),
      ],
    },
    {
      id: 'epg',
      title: t(lang, 'Smart EPG & Schedule', 'Guide EPG & Matchs'),
      tags: [
        t(lang, 'XMLTV Timeline', 'Grille XMLTV'),
        t(lang, 'Live Events Hub', 'Suivi en direct'),
        t(lang, 'Quick Filters', 'Filtres rapides'),
      ],
    },
    {
      id: 'profiles',
      title: t(lang, 'Multi-Profile Sync', 'Gestion multi-profils'),
      tags: [
        t(lang, 'Cloud MAC Sync', 'Sync Cloud MAC'),
        t(lang, 'Parental PIN', 'Contrôle parental'),
        t(lang, 'Multi-Playlists', 'Multi-playlists'),
      ],
    },
  ];

  // Gentle auto-play on Showcase Slider
  useEffect(() => {
    if (sliderPaused) return;
    const timer = window.setInterval(() => {
      setActiveSlide((prev) => (prev + 1) % showcaseSlides.length);
    }, 5200);
    return () => window.clearInterval(timer);
  }, [sliderPaused, showcaseSlides.length]);

  const marqueeDevices = [
    { label: 'Android TV', icon: Tv },
    { label: 'Amazon Fire TV', icon: Flame },
    { label: 'Android Mobile', icon: Smartphone },
    { label: t(lang, 'Tablet', 'Tablette'), icon: Tablet },
    { label: 'Google TV', icon: Monitor },
  ];

  const deviceTabs: Array<{
    id: DeviceTabId;
    label: string;
    icon: React.ComponentType<{ className?: string }>;
    headline: string;
    subtitle: string;
    primaryMethodLabel: string;
    primaryValue: string;
    secondaryMethod: string;
  }> = [
    {
      id: 'android_tv',
      label: 'Android TV',
      icon: Tv,
      headline: t(lang, 'Install in 30 seconds on Android TV & Google TV', 'Installation en 30 secondes sur Android TV & Google TV'),
      subtitle: t(lang, 'Optimized for 10-foot living room screens and D-Pad remotes.', 'Optimisé pour grands écrans 4K et navigation à la télécommande.'),
      primaryMethodLabel: t(lang, 'Downloader Code', 'Code Downloader'),
      primaryValue: portalSettings.downloaderCode,
      secondaryMethod: t(lang, 'Or install directly via APK / Play Store sideload.', 'Ou installez directement via le fichier APK officiel.'),
    },
    {
      id: 'fire_tv',
      label: 'Fire TV',
      icon: Flame,
      headline: t(lang, 'Ready for Amazon Fire TV Stick 4K & Cube', 'Prêt pour Amazon Fire TV Stick 4K & Cube'),
      subtitle: t(lang, 'Open Downloader on your Fire TV and enter the official code.', 'Ouvrez Downloader sur votre Fire TV et saisissez le code officiel.'),
      primaryMethodLabel: t(lang, 'Downloader Code', 'Code Downloader'),
      primaryValue: portalSettings.downloaderCode,
      secondaryMethod: t(lang, 'Enable "Install unknown apps" for Downloader in Fire OS settings.', 'Activez « Sources inconnues » pour Downloader dans les réglages Fire OS.'),
    },
    {
      id: 'smartphone',
      label: t(lang, 'Smartphone', 'Smartphone'),
      icon: Smartphone,
      headline: t(lang, 'Ultra-fast touch interface for Android phones', 'Interface tactile ultra-rapide sur mobile Android'),
      subtitle: t(lang, 'Download the universal APK directly and sync your playlists in one tap.', 'Téléchargez l’APK universel et synchronisez vos playlists en un geste.'),
      primaryMethodLabel: t(lang, 'Direct APK Release', 'Lien APK direct'),
      primaryValue: `v${portalSettings.appVersion}`,
      secondaryMethod: t(lang, 'Supports portrait, landscape fullscreen, and PiP mode.', 'Compatible portrait, plein écran paysage et Picture-in-Picture.'),
    },
    {
      id: 'tablet',
      label: t(lang, 'Tablet', 'Tablette'),
      icon: Tablet,
      headline: t(lang, 'Cinema split-view designed for large tablets', 'Affichage cinéma optimisé pour tablettes grand format'),
      subtitle: t(lang, 'Crisp 4K playback, adaptive typography, and instant cloud settings.', 'Lecture 4K nette, typographie adaptative et synchronisation cloud instantanée.'),
      primaryMethodLabel: t(lang, 'Direct APK Release', 'Lien APK direct'),
      primaryValue: `v${portalSettings.appVersion}`,
      secondaryMethod: t(lang, 'Works on Galaxy Tab, Xiaomi Pad, Lenovo Tab, and Pixel Tablet.', 'Compatible Galaxy Tab, Xiaomi Pad, Lenovo Tab et Pixel Tablet.'),
    },
  ];

  const currentDevice = deviceTabs.find((d) => d.id === activeDeviceTab) || deviceTabs[0];

  const faqItems = [
    {
      q: t(lang, 'How does the 7-day free trial work?', 'Comment fonctionne l’essai gratuit de 7 jours ?'),
      a: t(
        lang,
        'Install Diamond+ on your device to unlock 7 full days of testing with zero card required before choosing a license.',
        'Installez Diamond+ sur votre appareil pour tester l’ensemble du lecteur pendant 7 jours sans carte bancaire avant toute activation.'
      ),
    },
    {
      q: t(lang, 'Does Diamond+ include playlists or media content?', 'Diamond+ inclut-il des playlists ou du contenu ?'),
      a: t(
        lang,
        'No. Diamond+ is strictly a blank software media player. You import and manage your own personal playlists.',
        'Non. Diamond+ est strictement un lecteur multimédia logiciel vide. Vous ajoutez uniquement vos propres playlists personnelles.'
      ),
    },
    {
      q: t(lang, 'Can I transfer my license to a new device?', 'Puis-je transférer ma licence vers un autre appareil ?'),
      a: t(
        lang,
        'Yes. If you replace your TV or Android box, contact our support team with your old and new MAC addresses for a quick transfer.',
        'Oui. En cas de changement d’appareil, notre support transfère rapidement votre licence active vers votre nouvelle adresse MAC.'
      ),
    },
    {
      q: t(lang, 'Which devices are supported?', 'Quels appareils sont compatibles ?'),
      a: t(
        lang,
        'Android TV, Google TV, Amazon Fire TV, Nvidia Shield, Android smartphones, and tablets.',
        'Android TV, Google TV, Amazon Fire TV, Nvidia Shield, smartphones et tablettes Android.'
      ),
    },
    {
      q: t(lang, 'How fast is technical support?', 'Comment joindre le support technique ?'),
      a: t(
        lang,
        'Reach our support team via the Support page or email — guaranteed reply within 24 hours.',
        'Contactez notre équipe depuis la page Support ou par email — réponse garantie sous 24 heures.'
      ),
    },
  ];

  const handleCopyDownloaderCode = () => {
    if (navigator.clipboard) {
      void navigator.clipboard.writeText(portalSettings.downloaderCode);
    }
    setCopiedCode(true);
    window.setTimeout(() => setCopiedCode(false), 1800);
  };

  const openCheckout = (planId: 'yearly' | 'lifetime') => {
    if (planId === 'yearly') {
      setCheckoutPlan({
        id: 'yearly',
        nameFr: 'Licence Annuelle Diamond+',
        nameEn: 'Diamond+ Annual License',
        price: portalSettings.priceYearlyEur || '4,00 €',
        durationFr: '1 appareil · Validité 12 mois · Licence logicielle',
        durationEn: '1 device · 12 months validity · Software license',
      });
    } else {
      setCheckoutPlan({
        id: 'lifetime',
        nameFr: 'Licence À Vie Diamond+',
        nameEn: 'Diamond+ Lifetime License',
        price: portalSettings.priceLifetimeEur || '10,00 €',
        durationFr: '1 appareil · Activation permanente · Licence logicielle',
        durationEn: '1 device · Permanent activation · Software license',
      });
    }
  };

  return (
    <div className="relative overflow-hidden">
      {/* =================================================================== */}
      {/* 1. HERO SECTION — APPLE TV & LINEAR LUXURY OBSIDIAN / GOLD          */}
      {/* =================================================================== */}
      <section className="relative pt-14 pb-20 sm:pt-20 sm:pb-28">
        {/* Subtle 10% Radial Gold Halo */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute -top-24 left-1/2 -translate-x-1/2 w-[780px] h-[520px] rounded-full blur-3xl"
          style={{
            background: 'radial-gradient(circle, rgba(226,175,59,0.12) 0%, rgba(13,16,23,0) 70%)',
          }}
        />

        <div className="relative max-w-7xl mx-auto px-4 sm:px-6 text-center space-y-8">
          {/* Gold-bordered Minimalist Badge */}
          <motion.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.4 }}
            className="inline-flex items-center gap-2 px-4 py-1.5 rounded-full bg-[#1A1F29]/90 border border-[#E2AF3B]/45 text-xs sm:text-sm font-medium text-[#F8DF8C] tracking-wide"
          >
            <span>
              {t(
                lang,
                'Next-Generation Media Player • 4K UHD',
                'Lecteur Multimédia Nouvelle Génération • 4K UHD'
              )}
            </span>
          </motion.div>

          {/* Single H1 + 1-Line Subtitle */}
          <motion.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.48, delay: 0.06 }}
            className="max-w-4xl mx-auto space-y-5"
          >
            <h1 className="text-4xl sm:text-6xl lg:text-[4.25rem] font-extrabold tracking-tight leading-[1.06] text-white">
              {lang === 'fr' ? (
                <>
                  Votre univers média, fluide sur{' '}
                  <span className="diamond-gold-text">chaque écran.</span>
                </>
              ) : (
                <>
                  Your media universe, fluid on{' '}
                  <span className="diamond-gold-text">every screen.</span>
                </>
              )}
            </h1>
            <p className="text-base sm:text-xl text-[#9BA3B0] max-w-2xl mx-auto font-normal">
              {t(
                lang,
                'An ultra-fast media player for Android TV, Fire TV, Mobile, and Tablet.',
                'Un lecteur ultra-rapide pour Android TV, Fire TV, Mobile et Tablette.'
              )}
            </p>
          </motion.div>

          {/* 2 Clean Hero CTAs */}
          <motion.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.48, delay: 0.12 }}
            className="flex flex-wrap items-center justify-center gap-4 pt-1"
          >
            <a
              href={apkUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center justify-center gap-2.5 px-7 py-3.5 rounded-xl diamond-gradient-cta text-sm sm:text-base font-extrabold whitespace-nowrap cursor-pointer"
            >
              <Download className="w-4 h-4" />
              <span>{t(lang, 'Download App', 'Télécharger l’app')}</span>
            </a>
            <button
              type="button"
              onClick={() => {
                const el = document.getElementById('devices');
                el?.scrollIntoView({ behavior: 'smooth' });
              }}
              className="inline-flex items-center justify-center gap-2 px-7 py-3.5 rounded-xl diamond-gold-outline text-sm sm:text-base font-semibold whitespace-nowrap cursor-pointer"
            >
              <span>{t(lang, '7-Day Free Trial', 'Essai gratuit 7 jours')}</span>
              <ArrowRight className="w-4 h-4 text-[#E2AF3B]" />
            </button>
          </motion.div>

          {/* Animated Luxury TV + Smartphone Mockup Visual */}
          <motion.div
            initial={{ opacity: 0, y: 26 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.65, delay: 0.18, ease: [0.16, 1, 0.3, 1] }}
            className="relative max-w-5xl mx-auto pt-10 sm:pt-14"
          >
            <div className="relative animate-float-slow">
              {/* Smart TV Frame */}
              <div className="relative rounded-2xl sm:rounded-3xl bg-[#1A1F29] p-2 sm:p-3 border border-[#E2AF3B]/30 shadow-[0_32px_90px_-24px_rgba(0,0,0,0.9),0_0_50px_-18px_rgba(226,175,59,0.22)]">
                <div className="rounded-xl sm:rounded-2xl bg-[#0D1017] overflow-hidden border border-[#6E7787]/20">
                  {/* Top Bar inside TV Mockup */}
                  <div className="px-4 sm:px-6 py-3.5 border-b border-[#6E7787]/20 flex items-center justify-between gap-4 bg-[#121620]">
                    <div className="flex items-center gap-2.5">
                      <span className="w-6 h-6 rounded-md overflow-hidden ring-1 ring-[#E2AF3B]/60 bg-[#0D1017]">
                        <img
                          src={DIAMOND_ICON}
                          alt="Diamond+ TV Interface"
                          className="w-full h-full object-cover object-center scale-[1.18]"
                        />
                      </span>
                      <span className="font-display font-extrabold text-sm tracking-tight">
                        <span className="text-white">Diamond</span>
                        <span className="text-[#E2AF3B]">+</span>
                      </span>
                    </div>
                    <div className="hidden sm:flex items-center gap-6 text-xs font-medium text-[#9BA3B0]">
                      <span className="text-[#F8DF8C] font-semibold">
                        {t(lang, 'Home', 'Accueil')}
                      </span>
                      <span>{t(lang, 'Playlists', 'Playlists')}</span>
                      <span>{t(lang, 'EPG Guide', 'Guide EPG')}</span>
                      <span>{t(lang, 'Settings', 'Réglages')}</span>
                    </div>
                    <div className="font-mono text-[11px] text-[#9BA3B0] tabular-nums">
                      4K HDR · 60 FPS
                    </div>
                  </div>

                  {/* Hero Player Stage inside TV Mockup */}
                  <div className="p-5 sm:p-8 grid grid-cols-1 md:grid-cols-12 gap-5 items-center text-left">
                    <div className="md:col-span-7 space-y-4">
                      <div className="text-xs font-semibold text-[#E2AF3B] tracking-wide">
                        {t(lang, 'Hardware Engine · Zero Latency', 'Moteur Matériel · Zéro Latence')}
                      </div>
                      <div className="text-xl sm:text-3xl font-display font-extrabold text-white leading-tight">
                        {t(lang, 'Cinema Clarity. Instant Switching.', 'Clarté Cinéma. Zapping Instantané.')}
                      </div>
                      {/* Playback Progress Bar */}
                      <div className="space-y-2 pt-1">
                        <div className="h-1.5 w-full rounded-full bg-[#1A1F29] overflow-hidden">
                          <motion.div
                            initial={{ width: '28%' }}
                            animate={{ width: ['28%', '74%', '46%'] }}
                            transition={{ duration: 8, repeat: Infinity, ease: 'easeInOut' }}
                            className="h-full rounded-full diamond-gold-gradient"
                          />
                        </div>
                        <div className="flex items-center justify-between text-[11px] font-mono text-[#9BA3B0] tabular-nums">
                          <span>HEVC 10-bit · Dolby Audio</span>
                          <span className="text-[#F8DF8C]">MAC SYNC OK</span>
                        </div>
                      </div>
                    </div>

                    {/* 3 Obsidian/Gold Media Tiles inside TV */}
                    <div className="md:col-span-5 grid grid-cols-3 gap-2.5">
                      {[
                        { label: '4K UHD', icon: Play, active: true },
                        { label: 'EPG', icon: CalendarClock, active: false },
                        { label: 'CLOUD', icon: Cloud, active: false },
                      ].map((tile) => {
                        const TileIcon = tile.icon;
                        return (
                          <div
                            key={tile.label}
                            className={`aspect-[3/4] rounded-xl p-3 flex flex-col justify-between border transition-all ${
                              tile.active
                                ? 'bg-gradient-to-b from-[#E2AF3B]/20 to-[#1A1F29] border-[#E2AF3B]/70 shadow-[0_0_24px_-8px_rgba(226,175,59,0.5)]'
                                : 'bg-[#1A1F29]/90 border-[#6E7787]/25'
                            }`}
                          >
                            <TileIcon
                              className={`w-5 h-5 ${tile.active ? 'text-[#F8DF8C]' : 'text-[#9BA3B0]'}`}
                            />
                            <div className="space-y-1.5">
                              <div className="h-1.5 w-10 rounded-full bg-white/20" />
                              <div className="text-[10px] font-mono font-bold text-white">
                                {tile.label}
                              </div>
                            </div>
                          </div>
                        );
                      })}
                    </div>
                  </div>
                </div>
              </div>

              {/* TV Stand Subtle Base */}
              <div className="mx-auto w-32 sm:w-44 h-1.5 rounded-b-full bg-gradient-to-r from-transparent via-[#E2AF3B]/40 to-transparent" />

              {/* Overlapping Modern Smartphone Mockup (Desktop/Tablet) */}
              <motion.div
                initial={{ opacity: 0, x: 24, y: 12 }}
                animate={{ opacity: 1, x: 0, y: 0 }}
                transition={{ duration: 0.65, delay: 0.35 }}
                className="hidden sm:block absolute -right-2 lg:-right-6 -bottom-6 w-48 lg:w-56 rounded-[1.75rem] bg-[#1A1F29] p-2 border border-[#E2AF3B]/45 shadow-[0_24px_60px_rgba(0,0,0,0.85)]"
              >
                <div className="rounded-[1.35rem] bg-[#0D1017] p-3.5 space-y-3 text-left border border-[#6E7787]/20">
                  <div className="w-12 h-1 rounded-full bg-[#6E7787]/40 mx-auto" />
                  <div className="flex items-center justify-between">
                    <span className="font-display font-extrabold text-xs">
                      <span className="text-white">Diamond</span>
                      <span className="text-[#E2AF3B]">+</span>
                    </span>
                    <span className="text-[10px] font-mono text-[#F8DF8C]">SYNC</span>
                  </div>
                  <div className="h-20 rounded-xl bg-gradient-to-br from-[#E2AF3B]/25 via-[#1A1F29] to-[#0D1017] border border-[#E2AF3B]/40 flex items-center justify-center">
                    <span className="w-9 h-9 rounded-full diamond-gold-gradient flex items-center justify-center shadow-lg">
                      <Play className="w-4 h-4 text-[#0D1017] fill-[#0D1017] ml-0.5" />
                    </span>
                  </div>
                  <div className="space-y-1.5">
                    <div className="h-2 w-24 rounded-full bg-white/80" />
                    <div className="h-1.5 w-16 rounded-full bg-[#9BA3B0]/50" />
                  </div>
                </div>
              </motion.div>
            </div>
          </motion.div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* 2. ANIMATED COMPATIBILITY MARQUEE                                   */}
      {/* =================================================================== */}
      <section
        aria-label={t(lang, 'Supported platforms', 'Appareils compatibles')}
        className="border-y border-[#6E7787]/20 bg-[#1A1F29]/35 py-6 overflow-hidden"
      >
        <div className="animate-diamond-marquee items-center gap-12 sm:gap-16">
          {[...marqueeDevices, ...marqueeDevices, ...marqueeDevices, ...marqueeDevices].map(
            (item, idx) => {
              const IconComp = item.icon;
              return (
                <div
                  key={`${item.label}-${idx}`}
                  className="group inline-flex items-center gap-3 px-4 text-[#9BA3B0] hover:text-[#F8DF8C] transition-colors duration-200 select-none shrink-0"
                >
                  <IconComp className="w-5 h-5 text-[#9BA3B0] group-hover:text-[#E2AF3B] transition-colors" />
                  <span className="text-sm sm:text-base font-display font-semibold tracking-tight whitespace-nowrap">
                    {item.label}
                  </span>
                </div>
              );
            }
          )}
        </div>
      </section>

      {/* =================================================================== */}
      {/* 3. INTERACTIVE APP SHOWCASE SLIDER (4 KEY SCREENS)                  */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-20 sm:py-28">
        <motion.div
          {...fadeUpViewport}
          className="flex flex-col sm:flex-row sm:items-end justify-between gap-6 mb-10"
        >
          <div className="space-y-2">
            <h2 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white">
              {t(lang, 'Designed for every screen.', 'Pensé pour chaque écran.')}
            </h2>
            <p className="text-base text-[#9BA3B0]">
              {t(
                lang,
                'Precision interface crafted for speed and clarity.',
                'Une interface taillée pour la vitesse et la lisibilité.'
              )}
            </p>
          </div>

          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={() =>
                setActiveSlide((prev) => (prev - 1 + showcaseSlides.length) % showcaseSlides.length)
              }
              aria-label={t(lang, 'Previous screen', 'Écran précédent')}
              className="w-11 h-11 rounded-xl bg-[#1A1F29] border border-[#E2AF3B]/35 hover:border-[#F8DF8C] text-[#F8DF8C] flex items-center justify-center transition-all cursor-pointer"
            >
              <ChevronLeft className="w-5 h-5" />
            </button>
            <button
              type="button"
              onClick={() => setActiveSlide((prev) => (prev + 1) % showcaseSlides.length)}
              aria-label={t(lang, 'Next screen', 'Écran suivant')}
              className="w-11 h-11 rounded-xl bg-[#1A1F29] border border-[#E2AF3B]/35 hover:border-[#F8DF8C] text-[#F8DF8C] flex items-center justify-center transition-all cursor-pointer"
            >
              <ChevronRight className="w-5 h-5" />
            </button>
          </div>
        </motion.div>

        <div
          onMouseEnter={() => setSliderPaused(true)}
          onMouseLeave={() => setSliderPaused(false)}
          className="rounded-3xl diamond-glass p-6 sm:p-10 relative overflow-hidden"
        >
          <AnimatePresence mode="wait">
            <motion.div
              key={showcaseSlides[activeSlide].id}
              initial={{ opacity: 0, x: 18 }}
              animate={{ opacity: 1, x: 0 }}
              exit={{ opacity: 0, x: -18 }}
              transition={{ duration: 0.3, ease: [0.16, 1, 0.3, 1] }}
              className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center"
            >
              {/* Slide Copy: Strictly 1 short title + 3 concise labels */}
              <div className="lg:col-span-5 space-y-6">
                <div className="font-mono text-xs font-bold text-[#E2AF3B] tabular-nums">
                  0{activeSlide + 1} / 0{showcaseSlides.length}
                </div>
                <h3 className="text-2xl sm:text-4xl font-extrabold text-white tracking-tight">
                  {showcaseSlides[activeSlide].title}
                </h3>
                <ul className="space-y-3">
                  {showcaseSlides[activeSlide].tags.map((tag) => (
                    <li
                      key={tag}
                      className="flex items-center gap-3 text-sm sm:text-base font-medium text-[#9BA3B0]"
                    >
                      <span className="w-5 h-5 rounded-md bg-[#E2AF3B]/15 border border-[#E2AF3B]/45 flex items-center justify-center shrink-0">
                        <Check className="w-3.5 h-3.5 text-[#F8DF8C]" />
                      </span>
                      <span className="text-white/95">{tag}</span>
                    </li>
                  ))}
                </ul>
              </div>

              {/* Bespoke Animated UI Mockup per Slide */}
              <div className="lg:col-span-7">
                <div className="aspect-[16/10] rounded-2xl bg-[#0D1017] border border-[#E2AF3B]/30 p-5 sm:p-6 flex flex-col justify-between relative overflow-hidden">
                  <div
                    aria-hidden="true"
                    className="absolute -right-12 -top-12 w-56 h-56 rounded-full blur-3xl pointer-events-none"
                    style={{
                      background:
                        'radial-gradient(circle, rgba(226,175,59,0.18) 0%, transparent 70%)',
                    }}
                  />

                  {activeSlide === 0 && (
                    <>
                      <div className="flex items-center justify-between">
                        <span className="font-display font-extrabold text-sm">
                          <span className="text-white">Diamond</span>
                          <span className="text-[#E2AF3B]">+</span>
                        </span>
                        <span className="text-[11px] font-mono text-[#9BA3B0]">
                          21:45 · 4K UHD
                        </span>
                      </div>
                      <div className="grid grid-cols-3 gap-3 my-auto py-4">
                        {['LIVE', 'VOD', 'EPG'].map((label, i) => (
                          <div
                            key={label}
                            className={`h-28 sm:h-36 rounded-xl p-4 flex flex-col justify-end border ${
                              i === 0
                                ? 'bg-gradient-to-tr from-[#E2AF3B]/25 to-[#1A1F29] border-[#E2AF3B]'
                                : 'bg-[#1A1F29] border-[#6E7787]/25'
                            }`}
                          >
                            <div className="text-xs font-mono font-bold text-white">{label}</div>
                          </div>
                        ))}
                      </div>
                      <div className="h-1.5 w-32 rounded-full diamond-gold-gradient" />
                    </>
                  )}

                  {activeSlide === 1 && (
                    <>
                      <div className="flex items-center justify-between text-xs font-mono text-[#9BA3B0]">
                        <span className="text-[#F8DF8C]">MEDIA3 HARDWARE ENGINE</span>
                        <span>3840×2160 · HDR10</span>
                      </div>
                      <div className="my-auto flex items-center justify-center">
                        <div className="w-16 h-16 rounded-full diamond-gold-gradient flex items-center justify-center shadow-[0_0_40px_rgba(226,175,59,0.45)]">
                          <Play className="w-7 h-7 text-[#0D1017] fill-[#0D1017] ml-1" />
                        </div>
                      </div>
                      <div className="space-y-2.5">
                        <div className="h-1.5 w-full rounded-full bg-[#1A1F29] overflow-hidden">
                          <div className="h-full w-2/3 rounded-full diamond-gold-gradient" />
                        </div>
                        <div className="flex items-center justify-between text-[11px] font-mono text-[#9BA3B0]">
                          <span className="inline-flex items-center gap-1.5">
                            <Volume2 className="w-3.5 h-3.5 text-[#E2AF3B]" /> Multi-Audio
                          </span>
                          <span>CC · Subtitles · 0.8s buffer</span>
                        </div>
                      </div>
                    </>
                  )}

                  {activeSlide === 2 && (
                    <>
                      <div className="flex items-center justify-between text-xs font-mono">
                        <span className="text-[#F8DF8C] font-bold">XMLTV GUIDE</span>
                        <span className="text-[#9BA3B0]">LIVE TIMELINE</span>
                      </div>
                      <div className="space-y-2.5 my-auto py-3">
                        {[
                          { slot: '20:00', pct: '82%', active: true },
                          { slot: '21:30', pct: '55%', active: false },
                          { slot: '22:45', pct: '38%', active: false },
                        ].map((row) => (
                          <div
                            key={row.slot}
                            className={`rounded-xl p-3 border flex items-center gap-4 ${
                              row.active
                                ? 'bg-[#E2AF3B]/12 border-[#E2AF3B]/60'
                                : 'bg-[#1A1F29]/90 border-[#6E7787]/20'
                            }`}
                          >
                            <span className="font-mono text-xs text-[#F8DF8C] tabular-nums">
                              {row.slot}
                            </span>
                            <div className="flex-1 h-2 rounded-full bg-[#0D1017] overflow-hidden">
                              <div
                                className={`h-full rounded-full ${
                                  row.active ? 'diamond-gold-gradient' : 'bg-[#6E7787]/45'
                                }`}
                                style={{ width: row.pct }}
                              />
                            </div>
                          </div>
                        ))}
                      </div>
                      <div className="text-[11px] font-mono text-[#9BA3B0]">
                        Auto-Refresh · Timezone Offset
                      </div>
                    </>
                  )}

                  {activeSlide === 3 && (
                    <>
                      <div className="flex items-center justify-between text-xs font-mono">
                        <span className="text-[#F8DF8C] font-bold">CLOUD MAC SYNC</span>
                        <span className="text-[#9BA3B0]">PIN PROTECTED</span>
                      </div>
                      <div className="grid grid-cols-2 gap-3 my-auto py-3">
                        {[
                          { title: 'Salon TV', code: '00:1A:79:••:••' },
                          { title: 'Mobile', code: 'SYNCED' },
                        ].map((card, i) => (
                          <div
                            key={card.title}
                            className={`rounded-xl p-4 border space-y-2 ${
                              i === 0
                                ? 'bg-[#E2AF3B]/12 border-[#E2AF3B]/65'
                                : 'bg-[#1A1F29] border-[#6E7787]/25'
                            }`}
                          >
                            <Users className="w-5 h-5 text-[#F8DF8C]" />
                            <div className="text-sm font-bold text-white">{card.title}</div>
                            <div className="text-[11px] font-mono text-[#9BA3B0] tabular-nums">
                              {card.code}
                            </div>
                          </div>
                        ))}
                      </div>
                      <div className="text-[11px] font-mono text-[#9BA3B0]">
                        M3U · Xtream Codes API · Multi-Profiles
                      </div>
                    </>
                  )}
                </div>
              </div>
            </motion.div>
          </AnimatePresence>

          {/* Animated Slide Indicators */}
          <div className="flex items-center justify-center gap-2.5 pt-8">
            {showcaseSlides.map((slide, idx) => (
              <button
                key={slide.id}
                type="button"
                onClick={() => setActiveSlide(idx)}
                aria-label={slide.title}
                className="h-2 rounded-full transition-all duration-300 cursor-pointer"
                style={{
                  width: activeSlide === idx ? '36px' : '10px',
                  background:
                    activeSlide === idx
                      ? 'linear-gradient(135deg, #F8DF8C 0%, #E2AF3B 50%, #B78322 100%)'
                      : 'rgba(155, 163, 176, 0.3)',
                }}
              />
            ))}
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* 4. ASYMMETRIC ANIMATED BENTO GRID (#features)                       */}
      {/* =================================================================== */}
      <section id="features" className="max-w-7xl mx-auto px-4 sm:px-6 py-20 sm:py-28 scroll-mt-24">
        <motion.div {...fadeUpViewport} className="max-w-2xl space-y-3 mb-12">
          <h2 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white">
            {t(lang, 'Built for pure performance.', 'Conçu pour la performance pure.')}
          </h2>
          <p className="text-base text-[#9BA3B0]">
            {t(
              lang,
              'Every feature engineered for effortless media playback.',
              'Chaque option optimisée pour une lecture multimédia sans friction.'
            )}
          </p>
        </motion.div>

        <div className="grid grid-cols-1 md:grid-cols-12 gap-5">
          {[
            {
              span: 'md:col-span-7',
              icon: Cpu,
              title: t(lang, 'Zero-latency 4K / HDR playback engine', 'Moteur de lecture 4K / HDR sans latence'),
              desc: t(
                lang,
                'Hardware-accelerated Media3 decoding for razor-sharp 4K UHD streams.',
                'Décodage matériel accéléré pour une lecture 4K UHD instantanée.'
              ),
            },
            {
              span: 'md:col-span-5',
              icon: Cloud,
              title: t(lang, 'Instant Cloud Sync', 'Synchronisation Cloud instantanée'),
              desc: t(
                lang,
                'Pair once via MAC Address & Device Key and update remotely.',
                'Synchronisez à distance avec votre Adresse MAC et Device Key.'
              ),
            },
            {
              span: 'md:col-span-5',
              icon: FileCode2,
              title: t(lang, 'Full M3U & Xtream Codes API support', 'Support complet M3U & Xtream Codes API'),
              desc: t(
                lang,
                'Import personal playlists effortlessly with automatic structure sorting.',
                'Importez vos playlists personnelles avec organisation automatique.'
              ),
            },
            {
              span: 'md:col-span-7',
              icon: Layers,
              title: t(lang, 'Multi-device UI & TV remote control', 'Interface multi-appareils & télécommande TV'),
              desc: t(
                lang,
                'Native D-Pad focus on living-room TVs and responsive touch on mobile.',
                'Navigation D-Pad fluide sur TV et gestes tactiles précis sur mobile.'
              ),
            },
            {
              span: 'md:col-span-6',
              icon: CalendarClock,
              title: t(lang, 'Smart EPG guide & live event tracking', 'Guide TV intelligent (EPG) & événements en direct'),
              desc: t(
                lang,
                'Clear XMLTV schedules with instant timezone calibration.',
                'Grilles XMLTV claires avec ajustement instantané du fuseau horaire.'
              ),
            },
            {
              span: 'md:col-span-6',
              icon: SlidersHorizontal,
              title: t(lang, 'Parental lock, favorites & tracks', 'Contrôle parental, favoris & pistes audio/sous-titres'),
              desc: t(
                lang,
                '4-digit PIN protection, custom lists, and live audio/subtitle switching.',
                'Code PIN 4 chiffres, favoris et sélection des pistes audio et sous-titres.'
              ),
            },
          ].map((item, idx) => {
            const IconComp = item.icon;
            return (
              <motion.article
                key={item.title}
                initial={{ opacity: 0, y: 18 }}
                whileInView={{ opacity: 1, y: 0 }}
                viewport={{ once: true, amount: 0.2 }}
                transition={{ duration: 0.42, delay: idx * 0.05 }}
                className={`${item.span} rounded-2xl diamond-glass p-7 sm:p-8 card-interactive flex flex-col justify-between gap-6`}
              >
                <div className="w-11 h-11 rounded-xl bg-[#0D1017] border border-[#E2AF3B]/35 flex items-center justify-center text-[#F8DF8C]">
                  <IconComp className="w-5 h-5" />
                </div>
                <div className="space-y-2">
                  <h3 className="text-lg sm:text-xl font-bold text-white tracking-tight">
                    {item.title}
                  </h3>
                  <p className="text-sm text-[#9BA3B0] leading-relaxed">{item.desc}</p>
                </div>
              </motion.article>
            );
          })}
        </div>
      </section>

      {/* =================================================================== */}
      {/* 5. INTERACTIVE "COMPATIBLE PARTOUT" DEVICE TABS (#devices)          */}
      {/* =================================================================== */}
      <section id="devices" className="max-w-7xl mx-auto px-4 sm:px-6 py-20 sm:py-28 scroll-mt-24">
        <motion.div {...fadeUpViewport} className="text-center max-w-2xl mx-auto space-y-3 mb-12">
          <h2 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white">
            {t(lang, 'Compatible everywhere.', 'Compatible partout.')}
          </h2>
          <p className="text-base text-[#9BA3B0]">
            {t(
              lang,
              'Choose your device for instant installation.',
              'Sélectionnez votre appareil pour une installation rapide.'
            )}
          </p>
        </motion.div>

        {/* Gold-Underlined Interactive Tabs */}
        <div
          role="tablist"
          aria-label={t(lang, 'Device installation tabs', 'Onglets d’installation par appareil')}
          className="flex flex-wrap items-center justify-center gap-2 sm:gap-6 border-b border-[#6E7787]/25 mb-8"
        >
          {deviceTabs.map((tab) => {
            const TabIcon = tab.icon;
            const active = activeDeviceTab === tab.id;
            return (
              <button
                key={tab.id}
                role="tab"
                type="button"
                aria-selected={active}
                onClick={() => setActiveDeviceTab(tab.id)}
                className={`relative pb-4 px-3 sm:px-4 inline-flex items-center gap-2 text-sm sm:text-base font-semibold transition-colors whitespace-nowrap cursor-pointer ${
                  active ? 'text-white' : 'text-[#9BA3B0] hover:text-white'
                }`}
              >
                <TabIcon className={`w-4 h-4 ${active ? 'text-[#E2AF3B]' : 'text-[#9BA3B0]'}`} />
                <span>{tab.label}</span>
                {active && (
                  <motion.span
                    layoutId="diamondDeviceTabUnderline"
                    className="absolute bottom-0 left-0 right-0 h-0.5 diamond-gold-gradient"
                  />
                )}
              </button>
            );
          })}
        </div>

        {/* Dynamic Installation Panel */}
        <AnimatePresence mode="wait">
          <motion.div
            key={currentDevice.id}
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -12 }}
            transition={{ duration: 0.25 }}
            className="rounded-3xl diamond-glass p-7 sm:p-10 grid grid-cols-1 lg:grid-cols-12 gap-8 items-center"
          >
            <div className="lg:col-span-7 space-y-4">
              <h3 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
                {currentDevice.headline}
              </h3>
              <p className="text-sm sm:text-base text-[#9BA3B0]">{currentDevice.subtitle}</p>
              <p className="text-xs sm:text-sm text-[#9BA3B0]/85">{currentDevice.secondaryMethod}</p>
              <div className="flex flex-wrap items-center gap-3 pt-2">
                <a
                  href={apkUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-2 px-6 py-3 rounded-xl diamond-gradient-cta text-sm font-extrabold whitespace-nowrap cursor-pointer"
                >
                  <Download className="w-4 h-4" />
                  <span>{t(lang, 'Download APK', 'Télécharger l’APK')}</span>
                </a>
                <button
                  type="button"
                  onClick={() => onNavigate('portal')}
                  className="inline-flex items-center gap-2 px-6 py-3 rounded-xl diamond-gold-outline text-sm font-semibold whitespace-nowrap cursor-pointer"
                >
                  <span>{t(lang, 'Manage Playlist', 'Gérer Playlist')}</span>
                  <ArrowRight className="w-4 h-4 text-[#E2AF3B]" />
                </button>
              </div>
            </div>

            <div className="lg:col-span-5 rounded-2xl bg-[#0D1017] border border-[#E2AF3B]/35 p-6 space-y-4">
              <div className="text-xs font-semibold text-[#9BA3B0]">
                {currentDevice.primaryMethodLabel}
              </div>
              <div className="flex items-center justify-between gap-3">
                <span className="text-3xl sm:text-4xl font-mono font-extrabold diamond-gold-text tabular-nums">
                  {currentDevice.primaryValue}
                </span>
                {(currentDevice.id === 'android_tv' || currentDevice.id === 'fire_tv') && (
                  <button
                    type="button"
                    onClick={handleCopyDownloaderCode}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#1A1F29] border border-[#E2AF3B]/35 hover:border-[#F8DF8C] text-xs font-semibold text-[#F8DF8C] transition-colors cursor-pointer"
                  >
                    {copiedCode ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                    <span>{copiedCode ? t(lang, 'Copied', 'Copié') : t(lang, 'Copy', 'Copier')}</span>
                  </button>
                )}
              </div>
              <div className="pt-2 border-t border-[#6E7787]/20 flex items-center justify-between text-xs text-[#9BA3B0]">
                <span>{t(lang, 'Universal Build', 'Version universelle')}</span>
                <span className="font-mono text-white">APK v{portalSettings.appVersion}</span>
              </div>
            </div>
          </motion.div>
        </AnimatePresence>
      </section>

      {/* =================================================================== */}
      {/* 6. HOW IT WORKS — 3 ANIMATED STEPS WITH GIANT GOLD NUMBERS          */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-20 sm:py-28">
        <motion.div {...fadeUpViewport} className="text-center max-w-2xl mx-auto space-y-3 mb-14">
          <h2 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white">
            {t(lang, 'Ready in 3 steps.', 'Prêt en 3 étapes.')}
          </h2>
          <p className="text-base text-[#9BA3B0]">
            {t(
              lang,
              'Install, pair, and play your personal playlists seamlessly.',
              'Installez, associez et lancez vos playlists personnelles en quelques secondes.'
            )}
          </p>
        </motion.div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          {[
            {
              num: '01',
              title: t(lang, 'Install Diamond+', 'Téléchargez Diamond+'),
              desc: t(
                lang,
                'Download Diamond+ on your TV, Fire Stick, phone, or tablet.',
                'Téléchargez Diamond+ sur votre appareil.'
              ),
            },
            {
              num: '02',
              title: t(lang, 'Get MAC & Device Key', 'Récupérez MAC & Device Key'),
              desc: t(
                lang,
                'Find your unique MAC address and 6-digit Device Key on launch.',
                'Récupérez votre adresse MAC et votre Device Key.'
              ),
            },
            {
              num: '03',
              title: t(lang, 'Sync & Enjoy', 'Synchronisez en ligne'),
              desc: t(
                lang,
                'Sync your personal playlist online and enjoy smooth 4K playback.',
                'Synchronisez votre playlist personnelle en ligne et profitez.'
              ),
            },
          ].map((step, idx) => (
            <motion.div
              key={step.num}
              initial={{ opacity: 0, y: 20 }}
              whileInView={{ opacity: 1, y: 0 }}
              viewport={{ once: true, amount: 0.25 }}
              transition={{ duration: 0.45, delay: idx * 0.1 }}
              className="rounded-2xl diamond-glass p-8 space-y-5 card-interactive"
            >
              <div className="text-5xl sm:text-6xl font-display font-extrabold diamond-gold-text tabular-nums leading-none">
                {step.num}
              </div>
              <div className="space-y-2">
                <h3 className="text-xl font-bold text-white">{step.title}</h3>
                <p className="text-sm text-[#9BA3B0] leading-relaxed">{step.desc}</p>
              </div>
            </motion.div>
          ))}
        </div>
      </section>

      {/* =================================================================== */}
      {/* 7. TRANSPARENT PRICING (#pricing — STRIPE & PAYPAL OPTIMIZED)       */}
      {/* =================================================================== */}
      <section id="pricing" className="max-w-7xl mx-auto px-4 sm:px-6 py-20 sm:py-28 scroll-mt-24">
        <motion.div {...fadeUpViewport} className="text-center max-w-2xl mx-auto space-y-3 mb-14">
          <h2 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white">
            {t(lang, 'Simple, transparent licensing.', 'Tarifs clairs et transparents.')}
          </h2>
          <p className="text-sm sm:text-base text-[#F8DF8C] font-medium">
            {t(
              lang,
              'One-time secure payment • Software license only',
              'Paiement unique sécurisé • Licence logicielle uniquement'
            )}
          </p>
        </motion.div>

        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-stretch">
          {/* Plan 1: Free 7-Day Trial */}
          <motion.div
            {...fadeUpViewport}
            className="rounded-2xl diamond-glass p-8 flex flex-col justify-between gap-8 card-interactive"
          >
            <div className="space-y-5">
              <div className="text-sm font-semibold text-[#9BA3B0]">
                {t(lang, 'Free Trial (7 Days)', 'Essai Gratuit (7 jours)')}
              </div>
              <div className="text-4xl sm:text-5xl font-display font-extrabold text-white tabular-nums">
                0 €
              </div>
              <p className="text-sm text-[#9BA3B0]">
                {t(
                  lang,
                  'Test every player feature on your screen before purchasing.',
                  'Testez toutes les fonctions du lecteur avant tout achat.'
                )}
              </p>
              <ul className="space-y-3 pt-2 text-sm text-white/90">
                {[
                  t(lang, 'Full 4K / HDR playback engine', 'Moteur de lecture 4K / HDR complet'),
                  t(lang, 'Cloud MAC & Device Key sync', 'Synchronisation Cloud MAC & Key'),
                  t(lang, 'No credit card required', 'Aucune carte bancaire requise'),
                ].map((f) => (
                  <li key={f} className="flex items-center gap-2.5">
                    <Check className="w-4 h-4 text-[#E2AF3B] shrink-0" />
                    <span>{f}</span>
                  </li>
                ))}
              </ul>
            </div>

            <a
              href={apkUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="w-full py-3.5 px-5 rounded-xl diamond-gold-outline text-sm font-bold text-center cursor-pointer"
            >
              {t(lang, 'Start 7-Day Trial', 'Démarrer l’essai gratuit')}
            </a>
          </motion.div>

          {/* Plan 2: Annual License */}
          <motion.div
            {...fadeUpViewport}
            className="rounded-2xl diamond-glass p-8 flex flex-col justify-between gap-8 card-interactive"
          >
            <div className="space-y-5">
              <div className="text-sm font-semibold text-[#9BA3B0]">
                {t(lang, 'Annual License', 'Licence Annuelle')}
              </div>
              <div className="flex items-baseline gap-2">
                <span className="text-4xl sm:text-5xl font-display font-extrabold text-white tabular-nums">
                  {portalSettings.priceYearlyEur || '4,00 €'}
                </span>
                <span className="text-sm text-[#9BA3B0]">/ {t(lang, 'year', 'an')}</span>
              </div>
              <p className="text-sm text-[#9BA3B0]">
                {t(
                  lang,
                  'One-time payment for 12 months of uninterrupted software access.',
                  'Paiement unique pour 12 mois de licence logicielle.'
                )}
              </p>
              <ul className="space-y-3 pt-2 text-sm text-white/90">
                {[
                  t(lang, '1 device activation (MAC)', 'Activation pour 1 appareil (MAC)'),
                  t(lang, 'Unlimited playlist updates', 'Mises à jour playlist illimitées'),
                  t(lang, 'Free app updates & support', 'Mises à jour et support inclus'),
                ].map((f) => (
                  <li key={f} className="flex items-center gap-2.5">
                    <Check className="w-4 h-4 text-[#E2AF3B] shrink-0" />
                    <span>{f}</span>
                  </li>
                ))}
              </ul>
            </div>

            <button
              type="button"
              onClick={() => openCheckout('yearly')}
              className="w-full py-3.5 px-5 rounded-xl diamond-gold-outline text-sm font-bold cursor-pointer"
            >
              {t(lang, 'Activate Annual License', 'Activer la licence annuelle')}
            </button>
          </motion.div>

          {/* Plan 3: Lifetime License (Popular Highlighted with Metallic Gold Border) */}
          <motion.div
            {...fadeUpViewport}
            className="relative rounded-2xl p-[1.5px] diamond-gold-gradient shadow-[0_24px_60px_-20px_rgba(226,175,59,0.35)]"
          >
            <div className="h-full rounded-[15px] bg-[#1A1F29] p-8 flex flex-col justify-between gap-8">
              <div className="space-y-5">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-semibold text-[#F8DF8C]">
                    {t(lang, 'Lifetime License', 'Licence À Vie')}
                  </span>
                  <span className="px-3 py-1 rounded-full diamond-gold-gradient text-[#0D1017] text-[11px] font-extrabold tracking-wide">
                    {t(lang, 'Popular', 'Populaire')}
                  </span>
                </div>
                <div className="flex items-baseline gap-2">
                  <span className="text-4xl sm:text-5xl font-display font-extrabold diamond-gold-text tabular-nums">
                    {portalSettings.priceLifetimeEur || '10,00 €'}
                  </span>
                  <span className="text-sm text-[#9BA3B0]">
                    / {t(lang, 'once', 'à vie')}
                  </span>
                </div>
                <p className="text-sm text-[#9BA3B0]">
                  {t(
                    lang,
                    'Pay once, unlock Diamond+ permanently with zero renewal.',
                    'Payez une seule fois, profitez de Diamond+ définitivement.'
                  )}
                </p>
                <ul className="space-y-3 pt-2 text-sm text-white">
                  {[
                    t(lang, 'Permanent single-device license', 'Licence permanente (1 appareil)'),
                    t(lang, 'All future 4K & UI upgrades', 'Toutes les futures mises à jour'),
                    t(lang, 'Priority MAC transfer support', 'Support prioritaire transfert MAC'),
                  ].map((f) => (
                    <li key={f} className="flex items-center gap-2.5">
                      <Check className="w-4 h-4 text-[#F8DF8C] shrink-0" />
                      <span>{f}</span>
                    </li>
                  ))}
                </ul>
              </div>

              <button
                type="button"
                onClick={() => openCheckout('lifetime')}
                className="w-full py-3.5 px-5 rounded-xl diamond-gradient-cta text-sm font-extrabold cursor-pointer"
              >
                {t(lang, 'Activate Lifetime License', 'Activer la licence À Vie')}
              </button>
            </div>
          </motion.div>
        </div>

        {/* Software-Only Compliance Note */}
        <div className="mt-8 flex items-center justify-center gap-2 text-xs sm:text-sm text-[#9BA3B0] text-center">
          <Shield className="w-4 h-4 text-[#E2AF3B] shrink-0" />
          <span>
            {t(
              lang,
              'Software license only — Diamond+ does not provide any media content, streams, or playlists.',
              'Licence logicielle uniquement — Diamond+ ne fournit aucun contenu, flux ou playlist.'
            )}
          </span>
        </div>
      </section>

      {/* =================================================================== */}
      {/* 8. FAQ ACCORDION (#faq — 5 REASSURING Q&As + ROTATING GOLD "+")     */}
      {/* =================================================================== */}
      <section id="faq" className="max-w-4xl mx-auto px-4 sm:px-6 py-20 sm:py-28 scroll-mt-24">
        <motion.div {...fadeUpViewport} className="text-center space-y-3 mb-12">
          <h2 className="text-3xl sm:text-5xl font-extrabold tracking-tight text-white">
            {t(lang, 'Frequently asked questions.', 'Questions fréquentes.')}
          </h2>
          <p className="text-base text-[#9BA3B0]">
            {t(lang, 'Clear answers before you activate.', 'Des réponses claires avant activation.')}
          </p>
        </motion.div>

        <div className="space-y-3">
          {faqItems.map((item, idx) => {
            const isOpen = openFaqIndex === idx;
            return (
              <div
                key={item.q}
                className={`rounded-2xl diamond-glass overflow-hidden transition-colors ${
                  isOpen ? 'border-[#E2AF3B]/50' : ''
                }`}
              >
                <button
                  type="button"
                  aria-expanded={isOpen}
                  onClick={() => setOpenFaqIndex(isOpen ? null : idx)}
                  className="w-full px-6 py-5 flex items-center justify-between gap-4 text-left cursor-pointer"
                >
                  <span className="text-base sm:text-lg font-bold text-white">{item.q}</span>
                  <motion.span
                    animate={{ rotate: isOpen ? 45 : 0 }}
                    transition={{ duration: 0.2 }}
                    className="w-8 h-8 rounded-lg bg-[#0D1017] border border-[#E2AF3B]/35 flex items-center justify-center text-[#F8DF8C] shrink-0"
                  >
                    <Plus className="w-4 h-4" />
                  </motion.span>
                </button>
                <AnimatePresence initial={false}>
                  {isOpen && (
                    <motion.div
                      initial={{ height: 0, opacity: 0 }}
                      animate={{ height: 'auto', opacity: 1 }}
                      exit={{ height: 0, opacity: 0 }}
                      transition={{ duration: 0.24, ease: [0.16, 1, 0.3, 1] }}
                      className="overflow-hidden"
                    >
                      <div className="px-6 pb-5 text-sm sm:text-base text-[#9BA3B0] leading-relaxed border-t border-[#6E7787]/15 pt-4">
                        {item.a}
                      </div>
                    </motion.div>
                  )}
                </AnimatePresence>
              </div>
            );
          })}
        </div>
      </section>

      {/* Stripe / PayPal / WhatsApp Compliant Checkout Modal */}
      <CheckoutModal
        open={Boolean(checkoutPlan)}
        plan={checkoutPlan}
        lang={lang}
        portalSettings={portalSettings}
        onClose={() => setCheckoutPlan(null)}
        onNavigate={onNavigate}
      />
    </div>
  );
};

import React, { useState } from 'react';
import {
  ArrowRight,
  Check,
  ChevronDown,
  Copy,
  Download,
  ExternalLink,
  MessageCircle,
  Play,
  ShieldAlert,
  Smartphone,
  Tv,
} from 'lucide-react';
import { DOWNLOADER_CODE, type AppSection } from '../types/diamond';

interface LandingPageProps {
  onNavigate: (section: AppSection) => void;
}

const HERO_IMAGE = '/src/assets/images/hero_tv_livingroom_1796066861848.jpg';
const CINEMA_IMAGE = '/src/assets/images/vod_cinema_backdrop_1796066862767.jpg';
const HARDWARE_IMAGE = '/src/assets/images/android_tv_hardware_1796066864134.jpg';

const COMPATIBLE_DEVICES = [
  { name: 'Android TV', detail: 'Android 7.0+ · Navigation D-Pad' },
  { name: 'Google TV', detail: 'Chromecast & Sony / TCL / Philips' },
  { name: 'Android Mobile & Tablette', detail: 'Interface tactile adaptative' },
  { name: 'Amazon Fire Stick', detail: 'Fire OS · Installation via Downloader' },
  { name: 'Nvidia Shield TV', detail: 'Décodage matériel 4K HDR 60fps' },
];

const CORE_CAPABILITIES = [
  {
    index: '01.',
    title: 'Moteur 4K / 60fps sans latence',
    description:
      'Basé sur AndroidX Media3 (ExoPlayer) avec bascule instantanée entre décodage matériel et logiciel pour une lecture fluide en HLS (.m3u8), MPEG-TS (.ts), MP4 et MKV.',
    span: 'lg:col-span-2',
  },
  {
    index: '02.',
    title: 'Support M3U / M3U8 & Xtream Codes API',
    description:
      'Ajoutez un nombre illimité de listes de lecture depuis le portail web à l’aide de votre adresse MAC et de votre Device Key. Synchronisation instantanée sur votre téléviseur.',
    span: 'lg:col-span-1',
  },
  {
    index: '03.',
    title: 'Guide TV EPG intégré',
    description:
      'Affichage des programmes en cours et à venir en temps réel directement à côté de la fenêtre de prévisualisation Live TV, avec prise en charge XMLTV et Xtream EPG.',
    span: 'lg:col-span-1',
  },
  {
    index: '04.',
    title: 'Contrôle parental par code PIN',
    description:
      'Verrouillez des playlists entières ou des catégories sensibles par code PIN à 4 chiffres, réinitialisable à tout moment depuis le portail web client.',
    span: 'lg:col-span-1',
  },
  {
    index: '05.',
    title: 'Multi-langues et sous-titres natifs',
    description:
      'Interface disponible en Français, Anglais, Arabe et Espagnol. Sélection en direct des pistes audio multiples et sous-titres intégrés depuis le lecteur plein écran.',
    span: 'lg:col-span-1',
  },
];

const FAQ_ITEMS = [
  {
    question: 'Diamond+ inclut-il des chaînes TV ou des abonnements ?',
    answer:
      'Non. Diamond+ est exclusivement un lecteur multimédia (Media Player) vide. Nous ne fournissons, ne vendons et n’hébergeons aucune chaîne, playlist M3U, film ou flux vidéo. Vous devez ajouter vos propres sources légales.',
  },
  {
    question: 'Comment trouver mon Adresse MAC et ma Device Key ?',
    answer:
      'Ouvrez l’application Diamond+ sur votre téléviseur ou boîtier Android TV. Votre Adresse MAC virtuelle (format XX:XX:XX:XX:XX:XX) et votre Device Key à 6 chiffres s’affichent directement sur l’écran d’accueil et dans Paramètres.',
  },
  {
    question: 'Comment fonctionne l’essai gratuit de 7 jours ?',
    answer:
      'Chaque nouvel appareil bénéficie automatiquement d’une période d’essai gratuite et complète de 7 jours dès son premier lancement, sans carte bancaire requise. Vous pouvez ensuite activer une licence 1 An ou À vie.',
  },
  {
    question: 'Comment installer Diamond+ sur Amazon Fire Stick ?',
    answer:
      'Installez l’application gratuite Downloader depuis l’Amazon Appstore, activez les applications de sources inconnues dans Mon Fire TV, puis saisissez le code 849201 pour lancer le téléchargement direct de l’APK Diamond+.',
  },
  {
    question: 'J’ai oublié mon code PIN parental, comment le réinitialiser ?',
    answer:
      'Connectez-vous au portail « Manage Playlist » avec votre Adresse MAC et votre Device Key, puis cliquez sur « Réinitialiser le PIN (0000) » dans la section Réglages à distance. La mise à jour est immédiate au redémarrage de l’app.',
  },
  {
    question: 'Les revendeurs peuvent-ils gérer plusieurs licences clients ?',
    answer:
      'Oui. Le Panel Revendeur intégré permet d’activer ou prolonger des adresses MAC en 1 clic grâce à un système de crédits (1 crédit = 1 an, 2 crédits = À vie) avec historique complet des activations.',
  },
];

export const LandingPage: React.FC<LandingPageProps> = ({ onNavigate }) => {
  const [openFaqIndex, setOpenFaqIndex] = useState<number | null>(0);
  const [copiedCode, setCopiedCode] = useState(false);
  const [apkToast, setApkToast] = useState(false);
  const [heroImgFailed, setHeroImgFailed] = useState(false);
  const [cinemaImgFailed, setCinemaImgFailed] = useState(false);
  const [hardwareImgFailed, setHardwareImgFailed] = useState(false);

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

  const handleDownloadApkManifest = () => {
    const installGuide = [
      'Diamond+ Android & Android TV — Package Release v2.4.0',
      '======================================================',
      `Code Downloader (Fire Stick / Android TV) : ${DOWNLOADER_CODE}`,
      'Compatibilité : Android 7.0+ (arm64-v8a / armeabi-v7a)',
      'Moteur vidéo : AndroidX Media3 ExoPlayer 1.5.1',
      '',
      'Étapes d’installation :',
      '1. Autorisez l’installation depuis des sources inconnues sur votre appareil.',
      `2. Ouvrez Downloader et saisissez le code ${DOWNLOADER_CODE}.`,
      '3. Installez Diamond+, relevez votre Adresse MAC et Device Key.',
      '4. Connectez-vous au portail web Diamond+ pour ajouter votre playlist M3U ou Xtream Codes.',
      '',
      'Avertissement légal : Diamond+ est uniquement un lecteur multimédia et ne fournit aucun contenu.',
    ].join('\n');

    const blob = new Blob([installGuide], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'DiamondPlus-v2.4.0-AndroidTV-Guide.txt';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);

    setApkToast(true);
    setTimeout(() => setApkToast(false), 3500);
  };

  return (
    <div className="space-y-24 pb-24">
      {/* =================================================================== */}
      {/* HERO SECTION (Asymmetric 2-Column Split, items-stretch)             */}
      {/* =================================================================== */}
      <section className="max-w-7xl mx-auto px-6 pt-12 lg:pt-16">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-12 items-stretch">
          <div className="lg:col-span-6 flex flex-col justify-center space-y-7">
            <div className="text-sm text-[#38BDF8] font-medium tracking-wide">
              Android TV · Google TV · Fire Stick · Nvidia Shield
            </div>

            <h1 className="text-[clamp(2.35rem,4.2vw,3.65rem)] font-bold tracking-tight leading-[1.08] text-white">
              Le lecteur multimédia nouvelle génération en 4K
            </h1>

            <p className="text-base lg:text-lg text-slate-300 leading-relaxed max-w-xl">
              Conçu pour la fluidité sur grand écran. Connectez vos playlists M3U ou Xtream Codes à
              distance par Adresse MAC et profitez d’une interface rapide, sobre et parfaitement
              adaptée à votre télécommande.
            </p>

            <div className="flex flex-wrap items-center gap-4 pt-1">
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center justify-center gap-2.5 px-6 py-3.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Gérer ma Playlist
                <ArrowRight className="w-4 h-4" />
              </button>

              <a
                href="#download-section"
                className="inline-flex items-center justify-center gap-2.5 px-6 py-3.5 bg-[#12151E] hover:bg-[#1A1F2E] text-slate-100 border border-[#1F2433] text-sm font-semibold rounded-xl transition-colors whitespace-nowrap shrink-0"
              >
                <Download className="w-4 h-4 text-[#38BDF8]" />
                Télécharger l’APK Android / TV
              </a>
            </div>

            <div className="pt-4 border-t border-[#1F2433] grid grid-cols-3 gap-6">
              <div>
                <div className="text-xl font-bold text-white font-mono tabular-nums">7 jours</div>
                <div className="text-xs text-slate-400 mt-1">Essai gratuit inclus</div>
              </div>
              <div>
                <div className="text-xl font-bold text-white font-mono tabular-nums">4K 60fps</div>
                <div className="text-xs text-slate-400 mt-1">Moteur AndroidX Media3</div>
              </div>
              <div>
                <div className="text-xl font-bold text-white font-mono tabular-nums">
                  {DOWNLOADER_CODE}
                </div>
                <div className="text-xs text-slate-400 mt-1">Code Downloader TV</div>
              </div>
            </div>
          </div>

          <div className="lg:col-span-6 flex">
            <div className="relative w-full rounded-2xl overflow-hidden border border-[#1F2433] bg-[#12151E] min-h-[340px] lg:h-full">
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
                  <Tv className="w-16 h-16 text-[#38BDF8]" />
                </div>
              )}

              <div className="absolute inset-0 bg-gradient-to-t from-[#08090D] via-[#08090D]/35 to-transparent" />

              <div className="absolute bottom-0 inset-x-0 p-6 flex flex-col sm:flex-row sm:items-end justify-between gap-4">
                <div>
                  <div className="text-xs text-[#38BDF8] font-medium mb-1">
                    Interface TV 10-Foot Leanback
                  </div>
                  <p className="text-sm text-slate-200 max-w-sm">
                    Explorez l’interface 3 colonnes Live TV, le lecteur Media3 et la navigation D-Pad
                    directement depuis votre navigateur.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => onNavigate('tv-preview')}
                  className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#08090D]/90 hover:bg-[#12151E] border border-[#38BDF8]/40 text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <Play className="w-3.5 h-3.5 text-[#38BDF8]" />
                  Tester l’interface TV
                </button>
              </div>
            </div>
          </div>
        </div>

        {/* Mandatory Legal Disclaimer Banner */}
        <div className="mt-10 rounded-xl bg-[#12151E] border border-[#1F2433] px-6 py-5 flex flex-col sm:flex-row sm:items-center gap-4">
          <ShieldAlert className="w-5 h-5 text-[#38BDF8] shrink-0" />
          <p className="text-sm text-slate-300 leading-relaxed">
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
                Compatibilité multi-écrans native
              </h2>
              <p className="text-sm text-slate-400 mt-1">
                Un seul binaire optimisé pour la télécommande D-Pad et les écrans tactiles.
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('android-code')}
              className="text-sm font-medium text-[#38BDF8] hover:text-white transition-colors inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              Voir l’architecture Kotlin & Compose TV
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
            <h2 className="text-3xl lg:text-4xl font-bold text-white tracking-tight">
              Conçu pour la vitesse, la stabilité et le contrôle à distance
            </h2>
            <p className="text-slate-400 text-base leading-relaxed max-w-2xl">
              Chaque écran de Diamond+ élimine les temps de chargement inutiles grâce à la mise en
              cache locale Room et au décodage vidéo matériel Media3.
            </p>
          </div>
          <div className="lg:col-span-5 flex lg:justify-end">
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="inline-flex items-center gap-2 text-sm font-medium text-[#38BDF8] hover:text-white transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              Découvrir les licences 1 An & À vie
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
                <div className="text-xs font-mono text-[#38BDF8] tabular-nums">{cap.index}</div>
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
          <div className="absolute inset-0 bg-gradient-to-r from-[#08090D] via-[#08090D]/75 to-transparent" />
          <div className="absolute inset-0 p-8 sm:p-10 flex flex-col justify-center max-w-xl space-y-4">
            <h3 className="text-2xl font-bold text-white tracking-tight">
              Gestion centralisée par Adresse MAC & Device Key
            </h3>
            <p className="text-sm text-slate-300 leading-relaxed">
              Ne saisissez plus jamais une URL M3U longue à la télécommande. Ajoutez vos playlists
              depuis votre téléphone ou ordinateur et rechargez simplement votre téléviseur.
            </p>
            <div>
              <button
                type="button"
                onClick={() => onNavigate('portal')}
                className="inline-flex items-center gap-2 px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Ouvrir le portail Manage Playlist
                <ArrowRight className="w-4 h-4" />
              </button>
            </div>
          </div>
        </div>
      </section>

      {/* =================================================================== */}
      {/* DOWNLOAD APK & DOWNLOADER CODE SECTION                              */}
      {/* =================================================================== */}
      <section id="download-section" className="max-w-7xl mx-auto px-6 scroll-mt-24">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-stretch">
          <div className="lg:col-span-7 rounded-2xl bg-[#12151E] border border-[#1F2433] p-8 sm:p-10 flex flex-col justify-between space-y-8">
            <div className="space-y-4">
              <div className="text-xs font-medium text-[#38BDF8]">
                Téléchargement direct · Version 2.4.0 (Android 7.0+)
              </div>
              <h2 className="text-3xl font-bold text-white tracking-tight">
                Installez Diamond+ en moins de deux minutes
              </h2>
              <p className="text-sm text-slate-300 leading-relaxed">
                Téléchargez directement le package Android / Android TV ou utilisez le code
                Downloader dédié sur Amazon Fire Stick et Google TV.
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="rounded-xl bg-[#08090D] border border-[#1F2433] p-5 space-y-3">
                <div className="text-xs text-slate-400">Code Downloader (Fire Stick / TV)</div>
                <div className="flex items-center justify-between gap-3">
                  <span className="text-3xl font-bold font-mono tracking-wider text-white tabular-nums">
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
                <div className="text-xs text-slate-400">Installation manuelle Android / USB</div>
                <button
                  type="button"
                  onClick={handleDownloadApkManifest}
                  className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  <Download className="w-4 h-4" />
                  Télécharger l’APK (.apk)
                </button>
              </div>
            </div>

            {apkToast && (
              <div className="text-xs text-[#38BDF8] bg-[#08090D] border border-[#38BDF8]/30 rounded-lg px-4 py-3">
                Fiche de téléchargement & guide d’installation Diamond+ v2.4.0 téléchargés. Pour
                compiler l’APK natif depuis les sources Kotlin, consultez l’onglet « Code Android ».
              </div>
            )}

            <div className="pt-4 border-t border-[#1F2433] grid grid-cols-1 sm:grid-cols-3 gap-5">
              <div className="space-y-1.5">
                <div className="text-xs font-mono text-[#38BDF8]">01. Installer</div>
                <p className="text-xs text-slate-400 leading-relaxed">
                  Ouvrez Downloader sur votre TV, saisissez {DOWNLOADER_CODE} et installez
                  Diamond+.
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-xs font-mono text-[#38BDF8]">02. Relever la MAC</div>
                <p className="text-xs text-slate-400 leading-relaxed">
                  Notez votre Adresse MAC et votre Device Key à 6 chiffres affichés à l’écran.
                </p>
              </div>
              <div className="space-y-1.5">
                <div className="text-xs font-mono text-[#38BDF8]">03. Synchroniser</div>
                <p className="text-xs text-slate-400 leading-relaxed">
                  Ajoutez votre playlist sur le portail web puis redémarrez l’application TV.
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
                Optimisé pour la télécommande D-Pad
              </div>
              <p className="text-xs text-slate-400 leading-relaxed">
                Contour de focus lumineux cyan #38BDF8, raccourcis chaînes Haut/Bas et changement de
                pistes audio/sous-titres en un clic.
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
              Tout ce qu’il faut savoir sur l’activation par adresse MAC, la configuration de vos
              playlists et l’installation sur Android TV ou Fire Stick.
            </p>

            <div className="rounded-xl bg-[#12151E] border border-[#1F2433] p-6 space-y-4">
              <div className="text-sm font-semibold text-white">Besoin d’assistance directe ?</div>
              <p className="text-xs text-slate-400 leading-relaxed">
                Notre équipe technique répond sur WhatsApp pour toute question liée à l’application,
                aux licences ou à l’espace revendeur.
              </p>
              <a
                href="https://wa.me/33600000000?text=Bonjour%2C%20je%20souhaite%20une%20assistance%20pour%20le%20lecteur%20Diamond%2B."
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center justify-center gap-2 w-full px-4 py-2.5 bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold rounded-lg transition-colors whitespace-nowrap"
              >
                <MessageCircle className="w-4 h-4" />
                Assistance WhatsApp
                <ExternalLink className="w-3.5 h-3.5 opacity-80" />
              </a>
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
                        isOpen ? 'rotate-180 text-[#38BDF8]' : ''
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

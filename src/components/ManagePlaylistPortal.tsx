import React, { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import { motion, AnimatePresence } from 'motion/react';
import {
  Check,
  Cloud,
  Edit3,
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  LogOut,
  Palette,
  Plus,
  RefreshCw,
  Server,
  Shield,
  Star,
  Trash2,
  Tv,
  X,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  DEFAULT_PORTAL_SETTINGS,
  DIAMOND_APP_THEMES,
  DIAMOND_TV_LANGUAGES,
  formatMacInput,
  generateRandomDeviceKey,
  getLicenseLabel,
  getPlatformLabel,
  isValidDeviceKey,
  isValidMac,
  isValidPin,
  normalizeAppThemeId,
  type AppLanguage,
  type AppSection,
  type AppTheme,
  type DevicePlatform,
  type DiamondDevice,
  type DiamondPlaylist,
  type PlayerEngine,
  type PlaylistType,
  type PortalSettings,
  type StreamFormat,
} from '../types/diamond';
import { t, type WebLanguage } from '../lib/i18n';

interface ManagePlaylistPortalProps {
  lang?: WebLanguage;
  authUser: User | null;
  devices: DiamondDevice[];
  connectedDevice: DiamondDevice | null;
  playlists: DiamondPlaylist[];
  portalSettings?: PortalSettings;
  isLoading: boolean;
  initialMac?: string;
  initialKey?: string;
  onSignInGoogle: () => Promise<void>;
  onConnectDevice: (mac: string, deviceKey: string) => Promise<{ ok: boolean; error?: string }>;
  onRegisterDevice: (params: {
    macAddress: string;
    deviceKey: string;
    platform: DevicePlatform;
  }) => Promise<{ ok: boolean; error?: string }>;
  onDisconnectDevice: () => void;
  onSavePlaylist: (
    playlist: Omit<DiamondPlaylist, 'id' | 'deviceId' | 'ownerId' | 'createdAt' | 'updatedAt'>,
    existingId?: string
  ) => Promise<void>;
  onDeletePlaylist: (playlistId: string) => Promise<void>;
  onSetDefaultPlaylist: (playlistId: string) => Promise<void>;
  onUpdateDeviceSettings: (
    updates: Partial<{
      parentalEnabled: boolean;
      parentalPin: string;
      theme: AppTheme;
      streamFormat: StreamFormat;
      playerEngine: PlayerEngine;
      language: AppLanguage;
      cacheClearedAt: string;
    }>
  ) => Promise<void>;
  onForceSyncDevice?: () => Promise<{ ok: boolean; message: string }>;
  onNavigate: (section: AppSection) => void;
}

const EASE_LUXURY = [0.16, 1, 0.3, 1] as const;

function useCountdown(expiresAt: string, active: boolean, lang: WebLanguage): string {
  const [text, setText] = useState('');

  useEffect(() => {
    if (!active || !expiresAt || expiresAt === 'LIFETIME') {
      setText('');
      return;
    }

    const daySuffix = lang === 'en' ? 'd' : 'j';
    const compute = () => {
      const target = new Date(expiresAt).getTime();
      const diff = target - Date.now();
      if (Number.isNaN(target) || diff <= 0) {
        setText(`0${daySuffix} 00h 00m 00s`);
        return;
      }
      const days = Math.floor(diff / (1000 * 60 * 60 * 24));
      const hours = Math.floor((diff / (1000 * 60 * 60)) % 24);
      const mins = Math.floor((diff / (1000 * 60)) % 60);
      const secs = Math.floor((diff / 1000) % 60);
      setText(
        `${days}${daySuffix} ${String(hours).padStart(2, '0')}h ${String(mins).padStart(2, '0')}m ${String(secs).padStart(2, '0')}s`
      );
    };

    compute();
    const timer = setInterval(compute, 1000);
    return () => clearInterval(timer);
  }, [expiresAt, active, lang]);

  return text;
}

export const ManagePlaylistPortal: React.FC<ManagePlaylistPortalProps> = ({
  lang = 'fr',
  connectedDevice,
  playlists,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  isLoading,
  initialMac = '',
  initialKey = '',
  onConnectDevice,
  onRegisterDevice,
  onDisconnectDevice,
  onSavePlaylist,
  onDeletePlaylist,
  onSetDefaultPlaylist,
  onUpdateDeviceSettings,
  onForceSyncDevice,
  onNavigate,
}) => {
  const [macInput, setMacInput] = useState(initialMac);
  const [keyInput, setKeyInput] = useState(initialKey);
  const [loginError, setLoginError] = useState('');

  useEffect(() => {
    if (initialMac) setMacInput(formatMacInput(initialMac));
    if (initialKey) setKeyInput(initialKey.replace(/\D/g, '').slice(0, 6));
  }, [initialMac, initialKey]);

  const [submitting, setSubmitting] = useState(false);
  const [syncingApk, setSyncingApk] = useState(false);

  // New device registration modal state
  const [showRegisterForm, setShowRegisterForm] = useState(false);
  const [regMac, setRegMac] = useState('');
  const [regKey, setRegKey] = useState(() => generateRandomDeviceKey());
  const [regPlatform, setRegPlatform] = useState<DevicePlatform>('android_tv');

  // Playlist modal state
  const [modalMode, setModalMode] = useState<PlaylistType | null>(null);
  const [editingPlaylist, setEditingPlaylist] = useState<DiamondPlaylist | null>(null);
  const [plName, setPlName] = useState('');
  const [plM3uUrl, setPlM3uUrl] = useState('');
  const [plEpgUrl, setPlEpgUrl] = useState('');
  const [plServerUrl, setPlServerUrl] = useState('');
  const [plUsername, setPlUsername] = useState('');
  const [plPassword, setPlPassword] = useState('');
  const [showPlPassword, setShowPlPassword] = useState(false);
  const [plPinProtected, setPlPinProtected] = useState(false);
  const [plDefault, setPlDefault] = useState(false);
  const [plError, setPlError] = useState('');

  // Remote settings feedback
  const [customPin, setCustomPin] = useState('');
  const [settingsFeedback, setSettingsFeedback] = useState('');

  const countdown = useCountdown(
    connectedDevice?.expiresAt ?? '',
    connectedDevice?.licenseType === 'trial_7_days',
    lang
  );

  const showFeedback = (msg: string) => {
    setSettingsFeedback(msg);
    setTimeout(() => setSettingsFeedback(''), 3400);
  };

  const handleLoginSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoginError('');
    if (!isValidMac(macInput)) {
      setLoginError(
        t(
          lang,
          'Invalid MAC Address format. Expected example: 00:1A:79:11:22:33',
          'Format d’adresse MAC invalide. Exemple attendu : 00:1A:79:11:22:33'
        )
      );
      return;
    }
    if (!isValidDeviceKey(keyInput)) {
      setLoginError(
        t(
          lang,
          'Device Key must contain exactly 6 digits.',
          'La Device Key doit contenir exactement 6 chiffres.'
        )
      );
      return;
    }

    setSubmitting(true);
    try {
      const res = await onConnectDevice(macInput, keyInput);
      if (!res.ok) {
        setLoginError(
          res.error ||
            t(
              lang,
              'Device not found or incorrect Device Key.',
              'Appareil introuvable ou Device Key incorrecte.'
            )
        );
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleRegisterSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoginError('');
    if (!isValidMac(regMac)) {
      setLoginError(
        t(
          lang,
          'Invalid MAC Address for the new device.',
          'Adresse MAC invalide pour le nouvel appareil.'
        )
      );
      return;
    }
    if (!isValidDeviceKey(regKey)) {
      setLoginError(
        t(lang, '6-digit Device Key required.', 'Device Key à 6 chiffres requise.')
      );
      return;
    }
    setSubmitting(true);
    try {
      const res = await onRegisterDevice({
        macAddress: regMac,
        deviceKey: regKey,
        platform: regPlatform,
      });
      if (!res.ok) {
        setLoginError(
          res.error ||
            t(lang, 'Unable to register this device.', 'Impossible d’enregistrer cet appareil.')
        );
      } else {
        setShowRegisterForm(false);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const openPlaylistModal = (type: PlaylistType, existing?: DiamondPlaylist) => {
    setPlError('');
    setShowPlPassword(Boolean(existing));
    setModalMode(type);
    if (existing) {
      setEditingPlaylist(existing);
      setPlName(existing.name);
      setPlM3uUrl(existing.m3uUrl);
      setPlEpgUrl(existing.epgUrl);
      setPlServerUrl(existing.serverUrl);
      setPlUsername(existing.username);
      setPlPassword(existing.password);
      setPlPinProtected(existing.isPinProtected);
      setPlDefault(existing.isDefault);
    } else {
      setEditingPlaylist(null);
      setPlName('');
      setPlM3uUrl('');
      setPlEpgUrl('');
      setPlServerUrl('');
      setPlUsername('');
      setPlPassword('');
      setPlPinProtected(false);
      setPlDefault(playlists.length === 0);
    }
  };

  const handleSavePlaylistSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!modalMode) return;
    setPlError('');

    if (!plName.trim() || plName.trim().length > BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX) {
      setPlError(
        t(
          lang,
          `Playlist name is required (max ${BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX} characters).`,
          `Le nom de la playlist est requis (max ${BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX} caractères).`
        )
      );
      return;
    }

    if (modalMode === 'm3u') {
      if (!plM3uUrl.trim() || !/^https?:\/\/.+/i.test(plM3uUrl.trim())) {
        setPlError(
          t(
            lang,
            'Please enter a valid M3U / M3U8 URL (starting with http:// or https://).',
            'Veuillez saisir une URL M3U / M3U8 valide (commençant par http:// ou https://).'
          )
        );
        return;
      }
    } else {
      if (!plServerUrl.trim() || !/^https?:\/\/.+/i.test(plServerUrl.trim())) {
        setPlError(
          t(
            lang,
            'Please enter a valid Xtream server URL (e.g. http://server.com:8080).',
            'Veuillez saisir une URL serveur Xtream valide (ex: http://serveur.com:8080).'
          )
        );
        return;
      }
      if (!plUsername.trim() || !plPassword.trim()) {
        setPlError(
          t(
            lang,
            'Xtream Codes username and password are required.',
            'L’identifiant et le mot de passe Xtream Codes sont obligatoires.'
          )
        );
        return;
      }
    }

    setSubmitting(true);
    try {
      await onSavePlaylist(
        {
          name: plName.trim(),
          type: modalMode,
          m3uUrl: modalMode === 'm3u' ? plM3uUrl.trim() : '',
          epgUrl: modalMode === 'm3u' ? plEpgUrl.trim() : '',
          serverUrl: modalMode === 'xtream' ? plServerUrl.trim() : '',
          username: modalMode === 'xtream' ? plUsername.trim() : '',
          password: modalMode === 'xtream' ? plPassword.trim() : '',
          isPinProtected: plPinProtected,
          isDefault: plDefault,
        },
        editingPlaylist?.id
      );
      setModalMode(null);
      setEditingPlaylist(null);
      showFeedback(
        editingPlaylist
          ? t(
              lang,
              'Playlist updated and synced with your TV.',
              'Playlist mise à jour et synchronisée avec votre téléviseur.'
            )
          : t(
              lang,
              'New playlist added and synced to the TV application.',
              'Nouvelle playlist ajoutée et synchronisée vers l’application.'
            )
      );
    } finally {
      setSubmitting(false);
    }
  };

  // ===========================================================================
  // VIEW 1: DEVICE LOGIN (MAC + DEVICE KEY)
  // ===========================================================================
  if (!connectedDevice) {
    return (
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-12 lg:py-20">
        <motion.div
          initial={{ opacity: 0, y: 14 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.4, ease: EASE_LUXURY }}
          className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-10 items-start"
        >
          {/* Left Login Form Card */}
          <div className="lg:col-span-6 rounded-2xl diamond-glass diamond-gradient-border p-7 sm:p-10 space-y-7 relative overflow-hidden">
            <div className="space-y-3">
              <div className="text-xs font-mono font-semibold tracking-wider text-[#E2AF3B]">
                Diamond+ ·{' '}
                {t(
                  lang,
                  'Two-Way TV ↔ Web Synchronization',
                  'Synchronisation Bidirectionnelle TV ↔ Web'
                )}
              </div>
              <h1 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
                {t(
                  lang,
                  'Manage Your Playlists Remotely',
                  'Gérer vos Playlists à distance'
                )}
              </h1>
              <p className="text-sm sm:text-base text-[#9BA3B0] leading-relaxed">
                {t(
                  lang,
                  'Enter the MAC Address and 6-digit Device Key displayed in your Diamond+ app to manage your own M3U or Xtream playlists and remote TV settings.',
                  'Saisissez l’Adresse MAC et la Device Key à 6 chiffres affichées dans votre application Diamond+ pour gérer vos playlists M3U ou Xtream et vos réglages TV.'
                )}
              </p>
            </div>

            {!showRegisterForm ? (
              <form onSubmit={handleLoginSubmit} className="space-y-5">
                <div className="space-y-2">
                  <label htmlFor="mac-input" className="block text-sm font-semibold text-white">
                    {t(lang, 'Permanent MAC Address', 'Adresse MAC Permanente')}
                  </label>
                  <input
                    id="mac-input"
                    type="text"
                    inputMode="text"
                    autoComplete="off"
                    placeholder="00:1A:79:XX:XX:XX"
                    value={macInput}
                    onChange={(e) => setMacInput(formatMacInput(e.target.value))}
                    maxLength={17}
                    className="w-full px-4 py-3.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-white font-mono font-bold text-lg tracking-wider tabular-nums placeholder:text-[#6E7787] transition-colors"
                  />
                </div>

                <div className="space-y-2">
                  <label htmlFor="key-input" className="block text-sm font-semibold text-white">
                    {t(lang, 'Device Key (6 digits)', 'Device Key (6 chiffres)')}
                  </label>
                  <input
                    id="key-input"
                    type="text"
                    inputMode="numeric"
                    autoComplete="off"
                    placeholder="123456"
                    value={keyInput}
                    onChange={(e) =>
                      setKeyInput(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))
                    }
                    maxLength={6}
                    className="w-full px-4 py-3.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-white font-mono font-bold text-lg tracking-[0.25em] tabular-nums placeholder:text-[#6E7787] transition-colors"
                  />
                </div>

                {loginError && (
                  <div
                    role="alert"
                    className="text-sm font-medium text-rose-200 bg-rose-500/12 border border-rose-500/35 rounded-xl px-4 py-3"
                  >
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting || isLoading}
                  className="w-full py-3.5 px-5 diamond-gradient-cta disabled:opacity-60 text-[#0D1017] text-sm sm:text-base font-bold rounded-xl cursor-pointer"
                >
                  {submitting
                    ? t(lang, 'Connecting...', 'Connexion en cours...')
                    : t(
                        lang,
                        'Access My Synced Playlists',
                        'Accéder à mes Playlists synchronisées'
                      )}
                </button>

                <div className="pt-3 flex items-center justify-between border-t border-[rgba(110,119,135,0.2)]">
                  <span className="text-xs text-[#9BA3B0]">
                    {t(
                      lang,
                      'Empty media player · No content provided',
                      'Lecteur vide · Aucun contenu fourni'
                    )}
                  </span>
                  <button
                    type="button"
                    onClick={() => {
                      setLoginError('');
                      setShowRegisterForm(true);
                    }}
                    className="text-sm font-semibold text-[#F8DF8C] hover:text-[#E2AF3B] transition-colors py-1 cursor-pointer whitespace-nowrap"
                  >
                    {t(lang, '+ Register a new MAC', '+ Enregistrer une MAC')}
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={handleRegisterSubmit} className="space-y-5">
                <div className="flex items-center justify-between pb-2 border-b border-[rgba(110,119,135,0.2)]">
                  <h2 className="text-lg font-bold text-white">
                    {t(
                      lang,
                      `Register a Device (${portalSettings.trialDays}-Day Trial)`,
                      `Enregistrer un appareil (Essai ${portalSettings.trialDays} jours)`
                    )}
                  </h2>
                  <button
                    type="button"
                    onClick={() => setShowRegisterForm(false)}
                    className="text-xs font-semibold text-[#E2AF3B] hover:text-[#F8DF8C] cursor-pointer whitespace-nowrap"
                  >
                    {t(lang, 'Back to login', 'Retour connexion')}
                  </button>
                </div>

                <div className="space-y-2">
                  <label className="block text-sm font-semibold text-white">
                    {t(lang, 'New MAC Address', 'Nouvelle Adresse MAC')}
                  </label>
                  <input
                    type="text"
                    value={regMac}
                    onChange={(e) => setRegMac(formatMacInput(e.target.value))}
                    placeholder="00:1A:79:12:34:56"
                    maxLength={17}
                    className="w-full px-4 py-3.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-white placeholder:text-[#6E7787] font-mono font-bold tabular-nums"
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div className="space-y-2">
                    <label className="block text-sm font-semibold text-white">Device Key</label>
                    <input
                      type="text"
                      value={regKey}
                      onChange={(e) =>
                        setRegKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))
                      }
                      maxLength={6}
                      className="w-full px-4 py-3.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-white font-mono font-bold tabular-nums"
                    />
                  </div>
                  <div className="space-y-2">
                    <label className="block text-sm font-semibold text-white">
                      {t(lang, 'Platform', 'Plateforme')}
                    </label>
                    <select
                      value={regPlatform}
                      onChange={(e) => setRegPlatform(e.target.value as DevicePlatform)}
                      className="w-full px-4 py-3.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-white text-sm font-semibold"
                    >
                      <option value="android_tv">Android TV</option>
                      <option value="google_tv">Google TV</option>
                      <option value="fire_tv">Amazon Fire Stick</option>
                      <option value="nvidia_shield">Nvidia Shield TV</option>
                      <option value="android_mobile">
                        {t(lang, 'Android Mobile / Tablet', 'Android Mobile / Tablette')}
                      </option>
                    </select>
                  </div>
                </div>

                {loginError && (
                  <div className="text-sm font-medium text-rose-200 bg-rose-500/12 border border-rose-500/35 rounded-xl px-4 py-3">
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting}
                  className="w-full py-3.5 px-5 diamond-gradient-cta text-[#0D1017] text-sm sm:text-base font-bold rounded-xl cursor-pointer"
                >
                  {submitting
                    ? t(lang, 'Registering...', 'Enregistrement...')
                    : t(lang, 'Create & Connect Device', 'Créer et connecter l’appareil')}
                </button>
              </form>
            )}
          </div>

          {/* Right Panel: Bidirectional Sync + Permanent Identity Info */}
          <div className="lg:col-span-6 space-y-6">
            <div className="rounded-2xl diamond-glass p-7 sm:p-9 space-y-7 card-interactive">
              <div className="space-y-2.5">
                <div className="flex items-center gap-2.5 text-lg font-extrabold text-white">
                  <span className="w-9 h-9 rounded-xl bg-[#E2AF3B]/12 border border-[#E2AF3B]/30 flex items-center justify-center shrink-0">
                    <Cloud className="w-4 h-4 text-[#E2AF3B]" />
                  </span>
                  <span>
                    {t(
                      lang,
                      'Instant Cloud Sync: TV App ↔ Web Portal',
                      'Synchronisation Cloud Instantanée : App TV ↔ Web'
                    )}
                  </span>
                </div>
                <p className="text-sm text-[#9BA3B0] leading-relaxed">
                  {t(
                    lang,
                    'Your MAC Address and Device Key remain permanently linked to your device, preserving your personal playlists even after reinstallation.',
                    'Votre Adresse MAC et votre Device Key restent liées de manière permanente à votre appareil afin de conserver vos playlists même après réinstallation.'
                  )}
                </p>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-6 pt-6 border-t border-[rgba(110,119,135,0.2)]">
                {[
                  {
                    num: '01',
                    title: t(lang, 'Added on TV', 'Ajout sur TV'),
                    desc: t(
                      lang,
                      'Playlists added inside your Android TV app sync automatically here.',
                      'Les playlists ajoutées sur votre TV se synchronisent ici.'
                    ),
                  },
                  {
                    num: '02',
                    title: t(lang, 'Added on Web', 'Ajout sur Web'),
                    desc: t(
                      lang,
                      'Paste M3U or Xtream credentials from your phone or PC to push to TV.',
                      'Ajoutez vos liens M3U ou Xtream depuis ce portail vers votre TV.'
                    ),
                  },
                  {
                    num: '03',
                    title: t(lang, 'Remote Control', 'Réglages TV'),
                    desc: t(
                      lang,
                      'Update PIN code, 15 app color themes, language, and cache remotely.',
                      'Pilotez le code PIN, les 15 thèmes couleur, la langue et le cache.'
                    ),
                  },
                ].map((step) => (
                  <div key={step.num} className="space-y-2">
                    <div className="text-2xl font-extrabold font-mono diamond-gold-text tabular-nums">
                      {step.num}
                    </div>
                    <div className="text-sm font-bold text-white">{step.title}</div>
                    <p className="text-xs text-[#9BA3B0] leading-relaxed">{step.desc}</p>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </motion.div>
      </section>
    );
  }

  // ===========================================================================
  // VIEW 2: CONNECTED DEVICE DASHBOARD
  // ===========================================================================
  const formattedExpiry =
    connectedDevice.expiresAt === 'LIFETIME'
      ? t(lang, 'Unlimited (Lifetime)', 'Illimitée (À vie)')
      : new Date(connectedDevice.expiresAt).toLocaleDateString(
          lang === 'en' ? 'en-US' : 'fr-FR',
          {
            day: '2-digit',
            month: 'long',
            year: 'numeric',
          }
        );

  const licenseAccent =
    connectedDevice.licenseType === 'expired'
      ? 'text-rose-400'
      : connectedDevice.licenseType === 'trial_7_days'
        ? 'text-[#F8DF8C]'
        : 'text-emerald-400';

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-8 sm:py-12 space-y-8">
      {/* Device Summary Bar */}
      <motion.div
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.35, ease: EASE_LUXURY }}
        className="rounded-2xl diamond-glass diamond-gradient-border p-6 sm:p-8 space-y-6"
      >
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6">
          <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-xs text-[#9BA3B0]">
              <span className="text-emerald-400 font-semibold">
                {t(lang, 'Synced Device (TV ↔ Web)', 'Appareil synchronisé (TV ↔ Web)')}
              </span>
              <span aria-hidden="true">·</span>
              <span>{getPlatformLabel(connectedDevice.platform)}</span>
              <span aria-hidden="true">·</span>
              <span>{t(lang, 'Permanent MAC & Key', 'MAC & Clé permanentes')}</span>
            </div>
            <div className="flex flex-wrap items-baseline gap-4">
              <h1 className="text-2xl sm:text-3xl font-extrabold font-mono text-white tracking-wider tabular-nums">
                {connectedDevice.macAddress}
              </h1>
              <span className="text-sm sm:text-base text-[#F8DF8C] font-mono font-bold tabular-nums">
                Device Key : {connectedDevice.deviceKey}
              </span>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            {onForceSyncDevice && (
              <button
                type="button"
                disabled={syncingApk}
                onClick={async () => {
                  setSyncingApk(true);
                  try {
                    const res = await onForceSyncDevice();
                    showFeedback(res.message);
                  } finally {
                    setSyncingApk(false);
                  }
                }}
                className="inline-flex items-center gap-2 px-4 py-2.5 bg-emerald-500/12 hover:bg-emerald-500/20 border border-emerald-500/35 text-xs sm:text-sm font-semibold text-emerald-300 rounded-xl transition-colors whitespace-nowrap cursor-pointer disabled:opacity-50"
              >
                <RefreshCw className={`w-4 h-4 ${syncingApk ? 'animate-spin' : ''}`} />
                {syncingApk
                  ? t(lang, 'Syncing...', 'Synchronisation...')
                  : t(lang, 'Sync to TV App', 'Synchroniser vers l’App TV')}
              </button>
            )}
            <button
              type="button"
              onClick={() => onNavigate('tv-preview')}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] hover:border-[#E2AF3B]/50 text-xs sm:text-sm font-semibold text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
            >
              <Tv className="w-4 h-4 text-[#E2AF3B]" />
              {t(lang, 'TV Preview', 'Aperçu TV')}
            </button>
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="inline-flex items-center gap-2 px-4 py-2.5 diamond-gradient-cta text-xs sm:text-sm font-bold text-[#0D1017] rounded-xl whitespace-nowrap cursor-pointer"
            >
              {t(lang, 'Activate / Extend', 'Activer / Prolonger')}
            </button>
            <button
              type="button"
              onClick={onDisconnectDevice}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] text-xs sm:text-sm font-semibold text-[#9BA3B0] hover:text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
            >
              <LogOut className="w-4 h-4" />
              {t(lang, 'Switch Device', 'Changer d’appareil')}
            </button>
          </div>
        </div>

        {/* License Metrics Strip */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-6 pt-6 border-t border-[rgba(110,119,135,0.2)]">
          <div>
            <div className="text-xs font-medium text-[#9BA3B0]">
              {t(lang, 'License Status', 'Statut de la licence')}
            </div>
            <div className={`text-xl font-extrabold mt-1 ${licenseAccent}`}>
              {getLicenseLabel(connectedDevice.licenseType)}
            </div>
          </div>
          <div>
            <div className="text-xs font-medium text-[#9BA3B0]">
              {connectedDevice.licenseType === 'trial_7_days'
                ? t(lang, 'Trial Countdown', 'Compte à rebours essai')
                : t(lang, 'Expiration Date', 'Date d’expiration')}
            </div>
            <div className="text-xl font-extrabold text-white font-mono tabular-nums mt-1">
              {connectedDevice.licenseType === 'trial_7_days' && countdown
                ? countdown
                : formattedExpiry}
            </div>
          </div>
          <div>
            <div className="text-xs font-medium text-[#9BA3B0]">
              {t(lang, 'Synced Playlists · PIN Code', 'Playlists synchronisées · Code PIN')}
            </div>
            <div className="text-xl font-extrabold text-white font-mono tabular-nums mt-1">
              {playlists.length} {t(lang, 'active', 'active(s)')} ·{' '}
              <span className="text-[#F8DF8C]">PIN {connectedDevice.parentalPin}</span>
            </div>
          </div>
        </div>
      </motion.div>

      <AnimatePresence>
        {settingsFeedback && (
          <motion.div
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            className="rounded-xl bg-[#E2AF3B]/12 border border-[#E2AF3B]/40 px-5 py-3.5 text-sm font-semibold text-[#F8DF8C] flex items-center gap-2.5"
          >
            <Check className="w-4 h-4 shrink-0 text-[#E2AF3B]" />
            <span>{settingsFeedback}</span>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Main Workspace Grid: Playlists Manager + Remote App Settings */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Playlists Manager (8 columns) */}
        <div className="lg:col-span-8 rounded-2xl diamond-glass overflow-hidden">
          <div className="p-5 sm:p-6 border-b border-[rgba(110,119,135,0.2)] bg-[#0D1017]/40 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <h2 className="text-xl font-extrabold text-white">
                {t(
                  lang,
                  'Synced Playlists (TV Application & Website)',
                  'Playlists Synchronisées (Application TV & Site Web)'
                )}
              </h2>
              <p className="text-xs sm:text-sm text-[#9BA3B0] mt-1">
                {t(
                  lang,
                  'Manage your personal M3U or Xtream playlists here. Every update pushes instantly to your TV.',
                  'Gérez vos propres playlists M3U ou Xtream ici. Chaque modification est synchronisée vers votre TV.'
                )}
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2.5 shrink-0">
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-1.5 px-4 py-2.5 diamond-gradient-cta text-[#0D1017] text-xs sm:text-sm font-bold rounded-xl whitespace-nowrap cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                {t(lang, 'Add M3U', 'Ajouter M3U')}
              </button>
              <button
                type="button"
                onClick={() => openPlaylistModal('xtream')}
                className="inline-flex items-center gap-1.5 px-4 py-2.5 diamond-gold-outline text-xs sm:text-sm font-semibold rounded-xl whitespace-nowrap cursor-pointer"
              >
                <Server className="w-4 h-4 text-[#E2AF3B]" />
                {t(lang, 'Add Xtream Codes', 'Ajouter Xtream Codes')}
              </button>
            </div>
          </div>

          {playlists.length === 0 ? (
            <div className="p-12 text-center space-y-4">
              <div className="text-lg font-bold text-white">
                {t(
                  lang,
                  'No playlists attached to this device yet',
                  'Aucune playlist attachée à cet appareil'
                )}
              </div>
              <p className="text-sm text-[#9BA3B0] max-w-md mx-auto">
                {t(
                  lang,
                  'Add your own M3U/M3U8 link or Xtream Codes credentials here or from the Android TV app.',
                  'Ajoutez votre propre lien M3U/M3U8 ou vos identifiants Xtream Codes ici ou depuis l’application TV.'
                )}
              </p>
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-2 px-5 py-3 diamond-gradient-cta text-[#0D1017] text-sm font-bold rounded-xl cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                {t(lang, 'Add My First Playlist', 'Ajouter ma première playlist')}
              </button>
            </div>
          ) : (
            <div className="divide-y divide-[rgba(110,119,135,0.18)]">
              {playlists.map((pl) => (
                <div
                  key={pl.id}
                  className="p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4 hover:bg-[#222938]/55 transition-colors"
                >
                  <div className="space-y-1.5 min-w-0">
                    <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
                      <span className="text-base sm:text-lg font-bold text-white truncate">
                        {pl.name}
                      </span>
                      <span className="text-xs font-mono font-semibold text-[#E2AF3B]">
                        {pl.type === 'm3u' ? 'M3U / M3U8' : 'Xtream API'}
                      </span>
                      {pl.isDefault && (
                        <span className="text-xs text-emerald-400 font-semibold">
                          · {t(lang, 'Active by default', 'Active par défaut')}
                        </span>
                      )}
                      {pl.isPinProtected && (
                        <span className="inline-flex items-center gap-1 text-xs font-semibold text-[#F8DF8C]">
                          · <Lock className="w-3.5 h-3.5 text-[#E2AF3B]" />{' '}
                          {t(lang, 'PIN Protected', 'Protégée par PIN')}
                        </span>
                      )}
                    </div>

                    <div className="text-xs sm:text-sm text-[#9BA3B0] font-mono truncate max-w-xl">
                      {pl.type === 'm3u'
                        ? pl.m3uUrl
                        : `${pl.serverUrl} · user: ${pl.username}`}
                    </div>

                    {pl.type === 'm3u' && pl.epgUrl && (
                      <div className="text-xs text-[#6E7787] font-mono truncate max-w-xl">
                        EPG : {pl.epgUrl}
                      </div>
                    )}
                  </div>

                  <div className="flex items-center gap-2 shrink-0">
                    {!pl.isDefault && (
                      <button
                        type="button"
                        onClick={async () => {
                          await onSetDefaultPlaylist(pl.id);
                          showFeedback(
                            t(
                              lang,
                              `"${pl.name}" set as default playlist.`,
                              `« ${pl.name} » définie comme playlist par défaut.`
                            )
                          );
                        }}
                        title={t(lang, 'Set as default', 'Définir par défaut')}
                        className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] hover:border-[#E2AF3B]/50 text-xs font-semibold text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
                      >
                        <Star className="w-3.5 h-3.5 text-[#E2AF3B]" />
                        {t(lang, 'Default', 'Par défaut')}
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => openPlaylistModal(pl.type, pl)}
                      title={t(lang, 'Edit', 'Modifier')}
                      className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] hover:border-[#E2AF3B]/50 text-xs font-semibold text-[#9BA3B0] hover:text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
                    >
                      <Edit3 className="w-3.5 h-3.5 text-[#E2AF3B]" />
                      {t(lang, 'Edit', 'Modifier')}
                    </button>
                    <button
                      type="button"
                      onClick={async () => {
                        await onDeletePlaylist(pl.id);
                        showFeedback(
                          t(
                            lang,
                            `Playlist "${pl.name}" deleted.`,
                            `Playlist « ${pl.name} » supprimée.`
                          )
                        );
                      }}
                      title={t(lang, 'Delete', 'Supprimer')}
                      className="p-2 bg-[#0D1017] hover:bg-rose-500/18 border border-[rgba(110,119,135,0.3)] hover:border-rose-500/40 text-[#9BA3B0] hover:text-rose-200 rounded-xl transition-colors cursor-pointer"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Remote TV App Settings (4 columns) */}
        <div className="lg:col-span-4 rounded-2xl diamond-glass p-6 space-y-6">
          <div>
            <h2 className="text-xl font-extrabold text-white">
              {t(lang, 'Remote TV Settings', 'Réglages à distance TV')}
            </h2>
            <p className="text-xs sm:text-sm text-[#9BA3B0] mt-1">
              {t(
                lang,
                'Push settings directly to your Diamond+ application.',
                'Synchronisez ces réglages en direct vers votre application TV.'
              )}
            </p>
          </div>

          {/* Parental PIN Control */}
          <div className="space-y-3 pt-4 border-t border-[rgba(110,119,135,0.2)]">
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm font-bold text-white flex items-center gap-2">
                <Shield className="w-4 h-4 text-[#E2AF3B]" />
                {t(lang, 'Parental PIN Code', 'Code PIN parental')}
              </span>
              <span className="font-mono text-xs font-bold text-[#F8DF8C] tabular-nums">
                {t(lang, 'Current:', 'Actuel :')} {connectedDevice.parentalPin}
              </span>
            </div>

            <button
              type="button"
              onClick={async () => {
                const nextEnabled = !Boolean(connectedDevice.parentalEnabled);
                await onUpdateDeviceSettings({ parentalEnabled: nextEnabled });
                showFeedback(
                  nextEnabled
                    ? t(
                        lang,
                        `Parental PIN activated (PIN: ${connectedDevice.parentalPin}). Synced to TV app.`,
                        `Contrôle parental activé (PIN : ${connectedDevice.parentalPin}). Synchronisé sur la TV.`
                      )
                    : t(
                        lang,
                        'Parental PIN deactivated. Synced to TV app.',
                        'Contrôle parental désactivé. Synchronisé sur la TV.'
                      )
                );
              }}
              className={`w-full flex items-center justify-between px-3.5 py-2.5 rounded-xl border transition-colors cursor-pointer ${
                connectedDevice.parentalEnabled
                  ? 'bg-emerald-500/12 border-emerald-400/40 text-emerald-200'
                  : 'bg-[#0D1017] border-[rgba(110,119,135,0.3)] hover:border-[#E2AF3B]/40 text-[#9BA3B0]'
              }`}
            >
              <span className="flex items-center gap-2 text-xs sm:text-sm font-semibold">
                <Lock
                  className={`w-4 h-4 ${
                    connectedDevice.parentalEnabled ? 'text-emerald-400' : 'text-[#6E7787]'
                  }`}
                />
                {connectedDevice.parentalEnabled
                  ? t(lang, 'Parental Lock: Active', 'Verrouillage parental : Activé')
                  : t(lang, 'Parental Lock: Inactive', 'Verrouillage parental : Désactivé')}
              </span>
              <span
                className={`relative inline-flex h-5 w-9 shrink-0 items-center rounded-full transition-colors ${
                  connectedDevice.parentalEnabled ? 'bg-emerald-400' : 'bg-[#283040]'
                }`}
              >
                <span
                  className={`inline-block h-3.5 w-3.5 transform rounded-full bg-[#0D1017] transition-transform ${
                    connectedDevice.parentalEnabled ? 'translate-x-4.5' : 'translate-x-1'
                  }`}
                />
              </span>
            </button>

            <div className="flex items-center gap-2">
              <input
                type="text"
                inputMode="numeric"
                maxLength={4}
                placeholder={t(lang, 'New PIN (4 digits)', 'Nouveau PIN (4 chiffres)')}
                value={customPin}
                onChange={(e) => setCustomPin(e.target.value.replace(/[^0-9]/g, '').slice(0, 4))}
                className="flex-1 px-3.5 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787] tabular-nums"
              />
              <button
                type="button"
                disabled={!isValidPin(customPin)}
                onClick={async () => {
                  if (!isValidPin(customPin)) return;
                  await onUpdateDeviceSettings({
                    parentalPin: customPin,
                    parentalEnabled: true,
                  });
                  setCustomPin('');
                  showFeedback(
                    t(
                      lang,
                      `Parental PIN updated (${customPin}) and activated on your TV.`,
                      `Code PIN parental mis à jour (${customPin}) et activé sur votre TV.`
                    )
                  );
                }}
                className="px-4 py-2.5 diamond-gradient-cta disabled:opacity-40 text-[#0D1017] text-xs sm:text-sm font-bold rounded-xl whitespace-nowrap cursor-pointer"
              >
                {t(lang, 'Apply', 'Appliquer')}
              </button>
            </div>

            <button
              type="button"
              onClick={async () => {
                await onUpdateDeviceSettings({ parentalPin: '0000' });
                showFeedback(
                  t(
                    lang,
                    'Parental PIN reset to 0000 on your device.',
                    'Code PIN parental réinitialisé à 0000 sur votre appareil.'
                  )
                );
              }}
              className="w-full inline-flex items-center justify-center gap-2 px-3.5 py-2.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] hover:border-[#E2AF3B]/45 text-xs sm:text-sm font-semibold text-white rounded-xl transition-colors cursor-pointer"
            >
              <KeyRound className="w-4 h-4 text-[#E2AF3B]" />
              {t(lang, 'Reset Default PIN (0000)', 'Réinitialiser le PIN (0000)')}
            </button>
          </div>

          {/* TV Color Appearance (All 15 Android App Themes) */}
          <div className="space-y-3 pt-4 border-t border-[rgba(110,119,135,0.2)]">
            <div className="flex items-center justify-between gap-2">
              <label className="text-sm font-bold text-white flex items-center gap-2">
                <Palette className="w-4 h-4 text-[#E2AF3B]" />
                {t(lang, 'Color Appearance', 'Apparence & Couleurs TV')}
              </label>
              <span className="text-xs font-semibold text-[#F8DF8C]">
                {DIAMOND_APP_THEMES.find(
                  (item) => item.id === normalizeAppThemeId(connectedDevice.theme)
                )?.name || 'Diamond Neon'}
              </span>
            </div>

            <select
              value={normalizeAppThemeId(connectedDevice.theme)}
              onChange={async (e) => {
                const theme = e.target.value as AppTheme;
                await onUpdateDeviceSettings({ theme });
                const picked = DIAMOND_APP_THEMES.find((item) => item.id === theme);
                showFeedback(
                  t(
                    lang,
                    `TV appearance switched to ${picked?.name || theme}.`,
                    `Apparence TV changée vers ${picked?.name || theme}.`
                  )
                );
              }}
              className="w-full px-3.5 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-xs sm:text-sm font-semibold text-white"
            >
              {DIAMOND_APP_THEMES.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.name} — {lang === 'fr' ? item.descFr : item.descEn}
                </option>
              ))}
            </select>

            <div className="grid grid-cols-3 gap-2 max-h-56 overflow-y-auto pr-0.5">
              {DIAMOND_APP_THEMES.map((item) => {
                const isSelected = normalizeAppThemeId(connectedDevice.theme) === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={async () => {
                      await onUpdateDeviceSettings({ theme: item.id });
                      showFeedback(
                        t(
                          lang,
                          `TV appearance switched to ${item.name}.`,
                          `Apparence TV changée vers ${item.name}.`
                        )
                      );
                    }}
                    title={`${item.name} — ${lang === 'fr' ? item.descFr : item.descEn}`}
                    className={`flex flex-col items-start gap-1.5 p-2 rounded-xl border text-left transition-all cursor-pointer ${
                      isSelected
                        ? 'bg-[#E2AF3B]/12 border-[#E2AF3B] shadow-[0_0_14px_rgba(226,175,59,0.2)]'
                        : 'bg-[#0D1017] border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/45'
                    }`}
                  >
                    <div className="flex items-center justify-between w-full">
                      <div className="flex items-center gap-1">
                        {item.swatches.map((hex, idx) => (
                          <span
                            key={`${item.id}-${idx}`}
                            style={{ backgroundColor: hex }}
                            className="w-3 h-3 rounded-full border border-white/25 shrink-0"
                          />
                        ))}
                      </div>
                      {isSelected && <Check className="w-3.5 h-3.5 text-[#E2AF3B] shrink-0" />}
                    </div>
                    <span
                      className={`text-[11px] font-semibold leading-tight truncate w-full ${
                        isSelected ? 'text-[#F8DF8C]' : 'text-[#D0D6E0]'
                      }`}
                    >
                      {item.name.replace('Diamond ', '')}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Stream Format & Language */}
          <div className="grid grid-cols-2 gap-3 pt-4 border-t border-[rgba(110,119,135,0.2)]">
            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-[#9BA3B0]">
                {t(lang, 'Stream Format', 'Format de flux')}
              </label>
              <select
                value={connectedDevice.streamFormat}
                onChange={async (e) => {
                  await onUpdateDeviceSettings({ streamFormat: e.target.value as StreamFormat });
                  showFeedback(t(lang, 'Stream format updated.', 'Format de flux mis à jour.'));
                }}
                className="w-full px-3 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-xs sm:text-sm text-white font-mono font-semibold"
              >
                <option value="m3u8">HLS (.m3u8)</option>
                <option value="ts">MPEG-TS (.ts)</option>
              </select>
            </div>
            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-[#9BA3B0]">
                {t(lang, 'TV Language', 'Langue TV')}
              </label>
              <select
                value={connectedDevice.language || 'en'}
                onChange={async (e) => {
                  const nextLang = e.target.value as AppLanguage;
                  await onUpdateDeviceSettings({ language: nextLang });
                  const picked = DIAMOND_TV_LANGUAGES.find((l) => l.code === nextLang);
                  showFeedback(
                    t(
                      lang,
                      `TV language updated to ${picked?.label || nextLang} and synced.`,
                      `Langue TV changée vers ${picked?.label || nextLang} et synchronisée.`
                    )
                  );
                }}
                className="w-full px-3 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-xs sm:text-sm font-semibold text-white"
              >
                {DIAMOND_TV_LANGUAGES.map((item) => (
                  <option key={item.code} value={item.code}>
                    {item.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {/* Clear Remote Cache */}
          <div className="space-y-2 pt-4 border-t border-[rgba(110,119,135,0.2)]">
            <button
              type="button"
              onClick={async () => {
                await onUpdateDeviceSettings({ cacheClearedAt: new Date().toISOString() });
                showFeedback(
                  t(
                    lang,
                    'Cache clear command synced — your TV app will clear cache & refresh automatically.',
                    'Commande de vidage du cache synchronisée — votre app TV va vider le cache et actualiser automatiquement.'
                  )
                );
              }}
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] hover:border-[#E2AF3B]/50 text-xs sm:text-sm font-semibold text-white rounded-xl transition-colors cursor-pointer"
            >
              <RefreshCw className="w-4 h-4 text-[#E2AF3B]" />
              {t(lang, 'Clear TV App Cache', 'Vider le cache de l’application TV')}
            </button>
            {connectedDevice.cacheClearedAt && (
              <p className="text-[11px] text-[#9BA3B0] text-center">
                {t(lang, 'Last cache clear synced:', 'Dernier vidage synchronisé :')}{' '}
                <span className="font-mono text-[#D0D6E0]">
                  {new Date(connectedDevice.cacheClearedAt).toLocaleString()}
                </span>
              </p>
            )}
          </div>
        </div>
      </div>

      {/* Add / Edit Playlist Modal */}
      <AnimatePresence>
        {modalMode && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            role="dialog"
            aria-modal="true"
            className="fixed inset-0 z-50 bg-[#0D1017]/85 backdrop-blur-md flex items-center justify-center p-4"
          >
            <motion.div
              initial={{ opacity: 0, scale: 0.96, y: 12 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.96, y: 12 }}
              transition={{ duration: 0.22, ease: EASE_LUXURY }}
              className="w-full max-w-lg rounded-2xl diamond-glass diamond-gradient-border p-6 sm:p-8 space-y-5 shadow-2xl"
            >
              <div className="flex items-center justify-between">
                <h3 className="text-xl font-extrabold text-white">
                  {editingPlaylist
                    ? t(lang, 'Edit Playlist', 'Modifier la playlist')
                    : modalMode === 'm3u'
                      ? t(lang, 'Add M3U / M3U8 Playlist', 'Ajouter une Playlist M3U / M3U8')
                      : t(lang, 'Add Xtream Codes Portal', 'Ajouter un portail Xtream Codes')}
                </h3>
                <button
                  type="button"
                  onClick={() => setModalMode(null)}
                  className="p-1.5 text-[#9BA3B0] hover:text-white rounded-lg cursor-pointer"
                >
                  <X className="w-5 h-5" />
                </button>
              </div>

              <form onSubmit={handleSavePlaylistSubmit} className="space-y-4">
                <div className="space-y-1.5">
                  <label className="text-xs sm:text-sm font-semibold text-white">
                    {t(lang, 'Playlist Name', 'Nom de la playlist')}
                  </label>
                  <input
                    type="text"
                    required
                    maxLength={BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX}
                    placeholder={t(lang, 'Ex: Living Room 4K Main', 'Ex: Salon 4K Principal')}
                    value={plName}
                    onChange={(e) => setPlName(e.target.value)}
                    className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                  />
                </div>

                {modalMode === 'm3u' ? (
                  <>
                    <div className="space-y-1.5">
                      <label className="text-xs sm:text-sm font-semibold text-white">
                        URL M3U / M3U8
                      </label>
                      <input
                        type="url"
                        required
                        maxLength={BLUEPRINT_LIMITS.M3U_URL_MAX}
                        placeholder="https://server.example/playlist.m3u8"
                        value={plM3uUrl}
                        onChange={(e) => setPlM3uUrl(e.target.value)}
                        className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono text-white placeholder:text-[#6E7787]"
                      />
                    </div>
                    <div className="space-y-1.5">
                      <label className="text-xs sm:text-sm font-semibold text-white">
                        {t(lang, 'XMLTV EPG URL (optional)', 'URL EPG XMLTV (optionnelle)')}
                      </label>
                      <input
                        type="url"
                        maxLength={BLUEPRINT_LIMITS.EPG_URL_MAX}
                        placeholder="https://server.example/epg.xml.gz"
                        value={plEpgUrl}
                        onChange={(e) => setPlEpgUrl(e.target.value)}
                        className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono text-white placeholder:text-[#6E7787]"
                      />
                    </div>
                  </>
                ) : (
                  <>
                    <div className="space-y-1.5">
                      <label className="text-xs sm:text-sm font-semibold text-white">
                        {t(lang, 'Server URL', 'URL Serveur')}
                      </label>
                      <input
                        type="url"
                        required
                        maxLength={BLUEPRINT_LIMITS.SERVER_URL_MAX}
                        placeholder="http://portal.example.com:8080"
                        value={plServerUrl}
                        onChange={(e) => setPlServerUrl(e.target.value)}
                        className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono text-white placeholder:text-[#6E7787]"
                      />
                    </div>
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                      <div className="space-y-1.5">
                        <label className="text-xs sm:text-sm font-semibold text-white">
                          {t(lang, 'Username', 'Identifiant')}
                        </label>
                        <input
                          type="text"
                          required
                          maxLength={BLUEPRINT_LIMITS.USERNAME_MAX}
                          value={plUsername}
                          onChange={(e) => setPlUsername(e.target.value)}
                          className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white"
                        />
                      </div>
                      <div className="space-y-1.5">
                        <label className="text-xs sm:text-sm font-semibold text-white">
                          {t(lang, 'Password', 'Mot de passe')}
                        </label>
                        <div className="relative">
                          <input
                            type={showPlPassword ? 'text' : 'password'}
                            required
                            maxLength={BLUEPRINT_LIMITS.PASSWORD_MAX}
                            value={plPassword}
                            onChange={(e) => setPlPassword(e.target.value)}
                            className="w-full px-4 py-3 pr-11 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white"
                          />
                          <button
                            type="button"
                            onClick={() => setShowPlPassword((prev) => !prev)}
                            aria-label={t(
                              lang,
                              'Toggle password visibility',
                              'Afficher/masquer le mot de passe'
                            )}
                            className="absolute right-3 top-1/2 -translate-y-1/2 text-[#9BA3B0] hover:text-[#E2AF3B] cursor-pointer"
                          >
                            {showPlPassword ? (
                              <EyeOff className="w-4 h-4" />
                            ) : (
                              <Eye className="w-4 h-4" />
                            )}
                          </button>
                        </div>
                      </div>
                    </div>
                  </>
                )}

                <div className="space-y-2.5 pt-2">
                  <label className="flex items-center gap-3 text-sm font-medium text-white cursor-pointer">
                    <input
                      type="checkbox"
                      checked={plPinProtected}
                      onChange={(e) => setPlPinProtected(e.target.checked)}
                      className="w-4 h-4 rounded accent-[#E2AF3B]"
                    />
                    {t(
                      lang,
                      'Protect this playlist with parental PIN code',
                      'Protéger cette playlist par code PIN parental'
                    )}
                  </label>
                  <label className="flex items-center gap-3 text-sm font-medium text-white cursor-pointer">
                    <input
                      type="checkbox"
                      checked={plDefault}
                      onChange={(e) => setPlDefault(e.target.checked)}
                      className="w-4 h-4 rounded accent-[#E2AF3B]"
                    />
                    {t(
                      lang,
                      'Set as default playlist on launch',
                      'Définir comme playlist chargée par défaut'
                    )}
                  </label>
                </div>

                {plError && (
                  <div className="text-sm font-medium text-rose-200 bg-rose-500/12 border border-rose-500/35 rounded-xl px-4 py-3">
                    {plError}
                  </div>
                )}

                <div className="flex items-center justify-end gap-3 pt-4 border-t border-[rgba(110,119,135,0.2)]">
                  <button
                    type="button"
                    onClick={() => setModalMode(null)}
                    className="px-4 py-2.5 text-sm font-semibold text-[#9BA3B0] hover:text-white cursor-pointer"
                  >
                    {t(lang, 'Cancel', 'Annuler')}
                  </button>
                  <button
                    type="submit"
                    disabled={submitting}
                    className="px-6 py-2.5 diamond-gradient-cta text-[#0D1017] text-sm font-bold rounded-xl cursor-pointer"
                  >
                    {submitting
                      ? t(lang, 'Saving...', 'Enregistrement...')
                      : t(lang, 'Save', 'Enregistrer')}
                  </button>
                </div>
              </form>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </section>
  );
};

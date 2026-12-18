import React, { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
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
  lang = 'en',
  devices,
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
    setTimeout(() => setSettingsFeedback(''), 3200);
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
      <section className="max-w-7xl mx-auto px-4 sm:px-6 py-10 lg:py-16 animate-fade-up">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-10 items-start">
          {/* Left Login Form Card */}
          <div className="lg:col-span-6 rounded-2xl diamond-glass p-6 sm:p-10 space-y-7 glow-card">
            <div className="space-y-3">
              <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
                {t(
                  lang,
                  'DIAMONDPlus Client Portal · Two-Way TV ↔ Web Synchronization',
                  'Portail Client DIAMONDPlus · Synchronisation Bidirectionnelle TV ↔ Web'
                )}
              </div>
              <h1 className="text-2xl sm:text-3xl font-extrabold text-white tracking-tight">
                {t(
                  lang,
                  'Login via MAC Address & Device Key',
                  'Connexion par Adresse MAC & Device Key'
                )}
              </h1>
              <p className="text-sm sm:text-base text-[#94A3B8] leading-relaxed">
                {t(
                  lang,
                  'Enter the MAC Address and 6-digit Device Key displayed in your DIAMONDPlus TV application. View all playlists added from your TV app and add new ones remotely.',
                  'Saisissez l’Adresse MAC et la Device Key à 6 chiffres affichées dans votre application DIAMONDPlus. Retrouvez ici toutes les playlists ajoutées depuis votre application TV et ajoutez-en de nouvelles à distance.'
                )}
              </p>
            </div>

            {!showRegisterForm ? (
              <form onSubmit={handleLoginSubmit} className="space-y-5">
                <div className="space-y-2">
                  <label htmlFor="mac-input" className="block text-base font-bold text-white">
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
                    className="w-full px-4 py-3.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-white font-mono font-bold text-lg tracking-wider tabular-nums placeholder:text-slate-500"
                  />
                </div>

                <div className="space-y-2">
                  <label htmlFor="key-input" className="block text-base font-bold text-white">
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
                    className="w-full px-4 py-3.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-white font-mono font-bold text-lg tracking-[0.25em] tabular-nums placeholder:text-slate-500"
                  />
                </div>

                {loginError && (
                  <div
                    role="alert"
                    className="text-sm font-semibold text-pink-200 bg-pink-500/15 border border-pink-500/40 rounded-xl px-4 py-3"
                  >
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting || isLoading}
                  className="w-full py-4 px-5 diamond-gradient-cta disabled:opacity-60 text-white text-base font-bold rounded-xl transition-all cursor-pointer"
                >
                  {submitting
                    ? t(lang, 'Connecting...', 'Connexion en cours...')
                    : t(
                        lang,
                        'Access My Synced Playlists',
                        'Accéder à mes Playlists synchronisées'
                      )}
                </button>

                <div className="pt-3 flex items-center justify-end border-t border-[#1E293B]">
                  <button
                    type="button"
                    onClick={() => {
                      setLoginError('');
                      setShowRegisterForm(true);
                    }}
                    className="text-sm font-bold text-[#94A3B8] hover:text-[#00E5FF] transition-colors py-2 cursor-pointer whitespace-nowrap"
                  >
                    {t(lang, '+ Register a new MAC', '+ Enregistrer une nouvelle MAC')}
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={handleRegisterSubmit} className="space-y-5">
                <div className="flex items-center justify-between">
                  <h2 className="text-lg font-extrabold text-white">
                    {t(
                      lang,
                      `Register a Device (${portalSettings.trialDays}-Day Trial)`,
                      `Enregistrer un appareil (Essai ${portalSettings.trialDays} jours)`
                    )}
                  </h2>
                  <button
                    type="button"
                    onClick={() => setShowRegisterForm(false)}
                    className="text-sm font-bold text-[#00E5FF] hover:underline cursor-pointer"
                  >
                    {t(lang, 'Back to login', 'Retour connexion')}
                  </button>
                </div>

                <div className="space-y-2">
                  <label className="block text-base font-bold text-white">
                    {t(lang, 'New MAC Address', 'Nouvelle Adresse MAC')}
                  </label>
                  <input
                    type="text"
                    value={regMac}
                    onChange={(e) => setRegMac(formatMacInput(e.target.value))}
                    placeholder="00:1A:79:12:34:56"
                    maxLength={17}
                    className="w-full px-4 py-3.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-white placeholder:text-slate-500 font-mono font-bold tabular-nums"
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div className="space-y-2">
                    <label className="block text-base font-bold text-white">Device Key</label>
                    <input
                      type="text"
                      value={regKey}
                      onChange={(e) =>
                        setRegKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))
                      }
                      maxLength={6}
                      className="w-full px-4 py-3.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-white font-mono font-bold tabular-nums"
                    />
                  </div>
                  <div className="space-y-2">
                    <label className="block text-base font-bold text-white">
                      {t(lang, 'Platform', 'Plateforme')}
                    </label>
                    <select
                      value={regPlatform}
                      onChange={(e) => setRegPlatform(e.target.value as DevicePlatform)}
                      className="w-full px-4 py-3.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-white text-base font-semibold"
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
                  <div className="text-sm font-semibold text-pink-200 bg-pink-500/15 border border-pink-500/40 rounded-xl px-4 py-3">
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting}
                  className="w-full py-4 px-5 diamond-gradient-cta text-white text-base font-bold rounded-xl transition-all cursor-pointer"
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
            <div className="rounded-2xl diamond-glass p-6 sm:p-7 space-y-5 card-interactive">
              <div className="space-y-2">
                <div className="text-lg font-extrabold text-white flex items-center gap-2">
                  <Cloud className="w-5 h-5 text-[#00E5FF]" />
                  {t(
                    lang,
                    'Two-Way Sync: TV App ↔ Web Portal',
                    'Synchronisation Bidirectionnelle App TV ↔ Site Web'
                  )}
                </div>
                <p className="text-sm sm:text-base text-[#94A3B8] leading-relaxed">
                  {t(
                    lang,
                    'Your MAC Address and Device Key are permanent: even after uninstalling and reinstalling the application, your customer recovers the exact same MAC, Device Key, and all saved playlists.',
                    'Votre Adresse MAC et votre Device Key sont permanentes : même après une désinstallation et réinstallation de l’application, votre client retrouve la même MAC, la même Device Key et toutes ses playlists.'
                  )}
                </p>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 pt-4 border-t border-[#1E293B]">
                <div className="space-y-1.5">
                  <div className="text-sm font-mono font-bold text-[#00E5FF]">
                    01. {t(lang, 'Added on TV', 'Ajout sur TV')}
                  </div>
                  <p className="text-sm text-[#94A3B8] leading-relaxed">
                    {t(
                      lang,
                      'Any playlist added inside the Android TV app is automatically synced here to your Web account.',
                      'Toute playlist ajoutée dans l’application Android TV est automatiquement synchronisée ici sur votre compte Web.'
                    )}
                  </p>
                </div>
                <div className="space-y-1.5">
                  <div className="text-sm font-mono font-bold text-[#A855F7]">
                    02. {t(lang, 'Added on Web', 'Ajout sur Web')}
                  </div>
                  <p className="text-sm text-[#94A3B8] leading-relaxed">
                    {t(
                      lang,
                      'Add an M3U link or Xtream Codes from this website: it appears immediately on your TV.',
                      'Ajoutez un lien M3U ou Xtream Codes depuis ce site : il apparaît immédiatement sur votre téléviseur.'
                    )}
                  </p>
                </div>
                <div className="space-y-1.5">
                  <div className="text-sm font-mono font-bold text-[#EC4899]">
                    03. {t(lang, 'Reinstallation', 'Réinstallation')}
                  </div>
                  <p className="text-sm text-[#94A3B8] leading-relaxed">
                    {t(
                      lang,
                      'If the app is reinstalled, the MAC, Device Key, and playlists are restored automatically.',
                      'En cas de réinstallation de l’application, la MAC, la Device Key et les playlists sont restaurées automatiquement.'
                    )}
                  </p>
                </div>
              </div>
            </div>
          </div>
        </div>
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
      ? 'text-[#EC4899]'
      : connectedDevice.licenseType === 'trial_7_days'
        ? 'text-[#00E5FF]'
        : 'text-emerald-400';

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-8 sm:py-10 space-y-8 animate-fade-up">
      {/* Device Summary Bar */}
      <div className="rounded-2xl diamond-glass p-5 sm:p-8 space-y-6">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6">
          <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-[#94A3B8]">
              <span className="text-emerald-400 font-bold">
                {t(
                  lang,
                  'Synced Device (TV ↔ Web Portal)',
                  'Appareil synchronisé (TV ↔ Site Web)'
                )}
              </span>
              <span aria-hidden="true">·</span>
              <span>{getPlatformLabel(connectedDevice.platform)}</span>
              <span aria-hidden="true">·</span>
              <span>
                {t(lang, 'Permanent MAC & Device Key', 'MAC & Device Key permanentes')}
              </span>
            </div>
            <div className="flex flex-wrap items-baseline gap-4">
              <h1 className="text-2xl sm:text-3xl font-extrabold font-mono text-white tracking-wider tabular-nums">
                {connectedDevice.macAddress}
              </h1>
              <span className="text-base text-[#00E5FF] font-mono font-bold tabular-nums">
                Device Key : {connectedDevice.deviceKey}
              </span>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5 sm:gap-3">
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
                className="inline-flex items-center gap-2 px-4 py-2.5 bg-emerald-500/15 hover:bg-emerald-500/25 border border-emerald-500/40 text-sm font-bold text-emerald-300 rounded-xl transition-colors whitespace-nowrap cursor-pointer disabled:opacity-50"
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
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] hover:border-[#00E5FF]/50 text-sm font-bold text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
            >
              <Tv className="w-4 h-4 text-[#00E5FF]" />
              {t(lang, 'TV Preview', 'Aperçu TV')}
            </button>
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="inline-flex items-center gap-2 px-4 py-2.5 diamond-gradient-cta text-sm font-bold text-white rounded-xl transition-all whitespace-nowrap cursor-pointer"
            >
              {t(lang, 'Activate / Extend', 'Activer / Prolonger')}
            </button>
            <button
              type="button"
              onClick={onDisconnectDevice}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] text-sm font-bold text-[#94A3B8] hover:text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
            >
              <LogOut className="w-4 h-4" />
              {t(lang, 'Switch Device', 'Changer d’appareil')}
            </button>
          </div>
        </div>

        {/* License Metrics Strip */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-6 pt-6 border-t border-[#1E293B]">
          <div>
            <div className="text-sm font-semibold text-[#94A3B8]">
              {t(lang, 'License Status', 'Statut de la licence')}
            </div>
            <div className={`text-xl font-extrabold mt-1 ${licenseAccent}`}>
              {getLicenseLabel(connectedDevice.licenseType)}
            </div>
          </div>
          <div>
            <div className="text-sm font-semibold text-[#94A3B8]">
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
            <div className="text-sm font-semibold text-[#94A3B8]">
              {t(lang, 'Synced Playlists · PIN Code', 'Playlists synchronisées · Code PIN')}
            </div>
            <div className="text-xl font-extrabold text-white font-mono tabular-nums mt-1">
              {playlists.length} {t(lang, 'active', 'active(s)')} · PIN{' '}
              {connectedDevice.parentalPin}
            </div>
          </div>
        </div>
      </div>

      {settingsFeedback && (
        <div className="rounded-xl bg-[#00E5FF]/10 border border-[#00E5FF]/40 px-5 py-3.5 text-base font-semibold text-[#00E5FF] flex items-center gap-2.5">
          <Check className="w-5 h-5 shrink-0" />
          <span>{settingsFeedback}</span>
        </div>
      )}

      {/* Main Workspace Grid: Playlists Manager + Remote App Settings */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Playlists Manager (8 columns) */}
        <div className="lg:col-span-8 rounded-2xl diamond-glass overflow-hidden">
          <div className="p-5 sm:p-6 border-b border-[#1E293B] bg-[#070B14]/40 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <h2 className="text-xl font-extrabold text-white">
                {t(
                  lang,
                  'Synced Playlists (TV Application & Website)',
                  'Playlists Synchronisées (Application TV & Site Web)'
                )}
              </h2>
              <p className="text-sm text-[#94A3B8] mt-0.5">
                {t(
                  lang,
                  'Playlists added from your Android TV app or from this website appear here and are preserved even after reinstallation.',
                  'Les playlists ajoutées depuis votre application Android TV ou depuis ce site s’affichent ici et sont conservées même après réinstallation.'
                )}
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2.5">
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-1.5 px-4 py-2.5 diamond-gradient-cta text-white text-sm font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                {t(lang, 'Add M3U', 'Ajouter M3U')}
              </button>
              <button
                type="button"
                onClick={() => openPlaylistModal('xtream')}
                className="inline-flex items-center gap-1.5 px-4 py-2.5 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] hover:border-[#00E5FF]/50 text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                <Server className="w-4 h-4 text-[#00E5FF]" />
                {t(lang, 'Add Xtream Codes', 'Ajouter Xtream Codes')}
              </button>
            </div>
          </div>

          {playlists.length === 0 ? (
            <div className="p-10 sm:p-12 text-center space-y-4">
              <div className="text-lg font-extrabold text-white">
                {t(
                  lang,
                  'No playlists attached to this device yet',
                  'Aucune playlist attachée à cet appareil'
                )}
              </div>
              <p className="text-sm sm:text-base text-[#94A3B8] max-w-md mx-auto">
                {t(
                  lang,
                  'Add your own M3U/M3U8 link or Xtream Codes credentials here or from the Android TV app: everything will sync automatically.',
                  'Ajoutez votre propre lien M3U/M3U8 ou vos identifiants Xtream Codes ici ou depuis l’application Android TV : tout sera synchronisé automatiquement.'
                )}
              </p>
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-2 px-5 py-3 diamond-gradient-cta text-white text-sm font-bold rounded-xl cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                {t(lang, 'Add My First Playlist', 'Ajouter ma première playlist')}
              </button>
            </div>
          ) : (
            <div className="divide-y divide-[#1E293B]">
              {playlists.map((pl) => (
                <div
                  key={pl.id}
                  className="p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4 hover:bg-[#162036]/60 transition-colors"
                >
                  <div className="space-y-1.5 min-w-0">
                    <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
                      <span className="text-lg font-extrabold text-white truncate">
                        {pl.name}
                      </span>
                      <span className="text-xs font-mono font-bold text-[#00E5FF]">
                        {pl.type === 'm3u' ? 'M3U / M3U8' : 'Xtream API'}
                      </span>
                      {pl.isDefault && (
                        <span className="text-xs text-emerald-400 font-bold">
                          · {t(lang, 'Active by default', 'Active par défaut')}
                        </span>
                      )}
                      {pl.isPinProtected && (
                        <span className="inline-flex items-center gap-1 text-xs font-bold text-[#EC4899]">
                          · <Lock className="w-3.5 h-3.5" />{' '}
                          {t(lang, 'PIN Protected', 'Protégée par PIN')}
                        </span>
                      )}
                    </div>

                    <div className="text-sm text-[#94A3B8] font-mono truncate max-w-xl">
                      {pl.type === 'm3u'
                        ? pl.m3uUrl
                        : `${pl.serverUrl} · user: ${pl.username}`}
                    </div>

                    {pl.type === 'm3u' && pl.epgUrl && (
                      <div className="text-xs text-slate-500 font-mono truncate max-w-xl">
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
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] hover:border-[#00E5FF]/50 text-xs font-bold text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
                      >
                        <Star className="w-3.5 h-3.5 text-[#00E5FF]" />
                        {t(lang, 'Default', 'Par défaut')}
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => openPlaylistModal(pl.type, pl)}
                      title={t(lang, 'Edit', 'Modifier')}
                      className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] hover:border-[#00E5FF]/50 text-xs font-bold text-[#94A3B8] hover:text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
                    >
                      <Edit3 className="w-3.5 h-3.5 text-[#00E5FF]" />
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
                      className="p-2.5 bg-[#070B14] hover:bg-pink-500/20 border border-[#1E293B] hover:border-pink-500/40 text-[#94A3B8] hover:text-pink-200 rounded-xl transition-colors cursor-pointer"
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
            <p className="text-sm text-[#94A3B8] mt-0.5">
              {t(
                lang,
                'Push commands directly to the Android TV application.',
                'Poussez des commandes directement vers l’application Android TV.'
              )}
            </p>
          </div>

          {/* Parental PIN Control */}
          <div className="space-y-3 pt-4 border-t border-[#1E293B]">
            <div className="flex items-center justify-between gap-2">
              <span className="text-base font-bold text-white flex items-center gap-2">
                <Shield className="w-4 h-4 text-[#00E5FF]" />
                {t(lang, 'Parental PIN Code', 'Code PIN parental')}
              </span>
              <span className="font-mono text-sm font-bold text-[#00E5FF] tabular-nums">
                {t(lang, 'Current:', 'Actuel :')} {connectedDevice.parentalPin}
              </span>
            </div>

            {/* Activate / Deactivate Parental PIN Toggle */}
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
                  ? 'bg-emerald-500/12 border-emerald-400/45 text-emerald-200'
                  : 'bg-[#070B14] border-[#1E293B] hover:border-[#00E5FF]/40 text-[#94A3B8]'
              }`}
            >
              <span className="flex items-center gap-2 text-sm font-bold">
                <Lock
                  className={`w-4 h-4 ${
                    connectedDevice.parentalEnabled ? 'text-emerald-400' : 'text-slate-500'
                  }`}
                />
                {connectedDevice.parentalEnabled
                  ? t(lang, 'Parental Lock: Active', 'Verrouillage parental : Activé')
                  : t(lang, 'Parental Lock: Inactive', 'Verrouillage parental : Désactivé')}
              </span>
              <span
                className={`relative inline-flex h-5 w-9 shrink-0 items-center rounded-full transition-colors ${
                  connectedDevice.parentalEnabled ? 'bg-emerald-400' : 'bg-slate-700'
                }`}
              >
                <span
                  className={`inline-block h-3.5 w-3.5 transform rounded-full bg-[#070B14] transition-transform ${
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
                className="flex-1 px-3.5 py-2.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-slate-500 tabular-nums"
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
                className="px-4 py-2.5 bg-[#00E5FF] hover:bg-[#38EDFF] disabled:opacity-40 text-[#070B14] text-sm font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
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
              className="w-full inline-flex items-center justify-center gap-2 px-3.5 py-2.5 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] text-sm font-bold text-white rounded-xl transition-colors cursor-pointer"
            >
              <KeyRound className="w-4 h-4 text-[#00E5FF]" />
              {t(lang, 'Reset Default PIN (0000)', 'Réinitialiser le PIN par défaut (0000)')}
            </button>
          </div>

          {/* TV Color Appearance (All 15 Android App Themes) */}
          <div className="space-y-3 pt-4 border-t border-[#1E293B]">
            <div className="flex items-center justify-between gap-2">
              <label className="text-base font-bold text-white flex items-center gap-2">
                <Palette className="w-4 h-4 text-[#00E5FF]" />
                {t(lang, 'Color Appearance', 'Apparence & Couleurs TV')}
              </label>
              <span className="text-xs font-bold text-[#00E5FF]">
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
              className="w-full px-3.5 py-2.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-semibold text-white"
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
                        ? 'bg-[#0F1B33] border-[#00E5FF] shadow-[0_0_12px_rgba(0,229,255,0.22)]'
                        : 'bg-[#070B14] border-[#1E293B] hover:border-[#00E5FF]/50'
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
                      {isSelected && <Check className="w-3.5 h-3.5 text-[#00E5FF] shrink-0" />}
                    </div>
                    <span
                      className={`text-[11px] font-bold leading-tight truncate w-full ${
                        isSelected ? 'text-[#00E5FF]' : 'text-slate-200'
                      }`}
                    >
                      {item.name.replace('Diamond ', '')}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Stream Format & Language (All 8 TV Languages) */}
          <div className="grid grid-cols-2 gap-3 pt-4 border-t border-[#1E293B]">
            <div className="space-y-1.5">
              <label className="text-sm font-bold text-[#94A3B8]">
                {t(lang, 'Stream Format', 'Format de flux')}
              </label>
              <select
                value={connectedDevice.streamFormat}
                onChange={async (e) => {
                  await onUpdateDeviceSettings({ streamFormat: e.target.value as StreamFormat });
                  showFeedback(
                    t(lang, 'Stream format updated.', 'Format de flux mis à jour.')
                  );
                }}
                className="w-full px-3 py-2.5 rounded-xl bg-[#070B14] border border-[#1E293B] text-sm text-white font-mono font-bold"
              >
                <option value="m3u8">HLS (.m3u8)</option>
                <option value="ts">MPEG-TS (.ts)</option>
              </select>
            </div>
            <div className="space-y-1.5">
              <label className="text-sm font-bold text-[#94A3B8]">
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
                className="w-full px-3 py-2.5 rounded-xl bg-[#070B14] border border-[#1E293B] text-sm font-semibold text-white"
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
          <div className="space-y-2 pt-4 border-t border-[#1E293B]">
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
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] hover:border-[#00E5FF]/50 text-sm font-bold text-white rounded-xl transition-colors cursor-pointer"
            >
              <RefreshCw className="w-4 h-4 text-[#00E5FF]" />
              {t(lang, 'Clear TV App Cache', 'Vider le cache de l’application TV')}
            </button>
            {connectedDevice.cacheClearedAt && (
              <p className="text-[11px] text-[#94A3B8] text-center">
                {t(lang, 'Last cache clear synced:', 'Dernier vidage synchronisé :')}{' '}
                <span className="font-mono text-slate-300">
                  {new Date(connectedDevice.cacheClearedAt).toLocaleString()}
                </span>
              </p>
            )}
          </div>
        </div>
      </div>

      {/* Add / Edit Playlist Modal */}
      {modalMode && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-[#070B14]/80 backdrop-blur-md flex items-center justify-center p-4"
        >
          <div className="w-full max-w-lg rounded-2xl diamond-glass p-6 sm:p-8 space-y-5 shadow-2xl animate-fade-up">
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
                className="p-1.5 text-[#94A3B8] hover:text-white rounded-lg cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSavePlaylistSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-sm font-bold text-white">
                  {t(lang, 'Playlist Name', 'Nom de la playlist')}
                </label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX}
                  placeholder={t(lang, 'Ex: Living Room 4K Main', 'Ex: Salon 4K Principal')}
                  value={plName}
                  onChange={(e) => setPlName(e.target.value)}
                  className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base text-white placeholder:text-slate-500"
                />
              </div>

              {modalMode === 'm3u' ? (
                <>
                  <div className="space-y-1.5">
                    <label className="text-sm font-bold text-white">URL M3U / M3U8</label>
                    <input
                      type="url"
                      required
                      maxLength={BLUEPRINT_LIMITS.M3U_URL_MAX}
                      placeholder="https://server.example/playlist.m3u8"
                      value={plM3uUrl}
                      onChange={(e) => setPlM3uUrl(e.target.value)}
                      className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono text-white placeholder:text-slate-500"
                    />
                  </div>
                  <div className="space-y-1.5">
                    <label className="text-sm font-bold text-white">
                      {t(lang, 'XMLTV EPG URL (optional)', 'URL EPG XMLTV (optionnelle)')}
                    </label>
                    <input
                      type="url"
                      maxLength={BLUEPRINT_LIMITS.EPG_URL_MAX}
                      placeholder="https://server.example/epg.xml.gz"
                      value={plEpgUrl}
                      onChange={(e) => setPlEpgUrl(e.target.value)}
                      className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono text-white placeholder:text-slate-500"
                    />
                  </div>
                </>
              ) : (
                <>
                  <div className="space-y-1.5">
                    <label className="text-sm font-bold text-white">
                      {t(lang, 'Server URL', 'URL Serveur')}
                    </label>
                    <input
                      type="url"
                      required
                      maxLength={BLUEPRINT_LIMITS.SERVER_URL_MAX}
                      placeholder="http://portal.example.com:8080"
                      value={plServerUrl}
                      onChange={(e) => setPlServerUrl(e.target.value)}
                      className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono text-white placeholder:text-slate-500"
                    />
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div className="space-y-1.5">
                      <label className="text-sm font-bold text-white">
                        {t(lang, 'Username', 'Identifiant')}
                      </label>
                      <input
                        type="text"
                        required
                        maxLength={BLUEPRINT_LIMITS.USERNAME_MAX}
                        value={plUsername}
                        onChange={(e) => setPlUsername(e.target.value)}
                        className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base text-white"
                      />
                    </div>
                    <div className="space-y-1.5">
                      <label className="text-sm font-bold text-white">
                        {t(lang, 'Password', 'Mot de passe')}
                      </label>
                      <div className="relative">
                        <input
                          type={showPlPassword ? 'text' : 'password'}
                          required
                          maxLength={BLUEPRINT_LIMITS.PASSWORD_MAX}
                          value={plPassword}
                          onChange={(e) => setPlPassword(e.target.value)}
                          className="w-full px-4 py-3 pr-11 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base text-white"
                        />
                        <button
                          type="button"
                          onClick={() => setShowPlPassword((prev) => !prev)}
                          aria-label={t(lang, 'Toggle password visibility', 'Afficher/masquer le mot de passe')}
                          className="absolute right-3 top-1/2 -translate-y-1/2 text-[#94A3B8] hover:text-[#00E5FF] cursor-pointer"
                        >
                          {showPlPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                        </button>
                      </div>
                    </div>
                  </div>
                </>
              )}

              <div className="space-y-2.5 pt-2">
                <label className="flex items-center gap-3 text-sm sm:text-base font-medium text-white cursor-pointer">
                  <input
                    type="checkbox"
                    checked={plPinProtected}
                    onChange={(e) => setPlPinProtected(e.target.checked)}
                    className="w-4 h-4 rounded accent-[#00E5FF]"
                  />
                  {t(
                    lang,
                    'Protect this playlist with parental PIN code',
                    'Protéger cette playlist par code PIN parental'
                  )}
                </label>
                <label className="flex items-center gap-3 text-sm sm:text-base font-medium text-white cursor-pointer">
                  <input
                    type="checkbox"
                    checked={plDefault}
                    onChange={(e) => setPlDefault(e.target.checked)}
                    className="w-4 h-4 rounded accent-[#00E5FF]"
                  />
                  {t(
                    lang,
                    'Set as default playlist on launch',
                    'Définir comme playlist chargée par défaut'
                  )}
                </label>
              </div>

              {plError && (
                <div className="text-sm font-semibold text-pink-200 bg-pink-500/15 border border-pink-500/40 rounded-xl px-4 py-3">
                  {plError}
                </div>
              )}

              <div className="flex items-center justify-end gap-3 pt-4 border-t border-[#1E293B]">
                <button
                  type="button"
                  onClick={() => setModalMode(null)}
                  className="px-4 py-2.5 text-sm font-bold text-[#94A3B8] hover:text-white cursor-pointer"
                >
                  {t(lang, 'Cancel', 'Annuler')}
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-6 py-2.5 diamond-gradient-cta text-white text-sm font-bold rounded-xl transition-all cursor-pointer"
                >
                  {submitting
                    ? t(lang, 'Saving...', 'Enregistrement...')
                    : t(lang, 'Save', 'Enregistrer')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </section>
  );
};

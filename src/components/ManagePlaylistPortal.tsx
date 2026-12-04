import React, { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Check,
  Cloud,
  Edit3,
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
  DEMO_DEVICE_KEY,
  DEMO_MAC,
  formatMacInput,
  generateRandomDeviceKey,
  getLicenseLabel,
  getPlatformLabel,
  isValidDeviceKey,
  isValidMac,
  isValidPin,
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

interface ManagePlaylistPortalProps {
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

function useCountdown(expiresAt: string, active: boolean): string {
  const [text, setText] = useState('');

  useEffect(() => {
    if (!active || !expiresAt || expiresAt === 'LIFETIME') {
      setText('');
      return;
    }

    const compute = () => {
      const target = new Date(expiresAt).getTime();
      const diff = target - Date.now();
      if (Number.isNaN(target) || diff <= 0) {
        setText('0j 00h 00m 00s');
        return;
      }
      const days = Math.floor(diff / (1000 * 60 * 60 * 24));
      const hours = Math.floor((diff / (1000 * 60 * 60)) % 24);
      const mins = Math.floor((diff / (1000 * 60)) % 60);
      const secs = Math.floor((diff / 1000) % 60);
      setText(
        `${days}j ${String(hours).padStart(2, '0')}h ${String(mins).padStart(2, '0')}m ${String(secs).padStart(2, '0')}s`
      );
    };

    compute();
    const timer = setInterval(compute, 1000);
    return () => clearInterval(timer);
  }, [expiresAt, active]);

  return text;
}

export const ManagePlaylistPortal: React.FC<ManagePlaylistPortalProps> = ({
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
  const [regMac, setRegMac] = useState('00:1A:79:');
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
  const [plPinProtected, setPlPinProtected] = useState(false);
  const [plDefault, setPlDefault] = useState(false);
  const [plError, setPlError] = useState('');

  // Remote settings feedback
  const [customPin, setCustomPin] = useState('');
  const [settingsFeedback, setSettingsFeedback] = useState('');

  const countdown = useCountdown(
    connectedDevice?.expiresAt ?? '',
    connectedDevice?.licenseType === 'trial_7_days'
  );

  const showFeedback = (msg: string) => {
    setSettingsFeedback(msg);
    setTimeout(() => setSettingsFeedback(''), 3200);
  };

  const handleLoginSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoginError('');
    if (!isValidMac(macInput)) {
      setLoginError('Format d’adresse MAC invalide. Exemple attendu : 00:1A:79:11:22:33');
      return;
    }
    if (!isValidDeviceKey(keyInput)) {
      setLoginError('La Device Key doit contenir exactement 6 chiffres.');
      return;
    }

    setSubmitting(true);
    try {
      const res = await onConnectDevice(macInput, keyInput);
      if (!res.ok) {
        setLoginError(res.error || 'Appareil introuvable ou Device Key incorrecte.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleQuickDemoLogin = async () => {
    setMacInput(DEMO_MAC);
    setKeyInput(DEMO_DEVICE_KEY);
    setLoginError('');
    setSubmitting(true);
    try {
      const res = await onConnectDevice(DEMO_MAC, DEMO_DEVICE_KEY);
      if (!res.ok) {
        setLoginError(res.error || 'Impossible de charger l’appareil de démonstration.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleRegisterSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoginError('');
    if (!isValidMac(regMac)) {
      setLoginError('Adresse MAC invalide pour le nouvel appareil.');
      return;
    }
    if (!isValidDeviceKey(regKey)) {
      setLoginError('Device Key à 6 chiffres requise.');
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
        setLoginError(res.error || 'Impossible d’enregistrer cet appareil.');
      } else {
        setShowRegisterForm(false);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const openPlaylistModal = (type: PlaylistType, existing?: DiamondPlaylist) => {
    setPlError('');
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
      setPlError(`Le nom de la playlist est requis (max ${BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX} caractères).`);
      return;
    }

    if (modalMode === 'm3u') {
      if (!plM3uUrl.trim() || !/^https?:\/\/.+/i.test(plM3uUrl.trim())) {
        setPlError('Veuillez saisir une URL M3U / M3U8 valide (commençant par http:// ou https://).');
        return;
      }
    } else {
      if (!plServerUrl.trim() || !/^https?:\/\/.+/i.test(plServerUrl.trim())) {
        setPlError('Veuillez saisir une URL serveur Xtream valide (ex: http://serveur.com:8080).');
        return;
      }
      if (!plUsername.trim() || !plPassword.trim()) {
        setPlError('L’identifiant et le mot de passe Xtream Codes sont obligatoires.');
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
          ? 'Playlist mise à jour et synchronisée avec votre téléviseur.'
          : 'Nouvelle playlist ajoutée et synchronisée vers l’application.'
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
      <section className="max-w-7xl mx-auto px-6 py-12 lg:py-16">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 items-start">
          {/* Left Login Form Card */}
          <div className="lg:col-span-6 rounded-2xl bg-[#F8FAFC] border border-slate-200 p-8 sm:p-10 space-y-7 shadow-xs">
            <div className="space-y-3">
              <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#1D4ED8]">
                Portail Client Diamond+ · Synchronisation Bidirectionnelle TV ↔ Web
              </div>
              <h1 className="text-2xl sm:text-3xl font-extrabold text-[#0F172A] tracking-tight">
                Connexion par Adresse MAC &amp; Device Key
              </h1>
              <p className="text-base text-slate-600 leading-relaxed">
                Saisissez l’Adresse MAC et la Device Key à 6 chiffres affichées dans votre
                application Diamond+. Retrouvez ici toutes les playlists ajoutées depuis votre
                application TV et ajoutez-en de nouvelles à distance.
              </p>
            </div>

            {!showRegisterForm ? (
              <form onSubmit={handleLoginSubmit} className="space-y-5">
                <div className="space-y-2">
                  <label htmlFor="mac-input" className="block text-base font-bold text-[#0F172A]">
                    Adresse MAC Permanente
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
                    className="w-full px-4 py-3.5 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-[#0F172A] font-mono font-bold text-lg tracking-wider tabular-nums placeholder:text-slate-400"
                  />
                </div>

                <div className="space-y-2">
                  <label htmlFor="key-input" className="block text-base font-bold text-[#0F172A]">
                    Device Key (6 chiffres)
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
                    className="w-full px-4 py-3.5 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-[#0F172A] font-mono font-bold text-lg tracking-[0.25em] tabular-nums placeholder:text-slate-400"
                  />
                </div>

                {loginError && (
                  <div
                    role="alert"
                    className="text-sm font-semibold text-red-700 bg-red-50 border border-red-200 rounded-xl px-4 py-3"
                  >
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting || isLoading}
                  className="w-full py-4 px-5 bg-[#1D4ED8] hover:bg-[#1E40AF] disabled:opacity-60 text-white text-base font-bold rounded-xl transition-colors cursor-pointer"
                >
                  {submitting ? 'Connexion en cours...' : 'Accéder à mes Playlists synchronisées'}
                </button>

                <div className="pt-3 flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 border-t border-slate-200">
                  <button
                    type="button"
                    onClick={handleQuickDemoLogin}
                    className="text-sm font-bold text-[#1D4ED8] hover:underline transition-colors text-left py-2 cursor-pointer"
                  >
                    Tester avec la MAC de démo ({DEMO_MAC} · {DEMO_DEVICE_KEY})
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setLoginError('');
                      setShowRegisterForm(true);
                    }}
                    className="text-sm font-bold text-slate-600 hover:text-[#0F172A] transition-colors py-2 cursor-pointer whitespace-nowrap"
                  >
                    + Enregistrer une nouvelle MAC
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={handleRegisterSubmit} className="space-y-5">
                <div className="flex items-center justify-between">
                  <h2 className="text-lg font-extrabold text-[#0F172A]">
                    Enregistrer un appareil (Essai {portalSettings.trialDays} jours)
                  </h2>
                  <button
                    type="button"
                    onClick={() => setShowRegisterForm(false)}
                    className="text-sm font-bold text-[#1D4ED8] hover:underline cursor-pointer"
                  >
                    Retour connexion
                  </button>
                </div>

                <div className="space-y-2">
                  <label className="block text-base font-bold text-[#0F172A]">
                    Nouvelle Adresse MAC
                  </label>
                  <input
                    type="text"
                    value={regMac}
                    onChange={(e) => setRegMac(formatMacInput(e.target.value))}
                    placeholder="00:1A:79:12:34:56"
                    maxLength={17}
                    className="w-full px-4 py-3.5 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-[#0F172A] font-mono font-bold tabular-nums"
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div className="space-y-2">
                    <label className="block text-base font-bold text-[#0F172A]">Device Key</label>
                    <input
                      type="text"
                      value={regKey}
                      onChange={(e) =>
                        setRegKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))
                      }
                      maxLength={6}
                      className="w-full px-4 py-3.5 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-[#0F172A] font-mono font-bold tabular-nums"
                    />
                  </div>
                  <div className="space-y-2">
                    <label className="block text-base font-bold text-[#0F172A]">Plateforme</label>
                    <select
                      value={regPlatform}
                      onChange={(e) => setRegPlatform(e.target.value as DevicePlatform)}
                      className="w-full px-4 py-3.5 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-[#0F172A] text-base font-semibold"
                    >
                      <option value="android_tv">Android TV</option>
                      <option value="google_tv">Google TV</option>
                      <option value="fire_tv">Amazon Fire Stick</option>
                      <option value="nvidia_shield">Nvidia Shield TV</option>
                      <option value="android_mobile">Android Mobile / Tablette</option>
                    </select>
                  </div>
                </div>

                {loginError && (
                  <div className="text-sm font-semibold text-red-700 bg-red-50 border border-red-200 rounded-xl px-4 py-3">
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting}
                  className="w-full py-4 px-5 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-base font-bold rounded-xl transition-colors cursor-pointer"
                >
                  {submitting ? 'Enregistrement...' : 'Créer et connecter l’appareil'}
                </button>
              </form>
            )}
          </div>

          {/* Right Panel: Bidirectional Sync + Permanent Identity Info + Recent Devices */}
          <div className="lg:col-span-6 space-y-6">
            <div className="rounded-2xl bg-[#F8FAFC] border border-slate-200 p-7 space-y-5">
              <div className="space-y-2">
                <div className="text-lg font-extrabold text-[#0F172A] flex items-center gap-2">
                  <Cloud className="w-5 h-5 text-[#1D4ED8]" />
                  Synchronisation Bidirectionnelle App TV ↔ Site Web
                </div>
                <p className="text-sm sm:text-base text-slate-600 leading-relaxed">
                  Votre Adresse MAC et votre Device Key sont permanentes : même après une
                  désinstallation et réinstallation de l’application, votre client retrouve la même
                  MAC, la même Device Key et toutes ses playlists.
                </p>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 pt-4 border-t border-slate-200">
                <div className="space-y-1.5">
                  <div className="text-sm font-mono font-bold text-[#D97706]">
                    01. Ajout sur TV
                  </div>
                  <p className="text-sm text-slate-600 leading-relaxed">
                    Toute playlist ajoutée dans l’application Android TV est automatiquement
                    synchronisée ici sur votre compte Web.
                  </p>
                </div>
                <div className="space-y-1.5">
                  <div className="text-sm font-mono font-bold text-[#D97706]">
                    02. Ajout sur Web
                  </div>
                  <p className="text-sm text-slate-600 leading-relaxed">
                    Ajoutez un lien M3U ou Xtream Codes depuis ce site : il apparaît immédiatement
                    sur votre téléviseur.
                  </p>
                </div>
                <div className="space-y-1.5">
                  <div className="text-sm font-mono font-bold text-[#D97706]">
                    03. Réinstallation
                  </div>
                  <p className="text-sm text-slate-600 leading-relaxed">
                    En cas de réinstallation de l’application, la MAC, la Device Key et les
                    playlists sont restaurées automatiquement.
                  </p>
                </div>
              </div>
            </div>

            <div className="rounded-2xl bg-[#F8FAFC] border border-slate-200 p-7 space-y-4">
              <div className="flex items-center justify-between">
                <h2 className="text-base font-extrabold text-[#0F172A]">
                  Appareils récents ({devices.length})
                </h2>
                <span className="text-xs font-bold text-slate-500">Accès rapide</span>
              </div>

              {devices.length === 0 ? (
                <p className="text-sm text-slate-600 py-4">
                  Aucun appareil mémorisé sur ce navigateur. Saisissez votre Adresse MAC et votre
                  Device Key à gauche pour accéder à vos playlists synchronisées.
                </p>
              ) : (
                <div className="divide-y divide-slate-200 border-t border-slate-200">
                  {devices.map((dev) => (
                    <div
                      key={dev.id}
                      className="py-4 flex flex-wrap items-center justify-between gap-3"
                    >
                      <div className="space-y-0.5">
                        <div className="font-mono text-base font-bold text-[#0F172A] tabular-nums">
                          {dev.macAddress}
                        </div>
                        <div className="text-sm text-slate-600">
                          Clé :{' '}
                          <span className="font-mono font-bold text-[#0F172A]">
                            {dev.deviceKey}
                          </span>{' '}
                          · {getPlatformLabel(dev.platform)} · {getLicenseLabel(dev.licenseType)}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          setMacInput(dev.macAddress);
                          setKeyInput(dev.deviceKey);
                          void onConnectDevice(dev.macAddress, dev.deviceKey);
                        }}
                        className="px-4 py-2 bg-white hover:bg-slate-100 border border-slate-300 text-sm font-bold text-[#1D4ED8] rounded-xl transition-colors whitespace-nowrap cursor-pointer"
                      >
                        Ouvrir
                      </button>
                    </div>
                  ))}
                </div>
              )}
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
      ? 'Illimitée (À vie)'
      : new Date(connectedDevice.expiresAt).toLocaleDateString('fr-FR', {
          day: '2-digit',
          month: 'long',
          year: 'numeric',
        });

  const licenseAccent =
    connectedDevice.licenseType === 'expired'
      ? 'text-red-600'
      : connectedDevice.licenseType === 'trial_7_days'
        ? 'text-[#D97706]'
        : 'text-emerald-700';

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-8">
      {/* Device Summary Bar */}
      <div className="rounded-2xl bg-[#F8FAFC] border border-slate-200 p-6 sm:p-8 space-y-6 shadow-xs">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6">
          <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-slate-600">
              <span className="text-emerald-700 font-bold">
                Appareil synchronisé (TV ↔ Site Web)
              </span>
              <span aria-hidden="true">·</span>
              <span>{getPlatformLabel(connectedDevice.platform)}</span>
              <span aria-hidden="true">·</span>
              <span>MAC &amp; Device Key permanentes</span>
            </div>
            <div className="flex flex-wrap items-baseline gap-4">
              <h1 className="text-2xl sm:text-3xl font-extrabold font-mono text-[#0F172A] tracking-wider tabular-nums">
                {connectedDevice.macAddress}
              </h1>
              <span className="text-base text-[#D97706] font-mono font-bold tabular-nums">
                Device Key : {connectedDevice.deviceKey}
              </span>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-3">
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
                className="inline-flex items-center gap-2 px-4 py-2.5 bg-emerald-50 hover:bg-emerald-100 border border-emerald-300 text-sm font-bold text-emerald-800 rounded-xl transition-colors whitespace-nowrap cursor-pointer disabled:opacity-50"
              >
                <RefreshCw className={`w-4 h-4 ${syncingApk ? 'animate-spin' : ''}`} />
                {syncingApk ? 'Synchronisation...' : 'Synchroniser vers l’App TV'}
              </button>
            )}
            <button
              type="button"
              onClick={() => onNavigate('tv-preview')}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-white hover:bg-slate-100 border border-slate-300 text-sm font-bold text-[#0F172A] rounded-xl transition-colors whitespace-nowrap cursor-pointer"
            >
              <Tv className="w-4 h-4 text-[#1D4ED8]" />
              Aperçu TV
            </button>
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#1D4ED8] hover:bg-[#1E40AF] text-sm font-bold text-white rounded-xl transition-colors whitespace-nowrap cursor-pointer"
            >
              Activer / Prolonger
            </button>
            <button
              type="button"
              onClick={onDisconnectDevice}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-white hover:bg-slate-100 border border-slate-300 text-sm font-bold text-slate-700 rounded-xl transition-colors whitespace-nowrap cursor-pointer"
            >
              <LogOut className="w-4 h-4" />
              Changer d’appareil
            </button>
          </div>
        </div>

        {/* License Metrics Strip */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-6 pt-6 border-t border-slate-200">
          <div>
            <div className="text-sm font-semibold text-slate-500">Statut de la licence</div>
            <div className={`text-xl font-extrabold mt-1 ${licenseAccent}`}>
              {getLicenseLabel(connectedDevice.licenseType)}
            </div>
          </div>
          <div>
            <div className="text-sm font-semibold text-slate-500">
              {connectedDevice.licenseType === 'trial_7_days'
                ? 'Compte à rebours essai'
                : 'Date d’expiration'}
            </div>
            <div className="text-xl font-extrabold text-[#0F172A] font-mono tabular-nums mt-1">
              {connectedDevice.licenseType === 'trial_7_days' && countdown
                ? countdown
                : formattedExpiry}
            </div>
          </div>
          <div>
            <div className="text-sm font-semibold text-slate-500">
              Playlists synchronisées · Code PIN
            </div>
            <div className="text-xl font-extrabold text-[#0F172A] font-mono tabular-nums mt-1">
              {playlists.length} active{playlists.length > 1 ? 's' : ''} · PIN{' '}
              {connectedDevice.parentalPin}
            </div>
          </div>
        </div>

        {(connectedDevice.licenseType === 'trial_7_days' ||
          connectedDevice.licenseType === 'expired') && (
          <div
            className={`rounded-xl px-5 py-4 border flex flex-col sm:flex-row sm:items-center justify-between gap-4 ${
              connectedDevice.licenseType === 'expired'
                ? 'bg-red-50 border-red-300 text-red-900'
                : 'bg-amber-50/70 border-amber-300 text-[#0F172A]'
            }`}
          >
            <div className="space-y-1">
              <div className="text-xs font-mono uppercase tracking-wider text-[#B45309] font-bold">
                {connectedDevice.licenseType === 'expired'
                  ? `PÉRIODE D’ESSAI ${portalSettings.trialDays} JOURS EXPIRÉE — APPAREIL VERROUILLÉ`
                  : `PÉRIODE D’ESSAI GRATUIT ${portalSettings.trialDays} JOURS EN COURS`}
              </div>
              <p className="text-sm sm:text-base text-slate-700">
                {connectedDevice.licenseType === 'expired'
                  ? `Votre essai de ${portalSettings.trialDays} jours est terminé. Activez maintenant votre licence 1 An (${portalSettings.priceYearlyMad} / ${portalSettings.priceYearlyEur}) ou À vie (${portalSettings.priceLifetimeMad} / ${portalSettings.priceLifetimeEur}) pour débloquer immédiatement votre application TV.`
                  : `À la fin de vos ${portalSettings.trialDays} jours d’essai, l’application TV demandera l’activation. Vous pouvez activer votre licence 1 An ou À vie dès maintenant sans perdre vos playlists.`}
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="px-5 py-3 bg-[#D97706] hover:bg-[#B45309] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              Activer ma Licence (1 An / À vie)
            </button>
          </div>
        )}
      </div>

      {settingsFeedback && (
        <div className="rounded-xl bg-blue-50 border border-blue-200 px-5 py-3.5 text-base font-semibold text-[#1D4ED8] flex items-center gap-2.5">
          <Check className="w-5 h-5 shrink-0" />
          <span>{settingsFeedback}</span>
        </div>
      )}

      {/* Main Workspace Grid: Playlists Manager + Remote App Settings */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Playlists Manager (8 columns) */}
        <div className="lg:col-span-8 rounded-2xl bg-white border border-slate-200 overflow-hidden shadow-xs">
          <div className="p-6 border-b border-slate-200 bg-[#F8FAFC] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <h2 className="text-xl font-extrabold text-[#0F172A]">
                Playlists Synchronisées (Application TV &amp; Site Web)
              </h2>
              <p className="text-sm text-slate-600 mt-0.5">
                Les playlists ajoutées depuis votre application Android TV ou depuis ce site
                s’affichent ici et sont conservées même après réinstallation.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2.5">
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-1.5 px-4 py-2.5 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                Ajouter M3U
              </button>
              <button
                type="button"
                onClick={() => openPlaylistModal('xtream')}
                className="inline-flex items-center gap-1.5 px-4 py-2.5 bg-white hover:bg-slate-100 border border-slate-300 text-[#0F172A] text-sm font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                <Server className="w-4 h-4 text-[#1D4ED8]" />
                Ajouter Xtream Codes
              </button>
            </div>
          </div>

          {playlists.length === 0 ? (
            <div className="p-12 text-center space-y-4">
              <div className="text-lg font-extrabold text-[#0F172A]">
                Aucune playlist attachée à cet appareil
              </div>
              <p className="text-sm sm:text-base text-slate-600 max-w-md mx-auto">
                Ajoutez votre propre lien M3U/M3U8 ou vos identifiants Xtream Codes ici ou depuis
                l’application Android TV : tout sera synchronisé automatiquement.
              </p>
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-2 px-5 py-3 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-xl cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                Ajouter ma première playlist
              </button>
            </div>
          ) : (
            <div className="divide-y divide-slate-200">
              {playlists.map((pl) => (
                <div
                  key={pl.id}
                  className="p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4 hover:bg-[#F8FAFC] transition-colors"
                >
                  <div className="space-y-1.5 min-w-0">
                    <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
                      <span className="text-lg font-extrabold text-[#0F172A] truncate">
                        {pl.name}
                      </span>
                      <span className="text-xs font-mono font-bold text-[#1D4ED8]">
                        {pl.type === 'm3u' ? 'M3U / M3U8' : 'Xtream API'}
                      </span>
                      {pl.isDefault && (
                        <span className="text-xs text-emerald-700 font-bold">
                          · Active par défaut
                        </span>
                      )}
                      {pl.isPinProtected && (
                        <span className="inline-flex items-center gap-1 text-xs font-bold text-[#D97706]">
                          · <Lock className="w-3.5 h-3.5" /> Protégée par PIN
                        </span>
                      )}
                    </div>

                    <div className="text-sm text-slate-600 font-mono truncate max-w-xl">
                      {pl.type === 'm3u'
                        ? pl.m3uUrl
                        : `${pl.serverUrl} · utilisateur : ${pl.username}`}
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
                          showFeedback(`« ${pl.name} » définie comme playlist par défaut.`);
                        }}
                        title="Définir par défaut"
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-300 text-xs font-bold text-[#0F172A] rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                      >
                        <Star className="w-3.5 h-3.5 text-[#1D4ED8]" />
                        Par défaut
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => openPlaylistModal(pl.type, pl)}
                      title="Modifier"
                      className="p-2.5 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-300 text-slate-700 hover:text-[#0F172A] rounded-lg transition-colors cursor-pointer"
                    >
                      <Edit3 className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={async () => {
                        await onDeletePlaylist(pl.id);
                        showFeedback(`Playlist « ${pl.name} » supprimée.`);
                      }}
                      title="Supprimer"
                      className="p-2.5 bg-[#F8FAFC] hover:bg-red-50 border border-slate-300 hover:border-red-300 text-slate-700 hover:text-red-700 rounded-lg transition-colors cursor-pointer"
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
        <div className="lg:col-span-4 rounded-2xl bg-[#F8FAFC] border border-slate-200 p-6 space-y-6">
          <div>
            <h2 className="text-xl font-extrabold text-[#0F172A]">Réglages à distance TV</h2>
            <p className="text-sm text-slate-600 mt-0.5">
              Poussez des commandes directement vers l’application Android TV.
            </p>
          </div>

          {/* Parental PIN Control */}
          <div className="space-y-3 pt-4 border-t border-slate-200">
            <div className="flex items-center justify-between">
              <span className="text-base font-bold text-[#0F172A] flex items-center gap-2">
                <Shield className="w-4 h-4 text-[#1D4ED8]" />
                Code PIN parental
              </span>
              <span className="font-mono text-sm font-bold text-slate-700 tabular-nums">
                Actuel : {connectedDevice.parentalPin}
              </span>
            </div>

            <div className="flex items-center gap-2">
              <input
                type="text"
                inputMode="numeric"
                maxLength={4}
                placeholder="Nouveau PIN (4 chiffres)"
                value={customPin}
                onChange={(e) => setCustomPin(e.target.value.replace(/[^0-9]/g, '').slice(0, 4))}
                className="flex-1 px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
              />
              <button
                type="button"
                disabled={!isValidPin(customPin)}
                onClick={async () => {
                  if (!isValidPin(customPin)) return;
                  await onUpdateDeviceSettings({ parentalPin: customPin });
                  setCustomPin('');
                  showFeedback(`Code PIN parental mis à jour (${customPin}).`);
                }}
                className="px-4 py-2.5 bg-[#1D4ED8] hover:bg-[#1E40AF] disabled:opacity-40 text-white text-sm font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
              >
                Appliquer
              </button>
            </div>

            <button
              type="button"
              onClick={async () => {
                await onUpdateDeviceSettings({ parentalPin: '0000' });
                showFeedback('Code PIN parental réinitialisé à 0000 sur votre appareil.');
              }}
              className="w-full inline-flex items-center justify-center gap-2 px-3.5 py-2.5 bg-white hover:bg-slate-100 border border-slate-300 text-sm font-bold text-[#0F172A] rounded-lg transition-colors cursor-pointer"
            >
              <KeyRound className="w-4 h-4 text-[#1D4ED8]" />
              Réinitialiser le PIN par défaut (0000)
            </button>
          </div>

          {/* TV Theme */}
          <div className="space-y-2.5 pt-4 border-t border-slate-200">
            <label className="text-base font-bold text-[#0F172A] flex items-center gap-2">
              <Palette className="w-4 h-4 text-[#1D4ED8]" />
              Thème par défaut de l’app TV
            </label>
            <select
              value={connectedDevice.theme}
              onChange={async (e) => {
                const theme = e.target.value as AppTheme;
                await onUpdateDeviceSettings({ theme });
                showFeedback('Thème TV mis à jour à distance.');
              }}
              className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-sm font-semibold text-[#0F172A]"
            >
              <option value="sapphire_dark">Sapphire Dark (Défaut Diamond+)</option>
              <option value="obsidian_pro">Obsidian Pro OLED</option>
              <option value="midnight_cinema">Midnight Cinema</option>
            </select>
          </div>

          {/* Stream Format & Language */}
          <div className="grid grid-cols-2 gap-3 pt-4 border-t border-slate-200">
            <div className="space-y-1.5">
              <label className="text-sm font-bold text-slate-700">Format de flux</label>
              <select
                value={connectedDevice.streamFormat}
                onChange={async (e) => {
                  await onUpdateDeviceSettings({ streamFormat: e.target.value as StreamFormat });
                  showFeedback('Format de flux mis à jour.');
                }}
                className="w-full px-3 py-2.5 rounded-lg bg-white border border-slate-300 text-sm text-[#0F172A] font-mono font-bold"
              >
                <option value="m3u8">HLS (.m3u8)</option>
                <option value="ts">MPEG-TS (.ts)</option>
              </select>
            </div>
            <div className="space-y-1.5">
              <label className="text-sm font-bold text-slate-700">Langue TV</label>
              <select
                value={connectedDevice.language}
                onChange={async (e) => {
                  await onUpdateDeviceSettings({ language: e.target.value as AppLanguage });
                  showFeedback('Langue de l’application TV enregistrée.');
                }}
                className="w-full px-3 py-2.5 rounded-lg bg-white border border-slate-300 text-sm font-semibold text-[#0F172A]"
              >
                <option value="fr">Français (FR)</option>
                <option value="en">English (EN)</option>
                <option value="ar">العربية (AR)</option>
                <option value="es">Español (ES)</option>
              </select>
            </div>
          </div>

          {/* Clear Remote Cache */}
          <div className="space-y-2 pt-4 border-t border-slate-200">
            <button
              type="button"
              onClick={async () => {
                await onUpdateDeviceSettings({ cacheClearedAt: new Date().toISOString() });
                showFeedback('Commande de vidage du cache Room / EPG envoyée à l’appareil.');
              }}
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 bg-white hover:bg-slate-100 border border-slate-300 text-sm font-bold text-[#0F172A] rounded-lg transition-colors cursor-pointer"
            >
              <RefreshCw className="w-4 h-4 text-[#1D4ED8]" />
              Vider le cache de l’application TV
            </button>
            {connectedDevice.cacheClearedAt && (
              <div className="text-xs text-slate-500 text-center font-mono tabular-nums">
                Dernier nettoyage :{' '}
                {new Date(connectedDevice.cacheClearedAt).toLocaleString('fr-FR')}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Add / Edit Playlist Modal */}
      {modalMode && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-xs flex items-center justify-center p-4"
        >
          <div className="w-full max-w-lg rounded-2xl bg-white border border-slate-200 p-6 sm:p-8 space-y-5 shadow-xl">
            <div className="flex items-center justify-between">
              <h3 className="text-xl font-extrabold text-[#0F172A]">
                {editingPlaylist
                  ? 'Modifier la playlist'
                  : modalMode === 'm3u'
                    ? 'Ajouter une Playlist M3U / M3U8'
                    : 'Ajouter un portail Xtream Codes'}
              </h3>
              <button
                type="button"
                onClick={() => setModalMode(null)}
                className="p-1.5 text-slate-500 hover:text-[#0F172A] rounded-lg cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSavePlaylistSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-sm font-bold text-[#0F172A]">Nom de la playlist</label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX}
                  placeholder="Ex: Salon 4K Principal"
                  value={plName}
                  onChange={(e) => setPlName(e.target.value)}
                  className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base text-[#0F172A]"
                />
              </div>

              {modalMode === 'm3u' ? (
                <>
                  <div className="space-y-1.5">
                    <label className="text-sm font-bold text-[#0F172A]">URL M3U / M3U8</label>
                    <input
                      type="url"
                      required
                      maxLength={BLUEPRINT_LIMITS.M3U_URL_MAX}
                      placeholder="https://serveur.exemple/playlist.m3u8"
                      value={plM3uUrl}
                      onChange={(e) => setPlM3uUrl(e.target.value)}
                      className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-sm font-mono text-[#0F172A]"
                    />
                  </div>
                  <div className="space-y-1.5">
                    <label className="text-sm font-bold text-[#0F172A]">
                      URL EPG XMLTV (optionnelle)
                    </label>
                    <input
                      type="url"
                      maxLength={BLUEPRINT_LIMITS.EPG_URL_MAX}
                      placeholder="https://serveur.exemple/epg.xml.gz"
                      value={plEpgUrl}
                      onChange={(e) => setPlEpgUrl(e.target.value)}
                      className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-sm font-mono text-[#0F172A]"
                    />
                  </div>
                </>
              ) : (
                <>
                  <div className="space-y-1.5">
                    <label className="text-sm font-bold text-[#0F172A]">URL Serveur</label>
                    <input
                      type="url"
                      required
                      maxLength={BLUEPRINT_LIMITS.SERVER_URL_MAX}
                      placeholder="http://portail.exemple.com:8080"
                      value={plServerUrl}
                      onChange={(e) => setPlServerUrl(e.target.value)}
                      className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-sm font-mono text-[#0F172A]"
                    />
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div className="space-y-1.5">
                      <label className="text-sm font-bold text-[#0F172A]">Identifiant</label>
                      <input
                        type="text"
                        required
                        maxLength={BLUEPRINT_LIMITS.USERNAME_MAX}
                        value={plUsername}
                        onChange={(e) => setPlUsername(e.target.value)}
                        className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base text-[#0F172A]"
                      />
                    </div>
                    <div className="space-y-1.5">
                      <label className="text-sm font-bold text-[#0F172A]">Mot de passe</label>
                      <input
                        type="password"
                        required
                        maxLength={BLUEPRINT_LIMITS.PASSWORD_MAX}
                        value={plPassword}
                        onChange={(e) => setPlPassword(e.target.value)}
                        className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base text-[#0F172A]"
                      />
                    </div>
                  </div>
                </>
              )}

              <div className="space-y-2.5 pt-2">
                <label className="flex items-center gap-3 text-base font-medium text-[#0F172A] cursor-pointer">
                  <input
                    type="checkbox"
                    checked={plPinProtected}
                    onChange={(e) => setPlPinProtected(e.target.checked)}
                    className="w-4 h-4 rounded accent-[#1D4ED8]"
                  />
                  Protéger cette playlist par code PIN parental
                </label>
                <label className="flex items-center gap-3 text-base font-medium text-[#0F172A] cursor-pointer">
                  <input
                    type="checkbox"
                    checked={plDefault}
                    onChange={(e) => setPlDefault(e.target.checked)}
                    className="w-4 h-4 rounded accent-[#1D4ED8]"
                  />
                  Définir comme playlist chargée par défaut
                </label>
              </div>

              {plError && (
                <div className="text-sm font-semibold text-red-700 bg-red-50 border border-red-200 rounded-xl px-4 py-3">
                  {plError}
                </div>
              )}

              <div className="flex items-center justify-end gap-3 pt-4 border-t border-slate-200">
                <button
                  type="button"
                  onClick={() => setModalMode(null)}
                  className="px-4 py-2.5 text-sm font-bold text-slate-600 hover:text-[#0F172A] cursor-pointer"
                >
                  Annuler
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-6 py-2.5 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-xl transition-colors cursor-pointer"
                >
                  {submitting ? 'Enregistrement...' : 'Enregistrer'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </section>
  );
};

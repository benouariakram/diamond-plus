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
  type StreamFormat,
} from '../types/diamond';

interface ManagePlaylistPortalProps {
  authUser: User | null;
  devices: DiamondDevice[];
  connectedDevice: DiamondDevice | null;
  playlists: DiamondPlaylist[];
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
  authUser,
  devices,
  connectedDevice,
  playlists,
  isLoading,
  initialMac = '',
  initialKey = '',
  onSignInGoogle,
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
          : 'Nouvelle playlist ajoutée à votre appareil.'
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
          <div className="lg:col-span-6 rounded-2xl bg-[#12151E] border border-[#1F2433] p-8 sm:p-10 space-y-7">
            <div className="space-y-2.5">
              <div className="text-xs font-semibold uppercase tracking-wider text-[#F5A623]">
                Portail Client Diamond+ · Sans e-mail ni mot de passe
              </div>
              <h1 className="text-2xl sm:text-3xl font-bold text-white tracking-tight">
                Connexion par Adresse MAC &amp; Device Key
              </h1>
              <p className="text-sm text-slate-400 leading-relaxed">
                Saisissez uniquement l’Adresse MAC et la Device Key à 6 chiffres affichées dans votre
                application Diamond+ (TV, Firestick, Mobile ou Tablette). Vos playlists ajoutées ici
                sont transférées automatiquement vers votre appareil en temps réel.
              </p>
            </div>

            {!showRegisterForm ? (
              <form onSubmit={handleLoginSubmit} className="space-y-5">
                <div className="space-y-2">
                  <label htmlFor="mac-input" className="block text-sm font-medium text-slate-200">
                    Adresse MAC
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
                    className="w-full px-4 py-3 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-white font-mono text-base tracking-wider tabular-nums placeholder:text-slate-600"
                  />
                </div>

                <div className="space-y-2">
                  <label htmlFor="key-input" className="block text-sm font-medium text-slate-200">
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
                    className="w-full px-4 py-3 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-white font-mono text-base tracking-[0.25em] tabular-nums placeholder:text-slate-600"
                  />
                </div>

                {loginError && (
                  <div
                    role="alert"
                    className="text-xs text-red-300 bg-red-950/40 border border-red-900/60 rounded-lg px-4 py-3"
                  >
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting || isLoading}
                  className="w-full py-3.5 px-5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-60 text-white text-sm font-semibold rounded-xl transition-colors cursor-pointer"
                >
                  {submitting ? 'Connexion en cours...' : 'Accéder à mes Playlists'}
                </button>

                <div className="pt-2 flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 border-t border-[#1F2433]">
                  <button
                    type="button"
                    onClick={handleQuickDemoLogin}
                    className="text-xs font-medium text-[#38BDF8] hover:text-white transition-colors text-left py-2 cursor-pointer"
                  >
                    Tester avec la MAC de démo ({DEMO_MAC} · {DEMO_DEVICE_KEY})
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setLoginError('');
                      setShowRegisterForm(true);
                    }}
                    className="text-xs font-medium text-slate-300 hover:text-white transition-colors py-2 cursor-pointer whitespace-nowrap"
                  >
                    + Enregistrer une nouvelle MAC
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={handleRegisterSubmit} className="space-y-5">
                <div className="flex items-center justify-between">
                  <h2 className="text-base font-semibold text-white">
                    Enregistrer un nouvel appareil (Essai gratuit 15 jours)
                  </h2>
                  <button
                    type="button"
                    onClick={() => setShowRegisterForm(false)}
                    className="text-xs text-slate-400 hover:text-white cursor-pointer"
                  >
                    Retour connexion
                  </button>
                </div>

                <div className="space-y-2">
                  <label className="block text-sm font-medium text-slate-200">
                    Nouvelle Adresse MAC
                  </label>
                  <input
                    type="text"
                    value={regMac}
                    onChange={(e) => setRegMac(formatMacInput(e.target.value))}
                    placeholder="00:1A:79:12:34:56"
                    maxLength={17}
                    className="w-full px-4 py-3 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-white font-mono tabular-nums"
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <div className="space-y-2">
                    <label className="block text-sm font-medium text-slate-200">Device Key</label>
                    <input
                      type="text"
                      value={regKey}
                      onChange={(e) =>
                        setRegKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))
                      }
                      maxLength={6}
                      className="w-full px-4 py-3 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-white font-mono tabular-nums"
                    />
                  </div>
                  <div className="space-y-2">
                    <label className="block text-sm font-medium text-slate-200">Plateforme</label>
                    <select
                      value={regPlatform}
                      onChange={(e) => setRegPlatform(e.target.value as DevicePlatform)}
                      className="w-full px-4 py-3 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-white text-sm"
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
                  <div className="text-xs text-red-300 bg-red-950/40 border border-red-900/60 rounded-lg px-4 py-3">
                    {loginError}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={submitting}
                  className="w-full py-3.5 px-5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-xl transition-colors cursor-pointer"
                >
                  {submitting ? 'Enregistrement...' : 'Créer et connecter l’appareil'}
                </button>
              </form>
            )}
          </div>

          {/* Right Panel: Automatic Real-Time Sync Info + Recent Devices */}
          <div className="lg:col-span-6 space-y-6">
            <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-7 space-y-5">
              <div className="space-y-1.5">
                <div className="text-sm font-semibold text-white flex items-center gap-2">
                  <Cloud className="w-4 h-4 text-[#F5A623]" />
                  Synchronisation automatique Web → Application Diamond+
                </div>
                <p className="text-xs text-slate-400 leading-relaxed">
                  Aucun compte e-mail n’est nécessaire. Votre Adresse MAC et votre Device Key
                  servent de clé unique et sécurisée pour lier directement ce portail à votre
                  appareil.
                </p>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 pt-4 border-t border-[#1F2433]">
                <div className="space-y-1">
                  <div className="text-xs font-mono font-semibold text-[#F5A623]">01. Relevez</div>
                  <p className="text-xs text-slate-400 leading-relaxed">
                    Ouvrez Diamond+ sur votre TV, Firestick, mobile ou tablette et notez la MAC et
                    la Device Key.
                  </p>
                </div>
                <div className="space-y-1">
                  <div className="text-xs font-mono font-semibold text-[#F5A623]">02. Ajoutez</div>
                  <p className="text-xs text-slate-400 leading-relaxed">
                    Connectez-vous ici et ajoutez votre lien M3U ou vos identifiants Xtream Codes.
                  </p>
                </div>
                <div className="space-y-1">
                  <div className="text-xs font-mono font-semibold text-[#F5A623]">03. Regardez</div>
                  <p className="text-xs text-slate-400 leading-relaxed">
                    La playlist apparaît automatiquement sur votre application sans rien retaper à
                    la télécommande.
                  </p>
                </div>
              </div>
            </div>

            <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-7 space-y-4">
              <div className="flex items-center justify-between">
                <h2 className="text-sm font-semibold text-white">
                  Appareils récents ({devices.length})
                </h2>
                <span className="text-xs text-slate-400">Accès rapide</span>
              </div>

              {devices.length === 0 ? (
                <p className="text-xs text-slate-400 py-4">
                  Aucun appareil mémorisé sur ce navigateur. Saisissez votre Adresse MAC et votre
                  Device Key à gauche pour associer votre appareil.
                </p>
              ) : (
                <div className="divide-y divide-[#1F2433] border-t border-[#1F2433]">
                  {devices.map((dev) => (
                    <div
                      key={dev.id}
                      className="py-3.5 flex flex-wrap items-center justify-between gap-3"
                    >
                      <div className="space-y-0.5">
                        <div className="font-mono text-sm font-semibold text-white tabular-nums">
                          {dev.macAddress}
                        </div>
                        <div className="text-xs text-slate-400">
                          Clé : <span className="font-mono text-slate-200">{dev.deviceKey}</span> ·{' '}
                          {getPlatformLabel(dev.platform)} · {getLicenseLabel(dev.licenseType)}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          setMacInput(dev.macAddress);
                          setKeyInput(dev.deviceKey);
                          void onConnectDevice(dev.macAddress, dev.deviceKey);
                        }}
                        className="px-3.5 py-1.5 bg-[#08090D] hover:bg-[#1A2030] border border-[#1F2433] text-xs font-medium text-[#38BDF8] rounded-lg transition-colors whitespace-nowrap cursor-pointer"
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
      ? 'text-red-400'
      : connectedDevice.licenseType === 'trial_7_days'
        ? 'text-amber-400'
        : 'text-emerald-400';

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-8">
      {/* Device Summary Bar */}
      <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 sm:p-8 space-y-6">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6">
          <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-400">
              <span className="text-emerald-400 font-medium">Appareil lié en temps réel</span>
              <span aria-hidden="true">·</span>
              <span>{getPlatformLabel(connectedDevice.platform)}</span>
              <span aria-hidden="true">·</span>
              <span>Synchronisation Cloud Diamond+ active</span>
            </div>
            <div className="flex flex-wrap items-baseline gap-4">
              <h1 className="text-2xl sm:text-3xl font-bold font-mono text-white tracking-wider tabular-nums">
                {connectedDevice.macAddress}
              </h1>
              <span className="text-sm text-[#F5A623] font-mono font-semibold tabular-nums">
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
                className="inline-flex items-center gap-2 px-4 py-2.5 bg-emerald-600/20 hover:bg-emerald-600/30 border border-emerald-500/45 text-xs font-semibold text-emerald-300 rounded-lg transition-colors whitespace-nowrap cursor-pointer disabled:opacity-50"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${syncingApk ? 'animate-spin' : ''}`} />
                {syncingApk ? 'Synchronisation...' : 'Synchroniser vers l’App'}
              </button>
            )}
            <button
              type="button"
              onClick={() => onNavigate('tv-preview')}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-semibold text-white rounded-lg transition-colors whitespace-nowrap cursor-pointer"
            >
              <Tv className="w-4 h-4 text-[#38BDF8]" />
              Aperçu TV
            </button>
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-xs font-semibold text-white rounded-lg transition-colors whitespace-nowrap cursor-pointer"
            >
              Activer / Prolonger
            </button>
            <button
              type="button"
              onClick={onDisconnectDevice}
              className="inline-flex items-center gap-2 px-3.5 py-2.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-slate-300 rounded-lg transition-colors whitespace-nowrap cursor-pointer"
            >
              <LogOut className="w-3.5 h-3.5" />
              Changer d’appareil
            </button>
          </div>
        </div>

        {/* License Metrics Strip */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-6 pt-6 border-t border-[#1F2433]">
          <div>
            <div className="text-xs text-slate-400">Statut de la licence</div>
            <div className={`text-lg font-bold mt-1 ${licenseAccent}`}>
              {getLicenseLabel(connectedDevice.licenseType)}
            </div>
          </div>
          <div>
            <div className="text-xs text-slate-400">
              {connectedDevice.licenseType === 'trial_7_days'
                ? 'Compte à rebours essai'
                : 'Date d’expiration'}
            </div>
            <div className="text-lg font-bold text-white font-mono tabular-nums mt-1">
              {connectedDevice.licenseType === 'trial_7_days' && countdown
                ? countdown
                : formattedExpiry}
            </div>
          </div>
          <div>
            <div className="text-xs text-slate-400">Playlists configurées · Code PIN</div>
            <div className="text-lg font-bold text-white font-mono tabular-nums mt-1">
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
                ? 'bg-red-950/40 border-red-500/50 text-red-200'
                : 'bg-[#08090D] border-[#F5A623]/45 text-slate-200'
            }`}
          >
            <div className="space-y-1">
              <div className="text-xs font-mono uppercase tracking-wider text-[#F5A623] font-semibold">
                {connectedDevice.licenseType === 'expired'
                  ? 'PÉRIODE D’ESSAI 15 JOURS EXPIRÉE — APPAREIL VERROUILLÉ'
                  : 'PÉRIODE D’ESSAI GRATUIT 15 JOURS EN COURS'}
              </div>
              <p className="text-xs sm:text-sm text-slate-300">
                {connectedDevice.licenseType === 'expired'
                  ? 'Votre essai de 15 jours est terminé. Activez maintenant votre licence 1 An (40 MAD / 7,99 €) ou À vie (114,99 MAD / 14,99 €) pour débloquer immédiatement votre application TV.'
                  : 'À la fin de vos 15 jours d’essai, l’application TV demandera l’activation. Vous pouvez activer votre licence 1 An ou À vie dès maintenant sans perdre vos playlists.'}
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('activation')}
              className="px-4 py-2.5 bg-[#F5A623] hover:bg-[#D98E16] text-[#08090D] text-xs font-bold rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              Activer ma Licence (1 An / À vie)
            </button>
          </div>
        )}
      </div>

      {settingsFeedback && (
        <div className="rounded-xl bg-[#12151E] border border-[#38BDF8]/40 px-5 py-3.5 text-sm text-[#38BDF8] flex items-center gap-2.5">
          <Check className="w-4 h-4 shrink-0" />
          <span>{settingsFeedback}</span>
        </div>
      )}

      {/* Main Workspace Grid: Playlists Manager + Remote App Settings */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Playlists Manager (8 columns) */}
        <div className="lg:col-span-8 rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
          <div className="p-6 border-b border-[#1F2433] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <h2 className="text-lg font-bold text-white">Gestionnaire de Playlists</h2>
              <p className="text-xs text-slate-400 mt-0.5">
                Synchronisées automatiquement sur l’application Android TV au prochain lancement.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2.5">
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
              >
                <Plus className="w-3.5 h-3.5" />
                Ajouter une Playlist M3U
              </button>
              <button
                type="button"
                onClick={() => openPlaylistModal('xtream')}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-slate-100 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
              >
                <Server className="w-3.5 h-3.5 text-[#38BDF8]" />
                Ajouter Xtream Codes
              </button>
            </div>
          </div>

          {playlists.length === 0 ? (
            <div className="p-12 text-center space-y-4">
              <div className="text-sm font-medium text-white">
                Aucune playlist attachée à cet appareil
              </div>
              <p className="text-xs text-slate-400 max-w-md mx-auto">
                Ajoutez votre propre lien M3U/M3U8 ou vos identifiants Xtream Codes pour charger vos
                chaînes et VOD sur Diamond+.
              </p>
              <button
                type="button"
                onClick={() => openPlaylistModal('m3u')}
                className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                Ajouter ma première playlist
              </button>
            </div>
          ) : (
            <div className="divide-y divide-[#1F2433]">
              {playlists.map((pl) => (
                <div
                  key={pl.id}
                  className="p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4 hover:bg-[#171B27]/50 transition-colors"
                >
                  <div className="space-y-1.5 min-w-0">
                    <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
                      <span className="text-base font-semibold text-white truncate">
                        {pl.name}
                      </span>
                      <span className="text-xs text-[#38BDF8] font-mono">
                        {pl.type === 'm3u' ? 'M3U / M3U8' : 'Xtream API'}
                      </span>
                      {pl.isDefault && (
                        <span className="text-xs text-emerald-400 font-medium">
                          · Par défaut
                        </span>
                      )}
                      {pl.isPinProtected && (
                        <span className="inline-flex items-center gap-1 text-xs text-amber-400">
                          · <Lock className="w-3 h-3" /> Protégée par PIN
                        </span>
                      )}
                    </div>

                    <div className="text-xs text-slate-400 font-mono truncate max-w-xl">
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
                        className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-slate-200 rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                      >
                        <Star className="w-3.5 h-3.5 text-[#38BDF8]" />
                        Par défaut
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => openPlaylistModal(pl.type, pl)}
                      title="Modifier"
                      className="p-2 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-slate-300 hover:text-white rounded-lg transition-colors cursor-pointer"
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
                      className="p-2 bg-[#08090D] hover:bg-red-950/60 border border-[#1F2433] hover:border-red-900/60 text-slate-300 hover:text-red-300 rounded-lg transition-colors cursor-pointer"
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
        <div className="lg:col-span-4 rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-6">
          <div>
            <h2 className="text-lg font-bold text-white">Réglages à distance TV</h2>
            <p className="text-xs text-slate-400 mt-0.5">
              Poussez des commandes directement vers l’application Android TV.
            </p>
          </div>

          {/* Parental PIN Control */}
          <div className="space-y-3 pt-4 border-t border-[#1F2433]">
            <div className="flex items-center justify-between">
              <span className="text-sm font-medium text-white flex items-center gap-2">
                <Shield className="w-4 h-4 text-[#38BDF8]" />
                Code PIN parental
              </span>
              <span className="font-mono text-xs text-slate-300 tabular-nums">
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
                className="flex-1 px-3 py-2 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-xs font-mono text-white tabular-nums"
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
                className="px-3 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-40 text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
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
              className="w-full inline-flex items-center justify-center gap-2 px-3.5 py-2 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-slate-200 rounded-lg transition-colors cursor-pointer"
            >
              <KeyRound className="w-3.5 h-3.5 text-[#38BDF8]" />
              Réinitialiser le PIN par défaut (0000)
            </button>
          </div>

          {/* TV Theme */}
          <div className="space-y-2.5 pt-4 border-t border-[#1F2433]">
            <label className="text-sm font-medium text-white flex items-center gap-2">
              <Palette className="w-4 h-4 text-[#38BDF8]" />
              Thème par défaut de l’app TV
            </label>
            <select
              value={connectedDevice.theme}
              onChange={async (e) => {
                const theme = e.target.value as AppTheme;
                await onUpdateDeviceSettings({ theme });
                showFeedback('Thème TV mis à jour à distance.');
              }}
              className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-xs text-white"
            >
              <option value="sapphire_dark">Sapphire Dark (Défaut Diamond+)</option>
              <option value="obsidian_pro">Obsidian Pro OLED</option>
              <option value="midnight_cinema">Midnight Cinema</option>
            </select>
          </div>

          {/* Stream Format & Media3 Decoder */}
          <div className="grid grid-cols-2 gap-3 pt-4 border-t border-[#1F2433]">
            <div className="space-y-1.5">
              <label className="text-xs text-slate-400">Format de flux</label>
              <select
                value={connectedDevice.streamFormat}
                onChange={async (e) => {
                  await onUpdateDeviceSettings({ streamFormat: e.target.value as StreamFormat });
                  showFeedback('Format de flux mis à jour.');
                }}
                className="w-full px-3 py-2 rounded-lg bg-[#08090D] border border-[#1F2433] text-xs text-white font-mono"
              >
                <option value="m3u8">HLS (.m3u8)</option>
                <option value="ts">MPEG-TS (.ts)</option>
              </select>
            </div>
            <div className="space-y-1.5">
              <label className="text-xs text-slate-400">Langue TV</label>
              <select
                value={connectedDevice.language}
                onChange={async (e) => {
                  await onUpdateDeviceSettings({ language: e.target.value as AppLanguage });
                  showFeedback('Langue de l’application TV enregistrée.');
                }}
                className="w-full px-3 py-2 rounded-lg bg-[#08090D] border border-[#1F2433] text-xs text-white"
              >
                <option value="fr">Français (FR)</option>
                <option value="en">English (EN)</option>
                <option value="ar">العربية (AR)</option>
                <option value="es">Español (ES)</option>
              </select>
            </div>
          </div>

          {/* Clear Remote Cache */}
          <div className="space-y-2 pt-4 border-t border-[#1F2433]">
            <button
              type="button"
              onClick={async () => {
                await onUpdateDeviceSettings({ cacheClearedAt: new Date().toISOString() });
                showFeedback('Commande de vidage du cache Room / EPG envoyée à l’appareil.');
              }}
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-semibold text-white rounded-lg transition-colors cursor-pointer"
            >
              <RefreshCw className="w-3.5 h-3.5 text-[#38BDF8]" />
              Vider le cache de l’application TV
            </button>
            {connectedDevice.cacheClearedAt && (
              <div className="text-[11px] text-slate-400 text-center font-mono tabular-nums">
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
          className="fixed inset-0 z-50 bg-black/75 backdrop-blur-xs flex items-center justify-center p-4"
        >
          <div className="w-full max-w-lg rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 sm:p-7 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold text-white">
                {editingPlaylist
                  ? 'Modifier la playlist'
                  : modalMode === 'm3u'
                    ? 'Ajouter une Playlist M3U / M3U8'
                    : 'Ajouter un portail Xtream Codes'}
              </h3>
              <button
                type="button"
                onClick={() => setModalMode(null)}
                className="p-1.5 text-slate-400 hover:text-white rounded-lg cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSavePlaylistSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-xs font-medium text-slate-300">Nom de la playlist</label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX}
                  placeholder="Ex: Salon 4K Principal"
                  value={plName}
                  onChange={(e) => setPlName(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>

              {modalMode === 'm3u' ? (
                <>
                  <div className="space-y-1.5">
                    <label className="text-xs font-medium text-slate-300">URL M3U / M3U8</label>
                    <input
                      type="url"
                      required
                      maxLength={BLUEPRINT_LIMITS.M3U_URL_MAX}
                      placeholder="https://serveur.exemple/playlist.m3u8"
                      value={plM3uUrl}
                      onChange={(e) => setPlM3uUrl(e.target.value)}
                      className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white"
                    />
                  </div>
                  <div className="space-y-1.5">
                    <label className="text-xs font-medium text-slate-300">
                      URL EPG XMLTV (optionnelle)
                    </label>
                    <input
                      type="url"
                      maxLength={BLUEPRINT_LIMITS.EPG_URL_MAX}
                      placeholder="https://serveur.exemple/epg.xml.gz"
                      value={plEpgUrl}
                      onChange={(e) => setPlEpgUrl(e.target.value)}
                      className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white"
                    />
                  </div>
                </>
              ) : (
                <>
                  <div className="space-y-1.5">
                    <label className="text-xs font-medium text-slate-300">URL Serveur</label>
                    <input
                      type="url"
                      required
                      maxLength={BLUEPRINT_LIMITS.SERVER_URL_MAX}
                      placeholder="http://portail.exemple.com:8080"
                      value={plServerUrl}
                      onChange={(e) => setPlServerUrl(e.target.value)}
                      className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white"
                    />
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div className="space-y-1.5">
                      <label className="text-xs font-medium text-slate-300">Identifiant</label>
                      <input
                        type="text"
                        required
                        maxLength={BLUEPRINT_LIMITS.USERNAME_MAX}
                        value={plUsername}
                        onChange={(e) => setPlUsername(e.target.value)}
                        className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                      />
                    </div>
                    <div className="space-y-1.5">
                      <label className="text-xs font-medium text-slate-300">Mot de passe</label>
                      <input
                        type="password"
                        required
                        maxLength={BLUEPRINT_LIMITS.PASSWORD_MAX}
                        value={plPassword}
                        onChange={(e) => setPlPassword(e.target.value)}
                        className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                      />
                    </div>
                  </div>
                </>
              )}

              <div className="space-y-2.5 pt-2">
                <label className="flex items-center gap-3 text-sm text-slate-200 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={plPinProtected}
                    onChange={(e) => setPlPinProtected(e.target.checked)}
                    className="w-4 h-4 rounded accent-[#2563EB]"
                  />
                  Protéger cette playlist par code PIN parental
                </label>
                <label className="flex items-center gap-3 text-sm text-slate-200 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={plDefault}
                    onChange={(e) => setPlDefault(e.target.checked)}
                    className="w-4 h-4 rounded accent-[#2563EB]"
                  />
                  Définir comme playlist chargée par défaut
                </label>
              </div>

              {plError && (
                <div className="text-xs text-red-300 bg-red-950/40 border border-red-900/60 rounded-lg px-3.5 py-2.5">
                  {plError}
                </div>
              )}

              <div className="flex items-center justify-end gap-3 pt-3 border-t border-[#1F2433]">
                <button
                  type="button"
                  onClick={() => setModalMode(null)}
                  className="px-4 py-2 text-xs font-medium text-slate-300 hover:text-white cursor-pointer"
                >
                  Annuler
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg transition-colors cursor-pointer"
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

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { onAuthStateChanged, type User } from 'firebase/auth';
import { Menu, X } from 'lucide-react';
import {
  auth,
  clearCachedAccessToken,
  getCachedAccessToken,
  isGoogleSignInInProgress,
  signInWithGoogle,
  signOutUser,
  testFirestoreConnection,
} from './lib/firebase';
import {
  activateDeviceAtomicFirestore,
  activateDeviceSelfServicePasswordless,
  addAdminCreditsFirestore,
  connectDeviceByMacAndKeyPasswordless,
  deletePlaylistFirestore,
  ensureResellerAndSeedDemoDevice,
  fetchActivationsFirestore,
  fetchDevicePlaylistsFirestore,
  fetchPortalSettings,
  fetchUserDevices,
  loadDemoState,
  loadPortalSettingsLocal,
  loadRecentClientDevices,
  publishDeviceSyncFirestore,
  rememberRecentClientDevice,
  saveDemoState,
  savePlaylistFirestore,
  setDefaultPlaylistFirestore,
  subscribeDeviceSyncLive,
  subscribePortalSettings,
  updateDeviceSettingsFirestore,
  updateDeviceSyncPlaylistsPasswordless,
  updateDeviceSyncSettingsPasswordless,
  type RecentClientDevice,
} from './lib/diamondService';
import {
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEMO_MAC,
  macToDocId,
  type ActivationRecord,
  type AppLanguage,
  type AppSection,
  type AppTheme,
  type DevicePlatform,
  type DiamondDevice,
  type DiamondPlaylist,
  type PlayerEngine,
  type PortalSettings,
  type ResellerProfile,
  type StreamFormat,
} from './types/diamond';
import { ErrorBoundary } from './components/ErrorBoundary';
import { LandingPage } from './components/LandingPage';
import { ManagePlaylistPortal } from './components/ManagePlaylistPortal';
import { ActivationResellerPortal } from './components/ActivationResellerPortal';
import { AndroidTvPreview } from './components/AndroidTvPreview';
import { AdminDashboard } from './components/AdminDashboard';
import { ContactPage } from './components/ContactPage';

function DiamondPlusWorkspace() {
  const initialQuery = useMemo(() => {
    if (typeof window === 'undefined') return { mac: '', key: '', section: 'landing' as AppSection };
    const params = new URLSearchParams(window.location.search);
    const mac = (params.get('mac') || '').trim().toUpperCase();
    const key = (params.get('key') || '').replace(/[^0-9]/g, '').slice(0, 6);
    const tab = params.get('tab');
    let section: AppSection = 'landing';
    if (tab === 'activate' || tab === 'reseller') section = 'activation';
    else if (tab === 'admin') section = 'admin';
    else if (tab === 'contact') section = 'contact';
    else if (mac || tab === 'portal') section = 'portal';
    return { mac, key, section };
  }, []);

  const [activeSection, setActiveSection] = useState<AppSection>(initialQuery.section);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  // Global Portal Settings (Downloader Code, App Version, Prices, Contact Info)
  const [portalSettings, setPortalSettings] = useState<PortalSettings>(() =>
    loadPortalSettingsLocal()
  );

  // Firebase Auth & in-memory Gmail OAuth access token state
  const [authUser, setAuthUser] = useState<User | null>(null);
  const [gmailAccessToken, setGmailAccessToken] = useState<string | null>(() =>
    getCachedAccessToken()
  );
  const [isLoadingData, setIsLoadingData] = useState(false);

  // Application Data State (Reseller/Admin Firestore + Passwordless Client DeviceSync Firestore)
  const [demoState, setDemoState] = useState(() => loadDemoState());
  const [firestoreDevices, setFirestoreDevices] = useState<DiamondDevice[]>([]);
  const [firestoreActivations, setFirestoreActivations] = useState<ActivationRecord[]>([]);
  const [firestoreReseller, setFirestoreReseller] = useState<ResellerProfile | null>(null);

  // Passwordless / Email-less Client Portal Session (MAC + 6-digit Device Key ONLY)
  const [clientDevice, setClientDevice] = useState<DiamondDevice | null>(null);
  const [clientPlaylists, setClientPlaylists] = useState<DiamondPlaylist[]>([]);
  const [recentClientDevices, setRecentClientDevices] = useState<RecentClientDevice[]>(() =>
    loadRecentClientDevices()
  );
  const lastAuthUidRef = React.useRef<string | null>(null);
  const autoConnectRanRef = React.useRef(false);

  // Startup Firestore connectivity validation + global portalSettings subscription
  useEffect(() => {
    void testFirestoreConnection();
    void fetchPortalSettings().then((s) => setPortalSettings(s));
    const unsubSettings = subscribePortalSettings((s) => setPortalSettings(s));
    return () => unsubSettings();
  }, []);

  // Load authenticated Admin/Reseller Firestore workspace
  const loadFirestoreWorkspace = useCallback(async (user: User) => {
    setIsLoadingData(true);
    try {
      const profile = await ensureResellerAndSeedDemoDevice(user);
      setFirestoreReseller(profile);
      const [devs, acts] = await Promise.all([
        fetchUserDevices(user),
        fetchActivationsFirestore(user),
      ]);
      setFirestoreDevices(devs);
      setFirestoreActivations(acts);
    } catch (err) {
      console.error('Erreur chargement Firestore:', err);
    } finally {
      setIsLoadingData(false);
    }
  }, []);

  useEffect(() => {
    const unsubscribe = onAuthStateChanged(auth, (user) => {
      const nextUid = user?.uid ?? null;
      lastAuthUidRef.current = nextUid;
      setAuthUser(user);
      if (user) {
        const cached = getCachedAccessToken();
        if (cached) {
          setGmailAccessToken(cached);
        } else if (!isGoogleSignInInProgress()) {
          clearCachedAccessToken();
          setGmailAccessToken(null);
        }
        void loadFirestoreWorkspace(user);
      } else {
        clearCachedAccessToken();
        setGmailAccessToken(null);
        setFirestoreDevices([]);
        setFirestoreActivations([]);
        setFirestoreReseller(null);
      }
    });
    return () => unsubscribe();
  }, [loadFirestoreWorkspace]);

  // Live Firestore onSnapshot subscription for the connected MAC + Device Key session
  useEffect(() => {
    if (!clientDevice) return;
    const unsubscribe = subscribeDeviceSyncLive(
      clientDevice.macAddress,
      clientDevice.deviceKey,
      ({ device: liveDevice, playlists: livePlaylists }) => {
        setClientDevice((prev) =>
          prev
            ? {
                ...liveDevice,
                platform: prev.platform || liveDevice.platform,
                cacheClearedAt: prev.cacheClearedAt || liveDevice.cacheClearedAt,
              }
            : liveDevice
        );
        setClientPlaylists(livePlaylists);
      },
      clientDevice.platform
    );
    return () => unsubscribe();
  }, [clientDevice?.id, clientDevice?.deviceKey]);

  // Persist demo state mutations locally
  useEffect(() => {
    saveDemoState(demoState);
  }, [demoState]);

  const devices = authUser ? firestoreDevices : demoState.devices;
  const activations = authUser ? firestoreActivations : demoState.activations;
  const reseller: ResellerProfile = authUser
    ? firestoreReseller || {
        uid: authUser.uid,
        displayName: authUser.displayName || 'Opérateur',
        email: authUser.email || '',
        credits: 0,
        role: 'reseller',
      }
    : demoState.reseller;

  // Merge recent client devices + authenticated admin/reseller devices for quick access
  const portalQuickDevices = useMemo<DiamondDevice[]>(() => {
    const byMac = new Map<string, DiamondDevice>();
    if (authUser) {
      for (const dev of firestoreDevices) {
        byMac.set(dev.macAddress.toUpperCase(), dev);
      }
    }
    for (const recent of recentClientDevices) {
      const mac = recent.macAddress.toUpperCase();
      if (!byMac.has(mac)) {
        byMac.set(mac, {
          id: macToDocId(mac),
          macAddress: mac,
          deviceKey: recent.deviceKey,
          ownerId: 'device_self',
          licenseType: recent.licenseType,
          expiresAt: '',
          parentalPin: '0000',
          theme: 'sapphire_dark',
          streamFormat: 'm3u8',
          playerEngine: 'exoplayer_hw',
          language: 'fr',
          cacheClearedAt: '',
          platform: recent.platform,
        });
      }
    }
    return Array.from(byMac.values());
  }, [authUser, firestoreDevices, recentClientDevices]);

  const connectedDevice = clientDevice;

  const previewDevice = useMemo(() => {
    if (connectedDevice) return connectedDevice;
    return (
      devices.find((d) => d.macAddress === DEMO_MAC) ||
      devices[0] ||
      demoState.devices[0]
    );
  }, [connectedDevice, devices, demoState.devices]);

  const activePlaylists = useMemo(() => {
    if (connectedDevice) return clientPlaylists;
    const targetId = previewDevice?.id;
    if (!targetId) return [];
    return demoState.playlists[targetId] || [];
  }, [connectedDevice, clientPlaylists, previewDevice, demoState.playlists]);

  const handleNavigate = (section: AppSection) => {
    setActiveSection(section);
    setMobileMenuOpen(false);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const handleSignInGoogle = async () => {
    try {
      const result = await signInWithGoogle();
      setGmailAccessToken(result.accessToken);
    } catch (err) {
      console.error('Google sign-in interrupted:', err);
    }
  };

  /**
   * Email-less Client Portal Login:
   * Uses ONLY MAC Address + 6-digit Device Key against Firestore `/deviceSync/{MAC}_{KEY}`.
   * No Google account or email address required!
   */
  const handleConnectDevice = useCallback(
    async (
      mac: string,
      deviceKey: string,
      platform: DevicePlatform = 'android_tv'
    ): Promise<{ ok: boolean; error?: string }> => {
      const normalizedMac = mac.trim().toUpperCase();
      const normalizedKey = deviceKey.trim();

      try {
        const result = await connectDeviceByMacAndKeyPasswordless({
          macAddress: normalizedMac,
          deviceKey: normalizedKey,
          platform,
        });
        setClientDevice(result.device);
        setClientPlaylists(result.playlists);
        setRecentClientDevices(rememberRecentClientDevice(result.device));
        return { ok: true };
      } catch (err) {
        const msg = err instanceof Error ? err.message : String(err);
        console.error('Erreur connexion MAC + Device Key:', msg);
        return {
          ok: false,
          error:
            'Impossible de vérifier cet appareil sur le serveur cloud. Vérifiez votre Adresse MAC, votre Device Key à 6 chiffres et votre connexion Internet.',
        };
      }
    },
    []
  );

  const handleRegisterDevice = async (params: {
    macAddress: string;
    deviceKey: string;
    platform: DevicePlatform;
  }): Promise<{ ok: boolean; error?: string }> => {
    return await handleConnectDevice(params.macAddress, params.deviceKey, params.platform);
  };

  // Auto-connect seamlessly when scanning QR code (?mac=...&key=... in URL)
  useEffect(() => {
    if (autoConnectRanRef.current) return;
    if (
      initialQuery.section === 'portal' &&
      initialQuery.mac &&
      initialQuery.key.length === 6
    ) {
      autoConnectRanRef.current = true;
      void handleConnectDevice(initialQuery.mac, initialQuery.key);
    }
  }, [initialQuery, handleConnectDevice]);

  const handleSavePlaylist = async (
    playlist: Omit<DiamondPlaylist, 'id' | 'deviceId' | 'ownerId' | 'createdAt' | 'updatedAt'>,
    existingId?: string
  ) => {
    if (!connectedDevice) return;

    const playlistId =
      existingId || `pl_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
    const savedEntry: DiamondPlaylist = {
      ...playlist,
      id: playlistId,
      deviceId: connectedDevice.id,
      ownerId: connectedDevice.ownerId || 'device_self',
      updatedAt: new Date().toISOString(),
    };

    let nextList = existingId
      ? clientPlaylists.map((p) => (p.id === existingId ? savedEntry : p))
      : [savedEntry, ...clientPlaylists];

    if (savedEntry.isDefault || nextList.length === 1) {
      nextList = nextList.map((p) => ({ ...p, isDefault: p.id === savedEntry.id }));
    }

    // Immediate real-time sync to Firestore `/deviceSync/{MAC}_{KEY}` (no email needed!)
    await updateDeviceSyncPlaylistsPasswordless(connectedDevice, nextList);
    setClientPlaylists(nextList);

    // Optional mirror into `/devices/{id}/playlists` if an authenticated admin/owner is logged in
    if (authUser && firestoreDevices.some((d) => d.id === connectedDevice.id)) {
      try {
        await savePlaylistFirestore(authUser, connectedDevice.id, playlist, existingId);
        if (savedEntry.isDefault) {
          await setDefaultPlaylistFirestore(connectedDevice.id, nextList, savedEntry.id);
        }
      } catch {
        // Primary deviceSync write already succeeded
      }
    }
  };

  const handleDeletePlaylist = async (playlistId: string) => {
    if (!connectedDevice) return;
    let nextList = clientPlaylists.filter((p) => p.id !== playlistId);
    if (nextList.length > 0 && !nextList.some((p) => p.isDefault)) {
      nextList = nextList.map((p, idx) => ({ ...p, isDefault: idx === 0 }));
    }

    await updateDeviceSyncPlaylistsPasswordless(connectedDevice, nextList);
    setClientPlaylists(nextList);

    if (authUser && firestoreDevices.some((d) => d.id === connectedDevice.id)) {
      try {
        await deletePlaylistFirestore(connectedDevice.id, playlistId);
      } catch {
        // Primary deviceSync write already succeeded
      }
    }
  };

  const handleSetDefaultPlaylist = async (playlistId: string) => {
    if (!connectedDevice) return;
    const nextList = clientPlaylists.map((p) => ({
      ...p,
      isDefault: p.id === playlistId,
    }));

    await updateDeviceSyncPlaylistsPasswordless(connectedDevice, nextList);
    setClientPlaylists(nextList);

    if (authUser && firestoreDevices.some((d) => d.id === connectedDevice.id)) {
      try {
        await setDefaultPlaylistFirestore(connectedDevice.id, nextList, playlistId);
      } catch {
        // Primary deviceSync write already succeeded
      }
    }
  };

  const handleUpdateDeviceSettings = async (
    updates: Partial<{
      parentalPin: string;
      theme: AppTheme;
      streamFormat: StreamFormat;
      playerEngine: PlayerEngine;
      language: AppLanguage;
      cacheClearedAt: string;
    }>
  ) => {
    const target = connectedDevice || previewDevice;
    if (!target) return;

    if (connectedDevice) {
      const syncableUpdates: Partial<{
        parentalPin: string;
        theme: AppTheme;
        streamFormat: StreamFormat;
        playerEngine: PlayerEngine;
        language: AppLanguage;
      }> = {};
      if (updates.parentalPin !== undefined) syncableUpdates.parentalPin = updates.parentalPin;
      if (updates.theme !== undefined) syncableUpdates.theme = updates.theme;
      if (updates.streamFormat !== undefined) syncableUpdates.streamFormat = updates.streamFormat;
      if (updates.playerEngine !== undefined) syncableUpdates.playerEngine = updates.playerEngine;
      if (updates.language !== undefined) syncableUpdates.language = updates.language;

      if (Object.keys(syncableUpdates).length > 0) {
        await updateDeviceSyncSettingsPasswordless(connectedDevice, syncableUpdates);
      }
      setClientDevice((prev) => (prev ? { ...prev, ...updates } : prev));

      if (authUser && firestoreDevices.some((d) => d.id === connectedDevice.id)) {
        try {
          await updateDeviceSettingsFirestore(connectedDevice.id, updates);
          setFirestoreDevices((prev) =>
            prev.map((d) => (d.id === connectedDevice.id ? { ...d, ...updates } : d))
          );
        } catch {
          // Primary deviceSync write already succeeded
        }
      }
      return;
    }

    setDemoState((prev) => ({
      ...prev,
      devices: prev.devices.map((d) => (d.id === target.id ? { ...d, ...updates } : d)),
    }));
  };

  const handleActivateMac = async (params: {
    macAddress: string;
    deviceKey?: string;
    plan: 'active_yearly' | 'active_lifetime';
    note: string;
  }): Promise<{ ok: boolean; message: string }> => {
    const cost: 1 | 2 = params.plan === 'active_lifetime' ? 2 : 1;
    const normalizedMac = params.macAddress.trim().toUpperCase();
    const docId = macToDocId(normalizedMac);
    const existing = devices.find((d) => d.id === docId) || null;

    if (authUser) {
      try {
        const activeReseller =
          firestoreReseller || (await ensureResellerAndSeedDemoDevice(authUser));
        setFirestoreReseller(activeReseller);
        const result = await activateDeviceAtomicFirestore({
          user: authUser,
          reseller: activeReseller,
          macAddress: normalizedMac,
          deviceKey: params.deviceKey,
          plan: params.plan,
          note: params.note,
          existingDevice: existing,
        });
        setFirestoreReseller((prev) =>
          prev ? { ...prev, credits: result.remainingCredits } : prev
        );
        setFirestoreDevices((prev) => {
          const exists = prev.some((d) => d.id === result.device.id);
          return exists
            ? prev.map((d) => (d.id === result.device.id ? result.device : d))
            : [result.device, ...prev];
        });
        setFirestoreActivations((prev) => [result.activation, ...prev]);
        const isAdminOp =
          activeReseller.role === 'admin' ||
          authUser.email?.toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();
        return {
          ok: true,
          message: `Licence ${params.plan === 'active_lifetime' ? 'À vie' : '1 An'} activée${isAdminOp ? ' (Crédits Admin ∞)' : ''} et synchronisée sur ${normalizedMac} (Clé ${result.device.deviceKey}). Cliquez sur Reload dans l’app Android.`,
        };
      } catch (err) {
        return {
          ok: false,
          message: err instanceof Error ? err.message : 'Erreur lors de l’activation Firestore.',
        };
      }
    }

    // Customer Self-Service Cloud Activation (Passwordless MAC + 6-digit Device Key)
    const cleanKey = (params.deviceKey || existing?.deviceKey || clientDevice?.deviceKey || '').trim();
    if (/^[0-9]{6}$/.test(cleanKey)) {
      try {
        const liveActivated = await activateDeviceSelfServicePasswordless({
          macAddress: normalizedMac,
          deviceKey: cleanKey,
          plan: params.plan,
          platform: existing?.platform || clientDevice?.platform || 'android_tv',
        });
        if (clientDevice && clientDevice.id === liveActivated.id) {
          setClientDevice(liveActivated);
        }
        setRecentClientDevices(rememberRecentClientDevice(liveActivated));
        const newActivation: ActivationRecord = {
          id: `act_${Date.now()}`,
          deviceId: docId,
          macAddress: normalizedMac,
          plan: params.plan,
          creditsUsed: cost,
          activatedByUid: 'self_service_client',
          activatedByEmail: 'Activation Client Web (MAC + Key)',
          note: params.note || 'Activation directe client après essai 15 jours',
          createdAt: new Date().toISOString(),
        };
        setDemoState((prev) => ({
          ...prev,
          devices: prev.devices.some((d) => d.id === docId)
            ? prev.devices.map((d) => (d.id === docId ? liveActivated : d))
            : [liveActivated, ...prev.devices],
          activations: [newActivation, ...prev.activations],
        }));
        return {
          ok: true,
          message: `Licence ${params.plan === 'active_lifetime' ? 'À vie (Lifetime)' : '1 An'} activée en temps réel sur le Cloud pour ${normalizedMac} (Clé ${cleanKey}). Votre application Android TV est débloquée immédiatement.`,
        };
      } catch (err) {
        console.warn('Fallback local demo activation:', err);
      }
    }

    // Demo mode activation fallback
    if (demoState.reseller.credits < cost) {
      return {
        ok: false,
        message:
          'Veuillez saisir la Device Key à 6 chiffres affichée sur votre TV pour activer en direct, ou cliquez sur +10 crédits démo.',
      };
    }

    const expires = new Date();
    expires.setFullYear(expires.getFullYear() + 1);
    const expiresAt = params.plan === 'active_lifetime' ? 'LIFETIME' : expires.toISOString();

    const updatedDevice: DiamondDevice = existing
      ? {
          ...existing,
          licenseType: params.plan,
          expiresAt,
          updatedAt: new Date().toISOString(),
        }
      : {
          id: docId,
          macAddress: normalizedMac,
          deviceKey: String(Math.floor(100000 + Math.random() * 900000)),
          ownerId: 'demo_user',
          resellerId: 'demo_user',
          licenseType: params.plan,
          expiresAt,
          parentalPin: '0000',
          theme: 'sapphire_dark',
          streamFormat: 'm3u8',
          playerEngine: 'exoplayer_hw',
          language: 'fr',
          cacheClearedAt: '',
          platform: 'android_tv',
          createdAt: new Date().toISOString(),
          updatedAt: new Date().toISOString(),
        };

    const newActivation: ActivationRecord = {
      id: `act_${Date.now()}`,
      deviceId: docId,
      macAddress: normalizedMac,
      plan: params.plan,
      creditsUsed: cost,
      activatedByUid: 'demo_user',
      activatedByEmail: demoState.reseller.email,
      note: params.note,
      createdAt: new Date().toISOString(),
    };

    setDemoState((prev) => ({
      ...prev,
      reseller: { ...prev.reseller, credits: prev.reseller.credits - cost },
      devices: existing
        ? prev.devices.map((d) => (d.id === docId ? updatedDevice : d))
        : [updatedDevice, ...prev.devices],
      activations: [newActivation, ...prev.activations],
    }));

    return {
      ok: true,
      message: `Licence ${params.plan === 'active_lifetime' ? 'À vie' : '1 An'} activée sur ${normalizedMac} (-${cost} crédit${cost > 1 ? 's' : ''}).`,
    };
  };

  const handleRechargeAdminCredits = async (amount: number) => {
    if (authUser && firestoreReseller) {
      const nextTotal = firestoreReseller.credits + amount;
      await addAdminCreditsFirestore(authUser.uid, nextTotal);
      setFirestoreReseller((prev) => (prev ? { ...prev, credits: nextTotal } : prev));
      return;
    }
    setDemoState((prev) => ({
      ...prev,
      reseller: { ...prev.reseller, credits: prev.reseller.credits + amount },
    }));
  };

  const handleOpenDevicePlaylists = async (mac: string, key: string) => {
    const res = await handleConnectDevice(mac, key);
    if (res.ok) {
      handleNavigate('portal');
    }
  };

  const handleForceSyncDevice = async (
    targetDevice?: DiamondDevice
  ): Promise<{ ok: boolean; message: string }> => {
    const dev = targetDevice || connectedDevice;
    if (!dev) {
      return { ok: false, message: 'Aucun appareil sélectionné.' };
    }
    try {
      if (!targetDevice && connectedDevice) {
        await updateDeviceSyncPlaylistsPasswordless(connectedDevice, clientPlaylists);
        return {
          ok: true,
          message: `Synchronisé en temps réel vers ${dev.macAddress} (Key ${dev.deviceKey}) — ${clientPlaylists.length} playlist(s). Elles apparaissent automatiquement dans votre application Diamond+.`,
        };
      }
      if (!authUser) {
        return {
          ok: false,
          message: 'Connectez cet appareil via MAC + Device Key pour pousser la synchronisation.',
        };
      }
      const playlistsForSync = await fetchDevicePlaylistsFirestore(authUser, dev.id);
      const syncResult = await publishDeviceSyncFirestore(dev, playlistsForSync, true);
      if (!syncResult.ok) {
        return {
          ok: false,
          message: syncResult.error || 'Échec de synchronisation cloud vers l’appareil.',
        };
      }
      return {
        ok: true,
        message: `Synchronisé vers ${dev.macAddress} (Key ${dev.deviceKey}). L’application Diamond+ se met à jour automatiquement.`,
      };
    } catch (err) {
      return {
        ok: false,
        message:
          err instanceof Error ? err.message : 'Erreur de synchronisation Firebase Firestore.',
      };
    }
  };

  const navItems: { id: AppSection; label: string }[] = [
    { id: 'landing', label: 'Accueil' },
    { id: 'portal', label: 'Playlists' },
    { id: 'activation', label: 'Revendeur' },
    { id: 'admin', label: 'Admin' },
    { id: 'contact', label: 'Contact' },
  ];

  return (
    <div className="min-h-screen bg-white text-[#0F172A] flex flex-col">
      {/* =================================================================== */}
      {/* TOP BAR CONTRACT (Strictly 3 zones separated by gap-8)              */}
      {/* =================================================================== */}
      <header className="sticky top-0 z-40 bg-white/95 backdrop-blur-md border-b border-slate-200">
        <div className="max-w-7xl mx-auto px-6 h-18 flex items-center justify-between gap-8">
          {/* Zone 1: Single-line Brand Wordmark */}
          <button
            type="button"
            onClick={() => handleNavigate('landing')}
            className="inline-flex items-center gap-3 text-xl font-display font-extrabold tracking-tight text-[#0F172A] whitespace-nowrap shrink-0 cursor-pointer"
          >
            <svg width="28" height="28" viewBox="0 0 36 36" fill="none" aria-hidden="true">
              <path
                d="M18 3L32 14L18 33L4 14L18 3Z"
                stroke="#D97706"
                strokeWidth="2.5"
                fill="#F59E0B"
                fillOpacity="0.18"
              />
              <path d="M4 14H32M18 3L12.5 14L18 33L23.5 14L18 3Z" stroke="#D97706" strokeWidth="1.6" />
            </svg>
            <span>
              Diamond<span className="text-[#D97706]">+</span>
            </span>
          </button>

          {/* Zone 2: 5 Concise Single-Line Navigation Links */}
          <nav
            aria-label="Navigation principale"
            className="hidden md:flex items-center gap-8 text-base font-semibold"
          >
            {navItems.map((item) => {
              const active = activeSection === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => handleNavigate(item.id)}
                  className={`py-1.5 border-b-2 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    active
                      ? 'text-[#1D4ED8] border-[#1D4ED8]'
                      : 'text-slate-600 border-transparent hover:text-[#0F172A]'
                  }`}
                >
                  {item.label}
                </button>
              );
            })}
          </nav>

          {/* Zone 3: 1 Primary Action */}
          <div className="hidden md:flex items-center shrink-0">
            {authUser ? (
              <button
                type="button"
                onClick={() => void signOutUser()}
                className="px-4 py-2.5 bg-slate-100 hover:bg-slate-200 border border-slate-300 text-sm font-bold text-[#0F172A] rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Déconnexion
              </button>
            ) : (
              <button
                type="button"
                onClick={() => handleNavigate('portal')}
                className="px-5 py-2.5 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Gérer ma Playlist
              </button>
            )}
          </div>

          {/* Mobile Menu Trigger */}
          <button
            type="button"
            onClick={() => setMobileMenuOpen((v) => !v)}
            aria-label="Menu"
            className="md:hidden p-2 text-slate-700 hover:text-[#0F172A] cursor-pointer"
          >
            {mobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
          </button>
        </div>

        {/* Mobile Drawer */}
        {mobileMenuOpen && (
          <div className="md:hidden border-t border-slate-200 bg-white px-6 py-4 space-y-2 shadow-lg">
            {navItems.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => handleNavigate(item.id)}
                className={`block w-full text-left py-3 text-base font-bold ${
                  activeSection === item.id ? 'text-[#1D4ED8]' : 'text-slate-700'
                }`}
              >
                {item.label}
              </button>
            ))}
            <div className="pt-3 border-t border-slate-200">
              {authUser ? (
                <button
                  type="button"
                  onClick={() => void signOutUser()}
                  className="w-full py-3 bg-slate-100 border border-slate-300 text-sm font-bold text-[#0F172A] rounded-xl"
                >
                  Déconnexion ({authUser.email})
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => handleNavigate('portal')}
                  className="w-full py-3 bg-[#1D4ED8] text-white text-sm font-bold rounded-xl"
                >
                  Gérer ma Playlist
                </button>
              )}
            </div>
          </div>
        )}
      </header>

      {/* =================================================================== */}
      {/* MAIN CONTENT VIEWPORT                                               */}
      {/* =================================================================== */}
      <main className="flex-1 bg-white">
        {activeSection === 'landing' && (
          <LandingPage
            portalSettings={portalSettings}
            onNavigate={handleNavigate}
            onQuickDeviceAction={async (mac, key, destination) => {
              const res = await handleConnectDevice(mac, key);
              if (res.ok) {
                handleNavigate(destination);
              }
              return res;
            }}
          />
        )}

        {activeSection === 'portal' && (
          <ManagePlaylistPortal
            authUser={authUser}
            devices={portalQuickDevices}
            connectedDevice={connectedDevice}
            playlists={activePlaylists}
            portalSettings={portalSettings}
            isLoading={isLoadingData}
            initialMac={initialQuery.mac}
            initialKey={initialQuery.key}
            onSignInGoogle={handleSignInGoogle}
            onConnectDevice={handleConnectDevice}
            onRegisterDevice={handleRegisterDevice}
            onDisconnectDevice={() => {
              setClientDevice(null);
              setClientPlaylists([]);
            }}
            onSavePlaylist={handleSavePlaylist}
            onDeletePlaylist={handleDeletePlaylist}
            onSetDefaultPlaylist={handleSetDefaultPlaylist}
            onUpdateDeviceSettings={handleUpdateDeviceSettings}
            onForceSyncDevice={() => handleForceSyncDevice()}
            onNavigate={handleNavigate}
          />
        )}

        {activeSection === 'activation' && (
          <ActivationResellerPortal
            authUser={authUser}
            reseller={reseller}
            devices={devices}
            activations={activations}
            portalSettings={portalSettings}
            initialMac={initialQuery.mac}
            initialKey={initialQuery.key}
            onSignInGoogle={handleSignInGoogle}
            onActivateMac={handleActivateMac}
            onRechargeAdminCredits={handleRechargeAdminCredits}
            onNavigate={handleNavigate}
            onOpenDevicePlaylists={handleOpenDevicePlaylists}
          />
        )}

        {activeSection === 'admin' && (
          <AdminDashboard
            authUser={authUser}
            gmailAccessToken={gmailAccessToken}
            currentProfile={reseller}
            devices={devices}
            activations={activations}
            portalSettings={portalSettings}
            onPortalSettingsUpdated={(updated) => setPortalSettings(updated)}
            onSignInGoogle={handleSignInGoogle}
            onTokenExpired={() => {
              clearCachedAccessToken();
              setGmailAccessToken(null);
            }}
            onActivateMac={handleActivateMac}
            onOpenDevicePlaylists={handleOpenDevicePlaylists}
            onForceSyncDevice={(dev) => handleForceSyncDevice(dev)}
          />
        )}

        {activeSection === 'contact' && (
          <ContactPage
            authUser={authUser}
            portalSettings={portalSettings}
            onSignInGoogle={handleSignInGoogle}
          />
        )}

        {activeSection === 'tv-preview' && previewDevice && (
          <AndroidTvPreview
            device={previewDevice}
            playlists={activePlaylists}
            onUpdateDeviceSettings={handleUpdateDeviceSettings}
          />
        )}
      </main>

      {/* =================================================================== */}
      {/* QUIET FOOTER WITH MANDATORY LEGAL DISCLAIMER                        */}
      {/* =================================================================== */}
      <footer className="border-t border-slate-200 bg-[#F8FAFC]">
        <div className="max-w-7xl mx-auto px-6 py-12 space-y-8">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
            <div className="lg:col-span-5 space-y-3">
              <div className="inline-flex items-center gap-2.5 text-xl font-display font-extrabold text-[#0F172A]">
                <svg width="24" height="24" viewBox="0 0 36 36" fill="none" aria-hidden="true">
                  <path
                    d="M18 3L32 14L18 33L4 14L18 3Z"
                    stroke="#D97706"
                    strokeWidth="2.5"
                    fill="#F59E0B"
                    fillOpacity="0.18"
                  />
                  <path d="M4 14H32M18 3L12.5 14L18 33L23.5 14L18 3Z" stroke="#D97706" strokeWidth="1.6" />
                </svg>
                <span>
                  Diamond<span className="text-[#D97706]">+</span>
                </span>
              </div>
              <p className="text-sm text-slate-600 leading-relaxed max-w-md">
                Avertissement légal obligatoire : Diamond+ est uniquement un lecteur multimédia
                (Media Player). Diamond+ ne fournit, ne vend, ne distribue et n’héberge aucune
                chaîne de télévision, playlist M3U, identifiant Xtream ou contenu audiovisuel.
              </p>
            </div>

            <div className="lg:col-span-4 space-y-2.5">
              <div className="text-sm font-bold text-[#0F172A]">Navigation</div>
              <div className="flex flex-wrap gap-x-6 gap-y-2 text-sm font-medium text-slate-600">
                {navItems.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => handleNavigate(item.id)}
                    className="hover:text-[#1D4ED8] transition-colors cursor-pointer"
                  >
                    {item.label}
                  </button>
                ))}
              </div>
            </div>

            <div className="lg:col-span-3 space-y-2.5">
              <div className="text-sm font-bold text-[#0F172A]">Support &amp; Application</div>
              <div className="text-sm text-slate-600 space-y-1.5 font-mono tabular-nums">
                <div>Code Downloader TV : {portalSettings.downloaderCode}</div>
                <div>Version APK : v{portalSettings.appVersion}</div>
                <div>MAC démo : AA:BB:CC:11:22:33 (Clé 123456)</div>
              </div>
            </div>
          </div>

          <div className="pt-6 border-t border-slate-200 flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-sm text-slate-500">
            <span>© {new Date().getFullYear()} Diamond+ Media Player. Tous droits réservés.</span>
            <span>Aucun contenu multimédia n’est fourni avec l’application.</span>
          </div>
        </div>
      </footer>
    </div>
  );
}

export default function App() {
  return (
    <ErrorBoundary>
      <DiamondPlusWorkspace />
    </ErrorBoundary>
  );
}

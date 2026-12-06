import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { onAuthStateChanged, type User } from 'firebase/auth';
import { Globe, Menu, X } from 'lucide-react';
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
  deleteDeviceFirestore,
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
import {
  loadWebLanguage,
  resolveSectionFromUrl,
  saveWebLanguage,
  SECTION_ROUTES,
  t,
  type WebLanguage,
} from './lib/i18n';
import { ErrorBoundary } from './components/ErrorBoundary';
import { LandingPage } from './components/LandingPage';
import { ManagePlaylistPortal } from './components/ManagePlaylistPortal';
import { ActivationResellerPortal } from './components/ActivationResellerPortal';
import { AndroidTvPreview } from './components/AndroidTvPreview';
import { AdminDashboard } from './components/AdminDashboard';
import { ContactPage } from './components/ContactPage';

function DiamondPlusWorkspace() {
  const initialQuery = useMemo(() => {
    if (typeof window === 'undefined') {
      return { mac: '', key: '', section: 'landing' as AppSection };
    }
    const params = new URLSearchParams(window.location.search);
    const mac = (params.get('mac') || '').trim().toUpperCase();
    const key = (params.get('key') || '').replace(/[^0-9]/g, '').slice(0, 6);
    const section = resolveSectionFromUrl(window.location.pathname, window.location.search);
    return { mac, key, section };
  }, []);

  const [activeSection, setActiveSection] = useState<AppSection>(initialQuery.section);
  const [activationViewMode, setActivationViewMode] = useState<'activate' | 'reseller'>(() =>
    initialQuery.mac ? 'activate' : 'reseller'
  );
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  // Website Language State (Default: English 'en', 2nd: Français 'fr')
  const [lang, setLang] = useState<WebLanguage>(() => loadWebLanguage());

  const handleSelectLanguage = (nextLang: WebLanguage) => {
    setLang(nextLang);
    saveWebLanguage(nextLang);
  };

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

  // Sync URL history popstate with active section (/accueil, /playlist, /revendeur, /admin, /contact)
  useEffect(() => {
    const onPopState = () => {
      const next = resolveSectionFromUrl(window.location.pathname, window.location.search);
      setActiveSection(next);
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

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
      console.error('Firestore load error:', err);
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
        displayName: authUser.displayName || 'Operator',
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
          language: 'en',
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
    return devices[0] || demoState.devices[0];
  }, [connectedDevice, devices, demoState.devices]);

  const activePlaylists = useMemo(() => {
    if (connectedDevice) return clientPlaylists;
    const targetId = previewDevice?.id;
    if (!targetId) return [];
    return demoState.playlists[targetId] || [];
  }, [connectedDevice, clientPlaylists, previewDevice, demoState.playlists]);

  const handleNavigate = useCallback(
    (section: AppSection, options?: { activationTab?: 'activate' | 'reseller' }) => {
      if (section === 'activation') {
        setActivationViewMode(options?.activationTab ?? 'reseller');
      }
      setActiveSection(section);
      setMobileMenuOpen(false);
      if (typeof window !== 'undefined') {
        const targetPath = SECTION_ROUTES[section] || '/accueil';
        if (window.location.pathname !== targetPath) {
          try {
            window.history.pushState({ section }, '', targetPath);
          } catch {
            // Ignore pushState restrictions in sandboxed environments
          }
        }
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    },
    []
  );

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
        console.error('MAC + Device Key connection error:', msg);
        return {
          ok: false,
          error: t(
            lang,
            'Unable to verify this device on the cloud server. Please check your MAC Address, 6-digit Device Key, and internet connection.',
            'Impossible de vérifier cet appareil sur le serveur cloud. Vérifiez votre Adresse MAC, votre Device Key à 6 chiffres et votre connexion Internet.'
          ),
        };
      }
    },
    [lang]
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

    await updateDeviceSyncPlaylistsPasswordless(connectedDevice, nextList);
    setClientPlaylists(nextList);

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

  /**
   * Delete a device from Firestore (`/devices/{id}` + `/deviceSync/{MAC}_{KEY}`) and local state.
   */
  const handleDeleteDevice = async (device: DiamondDevice) => {
    await deleteDeviceFirestore(authUser, device);
    setFirestoreDevices((prev) => prev.filter((d) => d.id !== device.id));
    setDemoState((prev) => ({
      ...prev,
      devices: prev.devices.filter((d) => d.id !== device.id),
    }));
    if (clientDevice && clientDevice.id === device.id) {
      setClientDevice(null);
      setClientPlaylists([]);
    }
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
          message: t(
            lang,
            `${params.plan === 'active_lifetime' ? 'Lifetime' : '1-Year'} license activated${isAdminOp ? ' (Admin ∞)' : ''} and synced to ${normalizedMac} (Key ${result.device.deviceKey}). Click Reload in the Android app.`,
            `Licence ${params.plan === 'active_lifetime' ? 'À vie' : '1 An'} activée${isAdminOp ? ' (Crédits Admin ∞)' : ''} et synchronisée sur ${normalizedMac} (Clé ${result.device.deviceKey}). Cliquez sur Reload dans l’app Android.`
          ),
        };
      } catch (err) {
        return {
          ok: false,
          message:
            err instanceof Error
              ? err.message
              : t(lang, 'Error during Firestore activation.', 'Erreur lors de l’activation Firestore.'),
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
          activatedByEmail: 'Web Client Activation (MAC + Key)',
          note: params.note || 'Direct client activation after 15-day trial',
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
          message: t(
            lang,
            `${params.plan === 'active_lifetime' ? 'Lifetime' : '1-Year'} license activated in real time on the Cloud for ${normalizedMac} (Key ${cleanKey}). Your Android TV app is unlocked immediately.`,
            `Licence ${params.plan === 'active_lifetime' ? 'À vie (Lifetime)' : '1 An'} activée en temps réel sur le Cloud pour ${normalizedMac} (Clé ${cleanKey}). Votre application Android TV est débloquée immédiatement.`
          ),
        };
      } catch (err) {
        console.warn('Fallback local demo activation:', err);
      }
    }

    // Demo mode activation fallback
    if (demoState.reseller.credits < cost) {
      return {
        ok: false,
        message: t(
          lang,
          'Please enter the 6-digit Device Key shown on your TV to activate live, or click +10 demo credits.',
          'Veuillez saisir la Device Key à 6 chiffres affichée sur votre TV pour activer en direct, ou cliquez sur +10 crédits démo.'
        ),
      };
    }

    const expires = new Date();
    expires.setFullYear(expires.getFullYear() + 1);
    const expiresAt = params.plan === 'active_lifetime' ? 'LIFETIME' : expires.toISOString();

    const updatedDevice: DiamondDevice = existing
      ? {
          ...existing,
          resellerId: existing.resellerId || 'demo_user',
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
          language: 'en',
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
      message: t(
        lang,
        `${params.plan === 'active_lifetime' ? 'Lifetime' : '1-Year'} license activated on ${normalizedMac} (-${cost} credit${cost > 1 ? 's' : ''}).`,
        `Licence ${params.plan === 'active_lifetime' ? 'À vie' : '1 An'} activée sur ${normalizedMac} (-${cost} crédit${cost > 1 ? 's' : ''}).`
      ),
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
      return {
        ok: false,
        message: t(lang, 'No device selected.', 'Aucun appareil sélectionné.'),
      };
    }
    try {
      if (!targetDevice && connectedDevice) {
        await updateDeviceSyncPlaylistsPasswordless(connectedDevice, clientPlaylists);
        return {
          ok: true,
          message: t(
            lang,
            `Synced in real time to ${dev.macAddress} (Key ${dev.deviceKey}) — ${clientPlaylists.length} playlist(s). They appear automatically in your Diamond+ app.`,
            `Synchronisé en temps réel vers ${dev.macAddress} (Key ${dev.deviceKey}) — ${clientPlaylists.length} playlist(s). Elles apparaissent automatiquement dans votre application Diamond+.`
          ),
        };
      }
      if (!authUser) {
        return {
          ok: false,
          message: t(
            lang,
            'Connect this device via MAC + Device Key to push synchronization.',
            'Connectez cet appareil via MAC + Device Key pour pousser la synchronisation.'
          ),
        };
      }
      const playlistsForSync = await fetchDevicePlaylistsFirestore(authUser, dev.id);
      const syncResult = await publishDeviceSyncFirestore(dev, playlistsForSync, true);
      if (!syncResult.ok) {
        return {
          ok: false,
          message:
            syncResult.error ||
            t(lang, 'Cloud sync to device failed.', 'Échec de synchronisation cloud vers l’appareil.'),
        };
      }
      return {
        ok: true,
        message: t(
          lang,
          `Synced to ${dev.macAddress} (Key ${dev.deviceKey}). The Diamond+ app updates automatically.`,
          `Synchronisé vers ${dev.macAddress} (Key ${dev.deviceKey}). L’application Diamond+ se met à jour automatiquement.`
        ),
      };
    } catch (err) {
      return {
        ok: false,
        message:
          err instanceof Error
            ? err.message
            : t(lang, 'Firebase Firestore sync error.', 'Erreur de synchronisation Firebase Firestore.'),
      };
    }
  };

  const navItems: { id: AppSection; label: string; href: string }[] = [
    { id: 'landing', label: t(lang, 'Home', 'Accueil'), href: SECTION_ROUTES.landing },
    { id: 'portal', label: t(lang, 'Playlist', 'Playlist'), href: SECTION_ROUTES.portal },
    { id: 'activation', label: t(lang, 'Reseller', 'Revendeur'), href: SECTION_ROUTES.activation },
    { id: 'admin', label: t(lang, 'Admin', 'Admin'), href: SECTION_ROUTES.admin },
    { id: 'contact', label: t(lang, 'Contact', 'Contact'), href: SECTION_ROUTES.contact },
  ];

  return (
    <div className="min-h-screen bg-white text-[#0F172A] flex flex-col overflow-x-hidden">
      {/* =================================================================== */}
      {/* TOP BAR CONTRACT (3 zones + Distinct Route Links + EN/FR Switcher)  */}
      {/* =================================================================== */}
      <header className="sticky top-0 z-40 bg-white/95 backdrop-blur-md border-b border-slate-200">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 sm:h-18 flex items-center justify-between gap-4 sm:gap-8">
          {/* Zone 1: Single-line Brand Wordmark */}
          <a
            href={SECTION_ROUTES.landing}
            onClick={(e) => {
              e.preventDefault();
              handleNavigate('landing');
            }}
            className="inline-flex items-center gap-2.5 text-lg sm:text-xl font-display font-extrabold tracking-tight text-[#0F172A] whitespace-nowrap shrink-0 cursor-pointer"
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
          </a>

          {/* Zone 2: 5 Concise Single-Line Navigation Links with Distinct URLs */}
          <nav
            aria-label={t(lang, 'Main navigation', 'Navigation principale')}
            className="hidden md:flex items-center gap-6 lg:gap-8 text-base font-semibold"
          >
            {navItems.map((item) => {
              const active = activeSection === item.id;
              return (
                <a
                  key={item.id}
                  href={item.href}
                  onClick={(e) => {
                    e.preventDefault();
                    handleNavigate(item.id);
                  }}
                  className={`py-1.5 border-b-2 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    active
                      ? 'text-[#1D4ED8] border-[#1D4ED8]'
                      : 'text-slate-600 border-transparent hover:text-[#0F172A]'
                  }`}
                >
                  {item.label}
                </a>
              );
            })}
          </nav>

          {/* Zone 3: Language Switcher (Default EN | 2nd FR) + Primary Action */}
          <div className="hidden md:flex items-center gap-3 shrink-0">
            <div
              role="group"
              aria-label={t(lang, 'Language selector', 'Sélecteur de langue')}
              className="inline-flex items-center p-1 bg-[#F8FAFC] border border-slate-200 rounded-xl text-xs font-bold"
            >
              <Globe className="w-3.5 h-3.5 text-slate-500 ml-1.5 mr-1" />
              <button
                type="button"
                onClick={() => handleSelectLanguage('en')}
                className={`px-2.5 py-1 rounded-lg transition-colors cursor-pointer ${
                  lang === 'en'
                    ? 'bg-[#1D4ED8] text-white'
                    : 'text-slate-600 hover:text-[#0F172A]'
                }`}
              >
                EN
              </button>
              <button
                type="button"
                onClick={() => handleSelectLanguage('fr')}
                className={`px-2.5 py-1 rounded-lg transition-colors cursor-pointer ${
                  lang === 'fr'
                    ? 'bg-[#1D4ED8] text-white'
                    : 'text-slate-600 hover:text-[#0F172A]'
                }`}
              >
                FR
              </button>
            </div>

            {authUser ? (
              <button
                type="button"
                onClick={() => void signOutUser()}
                className="px-4 py-2.5 bg-slate-100 hover:bg-slate-200 border border-slate-300 text-sm font-bold text-[#0F172A] rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                {t(lang, 'Sign Out', 'Déconnexion')}
              </button>
            ) : (
              <a
                href={SECTION_ROUTES.portal}
                onClick={(e) => {
                  e.preventDefault();
                  handleNavigate('portal');
                }}
                className="px-5 py-2.5 bg-[#1D4ED8] hover:bg-[#1E40AF] text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                {t(lang, 'Manage Playlist', 'Gérer ma Playlist')}
              </a>
            )}
          </div>

          {/* Mobile Controls: Language Toggle + Menu Trigger */}
          <div className="flex md:hidden items-center gap-2">
            <div className="inline-flex items-center p-0.5 bg-[#F8FAFC] border border-slate-200 rounded-lg text-xs font-bold">
              <button
                type="button"
                onClick={() => handleSelectLanguage('en')}
                className={`px-2 py-1 rounded-md cursor-pointer ${
                  lang === 'en' ? 'bg-[#1D4ED8] text-white' : 'text-slate-600'
                }`}
              >
                EN
              </button>
              <button
                type="button"
                onClick={() => handleSelectLanguage('fr')}
                className={`px-2 py-1 rounded-md cursor-pointer ${
                  lang === 'fr' ? 'bg-[#1D4ED8] text-white' : 'text-slate-600'
                }`}
              >
                FR
              </button>
            </div>
            <button
              type="button"
              onClick={() => setMobileMenuOpen((v) => !v)}
              aria-label="Menu"
              className="p-2 text-slate-700 hover:text-[#0F172A] cursor-pointer"
            >
              {mobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
            </button>
          </div>
        </div>

        {/* Mobile Drawer */}
        {mobileMenuOpen && (
          <div className="md:hidden border-t border-slate-200 bg-white px-4 sm:px-6 py-4 space-y-2 shadow-lg animate-fade-up">
            {navItems.map((item) => (
              <a
                key={item.id}
                href={item.href}
                onClick={(e) => {
                  e.preventDefault();
                  handleNavigate(item.id);
                }}
                className={`block w-full text-left py-2.5 px-3 rounded-xl text-base font-bold transition-colors ${
                  activeSection === item.id
                    ? 'bg-blue-50 text-[#1D4ED8]'
                    : 'text-slate-700 hover:bg-slate-50'
                }`}
              >
                {item.label}
              </a>
            ))}
            <div className="pt-3 border-t border-slate-200">
              {authUser ? (
                <button
                  type="button"
                  onClick={() => void signOutUser()}
                  className="w-full py-3 bg-slate-100 border border-slate-300 text-sm font-bold text-[#0F172A] rounded-xl"
                >
                  {t(lang, 'Sign Out', 'Déconnexion')} ({authUser.email})
                </button>
              ) : (
                <a
                  href={SECTION_ROUTES.portal}
                  onClick={(e) => {
                    e.preventDefault();
                    handleNavigate('portal');
                  }}
                  className="block w-full text-center py-3 bg-[#1D4ED8] text-white text-sm font-bold rounded-xl"
                >
                  {t(lang, 'Manage Playlist', 'Gérer ma Playlist')}
                </a>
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
            lang={lang}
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
            lang={lang}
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
            onNavigate={(section) =>
              handleNavigate(
                section,
                section === 'activation' ? { activationTab: 'activate' } : undefined
              )
            }
          />
        )}

        {activeSection === 'activation' && (
          <ActivationResellerPortal
            lang={lang}
            authUser={authUser}
            reseller={reseller}
            devices={devices}
            activations={activations}
            portalSettings={portalSettings}
            initialMac={initialQuery.mac}
            initialKey={initialQuery.key}
            initialViewMode={activationViewMode}
            onSignInGoogle={handleSignInGoogle}
            onActivateMac={handleActivateMac}
            onDeleteDevice={handleDeleteDevice}
            onRechargeAdminCredits={handleRechargeAdminCredits}
            onNavigate={handleNavigate}
            onOpenDevicePlaylists={handleOpenDevicePlaylists}
          />
        )}

        {activeSection === 'admin' && (
          <AdminDashboard
            lang={lang}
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
            onDeleteDevice={handleDeleteDevice}
            onOpenDevicePlaylists={handleOpenDevicePlaylists}
            onForceSyncDevice={(dev) => handleForceSyncDevice(dev)}
          />
        )}

        {activeSection === 'contact' && (
          <ContactPage
            lang={lang}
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
      {/* QUIET FOOTER WITH MANDATORY LEGAL DISCLAIMER & DISTINCT LINKS       */}
      {/* =================================================================== */}
      <footer className="border-t border-slate-200 bg-[#F8FAFC]">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 py-10 sm:py-12 space-y-8">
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
                {t(
                  lang,
                  'Mandatory legal notice: Diamond+ is strictly a Media Player. Diamond+ does not provide, sell, distribute, or host any TV channels, M3U playlists, Xtream credentials, or audiovisual content.',
                  'Avertissement légal obligatoire : Diamond+ est uniquement un lecteur multimédia (Media Player). Diamond+ ne fournit, ne vend, ne distribue et n’héberge aucune chaîne de télévision, playlist M3U, identifiant Xtream ou contenu audiovisuel.'
                )}
              </p>
            </div>

            <div className="lg:col-span-4 space-y-2.5">
              <div className="text-sm font-bold text-[#0F172A]">Navigation</div>
              <div className="flex flex-wrap gap-x-5 gap-y-2 text-sm font-medium text-slate-600">
                {navItems.map((item) => (
                  <a
                    key={item.id}
                    href={item.href}
                    onClick={(e) => {
                      e.preventDefault();
                      handleNavigate(item.id);
                    }}
                    className="hover:text-[#1D4ED8] transition-colors cursor-pointer"
                  >
                    {item.label}
                  </a>
                ))}
              </div>
            </div>

            <div className="lg:col-span-3 space-y-2.5">
              <div className="text-sm font-bold text-[#0F172A]">
                {t(lang, 'Support & Application', 'Support & Application')}
              </div>
              <div className="text-sm text-slate-600 space-y-1.5 font-mono tabular-nums">
                <div>
                  {t(lang, 'TV Downloader Code:', 'Code Downloader TV :')}{' '}
                  {portalSettings.downloaderCode}
                </div>
                <div>
                  {t(lang, 'APK Version:', 'Version APK :')} v{portalSettings.appVersion}
                </div>
              </div>
            </div>
          </div>

          <div className="pt-6 border-t border-slate-200 flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-xs sm:text-sm text-slate-500">
            <span>
              © {new Date().getFullYear()} Diamond+ Media Player.{' '}
              {t(lang, 'All rights reserved.', 'Tous droits réservés.')}
            </span>
            <span>
              {t(
                lang,
                'No media content is included with the application.',
                'Aucun contenu multimédia n’est fourni avec l’application.'
              )}
            </span>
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

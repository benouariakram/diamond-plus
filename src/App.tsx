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
  addAdminCreditsFirestore,
  deletePlaylistFirestore,
  ensureResellerAndSeedDemoDevice,
  fetchActivationsFirestore,
  fetchDevicePlaylistsFirestore,
  fetchUserDevices,
  loadDemoState,
  publishDeviceSyncFirestore,
  saveDemoState,
  savePlaylistFirestore,
  setDefaultPlaylistFirestore,
  updateDeviceSettingsFirestore,
  upsertOrConnectDeviceFirestore,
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

  // Firebase Auth & in-memory Gmail OAuth access token state
  const [authUser, setAuthUser] = useState<User | null>(null);
  const [gmailAccessToken, setGmailAccessToken] = useState<string | null>(() =>
    getCachedAccessToken()
  );
  const [isLoadingData, setIsLoadingData] = useState(false);

  // Application Data State (Backed by Firebase Firestore when authenticated, Demo LocalStorage otherwise)
  const [demoState, setDemoState] = useState(() => loadDemoState());
  const [firestoreDevices, setFirestoreDevices] = useState<DiamondDevice[]>([]);
  const [firestorePlaylists, setFirestorePlaylists] = useState<DiamondPlaylist[]>([]);
  const [firestoreActivations, setFirestoreActivations] = useState<ActivationRecord[]>([]);
  const [firestoreReseller, setFirestoreReseller] = useState<ResellerProfile | null>(null);

  const [connectedDeviceId, setConnectedDeviceId] = useState<string | null>(null);
  const [pendingConnect, setPendingConnect] = useState<{
    mac: string;
    key: string;
    mode: 'connect' | 'register';
    platform: DevicePlatform;
  } | null>(null);
  const lastAuthUidRef = React.useRef<string | null>(null);

  // Startup Firestore connectivity validation
  useEffect(() => {
    void testFirestoreConnection();
  }, []);

  // Load authenticated user's Firestore workspace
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
      const uidChanged = lastAuthUidRef.current !== nextUid;
      lastAuthUidRef.current = nextUid;
      setAuthUser(user);
      if (uidChanged) {
        setConnectedDeviceId(null);
        setFirestorePlaylists([]);
      }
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

  const connectedDevice = useMemo(
    () => devices.find((d) => d.id === connectedDeviceId) || null,
    [devices, connectedDeviceId]
  );

  const previewDevice = useMemo(() => {
    if (connectedDevice) return connectedDevice;
    return (
      devices.find((d) => d.macAddress === DEMO_MAC) ||
      devices[0] ||
      demoState.devices[0]
    );
  }, [connectedDevice, devices, demoState.devices]);

  const activePlaylists = useMemo(() => {
    const targetId = connectedDevice?.id ?? previewDevice?.id;
    if (!targetId) return [];
    if (authUser) {
      return connectedDevice?.id === targetId ? firestorePlaylists : [];
    }
    return demoState.playlists[targetId] || [];
  }, [authUser, connectedDevice, previewDevice, firestorePlaylists, demoState.playlists]);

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

  const handleConnectDevice = useCallback(
    async (
      mac: string,
      deviceKey: string,
      overrideUser?: User | null
    ): Promise<{ ok: boolean; error?: string }> => {
      const normalizedMac = mac.trim().toUpperCase();
      const normalizedKey = deviceKey.trim();
      const normalizedId = macToDocId(normalizedMac);
      const activeUser = overrideUser ?? authUser;

      if (!activeUser && normalizedMac !== DEMO_MAC) {
        setPendingConnect({
          mac: normalizedMac,
          key: normalizedKey,
          mode: 'connect',
          platform: 'android_tv',
        });
        try {
          const result = await signInWithGoogle();
          setGmailAccessToken(result.accessToken);
          return { ok: true };
        } catch {
          setPendingConnect(null);
          return {
            ok: false,
            error:
              'Connexion Google requise pour associer votre adresse MAC et synchroniser vos playlists vers votre appareil.',
          };
        }
      }

      if (activeUser) {
        try {
          const result = await upsertOrConnectDeviceFirestore(activeUser, {
            macAddress: normalizedMac,
            deviceKey: normalizedKey,
            platform: 'android_tv',
          });
          setFirestoreDevices((prev) => {
            const exists = prev.some((d) => d.id === result.device.id);
            return exists
              ? prev.map((d) => (d.id === result.device.id ? result.device : d))
              : [result.device, ...prev];
          });
          setConnectedDeviceId(result.device.id);
          setFirestorePlaylists(result.playlists);
          return { ok: true };
        } catch (err) {
          const msg = err instanceof Error ? err.message : String(err);
          return {
            ok: false,
            error:
              msg.includes('déjà associée') ||
              msg.includes('Impossible d’associer') ||
              msg.includes('introuvable')
                ? msg
                : 'Erreur de connexion Firestore. Vérifiez que vous êtes connecté avec Google puis réessayez.',
          };
        }
      }

      const existingByMac = devices.find((d) => d.id === normalizedId);
      if (existingByMac) {
        if (existingByMac.deviceKey !== normalizedKey) {
          setDemoState((prev) => ({
            ...prev,
            devices: prev.devices.map((d) =>
              d.id === normalizedId ? { ...d, deviceKey: normalizedKey } : d
            ),
          }));
        }
        setConnectedDeviceId(existingByMac.id);
        return { ok: true };
      }

      return await handleRegisterDevice({
        macAddress: normalizedMac,
        deviceKey: normalizedKey,
        platform: 'android_tv',
      });
    },
    [authUser, devices]
  );

  const handleRegisterDevice = async (params: {
    macAddress: string;
    deviceKey: string;
    platform: DevicePlatform;
  }): Promise<{ ok: boolean; error?: string }> => {
    const normalizedMac = params.macAddress.trim().toUpperCase();
    const docId = macToDocId(normalizedMac);

    if (!authUser && normalizedMac !== DEMO_MAC) {
      setPendingConnect({
        mac: normalizedMac,
        key: params.deviceKey.trim(),
        mode: 'register',
        platform: params.platform,
      });
      try {
        const result = await signInWithGoogle();
        setGmailAccessToken(result.accessToken);
        return { ok: true };
      } catch {
        setPendingConnect(null);
        return {
          ok: false,
          error: 'Connexion Google requise pour enregistrer une nouvelle adresse MAC.',
        };
      }
    }

    if (authUser) {
      try {
        const res = await upsertOrConnectDeviceFirestore(authUser, {
          macAddress: normalizedMac,
          deviceKey: params.deviceKey.trim(),
          platform: params.platform,
        });
        setFirestoreDevices((prev) => {
          const exists = prev.some((d) => d.id === res.device.id);
          return exists
            ? prev.map((d) => (d.id === res.device.id ? res.device : d))
            : [res.device, ...prev];
        });
        setConnectedDeviceId(res.device.id);
        setFirestorePlaylists(res.playlists);
        return { ok: true };
      } catch (err) {
        return {
          ok: false,
          error:
            err instanceof Error ? err.message : 'Impossible d’enregistrer ou associer cet appareil.',
        };
      }
    }

    if (devices.some((d) => d.id === docId)) {
      return { ok: false, error: 'Cette adresse MAC est déjà enregistrée.' };
    }

    const expires = new Date();
    expires.setDate(expires.getDate() + 7);
    const newDevice: DiamondDevice = {
      id: docId,
      macAddress: normalizedMac,
      deviceKey: params.deviceKey,
      ownerId: 'demo_user',
      licenseType: 'trial_7_days',
      expiresAt: expires.toISOString(),
      parentalPin: '0000',
      theme: 'sapphire_dark',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      cacheClearedAt: '',
      platform: params.platform,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
    setDemoState((prev) => ({
      ...prev,
      devices: [newDevice, ...prev.devices],
      playlists: { ...prev.playlists, [docId]: [] },
    }));
    setConnectedDeviceId(docId);
    return { ok: true };
  };

  // Automatically complete pending MAC+Key pairing once Google Sign-In finishes
  useEffect(() => {
    if (!authUser || !pendingConnect) return;
    const target = pendingConnect;
    setPendingConnect(null);
    void (async () => {
      try {
        const res = await upsertOrConnectDeviceFirestore(authUser, {
          macAddress: target.mac,
          deviceKey: target.key,
          platform: target.platform,
        });
        setFirestoreDevices((prev) => {
          const exists = prev.some((d) => d.id === res.device.id);
          return exists
            ? prev.map((d) => (d.id === res.device.id ? res.device : d))
            : [res.device, ...prev];
        });
        setConnectedDeviceId(res.device.id);
        setFirestorePlaylists(res.playlists);
      } catch (err) {
        console.error('Auto-pair après Google Sign-In échoué:', err);
      }
    })();
  }, [authUser, pendingConnect]);

  const handleSavePlaylist = async (
    playlist: Omit<DiamondPlaylist, 'id' | 'deviceId' | 'ownerId' | 'createdAt' | 'updatedAt'>,
    existingId?: string
  ) => {
    if (!connectedDevice) return;

    if (authUser) {
      const sharedClientUid =
        connectedDevice.pairedClientUid ||
        (connectedDevice.ownerId !== authUser.uid ? authUser.uid : connectedDevice.ownerId);
      const saved = await savePlaylistFirestore(
        authUser,
        connectedDevice.id,
        playlist,
        existingId,
        sharedClientUid
      );
      let nextList = existingId
        ? firestorePlaylists.map((p) => (p.id === existingId ? saved : p))
        : [saved, ...firestorePlaylists];
      if (saved.isDefault) {
        await setDefaultPlaylistFirestore(connectedDevice.id, nextList, saved.id);
        nextList = nextList.map((p) => ({ ...p, isDefault: p.id === saved.id }));
      }
      setFirestorePlaylists(nextList);
      await publishDeviceSyncFirestore(connectedDevice, nextList);
      return;
    }

    setDemoState((prev) => {
      const current = prev.playlists[connectedDevice.id] || [];
      const id = existingId || `pl_${Date.now()}`;
      const newEntry: DiamondPlaylist = {
        ...playlist,
        id,
        deviceId: connectedDevice.id,
        ownerId: 'demo_user',
        updatedAt: new Date().toISOString(),
      };
      let updated = existingId
        ? current.map((p) => (p.id === existingId ? newEntry : p))
        : [newEntry, ...current];
      if (newEntry.isDefault) {
        updated = updated.map((p) => ({ ...p, isDefault: p.id === newEntry.id }));
      }
      return {
        ...prev,
        playlists: { ...prev.playlists, [connectedDevice.id]: updated },
      };
    });
  };

  const handleDeletePlaylist = async (playlistId: string) => {
    if (!connectedDevice) return;
    if (authUser) {
      await deletePlaylistFirestore(connectedDevice.id, playlistId);
      const nextList = firestorePlaylists.filter((p) => p.id !== playlistId);
      setFirestorePlaylists(nextList);
      await publishDeviceSyncFirestore(connectedDevice, nextList);
      return;
    }
    setDemoState((prev) => ({
      ...prev,
      playlists: {
        ...prev.playlists,
        [connectedDevice.id]: (prev.playlists[connectedDevice.id] || []).filter(
          (p) => p.id !== playlistId
        ),
      },
    }));
  };

  const handleSetDefaultPlaylist = async (playlistId: string) => {
    if (!connectedDevice) return;
    if (authUser) {
      await setDefaultPlaylistFirestore(connectedDevice.id, firestorePlaylists, playlistId);
      const nextList = firestorePlaylists.map((p) => ({ ...p, isDefault: p.id === playlistId }));
      setFirestorePlaylists(nextList);
      await publishDeviceSyncFirestore(connectedDevice, nextList);
      return;
    }
    setDemoState((prev) => ({
      ...prev,
      playlists: {
        ...prev.playlists,
        [connectedDevice.id]: (prev.playlists[connectedDevice.id] || []).map((p) => ({
          ...p,
          isDefault: p.id === playlistId,
        })),
      },
    }));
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

    if (authUser) {
      await updateDeviceSettingsFirestore(target.id, updates);
      const updatedTarget = { ...target, ...updates };
      setFirestoreDevices((prev) =>
        prev.map((d) => (d.id === target.id ? updatedTarget : d))
      );
      await publishDeviceSyncFirestore(
        updatedTarget,
        connectedDevice?.id === target.id ? firestorePlaylists : []
      );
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

    // Demo mode activation
    if (demoState.reseller.credits < cost) {
      return { ok: false, message: 'Crédits insuffisants en mode démo. Cliquez sur +10 crédits.' };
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
    if (!authUser) {
      return {
        ok: false,
        message: 'Connectez-vous avec Google pour pousser vos données vers l’application Android.',
      };
    }
    try {
      const playlistsForSync =
        connectedDevice?.id === dev.id
          ? firestorePlaylists
          : await fetchDevicePlaylistsFirestore(authUser, dev.id);
      const syncResult = await publishDeviceSyncFirestore(dev, playlistsForSync);
      if (!syncResult.ok) {
        return {
          ok: false,
          message: syncResult.error || 'Échec de synchronisation cloud vers l’appareil.',
        };
      }
      return {
        ok: true,
        message: `Synchronisé vers ${dev.macAddress} (Key ${dev.deviceKey}) — ${playlistsForSync.length} playlist(s). Cliquez sur Reload dans l’app Android.`,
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
    <div className="min-h-screen bg-[#08090D] text-[#F1F5F9] flex flex-col">
      {/* =================================================================== */}
      {/* TOP BAR CONTRACT (Strictly 3 zones separated by gap-8)              */}
      {/* =================================================================== */}
      <header className="sticky top-0 z-40 bg-[#08090D]/90 backdrop-blur-md border-b border-[#1F2433]">
        <div className="max-w-7xl mx-auto px-6 h-16 flex items-center justify-between gap-8">
          {/* Zone 1: Single-line Brand Wordmark */}
          <button
            type="button"
            onClick={() => handleNavigate('landing')}
            className="inline-flex items-center gap-2.5 text-lg font-display font-bold tracking-tight text-white whitespace-nowrap shrink-0 cursor-pointer"
          >
            <svg width="24" height="24" viewBox="0 0 36 36" fill="none" aria-hidden="true">
              <path
                d="M18 3L31 14L18 33L5 14L18 3Z"
                stroke="#38BDF8"
                strokeWidth="2.5"
                fill="#2563EB"
                fillOpacity="0.28"
              />
              <path d="M5 14H31M18 3L13 14L18 33L23 14L18 3Z" stroke="#38BDF8" strokeWidth="1.6" />
            </svg>
            <span>
              Diamond<span className="text-[#38BDF8]">+</span>
            </span>
          </button>

          {/* Zone 2: 5 Concise Single-Line Navigation Links */}
          <nav
            aria-label="Navigation principale"
            className="hidden md:flex items-center gap-7 text-sm font-medium"
          >
            {navItems.map((item) => {
              const active = activeSection === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => handleNavigate(item.id)}
                  className={`py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    active
                      ? 'text-white border-[#38BDF8]'
                      : 'text-slate-400 border-transparent hover:text-white'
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
                className="px-4 py-2 bg-[#12151E] hover:bg-[#1A1F2E] border border-[#1F2433] text-xs font-semibold text-slate-100 rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                Déconnexion
              </button>
            ) : (
              <button
                type="button"
                onClick={() => handleNavigate('portal')}
                className="px-4 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer"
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
            className="md:hidden p-2 text-slate-300 hover:text-white cursor-pointer"
          >
            {mobileMenuOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>
        </div>

        {/* Mobile Drawer */}
        {mobileMenuOpen && (
          <div className="md:hidden border-t border-[#1F2433] bg-[#0B0D14] px-6 py-4 space-y-2">
            {navItems.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => handleNavigate(item.id)}
                className={`block w-full text-left py-2.5 text-sm font-medium ${
                  activeSection === item.id ? 'text-[#38BDF8]' : 'text-slate-300'
                }`}
              >
                {item.label}
              </button>
            ))}
            <div className="pt-3 border-t border-[#1F2433]">
              {authUser ? (
                <button
                  type="button"
                  onClick={() => void signOutUser()}
                  className="w-full py-2.5 bg-[#12151E] border border-[#1F2433] text-xs font-semibold text-white rounded-lg"
                >
                  Déconnexion ({authUser.email})
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => handleNavigate('portal')}
                  className="w-full py-2.5 bg-[#2563EB] text-white text-xs font-semibold rounded-lg"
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
      <main className="flex-1">
        {activeSection === 'landing' && <LandingPage onNavigate={handleNavigate} />}

        {activeSection === 'portal' && (
          <ManagePlaylistPortal
            authUser={authUser}
            devices={devices}
            connectedDevice={connectedDevice}
            playlists={activePlaylists}
            isLoading={isLoadingData}
            initialMac={initialQuery.mac}
            initialKey={initialQuery.key}
            onSignInGoogle={handleSignInGoogle}
            onConnectDevice={handleConnectDevice}
            onRegisterDevice={handleRegisterDevice}
            onDisconnectDevice={() => setConnectedDeviceId(null)}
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
          <ContactPage authUser={authUser} onSignInGoogle={handleSignInGoogle} />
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
      <footer className="border-t border-[#1F2433] bg-[#0B0D14]">
        <div className="max-w-7xl mx-auto px-6 py-12 space-y-8">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
            <div className="lg:col-span-5 space-y-3">
              <div className="text-lg font-display font-bold text-white">
                Diamond<span className="text-[#38BDF8]">+</span>
              </div>
              <p className="text-xs text-slate-400 leading-relaxed max-w-md">
                Avertissement légal obligatoire : Diamond+ est uniquement un lecteur multimédia
                (Media Player). Diamond+ ne fournit, ne vend, ne distribue et n’héberge aucune
                chaîne de télévision, playlist M3U, identifiant Xtream ou contenu audiovisuel.
              </p>
            </div>

            <div className="lg:col-span-4 space-y-2.5">
              <div className="text-xs font-semibold text-white">Navigation</div>
              <div className="flex flex-wrap gap-x-6 gap-y-2 text-xs text-slate-400">
                {navItems.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => handleNavigate(item.id)}
                    className="hover:text-white transition-colors cursor-pointer"
                  >
                    {item.label}
                  </button>
                ))}
              </div>
            </div>

            <div className="lg:col-span-3 space-y-2.5">
              <div className="text-xs font-semibold text-white">Support & Documentation</div>
              <div className="text-xs text-slate-400 space-y-1">
                <div>Code Downloader TV : 849201</div>
                <div>MAC de démo : AA:BB:CC:11:22:33 (Clé 123456)</div>
              </div>
            </div>
          </div>

          <div className="pt-6 border-t border-[#1F2433] flex flex-col sm:flex-row sm:items-center justify-between gap-2 text-xs text-slate-500">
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

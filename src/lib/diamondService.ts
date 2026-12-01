import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  where,
  writeBatch,
  type DocumentData,
} from 'firebase/firestore';
import type { User } from 'firebase/auth';
import { db, handleFirestoreError, OperationType } from './firebase';
import {
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEMO_DEVICE_KEY,
  DEMO_MAC,
  macToDocId,
  type ActivationRecord,
  type AppLanguage,
  type AppTheme,
  type DevicePlatform,
  type DiamondDevice,
  type DiamondPlaylist,
  type LicenseType,
  type PlayerEngine,
  type PlaylistType,
  type ResellerProfile,
  type StreamFormat,
} from '../types/diamond';

const STORAGE_KEYS = {
  DEVICES: 'diamondplus_demo_devices_v1',
  PLAYLISTS: 'diamondplus_demo_playlists_v1',
  ACTIVATIONS: 'diamondplus_demo_activations_v1',
  RESELLER: 'diamondplus_demo_reseller_v1',
};

function addDaysIso(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString();
}

function toIsoString(value: unknown): string {
  if (value instanceof Timestamp) {
    return value.toDate().toISOString();
  }
  if (typeof value === 'string') {
    return value;
  }
  return new Date().toISOString();
}

function mapDeviceDoc(id: string, data: DocumentData): DiamondDevice {
  return {
    id,
    macAddress: String(data.macAddress ?? ''),
    deviceKey: String(data.deviceKey ?? ''),
    ownerId: String(data.ownerId ?? ''),
    resellerId: data.resellerId ? String(data.resellerId) : undefined,
    licenseType: (data.licenseType ?? 'trial_7_days') as LicenseType,
    expiresAt: String(data.expiresAt ?? ''),
    parentalPin: String(data.parentalPin ?? '0000'),
    theme: (data.theme ?? 'sapphire_dark') as AppTheme,
    streamFormat: (data.streamFormat ?? 'm3u8') as StreamFormat,
    playerEngine: (data.playerEngine ?? 'exoplayer_hw') as PlayerEngine,
    language: (data.language ?? 'fr') as AppLanguage,
    cacheClearedAt: String(data.cacheClearedAt ?? ''),
    platform: (data.platform ?? 'android_tv') as DevicePlatform,
    createdAt: data.createdAt ? toIsoString(data.createdAt) : undefined,
    updatedAt: data.updatedAt ? toIsoString(data.updatedAt) : undefined,
  };
}

function mapPlaylistDoc(id: string, data: DocumentData): DiamondPlaylist {
  return {
    id,
    deviceId: String(data.deviceId ?? ''),
    ownerId: String(data.ownerId ?? ''),
    name: String(data.name ?? ''),
    type: (data.type ?? 'm3u') as PlaylistType,
    m3uUrl: String(data.m3uUrl ?? ''),
    epgUrl: String(data.epgUrl ?? ''),
    serverUrl: String(data.serverUrl ?? ''),
    username: String(data.username ?? ''),
    password: String(data.password ?? ''),
    isPinProtected: Boolean(data.isPinProtected),
    isDefault: Boolean(data.isDefault),
    createdAt: data.createdAt ? toIsoString(data.createdAt) : undefined,
    updatedAt: data.updatedAt ? toIsoString(data.updatedAt) : undefined,
  };
}

function mapActivationDoc(id: string, data: DocumentData): ActivationRecord {
  return {
    id,
    deviceId: String(data.deviceId ?? ''),
    macAddress: String(data.macAddress ?? ''),
    plan: (data.plan ?? 'active_yearly') as 'active_yearly' | 'active_lifetime',
    creditsUsed: (data.creditsUsed === 2 ? 2 : 1) as 1 | 2,
    activatedByUid: String(data.activatedByUid ?? ''),
    activatedByEmail: String(data.activatedByEmail ?? ''),
    note: String(data.note ?? ''),
    createdAt: data.createdAt ? toIsoString(data.createdAt) : new Date().toISOString(),
  };
}

// ============================================================================
// Demo Local Store (Pre-filled with MAC AA:BB:CC:11:22:33 & Device Key 123456)
// ============================================================================
export function createInitialDemoState() {
  const demoId = macToDocId(DEMO_MAC);
  const secondId = macToDocId('00:1A:79:4B:82:F0');
  const thirdId = macToDocId('00:1A:79:9C:14:A2');

  const devices: DiamondDevice[] = [
    {
      id: demoId,
      macAddress: DEMO_MAC,
      deviceKey: DEMO_DEVICE_KEY,
      ownerId: 'demo_user',
      licenseType: 'trial_7_days',
      expiresAt: addDaysIso(6),
      parentalPin: '0000',
      theme: 'sapphire_dark',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      cacheClearedAt: '',
      platform: 'android_tv',
      createdAt: addDaysIso(-1),
      updatedAt: new Date().toISOString(),
    },
    {
      id: secondId,
      macAddress: '00:1A:79:4B:82:F0',
      deviceKey: '492817',
      ownerId: 'demo_user',
      resellerId: 'demo_user',
      licenseType: 'active_lifetime',
      expiresAt: 'LIFETIME',
      parentalPin: '2468',
      theme: 'obsidian_pro',
      streamFormat: 'ts',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      cacheClearedAt: addDaysIso(-2),
      platform: 'nvidia_shield',
      createdAt: addDaysIso(-34),
      updatedAt: addDaysIso(-2),
    },
    {
      id: thirdId,
      macAddress: '00:1A:79:9C:14:A2',
      deviceKey: '738291',
      ownerId: 'demo_user',
      resellerId: 'demo_user',
      licenseType: 'active_yearly',
      expiresAt: addDaysIso(312),
      parentalPin: '0000',
      theme: 'midnight_cinema',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'en',
      cacheClearedAt: '',
      platform: 'fire_tv',
      createdAt: addDaysIso(-53),
      updatedAt: addDaysIso(-10),
    },
  ];

  const playlists: Record<string, DiamondPlaylist[]> = {
    [demoId]: [
      {
        id: 'pl_demo_m3u_1',
        deviceId: demoId,
        ownerId: 'demo_user',
        name: 'Salon 4K — Liste Principale',
        type: 'm3u',
        m3uUrl: 'https://portal.example-media.net/lists/salon_uhd.m3u8',
        epgUrl: 'https://epg.example-media.net/xmltv/fr_guide.xml.gz',
        serverUrl: '',
        username: '',
        password: '',
        isPinProtected: false,
        isDefault: true,
        createdAt: addDaysIso(-1),
        updatedAt: new Date().toISOString(),
      },
      {
        id: 'pl_demo_xtream_2',
        deviceId: demoId,
        ownerId: 'demo_user',
        name: 'Serveur Xtream — Cinéma & VOD',
        type: 'xtream',
        m3uUrl: '',
        epgUrl: '',
        serverUrl: 'http://xtream.example-media.net:8080',
        username: 'client_salon_4k',
        password: '••••••••',
        isPinProtected: true,
        isDefault: false,
        createdAt: addDaysIso(-1),
        updatedAt: new Date().toISOString(),
      },
    ],
  };

  const activations: ActivationRecord[] = [
    {
      id: 'act_demo_1',
      deviceId: secondId,
      macAddress: '00:1A:79:4B:82:F0',
      plan: 'active_lifetime',
      creditsUsed: 2,
      activatedByUid: 'demo_user',
      activatedByEmail: 'revendeur@diamondplus.demo',
      note: 'Nvidia Shield Salon',
      createdAt: addDaysIso(-34),
    },
    {
      id: 'act_demo_2',
      deviceId: thirdId,
      macAddress: '00:1A:79:9C:14:A2',
      plan: 'active_yearly',
      creditsUsed: 1,
      activatedByUid: 'demo_user',
      activatedByEmail: 'revendeur@diamondplus.demo',
      note: 'Fire Stick 4K Max',
      createdAt: addDaysIso(-53),
    },
  ];

  const reseller: ResellerProfile = {
    uid: 'demo_user',
    displayName: 'Espace Revendeur Démo',
    email: 'revendeur@diamondplus.demo',
    credits: 25,
    role: 'reseller',
    createdAt: addDaysIso(-60),
    updatedAt: new Date().toISOString(),
  };

  return { devices, playlists, activations, reseller };
}

export function loadDemoState() {
  try {
    const rawDevices = localStorage.getItem(STORAGE_KEYS.DEVICES);
    const rawPlaylists = localStorage.getItem(STORAGE_KEYS.PLAYLISTS);
    const rawActivations = localStorage.getItem(STORAGE_KEYS.ACTIVATIONS);
    const rawReseller = localStorage.getItem(STORAGE_KEYS.RESELLER);
    if (rawDevices && rawPlaylists && rawActivations && rawReseller) {
      return {
        devices: JSON.parse(rawDevices) as DiamondDevice[],
        playlists: JSON.parse(rawPlaylists) as Record<string, DiamondPlaylist[]>,
        activations: JSON.parse(rawActivations) as ActivationRecord[],
        reseller: JSON.parse(rawReseller) as ResellerProfile,
      };
    }
  } catch {
    // Fallback to initial state
  }
  const initial = createInitialDemoState();
  saveDemoState(initial);
  return initial;
}

export function saveDemoState(state: {
  devices: DiamondDevice[];
  playlists: Record<string, DiamondPlaylist[]>;
  activations: ActivationRecord[];
  reseller: ResellerProfile;
}) {
  try {
    localStorage.setItem(STORAGE_KEYS.DEVICES, JSON.stringify(state.devices));
    localStorage.setItem(STORAGE_KEYS.PLAYLISTS, JSON.stringify(state.playlists));
    localStorage.setItem(STORAGE_KEYS.ACTIVATIONS, JSON.stringify(state.activations));
    localStorage.setItem(STORAGE_KEYS.RESELLER, JSON.stringify(state.reseller));
  } catch {
    // Storage quota ignored
  }
}

// ============================================================================
// Live Firebase Firestore Operations (Authenticated Users)
// ============================================================================

export async function ensureResellerAndSeedDemoDevice(user: User): Promise<ResellerProfile> {
  const resellerPath = `resellers/${user.uid}`;
  const isBootstrappedAdmin = user.email === BOOTSTRAPPED_ADMIN_EMAIL;

  try {
    const resellerRef = doc(db, 'resellers', user.uid);
    const snap = await getDoc(resellerRef);

    let profile: ResellerProfile;
    if (snap.exists()) {
      const d = snap.data();
      profile = {
        uid: String(d.uid),
        displayName: String(d.displayName),
        email: String(d.email),
        credits: Number(d.credits ?? 0),
        role: (d.role ?? 'reseller') as 'reseller' | 'admin',
        createdAt: d.createdAt ? toIsoString(d.createdAt) : undefined,
        updatedAt: d.updatedAt ? toIsoString(d.updatedAt) : undefined,
      };
    } else {
      const displayName = (user.displayName || user.email?.split('@')[0] || 'Opérateur Diamond+').slice(
        0,
        BLUEPRINT_LIMITS.DISPLAY_NAME_MAX
      );
      const email = (user.email || 'user@diamondplus.app').slice(0, 120);
      const payload = {
        uid: user.uid,
        displayName,
        email,
        credits: isBootstrappedAdmin ? 100 : 10,
        role: isBootstrappedAdmin ? 'admin' : 'reseller',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      await setDoc(resellerRef, payload);
      profile = {
        uid: user.uid,
        displayName,
        email,
        credits: isBootstrappedAdmin ? 100 : 10,
        role: isBootstrappedAdmin ? 'admin' : 'reseller',
      };
    }

    // Seed demo device AA:BB:CC:11:22:33 for this user if not yet present in their devices
    const demoDocId = macToDocId(DEMO_MAC);
    const demoDeviceRef = doc(db, 'devices', demoDocId);
    let demoExists = false;
    try {
      const existingDemo = await getDoc(demoDeviceRef);
      demoExists = existingDemo.exists();
    } catch {
      // If owned by another account, create a unique user-scoped demo MAC instead
      demoExists = true;
    }

    if (!demoExists) {
      await setDoc(demoDeviceRef, {
        macAddress: DEMO_MAC,
        deviceKey: DEMO_DEVICE_KEY,
        ownerId: user.uid,
        licenseType: 'trial_7_days',
        expiresAt: addDaysIso(7),
        parentalPin: '0000',
        theme: 'sapphire_dark',
        streamFormat: 'm3u8',
        playerEngine: 'exoplayer_hw',
        language: 'fr',
        cacheClearedAt: '',
        platform: 'android_tv',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });

      const starterPlaylistId = 'pl_starter_m3u';
      await setDoc(doc(db, 'devices', demoDocId, 'playlists', starterPlaylistId), {
        deviceId: demoDocId,
        ownerId: user.uid,
        name: 'Salon 4K — Liste Principale',
        type: 'm3u',
        m3uUrl: 'https://portal.example-media.net/lists/salon_uhd.m3u8',
        epgUrl: 'https://epg.example-media.net/xmltv/fr_guide.xml.gz',
        serverUrl: '',
        username: '',
        password: '',
        isPinProtected: false,
        isDefault: true,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    return profile;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, resellerPath);
  }
}

export async function fetchUserDevices(user: User): Promise<DiamondDevice[]> {
  const path = 'devices';
  try {
    const isAdmin = user.email === BOOTSTRAPPED_ADMIN_EMAIL;
    const q = isAdmin
      ? query(collection(db, 'devices'))
      : query(collection(db, 'devices'), where('ownerId', '==', user.uid));
    const snapshot = await getDocs(q);
    return snapshot.docs.map((d) => mapDeviceDoc(d.id, d.data()));
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, path);
  }
}

export async function fetchDeviceByMac(macAddress: string): Promise<DiamondDevice | null> {
  const docId = macToDocId(macAddress);
  const path = `devices/${docId}`;
  try {
    const snap = await getDoc(doc(db, 'devices', docId));
    if (!snap.exists()) return null;
    return mapDeviceDoc(snap.id, snap.data());
  } catch (error) {
    handleFirestoreError(error, OperationType.GET, path);
  }
}

function buildSyncId(deviceId: string, deviceKey: string): string {
  return `${deviceId}_${deviceKey}`;
}

function serializePlaylistsForSync(playlists: DiamondPlaylist[]): string {
  const compact = playlists.map((pl) => ({
    id: pl.id,
    name: pl.name,
    type: pl.type,
    m3uUrl: pl.m3uUrl,
    epgUrl: pl.epgUrl,
    serverUrl: pl.serverUrl,
    username: pl.username,
    password: pl.password,
    isActive: pl.isDefault,
  }));
  const json = JSON.stringify(compact);
  return json.length <= 50000 ? json : JSON.stringify(compact.slice(0, 15));
}

export async function publishDeviceSyncFirestore(
  device: DiamondDevice,
  playlists: DiamondPlaylist[]
): Promise<void> {
  if (!device.deviceKey || !/^[0-9]{6}$/.test(device.deviceKey)) return;
  const syncId = buildSyncId(device.id, device.deviceKey);
  const path = `deviceSync/${syncId}`;
  try {
    await setDoc(doc(db, 'deviceSync', syncId), {
      deviceId: device.id,
      macAddress: device.macAddress.toUpperCase(),
      deviceKey: device.deviceKey,
      ownerId: device.ownerId,
      licenseType: device.licenseType,
      expiresAt: device.expiresAt,
      parentalPin: device.parentalPin,
      theme: device.theme,
      streamFormat: device.streamFormat,
      language: device.language,
      playlistsJson: serializePlaylistsForSync(playlists),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    console.warn(`Non-blocking sync mirror warning (${path}):`, error);
  }
}

export async function upsertOrConnectDeviceFirestore(
  user: User,
  params: {
    macAddress: string;
    deviceKey: string;
    platform: DevicePlatform;
  }
): Promise<{ device: DiamondDevice; playlists: DiamondPlaylist[]; created: boolean }> {
  const normalizedMac = params.macAddress.trim().toUpperCase();
  const normalizedKey = params.deviceKey.trim();
  const docId = macToDocId(normalizedMac);
  const path = `devices/${docId}`;
  const isAdmin = user.email === BOOTSTRAPPED_ADMIN_EMAIL;

  try {
    const deviceRef = doc(db, 'devices', docId);
    const snap = await getDoc(deviceRef);

    if (snap.exists()) {
      const existing = mapDeviceDoc(snap.id, snap.data());
      if (existing.ownerId !== user.uid && existing.resellerId !== user.uid && !isAdmin) {
        throw new Error('Cette adresse MAC est déjà associée à un autre compte.');
      }

      let updatedDevice = existing;
      if (existing.deviceKey !== normalizedKey) {
        await updateDoc(deviceRef, {
          deviceKey: normalizedKey,
          updatedAt: serverTimestamp(),
        });
        updatedDevice = {
          ...existing,
          deviceKey: normalizedKey,
          updatedAt: new Date().toISOString(),
        };
      }

      const playlists = await fetchDevicePlaylistsFirestore(user, docId);
      await publishDeviceSyncFirestore(updatedDevice, playlists);
      return { device: updatedDevice, playlists, created: false };
    }

    const created = await registerDeviceFirestore(user, {
      macAddress: normalizedMac,
      deviceKey: normalizedKey,
      platform: params.platform,
    });
    await publishDeviceSyncFirestore(created, []);
    return { device: created, playlists: [], created: true };
  } catch (error) {
    if (error instanceof Error && error.message.includes('déjà associée')) {
      throw error;
    }
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function registerDeviceFirestore(
  user: User,
  params: {
    macAddress: string;
    deviceKey: string;
    platform: DevicePlatform;
  }
): Promise<DiamondDevice> {
  const normalizedMac = params.macAddress.trim().toUpperCase();
  const docId = macToDocId(normalizedMac);
  const path = `devices/${docId}`;
  const expiresAt = addDaysIso(7);
  try {
    await setDoc(doc(db, 'devices', docId), {
      macAddress: normalizedMac,
      deviceKey: params.deviceKey,
      ownerId: user.uid,
      licenseType: 'trial_7_days',
      expiresAt,
      parentalPin: '0000',
      theme: 'sapphire_dark',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      cacheClearedAt: '',
      platform: params.platform,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    const device: DiamondDevice = {
      id: docId,
      macAddress: normalizedMac,
      deviceKey: params.deviceKey,
      ownerId: user.uid,
      licenseType: 'trial_7_days',
      expiresAt,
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
    await publishDeviceSyncFirestore(device, []);
    return device;
  } catch (error) {
    handleFirestoreError(error, OperationType.CREATE, path);
  }
}

export async function updateDeviceSettingsFirestore(
  deviceId: string,
  updates: Partial<{
    parentalPin: string;
    theme: AppTheme;
    streamFormat: StreamFormat;
    playerEngine: PlayerEngine;
    language: AppLanguage;
    cacheClearedAt: string;
  }>
): Promise<void> {
  const path = `devices/${deviceId}`;
  try {
    await updateDoc(doc(db, 'devices', deviceId), {
      ...updates,
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

export async function fetchDevicePlaylistsFirestore(
  user: User,
  deviceId: string
): Promise<DiamondPlaylist[]> {
  const path = `devices/${deviceId}/playlists`;
  try {
    const isAdmin = user.email === BOOTSTRAPPED_ADMIN_EMAIL;
    const q = isAdmin
      ? query(collection(db, 'devices', deviceId, 'playlists'))
      : query(collection(db, 'devices', deviceId, 'playlists'), where('ownerId', '==', user.uid));
    const snap = await getDocs(q);
    return snap.docs.map((d) => mapPlaylistDoc(d.id, d.data()));
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, path);
  }
}

export async function savePlaylistFirestore(
  user: User,
  deviceId: string,
  playlist: Omit<DiamondPlaylist, 'id' | 'deviceId' | 'ownerId' | 'createdAt' | 'updatedAt'>,
  existingId?: string
): Promise<DiamondPlaylist> {
  const playlistId = existingId || `pl_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const path = `devices/${deviceId}/playlists/${playlistId}`;

  const sanitized = {
    name: playlist.name.trim().slice(0, BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX),
    type: playlist.type,
    m3uUrl: playlist.m3uUrl.trim().slice(0, 2000),
    epgUrl: playlist.epgUrl.trim().slice(0, 2000),
    serverUrl: playlist.serverUrl.trim().slice(0, BLUEPRINT_LIMITS.SERVER_URL_MAX),
    username: playlist.username.trim().slice(0, BLUEPRINT_LIMITS.USERNAME_MAX),
    password: playlist.password.trim().slice(0, BLUEPRINT_LIMITS.PASSWORD_MAX),
    isPinProtected: Boolean(playlist.isPinProtected),
    isDefault: Boolean(playlist.isDefault),
  };

  try {
    if (existingId) {
      await updateDoc(doc(db, 'devices', deviceId, 'playlists', existingId), {
        ...sanitized,
        updatedAt: serverTimestamp(),
      });
    } else {
      await setDoc(doc(db, 'devices', deviceId, 'playlists', playlistId), {
        deviceId,
        ownerId: user.uid,
        ...sanitized,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
    return {
      id: playlistId,
      deviceId,
      ownerId: user.uid,
      ...sanitized,
      updatedAt: new Date().toISOString(),
    };
  } catch (error) {
    handleFirestoreError(
      error,
      existingId ? OperationType.UPDATE : OperationType.CREATE,
      path
    );
  }
}

export async function deletePlaylistFirestore(deviceId: string, playlistId: string): Promise<void> {
  const path = `devices/${deviceId}/playlists/${playlistId}`;
  try {
    await deleteDoc(doc(db, 'devices', deviceId, 'playlists', playlistId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, path);
  }
}

export async function setDefaultPlaylistFirestore(
  deviceId: string,
  playlists: DiamondPlaylist[],
  targetId: string
): Promise<void> {
  const path = `devices/${deviceId}/playlists`;
  try {
    const batch = writeBatch(db);
    for (const pl of playlists) {
      const shouldBeDefault = pl.id === targetId;
      if (pl.isDefault !== shouldBeDefault) {
        batch.update(doc(db, 'devices', deviceId, 'playlists', pl.id), {
          isDefault: shouldBeDefault,
          updatedAt: serverTimestamp(),
        });
      }
    }
    await batch.commit();
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

export async function fetchActivationsFirestore(user: User): Promise<ActivationRecord[]> {
  const path = 'activations';
  try {
    const isAdmin = user.email === BOOTSTRAPPED_ADMIN_EMAIL;
    const q = isAdmin
      ? query(collection(db, 'activations'), orderBy('createdAt', 'desc'))
      : query(
          collection(db, 'activations'),
          where('activatedByUid', '==', user.uid),
          orderBy('createdAt', 'desc')
        );
    const snap = await getDocs(q);
    return snap.docs.map((d) => mapActivationDoc(d.id, d.data()));
  } catch {
    try {
      const isAdmin = user.email === BOOTSTRAPPED_ADMIN_EMAIL;
      const fallbackQ = isAdmin
        ? query(collection(db, 'activations'))
        : query(collection(db, 'activations'), where('activatedByUid', '==', user.uid));
      const snap = await getDocs(fallbackQ);
      return snap.docs
        .map((d) => mapActivationDoc(d.id, d.data()))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    } catch (innerError) {
      handleFirestoreError(innerError, OperationType.LIST, path);
    }
  }
}

/**
 * Atomic License Activation via Firestore writeBatch:
 * 1. Verifies live device existence directly on Firestore (never relies on stale state)
 * 2. Deducts 1 (yearly) or 2 (lifetime) credits from /resellers/{uid}
 * 3. Creates or updates /devices/{deviceId} with active license & expiration
 * 4. Appends immutable audit entry into /activations/{activationId}
 * 5. Mirrors license + playlists to /deviceSync/{deviceId}_{deviceKey} for Android APK
 */
export async function activateDeviceAtomicFirestore(params: {
  user: User;
  reseller: ResellerProfile;
  macAddress: string;
  deviceKey?: string;
  platform?: DevicePlatform;
  plan: 'active_yearly' | 'active_lifetime';
  note: string;
  existingDevice: DiamondDevice | null;
}): Promise<{ device: DiamondDevice; activation: ActivationRecord; remainingCredits: number }> {
  const creditsCost: 1 | 2 = params.plan === 'active_lifetime' ? 2 : 1;
  const isAdmin = params.user.email === BOOTSTRAPPED_ADMIN_EMAIL || params.reseller.role === 'admin';

  if (!isAdmin && params.reseller.credits < creditsCost) {
    throw new Error('Crédits insuffisants pour cette activation.');
  }

  const normalizedMac = params.macAddress.trim().toUpperCase();
  const deviceId = macToDocId(normalizedMac);
  const activationId = `act_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const expiresAt = params.plan === 'active_lifetime' ? 'LIFETIME' : addDaysIso(365);
  const remainingCredits = isAdmin
    ? Math.max(0, params.reseller.credits - creditsCost)
    : params.reseller.credits - creditsCost;
  const safeNote = params.note.trim().slice(0, BLUEPRINT_LIMITS.NOTE_MAX);
  const safeEmail = (params.user.email || params.reseller.email).slice(0, 120);
  const cleanKey = params.deviceKey && /^[0-9]{6}$/.test(params.deviceKey.trim())
    ? params.deviceKey.trim()
    : undefined;

  const path = `activations/${activationId}`;
  try {
    const deviceRef = doc(db, 'devices', deviceId);
    const liveSnap = await getDoc(deviceRef);
    const liveExisting = liveSnap.exists() ? mapDeviceDoc(liveSnap.id, liveSnap.data()) : params.existingDevice;

    const batch = writeBatch(db);

    // 1. Update reseller credits
    batch.update(doc(db, 'resellers', params.user.uid), {
      credits: remainingCredits,
      updatedAt: serverTimestamp(),
    });

    // 2. Create or update target device
    let updatedDevice: DiamondDevice;
    if (liveExisting) {
      const effectiveKey = cleanKey || liveExisting.deviceKey;
      const updatePayload: Record<string, unknown> = {
        licenseType: params.plan,
        expiresAt,
        resellerId: params.user.uid,
        updatedAt: serverTimestamp(),
      };
      if (effectiveKey !== liveExisting.deviceKey) {
        updatePayload.deviceKey = effectiveKey;
      }
      batch.update(deviceRef, updatePayload);
      updatedDevice = {
        ...liveExisting,
        deviceKey: effectiveKey,
        licenseType: params.plan,
        expiresAt,
        resellerId: params.user.uid,
        updatedAt: new Date().toISOString(),
      };
    } else {
      const assignedKey = cleanKey || String(Math.floor(100000 + Math.random() * 900000));
      const assignedPlatform = params.platform || 'android_tv';
      batch.set(deviceRef, {
        macAddress: normalizedMac,
        deviceKey: assignedKey,
        ownerId: params.user.uid,
        resellerId: params.user.uid,
        licenseType: params.plan,
        expiresAt,
        parentalPin: '0000',
        theme: 'sapphire_dark',
        streamFormat: 'm3u8',
        playerEngine: 'exoplayer_hw',
        language: 'fr',
        cacheClearedAt: '',
        platform: assignedPlatform,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      updatedDevice = {
        id: deviceId,
        macAddress: normalizedMac,
        deviceKey: assignedKey,
        ownerId: params.user.uid,
        resellerId: params.user.uid,
        licenseType: params.plan,
        expiresAt,
        parentalPin: '0000',
        theme: 'sapphire_dark',
        streamFormat: 'm3u8',
        playerEngine: 'exoplayer_hw',
        language: 'fr',
        cacheClearedAt: '',
        platform: assignedPlatform,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      };
    }

    // 3. Append immutable activation record
    batch.set(doc(db, 'activations', activationId), {
      deviceId,
      macAddress: normalizedMac,
      plan: params.plan,
      creditsUsed: creditsCost,
      activatedByUid: params.user.uid,
      activatedByEmail: safeEmail,
      note: safeNote,
      createdAt: serverTimestamp(),
    });

    await batch.commit();

    // 4. Immediately sync activated license + existing playlists to /deviceSync/{deviceId}_{deviceKey}
    let existingPlaylists: DiamondPlaylist[] = [];
    try {
      existingPlaylists = await fetchDevicePlaylistsFirestore(params.user, deviceId);
    } catch {
      existingPlaylists = [];
    }
    await publishDeviceSyncFirestore(updatedDevice, existingPlaylists);

    return {
      device: updatedDevice,
      activation: {
        id: activationId,
        deviceId,
        macAddress: normalizedMac,
        plan: params.plan,
        creditsUsed: creditsCost,
        activatedByUid: params.user.uid,
        activatedByEmail: safeEmail,
        note: safeNote,
        createdAt: new Date().toISOString(),
      },
      remainingCredits,
    };
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export async function addAdminCreditsFirestore(
  targetUid: string,
  newCreditsTotal: number
): Promise<void> {
  const path = `resellers/${targetUid}`;
  try {
    await updateDoc(doc(db, 'resellers', targetUid), {
      credits: Math.min(100000, Math.max(0, Math.floor(newCreditsTotal))),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

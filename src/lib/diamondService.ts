import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  where,
  writeBatch,
  type DocumentData,
  type Unsubscribe,
} from 'firebase/firestore';
import type { User } from 'firebase/auth';
import { db, handleFirestoreError, OperationType } from './firebase';
import {
  ADMIN_INFINITE_CREDITS,
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEMO_DEVICE_KEY,
  DEMO_MAC,
  emailToInviteId,
  macToDocId,
  type ActivationRecord,
  type AppLanguage,
  type AppTheme,
  type ContactMessage,
  type ContactMessageStatus,
  type CreditTransfer,
  type DevicePlatform,
  type DiamondDevice,
  type DiamondPlaylist,
  type LicenseType,
  type PlayerEngine,
  type PlaylistType,
  type ResellerInvite,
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
    pairedClientUid: data.pairedClientUid ? String(data.pairedClientUid) : undefined,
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
    sharedClientUid: data.sharedClientUid ? String(data.sharedClientUid) : undefined,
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

function mapResellerDoc(id: string, data: DocumentData): ResellerProfile {
  return {
    uid: String(data.uid ?? id),
    displayName: String(data.displayName ?? 'Revendeur'),
    email: String(data.email ?? ''),
    credits: Number(data.credits ?? 0),
    role: (data.role ?? 'reseller') as 'reseller' | 'admin',
    isBlocked: Boolean(data.isBlocked ?? false),
    blockedReason: String(data.blockedReason ?? ''),
    phone: String(data.phone ?? ''),
    note: String(data.note ?? ''),
    createdAt: data.createdAt ? toIsoString(data.createdAt) : undefined,
    updatedAt: data.updatedAt ? toIsoString(data.updatedAt) : undefined,
  };
}

function mapResellerInviteDoc(id: string, data: DocumentData): ResellerInvite {
  return {
    inviteId: String(data.inviteId ?? id),
    email: String(data.email ?? ''),
    displayName: String(data.displayName ?? ''),
    credits: Number(data.credits ?? 0),
    isBlocked: Boolean(data.isBlocked ?? false),
    blockedReason: String(data.blockedReason ?? ''),
    phone: String(data.phone ?? ''),
    note: String(data.note ?? ''),
    claimedByUid: String(data.claimedByUid ?? ''),
    createdAt: data.createdAt ? toIsoString(data.createdAt) : undefined,
    updatedAt: data.updatedAt ? toIsoString(data.updatedAt) : undefined,
  };
}

function mapActivationDoc(id: string, data: DocumentData): ActivationRecord {
  const rawCredits = Number(data.creditsUsed ?? 1);
  const creditsUsed = (rawCredits === 0 ? 0 : rawCredits === 2 ? 2 : 1) as 0 | 1 | 2;
  return {
    id,
    deviceId: String(data.deviceId ?? ''),
    macAddress: String(data.macAddress ?? ''),
    plan: (data.plan ?? 'active_yearly') as 'active_yearly' | 'active_lifetime',
    creditsUsed,
    activatedByUid: String(data.activatedByUid ?? ''),
    activatedByEmail: String(data.activatedByEmail ?? ''),
    note: String(data.note ?? ''),
    createdAt: data.createdAt ? toIsoString(data.createdAt) : new Date().toISOString(),
  };
}

function mapCreditTransferDoc(id: string, data: DocumentData): CreditTransfer {
  return {
    id,
    targetType: (data.targetType ?? 'reseller') as 'reseller' | 'invite',
    targetId: String(data.targetId ?? ''),
    targetEmail: String(data.targetEmail ?? ''),
    targetName: String(data.targetName ?? ''),
    deltaCredits: Number(data.deltaCredits ?? 0),
    newBalance: Number(data.newBalance ?? 0),
    note: String(data.note ?? ''),
    performedByUid: String(data.performedByUid ?? ''),
    performedByEmail: String(data.performedByEmail ?? ''),
    createdAt: data.createdAt ? toIsoString(data.createdAt) : new Date().toISOString(),
  };
}

function mapContactMessageDoc(id: string, data: DocumentData): ContactMessage {
  return {
    id,
    senderUid: String(data.senderUid ?? ''),
    name: String(data.name ?? ''),
    email: String(data.email ?? ''),
    phone: String(data.phone ?? ''),
    subject: String(data.subject ?? ''),
    macAddress: String(data.macAddress ?? ''),
    message: String(data.message ?? ''),
    status: (data.status ?? 'new') as ContactMessageStatus,
    createdAt: data.createdAt ? toIsoString(data.createdAt) : new Date().toISOString(),
    updatedAt: data.updatedAt ? toIsoString(data.updatedAt) : undefined,
  };
}

// ============================================================================
// Demo Local Store (Unauthenticated preview fallback)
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
      expiresAt: addDaysIso(14),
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
  ];

  const reseller: ResellerProfile = {
    uid: 'demo_user',
    displayName: 'Espace Revendeur Démo',
    email: 'revendeur@diamondplus.demo',
    credits: 0,
    role: 'reseller',
    isBlocked: false,
    blockedReason: '',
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
  const isBootstrappedAdmin =
    (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();

  try {
    const resellerRef = doc(db, 'resellers', user.uid);
    const snap = await getDoc(resellerRef);

    let profile: ResellerProfile;
    if (snap.exists()) {
      profile = mapResellerDoc(snap.id, snap.data());
      // Ensure bootstrapped admin always has admin role & infinite credits marker
      if (isBootstrappedAdmin && (profile.role !== 'admin' || profile.isBlocked)) {
        await updateDoc(resellerRef, {
          role: 'admin',
          credits: ADMIN_INFINITE_CREDITS,
          isBlocked: false,
          blockedReason: '',
          updatedAt: serverTimestamp(),
        });
        profile = {
          ...profile,
          role: 'admin',
          credits: ADMIN_INFINITE_CREDITS,
          isBlocked: false,
          blockedReason: '',
        };
      }
    } else {
      const email = (user.email || 'user@diamondplus.app').trim().toLowerCase().slice(0, 120);
      let displayName = (user.displayName || email.split('@')[0] || 'Opérateur Diamond+').slice(
        0,
        BLUEPRINT_LIMITS.DISPLAY_NAME_MAX
      );
      let startingCredits = isBootstrappedAdmin ? ADMIN_INFINITE_CREDITS : 0;
      let isBlocked = false;
      let blockedReason = '';
      let phone = '';
      let note = '';

      // Check if Admin pre-created an invite for this reseller's Gmail
      if (!isBootstrappedAdmin && email) {
        const inviteId = emailToInviteId(email);
        try {
          const inviteRef = doc(db, 'resellerInvites', inviteId);
          const inviteSnap = await getDoc(inviteRef);
          if (inviteSnap.exists()) {
            const inv = mapResellerInviteDoc(inviteSnap.id, inviteSnap.data());
            displayName = inv.displayName || displayName;
            startingCredits = inv.credits;
            isBlocked = inv.isBlocked;
            blockedReason = inv.blockedReason;
            phone = inv.phone;
            note = inv.note;

            if (!inv.claimedByUid) {
              await updateDoc(inviteRef, {
                claimedByUid: user.uid,
                updatedAt: serverTimestamp(),
              });
            }
          }
        } catch (inviteErr) {
          console.warn('Invite lookup skipped:', inviteErr);
        }
      }

      const payload = {
        uid: user.uid,
        displayName,
        email,
        credits: startingCredits,
        role: isBootstrappedAdmin ? 'admin' : 'reseller',
        isBlocked,
        blockedReason,
        phone,
        note,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      };
      await setDoc(resellerRef, payload);
      profile = {
        uid: user.uid,
        displayName,
        email,
        credits: startingCredits,
        role: isBootstrappedAdmin ? 'admin' : 'reseller',
        isBlocked,
        blockedReason,
        phone,
        note,
      };
    }

    // Seed demo device AA:BB:CC:11:22:33 for admin if not present yet
    const demoDocId = macToDocId(DEMO_MAC);
    const demoDeviceRef = doc(db, 'devices', demoDocId);
    let demoExists = false;
    try {
      const existingDemo = await getDoc(demoDeviceRef);
      demoExists = existingDemo.exists();
    } catch {
      demoExists = true;
    }

    if (!demoExists) {
      await setDoc(demoDeviceRef, {
        macAddress: DEMO_MAC,
        deviceKey: DEMO_DEVICE_KEY,
        ownerId: user.uid,
        licenseType: 'trial_7_days',
        expiresAt: addDaysIso(15),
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
    }

    return profile;
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, resellerPath);
  }
}

export async function fetchUserDevices(user: User): Promise<DiamondDevice[]> {
  const path = 'devices';
  try {
    const isAdmin =
      (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();
    if (isAdmin) {
      const snapshot = await getDocs(query(collection(db, 'devices')));
      return snapshot.docs.map((d) => mapDeviceDoc(d.id, d.data()));
    }
    const [ownerSnap, pairedSnap, resellerSnap] = await Promise.all([
      getDocs(query(collection(db, 'devices'), where('ownerId', '==', user.uid))),
      getDocs(query(collection(db, 'devices'), where('pairedClientUid', '==', user.uid))),
      getDocs(query(collection(db, 'devices'), where('resellerId', '==', user.uid))),
    ]);
    const merged = new Map<string, DiamondDevice>();
    for (const snap of [ownerSnap, pairedSnap, resellerSnap]) {
      for (const d of snap.docs) {
        merged.set(d.id, mapDeviceDoc(d.id, d.data()));
      }
    }
    return Array.from(merged.values()).sort((a, b) =>
      (b.updatedAt || '').localeCompare(a.updatedAt || '')
    );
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
    isPinProtected: Boolean(pl.isPinProtected),
    isActive: Boolean(pl.isDefault),
  }));
  const json = JSON.stringify(compact);
  return json.length <= 50000 ? json : JSON.stringify(compact.slice(0, 15));
}

export function parseSyncPlaylistsJson(
  raw: string,
  deviceId: string,
  ownerId: string
): DiamondPlaylist[] {
  try {
    const parsed = JSON.parse(raw || '[]');
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((item): item is Record<string, unknown> => Boolean(item && typeof item === 'object'))
      .map((item, idx) => ({
        id: String(item.id || `pl_sync_${idx + 1}`),
        deviceId,
        ownerId,
        name: String(item.name || 'Playlist').slice(0, BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX),
        type: (item.type === 'xtream' ? 'xtream' : 'm3u') as PlaylistType,
        m3uUrl: String(item.m3uUrl || '').slice(0, BLUEPRINT_LIMITS.M3U_URL_MAX),
        epgUrl: String(item.epgUrl || '').slice(0, BLUEPRINT_LIMITS.EPG_URL_MAX),
        serverUrl: String(item.serverUrl || '').slice(0, BLUEPRINT_LIMITS.SERVER_URL_MAX),
        username: String(item.username || '').slice(0, BLUEPRINT_LIMITS.USERNAME_MAX),
        password: String(item.password || '').slice(0, BLUEPRINT_LIMITS.PASSWORD_MAX),
        isPinProtected: Boolean(item.isPinProtected),
        isDefault: Boolean(item.isActive ?? item.isDefault),
      }));
  } catch {
    return [];
  }
}

function mapDeviceSyncDocToState(
  syncData: DocumentData,
  platformFallback: DevicePlatform = 'android_tv'
): { device: DiamondDevice; playlists: DiamondPlaylist[] } {
  const deviceId = String(syncData.deviceId ?? '');
  const ownerId = String(syncData.ownerId ?? 'device_self');
  const device: DiamondDevice = {
    id: deviceId,
    macAddress: String(syncData.macAddress ?? '').toUpperCase(),
    deviceKey: String(syncData.deviceKey ?? ''),
    ownerId,
    pairedClientUid: syncData.pairedClientUid ? String(syncData.pairedClientUid) : undefined,
    licenseType: (syncData.licenseType ?? 'trial_7_days') as LicenseType,
    expiresAt: String(syncData.expiresAt ?? addDaysIso(15)),
    parentalPin: String(syncData.parentalPin ?? '0000'),
    theme: (syncData.theme ?? 'sapphire_dark') as AppTheme,
    streamFormat: (syncData.streamFormat ?? 'm3u8') as StreamFormat,
    playerEngine: (syncData.playerEngine ?? 'exoplayer_hw') as PlayerEngine,
    language: (syncData.language ?? 'fr') as AppLanguage,
    cacheClearedAt: '',
    platform: platformFallback,
    updatedAt: syncData.updatedAt ? toIsoString(syncData.updatedAt) : new Date().toISOString(),
  };
  const playlists = parseSyncPlaylistsJson(
    String(syncData.playlistsJson ?? '[]'),
    deviceId,
    ownerId
  );
  return { device, playlists };
}

/**
 * Email-less / Passwordless Client Portal login using ONLY MAC Address + 6-digit Device Key.
 * Reads `/deviceSync/{MAC}_{KEY}` in Firestore; if not yet registered, automatically initializes
 * the device sync session (`trial_7_days`) so playlists can be added immediately and pushed
 * in real time to the Diamond+ app.
 */
export async function connectDeviceByMacAndKeyPasswordless(params: {
  macAddress: string;
  deviceKey: string;
  platform?: DevicePlatform;
}): Promise<{ device: DiamondDevice; playlists: DiamondPlaylist[]; created: boolean }> {
  const normalizedMac = params.macAddress.trim().toUpperCase();
  const normalizedKey = params.deviceKey.trim();
  const deviceId = macToDocId(normalizedMac);
  const syncId = buildSyncId(deviceId, normalizedKey);
  const path = `deviceSync/${syncId}`;
  const syncRef = doc(db, 'deviceSync', syncId);

  try {
    const snap = await getDoc(syncRef);
    if (snap.exists()) {
      const mapped = mapDeviceSyncDocToState(snap.data(), params.platform || 'android_tv');
      return { ...mapped, created: false };
    }

    const expiresAt = addDaysIso(15);
    await setDoc(syncRef, {
      deviceId,
      macAddress: normalizedMac,
      deviceKey: normalizedKey,
      ownerId: 'device_self',
      pairedClientUid: '',
      licenseType: 'trial_7_days',
      expiresAt,
      parentalPin: '0000',
      theme: 'sapphire_dark',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      playlistsJson: '[]',
      updatedAt: serverTimestamp(),
    });

    const createdDevice: DiamondDevice = {
      id: deviceId,
      macAddress: normalizedMac,
      deviceKey: normalizedKey,
      ownerId: 'device_self',
      licenseType: 'trial_7_days',
      expiresAt,
      parentalPin: '0000',
      theme: 'sapphire_dark',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      cacheClearedAt: '',
      platform: params.platform || 'android_tv',
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
    return { device: createdDevice, playlists: [], created: true };
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

/**
 * Live Firestore onSnapshot subscription for the connected MAC + Device Key.
 * Instantly reflects playlist changes and remote license activations from Admin/Resellers.
 */
export function subscribeDeviceSyncLive(
  macAddress: string,
  deviceKey: string,
  onUpdate: (state: { device: DiamondDevice; playlists: DiamondPlaylist[] }) => void,
  platformFallback: DevicePlatform = 'android_tv'
): Unsubscribe {
  const deviceId = macToDocId(macAddress);
  const syncId = buildSyncId(deviceId, deviceKey.trim());
  const path = `deviceSync/${syncId}`;
  return onSnapshot(
    doc(db, 'deviceSync', syncId),
    (snap) => {
      if (snap.exists()) {
        onUpdate(mapDeviceSyncDocToState(snap.data(), platformFallback));
      }
    },
    (error) => {
      try {
        handleFirestoreError(error, OperationType.GET, path);
      } catch (e) {
        console.error('DeviceSync live listener error:', e);
      }
    }
  );
}

/**
 * Saves updated playlists directly to `/deviceSync/{MAC}_{KEY}` without requiring email/Google sign-in.
 */
export async function updateDeviceSyncPlaylistsPasswordless(
  device: DiamondDevice,
  playlists: DiamondPlaylist[]
): Promise<void> {
  const syncId = buildSyncId(device.id, device.deviceKey);
  const path = `deviceSync/${syncId}`;
  try {
    await updateDoc(doc(db, 'deviceSync', syncId), {
      playlistsJson: serializePlaylistsForSync(playlists),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

/**
 * Saves player settings directly to `/deviceSync/{MAC}_{KEY}` without requiring email/Google sign-in.
 */
export async function updateDeviceSyncSettingsPasswordless(
  device: DiamondDevice,
  updates: Partial<{
    parentalPin: string;
    theme: AppTheme;
    streamFormat: StreamFormat;
    playerEngine: PlayerEngine;
    language: AppLanguage;
  }>
): Promise<void> {
  const syncId = buildSyncId(device.id, device.deviceKey);
  const path = `deviceSync/${syncId}`;
  const allowed: Record<string, unknown> = { updatedAt: serverTimestamp() };
  if (updates.parentalPin !== undefined) allowed.parentalPin = updates.parentalPin;
  if (updates.theme !== undefined) allowed.theme = updates.theme;
  if (updates.streamFormat !== undefined) allowed.streamFormat = updates.streamFormat;
  if (updates.playerEngine !== undefined) allowed.playerEngine = updates.playerEngine;
  if (updates.language !== undefined) allowed.language = updates.language;
  try {
    await updateDoc(doc(db, 'deviceSync', syncId), allowed);
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

/**
 * Customer self-service license activation using MAC Address + 6-digit Device Key.
 * Updates or initializes `/deviceSync/{MAC}_{KEY}` in Firestore so the Android TV app
 * unlocks immediately after customer checkout.
 */
export async function activateDeviceSelfServicePasswordless(params: {
  macAddress: string;
  deviceKey: string;
  plan: 'active_yearly' | 'active_lifetime';
  platform?: DevicePlatform;
}): Promise<DiamondDevice> {
  const normalizedMac = params.macAddress.trim().toUpperCase();
  const normalizedKey = params.deviceKey.trim();
  const deviceId = macToDocId(normalizedMac);
  const syncId = buildSyncId(deviceId, normalizedKey);
  const path = `deviceSync/${syncId}`;
  const syncRef = doc(db, 'deviceSync', syncId);
  const expiresAt = params.plan === 'active_lifetime' ? 'LIFETIME' : addDaysIso(365);

  try {
    const snap = await getDoc(syncRef);
    if (snap.exists()) {
      await updateDoc(syncRef, {
        licenseType: params.plan,
        expiresAt,
        updatedAt: serverTimestamp(),
      });
      const existing = mapDeviceSyncDocToState(snap.data(), params.platform || 'android_tv');
      return {
        ...existing.device,
        licenseType: params.plan,
        expiresAt,
        updatedAt: new Date().toISOString(),
      };
    }

    await setDoc(syncRef, {
      deviceId,
      macAddress: normalizedMac,
      deviceKey: normalizedKey,
      ownerId: 'device_self',
      pairedClientUid: '',
      licenseType: params.plan,
      expiresAt,
      parentalPin: '0000',
      theme: 'sapphire_dark',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      playlistsJson: '[]',
      updatedAt: serverTimestamp(),
    });

    return {
      id: deviceId,
      macAddress: normalizedMac,
      deviceKey: normalizedKey,
      ownerId: 'device_self',
      licenseType: params.plan,
      expiresAt,
      parentalPin: '0000',
      theme: 'sapphire_dark',
      streamFormat: 'm3u8',
      playerEngine: 'exoplayer_hw',
      language: 'fr',
      cacheClearedAt: '',
      platform: params.platform || 'android_tv',
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, path);
  }
}

export interface RecentClientDevice {
  macAddress: string;
  deviceKey: string;
  platform: DevicePlatform;
  licenseType: LicenseType;
  lastUsedAt: string;
}

const RECENT_DEVICES_STORAGE_KEY = 'diamondplus_recent_mac_devices_v1';

export function loadRecentClientDevices(): RecentClientDevice[] {
  try {
    const raw = localStorage.getItem(RECENT_DEVICES_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as RecentClientDevice[]) : [];
  } catch {
    return [];
  }
}

export function rememberRecentClientDevice(device: DiamondDevice): RecentClientDevice[] {
  const current = loadRecentClientDevices().filter(
    (d) => d.macAddress.toUpperCase() !== device.macAddress.toUpperCase()
  );
  const next: RecentClientDevice[] = [
    {
      macAddress: device.macAddress.toUpperCase(),
      deviceKey: device.deviceKey,
      platform: device.platform,
      licenseType: device.licenseType,
      lastUsedAt: new Date().toISOString(),
    },
    ...current,
  ].slice(0, 6);
  try {
    localStorage.setItem(RECENT_DEVICES_STORAGE_KEY, JSON.stringify(next));
  } catch {
    // Ignore storage quota errors
  }
  return next;
}

export async function publishDeviceSyncFirestore(
  device: DiamondDevice,
  playlists: DiamondPlaylist[],
  preserveExistingPlaylistsIfEmpty = false
): Promise<{ ok: boolean; syncId?: string; error?: string }> {
  if (!device.deviceKey || !/^[0-9]{6}$/.test(device.deviceKey)) {
    return { ok: false, error: 'Device Key à 6 chiffres requise pour la synchronisation Android.' };
  }
  const syncId = buildSyncId(device.id, device.deviceKey);
  const path = `deviceSync/${syncId}`;
  try {
    let playlistsJson = serializePlaylistsForSync(playlists);
    if (preserveExistingPlaylistsIfEmpty && playlists.length === 0) {
      const existingSnap = await getDoc(doc(db, 'deviceSync', syncId));
      if (existingSnap.exists()) {
        const existingJson = String(existingSnap.data().playlistsJson ?? '[]');
        if (existingJson && existingJson !== '[]') {
          playlistsJson = existingJson;
        }
      }
    }

    await setDoc(doc(db, 'deviceSync', syncId), {
      deviceId: device.id,
      macAddress: device.macAddress.toUpperCase(),
      deviceKey: device.deviceKey,
      ownerId: device.ownerId,
      pairedClientUid: device.pairedClientUid || '',
      licenseType: device.licenseType,
      expiresAt: device.expiresAt,
      parentalPin: device.parentalPin,
      theme: device.theme,
      streamFormat: device.streamFormat,
      playerEngine: device.playerEngine || 'exoplayer_hw',
      language: device.language,
      playlistsJson,
      updatedAt: serverTimestamp(),
    });
    return { ok: true, syncId };
  } catch (error) {
    const msg = error instanceof Error ? error.message : String(error);
    console.warn(`Sync mirror warning (${path}):`, error);
    return { ok: false, error: msg };
  }
}

export async function upsertOrConnectDeviceFirestore(
  user: User,
  params: {
    macAddress: string;
    deviceKey: string;
    platform: DevicePlatform;
  }
): Promise<{ device: DiamondDevice; playlists: DiamondPlaylist[]; created: boolean; synced: boolean }> {
  const normalizedMac = params.macAddress.trim().toUpperCase();
  const normalizedKey = params.deviceKey.trim();
  const docId = macToDocId(normalizedMac);
  const path = `devices/${docId}`;
  const isAdmin =
    (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();

  try {
    const deviceRef = doc(db, 'devices', docId);
    let snap;
    try {
      snap = await getDoc(deviceRef);
    } catch {
      // Access denied on /devices/{docId} means another owner/reseller created it.
      // Verify the capability pair via /deviceSync/{MAC}_{KEY} and claim pairedClientUid.
      const syncId = buildSyncId(docId, normalizedKey);
      const syncSnap = await getDoc(doc(db, 'deviceSync', syncId));
      if (!syncSnap.exists()) {
        throw new Error(
          'Impossible d’associer cette adresse MAC : vérifiez la Device Key à 6 chiffres affichée sur votre appareil.'
        );
      }

      try {
        await updateDoc(deviceRef, {
          pairedClientUid: user.uid,
          updatedAt: serverTimestamp(),
        });
      } catch {
        throw new Error('Cette adresse MAC est déjà associée à un autre compte client.');
      }

      const claimedSnap = await getDoc(deviceRef);
      if (!claimedSnap.exists()) {
        throw new Error('Appareil introuvable après appairage.');
      }
      const claimedDevice = mapDeviceDoc(claimedSnap.id, claimedSnap.data());
      let knownPlaylistIds: string[] = [];
      try {
        const raw = String(syncSnap.data().playlistsJson || '[]');
        const parsed = JSON.parse(raw) as Array<{ id?: string }>;
        knownPlaylistIds = parsed.map((p) => String(p.id || '')).filter(Boolean);
      } catch {
        knownPlaylistIds = [];
      }
      const playlists = await fetchDevicePlaylistsFirestore(user, docId, knownPlaylistIds);
      const syncRes = await publishDeviceSyncFirestore(claimedDevice, playlists);
      return { device: claimedDevice, playlists, created: false, synced: syncRes.ok };
    }

    if (snap.exists()) {
      const existing = mapDeviceDoc(snap.id, snap.data());
      const hasAccess =
        existing.ownerId === user.uid ||
        existing.pairedClientUid === user.uid ||
        existing.resellerId === user.uid ||
        isAdmin;

      if (!hasAccess) {
        if (existing.deviceKey === normalizedKey && !existing.pairedClientUid) {
          await updateDoc(deviceRef, {
            pairedClientUid: user.uid,
            updatedAt: serverTimestamp(),
          });
          const claimed: DiamondDevice = {
            ...existing,
            pairedClientUid: user.uid,
            updatedAt: new Date().toISOString(),
          };
          const playlists = await fetchDevicePlaylistsFirestore(user, docId);
          const syncRes = await publishDeviceSyncFirestore(claimed, playlists);
          return { device: claimed, playlists, created: false, synced: syncRes.ok };
        }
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
      const syncRes = await publishDeviceSyncFirestore(updatedDevice, playlists);
      return { device: updatedDevice, playlists, created: false, synced: syncRes.ok };
    }

    const created = await registerDeviceFirestore(user, {
      macAddress: normalizedMac,
      deviceKey: normalizedKey,
      platform: params.platform,
    });
    const syncRes = await publishDeviceSyncFirestore(created, []);
    return { device: created, playlists: [], created: true, synced: syncRes.ok };
  } catch (error) {
    if (
      error instanceof Error &&
      (error.message.includes('déjà associée') ||
        error.message.includes('Impossible d’associer') ||
        error.message.includes('introuvable'))
    ) {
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
  const expiresAt = addDaysIso(15);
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
  deviceId: string,
  extraPlaylistIds: string[] = []
): Promise<DiamondPlaylist[]> {
  const path = `devices/${deviceId}/playlists`;
  try {
    const isAdmin =
      (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();
    if (isAdmin) {
      const snap = await getDocs(query(collection(db, 'devices', deviceId, 'playlists')));
      return snap.docs.map((d) => mapPlaylistDoc(d.id, d.data()));
    }

    const [ownerSnap, sharedSnap] = await Promise.all([
      getDocs(query(collection(db, 'devices', deviceId, 'playlists'), where('ownerId', '==', user.uid))),
      getDocs(
        query(
          collection(db, 'devices', deviceId, 'playlists'),
          where('sharedClientUid', '==', user.uid)
        )
      ),
    ]);

    const merged = new Map<string, DiamondPlaylist>();
    for (const snap of [ownerSnap, sharedSnap]) {
      for (const d of snap.docs) {
        merged.set(d.id, mapPlaylistDoc(d.id, d.data()));
      }
    }

    for (const extraId of extraPlaylistIds) {
      if (!merged.has(extraId)) {
        try {
          const singleSnap = await getDoc(doc(db, 'devices', deviceId, 'playlists', extraId));
          if (singleSnap.exists()) {
            merged.set(singleSnap.id, mapPlaylistDoc(singleSnap.id, singleSnap.data()));
          }
        } catch {
          // Skip inaccessible doc
        }
      }
    }

    return Array.from(merged.values());
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, path);
  }
}

export async function savePlaylistFirestore(
  user: User,
  deviceId: string,
  playlist: Omit<DiamondPlaylist, 'id' | 'deviceId' | 'ownerId' | 'createdAt' | 'updatedAt'>,
  existingId?: string,
  sharedClientUid?: string
): Promise<DiamondPlaylist> {
  const playlistId = existingId || `pl_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const path = `devices/${deviceId}/playlists/${playlistId}`;

  const sanitized = {
    name: playlist.name.trim().slice(0, BLUEPRINT_LIMITS.PLAYLIST_NAME_MAX),
    type: playlist.type,
    m3uUrl: playlist.m3uUrl.trim().slice(0, BLUEPRINT_LIMITS.M3U_URL_MAX),
    epgUrl: playlist.epgUrl.trim().slice(0, BLUEPRINT_LIMITS.EPG_URL_MAX),
    serverUrl: playlist.serverUrl.trim().slice(0, BLUEPRINT_LIMITS.SERVER_URL_MAX),
    username: playlist.username.trim().slice(0, BLUEPRINT_LIMITS.USERNAME_MAX),
    password: playlist.password.trim().slice(0, BLUEPRINT_LIMITS.PASSWORD_MAX),
    isPinProtected: Boolean(playlist.isPinProtected),
    isDefault: Boolean(playlist.isDefault),
    sharedClientUid: (sharedClientUid || playlist.sharedClientUid || '').slice(0, 128),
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
    const isAdmin =
      (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();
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
      const isAdmin =
        (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();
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
 * - Admin (startime.iptv@gmail.com) has INFINITE credits (0 deducted).
 * - Blocked resellers (isBlocked === true) are rejected both client-side and in firestore.rules.
 * - Immediately mirrors license + playlists to /deviceSync/{MAC}_{KEY} for the Android APK.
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
  const isAdmin =
    (params.user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase() ||
    params.reseller.role === 'admin';

  if (!isAdmin && params.reseller.isBlocked) {
    throw new Error(
      params.reseller.blockedReason
        ? `Votre compte revendeur est bloqué : ${params.reseller.blockedReason}`
        : 'Votre compte revendeur est bloqué. Veuillez contacter l’administrateur.'
    );
  }

  const creditsCost: 0 | 1 | 2 = isAdmin ? 0 : params.plan === 'active_lifetime' ? 2 : 1;

  if (!isAdmin && params.reseller.credits < creditsCost) {
    throw new Error(
      `Crédits insuffisants (${params.reseller.credits} disponible(s)). Contactez l’administrateur pour acheter des crédits.`
    );
  }

  const normalizedMac = params.macAddress.trim().toUpperCase();
  const deviceId = macToDocId(normalizedMac);
  const activationId = `act_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const expiresAt = params.plan === 'active_lifetime' ? 'LIFETIME' : addDaysIso(365);
  const remainingCredits = isAdmin
    ? ADMIN_INFINITE_CREDITS
    : params.reseller.credits - creditsCost;
  const safeNote = params.note.trim().slice(0, BLUEPRINT_LIMITS.NOTE_MAX);
  const safeEmail = (params.user.email || params.reseller.email).slice(0, 120);
  const cleanKey =
    params.deviceKey && /^[0-9]{6}$/.test(params.deviceKey.trim())
      ? params.deviceKey.trim()
      : undefined;

  const path = `activations/${activationId}`;
  try {
    const deviceRef = doc(db, 'devices', deviceId);
    const liveSnap = await getDoc(deviceRef);
    const liveExisting = liveSnap.exists()
      ? mapDeviceDoc(liveSnap.id, liveSnap.data())
      : params.existingDevice;

    const batch = writeBatch(db);

    // 1. Deduct reseller credits ONLY for non-admin resellers (Admin has infinite credits)
    if (!isAdmin) {
      batch.update(doc(db, 'resellers', params.user.uid), {
        credits: remainingCredits,
        updatedAt: serverTimestamp(),
      });
    }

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

    // 4. Immediately sync activated license + existing playlists to /deviceSync/{MAC}_{KEY}
    // Preserve any client-added passwordless playlists if /devices/{id}/playlists is empty.
    let existingPlaylists: DiamondPlaylist[] = [];
    try {
      existingPlaylists = await fetchDevicePlaylistsFirestore(params.user, deviceId);
    } catch {
      existingPlaylists = [];
    }
    await publishDeviceSyncFirestore(updatedDevice, existingPlaylists, true);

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
      credits: Math.min(1000000, Math.max(0, Math.floor(newCreditsTotal))),
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

// ============================================================================
// Administrator Operations (Bootstrapped Admin: startime.iptv@gmail.com)
// ============================================================================

export async function fetchAllResellersAndInvitesAdmin(): Promise<{
  resellers: ResellerProfile[];
  invites: ResellerInvite[];
}> {
  try {
    const [resSnap, invSnap] = await Promise.all([
      getDocs(query(collection(db, 'resellers'))),
      getDocs(query(collection(db, 'resellerInvites'))),
    ]);
    const resellers = resSnap.docs
      .map((d) => mapResellerDoc(d.id, d.data()))
      .sort((a, b) => (b.createdAt || '').localeCompare(a.createdAt || ''));
    const invites = invSnap.docs
      .map((d) => mapResellerInviteDoc(d.id, d.data()))
      .sort((a, b) => (b.createdAt || '').localeCompare(a.createdAt || ''));
    return { resellers, invites };
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, 'resellers');
  }
}

export async function createResellerAccountAdmin(
  adminUser: User,
  params: {
    email: string;
    displayName: string;
    credits: number;
    phone: string;
    note: string;
  }
): Promise<{ mode: 'updated_existing' | 'created_invite'; email: string }> {
  const cleanEmail = params.email.trim().toLowerCase().slice(0, 120);
  const cleanName = params.displayName.trim().slice(0, BLUEPRINT_LIMITS.DISPLAY_NAME_MAX);
  const safeCredits = Math.min(1000000, Math.max(0, Math.floor(params.credits)));
  const safePhone = params.phone.trim().slice(0, BLUEPRINT_LIMITS.PHONE_MAX);
  const safeNote = params.note.trim().slice(0, BLUEPRINT_LIMITS.NOTE_MAX);
  const inviteId = emailToInviteId(cleanEmail);

  try {
    // Check if this email already has an active /resellers/{uid} profile
    const existingResellersSnap = await getDocs(query(collection(db, 'resellers')));
    const matchedResellerDoc = existingResellersSnap.docs.find(
      (d) => String(d.data().email || '').trim().toLowerCase() === cleanEmail
    );

    if (matchedResellerDoc) {
      const current = mapResellerDoc(matchedResellerDoc.id, matchedResellerDoc.data());
      const newBalance = Math.min(1000000, current.credits + safeCredits);
      const batch = writeBatch(db);
      batch.update(doc(db, 'resellers', matchedResellerDoc.id), {
        displayName: cleanName || current.displayName,
        credits: newBalance,
        phone: safePhone || current.phone || '',
        note: safeNote || current.note || '',
        isBlocked: false,
        blockedReason: '',
        updatedAt: serverTimestamp(),
      });
      if (safeCredits > 0) {
        const transferId = `tr_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
        batch.set(doc(db, 'creditTransfers', transferId), {
          targetType: 'reseller',
          targetId: matchedResellerDoc.id,
          targetEmail: cleanEmail,
          targetName: cleanName || current.displayName,
          deltaCredits: safeCredits,
          newBalance,
          note: safeNote || 'Attribution crédits revendeur',
          performedByUid: adminUser.uid,
          performedByEmail: (adminUser.email || BOOTSTRAPPED_ADMIN_EMAIL).slice(0, 120),
          createdAt: serverTimestamp(),
        });
      }
      await batch.commit();
      return { mode: 'updated_existing', email: cleanEmail };
    }

    // Otherwise create or update a ResellerInvite so credits & status apply automatically on their first Google Sign-In
    const inviteRef = doc(db, 'resellerInvites', inviteId);
    const existingInvite = await getDoc(inviteRef);
    const batch = writeBatch(db);

    if (existingInvite.exists()) {
      const prev = mapResellerInviteDoc(existingInvite.id, existingInvite.data());
      const newBalance = Math.min(1000000, prev.credits + safeCredits);
      batch.update(inviteRef, {
        displayName: cleanName || prev.displayName,
        credits: newBalance,
        phone: safePhone || prev.phone,
        note: safeNote || prev.note,
        isBlocked: false,
        blockedReason: '',
        updatedAt: serverTimestamp(),
      });
      if (safeCredits > 0) {
        const transferId = `tr_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
        batch.set(doc(db, 'creditTransfers', transferId), {
          targetType: 'invite',
          targetId: inviteId,
          targetEmail: cleanEmail,
          targetName: cleanName || prev.displayName,
          deltaCredits: safeCredits,
          newBalance,
          note: safeNote || 'Recharge compte revendeur invité',
          performedByUid: adminUser.uid,
          performedByEmail: (adminUser.email || BOOTSTRAPPED_ADMIN_EMAIL).slice(0, 120),
          createdAt: serverTimestamp(),
        });
      }
    } else {
      batch.set(inviteRef, {
        inviteId,
        email: cleanEmail,
        displayName: cleanName,
        credits: safeCredits,
        isBlocked: false,
        blockedReason: '',
        phone: safePhone,
        note: safeNote,
        claimedByUid: '',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      const transferId = `tr_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      batch.set(doc(db, 'creditTransfers', transferId), {
        targetType: 'invite',
        targetId: inviteId,
        targetEmail: cleanEmail,
        targetName: cleanName,
        deltaCredits: safeCredits,
        newBalance: safeCredits,
        note: safeNote || 'Création nouveau compte revendeur',
        performedByUid: adminUser.uid,
        performedByEmail: (adminUser.email || BOOTSTRAPPED_ADMIN_EMAIL).slice(0, 120),
        createdAt: serverTimestamp(),
      });
    }

    await batch.commit();
    return { mode: 'created_invite', email: cleanEmail };
  } catch (error) {
    handleFirestoreError(error, OperationType.WRITE, `resellerInvites/${inviteId}`);
  }
}

export async function adjustResellerCreditsAdmin(
  adminUser: User,
  params: {
    targetType: 'reseller' | 'invite';
    targetId: string;
    targetEmail: string;
    targetName: string;
    currentCredits: number;
    deltaCredits: number;
    note: string;
  }
): Promise<number> {
  const newBalance = Math.min(
    1000000,
    Math.max(0, Math.floor(params.currentCredits + params.deltaCredits))
  );
  const collectionName = params.targetType === 'reseller' ? 'resellers' : 'resellerInvites';
  const transferId = `tr_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;

  try {
    const batch = writeBatch(db);
    batch.update(doc(db, collectionName, params.targetId), {
      credits: newBalance,
      updatedAt: serverTimestamp(),
    });
    batch.set(doc(db, 'creditTransfers', transferId), {
      targetType: params.targetType,
      targetId: params.targetId,
      targetEmail: params.targetEmail.slice(0, 120),
      targetName: params.targetName.slice(0, BLUEPRINT_LIMITS.DISPLAY_NAME_MAX),
      deltaCredits: Math.floor(params.deltaCredits),
      newBalance,
      note: (params.note || 'Ajustement crédits administrateur').slice(0, BLUEPRINT_LIMITS.NOTE_MAX),
      performedByUid: adminUser.uid,
      performedByEmail: (adminUser.email || BOOTSTRAPPED_ADMIN_EMAIL).slice(0, 120),
      createdAt: serverTimestamp(),
    });
    await batch.commit();
    return newBalance;
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, `${collectionName}/${params.targetId}`);
  }
}

export async function setResellerBlockStatusAdmin(params: {
  targetType: 'reseller' | 'invite';
  targetId: string;
  isBlocked: boolean;
  blockedReason: string;
}): Promise<void> {
  const collectionName = params.targetType === 'reseller' ? 'resellers' : 'resellerInvites';
  const path = `${collectionName}/${params.targetId}`;
  try {
    await updateDoc(doc(db, collectionName, params.targetId), {
      isBlocked: params.isBlocked,
      blockedReason: params.isBlocked
        ? (params.blockedReason.trim() || 'Compte suspendu pour facture impayée').slice(
            0,
            BLUEPRINT_LIMITS.NOTE_MAX
          )
        : '',
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, path);
  }
}

export async function deleteResellerOrInviteAdmin(
  targetType: 'reseller' | 'invite',
  targetId: string
): Promise<void> {
  const collectionName = targetType === 'reseller' ? 'resellers' : 'resellerInvites';
  try {
    await deleteDoc(doc(db, collectionName, targetId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, `${collectionName}/${targetId}`);
  }
}

export async function fetchCreditTransfersAdmin(): Promise<CreditTransfer[]> {
  try {
    const snap = await getDocs(query(collection(db, 'creditTransfers')));
    return snap.docs
      .map((d) => mapCreditTransferDoc(d.id, d.data()))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, 'creditTransfers');
  }
}

// ============================================================================
// Contact Messages Operations (Contact Us -> Admin Inbox)
// ============================================================================

export async function submitContactMessageFirestore(
  user: User,
  params: {
    name: string;
    email: string;
    phone: string;
    subject: string;
    macAddress: string;
    message: string;
  }
): Promise<ContactMessage> {
  const msgId = `msg_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const path = `contactMessages/${msgId}`;
  const cleanPayload = {
    senderUid: user.uid,
    name: params.name.trim().slice(0, BLUEPRINT_LIMITS.DISPLAY_NAME_MAX),
    email: params.email.trim().slice(0, 120),
    phone: params.phone.trim().slice(0, BLUEPRINT_LIMITS.PHONE_MAX),
    subject: params.subject.trim().slice(0, BLUEPRINT_LIMITS.SUBJECT_MAX),
    macAddress: params.macAddress.trim().toUpperCase().slice(0, 17),
    message: params.message.trim().slice(0, BLUEPRINT_LIMITS.MESSAGE_MAX),
    status: 'new' as ContactMessageStatus,
  };

  try {
    await setDoc(doc(db, 'contactMessages', msgId), {
      ...cleanPayload,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    return {
      id: msgId,
      ...cleanPayload,
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    };
  } catch (error) {
    handleFirestoreError(error, OperationType.CREATE, path);
  }
}

export async function fetchContactMessagesAdmin(): Promise<ContactMessage[]> {
  try {
    const snap = await getDocs(query(collection(db, 'contactMessages')));
    return snap.docs
      .map((d) => mapContactMessageDoc(d.id, d.data()))
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  } catch (error) {
    handleFirestoreError(error, OperationType.LIST, 'contactMessages');
  }
}

export async function updateContactMessageStatusAdmin(
  messageId: string,
  status: ContactMessageStatus
): Promise<void> {
  try {
    await updateDoc(doc(db, 'contactMessages', messageId), {
      status,
      updatedAt: serverTimestamp(),
    });
  } catch (error) {
    handleFirestoreError(error, OperationType.UPDATE, `contactMessages/${messageId}`);
  }
}

export async function deleteContactMessageAdmin(messageId: string): Promise<void> {
  try {
    await deleteDoc(doc(db, 'contactMessages', messageId));
  } catch (error) {
    handleFirestoreError(error, OperationType.DELETE, `contactMessages/${messageId}`);
  }
}

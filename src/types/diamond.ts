/**
 * Diamond+ Core Domain Types & Blueprint-Synchronized Validation Constants
 * Strictly synchronized with firebase-blueprint.json and firestore.rules.
 */

export type LicenseType = 'trial_7_days' | 'active_yearly' | 'active_lifetime' | 'expired';
export type AppTheme = 'sapphire_dark' | 'obsidian_pro' | 'midnight_cinema';
export type StreamFormat = 'm3u8' | 'ts';
export type PlayerEngine = 'exoplayer_hw' | 'exoplayer_sw';
export type AppLanguage = 'fr' | 'en' | 'ar' | 'es';
export type DevicePlatform =
  | 'android_tv'
  | 'google_tv'
  | 'android_mobile'
  | 'fire_tv'
  | 'nvidia_shield';
export type PlaylistType = 'm3u' | 'xtream';
export type ResellerRole = 'reseller' | 'admin';
export type ContactMessageStatus = 'new' | 'read' | 'replied';

export const BLUEPRINT_LIMITS = {
  MAC_PATTERN: /^([0-9A-F]{2}:){5}[0-9A-F]{2}$/,
  DEVICE_KEY_PATTERN: /^[0-9]{6}$/,
  PIN_PATTERN: /^[0-9]{4}$/,
  ID_PATTERN: /^[a-zA-Z0-9_-]+$/,
  PLAYLIST_NAME_MAX: 80,
  M3U_URL_MAX: 2000,
  EPG_URL_MAX: 2000,
  SERVER_URL_MAX: 500,
  USERNAME_MAX: 120,
  PASSWORD_MAX: 120,
  DISPLAY_NAME_MAX: 80,
  NOTE_MAX: 200,
  PHONE_MAX: 40,
  SUBJECT_MAX: 120,
  MESSAGE_MAX: 2000,
} as const;

export const DEMO_MAC = 'AA:BB:CC:11:22:33';
export const DEMO_DEVICE_KEY = '123456';
export const DEMO_RESELLER_MAC = '00:1A:79:55:66:77';
export const DEMO_RESELLER_KEY = '654321';
export const BOOTSTRAPPED_ADMIN_EMAIL = 'startime.iptv@gmail.com';
export const DOWNLOADER_CODE = '849201';
export const ADMIN_INFINITE_CREDITS = 999999;

export interface PortalSettings {
  downloaderCode: string;
  appVersion: string;
  apkDownloadUrl: string;
  trialDays: number;
  priceYearlyMad: string;
  priceYearlyEur: string;
  priceLifetimeMad: string;
  priceLifetimeEur: string;
  supportWhatsapp: string;
  supportEmail: string;
  announcementText: string;
  updatedAt?: string;
}

export const DEFAULT_PORTAL_SETTINGS: PortalSettings = {
  downloaderCode: '849201',
  appVersion: '2.4.0',
  apkDownloadUrl:
    'https://github.com/benouariakram/diamond-plus/releases/latest/download/DiamondPlus-v2.4.0.apk',
  trialDays: 15,
  priceYearlyMad: '40,00 MAD',
  priceYearlyEur: '7,99 €',
  priceLifetimeMad: '114,99 MAD',
  priceLifetimeEur: '14,99 €',
  supportWhatsapp: '+212600000000',
  supportEmail: 'startime.iptv@gmail.com',
  announcementText:
    'Essai gratuit de 15 jours inclus automatiquement sur chaque nouvel appareil Android TV, Mi Box et Fire Stick.',
};

export interface ResellerTerminal {
  syncId: string;
  macAddress: string;
  deviceKey: string;
  displayName: string;
  email: string;
  phone: string;
  credits: number;
  isBlocked: boolean;
  blockedReason: string;
  note: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface DiamondDevice {
  id: string;
  macAddress: string;
  deviceKey: string;
  ownerId: string;
  resellerId?: string;
  pairedClientUid?: string;
  licenseType: LicenseType;
  expiresAt: string; // ISO date string or 'LIFETIME'
  parentalPin: string;
  theme: AppTheme;
  streamFormat: StreamFormat;
  playerEngine: PlayerEngine;
  language: AppLanguage;
  cacheClearedAt: string;
  platform: DevicePlatform;
  createdAt?: string;
  updatedAt?: string;
}

export interface DiamondPlaylist {
  id: string;
  deviceId: string;
  ownerId: string;
  sharedClientUid?: string;
  name: string;
  type: PlaylistType;
  m3uUrl: string;
  epgUrl: string;
  serverUrl: string;
  username: string;
  password: string;
  isPinProtected: boolean;
  isDefault: boolean;
  createdAt?: string;
  updatedAt?: string;
}

export interface ResellerProfile {
  uid: string;
  displayName: string;
  email: string;
  credits: number;
  role: ResellerRole;
  macAddress?: string;
  deviceKey?: string;
  isBlocked?: boolean;
  blockedReason?: string;
  phone?: string;
  note?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface ResellerInvite {
  inviteId: string;
  email: string;
  displayName: string;
  credits: number;
  isBlocked: boolean;
  blockedReason: string;
  phone: string;
  note: string;
  claimedByUid: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface CreditTransfer {
  id: string;
  targetType: 'reseller' | 'invite';
  targetId: string;
  targetEmail: string;
  targetName: string;
  deltaCredits: number;
  newBalance: number;
  note: string;
  performedByUid: string;
  performedByEmail: string;
  createdAt: string;
}

export interface ContactMessage {
  id: string;
  senderUid: string;
  name: string;
  email: string;
  phone: string;
  subject: string;
  macAddress: string;
  message: string;
  status: ContactMessageStatus;
  createdAt: string;
  updatedAt?: string;
}

export interface ActivationRecord {
  id: string;
  deviceId: string;
  macAddress: string;
  plan: 'active_yearly' | 'active_lifetime';
  creditsUsed: 0 | 1 | 2;
  activatedByUid: string;
  activatedByEmail: string;
  note: string;
  createdAt: string;
}

export type AppSection =
  | 'landing'
  | 'portal'
  | 'activation'
  | 'admin'
  | 'contact'
  | 'tv-preview';

/**
 * Normalizes an email address into the exact Firestore document ID used by /resellerInvites.
 * Must stay 100% identical to emailToInviteId() in firestore.rules.
 */
export function emailToInviteId(email: string): string {
  return email.trim().toLowerCase().replace(/[^a-z0-9]/g, '_');
}

/**
 * Formats user input into XX:XX:XX:XX:XX:XX uppercase hex MAC address.
 */
export function formatMacInput(raw: string): string {
  const cleaned = raw.replace(/[^0-9a-fA-F]/g, '').toUpperCase().slice(0, 12);
  const parts = cleaned.match(/.{1,2}/g);
  return parts ? parts.join(':') : '';
}

/**
 * Converts a formatted MAC address into a valid Firestore document ID (^[a-zA-Z0-9_-]+$).
 */
export function macToDocId(mac: string): string {
  return mac.trim().toUpperCase().replace(/:/g, '_');
}

export function isValidMac(mac: string): boolean {
  return BLUEPRINT_LIMITS.MAC_PATTERN.test(mac.trim().toUpperCase());
}

export function isValidDeviceKey(key: string): boolean {
  return BLUEPRINT_LIMITS.DEVICE_KEY_PATTERN.test(key.trim());
}

export function isValidPin(pin: string): boolean {
  return BLUEPRINT_LIMITS.PIN_PATTERN.test(pin.trim());
}

export function generateRandomDeviceKey(): string {
  return String(Math.floor(100000 + Math.random() * 900000));
}

export function generateRandomMacAddress(): string {
  const hex = () =>
    Math.floor(Math.random() * 256)
      .toString(16)
      .toUpperCase()
      .padStart(2, '0');
  return `00:1A:79:${hex()}:${hex()}:${hex()}`;
}

export function getLicenseLabel(licenseType: LicenseType): string {
  switch (licenseType) {
    case 'trial_7_days':
      return 'Essai gratuit 15 jours';
    case 'active_yearly':
      return 'Activé (1 An)';
    case 'active_lifetime':
      return 'Activé (À vie)';
    case 'expired':
      return 'Expiré';
  }
}

export function getPlatformLabel(platform: DevicePlatform): string {
  switch (platform) {
    case 'android_tv':
      return 'Android TV';
    case 'google_tv':
      return 'Google TV';
    case 'android_mobile':
      return 'Android Mobile / Tablette';
    case 'fire_tv':
      return 'Amazon Fire Stick';
    case 'nvidia_shield':
      return 'Nvidia Shield TV';
  }
}

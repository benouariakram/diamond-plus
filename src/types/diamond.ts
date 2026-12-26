/**
 * Diamond+ Core Domain Types & Blueprint-Synchronized Validation Constants
 * Strictly synchronized with firebase-blueprint.json and firestore.rules.
 */

export type LicenseType = 'trial_7_days' | 'active_yearly' | 'active_lifetime' | 'expired';
export type AppTheme =
  | 'diamond_neon'
  | 'diamond_gold'
  | 'diamond_navy'
  | 'diamond_luna'
  | 'diamond_buddy'
  | 'diamond_oled'
  | 'diamond_marquee'
  | 'diamond_pulse'
  | 'diamond_light'
  | 'diamond_hula'
  | 'diamond_mary'
  | 'diamond_zone'
  | 'diamond_ember'
  | 'diamond_jade'
  | 'diamond_dusk'
  | 'diamond_mesa'
  | 'sapphire_dark'
  | 'obsidian_pro'
  | 'midnight_cinema';
export type StreamFormat = 'm3u8' | 'ts';
export type PlayerEngine = 'exoplayer_hw' | 'exoplayer_sw';
export type AppLanguage = 'en' | 'fr' | 'ar' | 'es' | 'pt' | 'it' | 'ru' | 'el';

export interface DiamondAppThemeOption {
  id: AppTheme;
  name: string;
  descEn: string;
  descFr: string;
  swatches: [string, string, string, string];
}

export const DIAMOND_APP_THEMES: DiamondAppThemeOption[] = [
  {
    id: 'diamond_neon',
    name: 'Diamond Neon',
    descEn: 'Signature sapphire dark + electric cyan',
    descFr: 'Saphir sombre signature + cyan électrique',
    swatches: ['#070B14', '#0F172A', '#6366F1', '#00E5FF'],
  },
  {
    id: 'diamond_gold',
    name: 'Diamond Gold',
    descEn: 'Deep obsidian black & luxury warm gold',
    descFr: 'Noir obsidienne profond et or chaud luxe',
    swatches: ['#07080B', '#151820', '#2B2414', '#EAB308'],
  },
  {
    id: 'diamond_navy',
    name: 'Diamond Navy',
    descEn: 'Deep midnight slate & cobalt blue',
    descFr: 'Ardoise de minuit et bleu cobalt',
    swatches: ['#081020', '#101D36', '#1E3A5F', '#3B82F6'],
  },
  {
    id: 'diamond_luna',
    name: 'Diamond Luna',
    descEn: 'Cosmic twilight purple & rose pink',
    descFr: 'Violet cosmique et rose éclatant',
    swatches: ['#15122B', '#231D45', '#3C2F6B', '#F472B6'],
  },
  {
    id: 'diamond_buddy',
    name: 'Diamond Buddy',
    descEn: 'Cool steel navy & sky blue focus',
    descFr: 'Bleu acier froid et focus bleu ciel',
    swatches: ['#121821', '#1D2736', '#2E4360', '#38BDF8'],
  },
  {
    id: 'diamond_oled',
    name: 'Diamond OLED',
    descEn: 'Pure #000000 black & crisp white focus',
    descFr: 'Noir pur #000000 et focus blanc net',
    swatches: ['#000000', '#141414', '#3A3A3A', '#FFFFFF'],
  },
  {
    id: 'diamond_marquee',
    name: 'Diamond Marquee',
    descEn: 'Warm cinema espresso & amber gold',
    descFr: 'Expresso cinéma chaud et or ambré',
    swatches: ['#141210', '#24201B', '#3B332A', '#F59E0B'],
  },
  {
    id: 'diamond_pulse',
    name: 'Diamond Pulse',
    descEn: 'Deep forest emerald & vibrant green',
    descFr: 'Émeraude forêt et vert vibrant',
    swatches: ['#0A110D', '#122118', '#1A3A28', '#22C55E'],
  },
  {
    id: 'diamond_light',
    name: 'Diamond Light',
    descEn: 'Crisp studio daylight & sky cyan',
    descFr: 'Jour studio clair et cyan ciel',
    swatches: ['#F8FAFC', '#CBD5E1', '#64748B', '#0EA5E9'],
  },
  {
    id: 'diamond_hula',
    name: 'Diamond Hula',
    descEn: 'Deep ocean teal & bright aqua',
    descFr: 'Océan sarcelle profond et aqua vif',
    swatches: ['#061B21', '#0C2E38', '#134B5A', '#22D3EE'],
  },
  {
    id: 'diamond_mary',
    name: 'Diamond Mary',
    descEn: 'Velvet plum dark & crimson rose',
    descFr: 'Prune velours sombre et rose cramoisi',
    swatches: ['#190A19', '#29132B', '#421F44', '#F43F5E'],
  },
  {
    id: 'diamond_zone',
    name: 'Diamond Zone',
    descEn: 'OLED carbon black & high-visibility gold',
    descFr: 'Noir carbone OLED et or haute visibilité',
    swatches: ['#000000', '#161614', '#333126', '#FACC15'],
  },
  {
    id: 'diamond_ember',
    name: 'Diamond Ember',
    descEn: 'Warm obsidian ember & coral blush',
    descFr: 'Braise obsidienne chaude et corail',
    swatches: ['#1B0E0B', '#2E1813', '#4D281E', '#FB7185'],
  },
  {
    id: 'diamond_jade',
    name: 'Diamond Jade',
    descEn: 'Luxury dark jade & champagne gold',
    descFr: 'Jade sombre luxe et or champagne',
    swatches: ['#081912', '#102A1F', '#1B4533', '#D6B97B'],
  },
  {
    id: 'diamond_dusk',
    name: 'Diamond Dusk',
    descEn: 'Soft indigo twilight & lavender glow',
    descFr: 'Crépuscule indigo doux et lueur lavande',
    swatches: ['#14111E', '#231E33', '#3A3154', '#C4B5FD'],
  },
  {
    id: 'diamond_mesa',
    name: 'Diamond Mesa',
    descEn: 'Warm sandstone charcoal & desert mint',
    descFr: 'Charbon grès chaud et menthe désert',
    swatches: ['#181613', '#28241F', '#423B32', '#5EEAD4'],
  },
];

export const DIAMOND_TV_LANGUAGES: Array<{ code: AppLanguage; label: string }> = [
  { code: 'en', label: 'English (Default)' },
  { code: 'fr', label: 'Français (FR)' },
  { code: 'ar', label: 'العربية (AR)' },
  { code: 'es', label: 'Español (ES)' },
  { code: 'pt', label: 'Português (PT)' },
  { code: 'it', label: 'Italiano (IT)' },
  { code: 'ru', label: 'Русский (RU)' },
  { code: 'el', label: 'Ελληνικά (EL)' },
];

export function normalizeAppThemeId(raw: string | undefined | null): AppTheme {
  const val = (raw || '').trim().toLowerCase();
  if (val === 'sapphire_dark') return 'diamond_neon';
  if (val === 'obsidian_pro') return 'diamond_oled';
  if (val === 'midnight_cinema') return 'diamond_navy';
  const match = DIAMOND_APP_THEMES.find((t) => t.id === val);
  return match ? match.id : 'diamond_neon';
}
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

export type PaymentMethodId = 'stripe' | 'paypal' | 'whatsapp';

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
  paymentStripeEnabled: boolean;
  paymentPaypalEnabled: boolean;
  paymentWhatsappEnabled: boolean;
  stripeYearlyUrl: string;
  stripeLifetimeUrl: string;
  paypalYearlyUrl: string;
  paypalLifetimeUrl: string;
  updatedAt?: string;
}

export const DEFAULT_PORTAL_SETTINGS: PortalSettings = {
  downloaderCode: '849201',
  appVersion: '2.6.1',
  apkDownloadUrl:
    'https://github.com/benouariakram/diamond-plus/releases/latest/download/DiamondPlus-v2.6.1.apk',
  trialDays: 15,
  priceYearlyMad: '4,00 $',
  priceYearlyEur: '4,00 $',
  priceLifetimeMad: '10,00 $',
  priceLifetimeEur: '10,00 $',
  supportWhatsapp: '+212600000000',
  supportEmail: 'startime.iptv@gmail.com',
  announcementText:
    'Essai gratuit de 15 jours inclus automatiquement sur chaque nouvel appareil Android TV, Mi Box et Fire Stick.',
  paymentStripeEnabled: true,
  paymentPaypalEnabled: true,
  paymentWhatsappEnabled: true,
  stripeYearlyUrl: '',
  stripeLifetimeUrl: '',
  paypalYearlyUrl: '',
  paypalLifetimeUrl: '',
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
  parentalEnabled?: boolean;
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
  | 'tv-preview'
  | 'terms'
  | 'refund-policy'
  | 'privacy-policy'
  | 'disclaimer'
  | 'about';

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

import * as XLSX from 'xlsx';
import {
  formatMacInput,
  isValidDeviceKey,
  isValidMac,
  type AppLanguage,
  type AppTheme,
  type DevicePlatform,
  type DiamondDevice,
  type LicenseType,
  type PlayerEngine,
  type ResellerTerminal,
  type StreamFormat,
} from '../types/diamond';

export interface ParsedCustomerImportRow {
  rowNumber: number;
  macAddress: string;
  deviceKey: string;
  licenseType: LicenseType;
  expiresAt: string;
  platform: DevicePlatform;
  parentalPin: string;
  theme: AppTheme;
  streamFormat: StreamFormat;
  playerEngine: PlayerEngine;
  language: AppLanguage;
  resellerId: string;
  note: string;
}

export interface ParsedResellerImportRow {
  rowNumber: number;
  displayName: string;
  macAddress: string;
  deviceKey: string;
  credits: number;
  isBlocked: boolean;
  blockedReason: string;
  phone: string;
  email: string;
  note: string;
}

export interface GmailResellerExportRow {
  displayName: string;
  email: string;
  credits: number;
  isBlocked: boolean;
  blockedReason: string;
  phone: string;
  note: string;
  statusLabel: string;
}

function addDaysIso(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString();
}

function normalizeHeaderKey(raw: string): string {
  return raw
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]/g, '');
}

function getRowValue(normalizedRow: Record<string, unknown>, candidates: string[]): string {
  for (const key of candidates) {
    const val = normalizedRow[key];
    if (val !== undefined && val !== null && String(val).trim() !== '') {
      return String(val).trim();
    }
  }
  return '';
}

function getRawCellValue(normalizedRow: Record<string, unknown>, candidates: string[]): unknown {
  for (const key of candidates) {
    const val = normalizedRow[key];
    if (val !== undefined && val !== null && String(val).trim() !== '') {
      return val;
    }
  }
  return undefined;
}

function normalizeMacCell(raw: string): string {
  const formatted = formatMacInput(raw);
  return isValidMac(formatted) ? formatted : '';
}

function normalizeDeviceKeyCell(raw: string): string {
  const digits = raw.replace(/\D/g, '');
  if (!digits || digits.length > 6) return '';
  const padded = digits.padStart(6, '0');
  return isValidDeviceKey(padded) ? padded : '';
}

function normalizePinCell(raw: string): string {
  const digits = raw.replace(/\D/g, '');
  if (!digits || digits.length > 4) return '0000';
  return digits.padStart(4, '0');
}

function normalizeLicenseType(
  rawLicense: string,
  rawExpires: string,
  fallbackPlan: 'active_yearly' | 'active_lifetime'
): LicenseType {
  const lc = rawLicense
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();
  const expLc = rawExpires
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();

  if (
    lc.includes('lifetime') ||
    lc.includes('vie') ||
    lc.includes('perm') ||
    lc.includes('unlimit') ||
    lc.includes('illimit') ||
    expLc === 'lifetime' ||
    expLc === 'unlimited' ||
    expLc === 'illimitee'
  ) {
    return 'active_lifetime';
  }
  if (
    lc.includes('year') ||
    lc.includes('1an') ||
    lc.includes('1 an') ||
    lc === 'an' ||
    lc === 'annual' ||
    lc === 'annuel' ||
    lc === 'active_yearly' ||
    lc === 'active'
  ) {
    return 'active_yearly';
  }
  if (lc.includes('trial') || lc.includes('essai') || lc.includes('7_days') || lc.includes('15')) {
    return 'trial_7_days';
  }
  if (lc.includes('expir')) {
    return 'expired';
  }
  return fallbackPlan;
}

function normalizeExpiresAt(rawVal: unknown, licenseType: LicenseType): string {
  if (licenseType === 'active_lifetime') {
    return 'LIFETIME';
  }
  if (typeof rawVal === 'number' && Number.isFinite(rawVal) && rawVal > 20000) {
    // Excel serial date
    const parsed = XLSX.SSF.parse_date_code(rawVal);
    if (parsed && parsed.y && parsed.m && parsed.d) {
      const dt = new Date(Date.UTC(parsed.y, parsed.m - 1, parsed.d, 23, 59, 59));
      if (!Number.isNaN(dt.getTime())) {
        return dt.toISOString();
      }
    }
  }
  if (rawVal instanceof Date && !Number.isNaN(rawVal.getTime())) {
    return rawVal.toISOString();
  }
  const str = String(rawVal ?? '').trim();
  if (str && str.toUpperCase() !== 'LIFETIME' && str.toUpperCase() !== 'UNLIMITED') {
    const parsedTime = Date.parse(str);
    if (!Number.isNaN(parsedTime)) {
      return new Date(parsedTime).toISOString();
    }
  }
  if (licenseType === 'active_yearly') return addDaysIso(365);
  if (licenseType === 'trial_7_days') return addDaysIso(15);
  return new Date(Date.now() - 86400000).toISOString();
}

function normalizePlatform(raw: string): DevicePlatform {
  const val = raw.toLowerCase().trim();
  if (val.includes('google')) return 'google_tv';
  if (val.includes('mobile') || val.includes('phone') || val.includes('tablet')) {
    return 'android_mobile';
  }
  if (val.includes('fire') || val.includes('amazon')) return 'fire_tv';
  if (val.includes('shield') || val.includes('nvidia')) return 'nvidia_shield';
  return 'android_tv';
}

function normalizeTheme(raw: string): AppTheme {
  const val = raw.toLowerCase().trim();
  const validThemes: AppTheme[] = [
    'diamond_neon',
    'diamond_gold',
    'diamond_navy',
    'diamond_luna',
    'diamond_buddy',
    'diamond_oled',
    'diamond_marquee',
    'diamond_pulse',
    'diamond_light',
    'diamond_hula',
    'diamond_mary',
    'diamond_zone',
    'diamond_ember',
    'diamond_jade',
    'diamond_dusk',
    'diamond_mesa',
    'sapphire_dark',
    'obsidian_pro',
    'midnight_cinema',
  ];
  if (validThemes.includes(val as AppTheme)) return val as AppTheme;
  return 'diamond_neon';
}

function normalizeStreamFormat(raw: string): StreamFormat {
  return raw.toLowerCase().trim() === 'ts' ? 'ts' : 'm3u8';
}

function normalizePlayerEngine(raw: string): PlayerEngine {
  return raw.toLowerCase().includes('sw') ? 'exoplayer_sw' : 'exoplayer_hw';
}

function normalizeLanguage(raw: string): AppLanguage {
  const val = raw.toLowerCase().trim();
  if (
    val === 'en' ||
    val === 'fr' ||
    val === 'ar' ||
    val === 'es' ||
    val === 'pt' ||
    val === 'it' ||
    val === 'ru' ||
    val === 'el'
  ) {
    return val;
  }
  return 'en';
}

function normalizeBoolean(raw: unknown): boolean {
  if (typeof raw === 'boolean') return raw;
  if (typeof raw === 'number') return raw !== 0;
  const val = String(raw ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();
  return val === 'true' || val === '1' || val === 'yes' || val === 'oui' || val === 'blocked' || val === 'bloque';
}

function applyTextCellFormat(
  worksheet: XLSX.WorkSheet,
  rowCount: number,
  textColIndices: number[]
): void {
  for (let r = 1; r <= rowCount; r++) {
    for (const c of textColIndices) {
      const addr = XLSX.utils.encode_cell({ r, c });
      const cell = worksheet[addr];
      if (cell) {
        cell.t = 's';
        cell.v = String(cell.v ?? '');
        cell.z = '@';
      }
    }
  }
}

function todayStamp(): string {
  return new Date().toISOString().slice(0, 10);
}

// ============================================================================
// CUSTOMERS EXCEL EXPORT / TEMPLATE / IMPORT
// ============================================================================

export function exportCustomersToExcel(
  devices: DiamondDevice[],
  filenamePrefix = 'diamondplus-customers'
): number {
  const rows = devices.map((d) => ({
    'MAC Address': d.macAddress,
    'Device Key': String(d.deviceKey || '').padStart(6, '0'),
    'License Type': d.licenseType,
    'Expires At': d.licenseType === 'active_lifetime' ? 'LIFETIME' : d.expiresAt || '',
    Platform: d.platform || 'android_tv',
    'Parental PIN': String(d.parentalPin || '0000').padStart(4, '0'),
    Theme: d.theme || 'sapphire_dark',
    'Stream Format': d.streamFormat || 'm3u8',
    'Player Engine': d.playerEngine || 'exoplayer_hw',
    Language: d.language || 'fr',
    'Reseller ID': d.resellerId || '',
    'Owner ID': d.ownerId || '',
    'Updated At': d.updatedAt || '',
  }));

  const ws = XLSX.utils.json_to_sheet(rows, {
    header: [
      'MAC Address',
      'Device Key',
      'License Type',
      'Expires At',
      'Platform',
      'Parental PIN',
      'Theme',
      'Stream Format',
      'Player Engine',
      'Language',
      'Reseller ID',
      'Owner ID',
      'Updated At',
    ],
  });

  ws['!cols'] = [
    { wch: 20 },
    { wch: 13 },
    { wch: 17 },
    { wch: 26 },
    { wch: 16 },
    { wch: 13 },
    { wch: 16 },
    { wch: 14 },
    { wch: 16 },
    { wch: 11 },
    { wch: 24 },
    { wch: 24 },
    { wch: 24 },
  ];

  // Force string cell type on MAC, Device Key, and PIN so Excel never strips leading zeros
  applyTextCellFormat(ws, rows.length, [0, 1, 5]);

  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, 'Customers');
  XLSX.writeFile(wb, `${filenamePrefix}-${todayStamp()}.xlsx`);
  return rows.length;
}

export function downloadCustomersExcelTemplate(): void {
  const sampleRows = [
    {
      'MAC Address': '00:1A:79:11:22:33',
      'Device Key': '048291',
      'License Type': 'active_yearly',
      'Expires At': addDaysIso(365),
      Platform: 'android_tv',
      'Parental PIN': '0000',
      Note: 'Customer 1 Year example',
    },
    {
      'MAC Address': '00:1A:79:44:55:66',
      'Device Key': '789012',
      'License Type': 'active_lifetime',
      'Expires At': 'LIFETIME',
      Platform: 'fire_tv',
      'Parental PIN': '0000',
      Note: 'Customer Lifetime example',
    },
  ];

  const ws = XLSX.utils.json_to_sheet(sampleRows);
  ws['!cols'] = [
    { wch: 20 },
    { wch: 13 },
    { wch: 17 },
    { wch: 26 },
    { wch: 15 },
    { wch: 13 },
    { wch: 26 },
  ];
  applyTextCellFormat(ws, sampleRows.length, [0, 1, 5]);

  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, 'Customers_Template');
  XLSX.writeFile(wb, 'diamondplus-customers-template.xlsx');
}

export async function parseCustomersFromExcelFile(
  file: File,
  fallbackPlan: 'active_yearly' | 'active_lifetime' = 'active_yearly'
): Promise<{
  rows: ParsedCustomerImportRow[];
  skipped: { rowNumber: number; reason: string }[];
}> {
  const buffer = await file.arrayBuffer();
  const wb = XLSX.read(buffer, { type: 'array', cellDates: false });
  const sheetName = wb.SheetNames[0];
  if (!sheetName) {
    throw new Error('Empty Excel workbook / Classeur Excel vide.');
  }
  const sheet = wb.Sheets[sheetName];
  const rawRecords = XLSX.utils.sheet_to_json<Record<string, unknown>>(sheet, {
    defval: '',
    raw: true,
  });

  const rows: ParsedCustomerImportRow[] = [];
  const skipped: { rowNumber: number; reason: string }[] = [];

  rawRecords.forEach((rawObj, index) => {
    const rowNumber = index + 2; // +1 header, +1 1-indexed
    const normalized: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(rawObj)) {
      normalized[normalizeHeaderKey(k)] = v;
    }

    const rawMac = getRowValue(normalized, [
      'macaddress',
      'mac',
      'adressemac',
      'deviceid',
      'clientmac',
    ]);
    const rawKey = getRowValue(normalized, [
      'devicekey',
      'key',
      'cle',
      'code',
      'pinkey',
      'clientkey',
    ]);

    if (!rawMac && !rawKey) {
      return; // Skip blank trailing row
    }

    const macAddress = normalizeMacCell(rawMac);
    if (!macAddress) {
      skipped.push({ rowNumber, reason: `Invalid MAC Address ("${rawMac || 'empty'}")` });
      return;
    }

    const deviceKey = normalizeDeviceKeyCell(rawKey);
    const rawLicense = getRowValue(normalized, [
      'licensetype',
      'license',
      'licence',
      'plan',
      'formule',
      'formula',
      'type',
      'status',
      'statut',
    ]);
    const rawExpiresCell = getRawCellValue(normalized, [
      'expiresat',
      'expires',
      'expiration',
      'expiry',
      'dateexpiration',
    ]);
    const rawExpiresStr = rawExpiresCell !== undefined ? String(rawExpiresCell).trim() : '';

    const licenseType = normalizeLicenseType(rawLicense, rawExpiresStr, fallbackPlan);
    const expiresAt = normalizeExpiresAt(rawExpiresCell, licenseType);

    rows.push({
      rowNumber,
      macAddress,
      deviceKey,
      licenseType,
      expiresAt,
      platform: normalizePlatform(getRowValue(normalized, ['platform', 'plateforme', 'device'])),
      parentalPin: normalizePinCell(
        getRowValue(normalized, ['parentalpin', 'pin', 'codepin'])
      ),
      theme: normalizeTheme(getRowValue(normalized, ['theme'])),
      streamFormat: normalizeStreamFormat(
        getRowValue(normalized, ['streamformat', 'format'])
      ),
      playerEngine: normalizePlayerEngine(
        getRowValue(normalized, ['playerengine', 'player', 'engine'])
      ),
      language: normalizeLanguage(getRowValue(normalized, ['language', 'langue', 'lang'])),
      resellerId: getRowValue(normalized, ['resellerid', 'reseller', 'revendeur']).slice(0, 128),
      note: getRowValue(normalized, ['note', 'notes', 'comment', 'customer', 'client']).slice(
        0,
        200
      ),
    });
  });

  return { rows, skipped };
}

// ============================================================================
// RESELLERS EXCEL EXPORT / TEMPLATE / IMPORT
// ============================================================================

export function exportResellersToExcel(
  terminals: ResellerTerminal[],
  gmailResellers: GmailResellerExportRow[] = [],
  filenamePrefix = 'diamondplus-resellers'
): number {
  const macRows = terminals.map((t) => ({
    'Display Name': t.displayName,
    'MAC Address': t.macAddress,
    'Device Key': String(t.deviceKey || '').padStart(6, '0'),
    Credits: Math.max(0, Math.floor(Number(t.credits) || 0)),
    Blocked: t.isBlocked ? 'TRUE' : 'FALSE',
    'Blocked Reason': t.blockedReason || '',
    Phone: t.phone || '',
    Email: t.email || '',
    Note: t.note || '',
    'Created At': t.createdAt || '',
    'Updated At': t.updatedAt || '',
  }));

  const wsMac = XLSX.utils.json_to_sheet(macRows, {
    header: [
      'Display Name',
      'MAC Address',
      'Device Key',
      'Credits',
      'Blocked',
      'Blocked Reason',
      'Phone',
      'Email',
      'Note',
      'Created At',
      'Updated At',
    ],
  });
  wsMac['!cols'] = [
    { wch: 24 },
    { wch: 20 },
    { wch: 13 },
    { wch: 10 },
    { wch: 10 },
    { wch: 28 },
    { wch: 18 },
    { wch: 26 },
    { wch: 26 },
    { wch: 24 },
    { wch: 24 },
  ];
  applyTextCellFormat(wsMac, macRows.length, [1, 2, 6]);

  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, wsMac, 'Resellers_MAC_Key');

  if (gmailResellers.length > 0) {
    const gmailRows = gmailResellers.map((r) => ({
      'Display Name': r.displayName,
      Email: r.email,
      Credits: r.credits,
      Blocked: r.isBlocked ? 'TRUE' : 'FALSE',
      'Blocked Reason': r.blockedReason || '',
      Phone: r.phone || '',
      Note: r.note || '',
      Status: r.statusLabel,
    }));
    const wsGmail = XLSX.utils.json_to_sheet(gmailRows);
    wsGmail['!cols'] = [
      { wch: 24 },
      { wch: 28 },
      { wch: 10 },
      { wch: 10 },
      { wch: 28 },
      { wch: 18 },
      { wch: 26 },
      { wch: 22 },
    ];
    applyTextCellFormat(wsGmail, gmailRows.length, [5]);
    XLSX.utils.book_append_sheet(wb, wsGmail, 'Resellers_Gmail');
  }

  XLSX.writeFile(wb, `${filenamePrefix}-${todayStamp()}.xlsx`);
  return macRows.length + gmailResellers.length;
}

export function downloadResellersExcelTemplate(): void {
  const sampleRows = [
    {
      'Display Name': 'Store Casablanca',
      'MAC Address': '00:1A:79:55:66:77',
      'Device Key': '654321',
      Credits: 50,
      Blocked: 'FALSE',
      'Blocked Reason': '',
      Phone: '+212600000000',
      Email: '',
      Note: 'Main reseller',
    },
  ];

  const ws = XLSX.utils.json_to_sheet(sampleRows);
  ws['!cols'] = [
    { wch: 22 },
    { wch: 20 },
    { wch: 13 },
    { wch: 10 },
    { wch: 10 },
    { wch: 22 },
    { wch: 18 },
    { wch: 24 },
    { wch: 24 },
  ];
  applyTextCellFormat(ws, sampleRows.length, [1, 2, 6]);

  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, 'Resellers_Template');
  XLSX.writeFile(wb, 'diamondplus-resellers-template.xlsx');
}

export async function parseResellersFromExcelFile(file: File): Promise<{
  rows: ParsedResellerImportRow[];
  skipped: { rowNumber: number; reason: string }[];
}> {
  const buffer = await file.arrayBuffer();
  const wb = XLSX.read(buffer, { type: 'array', cellDates: false });
  const sheetName = wb.SheetNames[0];
  if (!sheetName) {
    throw new Error('Empty Excel workbook / Classeur Excel vide.');
  }
  const sheet = wb.Sheets[sheetName];
  const rawRecords = XLSX.utils.sheet_to_json<Record<string, unknown>>(sheet, {
    defval: '',
    raw: true,
  });

  const rows: ParsedResellerImportRow[] = [];
  const skipped: { rowNumber: number; reason: string }[] = [];

  rawRecords.forEach((rawObj, index) => {
    const rowNumber = index + 2;
    const normalized: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(rawObj)) {
      normalized[normalizeHeaderKey(k)] = v;
    }

    const rawMac = getRowValue(normalized, [
      'macaddress',
      'mac',
      'adressemac',
      'maclogin',
      'adressemaclogin',
    ]);
    const rawKey = getRowValue(normalized, [
      'devicekey',
      'key',
      'cle',
      'devicekeylogin',
      'code',
    ]);
    const rawName = getRowValue(normalized, [
      'displayname',
      'name',
      'nom',
      'boutique',
      'store',
      'reseller',
      'revendeur',
    ]);

    if (!rawMac && !rawKey && !rawName) {
      return;
    }

    const macAddress = normalizeMacCell(rawMac);
    if (!macAddress) {
      skipped.push({ rowNumber, reason: `Invalid MAC Address ("${rawMac || 'empty'}")` });
      return;
    }

    const deviceKey = normalizeDeviceKeyCell(rawKey);
    if (!deviceKey) {
      skipped.push({
        rowNumber,
        reason: `Invalid 6-digit Device Key ("${rawKey || 'empty'}")`,
      });
      return;
    }

    const rawCredits = getRawCellValue(normalized, [
      'credits',
      'credit',
      'solde',
      'balance',
      'soldecredits',
    ]);
    const parsedCredits = Math.min(
      1000000,
      Math.max(0, Math.floor(Number(rawCredits ?? 0) || 0))
    );

    const rawBlocked = getRawCellValue(normalized, ['blocked', 'isblocked', 'bloque', 'statut']);
    const isBlocked = normalizeBoolean(rawBlocked);

    rows.push({
      rowNumber,
      displayName: (rawName || `Reseller ${macAddress.slice(-5)}`).slice(0, 80),
      macAddress,
      deviceKey,
      credits: parsedCredits,
      isBlocked,
      blockedReason: getRowValue(normalized, ['blockedreason', 'reason', 'motif']).slice(0, 200),
      phone: getRowValue(normalized, ['phone', 'telephone', 'tel', 'whatsapp']).slice(0, 40),
      email: getRowValue(normalized, ['email', 'mail', 'gmail']).toLowerCase().slice(0, 120),
      note: getRowValue(normalized, ['note', 'notes', 'comment']).slice(0, 200),
    });
  });

  return { rows, skipped };
}

import React, { useEffect, useMemo, useRef, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  ArrowRightLeft,
  Ban,
  Check,
  Coins,
  Crown,
  Download,
  ExternalLink,
  FileSpreadsheet,
  History,
  KeyRound,
  ListVideo,
  LogIn,
  LogOut,
  MessageCircle,
  Search,
  Send,
  ShieldCheck,
  Trash2,
  Upload,
  Zap,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  DEFAULT_PORTAL_SETTINGS,
  formatMacInput,
  getLicenseLabel,
  getPlatformLabel,
  isValidMac,
  type ActivationRecord,
  type AppSection,
  type DiamondDevice,
  type LicenseType,
  type PortalSettings,
  type ResellerProfile,
  type ResellerTerminal,
} from '../types/diamond';
import {
  activateClientWithResellerTerminal,
  clearResellerTerminalSession,
  loadSavedResellerTerminalSession,
  loadTerminalActivatedDevices,
  loadTerminalActivations,
  loginResellerByMacAndKey,
  subscribeResellerTerminalLive,
  transferCreditsWithResellerTerminal,
} from '../lib/diamondService';
import { t, type WebLanguage } from '../lib/i18n';
import {
  downloadCustomersExcelTemplate,
  exportCustomersToExcel,
  parseCustomersFromExcelFile,
} from '../lib/excelBackup';

interface ActivationResellerPortalProps {
  lang?: WebLanguage;
  authUser: User | null;
  reseller: ResellerProfile;
  devices: DiamondDevice[];
  activations: ActivationRecord[];
  portalSettings?: PortalSettings;
  initialMac?: string;
  initialKey?: string;
  initialViewMode?: 'activate' | 'reseller';
  onSignInGoogle: () => Promise<void>;
  onActivateMac: (params: {
    macAddress: string;
    deviceKey?: string;
    plan: 'active_yearly' | 'active_lifetime';
    note: string;
  }) => Promise<{ ok: boolean; message: string }>;
  onDeleteDevice: (device: DiamondDevice) => Promise<void>;
  onRechargeAdminCredits: (amount: number) => Promise<void>;
  onNavigate: (section: AppSection) => void;
  onOpenDevicePlaylists: (mac: string, key: string) => Promise<void>;
}

export const ActivationResellerPortal: React.FC<ActivationResellerPortalProps> = ({
  lang = 'en',
  devices,
  activations,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  initialMac = '',
  initialKey = '',
  initialViewMode,
  onDeleteDevice,
  onNavigate,
  onOpenDevicePlaylists,
}) => {
  const [viewMode, setViewMode] = useState<'activate' | 'reseller'>(
    initialViewMode ?? (initialMac ? 'activate' : 'reseller')
  );

  useEffect(() => {
    if (initialViewMode) {
      setViewMode(initialViewMode);
    }
  }, [initialViewMode]);
  const [targetMac, setTargetMac] = useState(initialMac ? formatMacInput(initialMac) : '');
  const [targetKey, setTargetKey] = useState(initialKey ? initialKey.replace(/\D/g, '').slice(0, 6) : '');
  const [selectedPlan, setSelectedPlan] = useState<'active_yearly' | 'active_lifetime'>(
    'active_yearly'
  );
  const [note, setNote] = useState('');
  const [statusMessage, setStatusMessage] = useState<{ type: 'ok' | 'error'; text: string } | null>(
    null
  );
  const [busy, setBusy] = useState(false);

  // =========================================================================
  // RESELLER LOGIN BY MAC ADDRESS & DEVICE KEY
  // =========================================================================
  const savedSession = useMemo(() => loadSavedResellerTerminalSession(), []);
  const [resellerLoginMac, setResellerLoginMac] = useState(
    savedSession?.macAddress || ''
  );
  const [resellerLoginKey, setResellerLoginKey] = useState(
    savedSession?.deviceKey || ''
  );
  const [activeTerminal, setActiveTerminal] = useState<ResellerTerminal | null>(null);
  const [terminalLoading, setTerminalLoading] = useState(false);

  // Locally tracked devices and activations for MAC+Key reseller terminal sessions
  const [terminalDevicesVersion, setTerminalDevicesVersion] = useState(0);

  // Credit sale / transfer state for MAC+Key logged-in resellers
  const [recipientMac, setRecipientMac] = useState('');
  const [recipientKey, setRecipientKey] = useState('');
  const [recipientName, setRecipientName] = useState('');
  const [creditsToSell, setCreditsToSell] = useState('10');
  const [transferNote, setTransferNote] = useState('');
  const [sellingCredits, setSellingCredits] = useState(false);

  // Auto-restore saved Reseller MAC + Device Key session on mount
  useEffect(() => {
    if (!savedSession) return;
    let mounted = true;
    loginResellerByMacAndKey({
      macAddress: savedSession.macAddress,
      deviceKey: savedSession.deviceKey,
    })
      .then((term) => {
        if (mounted) {
          setActiveTerminal(term);
        }
      })
      .catch(() => {
        // Ignore auto-restore error
      });
    return () => {
      mounted = false;
    };
  }, [savedSession]);

  // Live Firestore subscription for the connected Reseller MAC + Key terminal
  useEffect(() => {
    if (!activeTerminal) return;
    const unsub = subscribeResellerTerminalLive(
      activeTerminal.macAddress,
      activeTerminal.deviceKey,
      (updated) => {
        setActiveTerminal(updated);
      }
    );
    return () => unsub();
  }, [activeTerminal?.syncId]);

  // Reseller device table search & filter
  const [searchQuery, setSearchQuery] = useState('');
  const [licenseFilter, setLicenseFilter] = useState<'all' | LicenseType>('all');

  // Reseller Excel import / export state
  const resellerFileInputRef = useRef<HTMLInputElement | null>(null);
  const [bulkFallbackPlan, setBulkFallbackPlan] = useState<'active_yearly' | 'active_lifetime'>(
    'active_yearly'
  );
  const [importingClients, setImportingClients] = useState(false);

  const isBlocked = Boolean(activeTerminal?.isBlocked);
  const blockedReasonText = activeTerminal?.blockedReason || '';

  /**
   * STRICT RESELLER MAC VISIBILITY:
   * Only shows MAC addresses that were activated by the currently logged-in Reseller (MAC + Device Key).
   * If no reseller is logged in, returns an empty list.
   */
  const visibleDevices = useMemo<DiamondDevice[]>(() => {
    void terminalDevicesVersion;
    if (!activeTerminal) return [];

    const byId = new Map<string, DiamondDevice>();
    const termSyncId = activeTerminal.syncId;

    for (const termDev of loadTerminalActivatedDevices(termSyncId)) {
      if (
        termDev.licenseType === 'active_yearly' ||
        termDev.licenseType === 'active_lifetime'
      ) {
        byId.set(termDev.id, termDev);
      }
    }
    for (const dev of devices) {
      if (
        (dev.resellerId === termSyncId || dev.ownerId === termSyncId) &&
        (dev.licenseType === 'active_yearly' || dev.licenseType === 'active_lifetime')
      ) {
        byId.set(dev.id, dev);
      }
    }
    return Array.from(byId.values());
  }, [activeTerminal, devices, terminalDevicesVersion]);

  const visibleActivations = useMemo<ActivationRecord[]>(() => {
    void terminalDevicesVersion;
    if (!activeTerminal) return [];
    const termSyncId = activeTerminal.syncId;
    const localTermActs = loadTerminalActivations(termSyncId);
    const firestoreTermActs = activations.filter((a) => a.activatedByUid === termSyncId);
    const byId = new Map<string, ActivationRecord>();
    for (const act of [...localTermActs, ...firestoreTermActs]) {
      byId.set(act.id, act);
    }
    return Array.from(byId.values()).sort((a, b) =>
      (b.createdAt || '').localeCompare(a.createdAt || '')
    );
  }, [activeTerminal, activations, terminalDevicesVersion]);

  const matchedDevice = useMemo(() => {
    const clean = targetMac.trim().toUpperCase();
    return visibleDevices.find((d) => d.macAddress.toUpperCase() === clean) || null;
  }, [visibleDevices, targetMac]);

  const filteredDevices = useMemo(() => {
    return visibleDevices.filter((dev) => {
      const matchesFilter = licenseFilter === 'all' || dev.licenseType === licenseFilter;
      const q = searchQuery.trim().toLowerCase();
      const matchesQuery =
        !q ||
        dev.macAddress.toLowerCase().includes(q) ||
        dev.deviceKey.includes(q) ||
        getPlatformLabel(dev.platform).toLowerCase().includes(q);
      return matchesFilter && matchesQuery;
    });
  }, [visibleDevices, licenseFilter, searchQuery]);

  const activeCount = useMemo(
    () =>
      visibleDevices.filter(
        (d) => d.licenseType === 'active_yearly' || d.licenseType === 'active_lifetime'
      ).length,
    [visibleDevices]
  );

  const whatsappDigits = (portalSettings.supportWhatsapp || '+212600000000').replace(
    /[^0-9]/g,
    ''
  );
  const selectedPlanLabel =
    selectedPlan === 'active_lifetime'
      ? `${t(lang, 'Lifetime License', 'Licence À Vie')} (${portalSettings.priceLifetimeMad}${portalSettings.priceLifetimeEur && portalSettings.priceLifetimeEur !== portalSettings.priceLifetimeMad ? ` / ${portalSettings.priceLifetimeEur}` : ''})`
      : `${t(lang, '1-Year License', 'Licence 1 An')} (${portalSettings.priceYearlyMad}${portalSettings.priceYearlyEur && portalSettings.priceYearlyEur !== portalSettings.priceYearlyMad ? ` / ${portalSettings.priceYearlyEur}` : ''})`;

  const whatsappActivationUrl = `https://wa.me/${whatsappDigits}?text=${encodeURIComponent(
    t(
      lang,
      `Hello Diamond+ Support, I would like to activate my device.\nPlan: ${selectedPlanLabel}${targetMac.trim() ? `\nMAC Address: ${targetMac.trim()}` : ''}${targetKey.trim() ? `\nDevice Key: ${targetKey.trim()}` : ''}`,
      `Bonjour Support Diamond+, je souhaite activer mon appareil.\nFormule : ${selectedPlanLabel}${targetMac.trim() ? `\nAdresse MAC : ${targetMac.trim()}` : ''}${targetKey.trim() ? `\nDevice Key : ${targetKey.trim()}` : ''}`
    )
  )}`;

  const handleResellerMacLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatusMessage(null);
    setTerminalLoading(true);
    try {
      const term = await loginResellerByMacAndKey({
        macAddress: resellerLoginMac,
        deviceKey: resellerLoginKey,
      });
      setActiveTerminal(term);
      setStatusMessage({
        type: 'ok',
        text: t(
          lang,
          `Connected to reseller terminal ${term.displayName} (${term.macAddress} / Key ${term.deviceKey}) · Balance: ${term.credits} credits.`,
          `Connecté au terminal revendeur ${term.displayName} (${term.macAddress} / Clé ${term.deviceKey}) · Solde : ${term.credits} crédits.`
        ),
      });
    } catch (err) {
      setStatusMessage({
        type: 'error',
        text:
          err instanceof Error
            ? err.message
            : t(lang, 'Reseller terminal login error.', 'Erreur de connexion au terminal revendeur.'),
      });
    } finally {
      setTerminalLoading(false);
    }
  };

  const handleResellerMacLogout = () => {
    clearResellerTerminalSession();
    setActiveTerminal(null);
    setStatusMessage({
      type: 'ok',
      text: t(
        lang,
        'Reseller session (MAC + Device Key) disconnected.',
        'Session revendeur (MAC + Device Key) déconnectée.'
      ),
    });
  };

  const handleSellCreditsToReseller = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatusMessage(null);
    if (!activeTerminal) {
      setStatusMessage({
        type: 'error',
        text: t(
          lang,
          'Please log in first with your reseller MAC Address and Device Key.',
          'Connectez-vous d’abord avec votre Adresse MAC et Device Key revendeur.'
        ),
      });
      return;
    }
    const amount = Math.floor(Number(creditsToSell) || 0);
    setSellingCredits(true);
    try {
      const res = await transferCreditsWithResellerTerminal({
        senderTerminal: activeTerminal,
        targetMacAddress: recipientMac,
        targetDeviceKey: recipientKey,
        creditsToSell: amount,
      });
      setActiveTerminal(res.updatedSender);
      setRecipientMac('');
      setRecipientKey('');
      setRecipientName('');
      setTransferNote('');
      setStatusMessage({
        type: 'ok',
        text: t(
          lang,
          `${amount} credit(s) sold to ${res.recipientName} (Recipient balance: ${res.newRecipientBalance} cr. · Your balance: ${res.updatedSender.credits} cr.).`,
          `${amount} crédit(s) vendus à ${res.recipientName} (Nouveau solde bénéficiaire : ${res.newRecipientBalance} cr. · Votre solde : ${res.updatedSender.credits} cr.).`
        ),
      });
    } catch (err) {
      setStatusMessage({
        type: 'error',
        text:
          err instanceof Error
            ? err.message
            : t(lang, 'Credit transfer error.', 'Erreur lors du transfert de crédits.'),
      });
    } finally {
      setSellingCredits(false);
    }
  };

  const handleActivateSubmit = async (
    macToUse: string,
    planToUse: 'active_yearly' | 'active_lifetime',
    noteToUse: string,
    keyToUse?: string
  ) => {
    setStatusMessage(null);
    if (!activeTerminal) {
      setStatusMessage({
        type: 'error',
        text: t(
          lang,
          'Please log in with your Reseller MAC Address and Device Key first.',
          'Veuillez d’abord vous connecter avec votre Adresse MAC et Device Key revendeur.'
        ),
      });
      return;
    }
    if (isBlocked) {
      setStatusMessage({
        type: 'error',
        text: t(
          lang,
          `Your reseller account is blocked${blockedReasonText ? ` (${blockedReasonText})` : ''}. Contact the administrator to unlock your access.`,
          `Votre compte revendeur est bloqué${blockedReasonText ? ` (${blockedReasonText})` : ''}. Contactez l’administrateur pour débloquer votre accès.`
        ),
      });
      return;
    }
    if (!isValidMac(macToUse)) {
      setStatusMessage({
        type: 'error',
        text: t(
          lang,
          'Invalid MAC Address. Expected format: XX:XX:XX:XX:XX:XX',
          'Adresse MAC invalide. Format attendu : XX:XX:XX:XX:XX:XX'
        ),
      });
      return;
    }

    setBusy(true);
    try {
      const effectiveKey = keyToUse ?? (targetKey.trim() || matchedDevice?.deviceKey);
      const res = await activateClientWithResellerTerminal({
        terminal: activeTerminal,
        targetMacAddress: macToUse,
        targetDeviceKey: effectiveKey || '',
        plan: planToUse,
        note: noteToUse,
      });
      setActiveTerminal(res.updatedTerminal);
      setTerminalDevicesVersion((v) => v + 1);
      setTargetMac('');
      setTargetKey('');
      setNote('');
      setStatusMessage({
        type: 'ok',
        text: t(
          lang,
          `Device ${res.activatedDevice.macAddress} activated (${planToUse === 'active_lifetime' ? 'Lifetime License' : '1-Year License'}) · -${res.creditsUsed} credit(s) · Remaining balance: ${res.updatedTerminal.credits} cr.`,
          `Appareil ${res.activatedDevice.macAddress} activé (${planToUse === 'active_lifetime' ? 'Licence À vie' : 'Licence 1 An'}) · -${res.creditsUsed} crédit(s) · Solde restant : ${res.updatedTerminal.credits} cr.`
        ),
      });
    } catch (err) {
      setStatusMessage({
        type: 'error',
        text:
          err instanceof Error
            ? err.message
            : t(lang, 'Activation error.', 'Erreur lors de l’activation.'),
      });
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteRowDevice = async (dev: DiamondDevice) => {
    setBusy(true);
    try {
      await onDeleteDevice(dev);
      setTerminalDevicesVersion((v) => v + 1);
      setStatusMessage({
        type: 'ok',
        text: t(
          lang,
          `Device ${dev.macAddress} deleted successfully.`,
          `Appareil ${dev.macAddress} supprimé avec succès.`
        ),
      });
    } catch (err) {
      setStatusMessage({
        type: 'error',
        text:
          err instanceof Error
            ? err.message
            : t(lang, 'Error deleting device.', 'Erreur lors de la suppression de l’appareil.'),
      });
    } finally {
      setBusy(false);
    }
  };

  const handleExportResellerClientsExcel = () => {
    setStatusMessage(null);
    if (visibleDevices.length === 0) {
      setStatusMessage({
        type: 'error',
        text: t(
          lang,
          'No activated client devices to export yet.',
          'Aucun client activé à exporter pour le moment.'
        ),
      });
      return;
    }
    const count = exportCustomersToExcel(visibleDevices, 'diamondplus-reseller-clients');
    setStatusMessage({
      type: 'ok',
      text: t(
        lang,
        `Exported ${count} activated client(s) (MAC Address + Device Key) to Excel (.xlsx).`,
        `${count} client(s) activé(s) (Adresse MAC + Device Key) exporté(s) en Excel (.xlsx).`
      ),
    });
  };

  const handleImportResellerClientsFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    setStatusMessage(null);
    if (!activeTerminal) {
      setStatusMessage({
        type: 'error',
        text: t(
          lang,
          'Please log in with your Reseller MAC Address and Device Key first.',
          'Veuillez d’abord vous connecter avec votre Adresse MAC et Device Key revendeur.'
        ),
      });
      return;
    }
    if (isBlocked) {
      setStatusMessage({
        type: 'error',
        text: t(
          lang,
          `Your reseller account is blocked${blockedReasonText ? ` (${blockedReasonText})` : ''}.`,
          `Votre compte revendeur est bloqué${blockedReasonText ? ` (${blockedReasonText})` : ''}.`
        ),
      });
      return;
    }

    setImportingClients(true);
    try {
      const parsed = await parseCustomersFromExcelFile(file, bulkFallbackPlan);
      if (parsed.rows.length === 0) {
        setStatusMessage({
          type: 'error',
          text:
            parsed.skipped[0]?.reason ||
            t(
              lang,
              'No valid MAC Address rows found in this Excel file.',
              'Aucune ligne valide avec Adresse MAC trouvée dans ce fichier Excel.'
            ),
        });
        return;
      }

      let latestTerminal = activeTerminal;
      let activatedCount = 0;
      const skippedReasons: string[] = parsed.skipped.map(
        (s) => `${t(lang, 'Row', 'Ligne')} ${s.rowNumber}: ${s.reason}`
      );

      for (const row of parsed.rows) {
        const planForRow: 'active_yearly' | 'active_lifetime' =
          row.licenseType === 'active_lifetime' ? 'active_lifetime' : 'active_yearly';
        const cost = planForRow === 'active_lifetime' ? 2 : 1;

        if (latestTerminal.credits < cost) {
          skippedReasons.push(
            t(
              lang,
              `Row ${row.rowNumber} (${row.macAddress}): insufficient credits (${latestTerminal.credits} available, ${cost} required).`,
              `Ligne ${row.rowNumber} (${row.macAddress}) : crédits insuffisants (${latestTerminal.credits} dispo, ${cost} requis).`
            )
          );
          if (latestTerminal.credits < 1) {
            break;
          }
          continue;
        }

        const matched = visibleDevices.find(
          (d) => d.macAddress.toUpperCase() === row.macAddress.toUpperCase()
        );
        const effectiveKey = row.deviceKey || matched?.deviceKey || '';
        if (!effectiveKey || !/^[0-9]{6}$/.test(effectiveKey)) {
          skippedReasons.push(
            t(
              lang,
              `Row ${row.rowNumber} (${row.macAddress}): 6-digit Device Key is required.`,
              `Ligne ${row.rowNumber} (${row.macAddress}) : la Device Key (6 chiffres) est requise.`
            )
          );
          continue;
        }

        try {
          const res = await activateClientWithResellerTerminal({
            terminal: latestTerminal,
            targetMacAddress: row.macAddress,
            targetDeviceKey: effectiveKey,
            plan: planForRow,
            note: row.note || t(lang, 'Reseller Excel import', 'Import Excel revendeur'),
            platform: row.platform,
          });
          latestTerminal = res.updatedTerminal;
          activatedCount += 1;
        } catch (rowErr) {
          skippedReasons.push(
            `Row ${row.rowNumber} (${row.macAddress}): ${
              rowErr instanceof Error ? rowErr.message : 'Activation error'
            }`
          );
        }
      }

      setActiveTerminal(latestTerminal);
      setTerminalDevicesVersion((v) => v + 1);

      setStatusMessage({
        type: activatedCount > 0 ? 'ok' : 'error',
        text: t(
          lang,
          `Excel import complete: ${activatedCount} client(s) activated · Remaining balance: ${latestTerminal.credits} cr.${
            skippedReasons.length > 0
              ? ` · ${skippedReasons.length} skipped (${skippedReasons[0]})`
              : ''
          }`,
          `Import Excel terminé : ${activatedCount} client(s) activé(s) · Solde restant : ${latestTerminal.credits} cr.${
            skippedReasons.length > 0
              ? ` · ${skippedReasons.length} ignoré(s) (${skippedReasons[0]})`
              : ''
          }`
        ),
      });
    } catch (err) {
      setStatusMessage({
        type: 'error',
        text:
          err instanceof Error
            ? err.message
            : t(lang, 'Excel import failed.', 'Échec de l’import Excel.'),
      });
    } finally {
      setImportingClients(false);
    }
  };

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-8 sm:py-10 space-y-8 animate-fade-up">
      {/* Header & Mode Switcher */}
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
            {t(
              lang,
              'Device Licenses · Reseller Workspace (MAC + Device Key Login)',
              'Licences Appareils · Espace Revendeurs (Login MAC + Device Key)'
            )}
          </div>
          <h1 className="text-2xl sm:text-4xl font-extrabold text-white tracking-tight font-['Outfit']">
            {t(lang, 'MAC Activation & Reseller Panel', 'Activation MAC & Panel Revendeur')}
          </h1>
          <p className="text-sm sm:text-base text-[#94A3B8] max-w-2xl leading-relaxed">
            {t(
              lang,
              'Choose your 1-Year or Lifetime license and contact Support via WhatsApp to activate your device, or log in to your Reseller portal with your MAC Address and Device Key.',
              'Choisissez votre licence 1 An ou À vie (Lifetime) et contactez le support par WhatsApp pour activer votre appareil, ou connectez-vous à votre interface Revendeur avec votre Adresse MAC et Device Key.'
            )}
          </p>
        </div>

        {/* Functional Segmented Control */}
        <div className="inline-flex items-center p-1.5 diamond-glass rounded-xl shrink-0 w-full sm:w-auto">
          <button
            type="button"
            onClick={() => setViewMode('activate')}
            className={`flex-1 sm:flex-initial px-4 py-2.5 text-xs sm:text-sm font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer ${
              viewMode === 'activate'
                ? 'bg-[#00E5FF] text-[#070B14] diamond-neon-glow'
                : 'text-[#94A3B8] hover:text-white'
            }`}
          >
            {t(lang, 'Activate Client MAC', 'Activer ma MAC Client')}
          </button>
          <button
            type="button"
            onClick={() => setViewMode('reseller')}
            className={`flex-1 sm:flex-initial px-4 py-2.5 text-xs sm:text-sm font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer ${
              viewMode === 'reseller'
                ? 'bg-[#00E5FF] text-[#070B14] diamond-neon-glow'
                : 'text-[#94A3B8] hover:text-white'
            }`}
          >
            {t(lang, 'Reseller Login (MAC + Key)', 'Login Revendeur (MAC + Key)')}
          </button>
        </div>
      </div>

      {statusMessage && (
        <div
          className={`rounded-xl px-5 py-4 text-sm font-medium border flex items-center gap-2.5 ${
            statusMessage.type === 'ok'
              ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-200'
              : 'bg-pink-500/15 border-pink-500/40 text-pink-200'
          }`}
        >
          <Check className="w-4 h-4 shrink-0" />
          <span>{statusMessage.text}</span>
        </div>
      )}

      {viewMode === 'activate' ? (
        /* ================================================================= */
        /* END-USER CLIENT ACTIVATION VIEW (PLANS + CONTACT SUPPORT WHATSAPP)*/
        /* ================================================================= */
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
          <div className="lg:col-span-7 space-y-6">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-6">
              <button
                type="button"
                onClick={() => setSelectedPlan('active_yearly')}
                className={`text-left rounded-2xl p-6 sm:p-7 border transition-all space-y-4 cursor-pointer bg-transparent ${
                  selectedPlan === 'active_yearly'
                    ? 'border-[#00E5FF]'
                    : 'border-[#1E293B] hover:border-[#00E5FF]/50'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
                    {t(lang, 'Standard 1-Year License', 'Licence Standard 1 An')}
                  </span>
                  <Zap className="w-5 h-5 text-[#00E5FF]" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-extrabold text-white font-mono tabular-nums">
                      {portalSettings.priceYearlyMad}
                    </span>
                    {portalSettings.priceYearlyEur &&
                      portalSettings.priceYearlyEur !== portalSettings.priceYearlyMad && (
                        <span className="text-sm font-mono font-bold text-[#00E5FF] tabular-nums">
                          ({portalSettings.priceYearlyEur})
                        </span>
                      )}
                  </div>
                  <div className="text-xs font-medium text-[#94A3B8] mt-1">
                    {t(lang, 'Valid for 365 days', 'Validité 365 jours')}
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-slate-200 pt-3 border-t border-[#1E293B]">
                  <li>
                    ·{' '}
                    {t(
                      lang,
                      `Immediate unlock after the ${portalSettings.trialDays}-day free trial`,
                      `Déblocage immédiat après l’essai gratuit de ${portalSettings.trialDays} jours`
                    )}
                  </li>
                  <li>
                    ·{' '}
                    {t(
                      lang,
                      'Synced M3U & Xtream Codes playlists',
                      'Playlists M3U & Xtream Codes synchronisées'
                    )}
                  </li>
                  <li>
                    ·{' '}
                    {t(
                      lang,
                      'Permanent Wi-Fi MAC Address & Device Key',
                      'Adresse MAC Wi-Fi & Device Key conservées à vie'
                    )}
                  </li>
                </ul>
              </button>

              <button
                type="button"
                onClick={() => setSelectedPlan('active_lifetime')}
                className={`text-left rounded-2xl p-6 sm:p-7 border transition-all space-y-4 cursor-pointer bg-transparent ${
                  selectedPlan === 'active_lifetime'
                    ? 'border-[#00E5FF]'
                    : 'border-[#1E293B] hover:border-[#00E5FF]/50'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
                    {t(lang, 'Lifetime License', 'Licence À vie (Lifetime)')}
                  </span>
                  <Crown className="w-5 h-5 text-[#00E5FF]" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-extrabold text-white font-mono tabular-nums">
                      {portalSettings.priceLifetimeMad}
                    </span>
                    {portalSettings.priceLifetimeEur &&
                      portalSettings.priceLifetimeEur !== portalSettings.priceLifetimeMad && (
                        <span className="text-sm font-mono font-bold text-[#00E5FF] tabular-nums">
                          ({portalSettings.priceLifetimeEur})
                        </span>
                      )}
                  </div>
                  <div className="text-xs font-medium text-[#94A3B8] mt-1">
                    {t(lang, 'One-time payment · Permanent access', 'Paiement unique · Accès permanent')}
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-slate-200 pt-3 border-t border-[#1E293B]">
                  <li>
                    ·{' '}
                    {t(
                      lang,
                      'Permanent activation with no renewal',
                      'Activation permanente sans aucun renouvellement'
                    )}
                  </li>
                  <li>
                    ·{' '}
                    {t(
                      lang,
                      'MAC, Key & Playlists kept after reinstall',
                      'Conservation MAC, Clé & Playlists après réinstallation'
                    )}
                  </li>
                  <li>
                    ·{' '}
                    {t(
                      lang,
                      `Priority updates (v${portalSettings.appVersion})`,
                      `Priorité sur les nouvelles versions (v${portalSettings.appVersion})`
                    )}
                  </li>
                </ul>
              </button>
            </div>
          </div>

          {/* Right Panel: Contact Support via WhatsApp to Activate */}
          <div className="lg:col-span-5 rounded-2xl diamond-glass p-6 sm:p-7 space-y-5">
            <div className="space-y-1.5">
              <div className="inline-flex items-center gap-1.5 text-xs font-mono font-bold uppercase tracking-wider text-emerald-400">
                <MessageCircle className="w-4 h-4" />
                {t(lang, 'Official Activation Support', 'Support d’Activation Officiel')}
              </div>
              <h2 className="text-xl font-extrabold text-white font-['Outfit']">
                {t(
                  lang,
                  'Contact Support via WhatsApp to Activate Your Device',
                  'Contacter le support par WhatsApp pour activer votre appareil'
                )}
              </h2>
              <p className="text-sm text-[#94A3B8] leading-relaxed">
                {t(
                  lang,
                  'Enter your MAC Address and 6-digit Device Key displayed on your TV screen, then click below to contact our support team on WhatsApp for instant activation.',
                  'Saisissez votre Adresse MAC et votre Device Key à 6 chiffres affichées sur l’écran de votre TV, puis cliquez ci-dessous pour contacter notre support sur WhatsApp pour une activation immédiate.'
                )}
              </p>
            </div>

            <div className="space-y-3">
              <div className="space-y-1.5">
                <label className="text-sm font-bold text-white">
                  {t(lang, 'Your Device MAC Address (optional)', 'Votre Adresse MAC (optionnelle)')}
                </label>
                <input
                  type="text"
                  value={targetMac}
                  onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  maxLength={17}
                  className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-white placeholder:text-slate-500 font-mono font-bold tabular-nums"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-sm font-bold text-white">
                  {t(lang, 'Device Key (6 digits, optional)', 'Device Key (6 chiffres, optionnelle)')}
                </label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  placeholder="123456"
                  value={targetKey}
                  onChange={(e) => setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base font-mono font-bold tracking-widest text-white placeholder:text-slate-500 tabular-nums"
                />
              </div>
            </div>

            <div className="rounded-xl bg-[#070B14] border border-[#1E293B] p-4 flex items-center justify-between text-sm">
              <span className="font-semibold text-[#94A3B8]">
                {t(lang, 'Selected formula:', 'Formule sélectionnée :')}
              </span>
              <span className="font-extrabold text-[#00E5FF] font-mono">
                {selectedPlanLabel}
              </span>
            </div>

            <a
              href={whatsappActivationUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="w-full py-4 px-5 bg-[#16A34A] hover:bg-[#15803D] text-white text-sm sm:text-base font-bold rounded-xl transition-colors inline-flex items-center justify-center gap-2.5"
            >
              <MessageCircle className="w-5 h-5" />
              <span>
                {t(
                  lang,
                  'Contact Support via WhatsApp',
                  'Contacter le support par WhatsApp'
                )}
              </span>
              <ExternalLink className="w-4 h-4 opacity-85" />
            </a>

            <div className="pt-2 border-t border-[#1E293B] flex items-center justify-between text-xs text-[#94A3B8]">
              <span>WhatsApp : {portalSettings.supportWhatsapp}</span>
              <button
                type="button"
                onClick={() => onNavigate('contact')}
                className="font-bold text-[#00E5FF] hover:underline cursor-pointer"
              >
                {t(lang, 'More contact options', 'Autres options de contact')}
              </button>
            </div>
          </div>
        </div>
      ) : !activeTerminal ? (
        /* ================================================================= */
        /* RESELLER LOGIN (MAC + DEVICE KEY) — UNAUTHENTICATED VIEW          */
        /* Shows ONLY the clean MAC Address + Device Key login interface.    */
        /* ================================================================= */
        <div className="max-w-xl mx-auto">
          <div className="rounded-2xl diamond-glass border-2 border-[#00E5FF]/40 p-6 sm:p-8 space-y-6 glow-card">
            <div className="space-y-2">
              <div className="inline-flex items-center gap-2 text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
                <KeyRound className="w-4 h-4" />
                {t(
                  lang,
                  'Reseller Authentication (MAC + Device Key)',
                  'Authentification Revendeur (MAC + Device Key)'
                )}
              </div>
              <h2 className="text-xl sm:text-2xl font-extrabold text-white font-['Outfit']">
                {t(
                  lang,
                  'Reseller Login (MAC Address + Device Key)',
                  'Connexion Revendeur (Adresse MAC + Device Key)'
                )}
              </h2>
              <p className="text-sm text-[#94A3B8] leading-relaxed">
                {t(
                  lang,
                  'Log in with your reseller MAC Address and 6-digit Device Key to view your reseller information, your credit balance, and the clients you have already activated.',
                  'Connectez-vous avec votre Adresse MAC revendeur et votre Device Key à 6 chiffres pour accéder à vos informations revendeur, votre solde de crédits et les clients que vous avez déjà activés.'
                )}
              </p>
            </div>

            <form onSubmit={handleResellerMacLogin} className="space-y-4">
              <div className="space-y-1.5">
                <label className="block text-sm font-bold text-white">
                  {t(lang, 'Reseller MAC Address', 'Adresse MAC Revendeur')}
                </label>
                <input
                  type="text"
                  required
                  maxLength={17}
                  value={resellerLoginMac}
                  onChange={(e) => setResellerLoginMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-4 py-3.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base font-mono font-bold text-white placeholder:text-slate-500 tabular-nums"
                />
              </div>

              <div className="space-y-1.5">
                <label className="block text-sm font-bold text-white">
                  {t(lang, 'Reseller Device Key (6 digits)', 'Device Key Revendeur (6 chiffres)')}
                </label>
                <input
                  type="text"
                  required
                  inputMode="numeric"
                  maxLength={6}
                  value={resellerLoginKey}
                  onChange={(e) =>
                    setResellerLoginKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))
                  }
                  placeholder="123456"
                  className="w-full px-4 py-3.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base font-mono font-bold tracking-widest text-white placeholder:text-slate-500 tabular-nums"
                />
              </div>

              <button
                type="submit"
                disabled={terminalLoading}
                className="w-full py-3.5 px-5 diamond-gradient-cta disabled:opacity-50 text-white text-sm sm:text-base font-bold rounded-xl transition-all inline-flex items-center justify-center gap-2 cursor-pointer"
              >
                <LogIn className="w-4 h-4" />
                {terminalLoading
                  ? t(lang, 'Connecting...', 'Connexion...')
                  : t(lang, 'Reseller Login', 'Connexion Revendeur')}
              </button>
            </form>
          </div>
        </div>
      ) : (
        /* ================================================================= */
        /* AUTHENTICATED RESELLER DASHBOARD (ONLY OWN INFO & OWN CLIENTS)    */
        /* ================================================================= */
        <div className="space-y-8">
          {/* Connected Reseller Header & Credit Transfer Box */}
          <div className="rounded-2xl diamond-glass border-2 border-[#00E5FF]/35 p-5 sm:p-8 space-y-6 glow-card">
            <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 border-b border-[#1E293B] pb-5">
              <div className="space-y-1">
                <div className="inline-flex items-center gap-2 text-xs font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
                  <KeyRound className="w-4 h-4" />
                  {t(lang, 'Connected Reseller Account', 'Compte Revendeur Connecté')}
                </div>
                <h2 className="text-lg sm:text-2xl font-extrabold text-white font-['Outfit']">
                  {activeTerminal.displayName}
                </h2>
                <p className="text-sm text-[#94A3B8]">
                  {t(
                    lang,
                    'Showing only your reseller account information and the client MAC addresses you have activated.',
                    'Affichage exclusif de vos informations revendeur et des adresses MAC clients que vous avez activées.'
                  )}
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-3 shrink-0">
                <div className="px-4 py-2.5 rounded-xl bg-[#00E5FF]/10 border border-[#00E5FF]/40 text-right">
                  <div className="text-xs font-semibold text-[#94A3B8]">
                    {t(lang, 'Your Credit Balance', 'Votre Solde de Crédits')}
                  </div>
                  <div className="text-xl font-extrabold font-mono text-[#00E5FF] tabular-nums">
                    {activeTerminal.credits} {t(lang, 'credits', 'crédits')}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={handleResellerMacLogout}
                  className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] text-white text-sm font-bold rounded-xl transition-colors cursor-pointer"
                >
                  <LogOut className="w-4 h-4" />
                  {t(lang, 'Logout', 'Déconnexion')}
                </button>
              </div>
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
              {/* Connected Reseller Identity Card */}
              <div className="lg:col-span-4 rounded-xl bg-[#070B14] border border-[#1E293B] p-5 space-y-3">
                <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#94A3B8]">
                  {t(lang, 'Your Reseller Information', 'Vos Informations Revendeur')}
                </div>
                <div className="space-y-2 text-sm">
                  <div className="flex items-center justify-between">
                    <span className="text-[#94A3B8]">{t(lang, 'Store:', 'Boutique :')}</span>
                    <span className="font-bold text-white">{activeTerminal.displayName}</span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-[#94A3B8]">{t(lang, 'MAC Address:', 'Adresse MAC :')}</span>
                    <span className="font-mono font-bold text-white tabular-nums">
                      {activeTerminal.macAddress}
                    </span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-[#94A3B8]">Device Key :</span>
                    <span className="font-mono font-bold text-[#00E5FF] tabular-nums">
                      {activeTerminal.deviceKey}
                    </span>
                  </div>
                  <div className="flex items-center justify-between pt-2 border-t border-[#1E293B]">
                    <span className="text-[#94A3B8]">{t(lang, 'Status:', 'Statut :')}</span>
                    <span
                      className={`font-bold ${
                        activeTerminal.isBlocked ? 'text-[#EC4899]' : 'text-emerald-400'
                      }`}
                    >
                      {activeTerminal.isBlocked
                        ? t(lang, 'Blocked', 'Bloqué')
                        : t(lang, 'Active & Authorized', 'Actif & Autorisé')}
                    </span>
                  </div>
                </div>
              </div>

              {/* Reseller Credit Selling / Transfer Box */}
              <form
                onSubmit={handleSellCreditsToReseller}
                className="lg:col-span-8 rounded-xl bg-[#070B14] border border-[#1E293B] p-5 space-y-4"
              >
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <ArrowRightLeft className="w-4 h-4 text-[#00E5FF]" />
                    <h3 className="text-base font-extrabold text-white font-['Outfit']">
                      {t(
                        lang,
                        'Sell / Transfer Credits to a Sub-Reseller (by MAC + Device Key)',
                        'Vendre / Transférer des Crédits à un Sous-Revendeur (par MAC + Device Key)'
                      )}
                    </h3>
                  </div>
                  <span className="text-xs font-semibold text-[#94A3B8]">
                    {t(
                      lang,
                      `Deducted immediately from your ${activeTerminal.credits} credits`,
                      `Débité instantanément de vos ${activeTerminal.credits} crédits`
                    )}
                  </span>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-12 gap-3 items-end">
                  <div className="sm:col-span-4 space-y-1">
                    <label className="text-xs font-bold text-[#94A3B8]">
                      {t(lang, 'Recipient Reseller MAC', 'MAC du Revendeur Bénéficiaire')}
                    </label>
                    <input
                      type="text"
                      required
                      maxLength={17}
                      value={recipientMac}
                      onChange={(e) => setRecipientMac(formatMacInput(e.target.value))}
                      placeholder="00:1A:79:XX:XX:XX"
                      className="w-full px-3.5 py-2.5 rounded-xl bg-[#0F172A] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-slate-500 tabular-nums"
                    />
                  </div>

                  <div className="sm:col-span-3 space-y-1">
                    <label className="text-xs font-bold text-[#94A3B8]">
                      {t(lang, 'Device Key (6 digits)', 'Device Key (6 chiffres)')}
                    </label>
                    <input
                      type="text"
                      required
                      inputMode="numeric"
                      maxLength={6}
                      value={recipientKey}
                      onChange={(e) =>
                        setRecipientKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))
                      }
                      placeholder="123456"
                      className="w-full px-3.5 py-2.5 rounded-xl bg-[#0F172A] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-slate-500 tabular-nums"
                    />
                  </div>

                  <div className="sm:col-span-2 space-y-1">
                    <label className="text-xs font-bold text-[#94A3B8]">
                      {t(lang, 'Credits', 'Crédits')}
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={Math.max(1, activeTerminal.credits)}
                      required
                      value={creditsToSell}
                      onChange={(e) => setCreditsToSell(e.target.value)}
                      className="w-full px-3 py-2.5 rounded-xl bg-[#0F172A] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono font-bold text-white tabular-nums"
                    />
                  </div>

                  <div className="sm:col-span-3">
                    <button
                      type="submit"
                      disabled={sellingCredits || activeTerminal.isBlocked || activeTerminal.credits < 1}
                      className="w-full py-2.5 px-4 diamond-gradient-cta disabled:opacity-50 text-white text-xs font-bold rounded-xl transition-all inline-flex items-center justify-center gap-1.5 cursor-pointer"
                    >
                      <Send className="w-3.5 h-3.5" />
                      {sellingCredits
                        ? t(lang, 'Sending...', 'Envoi...')
                        : t(lang, 'Sell Credits', 'Vendre les crédits')}
                    </button>
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <input
                    type="text"
                    maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                    value={recipientName}
                    onChange={(e) => setRecipientName(e.target.value)}
                    placeholder={t(
                      lang,
                      'Recipient store name (optional)',
                      'Nom de la boutique bénéficiaire (optionnel)'
                    )}
                    className="w-full px-3.5 py-2 rounded-xl bg-[#0F172A] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-xs text-white placeholder:text-slate-500"
                  />
                  <input
                    type="text"
                    maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                    value={transferNote}
                    onChange={(e) => setTransferNote(e.target.value)}
                    placeholder={t(
                      lang,
                      'Sale note (e.g. 10-credit pack paid cash)',
                      'Note de vente (ex: Pack 10 crédits payé Cash)'
                    )}
                    className="w-full px-3.5 py-2 rounded-xl bg-[#0F172A] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-xs text-white placeholder:text-slate-500"
                  />
                </div>
              </form>
            </div>
          </div>

          {/* Blocked Reseller Lockout Banner */}
          {isBlocked && (
            <div
              role="alert"
              className="rounded-2xl bg-pink-500/15 border-2 border-pink-500/45 p-6 flex flex-col md:flex-row md:items-center justify-between gap-4"
            >
              <div className="flex items-start gap-3.5">
                <Ban className="w-6 h-6 text-[#EC4899] shrink-0 mt-0.5" />
                <div className="space-y-1">
                  <h2 className="text-base font-extrabold text-white">
                    {t(
                      lang,
                      'Reseller account temporarily blocked',
                      'Compte revendeur temporairement bloqué'
                    )}
                  </h2>
                  <p className="text-sm text-pink-200 leading-relaxed max-w-2xl">
                    {t(
                      lang,
                      'New MAC activations and credit sales are suspended for this account.',
                      'Les nouvelles activations MAC et ventes de crédits sont suspendues pour ce compte.'
                    )}
                    {blockedReasonText ? ` (${blockedReasonText})` : ''}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => onNavigate('contact')}
                className="px-4 py-2.5 bg-pink-600 hover:bg-pink-700 text-white text-xs font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                {t(lang, 'Contact Administrator', 'Contacter l’Administrateur')}
              </button>
            </div>
          )}

          {/* Reseller KPI Strip (Only this reseller's metrics) */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-[#94A3B8]">
                <span>{t(lang, 'Credit Balance', 'Solde de crédits')}</span>
                <Coins className="w-4 h-4 text-[#00E5FF]" />
              </div>
              <div className="flex items-end justify-between gap-2">
                <div className="text-3xl font-extrabold text-white font-mono tabular-nums">
                  {activeTerminal.credits}
                </div>
                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="inline-flex items-center gap-1 text-xs font-bold text-[#00E5FF] hover:text-white cursor-pointer"
                >
                  <MessageCircle className="w-3.5 h-3.5" />
                  {t(lang, 'Buy credits', 'Acheter crédits')}
                </button>
              </div>
            </div>

            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-[#94A3B8]">
                <span>{t(lang, 'Clients Activated by You', 'Clients activés par vous')}</span>
                <ShieldCheck className="w-4 h-4 text-[#00E5FF]" />
              </div>
              <div className="text-3xl font-extrabold text-white font-mono tabular-nums">
                {visibleDevices.length}
              </div>
            </div>

            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-[#94A3B8]">
                <span>{t(lang, 'Active Client Licenses', 'Licences clients actives')}</span>
                <Crown className="w-4 h-4 text-emerald-400" />
              </div>
              <div className="text-3xl font-extrabold text-emerald-400 font-mono tabular-nums">
                {activeCount}
              </div>
            </div>

            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-[#94A3B8]">
                <span>{t(lang, 'Your Total Activations', 'Vos activations totales')}</span>
                <History className="w-4 h-4 text-[#A855F7]" />
              </div>
              <div className="text-3xl font-extrabold text-white font-mono tabular-nums">
                {visibleActivations.length}
              </div>
            </div>
          </div>

          {/* 1-Click Quick Activation Console for Logged-in Reseller */}
          <div className="rounded-2xl diamond-glass p-5 sm:p-7 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-xl font-extrabold text-white font-['Outfit']">
                {t(
                  lang,
                  'Activate a Client MAC Address',
                  'Activer une Adresse MAC Client'
                )}
              </h2>
              <span className="text-xs font-mono font-bold text-[#00E5FF]">
                {t(
                  lang,
                  `1 Year = 1 credit (${portalSettings.priceYearlyMad}) · Lifetime = 2 credits (${portalSettings.priceLifetimeMad})`,
                  `1 An = 1 crédit (${portalSettings.priceYearlyMad}) · À vie = 2 crédits (${portalSettings.priceLifetimeMad})`
                )}
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#94A3B8]">
                  {t(lang, 'Client MAC Address', 'Adresse MAC Client')}
                </label>
                <input
                  type="text"
                  value={targetMac}
                  onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  maxLength={17}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-slate-500 tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-[#94A3B8]">
                  {t(lang, 'Device Key (6 digits)', 'Device Key (6 chiffres)')}
                </label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={targetKey}
                  onChange={(e) => setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder={matchedDevice?.deviceKey || '123456'}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-slate-500 tabular-nums"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#94A3B8]">
                  {t(lang, 'Client Note (optional)', 'Note client (optionnelle)')}
                </label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder={t(lang, 'Ex: Client Salon TV', 'Ex: Client Salon TV')}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-sm text-white placeholder:text-slate-500"
                />
              </div>

              <div className="md:col-span-4 flex items-center gap-2.5">
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_yearly', note)}
                  className="flex-1 py-2.5 px-3 bg-[#00E5FF] hover:bg-[#38EDFF] disabled:opacity-50 text-[#070B14] text-xs font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer diamond-neon-glow"
                >
                  {t(lang, 'Activate 1 Year (1 cr.)', 'Activer 1 An (1 cr.)')}
                </button>
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_lifetime', note)}
                  className="flex-1 py-2.5 px-3 diamond-gradient-cta disabled:opacity-50 text-white text-xs font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer"
                >
                  {t(lang, 'Lifetime (2 cr.)', 'À vie (2 cr.)')}
                </button>
              </div>
            </div>
          </div>

          {/* Clients Activated by This Reseller */}
          <div className="rounded-2xl diamond-glass overflow-hidden">
            <div className="p-5 sm:p-6 border-b border-[#1E293B] flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div>
                <h2 className="text-lg font-extrabold text-white font-['Outfit']">
                  {t(
                    lang,
                    'Your Activated Clients',
                    'Vos Clients Activés'
                  )}{' '}
                  ({filteredDevices.length})
                </h2>
                <p className="text-xs text-[#94A3B8] mt-0.5">
                  {t(
                    lang,
                    'Showing only the client MAC addresses that you have activated from your reseller account.',
                    'Affiche uniquement les adresses MAC clients que vous avez activées depuis votre compte revendeur.'
                  )}
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative w-full sm:w-56">
                  <Search className="w-4 h-4 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder={t(lang, 'Search MAC, key...', 'Rechercher MAC, clé...')}
                    className="w-full pl-9 pr-3.5 py-2 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-xs text-white placeholder:text-slate-500"
                  />
                </div>
                <div className="inline-flex flex-wrap items-center p-1 bg-[#070B14] border border-[#1E293B] rounded-xl">
                  {(
                    [
                      ['all', t(lang, 'All', 'Tous')],
                      ['active_yearly', t(lang, '1 Year', '1 An')],
                      ['active_lifetime', t(lang, 'Lifetime', 'À vie')],
                    ] as const
                  ).map(([val, label]) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => setLicenseFilter(val)}
                      className={`px-2.5 py-1.5 text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
                        licenseFilter === val
                          ? 'bg-[#00E5FF] text-[#070B14]'
                          : 'text-[#94A3B8] hover:text-white'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            {/* Reseller Excel Import / Export Backup Toolbar */}
            <div className="px-5 sm:px-6 py-3.5 border-b border-[#1E293B] bg-[#070B14]/40 flex flex-col lg:flex-row lg:items-center justify-between gap-3">
              <div className="flex items-center gap-2 text-xs text-[#94A3B8]">
                <FileSpreadsheet className="w-4 h-4 text-[#00E5FF] shrink-0" />
                <span>
                  {t(
                    lang,
                    'Excel Backup & Bulk Reactivation (.xlsx): export your client MAC + Device Key list or import an Excel sheet to reactivate clients.',
                    'Sauvegarde Excel & Réactivation en masse (.xlsx) : exportez vos clients MAC + Device Key ou importez un fichier Excel.'
                  )}
                </span>
              </div>
              <div className="flex flex-wrap items-center gap-2.5">
                <select
                  value={bulkFallbackPlan}
                  onChange={(e) =>
                    setBulkFallbackPlan(e.target.value as 'active_yearly' | 'active_lifetime')
                  }
                  className="px-3 py-2 rounded-xl bg-[#070B14] border border-[#1E293B] text-xs font-bold text-white focus:border-[#00E5FF] focus:outline-none"
                >
                  <option value="active_yearly">
                    {t(lang, 'Default: 1 Year (1 cr.)', 'Défaut : 1 An (1 cr.)')}
                  </option>
                  <option value="active_lifetime">
                    {t(lang, 'Default: Lifetime (2 cr.)', 'Défaut : À vie (2 cr.)')}
                  </option>
                </select>

                <button
                  type="button"
                  onClick={() => downloadCustomersExcelTemplate()}
                  className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] text-xs font-bold text-[#94A3B8] hover:text-white rounded-xl transition-colors cursor-pointer"
                >
                  <FileSpreadsheet className="w-3.5 h-3.5 text-[#00E5FF]" />
                  {t(lang, 'Template (.xlsx)', 'Modèle (.xlsx)')}
                </button>

                <button
                  type="button"
                  onClick={handleExportResellerClientsExcel}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#00E5FF]/10 hover:bg-[#00E5FF]/20 border border-[#00E5FF]/40 text-xs font-bold text-[#00E5FF] rounded-xl transition-colors cursor-pointer"
                >
                  <Download className="w-3.5 h-3.5" />
                  {t(lang, 'Export Excel (.xlsx)', 'Exporter Excel (.xlsx)')}
                </button>

                <input
                  ref={resellerFileInputRef}
                  type="file"
                  accept=".xlsx,.xls,.csv"
                  onChange={(e) => void handleImportResellerClientsFile(e)}
                  className="hidden"
                />
                <button
                  type="button"
                  disabled={importingClients || busy || isBlocked}
                  onClick={() => resellerFileInputRef.current?.click()}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 diamond-gradient-cta disabled:opacity-50 text-xs font-bold text-white rounded-xl transition-all cursor-pointer"
                >
                  <Upload className="w-3.5 h-3.5" />
                  {importingClients
                    ? t(lang, 'Importing...', 'Importation...')
                    : t(lang, 'Import Excel (.xlsx)', 'Importer Excel (.xlsx)')}
                </button>
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#1E293B] bg-[#070B14]/60 text-xs font-bold text-[#94A3B8]">
                    <th className="py-3.5 px-6">{t(lang, 'MAC Address', 'Adresse MAC')}</th>
                    <th className="py-3.5 px-4">Device Key</th>
                    <th className="py-3.5 px-4">{t(lang, 'Platform', 'Plateforme')}</th>
                    <th className="py-3.5 px-4">{t(lang, 'License', 'Licence')}</th>
                    <th className="py-3.5 px-4">{t(lang, 'Expiration', 'Expiration')}</th>
                    <th className="py-3.5 px-6 text-right">
                      {t(lang, 'Quick Actions', 'Actions rapides')}
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#1E293B] text-sm">
                  {filteredDevices.length === 0 ? (
                    <tr>
                      <td
                        colSpan={6}
                        className="py-8 px-6 text-center text-sm text-[#94A3B8]"
                      >
                        {t(
                          lang,
                          'You have not activated any client MAC addresses yet. Use the form above to activate a client MAC.',
                          'Vous n’avez encore activé aucune adresse MAC client. Utilisez le formulaire ci-dessus pour activer un client.'
                        )}
                      </td>
                    </tr>
                  ) : (
                    filteredDevices.map((dev) => (
                      <tr key={dev.id} className="hover:bg-[#162036]/60 transition-colors">
                        <td className="py-3.5 px-6 font-mono text-white font-bold tabular-nums">
                          {dev.macAddress}
                        </td>
                        <td className="py-3.5 px-4 font-mono font-semibold text-[#00E5FF] tabular-nums">
                          {dev.deviceKey}
                        </td>
                        <td className="py-3.5 px-4 text-xs font-medium text-[#94A3B8]">
                          {getPlatformLabel(dev.platform)}
                        </td>
                        <td className="py-3.5 px-4 text-xs font-bold">
                          <span className="text-emerald-400">
                            {getLicenseLabel(dev.licenseType)}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 text-xs font-mono text-[#94A3B8] tabular-nums">
                          {dev.expiresAt === 'LIFETIME'
                            ? t(lang, 'Unlimited', 'Illimitée')
                            : new Date(dev.expiresAt).toLocaleDateString(
                                lang === 'en' ? 'en-US' : 'fr-FR'
                              )}
                        </td>
                        <td className="py-3.5 px-6 text-right">
                          <div className="inline-flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() =>
                                void onOpenDevicePlaylists(dev.macAddress, dev.deviceKey)
                              }
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-[#070B14] hover:bg-[#162036] border border-[#1E293B] text-white text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                            >
                              <ListVideo className="w-3.5 h-3.5 text-[#00E5FF]" />
                              Playlists
                            </button>
                            {dev.licenseType === 'active_lifetime' ? (
                              <span className="text-xs font-bold text-emerald-400 px-1.5">
                                {t(lang, 'Lifetime', 'À vie')}
                              </span>
                            ) : (
                              <>
                                <button
                                  type="button"
                                  disabled={busy || isBlocked}
                                  onClick={() =>
                                    handleActivateSubmit(
                                      dev.macAddress,
                                      'active_yearly',
                                      t(lang, '1-Year renewal', 'Prolongation 1 An'),
                                      dev.deviceKey
                                    )
                                  }
                                  className="px-2.5 py-1.5 bg-[#00E5FF] hover:bg-[#38EDFF] disabled:opacity-40 text-[#070B14] text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                                >
                                  {t(lang, '+1 Year', '+1 An')}
                                </button>
                                <button
                                  type="button"
                                  disabled={busy || isBlocked}
                                  onClick={() =>
                                    handleActivateSubmit(
                                      dev.macAddress,
                                      'active_lifetime',
                                      t(lang, 'Lifetime upgrade', 'Passage À vie'),
                                      dev.deviceKey
                                    )
                                  }
                                  className="px-2.5 py-1.5 diamond-gradient-cta disabled:opacity-40 text-white text-xs font-bold rounded-lg transition-all whitespace-nowrap cursor-pointer"
                                >
                                  {t(lang, 'Lifetime', 'À vie')}
                                </button>
                              </>
                            )}
                            <button
                              type="button"
                              disabled={busy}
                              onClick={() => void handleDeleteRowDevice(dev)}
                              title={t(lang, 'Delete device', 'Supprimer cet appareil')}
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-pink-500/15 hover:bg-pink-500/25 border border-pink-500/40 text-pink-200 text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                            >
                              <Trash2 className="w-3.5 h-3.5" />
                              <span>{t(lang, 'Delete', 'Supprimer')}</span>
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>

          {/* Activation History Table (Only this reseller's activations) */}
          <div className="rounded-2xl diamond-glass overflow-hidden">
            <div className="p-6 border-b border-[#1E293B]">
              <h2 className="text-lg font-extrabold text-white font-['Outfit']">
                {t(lang, 'Your Activation History', 'Votre Historique d’Activations')}
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#1E293B] bg-[#070B14]/60 text-xs font-bold text-[#94A3B8]">
                    <th className="py-3 px-6">Date</th>
                    <th className="py-3 px-4">{t(lang, 'MAC Address', 'Adresse MAC')}</th>
                    <th className="py-3 px-4">{t(lang, 'Plan', 'Formule')}</th>
                    <th className="py-3 px-4">{t(lang, 'Credits', 'Crédits')}</th>
                    <th className="py-3 px-4">Note</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#1E293B] text-xs">
                  {visibleActivations.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-8 px-6 text-center text-[#94A3B8]">
                        {t(
                          lang,
                          'No activations recorded for your reseller account yet.',
                          'Aucune activation enregistrée pour votre compte revendeur.'
                        )}
                      </td>
                    </tr>
                  ) : (
                    visibleActivations.map((act) => (
                      <tr key={act.id} className="hover:bg-[#162036]/60">
                        <td className="py-3 px-6 font-mono text-[#94A3B8] tabular-nums">
                          {new Date(act.createdAt).toLocaleString(
                            lang === 'en' ? 'en-US' : 'fr-FR'
                          )}
                        </td>
                        <td className="py-3 px-4 font-mono text-white font-bold tabular-nums">
                          {act.macAddress}
                        </td>
                        <td className="py-3 px-4 text-emerald-400 font-bold">
                          {act.plan === 'active_lifetime'
                            ? t(lang, 'Lifetime', 'À vie (Lifetime)')
                            : t(lang, '1 Year', '1 An')}
                        </td>
                        <td className="py-3 px-4 font-mono tabular-nums">
                          <span className="text-[#00E5FF] font-bold">-{act.creditsUsed} cr.</span>
                        </td>
                        <td className="py-3 px-4 text-slate-300">{act.note || '—'}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </section>
  );
};

import React, { useEffect, useMemo, useRef, useState } from 'react';
import type { User } from 'firebase/auth';
import { motion, AnimatePresence } from 'motion/react';
import {
  ArrowRightLeft,
  Ban,
  Check,
  CheckCircle2,
  Coins,
  CreditCard,
  Crown,
  Download,
  ExternalLink,
  FileSpreadsheet,
  Headphones,
  History,
  KeyRound,
  ListVideo,
  Lock,
  LogIn,
  LogOut,
  Mail,
  MessageCircle,
  Search,
  Send,
  ShieldCheck,
  Trash2,
  Upload,
  Wallet,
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
  type PaymentMethodId,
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
import {
  buildWhatsappActivationUrl,
  getEnabledPaymentMethods,
  getPaymentCheckoutUrl,
} from '../lib/payments';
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

const EASE_LUXURY = [0.16, 1, 0.3, 1] as const;

export const ActivationResellerPortal: React.FC<ActivationResellerPortalProps> = ({
  lang = 'fr',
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
  const [targetKey, setTargetKey] = useState(
    initialKey ? initialKey.replace(/\D/g, '').slice(0, 6) : ''
  );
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
  const [resellerLoginMac, setResellerLoginMac] = useState(savedSession?.macAddress || '');
  const [resellerLoginKey, setResellerLoginKey] = useState(savedSession?.deviceKey || '');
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

  const enabledPaymentMethods = useMemo(
    () => getEnabledPaymentMethods(portalSettings),
    [portalSettings]
  );
  const [clientPaymentMethod, setClientPaymentMethod] = useState<PaymentMethodId>(
    enabledPaymentMethods[0] || 'whatsapp'
  );
  const [clientComplianceAccepted, setClientComplianceAccepted] = useState(false);
  const [clientOrderRef, setClientOrderRef] = useState<string | null>(null);

  useEffect(() => {
    if (
      enabledPaymentMethods.length > 0 &&
      !enabledPaymentMethods.includes(clientPaymentMethod)
    ) {
      setClientPaymentMethod(enabledPaymentMethods[0]);
    }
  }, [enabledPaymentMethods, clientPaymentMethod]);

  const selectedPlanKey: 'yearly' | 'lifetime' =
    selectedPlan === 'active_lifetime' ? 'lifetime' : 'yearly';

  const selectedPlanPrice =
    selectedPlan === 'active_lifetime'
      ? `${portalSettings.priceLifetimeMad}${portalSettings.priceLifetimeEur && portalSettings.priceLifetimeEur !== portalSettings.priceLifetimeMad ? ` / ${portalSettings.priceLifetimeEur}` : ''}`
      : `${portalSettings.priceYearlyMad}${portalSettings.priceYearlyEur && portalSettings.priceYearlyEur !== portalSettings.priceYearlyMad ? ` / ${portalSettings.priceYearlyEur}` : ''}`;

  const selectedPlanLabel =
    selectedPlan === 'active_lifetime'
      ? `${t(lang, 'Lifetime License', 'Licence À Vie')} (${selectedPlanPrice})`
      : `${t(lang, '1-Year License', 'Licence 1 An')} (${selectedPlanPrice})`;

  const whatsappActivationUrl = useMemo(
    () =>
      buildWhatsappActivationUrl({
        settings: portalSettings,
        lang,
        plan: selectedPlanKey,
        priceLabel: selectedPlanPrice,
        macAddress: targetMac,
        deviceKey: targetKey,
      }),
    [portalSettings, lang, selectedPlanKey, selectedPlanPrice, targetMac, targetKey]
  );

  const activeExternalCheckoutUrl = useMemo(() => {
    if (clientPaymentMethod === 'whatsapp') {
      return whatsappActivationUrl;
    }
    return getPaymentCheckoutUrl(portalSettings, clientPaymentMethod, selectedPlanKey);
  }, [clientPaymentMethod, whatsappActivationUrl, portalSettings, selectedPlanKey]);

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
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-10 sm:py-12 space-y-8">
      {/* Header & Mode Switcher */}
      <motion.div
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.35, ease: EASE_LUXURY }}
        className="flex flex-col md:flex-row md:items-end justify-between gap-6"
      >
        <div className="space-y-2">
          <div className="text-xs font-mono font-semibold tracking-wider text-[#E2AF3B]">
            Diamond+ ·{' '}
            {t(
              lang,
              'Device Licenses & Reseller Workspace',
              'Licences Appareils & Espace Revendeurs'
            )}
          </div>
          <h1 className="text-2xl sm:text-4xl font-extrabold text-white tracking-tight">
            {t(lang, 'MAC Activation & Reseller Panel', 'Activation MAC & Panel Revendeur')}
          </h1>
          <p className="text-sm sm:text-base text-[#9BA3B0] max-w-2xl leading-relaxed">
            {t(
              lang,
              'Activate your Diamond+ player license or sign in to your Reseller portal with your MAC Address and 6-digit Device Key.',
              'Activez votre licence logicielle Diamond+ ou connectez-vous à votre espace Revendeur avec votre Adresse MAC et Device Key.'
            )}
          </p>
        </div>

        {/* Functional Segmented Control */}
        <div className="inline-flex items-center p-1.5 diamond-glass rounded-xl shrink-0 w-full sm:w-auto">
          <button
            type="button"
            onClick={() => setViewMode('activate')}
            className={`flex-1 sm:flex-initial px-4 py-2.5 text-xs sm:text-sm font-bold rounded-lg transition-all whitespace-nowrap cursor-pointer ${
              viewMode === 'activate'
                ? 'diamond-gold-gradient text-[#0D1017] shadow-[0_6px_18px_-6px_rgba(226,175,59,0.5)]'
                : 'text-[#9BA3B0] hover:text-white'
            }`}
          >
            {t(lang, 'Activate Client MAC', 'Activer ma MAC')}
          </button>
          <button
            type="button"
            onClick={() => setViewMode('reseller')}
            className={`flex-1 sm:flex-initial px-4 py-2.5 text-xs sm:text-sm font-bold rounded-lg transition-all whitespace-nowrap cursor-pointer ${
              viewMode === 'reseller'
                ? 'diamond-gold-gradient text-[#0D1017] shadow-[0_6px_18px_-6px_rgba(226,175,59,0.5)]'
                : 'text-[#9BA3B0] hover:text-white'
            }`}
          >
            {t(lang, 'Reseller Login (MAC + Key)', 'Login Revendeur (MAC + Key)')}
          </button>
        </div>
      </motion.div>

      <AnimatePresence>
        {statusMessage && (
          <motion.div
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            className={`rounded-xl px-5 py-4 text-sm font-medium border flex items-center gap-2.5 ${
              statusMessage.type === 'ok'
                ? 'bg-emerald-500/12 border-emerald-500/35 text-emerald-200'
                : 'bg-rose-500/12 border-rose-500/35 text-rose-200'
            }`}
          >
            <Check className="w-4 h-4 shrink-0" />
            <span>{statusMessage.text}</span>
          </motion.div>
        )}
      </AnimatePresence>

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
                className={`text-left rounded-2xl p-6 sm:p-7 border transition-all space-y-4 cursor-pointer card-interactive ${
                  selectedPlan === 'active_yearly'
                    ? 'bg-[#1A1F29] border-[#E2AF3B] shadow-[0_0_28px_-12px_rgba(226,175,59,0.45)]'
                    : 'bg-[#1A1F29]/60 border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/45'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-semibold tracking-wider text-[#E2AF3B]">
                    {t(lang, 'Standard 1-Year License', 'Licence Standard 1 An')}
                  </span>
                  <Zap className="w-5 h-5 text-[#E2AF3B]" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-extrabold text-white font-mono tabular-nums">
                      {portalSettings.priceYearlyMad}
                    </span>
                    {portalSettings.priceYearlyEur &&
                      portalSettings.priceYearlyEur !== portalSettings.priceYearlyMad && (
                        <span className="text-sm font-mono font-semibold text-[#F8DF8C] tabular-nums">
                          ({portalSettings.priceYearlyEur})
                        </span>
                      )}
                  </div>
                  <div className="text-xs font-medium text-[#9BA3B0] mt-1">
                    {t(lang, 'Valid for 365 days', 'Validité 365 jours')}
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-[#D0D6E0] pt-4 border-t border-[rgba(110,119,135,0.2)]">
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
                      'Permanent MAC Address & Device Key',
                      'Adresse MAC & Device Key conservées à vie'
                    )}
                  </li>
                </ul>
              </button>

              <button
                type="button"
                onClick={() => setSelectedPlan('active_lifetime')}
                className={`text-left rounded-2xl p-6 sm:p-7 border transition-all space-y-4 cursor-pointer card-interactive ${
                  selectedPlan === 'active_lifetime'
                    ? 'bg-[#1A1F29] border-[#E2AF3B] shadow-[0_0_28px_-12px_rgba(226,175,59,0.45)]'
                    : 'bg-[#1A1F29]/60 border-[rgba(110,119,135,0.25)] hover:border-[#E2AF3B]/45'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-semibold tracking-wider text-[#F8DF8C]">
                    {t(lang, 'Lifetime License · Popular', 'Licence À vie · Populaire')}
                  </span>
                  <Crown className="w-5 h-5 text-[#F8DF8C]" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-extrabold diamond-gold-text font-mono tabular-nums">
                      {portalSettings.priceLifetimeMad}
                    </span>
                    {portalSettings.priceLifetimeEur &&
                      portalSettings.priceLifetimeEur !== portalSettings.priceLifetimeMad && (
                        <span className="text-sm font-mono font-semibold text-[#F8DF8C] tabular-nums">
                          ({portalSettings.priceLifetimeEur})
                        </span>
                      )}
                  </div>
                  <div className="text-xs font-medium text-[#9BA3B0] mt-1">
                    {t(lang, 'One-time payment · Permanent access', 'Paiement unique · Accès permanent')}
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-[#D0D6E0] pt-4 border-t border-[rgba(110,119,135,0.2)]">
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
                      `Priority software updates (${portalSettings.appVersion})`,
                      `Mises à jour logicielles prioritaires (${portalSettings.appVersion})`
                    )}
                  </li>
                </ul>
              </button>
            </div>
          </div>

          {/* Right Panel: Dynamic Payment Methods (Stripe, PayPal, WhatsApp) or Support Fallback */}
          <div className="lg:col-span-5 rounded-2xl diamond-glass diamond-gradient-border p-6 sm:p-8 space-y-5">
            {enabledPaymentMethods.length === 0 ? (
              <div className="space-y-5 text-center py-4">
                <div className="w-14 h-14 rounded-2xl mx-auto flex items-center justify-center bg-[#E2AF3B]/15 border border-[#E2AF3B]/45">
                  <Headphones className="w-7 h-7 text-[#F8DF8C]" />
                </div>
                <div className="space-y-2">
                  <div className="inline-flex items-center gap-1.5 text-xs font-mono font-semibold tracking-wider text-[#E2AF3B]">
                    <ShieldCheck className="w-4 h-4" />
                    {t(lang, 'Official Activation Support', 'Support d’Activation Officiel')}
                  </div>
                  <h2 className="text-xl font-extrabold text-white">
                    {t(lang, 'Contact Support to Activate', 'Contactez le Support pour Activer')}
                  </h2>
                  <p className="text-sm text-[#9BA3B0] leading-relaxed">
                    {t(
                      lang,
                      'Online payment gateways are temporarily paused. Reach our support team directly with your MAC address to activate your license.',
                      'Les moyens de paiement en ligne sont temporairement désactivés. Contactez notre support avec votre adresse MAC pour activer votre licence.'
                    )}
                  </p>
                </div>

                <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 text-left space-y-2 text-xs font-mono">
                  <div className="flex justify-between gap-2">
                    <span className="text-[#9BA3B0]">{t(lang, 'Formula', 'Formule')}</span>
                    <span className="text-[#F8DF8C] font-bold">{selectedPlanLabel}</span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[#9BA3B0]">{t(lang, 'Email', 'Email')}</span>
                    <a
                      href={`mailto:${portalSettings.supportEmail}`}
                      className="text-white hover:text-[#F8DF8C] truncate"
                    >
                      {portalSettings.supportEmail}
                    </a>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="w-full py-3.5 px-5 diamond-gradient-cta text-[#0D1017] text-sm sm:text-base font-bold rounded-xl inline-flex items-center justify-center gap-2 cursor-pointer"
                >
                  <Mail className="w-4 h-4" />
                  <span>{t(lang, 'Contact Support Team', 'Contacter l’équipe Support')}</span>
                </button>
              </div>
            ) : (
              <>
                <div className="space-y-1.5">
                  <div className="inline-flex items-center gap-1.5 text-xs font-mono font-semibold tracking-wider text-[#E2AF3B]">
                    <ShieldCheck className="w-4 h-4" />
                    {t(lang, 'Official License Activation', 'Activation de Licence Officielle')}
                  </div>
                  <h2 className="text-xl font-extrabold text-white">
                    {t(
                      lang,
                      'Choose Your Payment Method',
                      'Choisissez Votre Méthode de Paiement'
                    )}
                  </h2>
                  <p className="text-sm text-[#9BA3B0] leading-relaxed">
                    {t(
                      lang,
                      'Enter your MAC Address and 6-digit Device Key from your TV screen, then proceed with an active payment gateway.',
                      'Saisissez votre Adresse MAC et votre Device Key à 6 chiffres affichées sur votre TV, puis choisissez un moyen de paiement actif.'
                    )}
                  </p>
                </div>

                <div className="space-y-3.5">
                  <div className="space-y-1.5">
                    <label className="text-xs sm:text-sm font-semibold text-white">
                      {t(lang, 'Your Device MAC Address', 'Votre Adresse MAC')}
                    </label>
                    <input
                      type="text"
                      value={targetMac}
                      onChange={(e) => {
                        setTargetMac(formatMacInput(e.target.value));
                        setClientOrderRef(null);
                      }}
                      placeholder="00:1A:79:XX:XX:XX"
                      maxLength={17}
                      className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-white placeholder:text-[#6E7787] font-mono font-bold tabular-nums"
                    />
                  </div>

                  <div className="space-y-1.5">
                    <label className="text-xs sm:text-sm font-semibold text-white">
                      {t(lang, 'Device Key (6 digits, optional)', 'Device Key (6 chiffres, optionnelle)')}
                    </label>
                    <input
                      type="text"
                      inputMode="numeric"
                      maxLength={6}
                      placeholder="123456"
                      value={targetKey}
                      onChange={(e) => {
                        setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6));
                        setClientOrderRef(null);
                      }}
                      className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-base font-mono font-bold tracking-widest text-white placeholder:text-[#6E7787] tabular-nums"
                    />
                  </div>
                </div>

                {/* Dynamic Payment Switcher (Controlled by Admin ON/OFF Toggles) */}
                <div className="space-y-2">
                  <div className="text-xs font-semibold text-[#9BA3B0]">
                    {t(lang, 'Active Payment Gateways', 'Moyens de Paiement Actifs')}
                  </div>
                  <div
                    className={`grid gap-2.5 ${
                      enabledPaymentMethods.length === 1
                        ? 'grid-cols-1'
                        : enabledPaymentMethods.length === 2
                          ? 'grid-cols-2'
                          : 'grid-cols-3'
                    }`}
                  >
                    {enabledPaymentMethods.includes('stripe') && (
                      <button
                        type="button"
                        onClick={() => {
                          setClientPaymentMethod('stripe');
                          setClientOrderRef(null);
                        }}
                        className={`py-2.5 px-3 rounded-xl border text-xs font-bold flex items-center justify-center gap-1.5 transition-all cursor-pointer ${
                          clientPaymentMethod === 'stripe'
                            ? 'bg-[#E2AF3B]/15 border-[#E2AF3B] text-[#F8DF8C]'
                            : 'bg-[#0D1017] border-[rgba(110,119,135,0.3)] text-[#9BA3B0] hover:text-white'
                        }`}
                      >
                        <CreditCard className="w-4 h-4 shrink-0" />
                        <span>Stripe</span>
                      </button>
                    )}

                    {enabledPaymentMethods.includes('paypal') && (
                      <button
                        type="button"
                        onClick={() => {
                          setClientPaymentMethod('paypal');
                          setClientOrderRef(null);
                        }}
                        className={`py-2.5 px-3 rounded-xl border text-xs font-bold flex items-center justify-center gap-1.5 transition-all cursor-pointer ${
                          clientPaymentMethod === 'paypal'
                            ? 'bg-[#E2AF3B]/15 border-[#E2AF3B] text-[#F8DF8C]'
                            : 'bg-[#0D1017] border-[rgba(110,119,135,0.3)] text-[#9BA3B0] hover:text-white'
                        }`}
                      >
                        <Wallet className="w-4 h-4 shrink-0" />
                        <span>PayPal</span>
                      </button>
                    )}

                    {enabledPaymentMethods.includes('whatsapp') && (
                      <button
                        type="button"
                        onClick={() => {
                          setClientPaymentMethod('whatsapp');
                          setClientOrderRef(null);
                        }}
                        className={`py-2.5 px-3 rounded-xl border text-xs font-bold flex items-center justify-center gap-1.5 transition-all cursor-pointer ${
                          clientPaymentMethod === 'whatsapp'
                            ? 'bg-[#E2AF3B]/15 border-[#E2AF3B] text-[#F8DF8C]'
                            : 'bg-[#0D1017] border-[rgba(110,119,135,0.3)] text-[#9BA3B0] hover:text-white'
                        }`}
                      >
                        <MessageCircle className="w-4 h-4 shrink-0" />
                        <span>WhatsApp</span>
                      </button>
                    )}
                  </div>
                </div>

                <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 flex items-center justify-between text-sm">
                  <span className="font-medium text-[#9BA3B0]">
                    {t(lang, 'Selected formula:', 'Formule sélectionnée :')}
                  </span>
                  <span className="font-bold text-[#F8DF8C] font-mono">{selectedPlanLabel}</span>
                </div>

                {/* Mandatory Software-Only Compliance Checkbox */}
                <label className="flex items-start gap-2.5 p-3 rounded-xl bg-[#0D1017] border border-[#E2AF3B]/30 cursor-pointer select-none">
                  <input
                    type="checkbox"
                    checked={clientComplianceAccepted}
                    onChange={(e) => setClientComplianceAccepted(e.target.checked)}
                    className="mt-0.5 w-4 h-4 rounded accent-[#E2AF3B] shrink-0 cursor-pointer"
                  />
                  <span className="text-[11px] text-[#9BA3B0] leading-relaxed">
                    {t(
                      lang,
                      'I confirm Diamond+ is a software media player only (no streams or channels included) and accept the Terms & Refund Policy.',
                      'Je confirme que Diamond+ est uniquement un lecteur multimédia logiciel (aucun flux ni chaîne inclus) et j’accepte les CGV et la politique de remboursement.'
                    )}
                  </span>
                </label>

                {clientOrderRef && (
                  <div className="rounded-xl bg-emerald-500/12 border border-emerald-500/35 p-3.5 text-xs text-emerald-200 flex items-start gap-2.5">
                    <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5 text-emerald-400" />
                    <div className="space-y-1">
                      <div className="font-bold text-white">
                        {t(
                          lang,
                          `Order reference ${clientOrderRef} generated`,
                          `Référence de commande ${clientOrderRef} générée`
                        )}
                      </div>
                      <p className="text-emerald-100/80">
                        {t(
                          lang,
                          `Share this reference with support (${portalSettings.supportEmail}) or configure a direct ${clientPaymentMethod === 'paypal' ? 'PayPal' : 'Stripe'} link in the Admin Panel.`,
                          `Communiquez cette référence au support (${portalSettings.supportEmail}) ou ajoutez votre lien direct ${clientPaymentMethod === 'paypal' ? 'PayPal' : 'Stripe'} dans le panneau Admin.`
                        )}
                      </p>
                    </div>
                  </div>
                )}

                {activeExternalCheckoutUrl ? (
                  <a
                    href={clientComplianceAccepted ? activeExternalCheckoutUrl : undefined}
                    target={clientComplianceAccepted ? '_blank' : undefined}
                    rel={clientComplianceAccepted ? 'noopener noreferrer' : undefined}
                    aria-disabled={!clientComplianceAccepted}
                    onClick={(e) => {
                      if (!clientComplianceAccepted) {
                        e.preventDefault();
                      }
                    }}
                    className={`w-full py-3.5 px-5 diamond-gradient-cta text-[#0D1017] text-sm sm:text-base font-bold rounded-xl inline-flex items-center justify-center gap-2.5 transition-opacity ${
                      clientComplianceAccepted ? 'opacity-100' : 'opacity-45 cursor-not-allowed'
                    }`}
                  >
                    {clientPaymentMethod === 'whatsapp' ? (
                      <MessageCircle className="w-5 h-5" />
                    ) : clientPaymentMethod === 'paypal' ? (
                      <Wallet className="w-5 h-5" />
                    ) : (
                      <CreditCard className="w-5 h-5" />
                    )}
                    <span>
                      {clientPaymentMethod === 'whatsapp'
                        ? t(lang, 'Pay / Activate via WhatsApp', 'Payer / Activer par WhatsApp')
                        : clientPaymentMethod === 'paypal'
                          ? t(lang, 'Pay with PayPal', 'Payer avec PayPal')
                          : t(lang, 'Pay with Stripe Card', 'Payer par Carte Stripe')}
                    </span>
                    <ExternalLink className="w-4 h-4 opacity-80" />
                  </a>
                ) : (
                  <button
                    type="button"
                    disabled={!clientComplianceAccepted}
                    onClick={() => {
                      const code = `DMP-${Math.floor(100000 + Math.random() * 900000)}`;
                      setClientOrderRef(code);
                    }}
                    className="w-full py-3.5 px-5 diamond-gradient-cta disabled:opacity-45 disabled:pointer-events-none text-[#0D1017] text-sm sm:text-base font-bold rounded-xl inline-flex items-center justify-center gap-2.5 cursor-pointer"
                  >
                    <Lock className="w-4 h-4" />
                    <span>
                      {clientPaymentMethod === 'paypal'
                        ? t(lang, 'Request PayPal Activation', 'Demander Paiement PayPal')
                        : t(lang, 'Request Stripe Activation', 'Demander Paiement Stripe')}
                    </span>
                  </button>
                )}

                <div className="pt-3 border-t border-[rgba(110,119,135,0.2)] flex items-center justify-between text-xs text-[#9BA3B0]">
                  <span>
                    {portalSettings.paymentWhatsappEnabled
                      ? `WhatsApp : ${portalSettings.supportWhatsapp}`
                      : `Support : ${portalSettings.supportEmail}`}
                  </span>
                  <button
                    type="button"
                    onClick={() => onNavigate('contact')}
                    className="font-semibold text-[#F8DF8C] hover:text-[#E2AF3B] cursor-pointer"
                  >
                    {t(lang, 'More contact options', 'Autres options de contact')}
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      ) : !activeTerminal ? (
        /* ================================================================= */
        /* RESELLER LOGIN (MAC + DEVICE KEY) — UNAUTHENTICATED VIEW          */
        /* ================================================================= */
        <div className="max-w-xl mx-auto">
          <div className="rounded-2xl diamond-glass diamond-gradient-border p-7 sm:p-9 space-y-6">
            <div className="space-y-2">
              <div className="inline-flex items-center gap-2 text-xs font-mono font-semibold tracking-wider text-[#E2AF3B]">
                <KeyRound className="w-4 h-4" />
                {t(
                  lang,
                  'Reseller Authentication (MAC + Device Key)',
                  'Authentification Revendeur (MAC + Device Key)'
                )}
              </div>
              <h2 className="text-xl sm:text-2xl font-extrabold text-white">
                {t(
                  lang,
                  'Reseller Login (MAC Address + Device Key)',
                  'Connexion Revendeur (Adresse MAC + Device Key)'
                )}
              </h2>
              <p className="text-sm text-[#9BA3B0] leading-relaxed">
                {t(
                  lang,
                  'Sign in with your reseller MAC Address and 6-digit Device Key to view your balance, transfer credits, and manage your activated devices.',
                  'Connectez-vous avec votre Adresse MAC revendeur et votre Device Key à 6 chiffres pour accéder à votre solde, transférer des crédits et gérer vos clients activés.'
                )}
              </p>
            </div>

            <form onSubmit={handleResellerMacLogin} className="space-y-4">
              <div className="space-y-1.5">
                <label className="block text-sm font-semibold text-white">
                  {t(lang, 'Reseller MAC Address', 'Adresse MAC Revendeur')}
                </label>
                <input
                  type="text"
                  required
                  maxLength={17}
                  value={resellerLoginMac}
                  onChange={(e) => setResellerLoginMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-4 py-3.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-base font-mono font-bold text-white placeholder:text-[#6E7787] tabular-nums"
                />
              </div>

              <div className="space-y-1.5">
                <label className="block text-sm font-semibold text-white">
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
                  className="w-full px-4 py-3.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-base font-mono font-bold tracking-widest text-white placeholder:text-[#6E7787] tabular-nums"
                />
              </div>

              <button
                type="submit"
                disabled={terminalLoading}
                className="w-full py-3.5 px-5 diamond-gradient-cta disabled:opacity-50 text-[#0D1017] text-sm sm:text-base font-bold rounded-xl inline-flex items-center justify-center gap-2 cursor-pointer"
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
          <div className="rounded-2xl diamond-glass diamond-gradient-border p-6 sm:p-8 space-y-6">
            <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 border-b border-[rgba(110,119,135,0.2)] pb-5">
              <div className="space-y-1">
                <div className="inline-flex items-center gap-2 text-xs font-mono font-semibold tracking-wider text-[#E2AF3B]">
                  <KeyRound className="w-4 h-4" />
                  {t(lang, 'Connected Reseller Account', 'Compte Revendeur Connecté')}
                </div>
                <h2 className="text-xl sm:text-2xl font-extrabold text-white">
                  {activeTerminal.displayName}
                </h2>
                <p className="text-xs sm:text-sm text-[#9BA3B0]">
                  {t(
                    lang,
                    'Showing exclusively your reseller profile and client MAC addresses activated from your terminal.',
                    'Affichage exclusif de votre compte revendeur et des adresses MAC clients activées depuis votre terminal.'
                  )}
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-3 shrink-0">
                <div className="px-4 py-2.5 rounded-xl bg-[#E2AF3B]/10 border border-[#E2AF3B]/35 text-right">
                  <div className="text-[11px] font-medium text-[#9BA3B0]">
                    {t(lang, 'Your Credit Balance', 'Votre Solde de Crédits')}
                  </div>
                  <div className="text-xl font-extrabold font-mono diamond-gold-text tabular-nums">
                    {activeTerminal.credits} {t(lang, 'credits', 'crédits')}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={handleResellerMacLogout}
                  className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] text-white text-xs sm:text-sm font-semibold rounded-xl transition-colors cursor-pointer"
                >
                  <LogOut className="w-4 h-4 text-[#9BA3B0]" />
                  {t(lang, 'Logout', 'Déconnexion')}
                </button>
              </div>
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
              {/* Connected Reseller Identity Card */}
              <div className="lg:col-span-4 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-3">
                <div className="text-xs font-mono font-semibold tracking-wider text-[#9BA3B0]">
                  {t(lang, 'Reseller Profile', 'Vos Informations Revendeur')}
                </div>
                <div className="space-y-2.5 text-sm">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[#9BA3B0]">{t(lang, 'Store:', 'Boutique :')}</span>
                    <span className="font-bold text-white truncate">{activeTerminal.displayName}</span>
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[#9BA3B0]">{t(lang, 'MAC Address:', 'Adresse MAC :')}</span>
                    <span className="font-mono font-bold text-white tabular-nums">
                      {activeTerminal.macAddress}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[#9BA3B0]">Device Key :</span>
                    <span className="font-mono font-bold text-[#F8DF8C] tabular-nums">
                      {activeTerminal.deviceKey}
                    </span>
                  </div>
                  <div className="flex items-center justify-between pt-2.5 border-t border-[rgba(110,119,135,0.2)]">
                    <span className="text-[#9BA3B0]">{t(lang, 'Status:', 'Statut :')}</span>
                    <span
                      className={`font-bold ${
                        activeTerminal.isBlocked ? 'text-rose-400' : 'text-emerald-400'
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
                className="lg:col-span-8 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-4"
              >
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <ArrowRightLeft className="w-4 h-4 text-[#E2AF3B]" />
                    <h3 className="text-base font-bold text-white">
                      {t(
                        lang,
                        'Sell / Transfer Credits to a Sub-Reseller',
                        'Vendre / Transférer des Crédits à un Sous-Revendeur'
                      )}
                    </h3>
                  </div>
                  <span className="text-xs font-medium text-[#9BA3B0]">
                    {t(
                      lang,
                      `Deducted from your ${activeTerminal.credits} credits`,
                      `Débité de vos ${activeTerminal.credits} crédits`
                    )}
                  </span>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-12 gap-3 items-end">
                  <div className="sm:col-span-4 space-y-1">
                    <label className="text-xs font-semibold text-[#9BA3B0]">
                      {t(lang, 'Recipient Reseller MAC', 'MAC du Bénéficiaire')}
                    </label>
                    <input
                      type="text"
                      required
                      maxLength={17}
                      value={recipientMac}
                      onChange={(e) => setRecipientMac(formatMacInput(e.target.value))}
                      placeholder="00:1A:79:XX:XX:XX"
                      className="w-full px-3.5 py-2.5 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787] tabular-nums"
                    />
                  </div>

                  <div className="sm:col-span-3 space-y-1">
                    <label className="text-xs font-semibold text-[#9BA3B0]">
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
                      className="w-full px-3.5 py-2.5 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787] tabular-nums"
                    />
                  </div>

                  <div className="sm:col-span-2 space-y-1">
                    <label className="text-xs font-semibold text-[#9BA3B0]">
                      {t(lang, 'Credits', 'Crédits')}
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={Math.max(1, activeTerminal.credits)}
                      required
                      value={creditsToSell}
                      onChange={(e) => setCreditsToSell(e.target.value)}
                      className="w-full px-3.5 py-2.5 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white tabular-nums"
                    />
                  </div>

                  <div className="sm:col-span-3">
                    <button
                      type="submit"
                      disabled={
                        sellingCredits || activeTerminal.isBlocked || activeTerminal.credits < 1
                      }
                      className="w-full py-2.5 px-4 diamond-gradient-cta disabled:opacity-50 text-[#0D1017] text-xs font-bold rounded-xl inline-flex items-center justify-center gap-1.5 cursor-pointer"
                    >
                      <Send className="w-3.5 h-3.5" />
                      {sellingCredits
                        ? t(lang, 'Sending...', 'Envoi...')
                        : t(lang, 'Sell Credits', 'Vendre')}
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
                    className="w-full px-3.5 py-2 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-xs text-white placeholder:text-[#6E7787]"
                  />
                  <input
                    type="text"
                    maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                    value={transferNote}
                    onChange={(e) => setTransferNote(e.target.value)}
                    placeholder={t(
                      lang,
                      'Sale note (e.g. 10-credit pack)',
                      'Note de vente (ex: Pack 10 crédits)'
                    )}
                    className="w-full px-3.5 py-2 rounded-xl bg-[#1A1F29] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-xs text-white placeholder:text-[#6E7787]"
                  />
                </div>
              </form>
            </div>
          </div>

          {/* Blocked Reseller Lockout Banner */}
          {isBlocked && (
            <div
              role="alert"
              className="rounded-2xl bg-rose-500/12 border border-rose-500/40 p-6 flex flex-col md:flex-row md:items-center justify-between gap-4"
            >
              <div className="flex items-start gap-3.5">
                <Ban className="w-6 h-6 text-rose-400 shrink-0 mt-0.5" />
                <div className="space-y-1">
                  <h2 className="text-base font-bold text-white">
                    {t(
                      lang,
                      'Reseller account temporarily blocked',
                      'Compte revendeur temporairement bloqué'
                    )}
                  </h2>
                  <p className="text-sm text-rose-200 leading-relaxed max-w-2xl">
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
                className="px-4 py-2.5 bg-rose-600 hover:bg-rose-700 text-white text-xs font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                {t(lang, 'Contact Administrator', 'Contacter l’Administrateur')}
              </button>
            </div>
          )}

          {/* Reseller KPI Strip */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
                <span>{t(lang, 'Credit Balance', 'Solde de crédits')}</span>
                <Coins className="w-4 h-4 text-[#E2AF3B]" />
              </div>
              <div className="flex items-end justify-between gap-2">
                <div className="text-3xl font-extrabold diamond-gold-text font-mono tabular-nums">
                  {activeTerminal.credits}
                </div>
                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-[#F8DF8C] hover:text-white cursor-pointer"
                >
                  <MessageCircle className="w-3.5 h-3.5" />
                  {t(lang, 'Buy credits', 'Acheter')}
                </button>
              </div>
            </div>

            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
                <span>{t(lang, 'Clients Activated by You', 'Clients activés par vous')}</span>
                <ShieldCheck className="w-4 h-4 text-[#E2AF3B]" />
              </div>
              <div className="text-3xl font-extrabold text-white font-mono tabular-nums">
                {visibleDevices.length}
              </div>
            </div>

            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
                <span>{t(lang, 'Active Client Licenses', 'Licences clients actives')}</span>
                <Crown className="w-4 h-4 text-emerald-400" />
              </div>
              <div className="text-3xl font-extrabold text-emerald-400 font-mono tabular-nums">
                {activeCount}
              </div>
            </div>

            <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
                <span>{t(lang, 'Your Total Activations', 'Vos activations totales')}</span>
                <History className="w-4 h-4 text-[#F8DF8C]" />
              </div>
              <div className="text-3xl font-extrabold text-white font-mono tabular-nums">
                {visibleActivations.length}
              </div>
            </div>
          </div>

          {/* 1-Click Quick Activation Console for Logged-in Reseller */}
          <div className="rounded-2xl diamond-glass p-6 sm:p-7 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-xl font-extrabold text-white">
                {t(lang, 'Activate a Client MAC Address', 'Activer une Adresse MAC Client')}
              </h2>
              <span className="text-xs font-mono font-semibold text-[#F8DF8C]">
                {t(
                  lang,
                  `1 Year = 1 credit (${portalSettings.priceYearlyMad}) · Lifetime = 2 credits (${portalSettings.priceLifetimeMad})`,
                  `1 An = 1 crédit (${portalSettings.priceYearlyMad}) · À vie = 2 crédits (${portalSettings.priceLifetimeMad})`
                )}
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-semibold text-[#9BA3B0]">
                  {t(lang, 'Client MAC Address', 'Adresse MAC Client')}
                </label>
                <input
                  type="text"
                  value={targetMac}
                  onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  maxLength={17}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787] tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-semibold text-[#9BA3B0]">
                  {t(lang, 'Device Key (6 digits)', 'Device Key (6 chiffres)')}
                </label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={targetKey}
                  onChange={(e) => setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder={matchedDevice?.deviceKey || '123456'}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787] tabular-nums"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-semibold text-[#9BA3B0]">
                  {t(lang, 'Client Note (optional)', 'Note client (optionnelle)')}
                </label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder={t(lang, 'Ex: Client Salon TV', 'Ex: Client Salon TV')}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="md:col-span-4 flex items-center gap-2.5">
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_yearly', note)}
                  className="flex-1 py-2.5 px-3 diamond-gold-outline disabled:opacity-50 text-xs font-bold rounded-xl whitespace-nowrap cursor-pointer"
                >
                  {t(lang, '1 Year (1 cr.)', '1 An (1 cr.)')}
                </button>
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_lifetime', note)}
                  className="flex-1 py-2.5 px-3 diamond-gradient-cta disabled:opacity-50 text-[#0D1017] text-xs font-bold rounded-xl whitespace-nowrap cursor-pointer"
                >
                  {t(lang, 'Lifetime (2 cr.)', 'À vie (2 cr.)')}
                </button>
              </div>
            </div>
          </div>

          {/* Clients Activated by This Reseller */}
          <div className="rounded-2xl diamond-glass overflow-hidden">
            <div className="p-5 sm:p-6 border-b border-[rgba(110,119,135,0.2)] flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div>
                <h2 className="text-lg font-extrabold text-white">
                  {t(lang, 'Your Activated Clients', 'Vos Clients Activés')} ({filteredDevices.length})
                </h2>
                <p className="text-xs text-[#9BA3B0] mt-0.5">
                  {t(
                    lang,
                    'Client MAC addresses activated from your reseller terminal.',
                    'Adresses MAC clients activées depuis votre compte revendeur.'
                  )}
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative w-full sm:w-56">
                  <Search className="w-4 h-4 text-[#6E7787] absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder={t(lang, 'Search MAC, key...', 'Rechercher MAC, clé...')}
                    className="w-full pl-9 pr-3.5 py-2 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] focus:border-[#E2AF3B] focus:outline-none text-xs text-white placeholder:text-[#6E7787]"
                  />
                </div>
                <div className="inline-flex flex-wrap items-center p-1 bg-[#0D1017] border border-[rgba(110,119,135,0.25)] rounded-xl">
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
                          ? 'diamond-gold-gradient text-[#0D1017]'
                          : 'text-[#9BA3B0] hover:text-white'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            {/* Reseller Excel Import / Export Backup Toolbar */}
            <div className="px-5 sm:px-6 py-3.5 border-b border-[rgba(110,119,135,0.2)] bg-[#0D1017]/40 flex flex-col lg:flex-row lg:items-center justify-between gap-3">
              <div className="flex items-center gap-2 text-xs text-[#9BA3B0]">
                <FileSpreadsheet className="w-4 h-4 text-[#E2AF3B] shrink-0" />
                <span>
                  {t(
                    lang,
                    'Excel Backup & Bulk Reactivation (.xlsx): export or import client MAC + Device Key sheets.',
                    'Sauvegarde Excel & Réactivation en masse (.xlsx) : exportez ou importez vos clients MAC + Device Key.'
                  )}
                </span>
              </div>
              <div className="flex flex-wrap items-center gap-2.5">
                <select
                  value={bulkFallbackPlan}
                  onChange={(e) =>
                    setBulkFallbackPlan(e.target.value as 'active_yearly' | 'active_lifetime')
                  }
                  className="px-3 py-2 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.3)] text-xs font-semibold text-white focus:border-[#E2AF3B] focus:outline-none"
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
                  className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] text-xs font-semibold text-[#9BA3B0] hover:text-white rounded-xl transition-colors cursor-pointer"
                >
                  <FileSpreadsheet className="w-3.5 h-3.5 text-[#E2AF3B]" />
                  {t(lang, 'Template (.xlsx)', 'Modèle (.xlsx)')}
                </button>

                <button
                  type="button"
                  onClick={handleExportResellerClientsExcel}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#E2AF3B]/12 hover:bg-[#E2AF3B]/20 border border-[#E2AF3B]/35 text-xs font-semibold text-[#F8DF8C] rounded-xl transition-colors cursor-pointer"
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
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 diamond-gradient-cta disabled:opacity-50 text-xs font-bold text-[#0D1017] rounded-xl cursor-pointer"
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
                  <tr className="border-b border-[rgba(110,119,135,0.2)] bg-[#0D1017]/60 text-xs font-semibold text-[#9BA3B0]">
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
                <tbody className="divide-y divide-[rgba(110,119,135,0.16)] text-sm">
                  {filteredDevices.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-sm text-[#9BA3B0]">
                        {t(
                          lang,
                          'You have not activated any client MAC addresses yet. Use the form above to activate a client MAC.',
                          'Vous n’avez encore activé aucune adresse MAC client. Utilisez le formulaire ci-dessus pour activer un client.'
                        )}
                      </td>
                    </tr>
                  ) : (
                    filteredDevices.map((dev) => (
                      <tr key={dev.id} className="hover:bg-[#222938]/55 transition-colors">
                        <td className="py-3.5 px-6 font-mono text-white font-bold tabular-nums">
                          {dev.macAddress}
                        </td>
                        <td className="py-3.5 px-4 font-mono font-semibold text-[#F8DF8C] tabular-nums">
                          {dev.deviceKey}
                        </td>
                        <td className="py-3.5 px-4 text-xs font-medium text-[#9BA3B0]">
                          {getPlatformLabel(dev.platform)}
                        </td>
                        <td className="py-3.5 px-4 text-xs font-bold">
                          <span className="text-emerald-400">
                            {getLicenseLabel(dev.licenseType)}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 text-xs font-mono text-[#9BA3B0] tabular-nums">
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
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.3)] hover:border-[#E2AF3B]/50 text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                            >
                              <ListVideo className="w-3.5 h-3.5 text-[#E2AF3B]" />
                              Playlists
                            </button>
                            {dev.licenseType === 'active_lifetime' ? (
                              <span className="text-xs font-bold text-[#F8DF8C] px-1.5">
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
                                  className="px-2.5 py-1.5 bg-[#E2AF3B]/15 hover:bg-[#E2AF3B]/25 border border-[#E2AF3B]/40 disabled:opacity-40 text-[#F8DF8C] text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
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
                                  className="px-2.5 py-1.5 diamond-gradient-cta disabled:opacity-40 text-[#0D1017] text-xs font-bold rounded-lg whitespace-nowrap cursor-pointer"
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
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-rose-500/12 hover:bg-rose-500/22 border border-rose-500/35 text-rose-200 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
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

          {/* Activation History Table */}
          <div className="rounded-2xl diamond-glass overflow-hidden">
            <div className="p-6 border-b border-[rgba(110,119,135,0.2)]">
              <h2 className="text-lg font-extrabold text-white">
                {t(lang, 'Your Activation History', 'Votre Historique d’Activations')}
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[rgba(110,119,135,0.2)] bg-[#0D1017]/60 text-xs font-semibold text-[#9BA3B0]">
                    <th className="py-3 px-6">Date</th>
                    <th className="py-3 px-4">{t(lang, 'MAC Address', 'Adresse MAC')}</th>
                    <th className="py-3 px-4">{t(lang, 'Plan', 'Formule')}</th>
                    <th className="py-3 px-4">{t(lang, 'Credits', 'Crédits')}</th>
                    <th className="py-3 px-4">Note</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[rgba(110,119,135,0.16)] text-xs">
                  {visibleActivations.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-8 px-6 text-center text-[#9BA3B0]">
                        {t(
                          lang,
                          'No activations recorded for your reseller account yet.',
                          'Aucune activation enregistrée pour votre compte revendeur.'
                        )}
                      </td>
                    </tr>
                  ) : (
                    visibleActivations.map((act) => (
                      <tr key={act.id} className="hover:bg-[#222938]/55 transition-colors">
                        <td className="py-3 px-6 font-mono text-[#9BA3B0] tabular-nums">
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
                          <span className="text-[#F8DF8C] font-bold">-{act.creditsUsed} cr.</span>
                        </td>
                        <td className="py-3 px-4 text-[#D0D6E0]">{act.note || '—'}</td>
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

import React, { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  ArrowRightLeft,
  Ban,
  Check,
  Coins,
  Crown,
  History,
  Infinity as InfinityIcon,
  KeyRound,
  ListVideo,
  LogIn,
  LogOut,
  MessageCircle,
  PlusCircle,
  Search,
  Send,
  ShieldCheck,
  Trash2,
  Zap,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEFAULT_PORTAL_SETTINGS,
  DEMO_MAC,
  DEMO_RESELLER_KEY,
  DEMO_RESELLER_MAC,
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

interface ActivationResellerPortalProps {
  lang?: WebLanguage;
  authUser: User | null;
  reseller: ResellerProfile;
  devices: DiamondDevice[];
  activations: ActivationRecord[];
  portalSettings?: PortalSettings;
  initialMac?: string;
  initialKey?: string;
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
  authUser,
  reseller,
  devices,
  activations,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  initialMac = '',
  initialKey = '',
  onActivateMac,
  onDeleteDevice,
  onRechargeAdminCredits,
  onNavigate,
  onOpenDevicePlaylists,
}) => {
  const [viewMode, setViewMode] = useState<'activate' | 'reseller'>(
    initialMac ? 'activate' : 'reseller'
  );
  const [targetMac, setTargetMac] = useState(initialMac || DEMO_MAC);
  const [targetKey, setTargetKey] = useState(initialKey);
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
    savedSession?.macAddress || DEMO_RESELLER_MAC
  );
  const [resellerLoginKey, setResellerLoginKey] = useState(
    savedSession?.deviceKey || DEMO_RESELLER_KEY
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

  const isAdmin = Boolean(
    authUser &&
      (reseller.role === 'admin' ||
        authUser.email?.toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase())
  );

  const isBlocked = Boolean(
    (activeTerminal && activeTerminal.isBlocked) || (authUser && !isAdmin && reseller.isBlocked)
  );
  const blockedReasonText =
    (activeTerminal?.isBlocked ? activeTerminal.blockedReason : reseller.blockedReason) || '';

  const effectiveCredits = activeTerminal ? activeTerminal.credits : reseller.credits;

  /**
   * STRICT RESELLER VS. ADMIN MAC VISIBILITY:
   * - Administrator: sees ALL MAC addresses (those activated by Admin AND those activated by Resellers).
   * - Reseller: sees ONLY the MAC addresses that were activated by that reseller!
   */
  const visibleDevices = useMemo<DiamondDevice[]>(() => {
    void terminalDevicesVersion;
    const byId = new Map<string, DiamondDevice>();

    if (isAdmin) {
      for (const dev of devices) {
        byId.set(dev.id, dev);
      }
      for (const termDev of loadTerminalActivatedDevices()) {
        if (!byId.has(termDev.id)) {
          byId.set(termDev.id, termDev);
        }
      }
      return Array.from(byId.values());
    }

    // Reseller logged in via MAC + Device Key Terminal: ONLY devices activated by this terminal
    if (activeTerminal) {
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
          dev.resellerId === termSyncId &&
          (dev.licenseType === 'active_yearly' || dev.licenseType === 'active_lifetime')
        ) {
          byId.set(dev.id, dev);
        }
      }
      return Array.from(byId.values());
    }

    // Reseller logged in via Google account: ONLY devices activated by this reseller UID
    if (authUser) {
      return devices.filter(
        (dev) =>
          dev.resellerId === authUser.uid &&
          (dev.licenseType === 'active_yearly' || dev.licenseType === 'active_lifetime')
      );
    }

    // Unauthenticated demo reseller: ONLY devices activated by the demo reseller
    return devices.filter(
      (dev) =>
        dev.resellerId === reseller.uid &&
        (dev.licenseType === 'active_yearly' || dev.licenseType === 'active_lifetime')
    );
  }, [isAdmin, activeTerminal, authUser, devices, reseller.uid, terminalDevicesVersion]);

  const visibleActivations = useMemo<ActivationRecord[]>(() => {
    void terminalDevicesVersion;
    if (isAdmin) {
      const allTermActs = loadTerminalActivations();
      const merged = [...allTermActs, ...activations];
      const byId = new Map<string, ActivationRecord>();
      for (const act of merged) {
        byId.set(act.id, act);
      }
      return Array.from(byId.values()).sort((a, b) =>
        (b.createdAt || '').localeCompare(a.createdAt || '')
      );
    }
    if (activeTerminal) {
      return loadTerminalActivations(activeTerminal.syncId);
    }
    if (authUser) {
      return activations.filter((a) => a.activatedByUid === authUser.uid);
    }
    return activations.filter((a) => a.activatedByUid === reseller.uid);
  }, [isAdmin, activeTerminal, authUser, activations, reseller.uid, terminalDevicesVersion]);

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

      if (activeTerminal && !isAdmin) {
        const res = await activateClientWithResellerTerminal({
          terminal: activeTerminal,
          targetMacAddress: macToUse,
          targetDeviceKey: effectiveKey || '',
          plan: planToUse,
        });
        setActiveTerminal(res.updatedTerminal);
        setTerminalDevicesVersion((v) => v + 1);
        setNote('');
        setStatusMessage({
          type: 'ok',
          text: t(
            lang,
            `Device ${res.activatedDevice.macAddress} activated (${planToUse === 'active_lifetime' ? 'Lifetime License' : '1-Year License'}) · -${res.creditsUsed} credit(s) · Remaining balance: ${res.updatedTerminal.credits} cr.`,
            `Appareil ${res.activatedDevice.macAddress} activé (${planToUse === 'active_lifetime' ? 'Licence À vie' : 'Licence 1 An'}) · -${res.creditsUsed} crédit(s) · Solde restant : ${res.updatedTerminal.credits} cr.`
          ),
        });
        return;
      }

      const result = await onActivateMac({
        macAddress: macToUse,
        deviceKey: effectiveKey,
        plan: planToUse,
        note: noteToUse,
      });
      setStatusMessage({ type: result.ok ? 'ok' : 'error', text: result.message });
      if (result.ok) setNote('');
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

  const getActivatedByLabel = (dev: DiamondDevice): string => {
    const rid = dev.resellerId || dev.ownerId || '';
    if (!rid || rid === 'device_self') {
      return t(lang, 'Self-Service / Trial', 'Client / Essai');
    }
    if (
      authUser &&
      rid === authUser.uid &&
      authUser.email?.toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase()
    ) {
      return t(lang, 'Administrator', 'Administrateur');
    }
    if (rid.includes('_')) {
      return `${t(lang, 'Reseller', 'Revendeur')} (${rid.split('_')[0]})`;
    }
    return t(lang, 'Reseller', 'Revendeur');
  };

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-8 sm:py-10 space-y-8 animate-fade-up">
      {/* Header & Mode Switcher */}
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-bold uppercase tracking-wider text-[#2563EB]">
            {t(
              lang,
              'Device Licenses · Reseller Workspace (MAC + Device Key Login)',
              'Licences Appareils · Espace Revendeurs (Login MAC + Device Key)'
            )}
          </div>
          <h1 className="text-2xl sm:text-4xl font-extrabold text-[#0F172A] tracking-tight font-['Outfit']">
            {t(lang, 'MAC Activation & Reseller Panel', 'Activation MAC & Panel Revendeur')}
          </h1>
          <p className="text-sm sm:text-base text-slate-600 max-w-2xl leading-relaxed">
            {t(
              lang,
              'Activate a 1-Year or Lifetime license in one click on any Diamond+ MAC address, or log in to your Reseller portal with your MAC Address and Device Key to sell credits.',
              'Activez une licence 1 An ou À vie (Lifetime) en un clic sur n’importe quelle adresse MAC Diamond+, ou connectez-vous à votre interface Revendeur avec votre Adresse MAC et Device Key pour vendre des crédits.'
            )}
          </p>
        </div>

        {/* Functional Segmented Control */}
        <div className="inline-flex items-center p-1.5 bg-[#F8FAFC] border border-slate-200 rounded-xl shrink-0 shadow-xs w-full sm:w-auto">
          <button
            type="button"
            onClick={() => setViewMode('activate')}
            className={`flex-1 sm:flex-initial px-4 py-2.5 text-xs sm:text-sm font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              viewMode === 'activate'
                ? 'bg-[#2563EB] text-white shadow-xs'
                : 'text-slate-600 hover:text-[#0F172A]'
            }`}
          >
            {t(lang, 'Activate Client MAC', 'Activer ma MAC Client')}
          </button>
          <button
            type="button"
            onClick={() => setViewMode('reseller')}
            className={`flex-1 sm:flex-initial px-4 py-2.5 text-xs sm:text-sm font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              viewMode === 'reseller'
                ? 'bg-[#2563EB] text-white shadow-xs'
                : 'text-slate-600 hover:text-[#0F172A]'
            }`}
          >
            {t(lang, 'Reseller Login (MAC + Key)', 'Login Revendeur (MAC + Key)')}
          </button>
        </div>
      </div>

      {/* ================================================================= */}
      {/* RESELLER MAC + DEVICE KEY LOGIN INTERFACE                         */}
      {/* ================================================================= */}
      <div className="rounded-2xl bg-white border-2 border-blue-200 shadow-sm p-5 sm:p-8 space-y-6 glow-card">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 border-b border-slate-200 pb-5">
          <div className="space-y-1">
            <div className="inline-flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#2563EB]">
              <KeyRound className="w-4 h-4" />
              {t(
                lang,
                'Official Reseller Portal · MAC Address & Device Key Authentication',
                'Espace Revendeur Officiel · Authentification par Adresse MAC & Device Key'
              )}
            </div>
            <h2 className="text-lg sm:text-2xl font-extrabold text-[#0F172A] font-['Outfit']">
              {activeTerminal
                ? `${t(lang, 'Connected Reseller Terminal:', 'Terminal Revendeur Connecté :')} ${activeTerminal.displayName}`
                : t(
                    lang,
                    'Reseller Login (MAC Address + Device Key)',
                    'Connexion Revendeur (Adresse MAC + Device Key)'
                  )}
            </h2>
            <p className="text-sm text-slate-600">
              {activeTerminal
                ? t(
                    lang,
                    'Your reseller terminal is synced in real time with Firestore. You can activate client MACs and sell/transfer credits.',
                    'Votre terminal revendeur est synchronisé en temps réel avec Firestore. Vous pouvez activer des clients et vendre/transférer des crédits.'
                  )
                : t(
                    lang,
                    'Enter your reseller MAC Address and 6-digit Device Key assigned by the administrator to access your credits and sell licenses.',
                    'Entrez votre Adresse MAC revendeur et votre Device Key à 6 chiffres attribuées par l’administrateur pour accéder à vos crédits et vendre des licences.'
                  )}
            </p>
          </div>

          {activeTerminal ? (
            <div className="flex flex-wrap items-center gap-3 shrink-0">
              <div className="px-4 py-2.5 rounded-xl bg-blue-50 border border-blue-200 text-right">
                <div className="text-xs font-semibold text-slate-600">
                  {t(lang, 'Reseller Terminal Balance', 'Solde Terminal Revendeur')}
                </div>
                <div className="text-xl font-extrabold font-mono text-[#2563EB] tabular-nums">
                  {activeTerminal.credits} {t(lang, 'credits', 'crédits')}
                </div>
              </div>
              <button
                type="button"
                onClick={handleResellerMacLogout}
                className="inline-flex items-center gap-2 px-4 py-2.5 bg-slate-100 hover:bg-slate-200 text-slate-800 text-sm font-bold rounded-xl transition-colors cursor-pointer"
              >
                <LogOut className="w-4 h-4" />
                {t(lang, 'Logout', 'Déconnexion')}
              </button>
            </div>
          ) : (
            <div className="flex flex-wrap items-center gap-2.5 shrink-0">
              <button
                type="button"
                onClick={() => {
                  setResellerLoginMac(DEMO_RESELLER_MAC);
                  setResellerLoginKey(DEMO_RESELLER_KEY);
                }}
                className="px-3.5 py-2 bg-slate-100 hover:bg-slate-200 border border-slate-200 text-slate-700 text-xs font-bold rounded-xl transition-colors cursor-pointer"
              >
                {t(lang, 'Fill Demo', 'Remplir Démo')} ({DEMO_RESELLER_MAC} / {DEMO_RESELLER_KEY})
              </button>
              {isAdmin && (
                <button
                  type="button"
                  onClick={() => onNavigate('admin')}
                  className="inline-flex items-center gap-1.5 px-4 py-2 bg-[#0F172A] hover:bg-slate-800 text-white text-xs font-bold rounded-xl transition-colors cursor-pointer"
                >
                  <ShieldCheck className="w-4 h-4 text-blue-400" />
                  {t(lang, 'Admin Panel', 'Panel Admin')}
                </button>
              )}
            </div>
          )}
        </div>

        {!activeTerminal ? (
          <form onSubmit={handleResellerMacLogin} className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
            <div className="md:col-span-5 space-y-1.5">
              <label className="text-sm font-bold text-[#0F172A]">
                {t(lang, 'Reseller MAC Address', 'Adresse MAC Revendeur')}
              </label>
              <input
                type="text"
                required
                maxLength={17}
                value={resellerLoginMac}
                onChange={(e) => setResellerLoginMac(formatMacInput(e.target.value))}
                placeholder="00:1A:79:55:66:77"
                className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-base font-mono font-bold text-[#0F172A] tabular-nums"
              />
            </div>

            <div className="md:col-span-4 space-y-1.5">
              <label className="text-sm font-bold text-[#0F172A]">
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
                placeholder="654321"
                className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-base font-mono font-bold tracking-widest text-[#0F172A] tabular-nums"
              />
            </div>

            <div className="md:col-span-3">
              <button
                type="submit"
                disabled={terminalLoading}
                className="w-full py-3.5 px-5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-sm font-bold rounded-xl transition-colors inline-flex items-center justify-center gap-2 cursor-pointer shadow-xs"
              >
                <LogIn className="w-4 h-4" />
                {terminalLoading
                  ? t(lang, 'Connecting...', 'Connexion...')
                  : t(lang, 'Reseller Login', 'Connexion Revendeur')}
              </button>
            </div>
          </form>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
            {/* Connected Reseller Identity Card */}
            <div className="lg:col-span-4 rounded-xl bg-[#F8FAFC] border border-slate-200 p-5 space-y-3">
              <div className="text-xs font-bold uppercase tracking-wider text-slate-500">
                {t(lang, 'Active Reseller Credentials', 'Identifiants Revendeur Actifs')}
              </div>
              <div className="space-y-2 text-sm">
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">{t(lang, 'Store:', 'Boutique :')}</span>
                  <span className="font-bold text-[#0F172A]">{activeTerminal.displayName}</span>
                </div>
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">{t(lang, 'MAC Address:', 'Adresse MAC :')}</span>
                  <span className="font-mono font-bold text-[#0F172A] tabular-nums">
                    {activeTerminal.macAddress}
                  </span>
                </div>
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">Device Key :</span>
                  <span className="font-mono font-bold text-[#2563EB] tabular-nums">
                    {activeTerminal.deviceKey}
                  </span>
                </div>
                <div className="flex items-center justify-between pt-2 border-t border-slate-200">
                  <span className="text-slate-600">{t(lang, 'Status:', 'Statut :')}</span>
                  <span
                    className={`font-bold ${
                      activeTerminal.isBlocked ? 'text-red-600' : 'text-emerald-600'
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
              className="lg:col-span-8 rounded-xl bg-[#F8FAFC] border border-slate-200 p-5 space-y-4"
            >
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <ArrowRightLeft className="w-4 h-4 text-[#2563EB]" />
                  <h3 className="text-base font-extrabold text-[#0F172A] font-['Outfit']">
                    {t(
                      lang,
                      'Sell / Transfer Credits to a Sub-Reseller (by MAC + Device Key)',
                      'Vendre / Transférer des Crédits à un Sous-Revendeur (par MAC + Device Key)'
                    )}
                  </h3>
                </div>
                <span className="text-xs font-semibold text-slate-500">
                  {t(
                    lang,
                    `Deducted immediately from your ${activeTerminal.credits} credits`,
                    `Débité instantanément de vos ${activeTerminal.credits} crédits`
                  )}
                </span>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-12 gap-3 items-end">
                <div className="sm:col-span-4 space-y-1">
                  <label className="text-xs font-bold text-slate-700">
                    {t(lang, 'Recipient Reseller MAC', 'MAC du Revendeur Bénéficiaire')}
                  </label>
                  <input
                    type="text"
                    required
                    maxLength={17}
                    value={recipientMac}
                    onChange={(e) => setRecipientMac(formatMacInput(e.target.value))}
                    placeholder="00:1A:79:XX:XX:XX"
                    className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                  />
                </div>

                <div className="sm:col-span-3 space-y-1">
                  <label className="text-xs font-bold text-slate-700">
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
                    className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                  />
                </div>

                <div className="sm:col-span-2 space-y-1">
                  <label className="text-xs font-bold text-slate-700">
                    {t(lang, 'Credits', 'Crédits')}
                  </label>
                  <input
                    type="number"
                    min={1}
                    max={Math.max(1, activeTerminal.credits)}
                    required
                    value={creditsToSell}
                    onChange={(e) => setCreditsToSell(e.target.value)}
                    className="w-full px-3 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                  />
                </div>

                <div className="sm:col-span-3">
                  <button
                    type="submit"
                    disabled={sellingCredits || activeTerminal.isBlocked || activeTerminal.credits < 1}
                    className="w-full py-2.5 px-4 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-bold rounded-lg transition-colors inline-flex items-center justify-center gap-1.5 cursor-pointer"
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
                  className="w-full px-3.5 py-2 rounded-lg bg-white border border-slate-200 focus:border-[#2563EB] focus:outline-none text-xs text-[#0F172A]"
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
                  className="w-full px-3.5 py-2 rounded-lg bg-white border border-slate-200 focus:border-[#2563EB] focus:outline-none text-xs text-[#0F172A]"
                />
              </div>
            </form>
          </div>
        )}
      </div>

      {/* Blocked Reseller Lockout Banner */}
      {isBlocked && (
        <div
          role="alert"
          className="rounded-2xl bg-red-50 border-2 border-red-300 p-6 flex flex-col md:flex-row md:items-center justify-between gap-4"
        >
          <div className="flex items-start gap-3.5">
            <Ban className="w-6 h-6 text-red-600 shrink-0 mt-0.5" />
            <div className="space-y-1">
              <h2 className="text-base font-extrabold text-red-900">
                {t(
                  lang,
                  'Reseller account temporarily blocked',
                  'Compte revendeur temporairement bloqué'
                )}
              </h2>
              <p className="text-sm text-red-800 leading-relaxed max-w-2xl">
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
            className="px-4 py-2.5 bg-red-600 hover:bg-red-700 text-white text-xs font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            {t(lang, 'Contact Administrator', 'Contacter l’Administrateur')}
          </button>
        </div>
      )}

      {statusMessage && (
        <div
          className={`rounded-xl px-5 py-4 text-sm font-medium border flex items-center gap-2.5 ${
            statusMessage.type === 'ok'
              ? 'bg-emerald-50 border-emerald-300 text-emerald-900'
              : 'bg-red-50 border-red-300 text-red-900'
          }`}
        >
          <Check className="w-4 h-4 shrink-0" />
          <span>{statusMessage.text}</span>
        </div>
      )}

      {viewMode === 'activate' ? (
        /* ================================================================= */
        /* END-USER SELF ACTIVATION VIEW                                     */
        /* ================================================================= */
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
          <div className="lg:col-span-7 space-y-6">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-6">
              <button
                type="button"
                onClick={() => setSelectedPlan('active_yearly')}
                className={`text-left rounded-2xl p-6 sm:p-7 border-2 transition-all space-y-4 cursor-pointer card-interactive ${
                  selectedPlan === 'active_yearly'
                    ? 'bg-blue-50/50 border-[#2563EB]'
                    : 'bg-white border-slate-200 hover:border-slate-300'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold uppercase tracking-wider text-[#2563EB]">
                    {t(lang, 'Standard 1-Year License', 'Licence Standard 1 An')}
                  </span>
                  <Zap className="w-5 h-5 text-[#2563EB]" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                      {portalSettings.priceYearlyMad}
                    </span>
                    <span className="text-sm font-mono font-bold text-[#2563EB] tabular-nums">
                      ({portalSettings.priceYearlyEur})
                    </span>
                  </div>
                  <div className="text-xs font-medium text-slate-500 mt-1">
                    {t(
                      lang,
                      'Valid for 365 days · 1 Reseller Credit',
                      'Validité 365 jours · 1 Crédit revendeur'
                    )}
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-slate-700 pt-3 border-t border-slate-200">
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
                className={`text-left rounded-2xl p-6 sm:p-7 border-2 transition-all space-y-4 cursor-pointer card-interactive ${
                  selectedPlan === 'active_lifetime'
                    ? 'bg-amber-50/50 border-amber-500'
                    : 'bg-white border-slate-200 hover:border-slate-300'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold uppercase tracking-wider text-amber-700">
                    {t(lang, 'Lifetime License', 'Licence À vie (Lifetime)')}
                  </span>
                  <Crown className="w-5 h-5 text-amber-600" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                      {portalSettings.priceLifetimeMad}
                    </span>
                    <span className="text-sm font-mono font-bold text-amber-700 tabular-nums">
                      ({portalSettings.priceLifetimeEur})
                    </span>
                  </div>
                  <div className="text-xs font-medium text-slate-500 mt-1">
                    {t(
                      lang,
                      'One-time payment · 2 Reseller Credits',
                      'Paiement unique · 2 Crédits revendeur'
                    )}
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-slate-700 pt-3 border-t border-slate-200">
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
                      `Priority updates (${portalSettings.appVersion})`,
                      `Priorité sur les nouvelles versions ${portalSettings.appVersion}`
                    )}
                  </li>
                </ul>
              </button>
            </div>
          </div>

          <div className="lg:col-span-5 rounded-2xl bg-white border border-slate-200 shadow-sm p-6 sm:p-7 space-y-5">
            <div className="space-y-1">
              <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#2563EB]">
                {t(lang, 'Direct Cloud Activation Terminal', 'Terminal d’Activation Cloud Directe')}
              </div>
              <h2 className="text-xl font-extrabold text-[#0F172A] font-['Outfit']">
                {t(
                  lang,
                  'Activate my device by MAC & Device Key',
                  'Activer mon appareil par MAC & Device Key'
                )}
              </h2>
            </div>

            <div className="space-y-2">
              <label className="text-sm font-bold text-[#0F172A]">
                {t(lang, 'Device MAC Address', 'Adresse MAC de l’appareil')}
              </label>
              <input
                type="text"
                value={targetMac}
                onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                placeholder="00:1A:79:XX:XX:XX"
                maxLength={17}
                className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-[#0F172A] font-mono font-bold tabular-nums"
              />
            </div>

            <div className="space-y-2">
              <label className="text-sm font-bold text-[#0F172A]">
                {t(
                  lang,
                  'Device Key (6 digits shown on Android TV app)',
                  'Device Key (6 chiffres affichés sur l’app Android TV)'
                )}
              </label>
              <input
                type="text"
                inputMode="numeric"
                maxLength={6}
                placeholder={matchedDevice?.deviceKey || 'Ex: 123456'}
                value={targetKey}
                onChange={(e) => setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-base font-mono font-bold tracking-widest text-[#0F172A] tabular-nums"
              />
            </div>

            <div className="space-y-2">
              <label className="text-sm font-bold text-[#0F172A]">
                {t(lang, 'Client reference / Note (optional)', 'Référence client / Note (optionnelle)')}
              </label>
              <input
                type="text"
                maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                placeholder={t(lang, 'Ex: Living Room Mi Box TV', 'Ex: Mi Box TV Salon')}
                value={note}
                onChange={(e) => setNote(e.target.value)}
                className="w-full px-4 py-2.5 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
              />
            </div>

            <button
              type="button"
              disabled={busy || isBlocked}
              onClick={() => handleActivateSubmit(targetMac, selectedPlan, note)}
              className={`w-full py-3.5 px-5 disabled:opacity-50 text-sm font-bold rounded-xl transition-colors cursor-pointer shadow-xs ${
                selectedPlan === 'active_lifetime'
                  ? 'bg-amber-500 hover:bg-amber-600 text-slate-950'
                  : 'bg-[#2563EB] hover:bg-[#1D4ED8] text-white'
              }`}
            >
              {busy
                ? t(lang, 'Cloud Activation in progress...', 'Activation Cloud en cours...')
                : isBlocked
                  ? t(lang, 'Reseller account blocked', 'Compte revendeur bloqué')
                  : selectedPlan === 'active_lifetime'
                    ? isAdmin
                      ? t(lang, 'Activate Lifetime License (Admin ∞)', 'Activer la licence À vie (Admin ∞)')
                      : activeTerminal || authUser
                        ? t(lang, 'Activate Lifetime License (2 credits)', 'Activer la licence À vie (2 crédits)')
                        : `${t(lang, 'Pay & Activate Lifetime', 'Payer & Activer À vie')} (${portalSettings.priceLifetimeMad} / ${portalSettings.priceLifetimeEur})`
                    : isAdmin
                      ? t(lang, 'Activate 1-Year License (Admin ∞)', 'Activer la licence 1 An (Admin ∞)')
                      : activeTerminal || authUser
                        ? t(lang, 'Activate 1-Year License (1 credit)', 'Activer la licence 1 An (1 crédit)')
                        : `${t(lang, 'Pay & Activate 1-Year', 'Payer & Activer 1 An')} (${portalSettings.priceYearlyMad} / ${portalSettings.priceYearlyEur})`}
            </button>
          </div>
        </div>
      ) : (
        /* ================================================================= */
        /* RESELLER & ADMIN PANEL                                            */
        /* ================================================================= */
        <div className="space-y-8">
          {/* KPI Strip */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>{t(lang, 'Credit Balance', 'Solde de crédits')}</span>
                {isAdmin ? (
                  <InfinityIcon className="w-4 h-4 text-[#2563EB]" />
                ) : (
                  <Coins className="w-4 h-4 text-[#2563EB]" />
                )}
              </div>
              <div className="flex items-end justify-between gap-2">
                {isAdmin ? (
                  <div className="text-2xl font-extrabold text-[#2563EB] font-mono tabular-nums flex items-center gap-1.5">
                    <span>∞</span>
                    <span className="text-sm font-sans font-bold text-[#0F172A]">
                      {t(lang, 'Unlimited', 'Illimité')}
                    </span>
                  </div>
                ) : (
                  <div className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                    {effectiveCredits}
                  </div>
                )}
                {!authUser && !activeTerminal ? (
                  <button
                    type="button"
                    onClick={() => onRechargeAdminCredits(10)}
                    className="inline-flex items-center gap-1 text-xs font-bold text-[#2563EB] hover:text-blue-800 cursor-pointer"
                  >
                    <PlusCircle className="w-3.5 h-3.5" />
                    +10 demo
                  </button>
                ) : !isAdmin ? (
                  <button
                    type="button"
                    onClick={() => onNavigate('contact')}
                    className="inline-flex items-center gap-1 text-xs font-bold text-[#2563EB] hover:text-blue-800 cursor-pointer"
                  >
                    <MessageCircle className="w-3.5 h-3.5" />
                    {t(lang, 'Buy credits', 'Acheter crédits')}
                  </button>
                ) : null}
              </div>
            </div>

            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>
                  {isAdmin
                    ? t(lang, 'All Activated / Registered MACs', 'Toutes les MAC (Admin + Revendeurs)')
                    : t(lang, 'MACs Activated by You', 'MAC activées par ce revendeur')}
                </span>
                <ShieldCheck className="w-4 h-4 text-[#2563EB]" />
              </div>
              <div className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                {visibleDevices.length}
              </div>
            </div>

            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>{t(lang, 'Active Licenses', 'Licences actives')}</span>
                <Crown className="w-4 h-4 text-emerald-600" />
              </div>
              <div className="text-3xl font-extrabold text-emerald-600 font-mono tabular-nums">
                {activeCount}
              </div>
            </div>

            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>{t(lang, 'Total Activations', 'Activations totales')}</span>
                <History className="w-4 h-4 text-[#2563EB]" />
              </div>
              <div className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                {visibleActivations.length}
              </div>
            </div>
          </div>

          {/* 1-Click Quick Activation Console */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-5 sm:p-7 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-xl font-extrabold text-[#0F172A] font-['Outfit']">
                {t(
                  lang,
                  '1-Click Client Quick Activation by MAC Address',
                  'Activation rapide Client par Adresse MAC (1 clic)'
                )}
              </h2>
              <span className="text-xs font-bold text-slate-500">
                {t(
                  lang,
                  `1 Year = 1 credit (${portalSettings.priceYearlyMad}) · Lifetime = 2 credits (${portalSettings.priceLifetimeMad})`,
                  `1 An = 1 crédit (${portalSettings.priceYearlyMad}) · À vie = 2 crédits (${portalSettings.priceLifetimeMad})`
                )}
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  {t(lang, 'Client MAC Address', 'Adresse MAC Client')}
                </label>
                <input
                  type="text"
                  value={targetMac}
                  onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  maxLength={17}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  {t(lang, 'Device Key (6 digits)', 'Device Key (6 chiffres)')}
                </label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={targetKey}
                  onChange={(e) => setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder={matchedDevice?.deviceKey || '688586'}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  {t(lang, 'Client Note (optional)', 'Note client (optionnelle)')}
                </label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder={t(lang, 'Ex: Client Martin — Mi Box TV', 'Ex: Client Martin — Mi Box TV')}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
                />
              </div>

              <div className="md:col-span-4 flex items-center gap-2.5">
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_yearly', note)}
                  className="flex-1 py-2.5 px-3 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  {isAdmin
                    ? t(lang, 'Activate 1 Year (∞)', 'Activer 1 An (∞)')
                    : t(lang, 'Activate 1 Year (1 cr.)', 'Activer 1 An (1 cr.)')}
                </button>
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_lifetime', note)}
                  className="flex-1 py-2.5 px-3 bg-amber-500 hover:bg-amber-600 disabled:opacity-50 text-slate-950 text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  {isAdmin
                    ? t(lang, 'Lifetime (∞)', 'À vie (∞)')
                    : t(lang, 'Lifetime (2 cr.)', 'À vie (2 cr.)')}
                </button>
              </div>
            </div>
          </div>

          {/* Devices & Users Management Table (with Delete option & Reseller-scoped MAC filtering) */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
            <div className="p-5 sm:p-6 border-b border-slate-200 flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div>
                <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                  {t(lang, 'Devices & Users', 'Appareils & Utilisateurs')} ({filteredDevices.length})
                </h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  {isAdmin
                    ? t(
                        lang,
                        'Administrator view: showing MAC addresses activated by Admin and by Resellers.',
                        'Vue Administrateur : affiche les adresses MAC activées par l’administrateur et par les revendeurs.'
                      )
                    : t(
                        lang,
                        'Reseller view: showing only the MAC addresses activated by your reseller account.',
                        'Vue Revendeur : affiche uniquement les adresses MAC activées par votre compte revendeur.'
                      )}
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative w-full sm:w-56">
                  <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder={t(lang, 'Search MAC, key...', 'Rechercher MAC, clé...')}
                    className="w-full pl-9 pr-3.5 py-2 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-xs text-[#0F172A]"
                  />
                </div>
                <div className="inline-flex flex-wrap items-center p-1 bg-[#F8FAFC] border border-slate-200 rounded-lg">
                  {(
                    [
                      ['all', t(lang, 'All', 'Tous')],
                      ...(isAdmin
                        ? ([['trial_7_days', `${t(lang, 'Trial', 'Essai')} ${portalSettings.trialDays}d`]] as const)
                        : []),
                      ['active_yearly', t(lang, '1 Year', '1 An')],
                      ['active_lifetime', t(lang, 'Lifetime', 'À vie')],
                    ] as const
                  ).map(([val, label]) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => setLicenseFilter(val)}
                      className={`px-2.5 py-1.5 text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer ${
                        licenseFilter === val
                          ? 'bg-[#2563EB] text-white'
                          : 'text-slate-600 hover:text-[#0F172A]'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-slate-200 bg-[#F8FAFC] text-xs font-bold text-slate-600">
                    <th className="py-3.5 px-6">{t(lang, 'MAC Address', 'Adresse MAC')}</th>
                    <th className="py-3.5 px-4">Device Key</th>
                    <th className="py-3.5 px-4">{t(lang, 'Platform', 'Plateforme')}</th>
                    <th className="py-3.5 px-4">{t(lang, 'License', 'Licence')}</th>
                    {isAdmin && (
                      <th className="py-3.5 px-4">{t(lang, 'Activated By', 'Activé par')}</th>
                    )}
                    <th className="py-3.5 px-4">{t(lang, 'Expiration', 'Expiration')}</th>
                    <th className="py-3.5 px-6 text-right">
                      {t(lang, 'Quick Actions', 'Actions rapides')}
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-sm">
                  {filteredDevices.length === 0 ? (
                    <tr>
                      <td
                        colSpan={isAdmin ? 7 : 6}
                        className="py-8 px-6 text-center text-sm text-slate-500"
                      >
                        {isAdmin
                          ? t(
                              lang,
                              'No devices match your search.',
                              'Aucun appareil ne correspond à votre recherche.'
                            )
                          : t(
                              lang,
                              'No MAC addresses activated by this reseller yet. Use the activation form above to activate a client MAC.',
                              'Aucune adresse MAC activée par ce revendeur pour le moment. Utilisez le formulaire ci-dessus pour activer une MAC client.'
                            )}
                      </td>
                    </tr>
                  ) : (
                    filteredDevices.map((dev) => (
                      <tr key={dev.id} className="hover:bg-slate-50 transition-colors">
                        <td className="py-3.5 px-6 font-mono text-[#0F172A] font-bold tabular-nums">
                          {dev.macAddress}
                        </td>
                        <td className="py-3.5 px-4 font-mono font-semibold text-slate-700 tabular-nums">
                          {dev.deviceKey}
                        </td>
                        <td className="py-3.5 px-4 text-xs font-medium text-slate-600">
                          {getPlatformLabel(dev.platform)}
                        </td>
                        <td className="py-3.5 px-4 text-xs font-bold">
                          <span
                            className={
                              dev.licenseType === 'active_lifetime' ||
                              dev.licenseType === 'active_yearly'
                                ? 'text-emerald-700'
                                : dev.licenseType === 'trial_7_days'
                                  ? 'text-amber-700'
                                  : 'text-red-600'
                            }
                          >
                            {getLicenseLabel(dev.licenseType)}
                          </span>
                        </td>
                        {isAdmin && (
                          <td className="py-3.5 px-4 text-xs font-semibold text-slate-700">
                            {getActivatedByLabel(dev)}
                          </td>
                        )}
                        <td className="py-3.5 px-4 text-xs font-mono text-slate-600 tabular-nums">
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
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-200 text-[#0F172A] text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer"
                            >
                              <ListVideo className="w-3.5 h-3.5 text-[#2563EB]" />
                              Playlists
                            </button>
                            {dev.licenseType === 'active_lifetime' ? (
                              <span className="text-xs font-bold text-emerald-700 px-1.5">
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
                                  className="px-2.5 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-40 text-white text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer"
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
                                  className="px-2.5 py-1.5 bg-amber-500 hover:bg-amber-600 disabled:opacity-40 text-slate-950 text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer"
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
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-red-50 hover:bg-red-100 border border-red-200 text-red-700 text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer"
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
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
            <div className="p-6 border-b border-slate-200">
              <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                {t(lang, 'Activation History', 'Historique des activations')}
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-slate-200 bg-[#F8FAFC] text-xs font-bold text-slate-600">
                    <th className="py-3 px-6">Date</th>
                    <th className="py-3 px-4">{t(lang, 'MAC Address', 'Adresse MAC')}</th>
                    <th className="py-3 px-4">{t(lang, 'Plan', 'Formule')}</th>
                    <th className="py-3 px-4">{t(lang, 'Credits', 'Crédits')}</th>
                    <th className="py-3 px-4">Note</th>
                    <th className="py-3 px-6 text-right">{t(lang, 'Operator', 'Opérateur')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-xs">
                  {visibleActivations.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-slate-500">
                        {t(
                          lang,
                          'No activations recorded yet.',
                          'Aucune activation enregistrée pour le moment.'
                        )}
                      </td>
                    </tr>
                  ) : (
                    visibleActivations.map((act) => (
                      <tr key={act.id} className="hover:bg-slate-50">
                        <td className="py-3 px-6 font-mono text-slate-600 tabular-nums">
                          {new Date(act.createdAt).toLocaleString(
                            lang === 'en' ? 'en-US' : 'fr-FR'
                          )}
                        </td>
                        <td className="py-3 px-4 font-mono text-[#0F172A] font-bold tabular-nums">
                          {act.macAddress}
                        </td>
                        <td className="py-3 px-4 text-emerald-700 font-bold">
                          {act.plan === 'active_lifetime'
                            ? t(lang, 'Lifetime', 'À vie (Lifetime)')
                            : t(lang, '1 Year', '1 An')}
                        </td>
                        <td className="py-3 px-4 font-mono tabular-nums">
                          {act.creditsUsed === 0 ? (
                            <span className="text-emerald-700 font-bold">Admin (∞)</span>
                          ) : (
                            <span className="text-[#0F172A] font-bold">-{act.creditsUsed} cr.</span>
                          )}
                        </td>
                        <td className="py-3 px-4 text-slate-700">{act.note || '—'}</td>
                        <td className="py-3 px-6 text-right font-mono text-slate-600">
                          {act.activatedByEmail}
                        </td>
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

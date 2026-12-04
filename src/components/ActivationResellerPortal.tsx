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
  loginResellerByMacAndKey,
  subscribeResellerTerminalLive,
  transferCreditsWithResellerTerminal,
} from '../lib/diamondService';

interface ActivationResellerPortalProps {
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
  onRechargeAdminCredits: (amount: number) => Promise<void>;
  onNavigate: (section: AppSection) => void;
  onOpenDevicePlaylists: (mac: string, key: string) => Promise<void>;
}

export const ActivationResellerPortal: React.FC<ActivationResellerPortalProps> = ({
  authUser,
  reseller,
  devices,
  activations,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  initialMac = '',
  initialKey = '',
  onSignInGoogle,
  onActivateMac,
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

  const matchedDevice = useMemo(() => {
    const clean = targetMac.trim().toUpperCase();
    return devices.find((d) => d.macAddress.toUpperCase() === clean) || null;
  }, [devices, targetMac]);

  const filteredDevices = useMemo(() => {
    return devices.filter((dev) => {
      const matchesFilter = licenseFilter === 'all' || dev.licenseType === licenseFilter;
      const q = searchQuery.trim().toLowerCase();
      const matchesQuery =
        !q ||
        dev.macAddress.toLowerCase().includes(q) ||
        dev.deviceKey.includes(q) ||
        getPlatformLabel(dev.platform).toLowerCase().includes(q);
      return matchesFilter && matchesQuery;
    });
  }, [devices, licenseFilter, searchQuery]);

  const activeCount = useMemo(
    () =>
      devices.filter(
        (d) => d.licenseType === 'active_yearly' || d.licenseType === 'active_lifetime'
      ).length,
    [devices]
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
        text: `Connecté au terminal revendeur ${term.displayName} (${term.macAddress} / Clé ${term.deviceKey}) · Solde : ${term.credits} crédits.`,
      });
    } catch (err) {
      setStatusMessage({
        type: 'error',
        text: err instanceof Error ? err.message : 'Erreur de connexion au terminal revendeur.',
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
      text: 'Session revendeur (MAC + Device Key) déconnectée.',
    });
  };

  const handleSellCreditsToReseller = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatusMessage(null);
    if (!activeTerminal) {
      setStatusMessage({
        type: 'error',
        text: 'Connectez-vous d’abord avec votre Adresse MAC et Device Key revendeur.',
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
        text: `${amount} crédit(s) vendus à ${res.recipientName} (Nouveau solde bénéficiaire : ${res.newRecipientBalance} cr. · Votre solde : ${res.updatedSender.credits} cr.).`,
      });
    } catch (err) {
      setStatusMessage({
        type: 'error',
        text: err instanceof Error ? err.message : 'Erreur lors du transfert de crédits.',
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
        text: `Votre compte revendeur est bloqué${blockedReasonText ? ` (${blockedReasonText})` : ''}. Contactez l’administrateur pour débloquer votre accès.`,
      });
      return;
    }
    if (!isValidMac(macToUse)) {
      setStatusMessage({
        type: 'error',
        text: 'Adresse MAC invalide. Format attendu : XX:XX:XX:XX:XX:XX',
      });
      return;
    }

    setBusy(true);
    try {
      const effectiveKey = keyToUse ?? (targetKey.trim() || matchedDevice?.deviceKey);

      // If logged in via Reseller MAC + Device Key (and not Admin), debit the Reseller Terminal directly
      if (activeTerminal && !isAdmin) {
        const res = await activateClientWithResellerTerminal({
          terminal: activeTerminal,
          targetMacAddress: macToUse,
          targetDeviceKey: effectiveKey || '',
          plan: planToUse,
        });
        setActiveTerminal(res.updatedTerminal);
        setNote('');
        setStatusMessage({
          type: 'ok',
          text: `Appareil ${res.activatedDevice.macAddress} activé (${planToUse === 'active_lifetime' ? 'Licence À vie' : 'Licence 1 An'}) · -${res.creditsUsed} crédit(s) · Solde restant : ${res.updatedTerminal.credits} cr.`,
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
        text: err instanceof Error ? err.message : 'Erreur lors de l’activation.',
      });
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-8">
      {/* Header & Mode Switcher */}
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-bold uppercase tracking-wider text-[#2563EB]">
            Licences Appareils · Espace Revendeurs (Login MAC + Device Key)
          </div>
          <h1 className="text-3xl sm:text-4xl font-extrabold text-[#0F172A] tracking-tight font-['Outfit']">
            Activation MAC &amp; Panel Revendeur
          </h1>
          <p className="text-base text-slate-600 max-w-2xl leading-relaxed">
            Activez une licence 1 An ou À vie (Lifetime) en un clic sur n’importe quelle adresse
            MAC Diamond+, ou connectez-vous à votre interface Revendeur avec votre Adresse MAC et
            Device Key pour vendre des crédits.
          </p>
        </div>

        {/* Functional Segmented Control */}
        <div className="inline-flex items-center p-1.5 bg-[#F8FAFC] border border-slate-200 rounded-xl shrink-0 shadow-xs">
          <button
            type="button"
            onClick={() => setViewMode('activate')}
            className={`px-4 py-2.5 text-sm font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              viewMode === 'activate'
                ? 'bg-[#2563EB] text-white shadow-xs'
                : 'text-slate-600 hover:text-[#0F172A]'
            }`}
          >
            Activer ma MAC Client
          </button>
          <button
            type="button"
            onClick={() => setViewMode('reseller')}
            className={`px-4 py-2.5 text-sm font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              viewMode === 'reseller'
                ? 'bg-[#2563EB] text-white shadow-xs'
                : 'text-slate-600 hover:text-[#0F172A]'
            }`}
          >
            Login Revendeur (MAC + Key)
          </button>
        </div>
      </div>

      {/* ================================================================= */}
      {/* RESELLER MAC + DEVICE KEY LOGIN INTERFACE                         */}
      {/* ================================================================= */}
      <div className="rounded-2xl bg-white border-2 border-blue-200 shadow-sm p-6 sm:p-8 space-y-6">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 border-b border-slate-200 pb-5">
          <div className="space-y-1">
            <div className="inline-flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#2563EB]">
              <KeyRound className="w-4 h-4" />
              Espace Revendeur Officiel · Authentification par Adresse MAC &amp; Device Key
            </div>
            <h2 className="text-xl sm:text-2xl font-extrabold text-[#0F172A] font-['Outfit']">
              {activeTerminal
                ? `Terminal Revendeur Connecté : ${activeTerminal.displayName}`
                : 'Connexion Revendeur (Adresse MAC + Device Key)'}
            </h2>
            <p className="text-sm text-slate-600">
              {activeTerminal
                ? 'Votre terminal revendeur est synchronisé en temps réel avec Firestore. Vous pouvez activer des clients et vendre/transférer des crédits.'
                : 'Entrez votre Adresse MAC revendeur et votre Device Key à 6 chiffres attribuées par l’administrateur pour accéder à vos crédits et vendre des licences.'}
            </p>
          </div>

          {activeTerminal ? (
            <div className="flex flex-wrap items-center gap-3 shrink-0">
              <div className="px-4 py-2.5 rounded-xl bg-blue-50 border border-blue-200 text-right">
                <div className="text-xs font-semibold text-slate-600">Solde Terminal Revendeur</div>
                <div className="text-xl font-extrabold font-mono text-[#2563EB] tabular-nums">
                  {activeTerminal.credits} crédits
                </div>
              </div>
              <button
                type="button"
                onClick={handleResellerMacLogout}
                className="inline-flex items-center gap-2 px-4 py-2.5 bg-slate-100 hover:bg-slate-200 text-slate-800 text-sm font-bold rounded-xl transition-colors cursor-pointer"
              >
                <LogOut className="w-4 h-4" />
                Déconnexion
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
                Remplir Démo ({DEMO_RESELLER_MAC} / {DEMO_RESELLER_KEY})
              </button>
              {isAdmin && (
                <button
                  type="button"
                  onClick={() => onNavigate('admin')}
                  className="inline-flex items-center gap-1.5 px-4 py-2 bg-[#0F172A] hover:bg-slate-800 text-white text-xs font-bold rounded-xl transition-colors cursor-pointer"
                >
                  <ShieldCheck className="w-4 h-4 text-blue-400" />
                  Panel Admin
                </button>
              )}
            </div>
          )}
        </div>

        {!activeTerminal ? (
          <form onSubmit={handleResellerMacLogin} className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
            <div className="md:col-span-5 space-y-1.5">
              <label className="text-sm font-bold text-[#0F172A]">
                Adresse MAC Revendeur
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
                Device Key Revendeur (6 chiffres)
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
                {terminalLoading ? 'Connexion...' : 'Connexion Revendeur'}
              </button>
            </div>
          </form>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
            {/* Connected Reseller Identity Card */}
            <div className="lg:col-span-4 rounded-xl bg-[#F8FAFC] border border-slate-200 p-5 space-y-3">
              <div className="text-xs font-bold uppercase tracking-wider text-slate-500">
                Identifiants Revendeur Actifs
              </div>
              <div className="space-y-2 text-sm">
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">Boutique :</span>
                  <span className="font-bold text-[#0F172A]">{activeTerminal.displayName}</span>
                </div>
                <div className="flex items-center justify-between">
                  <span className="text-slate-600">Adresse MAC :</span>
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
                  <span className="text-slate-600">Statut :</span>
                  <span
                    className={`font-bold ${
                      activeTerminal.isBlocked ? 'text-red-600' : 'text-emerald-600'
                    }`}
                  >
                    {activeTerminal.isBlocked ? 'Bloqué' : 'Actif & Autorisé'}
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
                    Vendre / Transférer des Crédits à un Sous-Revendeur (par MAC + Device Key)
                  </h3>
                </div>
                <span className="text-xs font-semibold text-slate-500">
                  Débité instantanément de vos {activeTerminal.credits} crédits
                </span>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-12 gap-3 items-end">
                <div className="sm:col-span-4 space-y-1">
                  <label className="text-xs font-bold text-slate-700">
                    MAC du Revendeur Bénéficiaire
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
                    Device Key (6 chiffres)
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
                  <label className="text-xs font-bold text-slate-700">Crédits</label>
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
                    {sellingCredits ? 'Envoi...' : 'Vendre les crédits'}
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={recipientName}
                  onChange={(e) => setRecipientName(e.target.value)}
                  placeholder="Nom de la boutique bénéficiaire (optionnel)"
                  className="w-full px-3.5 py-2 rounded-lg bg-white border border-slate-200 focus:border-[#2563EB] focus:outline-none text-xs text-[#0F172A]"
                />
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={transferNote}
                  onChange={(e) => setTransferNote(e.target.value)}
                  placeholder="Note de vente (ex: Pack 10 crédits payé Cash)"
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
                Compte revendeur temporairement bloqué
              </h2>
              <p className="text-sm text-red-800 leading-relaxed max-w-2xl">
                Les nouvelles activations MAC et ventes de crédits sont suspendues pour ce compte.
                {blockedReasonText
                  ? ` Motif indiqué par l’administrateur : « ${blockedReasonText} ».`
                  : ''}{' '}
                Contactez l’administrateur pour régulariser votre solde et réactiver immédiatement
                votre accès.
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('contact')}
            className="px-4 py-2.5 bg-red-600 hover:bg-red-700 text-white text-xs font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            Contacter l’Administrateur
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
                className={`text-left rounded-2xl p-7 border-2 transition-all space-y-4 cursor-pointer shadow-xs ${
                  selectedPlan === 'active_yearly'
                    ? 'bg-blue-50/50 border-[#2563EB]'
                    : 'bg-white border-slate-200 hover:border-slate-300'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold uppercase tracking-wider text-[#2563EB]">
                    Licence Standard 1 An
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
                    Validité 365 jours · 1 Crédit revendeur
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-slate-700 pt-3 border-t border-slate-200">
                  <li>· Déblocage immédiat après l’essai gratuit de {portalSettings.trialDays} jours</li>
                  <li>· Playlists M3U &amp; Xtream Codes synchronisées</li>
                  <li>· Adresse MAC &amp; Device Key conservées à vie</li>
                </ul>
              </button>

              <button
                type="button"
                onClick={() => setSelectedPlan('active_lifetime')}
                className={`text-left rounded-2xl p-7 border-2 transition-all space-y-4 cursor-pointer shadow-xs ${
                  selectedPlan === 'active_lifetime'
                    ? 'bg-amber-50/50 border-amber-500'
                    : 'bg-white border-slate-200 hover:border-slate-300'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono font-bold uppercase tracking-wider text-amber-700">
                    Licence À vie (Lifetime)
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
                    Paiement unique · 2 Crédits revendeur
                  </div>
                </div>
                <ul className="space-y-2 text-sm text-slate-700 pt-3 border-t border-slate-200">
                  <li>· Activation permanente sans aucun renouvellement</li>
                  <li>· Conservation MAC, Clé &amp; Playlists après réinstallation</li>
                  <li>· Priorité sur les nouvelles versions {portalSettings.appVersion}</li>
                </ul>
              </button>
            </div>

            <div className="rounded-2xl bg-[#F8FAFC] border border-slate-200 p-6 space-y-3">
              <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#2563EB]">
                COMMENT ACTIVER VOTRE TV APRÈS LES {portalSettings.trialDays} JOURS D’ESSAI ?
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-sm text-slate-700">
                <div>
                  <span className="font-mono text-[#0F172A] font-bold">01.</span> Relevez l’Adresse
                  MAC et la Device Key à 6 chiffres affichées sur l’écran d’accueil de votre TV.
                </div>
                <div>
                  <span className="font-mono text-[#0F172A] font-bold">02.</span> Choisissez votre
                  formule (1 An ou À vie) et validez l’activation ci-contre.
                </div>
                <div>
                  <span className="font-mono text-[#0F172A] font-bold">03.</span> Cliquez sur «
                  Vérifier l’activation » sur votre téléviseur : l’application se débloque
                  instantanément.
                </div>
              </div>
            </div>
          </div>

          <div className="lg:col-span-5 rounded-2xl bg-white border border-slate-200 shadow-sm p-7 space-y-5">
            <div className="space-y-1">
              <div className="text-xs font-mono font-bold uppercase tracking-wider text-[#2563EB]">
                Terminal d’Activation Cloud Directe
              </div>
              <h2 className="text-xl font-extrabold text-[#0F172A] font-['Outfit']">
                Activer mon appareil par MAC &amp; Device Key
              </h2>
            </div>

            <div className="space-y-2">
              <label className="text-sm font-bold text-[#0F172A]">Adresse MAC de l’appareil</label>
              <input
                type="text"
                value={targetMac}
                onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                placeholder="00:1A:79:XX:XX:XX"
                maxLength={17}
                className="w-full px-4 py-3 rounded-xl bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-[#0F172A] font-mono font-bold tabular-nums"
              />
              {matchedDevice && (
                <div className="text-xs text-slate-600">
                  Appareil détecté : {getPlatformLabel(matchedDevice.platform)} · Statut actuel :{' '}
                  <span className="text-[#0F172A] font-bold">
                    {getLicenseLabel(matchedDevice.licenseType)}
                  </span>
                </div>
              )}
            </div>

            <div className="space-y-2">
              <label className="text-sm font-bold text-[#0F172A]">
                Device Key (6 chiffres affichés sur l’app Android TV)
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
                Référence client / Note (optionnelle)
              </label>
              <input
                type="text"
                maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                placeholder="Ex: Mi Box TV Salon"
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
                ? 'Activation Cloud en cours...'
                : isBlocked
                  ? 'Compte revendeur bloqué'
                  : selectedPlan === 'active_lifetime'
                    ? isAdmin
                      ? 'Activer la licence À vie (Admin ∞)'
                      : activeTerminal || authUser
                        ? 'Activer la licence À vie (2 crédits)'
                        : `Payer & Activer À vie (${portalSettings.priceLifetimeMad} / ${portalSettings.priceLifetimeEur})`
                    : isAdmin
                      ? 'Activer la licence 1 An (Admin ∞)'
                      : activeTerminal || authUser
                        ? 'Activer la licence 1 An (1 crédit)'
                        : `Payer & Activer 1 An (${portalSettings.priceYearlyMad} / ${portalSettings.priceYearlyEur})`}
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
            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>Solde de crédits</span>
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
                    <span className="text-sm font-sans font-bold text-[#0F172A]">Illimité</span>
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
                    +10 démo
                  </button>
                ) : !isAdmin ? (
                  <button
                    type="button"
                    onClick={() => onNavigate('contact')}
                    className="inline-flex items-center gap-1 text-xs font-bold text-[#2563EB] hover:text-blue-800 cursor-pointer"
                  >
                    <MessageCircle className="w-3.5 h-3.5" />
                    Acheter crédits
                  </button>
                ) : null}
              </div>
            </div>

            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>Appareils enregistrés</span>
                <ShieldCheck className="w-4 h-4 text-[#2563EB]" />
              </div>
              <div className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                {devices.length}
              </div>
            </div>

            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>Licences actives</span>
                <Crown className="w-4 h-4 text-emerald-600" />
              </div>
              <div className="text-3xl font-extrabold text-emerald-600 font-mono tabular-nums">
                {activeCount}
              </div>
            </div>

            <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2">
              <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
                <span>Activations totales</span>
                <History className="w-4 h-4 text-[#2563EB]" />
              </div>
              <div className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
                {activations.length}
              </div>
            </div>
          </div>

          {/* 1-Click Quick Activation Console */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 sm:p-7 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-xl font-extrabold text-[#0F172A] font-['Outfit']">
                Activation rapide Client par Adresse MAC (1 clic)
              </h2>
              <span className="text-xs font-bold text-slate-500">
                1 An = 1 crédit ({portalSettings.priceYearlyMad}) · À vie = 2 crédits (
                {portalSettings.priceLifetimeMad})
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Adresse MAC Client</label>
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
                <label className="text-xs font-bold text-slate-700">Device Key (6 chiffres)</label>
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
                <label className="text-xs font-bold text-slate-700">Note client (optionnelle)</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Ex: Client Martin — Mi Box TV"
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
                  {isAdmin ? 'Activer 1 An (∞)' : 'Activer 1 An (1 cr.)'}
                </button>
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_lifetime', note)}
                  className="flex-1 py-2.5 px-3 bg-amber-500 hover:bg-amber-600 disabled:opacity-50 text-slate-950 text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  {isAdmin ? 'À vie (∞)' : 'À vie (2 cr.)'}
                </button>
              </div>
            </div>
            {(activeTerminal || authUser) && !isAdmin && !isBlocked && effectiveCredits < 1 && (
              <div className="rounded-xl bg-amber-50 border border-amber-300 px-4 py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs font-medium text-amber-900">
                <span>
                  Votre solde est à 0 crédit. Commandez un pack de crédits revendeur auprès de
                  l’administrateur pour activer vos clients.
                </span>
                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="px-3.5 py-1.5 bg-amber-600 hover:bg-amber-700 text-white font-bold rounded-lg whitespace-nowrap shrink-0 cursor-pointer"
                >
                  Acheter des crédits
                </button>
              </div>
            )}
          </div>

          {/* Devices Management Table */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
            <div className="p-6 border-b border-slate-200 flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                Appareils &amp; Utilisateurs
              </h2>
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative">
                  <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder="Rechercher MAC, clé..."
                    className="pl-9 pr-3.5 py-2 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-xs text-[#0F172A] w-56"
                  />
                </div>
                <div className="inline-flex items-center p-1 bg-[#F8FAFC] border border-slate-200 rounded-lg">
                  {(
                    [
                      ['all', 'Tous'],
                      ['trial_7_days', `Essai ${portalSettings.trialDays}j`],
                      ['active_yearly', '1 An'],
                      ['active_lifetime', 'À vie'],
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
                    <th className="py-3.5 px-6">Adresse MAC</th>
                    <th className="py-3.5 px-4">Device Key</th>
                    <th className="py-3.5 px-4">Plateforme</th>
                    <th className="py-3.5 px-4">Licence</th>
                    <th className="py-3.5 px-4">Expiration</th>
                    <th className="py-3.5 px-6 text-right">Actions rapides</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-sm">
                  {filteredDevices.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-sm text-slate-500">
                        Aucun appareil ne correspond à votre recherche.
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
                        <td className="py-3.5 px-4 text-xs font-mono text-slate-600 tabular-nums">
                          {dev.expiresAt === 'LIFETIME'
                            ? 'Illimitée'
                            : new Date(dev.expiresAt).toLocaleDateString('fr-FR')}
                        </td>
                        <td className="py-3.5 px-6 text-right">
                          <div className="inline-flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() => void onOpenDevicePlaylists(dev.macAddress, dev.deviceKey)}
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-200 text-[#0F172A] text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer"
                            >
                              <ListVideo className="w-3.5 h-3.5 text-[#2563EB]" />
                              Playlists
                            </button>
                            {dev.licenseType === 'active_lifetime' ? (
                              <span className="text-xs font-bold text-emerald-700 px-1.5">À vie</span>
                            ) : (
                              <>
                                <button
                                  type="button"
                                  disabled={busy || isBlocked}
                                  onClick={() =>
                                    handleActivateSubmit(
                                      dev.macAddress,
                                      'active_yearly',
                                      'Prolongation 1 An',
                                      dev.deviceKey
                                    )
                                  }
                                  className="px-2.5 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-40 text-white text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer"
                                >
                                  +1 An
                                </button>
                                <button
                                  type="button"
                                  disabled={busy || isBlocked}
                                  onClick={() =>
                                    handleActivateSubmit(
                                      dev.macAddress,
                                      'active_lifetime',
                                      'Passage À vie',
                                      dev.deviceKey
                                    )
                                  }
                                  className="px-2.5 py-1.5 bg-amber-500 hover:bg-amber-600 disabled:opacity-40 text-slate-950 text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer"
                                >
                                  À vie
                                </button>
                              </>
                            )}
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
                Historique des activations
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-slate-200 bg-[#F8FAFC] text-xs font-bold text-slate-600">
                    <th className="py-3 px-6">Date</th>
                    <th className="py-3 px-4">Adresse MAC</th>
                    <th className="py-3 px-4">Formule</th>
                    <th className="py-3 px-4">Crédits</th>
                    <th className="py-3 px-4">Note</th>
                    <th className="py-3 px-6 text-right">Opérateur</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-xs">
                  {activations.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-slate-500">
                        Aucune activation enregistrée pour le moment.
                      </td>
                    </tr>
                  ) : (
                    activations.map((act) => (
                      <tr key={act.id} className="hover:bg-slate-50">
                        <td className="py-3 px-6 font-mono text-slate-600 tabular-nums">
                          {new Date(act.createdAt).toLocaleString('fr-FR')}
                        </td>
                        <td className="py-3 px-4 font-mono text-[#0F172A] font-bold tabular-nums">
                          {act.macAddress}
                        </td>
                        <td className="py-3 px-4 text-emerald-700 font-bold">
                          {act.plan === 'active_lifetime' ? 'À vie (Lifetime)' : '1 An'}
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

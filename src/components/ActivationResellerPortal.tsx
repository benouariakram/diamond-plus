import React, { useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Ban,
  Check,
  Coins,
  Crown,
  History,
  Infinity as InfinityIcon,
  ListVideo,
  MessageCircle,
  PlusCircle,
  Search,
  ShieldCheck,
  Zap,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEMO_MAC,
  formatMacInput,
  getLicenseLabel,
  getPlatformLabel,
  isValidMac,
  type ActivationRecord,
  type AppSection,
  type DiamondDevice,
  type LicenseType,
  type ResellerProfile,
} from '../types/diamond';

interface ActivationResellerPortalProps {
  authUser: User | null;
  reseller: ResellerProfile;
  devices: DiamondDevice[];
  activations: ActivationRecord[];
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

  // Reseller device table search & filter
  const [searchQuery, setSearchQuery] = useState('');
  const [licenseFilter, setLicenseFilter] = useState<'all' | LicenseType>('all');

  const isAdmin = Boolean(
    authUser &&
      (reseller.role === 'admin' ||
        authUser.email?.toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase())
  );
  const isBlocked = Boolean(authUser && !isAdmin && reseller.isBlocked);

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
        text: `Votre compte revendeur est bloqué${reseller.blockedReason ? ` (${reseller.blockedReason})` : ''}. Contactez l’administrateur pour débloquer votre accès.`,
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
      const result = await onActivateMac({
        macAddress: macToUse,
        deviceKey: effectiveKey,
        plan: planToUse,
        note: noteToUse,
      });
      setStatusMessage({ type: result.ok ? 'ok' : 'error', text: result.message });
      if (result.ok) setNote('');
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-8">
      {/* Header & Mode Switcher */}
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-medium text-[#38BDF8]">
            Licences Appareils · Espace Revendeurs & Administration
          </div>
          <h1 className="text-3xl font-bold text-white tracking-tight">
            Activation MAC & Panel Revendeur
          </h1>
          <p className="text-sm text-slate-400 max-w-2xl">
            Activez une licence 1 An ou À vie (Lifetime) en un clic sur n’importe quelle adresse
            MAC Diamond+. Aucun contenu multimédia n’est inclus dans la licence.
          </p>
        </div>

        {/* Functional Segmented Control */}
        <div className="inline-flex items-center p-1 bg-[#12151E] border border-[#1F2433] rounded-xl shrink-0">
          <button
            type="button"
            onClick={() => setViewMode('activate')}
            className={`px-4 py-2 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              viewMode === 'activate'
                ? 'bg-[#2563EB] text-white'
                : 'text-slate-400 hover:text-white'
            }`}
          >
            Activer ma MAC
          </button>
          <button
            type="button"
            onClick={() => setViewMode('reseller')}
            className={`px-4 py-2 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              viewMode === 'reseller'
                ? 'bg-[#2563EB] text-white'
                : 'text-slate-400 hover:text-white'
            }`}
          >
            Panel Revendeur / Admin
          </button>
        </div>
      </div>

      {/* Auth / Sync Banner */}
      <div className="rounded-xl bg-[#12151E] border border-[#1F2433] px-6 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="text-xs text-slate-300">
          {authUser ? (
            <>
              Opérateur authentifié :{' '}
              <span className="font-semibold text-white">{authUser.email}</span> · Rôle :{' '}
              <span className="text-[#38BDF8] font-medium">
                {isAdmin ? 'Administrateur (Crédits ∞)' : 'Revendeur'}
              </span>{' '}
              · Synchronisation Firebase Firestore active.
            </>
          ) : (
            <>
              Mode Démo local actif. Connectez-vous avec Google pour activer de vrais appareils
              Android / TV et synchroniser votre compte revendeur.
            </>
          )}
        </div>
        <div className="flex flex-wrap items-center gap-2.5 shrink-0">
          {isAdmin && (
            <button
              type="button"
              onClick={() => onNavigate('admin')}
              className="inline-flex items-center gap-1.5 px-4 py-2 bg-[#08090D] hover:bg-[#171B27] border border-[#38BDF8]/50 text-[#38BDF8] text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
            >
              <ShieldCheck className="w-3.5 h-3.5" />
              Ouvrir le Panel Administrateur
            </button>
          )}
          {!authUser ? (
            <button
              type="button"
              onClick={onSignInGoogle}
              className="px-4 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
            >
              Connexion Google (Firestore)
            </button>
          ) : !isAdmin ? (
            <button
              type="button"
              onClick={() => onNavigate('contact')}
              className="inline-flex items-center gap-1.5 px-4 py-2 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
            >
              <MessageCircle className="w-3.5 h-3.5" />
              Acheter des crédits
            </button>
          ) : null}
        </div>
      </div>

      {/* Blocked Reseller Lockout Banner */}
      {isBlocked && (
        <div
          role="alert"
          className="rounded-2xl bg-red-950/45 border border-red-500/50 p-6 flex flex-col md:flex-row md:items-center justify-between gap-4"
        >
          <div className="flex items-start gap-3.5">
            <Ban className="w-6 h-6 text-red-400 shrink-0 mt-0.5" />
            <div className="space-y-1">
              <h2 className="text-base font-bold text-red-200">
                Compte revendeur temporairement bloqué
              </h2>
              <p className="text-xs text-red-200/90 leading-relaxed max-w-2xl">
                Les nouvelles activations MAC sont suspendues pour ce compte.
                {reseller.blockedReason ? ` Motif indiqué par l’administrateur : « ${reseller.blockedReason} ».` : ''}{' '}
                Contactez l’administrateur pour régulariser votre solde et réactiver immédiatement votre accès.
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('contact')}
            className="px-4 py-2.5 bg-red-600 hover:bg-red-500 text-white text-xs font-semibold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            Contacter l’Administrateur
          </button>
        </div>
      )}

      {statusMessage && (
        <div
          className={`rounded-xl px-5 py-3.5 text-sm border flex items-center gap-2.5 ${
            statusMessage.type === 'ok'
              ? 'bg-[#12151E] border-emerald-500/40 text-emerald-300'
              : 'bg-red-950/40 border-red-900/60 text-red-300'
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
                className={`text-left rounded-2xl p-7 border transition-colors space-y-4 cursor-pointer ${
                  selectedPlan === 'active_yearly'
                    ? 'bg-[#12151E] border-[#38BDF8]'
                    : 'bg-[#12151E] border-[#1F2433] hover:border-slate-600'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono uppercase tracking-wider text-[#38BDF8]">
                    Licence Standard 1 An
                  </span>
                  <Zap className="w-4 h-4 text-[#38BDF8]" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-bold text-white font-mono tabular-nums">
                      40,00 MAD
                    </span>
                    <span className="text-sm font-mono text-[#38BDF8] tabular-nums">(7,99 €)</span>
                  </div>
                  <div className="text-xs text-slate-400 mt-1">
                    Validité 365 jours · 1 Crédit revendeur
                  </div>
                </div>
                <ul className="space-y-2 text-xs text-slate-300 pt-2 border-t border-[#1F2433]">
                  <li>· Déblocage immédiat après l’essai gratuit de 15 jours</li>
                  <li>· Playlists M3U &amp; Xtream Codes illimitées</li>
                  <li>· Mises à jour Android TV, Quick-Zap &amp; EPG incluses</li>
                </ul>
              </button>

              <button
                type="button"
                onClick={() => setSelectedPlan('active_lifetime')}
                className={`text-left rounded-2xl p-7 border transition-colors space-y-4 cursor-pointer ${
                  selectedPlan === 'active_lifetime'
                    ? 'bg-[#12151E] border-[#F5A623]'
                    : 'bg-[#12151E] border-[#1F2433] hover:border-slate-600'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-mono uppercase tracking-wider text-[#F5A623]">
                    Licence À vie (Lifetime)
                  </span>
                  <Crown className="w-4 h-4 text-[#F5A623]" />
                </div>
                <div>
                  <div className="flex items-baseline gap-2.5">
                    <span className="text-3xl font-bold text-white font-mono tabular-nums">
                      114,99 MAD
                    </span>
                    <span className="text-sm font-mono text-[#F5A623] tabular-nums">(14,99 €)</span>
                  </div>
                  <div className="text-xs text-slate-400 mt-1">
                    Paiement unique · 2 Crédits revendeur
                  </div>
                </div>
                <ul className="space-y-2 text-xs text-slate-300 pt-2 border-t border-[#1F2433]">
                  <li>· Activation permanente sans aucun renouvellement</li>
                  <li>· Déverrouillage Cloud instantané sur votre TV</li>
                  <li>· Priorité sur les nouvelles versions Media3 4K HDR</li>
                </ul>
              </button>
            </div>

            <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-3">
              <div className="text-xs font-mono uppercase tracking-wider text-[#F5A623]">
                COMMENT ACTIVER VOTRE TV APRÈS LES 15 JOURS D’ESSAI ?
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-xs text-slate-300">
                <div>
                  <span className="font-mono text-white font-semibold">01.</span> Relevez l’Adresse
                  MAC et la Device Key à 6 chiffres affichées sur l’écran d’activation de votre TV.
                </div>
                <div>
                  <span className="font-mono text-white font-semibold">02.</span> Choisissez votre
                  formule (1 An ou À vie) et validez l’activation ci-contre.
                </div>
                <div>
                  <span className="font-mono text-white font-semibold">03.</span> Cliquez sur «
                  Vérifier l’activation » sur votre téléviseur : l’application se débloque
                  instantanément.
                </div>
              </div>
            </div>
          </div>

          <div className="lg:col-span-5 rounded-2xl bg-[#12151E] border border-[#1F2433] p-7 space-y-5">
            <div className="space-y-1">
              <div className="text-xs font-mono uppercase tracking-wider text-[#38BDF8]">
                Terminal d’Activation Cloud Directe
              </div>
              <h2 className="text-lg font-bold text-white">
                Activer mon appareil par MAC &amp; Device Key
              </h2>
            </div>

            <div className="space-y-2">
              <label className="text-xs font-medium text-slate-300">Adresse MAC de l’appareil</label>
              <input
                type="text"
                value={targetMac}
                onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                placeholder="00:1A:79:XX:XX:XX"
                maxLength={17}
                className="w-full px-4 py-3 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-white font-mono tabular-nums"
              />
              {matchedDevice && (
                <div className="text-xs text-slate-400">
                  Appareil détecté : {getPlatformLabel(matchedDevice.platform)} · Statut actuel :{' '}
                  <span className="text-white font-medium">
                    {getLicenseLabel(matchedDevice.licenseType)}
                  </span>
                </div>
              )}
            </div>

            <div className="space-y-2">
              <label className="text-xs font-medium text-slate-300">
                Device Key (6 chiffres affichés sur l’app Android TV)
              </label>
              <input
                type="text"
                inputMode="numeric"
                maxLength={6}
                placeholder={matchedDevice?.deviceKey || 'Ex: 123456'}
                value={targetKey}
                onChange={(e) => setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                className="w-full px-4 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono tracking-widest text-white tabular-nums"
              />
            </div>

            <div className="space-y-2">
              <label className="text-xs font-medium text-slate-300">
                Référence client / Note (optionnelle)
              </label>
              <input
                type="text"
                maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                placeholder="Ex: Mi Box TV Salon"
                value={note}
                onChange={(e) => setNote(e.target.value)}
                className="w-full px-4 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
              />
            </div>

            <button
              type="button"
              disabled={busy || isBlocked}
              onClick={() => handleActivateSubmit(targetMac, selectedPlan, note)}
              className={`w-full py-3.5 px-5 disabled:opacity-50 text-sm font-bold rounded-xl transition-colors cursor-pointer ${
                selectedPlan === 'active_lifetime'
                  ? 'bg-[#F5A623] hover:bg-[#D98E16] text-[#08090D]'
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
                      : authUser
                        ? 'Activer la licence À vie (2 crédits)'
                        : 'Payer & Activer À vie (114,99 MAD / 14,99 €)'
                    : isAdmin
                      ? 'Activer la licence 1 An (Admin ∞)'
                      : authUser
                        ? 'Activer la licence 1 An (1 crédit)'
                        : 'Payer & Activer 1 An (40,00 MAD / 7,99 €)'}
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
            <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
              <div className="flex items-center justify-between text-xs text-slate-400">
                <span>Solde de crédits</span>
                {isAdmin ? (
                  <InfinityIcon className="w-4 h-4 text-[#38BDF8]" />
                ) : (
                  <Coins className="w-4 h-4 text-[#38BDF8]" />
                )}
              </div>
              <div className="flex items-end justify-between gap-2">
                {isAdmin ? (
                  <div className="text-2xl font-bold text-[#38BDF8] font-mono tabular-nums flex items-center gap-1.5">
                    <span>∞</span>
                    <span className="text-sm font-sans font-semibold text-white">Illimité</span>
                  </div>
                ) : (
                  <div className="text-3xl font-bold text-white font-mono tabular-nums">
                    {reseller.credits}
                  </div>
                )}
                {!authUser ? (
                  <button
                    type="button"
                    onClick={() => onRechargeAdminCredits(10)}
                    className="inline-flex items-center gap-1 text-xs font-medium text-[#38BDF8] hover:text-white cursor-pointer"
                  >
                    <PlusCircle className="w-3.5 h-3.5" />
                    +10 démo
                  </button>
                ) : !isAdmin ? (
                  <button
                    type="button"
                    onClick={() => onNavigate('contact')}
                    className="inline-flex items-center gap-1 text-xs font-medium text-[#38BDF8] hover:text-white cursor-pointer"
                  >
                    <PlusCircle className="w-3.5 h-3.5" />
                    Recharger
                  </button>
                ) : null}
              </div>
            </div>

            <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
              <div className="flex items-center justify-between text-xs text-slate-400">
                <span>Appareils enregistrés</span>
                <ShieldCheck className="w-4 h-4 text-[#38BDF8]" />
              </div>
              <div className="text-3xl font-bold text-white font-mono tabular-nums">
                {devices.length}
              </div>
            </div>

            <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
              <div className="flex items-center justify-between text-xs text-slate-400">
                <span>Licences actives</span>
                <Crown className="w-4 h-4 text-emerald-400" />
              </div>
              <div className="text-3xl font-bold text-emerald-400 font-mono tabular-nums">
                {activeCount}
              </div>
            </div>

            <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
              <div className="flex items-center justify-between text-xs text-slate-400">
                <span>Activations totales</span>
                <History className="w-4 h-4 text-[#38BDF8]" />
              </div>
              <div className="text-3xl font-bold text-white font-mono tabular-nums">
                {activations.length}
              </div>
            </div>
          </div>

          {/* 1-Click Quick Activation Console */}
          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 sm:p-7 space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-lg font-bold text-white">
                Activation rapide par Adresse MAC (1 clic)
              </h2>
              <span className="text-xs text-slate-400">
                1 An = 1 crédit · À vie (Lifetime) = 2 crédits
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs text-slate-400">Adresse MAC cible</label>
                <input
                  type="text"
                  value={targetMac}
                  onChange={(e) => setTargetMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  maxLength={17}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs text-slate-400">Device Key (6 chiffres)</label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={targetKey}
                  onChange={(e) => setTargetKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder={matchedDevice?.deviceKey || '688586'}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white tabular-nums"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs text-slate-400">Note client (optionnelle)</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Ex: Client Martin — Fire Stick"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>

              <div className="md:col-span-4 flex items-center gap-2.5">
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_yearly', note)}
                  className="flex-1 py-2.5 px-3 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  {isAdmin ? 'Activer 1 An (∞)' : 'Activer 1 An (1 cr.)'}
                </button>
                <button
                  type="button"
                  disabled={busy || isBlocked}
                  onClick={() => handleActivateSubmit(targetMac, 'active_lifetime', note)}
                  className="flex-1 py-2.5 px-3 bg-[#08090D] hover:bg-[#171B27] border border-[#38BDF8]/50 disabled:opacity-50 text-[#38BDF8] text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  {isAdmin ? 'À vie (∞)' : 'À vie (2 cr.)'}
                </button>
              </div>
            </div>
            {authUser && !isAdmin && !isBlocked && reseller.credits < 1 && (
              <div className="rounded-xl bg-[#08090D] border border-amber-500/30 px-4 py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs text-amber-200">
                <span>
                  Votre solde est à 0 crédit. Commandez un pack de crédits revendeur auprès de
                  l’administrateur pour activer vos clients.
                </span>
                <button
                  type="button"
                  onClick={() => onNavigate('contact')}
                  className="px-3.5 py-1.5 bg-amber-500/20 hover:bg-amber-500/30 border border-amber-400/40 text-amber-200 font-semibold rounded-lg whitespace-nowrap shrink-0 cursor-pointer"
                >
                  Acheter des crédits
                </button>
              </div>
            )}
          </div>

          {/* Devices Management Table */}
          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
            <div className="p-6 border-b border-[#1F2433] flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <h2 className="text-base font-bold text-white">Appareils & Utilisateurs</h2>
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative">
                  <Search className="w-4 h-4 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder="Rechercher MAC, clé..."
                    className="pl-9 pr-3.5 py-2 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-xs text-white w-56"
                  />
                </div>
                <div className="inline-flex items-center p-0.5 bg-[#08090D] border border-[#1F2433] rounded-lg">
                  {(
                    [
                      ['all', 'Tous'],
                      ['trial_7_days', 'Essai 15j'],
                      ['active_yearly', '1 An'],
                      ['active_lifetime', 'À vie'],
                    ] as const
                  ).map(([val, label]) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => setLicenseFilter(val)}
                      className={`px-2.5 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
                        licenseFilter === val
                          ? 'bg-[#171B27] text-white'
                          : 'text-slate-400 hover:text-white'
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
                  <tr className="border-b border-[#1F2433] text-xs text-slate-400">
                    <th className="py-3.5 px-6 font-medium">Adresse MAC</th>
                    <th className="py-3.5 px-4 font-medium">Device Key</th>
                    <th className="py-3.5 px-4 font-medium">Plateforme</th>
                    <th className="py-3.5 px-4 font-medium">Licence</th>
                    <th className="py-3.5 px-4 font-medium">Expiration</th>
                    <th className="py-3.5 px-6 font-medium text-right">Actions rapides</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#1F2433] text-sm">
                  {filteredDevices.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-xs text-slate-400">
                        Aucun appareil ne correspond à votre recherche.
                      </td>
                    </tr>
                  ) : (
                    filteredDevices.map((dev) => (
                      <tr key={dev.id} className="hover:bg-[#171B27]/50 transition-colors">
                        <td className="py-3.5 px-6 font-mono text-white font-medium tabular-nums">
                          {dev.macAddress}
                        </td>
                        <td className="py-3.5 px-4 font-mono text-slate-300 tabular-nums">
                          {dev.deviceKey}
                        </td>
                        <td className="py-3.5 px-4 text-xs text-slate-300">
                          {getPlatformLabel(dev.platform)}
                        </td>
                        <td className="py-3.5 px-4 text-xs font-medium">
                          <span
                            className={
                              dev.licenseType === 'active_lifetime' ||
                              dev.licenseType === 'active_yearly'
                                ? 'text-emerald-400'
                                : dev.licenseType === 'trial_7_days'
                                  ? 'text-amber-400'
                                  : 'text-red-400'
                            }
                          >
                            {getLicenseLabel(dev.licenseType)}
                          </span>
                        </td>
                        <td className="py-3.5 px-4 text-xs font-mono text-slate-400 tabular-nums">
                          {dev.expiresAt === 'LIFETIME'
                            ? 'Illimitée'
                            : new Date(dev.expiresAt).toLocaleDateString('fr-FR')}
                        </td>
                        <td className="py-3.5 px-6 text-right">
                          <div className="inline-flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() => void onOpenDevicePlaylists(dev.macAddress, dev.deviceKey)}
                              className="inline-flex items-center gap-1 px-2.5 py-1 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-slate-200 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer"
                            >
                              <ListVideo className="w-3.5 h-3.5 text-[#38BDF8]" />
                              Playlists
                            </button>
                            {dev.licenseType === 'active_lifetime' ? (
                              <span className="text-xs text-emerald-400/90 px-1.5">À vie</span>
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
                                  className="px-2.5 py-1 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-40 text-white text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer"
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
                                  className="px-2.5 py-1 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] disabled:opacity-40 text-[#38BDF8] text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer"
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
          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
            <div className="p-6 border-b border-[#1F2433]">
              <h2 className="text-base font-bold text-white">Historique des activations</h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#1F2433] text-xs text-slate-400">
                    <th className="py-3 px-6 font-medium">Date</th>
                    <th className="py-3 px-4 font-medium">Adresse MAC</th>
                    <th className="py-3 px-4 font-medium">Formule</th>
                    <th className="py-3 px-4 font-medium">Crédits</th>
                    <th className="py-3 px-4 font-medium">Note</th>
                    <th className="py-3 px-6 font-medium text-right">Opérateur</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#1F2433] text-xs">
                  {activations.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-slate-400">
                        Aucune activation enregistrée pour le moment.
                      </td>
                    </tr>
                  ) : (
                    activations.map((act) => (
                      <tr key={act.id} className="hover:bg-[#171B27]/50">
                        <td className="py-3 px-6 font-mono text-slate-400 tabular-nums">
                          {new Date(act.createdAt).toLocaleString('fr-FR')}
                        </td>
                        <td className="py-3 px-4 font-mono text-white font-medium tabular-nums">
                          {act.macAddress}
                        </td>
                        <td className="py-3 px-4 text-emerald-400 font-medium">
                          {act.plan === 'active_lifetime' ? 'À vie (Lifetime)' : '1 An'}
                        </td>
                        <td className="py-3 px-4 font-mono tabular-nums">
                          {act.creditsUsed === 0 ? (
                            <span className="text-emerald-400 font-semibold">Admin (∞)</span>
                          ) : (
                            <span className="text-slate-200">-{act.creditsUsed} cr.</span>
                          )}
                        </td>
                        <td className="py-3 px-4 text-slate-300">{act.note || '—'}</td>
                        <td className="py-3 px-6 text-right text-slate-400">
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

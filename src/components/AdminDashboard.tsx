import React, { useCallback, useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Ban,
  Check,
  CheckCircle2,
  Coins,
  Crown,
  Dices,
  Infinity as InfinityIcon,
  Inbox,
  KeyRound,
  Mail,
  MessageSquare,
  Plus,
  RefreshCw,
  Save,
  Search,
  Settings,
  ShieldCheck,
  Trash2,
  Unlock,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEFAULT_PORTAL_SETTINGS,
  DEMO_RESELLER_KEY,
  DEMO_RESELLER_MAC,
  formatMacInput,
  generateRandomDeviceKey,
  generateRandomMacAddress,
  getLicenseLabel,
  getPlatformLabel,
  isValidDeviceKey,
  isValidMac,
  type ActivationRecord,
  type ContactMessage,
  type ContactMessageStatus,
  type CreditTransfer,
  type DiamondDevice,
  type PortalSettings,
  type ResellerInvite,
  type ResellerProfile,
  type ResellerTerminal,
} from '../types/diamond';
import {
  adjustResellerCreditsAdmin,
  adjustResellerTerminalCreditsAdmin,
  createOrUpdateResellerTerminalAdmin,
  createResellerAccountAdmin,
  deleteContactMessageAdmin,
  deleteResellerOrInviteAdmin,
  deleteResellerTerminalAdmin,
  fetchAllResellerTerminalsAdmin,
  fetchAllResellersAndInvitesAdmin,
  fetchContactMessagesAdmin,
  fetchCreditTransfersAdmin,
  loadTerminalActivatedDevices,
  savePortalSettingsAdmin,
  setResellerBlockStatusAdmin,
  setResellerTerminalBlockStatusAdmin,
  updateContactMessageStatusAdmin,
} from '../lib/diamondService';
import { GmailWorkspacePortal } from './GmailWorkspacePortal';
import { t, type WebLanguage } from '../lib/i18n';

interface AdminDashboardProps {
  lang?: WebLanguage;
  authUser: User | null;
  gmailAccessToken: string | null;
  currentProfile: ResellerProfile;
  devices: DiamondDevice[];
  activations: ActivationRecord[];
  portalSettings?: PortalSettings;
  onPortalSettingsUpdated?: (updated: PortalSettings) => void;
  onSignInGoogle: () => Promise<void>;
  onTokenExpired: () => void;
  onActivateMac: (params: {
    macAddress: string;
    deviceKey?: string;
    plan: 'active_yearly' | 'active_lifetime';
    note: string;
  }) => Promise<{ ok: boolean; message: string }>;
  onDeleteDevice: (device: DiamondDevice) => Promise<void>;
  onOpenDevicePlaylists: (mac: string, key: string) => Promise<void>;
  onForceSyncDevice: (device: DiamondDevice) => Promise<{ ok: boolean; message: string }>;
}

type AdminTab = 'settings' | 'resellers' | 'devices' | 'messages' | 'gmail' | 'history';

interface UnifiedResellerRow {
  targetType: 'reseller' | 'invite';
  targetId: string;
  displayName: string;
  email: string;
  credits: number;
  role: 'reseller' | 'admin';
  isBlocked: boolean;
  blockedReason: string;
  phone: string;
  note: string;
  statusLabel: 'Administrateur' | 'Actif' | 'Bloqué' | 'En attente de connexion';
  createdAt?: string;
}

export const AdminDashboard: React.FC<AdminDashboardProps> = ({
  lang = 'en',
  authUser,
  gmailAccessToken,
  currentProfile,
  devices,
  activations,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  onPortalSettingsUpdated,
  onSignInGoogle,
  onTokenExpired,
  onActivateMac,
  onDeleteDevice,
  onOpenDevicePlaylists,
  onForceSyncDevice,
}) => {
  const isAdmin =
    Boolean(authUser) &&
    ((authUser?.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase() ||
      currentProfile.role === 'admin');

  const [activeTab, setActiveTab] = useState<AdminTab>('settings');
  const [loading, setLoading] = useState(false);
  const [resellers, setResellers] = useState<ResellerProfile[]>([]);
  const [invites, setInvites] = useState<ResellerInvite[]>([]);
  const [resellerTerminals, setResellerTerminals] = useState<ResellerTerminal[]>([]);
  const [transfers, setTransfers] = useState<CreditTransfer[]>([]);
  const [messages, setMessages] = useState<ContactMessage[]>([]);
  const [feedback, setFeedback] = useState<{ type: 'ok' | 'error'; text: string } | null>(null);

  // =========================================================================
  // SITE SETTINGS FORM STATE (Downloader Code, Version, Prices, Info)
  // =========================================================================
  const [settingsForm, setSettingsForm] = useState<PortalSettings>(portalSettings);
  const [savingSettings, setSavingSettings] = useState(false);

  useEffect(() => {
    setSettingsForm(portalSettings);
  }, [portalSettings]);

  // =========================================================================
  // CREATE MAC + DEVICE KEY RESELLER TERMINAL FORM STATE
  // =========================================================================
  const [termName, setTermName] = useState('');
  const [termMac, setTermMac] = useState(DEMO_RESELLER_MAC);
  const [termKey, setTermKey] = useState(DEMO_RESELLER_KEY);
  const [termCredits, setTermCredits] = useState('50');
  const [termPhone, setTermPhone] = useState('');
  const [termNote, setTermNote] = useState('');
  const [creatingTerminal, setCreatingTerminal] = useState(false);

  // Create Gmail Reseller form state
  const [newName, setNewName] = useState('');
  const [newEmail, setNewEmail] = useState('');
  const [newCredits, setNewCredits] = useState('25');
  const [newPhone, setNewPhone] = useState('');
  const [newNote, setNewNote] = useState('');
  const [creatingReseller, setCreatingReseller] = useState(false);

  // Search & modals for resellers
  const [resellerSearch, setResellerSearch] = useState('');
  const [resellerFilter, setResellerFilter] = useState<'all' | 'active' | 'blocked'>('all');
  const [creditModalTarget, setCreditModalTarget] = useState<UnifiedResellerRow | null>(null);
  const [creditDeltaInput, setCreditDeltaInput] = useState('25');
  const [creditNoteInput, setCreditNoteInput] = useState('Vente pack crédits');
  const [blockModalTarget, setBlockModalTarget] = useState<UnifiedResellerRow | null>(null);
  const [blockReasonInput, setBlockReasonInput] = useState('Facture impayée — compte suspendu');
  const [mutating, setMutating] = useState(false);

  // Devices quick activate state
  const [deviceSearch, setDeviceSearch] = useState('');
  const [quickMac, setQuickMac] = useState('');
  const [quickKey, setQuickKey] = useState('');
  const [quickNote, setQuickNote] = useState('');

  // Contact messages filter
  const [msgFilter, setMsgFilter] = useState<'all' | ContactMessageStatus>('all');

  const notify = (type: 'ok' | 'error', text: string) => {
    setFeedback({ type, text });
    setTimeout(() => setFeedback(null), 5000);
  };

  const refreshAdminData = useCallback(async () => {
    if (!isAdmin) return;
    setLoading(true);
    try {
      const [resData, termData, trData, msgData] = await Promise.all([
        fetchAllResellersAndInvitesAdmin(),
        fetchAllResellerTerminalsAdmin(),
        fetchCreditTransfersAdmin(),
        fetchContactMessagesAdmin(),
      ]);
      setResellers(resData.resellers);
      setInvites(resData.invites);
      setResellerTerminals(termData);
      setTransfers(trData);
      setMessages(msgData);
    } catch (err) {
      notify(
        'error',
        err instanceof Error ? err.message : 'Erreur lors du chargement des données administrateur.'
      );
    } finally {
      setLoading(false);
    }
  }, [isAdmin]);

  useEffect(() => {
    if (isAdmin) {
      void refreshAdminData();
    }
  }, [isAdmin, refreshAdminData]);

  // Merge active resellers + unclaimed invites into one clean management list
  const unifiedResellers = useMemo<UnifiedResellerRow[]>(() => {
    const activeEmails = new Set(resellers.map((r) => r.email.trim().toLowerCase()));
    const rows: UnifiedResellerRow[] = [];

    for (const r of resellers) {
      const isRowAdmin =
        r.role === 'admin' || r.email.trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();
      rows.push({
        targetType: 'reseller',
        targetId: r.uid,
        displayName: r.displayName,
        email: r.email,
        credits: r.credits,
        role: isRowAdmin ? 'admin' : 'reseller',
        isBlocked: Boolean(r.isBlocked),
        blockedReason: r.blockedReason || '',
        phone: r.phone || '',
        note: r.note || '',
        statusLabel: isRowAdmin
          ? 'Administrateur'
          : r.isBlocked
            ? 'Bloqué'
            : 'Actif',
        createdAt: r.createdAt,
      });
    }

    for (const inv of invites) {
      const emailLower = inv.email.trim().toLowerCase();
      if (inv.claimedByUid || activeEmails.has(emailLower)) continue;
      rows.push({
        targetType: 'invite',
        targetId: inv.inviteId,
        displayName: inv.displayName,
        email: inv.email,
        credits: inv.credits,
        role: 'reseller',
        isBlocked: Boolean(inv.isBlocked),
        blockedReason: inv.blockedReason || '',
        phone: inv.phone || '',
        note: inv.note || '',
        statusLabel: inv.isBlocked ? 'Bloqué' : 'En attente de connexion',
        createdAt: inv.createdAt,
      });
    }

    return rows;
  }, [resellers, invites]);

  const filteredResellers = useMemo(() => {
    const q = resellerSearch.trim().toLowerCase();
    return unifiedResellers.filter((row) => {
      if (row.role === 'admin') return false;
      if (resellerFilter === 'active' && row.isBlocked) return false;
      if (resellerFilter === 'blocked' && !row.isBlocked) return false;
      if (!q) return true;
      return (
        row.displayName.toLowerCase().includes(q) ||
        row.email.toLowerCase().includes(q) ||
        row.phone.toLowerCase().includes(q)
      );
    });
  }, [unifiedResellers, resellerSearch, resellerFilter]);

  const filteredTerminals = useMemo(() => {
    const q = resellerSearch.trim().toLowerCase();
    return resellerTerminals.filter((term) => {
      if (resellerFilter === 'active' && term.isBlocked) return false;
      if (resellerFilter === 'blocked' && !term.isBlocked) return false;
      if (!q) return true;
      return (
        term.displayName.toLowerCase().includes(q) ||
        term.macAddress.toLowerCase().includes(q) ||
        term.deviceKey.includes(q) ||
        (term.phone || '').toLowerCase().includes(q)
      );
    });
  }, [resellerTerminals, resellerSearch, resellerFilter]);

  const totalResellerCount = useMemo(
    () => unifiedResellers.filter((r) => r.role !== 'admin').length + resellerTerminals.length,
    [unifiedResellers, resellerTerminals]
  );
  const blockedResellerCount = useMemo(
    () =>
      unifiedResellers.filter((r) => r.role !== 'admin' && r.isBlocked).length +
      resellerTerminals.filter((t) => t.isBlocked).length,
    [unifiedResellers, resellerTerminals]
  );
  const unreadMessagesCount = useMemo(
    () => messages.filter((m) => m.status === 'new').length,
    [messages]
  );

  const allAdminDevices = useMemo<DiamondDevice[]>(() => {
    const byId = new Map<string, DiamondDevice>();
    for (const dev of devices) {
      byId.set(dev.id, dev);
    }
    for (const termDev of loadTerminalActivatedDevices()) {
      if (!byId.has(termDev.id)) {
        byId.set(termDev.id, termDev);
      }
    }
    return Array.from(byId.values());
  }, [devices]);

  const filteredDevices = useMemo(() => {
    const q = deviceSearch.trim().toLowerCase();
    return allAdminDevices.filter(
      (d) =>
        !q ||
        d.macAddress.toLowerCase().includes(q) ||
        d.deviceKey.includes(q) ||
        getPlatformLabel(d.platform).toLowerCase().includes(q)
    );
  }, [allAdminDevices, deviceSearch]);

  const getActivatedByLabel = (dev: DiamondDevice): string => {
    const rid = dev.resellerId || dev.ownerId || '';
    if (!rid || rid === 'device_self') {
      return t(lang, 'Self-Service / Trial', 'Client / Essai');
    }
    if (authUser && rid === authUser.uid) {
      return t(lang, 'Administrator', 'Administrateur');
    }
    const matchingReseller = resellers.find((r) => r.uid === rid);
    if (matchingReseller) {
      return `${t(lang, 'Reseller:', 'Revendeur :')} ${matchingReseller.displayName}`;
    }
    const matchingTerminal = resellerTerminals.find((term) => term.syncId === rid);
    if (matchingTerminal) {
      return `${t(lang, 'Reseller:', 'Revendeur :')} ${matchingTerminal.displayName} (${matchingTerminal.macAddress})`;
    }
    if (rid.includes('_')) {
      return `${t(lang, 'Reseller', 'Revendeur')} (${rid.split('_')[0]})`;
    }
    return t(lang, 'Reseller', 'Revendeur');
  };

  const filteredMessages = useMemo(() => {
    return messages.filter((m) => msgFilter === 'all' || m.status === msgFilter);
  }, [messages, msgFilter]);

  // =========================================================================
  // ADMIN ACCESS GATE
  // =========================================================================
  if (!isAdmin) {
    return (
      <section className="max-w-3xl mx-auto px-4 sm:px-6 py-12 sm:py-16 animate-fade-up">
        <div className="rounded-2xl bg-white border border-slate-200 shadow-sm p-6 sm:p-10 space-y-6 text-center">
          <div className="w-12 h-12 rounded-xl bg-blue-50 border border-blue-200 flex items-center justify-center mx-auto">
            <ShieldCheck className="w-6 h-6 text-[#2563EB]" />
          </div>
          <div className="space-y-2">
            <h1 className="text-2xl font-extrabold text-[#0F172A] tracking-tight font-['Outfit']">
              {t(lang, 'Diamond+ Administrator Portal', 'Espace Administrateur Diamond+')}
            </h1>
            <p className="text-sm text-slate-600 max-w-md mx-auto leading-relaxed">
              {t(
                lang,
                `This portal is strictly reserved for the primary administrator (${BOOTSTRAPPED_ADMIN_EMAIL}) to edit the Downloader code, app version, pricing, and manage resellers by MAC Address & Device Key.`,
                `Cet espace est strictement réservé à l’administrateur principal (${BOOTSTRAPPED_ADMIN_EMAIL}) pour modifier le code Downloader, la version de l’application, les prix, et gérer les revendeurs par Adresse MAC & Device Key.`
              )}
            </p>
          </div>
          {authUser ? (
            <div className="rounded-xl bg-red-50 border border-red-300 px-5 py-4 text-xs text-red-900">
              {t(lang, 'Currently signed in as', 'Connecté actuellement avec')}{' '}
              <span className="font-mono font-bold">{authUser.email}</span>.{' '}
              {t(
                lang,
                'Sign out and sign in with',
                'Déconnectez-vous puis connectez-vous avec'
              )}{' '}
              <span className="font-mono font-bold">{BOOTSTRAPPED_ADMIN_EMAIL}</span>.
            </div>
          ) : (
            <button
              type="button"
              onClick={() => void onSignInGoogle()}
              className="inline-flex items-center justify-center gap-2 px-6 py-3 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-bold rounded-xl transition-colors cursor-pointer"
            >
              {t(lang, 'Administrator Google Sign-In', 'Connexion Administrateur Google')}
            </button>
          )}
        </div>
      </section>
    );
  }

  // =========================================================================
  // HANDLERS
  // =========================================================================
  const handleSavePortalSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingSettings(true);
    try {
      const updated = await savePortalSettingsAdmin(settingsForm);
      setSettingsForm(updated);
      onPortalSettingsUpdated?.(updated);
      notify(
        'ok',
        `Paramètres du site enregistrés : Code Downloader ${updated.downloaderCode} · Version ${updated.appVersion} · Prix 1 An ${updated.priceYearlyMad} / À vie ${updated.priceLifetimeMad}.`
      );
    } catch (err) {
      notify(
        'error',
        err instanceof Error ? err.message : 'Erreur lors de la sauvegarde des paramètres.'
      );
    } finally {
      setSavingSettings(false);
    }
  };

  const handleCreateOrCreditTerminal = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!authUser) return;
    if (!isValidMac(termMac)) {
      notify('error', 'Adresse MAC Revendeur invalide (format XX:XX:XX:XX:XX:XX).');
      return;
    }
    if (!isValidDeviceKey(termKey)) {
      notify('error', 'La Device Key Revendeur doit comporter exactement 6 chiffres.');
      return;
    }
    if (!termName.trim()) {
      notify('error', 'Veuillez indiquer le nom ou la boutique du revendeur.');
      return;
    }

    const creditsNum = Math.max(0, Math.floor(Number(termCredits) || 0));
    setCreatingTerminal(true);
    try {
      const terminal = await createOrUpdateResellerTerminalAdmin(authUser, {
        macAddress: termMac,
        deviceKey: termKey,
        displayName: termName.trim(),
        email: '',
        phone: termPhone,
        credits: creditsNum,
        note: termNote,
      });
      notify(
        'ok',
        `Terminal revendeur enregistré : ${terminal.displayName} · MAC ${terminal.macAddress} · Device Key ${terminal.deviceKey} (Solde : ${terminal.credits} crédits).`
      );
      setTermName('');
      setTermPhone('');
      setTermNote('');
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur création terminal revendeur.');
    } finally {
      setCreatingTerminal(false);
    }
  };

  const handleAdjustTerminalCredits = async (term: ResellerTerminal, delta: number) => {
    if (!authUser) return;
    setMutating(true);
    try {
      const newBal = await adjustResellerTerminalCreditsAdmin(authUser, {
        terminal: term,
        deltaCredits: delta,
        note: delta > 0 ? 'Vente crédits Admin (MAC+Key)' : 'Retrait crédits Admin (MAC+Key)',
      });
      notify(
        'ok',
        `Solde de ${term.displayName} (${term.macAddress}) mis à jour : ${newBal} crédits.`
      );
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur ajustement crédits terminal.');
    } finally {
      setMutating(false);
    }
  };

  const handleToggleTerminalBlock = async (term: ResellerTerminal) => {
    setMutating(true);
    try {
      const nextBlocked = !term.isBlocked;
      await setResellerTerminalBlockStatusAdmin({
        syncId: term.syncId,
        isBlocked: nextBlocked,
        blockedReason: nextBlocked ? 'Compte suspendu par l’administrateur' : '',
      });
      notify(
        'ok',
        nextBlocked
          ? `Terminal revendeur ${term.macAddress} bloqué.`
          : `Terminal revendeur ${term.macAddress} débloqué.`
      );
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur statut terminal.');
    } finally {
      setMutating(false);
    }
  };

  const handleDeleteTerminal = async (term: ResellerTerminal) => {
    setMutating(true);
    try {
      await deleteResellerTerminalAdmin(term.syncId);
      notify('ok', `Terminal revendeur ${term.macAddress} supprimé.`);
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur suppression terminal.');
    } finally {
      setMutating(false);
    }
  };

  const handleCreateReseller = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!authUser) return;
    const cleanEmail = newEmail.trim().toLowerCase();
    const cleanName = newName.trim();
    const creditsNum = Math.max(0, Math.floor(Number(newCredits) || 0));

    if (!cleanName || !cleanEmail.includes('@')) {
      notify('error', 'Veuillez renseigner un nom et une adresse Gmail valide pour le revendeur.');
      return;
    }

    setCreatingReseller(true);
    try {
      const res = await createResellerAccountAdmin(authUser, {
        email: cleanEmail,
        displayName: cleanName,
        credits: creditsNum,
        phone: newPhone,
        note: newNote,
      });
      setNewName('');
      setNewEmail('');
      setNewCredits('25');
      setNewPhone('');
      setNewNote('');
      notify(
        'ok',
        res.mode === 'updated_existing'
          ? `Revendeur ${res.email} mis à jour (+${creditsNum} crédits attribués depuis votre réserve infinie).`
          : `Nouveau revendeur ${res.email} créé avec ${creditsNum} crédits.`
      );
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur création revendeur.');
    } finally {
      setCreatingReseller(false);
    }
  };

  const handleConfirmAdjustCredits = async (deltaOverride?: number) => {
    if (!authUser || !creditModalTarget) return;
    const delta = deltaOverride ?? Math.floor(Number(creditDeltaInput) || 0);
    if (delta === 0) {
      notify('error', 'Veuillez indiquer un nombre de crédits différent de 0.');
      return;
    }
    setMutating(true);
    try {
      const newBal = await adjustResellerCreditsAdmin(authUser, {
        targetType: creditModalTarget.targetType,
        targetId: creditModalTarget.targetId,
        targetEmail: creditModalTarget.email,
        targetName: creditModalTarget.displayName,
        currentCredits: creditModalTarget.credits,
        deltaCredits: delta,
        note: creditNoteInput || (delta > 0 ? 'Vente de crédits' : 'Retrait de crédits'),
      });
      notify(
        'ok',
        `Solde de ${creditModalTarget.displayName} mis à jour (${delta > 0 ? `+${delta}` : delta} cr. → Nouveau solde : ${newBal}).`
      );
      setCreditModalTarget(null);
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur ajustement crédits.');
    } finally {
      setMutating(false);
    }
  };

  const handleConfirmBlockToggle = async (
    target: UnifiedResellerRow,
    nextBlocked: boolean,
    reason: string
  ) => {
    setMutating(true);
    try {
      await setResellerBlockStatusAdmin({
        targetType: target.targetType,
        targetId: target.targetId,
        isBlocked: nextBlocked,
        blockedReason: reason,
      });
      notify(
        'ok',
        nextBlocked
          ? `Revendeur ${target.displayName} bloqué.`
          : `Revendeur ${target.displayName} débloqué avec succès.`
      );
      setBlockModalTarget(null);
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur lors de la mise à jour du statut.');
    } finally {
      setMutating(false);
    }
  };

  const handleDeleteReseller = async (target: UnifiedResellerRow) => {
    setMutating(true);
    try {
      await deleteResellerOrInviteAdmin(target.targetType, target.targetId);
      notify('ok', `Compte revendeur ${target.displayName} supprimé.`);
      await refreshAdminData();
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur suppression revendeur.');
    } finally {
      setMutating(false);
    }
  };

  const handleQuickAdminActivate = async (plan: 'active_yearly' | 'active_lifetime') => {
    if (!isValidMac(quickMac)) {
      notify('error', 'Adresse MAC invalide. Format attendu : XX:XX:XX:XX:XX:XX');
      return;
    }
    setMutating(true);
    try {
      const res = await onActivateMac({
        macAddress: quickMac,
        deviceKey: quickKey,
        plan,
        note: quickNote || 'Activation Administrateur (∞)',
      });
      notify(res.ok ? 'ok' : 'error', res.message);
      if (res.ok) {
        setQuickNote('');
      }
    } finally {
      setMutating(false);
    }
  };

  const handleMessageStatus = async (id: string, status: ContactMessageStatus) => {
    try {
      await updateContactMessageStatusAdmin(id, status);
      setMessages((prev) => prev.map((m) => (m.id === id ? { ...m, status } : m)));
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur statut message.');
    }
  };

  const handleDeleteMessage = async (id: string) => {
    try {
      await deleteContactMessageAdmin(id);
      setMessages((prev) => prev.filter((m) => m.id !== id));
      notify('ok', 'Message supprimé.');
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Erreur suppression message.');
    }
  };

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-8 sm:py-10 space-y-8 animate-fade-up">
      {/* Header */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-bold uppercase tracking-wider text-[#2563EB]">
            {t(lang, 'Super-Admin Console', 'Console Super-Administrateur')} · {authUser?.email}
          </div>
          <h1 className="text-2xl sm:text-4xl font-extrabold text-[#0F172A] tracking-tight font-['Outfit']">
            {t(
              lang,
              'Diamond+ Administration · Settings, Pricing & Resellers',
              'Administration Diamond+ · Paramètres, Prix & Revendeurs'
            )}
          </h1>
          <p className="text-sm sm:text-base text-slate-600 max-w-2xl leading-relaxed">
            {t(
              lang,
              'Update the Downloader code, app version, license pricing, and site information, or manage resellers with MAC Address & Device Key.',
              'Modifiez le code Downloader, la version de l’application, les prix des licences et les informations du site, ou créez des comptes revendeurs avec Adresse MAC & Device Key.'
            )}
          </p>
        </div>

        <button
          type="button"
          onClick={() => void refreshAdminData()}
          disabled={loading}
          className="inline-flex items-center gap-2 px-4 py-2.5 bg-white hover:bg-slate-50 border border-slate-200 shadow-xs text-xs font-bold text-[#0F172A] rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
        >
          <RefreshCw className={`w-4 h-4 text-[#2563EB] ${loading ? 'animate-spin' : ''}`} />
          {t(lang, 'Refresh Firestore', 'Actualiser Firestore')}
        </button>
      </div>

      {/* KPI Strip */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
        <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t(lang, 'Administrator Credits', 'Crédits Administrateur')}</span>
            <InfinityIcon className="w-4 h-4 text-[#2563EB]" />
          </div>
          <div className="text-3xl font-extrabold text-[#2563EB] font-mono tabular-nums flex items-baseline gap-2">
            <span>∞</span>
            <span className="text-sm font-sans font-bold text-[#0F172A]">
              {t(lang, 'Unlimited', 'Illimité')}
            </span>
          </div>
          <div className="text-xs text-slate-500">
            {t(lang, '0 credits deducted on your activations', '0 crédit débité sur vos activations')}
          </div>
        </div>

        <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t(lang, 'Downloader Code & Version', 'Code Downloader & Version')}</span>
            <Settings className="w-4 h-4 text-[#2563EB]" />
          </div>
          <div className="text-2xl font-extrabold text-[#0F172A] font-mono tabular-nums">
            {portalSettings.downloaderCode}{' '}
            <span className="text-sm font-bold text-[#2563EB]">({portalSettings.appVersion})</span>
          </div>
          <div className="text-xs text-slate-500">
            1 Yr: {portalSettings.priceYearlyMad} · Lifetime: {portalSettings.priceLifetimeMad}
          </div>
        </div>

        <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t(lang, 'Resellers (MAC+Key & Gmail)', 'Revendeurs (MAC+Key & Gmail)')}</span>
            <Users className="w-4 h-4 text-[#2563EB]" />
          </div>
          <div className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
            {totalResellerCount}
          </div>
          <div className="text-xs text-slate-500">
            {resellerTerminals.length} MAC+Key ·{' '}
            <span className={blockedResellerCount > 0 ? 'text-red-600 font-bold' : ''}>
              {blockedResellerCount} {t(lang, 'blocked', 'bloqué(s)')}
            </span>
          </div>
        </div>

        <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-bold uppercase tracking-wider text-slate-500">
            <span>{t(lang, 'Contact Messages', 'Messages Contact')}</span>
            <MessageSquare className="w-4 h-4 text-[#2563EB]" />
          </div>
          <div className="text-3xl font-extrabold text-[#0F172A] font-mono tabular-nums">
            {messages.length}
          </div>
          <div className="text-xs text-slate-500">
            <span className={unreadMessagesCount > 0 ? 'text-amber-700 font-bold' : ''}>
              {unreadMessagesCount} {t(lang, 'new', 'nouveau(x)')}
            </span>
          </div>
        </div>
      </div>

      {/* Feedback Banner */}
      {feedback && (
        <div
          className={`rounded-xl px-5 py-4 text-sm font-medium border flex items-center gap-2.5 ${
            feedback.type === 'ok'
              ? 'bg-emerald-50 border-emerald-300 text-emerald-900'
              : 'bg-red-50 border-red-300 text-red-900'
          }`}
        >
          <Check className="w-4 h-4 shrink-0" />
          <span>{feedback.text}</span>
        </div>
      )}

      {/* Navigation Tabs */}
      <div className="flex flex-wrap items-center gap-1.5 p-1.5 bg-[#F8FAFC] border border-slate-200 rounded-xl w-full sm:w-fit">
        {(
          [
            ['settings', t(lang, 'Site Settings, Pricing & Version', 'Paramètres Site, Prix & Version')],
            ['resellers', `${t(lang, 'MAC+Key Resellers', 'Revendeurs MAC+Key')} (${resellerTerminals.length})`],
            ['devices', `${t(lang, 'Devices & Users', 'Appareils & Utilisateurs')} (${allAdminDevices.length})`],
            ['messages', `${t(lang, 'Contact Messages', 'Messages Contact')} (${unreadMessagesCount})`],
            ['gmail', t(lang, 'Gmail Inbox', 'Boîte Gmail')],
            ['history', t(lang, 'History', 'Historique')],
          ] as const
        ).map(([id, label]) => (
          <button
            key={id}
            type="button"
            onClick={() => setActiveTab(id)}
            className={`px-3.5 sm:px-4 py-2.5 text-xs sm:text-sm font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              activeTab === id
                ? 'bg-[#2563EB] text-white shadow-xs'
                : 'text-slate-600 hover:text-[#0F172A]'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* =================================================================== */}
      {/* TAB 0: PORTAL SETTINGS (DOWNLOADER CODE, VERSION, PRICES, INFO)     */}
      {/* =================================================================== */}
      {activeTab === 'settings' && (
        <form
          onSubmit={handleSavePortalSettings}
          className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 sm:p-8 space-y-6"
        >
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-slate-200 pb-5">
            <div className="space-y-1">
              <div className="inline-flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#2563EB]">
                <Settings className="w-4 h-4" />
                Configuration Globale du Site &amp; de l’Application
              </div>
              <h2 className="text-xl sm:text-2xl font-extrabold text-[#0F172A] font-['Outfit']">
                Changer le Code Downloader, la Version APK, les Prix et les Informations
              </h2>
              <p className="text-sm text-slate-600">
                Toutes les modifications enregistrées ici sont synchronisées instantanément sur
                l’ensemble du site web (Page d’accueil, Activation, Playlists et Contact).
              </p>
            </div>

            <button
              type="submit"
              disabled={savingSettings}
              className="inline-flex items-center gap-2 px-6 py-3 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-sm font-bold rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer shadow-xs"
            >
              <Save className="w-4 h-4" />
              {savingSettings ? 'Enregistrement...' : 'Enregistrer les Paramètres'}
            </button>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
            {/* Application & Downloader Section */}
            <div className="rounded-xl bg-[#F8FAFC] border border-slate-200 p-5 space-y-4">
              <h3 className="text-base font-extrabold text-[#0F172A] font-['Outfit']">
                1. Application TV &amp; Code Downloader
              </h3>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Code Downloader Officiel
                </label>
                <input
                  type="text"
                  required
                  maxLength={20}
                  value={settingsForm.downloaderCode}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, downloaderCode: e.target.value }))
                  }
                  placeholder="4176351"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-base font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Version de l’Application (affichée sur le site)
                </label>
                <input
                  type="text"
                  required
                  maxLength={32}
                  value={settingsForm.appVersion}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, appVersion: e.target.value }))
                  }
                  placeholder="v4.5.0"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Lien Direct APK (URL de téléchargement)
                </label>
                <input
                  type="url"
                  required
                  maxLength={2000}
                  value={settingsForm.apkDownloadUrl}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, apkDownloadUrl: e.target.value }))
                  }
                  placeholder="https://github.com/..."
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-xs font-mono text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Jours d’Essai Gratuit (Trial Days)
                </label>
                <input
                  type="number"
                  min={1}
                  max={365}
                  required
                  value={settingsForm.trialDays}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({
                      ...prev,
                      trialDays: Math.max(1, Math.min(365, Number(e.target.value) || 15)),
                    }))
                  }
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>
            </div>

            {/* Pricing Section */}
            <div className="rounded-xl bg-[#F8FAFC] border border-slate-200 p-5 space-y-4">
              <h3 className="text-base font-extrabold text-[#0F172A] font-['Outfit']">
                2. Prix des Licences (1 An &amp; À vie)
              </h3>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Prix Licence 1 An (MAD / Dirhams)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceYearlyMad}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceYearlyMad: e.target.value }))
                  }
                  placeholder="40,00 MAD"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Prix Licence 1 An (EUR / Euros)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceYearlyEur}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceYearlyEur: e.target.value }))
                  }
                  placeholder="7,99 €"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Prix Licence À vie / Lifetime (MAD)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceLifetimeMad}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceLifetimeMad: e.target.value }))
                  }
                  placeholder="114,99 MAD"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Prix Licence À vie / Lifetime (EUR)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceLifetimeEur}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceLifetimeEur: e.target.value }))
                  }
                  placeholder="14,99 €"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A]"
                />
              </div>
            </div>

            {/* Contact & Announcement Information Section */}
            <div className="rounded-xl bg-[#F8FAFC] border border-slate-200 p-5 space-y-4">
              <h3 className="text-base font-extrabold text-[#0F172A] font-['Outfit']">
                3. Informations &amp; Contact du Site
              </h3>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Numéro WhatsApp Officiel
                </label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={settingsForm.supportWhatsapp}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, supportWhatsapp: e.target.value }))
                  }
                  placeholder="+212 600 000 000"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono font-bold text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Email de Contact &amp; Support
                </label>
                <input
                  type="email"
                  required
                  maxLength={120}
                  value={settingsForm.supportEmail}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, supportEmail: e.target.value }))
                  }
                  placeholder="startime.iptv@gmail.com"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm font-mono text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Information / Annonce affichée sur l’accueil
                </label>
                <textarea
                  rows={4}
                  maxLength={500}
                  value={settingsForm.announcementText}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, announcementText: e.target.value }))
                  }
                  placeholder="Texte d’information affiché en haut de la page d’accueil..."
                  className="w-full px-3.5 py-2.5 rounded-lg bg-white border border-slate-300 focus:border-[#2563EB] focus:outline-none text-sm text-[#0F172A] leading-relaxed"
                />
              </div>
            </div>
          </div>
        </form>
      )}

      {/* =================================================================== */}
      {/* TAB 1: RESELLERS (MAC + DEVICE KEY TERMINALS & GMAIL RESELLERS)     */}
      {/* =================================================================== */}
      {activeTab === 'resellers' && (
        <div className="space-y-8">
          {/* Create / Recharge Reseller Terminal by MAC Address + Device Key */}
          <form
            onSubmit={handleCreateOrCreditTerminal}
            className="rounded-2xl bg-white border-2 border-blue-200 shadow-xs p-6 sm:p-7 space-y-5"
          >
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <KeyRound className="w-5 h-5 text-[#2563EB]" />
                <div>
                  <h2 className="text-xl font-extrabold text-[#0F172A] font-['Outfit']">
                    Créer / Recharger un Revendeur avec Adresse MAC &amp; Device Key
                  </h2>
                  <p className="text-xs text-slate-600">
                    Le revendeur se connecte sur « Activation &amp; Revendeur » avec cette Adresse
                    MAC et cette Device Key pour activer des clients et vendre des crédits.
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => {
                  setTermMac(generateRandomMacAddress());
                  setTermKey(generateRandomDeviceKey());
                }}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-blue-50 hover:bg-blue-100 border border-blue-200 text-[#2563EB] text-xs font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                <Dices className="w-4 h-4" />
                Générer MAC &amp; Clé aléatoires
              </button>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">
                  Nom / Boutique du revendeur
                </label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={termName}
                  onChange={(e) => setTermName(e.target.value)}
                  placeholder="Ex: Revendeur Casablanca"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-medium text-[#0F172A]"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Adresse MAC Revendeur</label>
                <input
                  type="text"
                  required
                  maxLength={17}
                  value={termMac}
                  onChange={(e) => setTermMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:55:66:77"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Device Key (6 chiffres)</label>
                <input
                  type="text"
                  required
                  inputMode="numeric"
                  maxLength={6}
                  value={termKey}
                  onChange={(e) => setTermKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder="654321"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Crédits à attribuer</label>
                <input
                  type="number"
                  min={0}
                  max={1000000}
                  value={termCredits}
                  onChange={(e) => setTermCredits(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Téléphone / Note</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={termPhone}
                  onChange={(e) => setTermPhone(e.target.value)}
                  placeholder="+212 6..."
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
                />
              </div>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-4 pt-3 border-t border-slate-200">
              <div className="flex flex-wrap items-center gap-2 text-xs font-bold text-slate-600">
                <span>Packs rapides :</span>
                {[10, 25, 50, 100, 250].map((pack) => (
                  <button
                    key={pack}
                    type="button"
                    onClick={() => setTermCredits(String(pack))}
                    className={`px-2.5 py-1 rounded-md border text-xs font-mono font-bold tabular-nums cursor-pointer transition-colors ${
                      termCredits === String(pack)
                        ? 'bg-[#2563EB] border-[#2563EB] text-white'
                        : 'bg-[#F8FAFC] border-slate-300 text-slate-700 hover:bg-slate-100'
                    }`}
                  >
                    {pack} cr.
                  </button>
                ))}
              </div>

              <button
                type="submit"
                disabled={creatingTerminal}
                className="inline-flex items-center gap-2 px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer shadow-xs"
              >
                <Plus className="w-4 h-4" />
                {creatingTerminal
                  ? 'Enregistrement...'
                  : 'Créer / Créditer ce Revendeur (MAC + Key)'}
              </button>
            </div>
          </form>

          {/* MAC + Device Key Reseller Terminals Table */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
            <div className="p-6 border-b border-slate-200 flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div>
                <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                  Terminaux Revendeurs par Adresse MAC &amp; Device Key ({filteredTerminals.length})
                </h2>
                <p className="text-xs text-slate-600 mt-0.5">
                  Ces revendeurs se connectent directement avec leur Adresse MAC et leur Device Key à
                  6 chiffres pour vendre des crédits et activer des clients.
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative">
                  <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={resellerSearch}
                    onChange={(e) => setResellerSearch(e.target.value)}
                    placeholder="Rechercher MAC, clé, nom..."
                    className="pl-9 pr-3.5 py-2 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-xs text-[#0F172A] w-56"
                  />
                </div>
                <div className="inline-flex items-center p-1 bg-[#F8FAFC] border border-slate-200 rounded-lg">
                  {(
                    [
                      ['all', 'Tous'],
                      ['active', 'Actifs'],
                      ['blocked', 'Bloqués'],
                    ] as const
                  ).map(([val, label]) => (
                    <button
                      key={val}
                      type="button"
                      onClick={() => setResellerFilter(val)}
                      className={`px-3 py-1.5 text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer ${
                        resellerFilter === val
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
                    <th className="py-3.5 px-6">Boutique / Revendeur</th>
                    <th className="py-3.5 px-4">Adresse MAC Login</th>
                    <th className="py-3.5 px-4">Device Key Login</th>
                    <th className="py-3.5 px-4">Statut</th>
                    <th className="py-3.5 px-4 text-right">Solde Crédits</th>
                    <th className="py-3.5 px-6 text-right">Actions rapides</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-sm">
                  {filteredTerminals.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-sm text-slate-500">
                        Aucun terminal revendeur MAC + Device Key trouvé.
                      </td>
                    </tr>
                  ) : (
                    filteredTerminals.map((term) => (
                      <tr key={term.syncId} className="hover:bg-slate-50">
                        <td className="py-4 px-6">
                          <div className="font-bold text-[#0F172A]">{term.displayName}</div>
                          {term.phone && (
                            <div className="text-xs text-slate-500">{term.phone}</div>
                          )}
                        </td>
                        <td className="py-4 px-4 font-mono font-bold text-[#0F172A] tabular-nums">
                          {term.macAddress}
                        </td>
                        <td className="py-4 px-4 font-mono font-bold text-[#2563EB] tabular-nums">
                          {term.deviceKey}
                        </td>
                        <td className="py-4 px-4 text-xs font-bold">
                          <span className={term.isBlocked ? 'text-red-600' : 'text-emerald-700'}>
                            {term.isBlocked ? 'Bloqué' : 'Actif'}
                          </span>
                        </td>
                        <td className="py-4 px-4 text-right font-mono text-base font-extrabold text-[#0F172A] tabular-nums">
                          {term.credits} cr.
                        </td>
                        <td className="py-4 px-6 text-right">
                          <div className="inline-flex items-center gap-1.5">
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleAdjustTerminalCredits(term, 10)}
                              className="px-2.5 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-bold rounded-md cursor-pointer"
                            >
                              +10 cr.
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleAdjustTerminalCredits(term, 50)}
                              className="px-2.5 py-1.5 bg-blue-50 hover:bg-blue-100 border border-blue-200 text-[#2563EB] text-xs font-bold rounded-md cursor-pointer"
                            >
                              +50 cr.
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleAdjustTerminalCredits(term, -10)}
                              className="px-2.5 py-1.5 bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-bold rounded-md cursor-pointer"
                            >
                              -10
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleToggleTerminalBlock(term)}
                              className={`px-2.5 py-1.5 text-xs font-bold rounded-md cursor-pointer ${
                                term.isBlocked
                                  ? 'bg-emerald-50 border border-emerald-300 text-emerald-800'
                                  : 'bg-red-50 border border-red-200 text-red-700'
                              }`}
                            >
                              {term.isBlocked ? 'Débloquer' : 'Bloquer'}
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleDeleteTerminal(term)}
                              className="p-1.5 bg-slate-100 hover:bg-red-50 text-slate-500 hover:text-red-600 rounded-md cursor-pointer"
                              title="Supprimer ce terminal revendeur"
                            >
                              <Trash2 className="w-4 h-4" />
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

          {/* Create Gmail Reseller Form */}
          <form
            onSubmit={handleCreateReseller}
            className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 sm:p-7 space-y-5"
          >
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <UserPlus className="w-5 h-5 text-[#2563EB]" />
                <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                  Créer aussi un revendeur par compte Gmail ({filteredResellers.length})
                </h2>
              </div>
              <span className="text-xs text-slate-500">
                Optionnel · Pour les revendeurs qui se connectent avec Google
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Nom / Boutique</label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={newName}
                  onChange={(e) => setNewName(e.target.value)}
                  placeholder="Ex: Boutique Atlas TV"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Adresse Gmail</label>
                <input
                  type="email"
                  required
                  maxLength={120}
                  value={newEmail}
                  onChange={(e) => setNewEmail(e.target.value)}
                  placeholder="revendeur@gmail.com"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Crédits initiaux</label>
                <input
                  type="number"
                  min={0}
                  max={1000000}
                  value={newCredits}
                  onChange={(e) => setNewCredits(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Téléphone</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={newPhone}
                  onChange={(e) => setNewPhone(e.target.value)}
                  placeholder="+212 6..."
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
                />
              </div>

              <div className="md:col-span-2 flex items-end">
                <button
                  type="submit"
                  disabled={creatingReseller}
                  className="w-full py-2.5 px-4 bg-[#0F172A] hover:bg-slate-800 disabled:opacity-50 text-white text-xs font-bold rounded-lg transition-colors cursor-pointer"
                >
                  {creatingReseller ? 'Création...' : 'Ajouter Gmail'}
                </button>
              </div>
            </div>

            {filteredResellers.length > 0 && (
              <div className="overflow-x-auto pt-4 border-t border-slate-200">
                <table className="w-full text-left border-collapse">
                  <thead>
                    <tr className="border-b border-slate-200 text-xs font-bold text-slate-600">
                      <th className="py-2.5 px-4">Revendeur Gmail</th>
                      <th className="py-2.5 px-4">Statut</th>
                      <th className="py-2.5 px-4 text-right">Crédits</th>
                      <th className="py-2.5 px-4 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200 text-sm">
                    {filteredResellers.map((row) => (
                      <tr key={`${row.targetType}_${row.targetId}`}>
                        <td className="py-3 px-4">
                          <div className="font-bold text-[#0F172A]">{row.displayName}</div>
                          <div className="text-xs font-mono text-slate-500">{row.email}</div>
                        </td>
                        <td className="py-3 px-4 text-xs font-bold">
                          <span className={row.isBlocked ? 'text-red-600' : 'text-emerald-700'}>
                            {row.statusLabel}
                          </span>
                        </td>
                        <td className="py-3 px-4 text-right font-mono font-bold text-[#0F172A] tabular-nums">
                          {row.credits}
                        </td>
                        <td className="py-3 px-4 text-right">
                          <div className="inline-flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() => {
                                setCreditModalTarget(row);
                                setCreditDeltaInput('25');
                                setCreditNoteInput('Vente pack crédits');
                              }}
                              className="inline-flex items-center gap-1 px-2.5 py-1 bg-[#2563EB] text-white text-xs font-bold rounded-md cursor-pointer"
                            >
                              <Coins className="w-3.5 h-3.5" />
                              Crédits
                            </button>
                            {row.isBlocked ? (
                              <button
                                type="button"
                                onClick={() => void handleConfirmBlockToggle(row, false, '')}
                                className="px-2.5 py-1 bg-emerald-50 border border-emerald-300 text-emerald-800 text-xs font-bold rounded-md cursor-pointer"
                              >
                                <Unlock className="w-3.5 h-3.5 inline mr-1" />
                                Débloquer
                              </button>
                            ) : (
                              <button
                                type="button"
                                onClick={() => {
                                  setBlockModalTarget(row);
                                  setBlockReasonInput('Facture impayée — compte suspendu');
                                }}
                                className="px-2.5 py-1 bg-red-50 border border-red-200 text-red-700 text-xs font-bold rounded-md cursor-pointer"
                              >
                                Bloquer
                              </button>
                            )}
                            <button
                              type="button"
                              onClick={() => void handleDeleteReseller(row)}
                              className="p-1 text-slate-400 hover:text-red-600 cursor-pointer"
                            >
                              <Trash2 className="w-4 h-4" />
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </form>

          {/* Credit Sales Ledger */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
            <div className="p-6 border-b border-slate-200">
              <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                Journal des ventes &amp; transferts de crédits ({transfers.length})
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-slate-200 bg-[#F8FAFC] text-xs font-bold text-slate-600">
                    <th className="py-3 px-6">Date</th>
                    <th className="py-3 px-4">Revendeur</th>
                    <th className="py-3 px-4 text-right">Variation</th>
                    <th className="py-3 px-4 text-right">Nouveau solde</th>
                    <th className="py-3 px-6">Note</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-xs">
                  {transfers.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-8 px-6 text-center text-slate-500">
                        Aucune attribution de crédit enregistrée pour le moment.
                      </td>
                    </tr>
                  ) : (
                    transfers.slice(0, 25).map((tr) => (
                      <tr key={tr.id} className="hover:bg-slate-50">
                        <td className="py-3 px-6 font-mono text-slate-600 tabular-nums">
                          {new Date(tr.createdAt).toLocaleString('fr-FR')}
                        </td>
                        <td className="py-3 px-4">
                          <span className="text-[#0F172A] font-bold">{tr.targetName}</span>{' '}
                          <span className="text-slate-500 font-mono">({tr.targetEmail})</span>
                        </td>
                        <td
                          className={`py-3 px-4 text-right font-mono font-bold tabular-nums ${
                            tr.deltaCredits >= 0 ? 'text-emerald-700' : 'text-red-600'
                          }`}
                        >
                          {tr.deltaCredits >= 0 ? `+${tr.deltaCredits}` : tr.deltaCredits} cr.
                        </td>
                        <td className="py-3 px-4 text-right font-mono font-bold text-[#0F172A] tabular-nums">
                          {tr.newBalance} cr.
                        </td>
                        <td className="py-3 px-6 text-slate-600">{tr.note || '—'}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* =================================================================== */}
      {/* TAB 2: DEVICES & MAC/ID SYNC (INFINITE ADMIN ACTIVATION)            */}
      {/* =================================================================== */}
      {activeTab === 'devices' && (
        <div className="space-y-6">
          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs p-6 sm:p-7 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-xl font-extrabold text-[#0F172A] font-['Outfit']">
                Activation rapide Administrateur (Crédits ∞ Illimités)
              </h2>
              <span className="text-xs font-bold text-[#2563EB]">
                Synchronisation directe vers l’application Android (MAC + Device Key)
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Adresse MAC</label>
                <input
                  type="text"
                  maxLength={17}
                  value={quickMac}
                  onChange={(e) => setQuickMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>
              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Device Key (6 chiffres)</label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={quickKey}
                  onChange={(e) => setQuickKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder="688586"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-slate-700">Note client</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={quickNote}
                  onChange={(e) => setQuickNote(e.target.value)}
                  placeholder="Ex: Client Salon VIP"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
                />
              </div>
              <div className="md:col-span-4 flex items-center gap-2.5">
                <button
                  type="button"
                  disabled={mutating}
                  onClick={() => void handleQuickAdminActivate('active_yearly')}
                  className="flex-1 py-2.5 px-3 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  Activer 1 An (∞)
                </button>
                <button
                  type="button"
                  disabled={mutating}
                  onClick={() => void handleQuickAdminActivate('active_lifetime')}
                  className="flex-1 py-2.5 px-3 bg-amber-500 hover:bg-amber-600 text-slate-950 text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  Activer À vie (∞)
                </button>
              </div>
            </div>
          </div>

          <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
            <div className="p-5 sm:p-6 border-b border-slate-200 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div>
                <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                  {t(lang, 'Devices & Users', 'Appareils & Utilisateurs')} ({filteredDevices.length})
                </h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  {t(
                    lang,
                    'Administrator view: displays MAC addresses activated by the Administrator and by Resellers.',
                    'Vue Administrateur : affiche les adresses MAC activées par l’administrateur et celles activées par les revendeurs.'
                  )}
                </p>
              </div>
              <div className="relative w-full sm:w-64">
                <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={deviceSearch}
                  onChange={(e) => setDeviceSearch(e.target.value)}
                  placeholder={t(
                    lang,
                    'Search MAC or Device Key...',
                    'Rechercher MAC ou Device Key...'
                  )}
                  className="w-full pl-9 pr-3.5 py-2 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-xs text-[#0F172A]"
                />
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-slate-200 bg-[#F8FAFC] text-xs font-bold text-slate-600">
                    <th className="py-3.5 px-6">{t(lang, 'MAC Address', 'Adresse MAC')}</th>
                    <th className="py-3.5 px-4">Device Key</th>
                    <th className="py-3.5 px-4">{t(lang, 'License', 'Licence')}</th>
                    <th className="py-3.5 px-4">{t(lang, 'Activated By', 'Activé par')}</th>
                    <th className="py-3.5 px-4">{t(lang, 'Expiration', 'Expiration')}</th>
                    <th className="py-3.5 px-6 text-right">
                      {t(lang, 'Management & Sync', 'Gestion & Sync')}
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-sm">
                  {filteredDevices.map((dev) => (
                    <tr key={dev.id} className="hover:bg-slate-50">
                      <td className="py-3.5 px-6 font-mono font-bold text-[#0F172A] tabular-nums">
                        {dev.macAddress}
                      </td>
                      <td className="py-3.5 px-4 font-mono font-semibold text-slate-700 tabular-nums">
                        {dev.deviceKey}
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
                      <td className="py-3.5 px-4 text-xs font-semibold text-slate-700">
                        {getActivatedByLabel(dev)}
                      </td>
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
                            onClick={() => void onOpenDevicePlaylists(dev.macAddress, dev.deviceKey)}
                            className="px-2.5 py-1.5 bg-[#F8FAFC] hover:bg-slate-100 border border-slate-200 text-xs font-bold text-[#0F172A] rounded-md whitespace-nowrap cursor-pointer"
                          >
                            Playlists
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              const r = await onForceSyncDevice(dev);
                              notify(r.ok ? 'ok' : 'error', r.message);
                            }}
                            className="px-2.5 py-1.5 bg-blue-50 hover:bg-blue-100 border border-blue-200 text-xs font-bold text-[#2563EB] rounded-md whitespace-nowrap cursor-pointer"
                          >
                            Sync APK
                          </button>
                          {dev.licenseType !== 'active_lifetime' && (
                            <button
                              type="button"
                              onClick={async () => {
                                const r = await onActivateMac({
                                  macAddress: dev.macAddress,
                                  deviceKey: dev.deviceKey,
                                  plan: 'active_lifetime',
                                  note: 'Activation À vie Admin (∞)',
                                });
                                notify(r.ok ? 'ok' : 'error', r.message);
                              }}
                              className="px-2.5 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-xs font-bold text-white rounded-md whitespace-nowrap cursor-pointer"
                            >
                              {t(lang, 'Lifetime (∞)', 'À vie (∞)')}
                            </button>
                          )}
                          <button
                            type="button"
                            disabled={mutating}
                            onClick={async () => {
                              setMutating(true);
                              try {
                                await onDeleteDevice(dev);
                                notify(
                                  'ok',
                                  t(
                                    lang,
                                    `Device ${dev.macAddress} deleted.`,
                                    `Appareil ${dev.macAddress} supprimé.`
                                  )
                                );
                              } catch (err) {
                                notify(
                                  'error',
                                  err instanceof Error
                                    ? err.message
                                    : t(lang, 'Delete error.', 'Erreur suppression appareil.')
                                );
                              } finally {
                                setMutating(false);
                              }
                            }}
                            title={t(lang, 'Delete device', 'Supprimer cet appareil')}
                            className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-red-50 hover:bg-red-100 border border-red-200 text-xs font-bold text-red-700 rounded-md whitespace-nowrap cursor-pointer"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                            <span>{t(lang, 'Delete', 'Supprimer')}</span>
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* =================================================================== */}
      {/* TAB 3: CONTACT MESSAGES INBOX                                       */}
      {/* =================================================================== */}
      {activeTab === 'messages' && (
        <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
          <div className="p-6 border-b border-slate-200 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div className="flex items-center gap-2.5">
              <Inbox className="w-5 h-5 text-[#2563EB]" />
              <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                Demandes reçues via « Contactez-nous » ({filteredMessages.length})
              </h2>
            </div>
            <div className="inline-flex items-center p-1 bg-[#F8FAFC] border border-slate-200 rounded-lg">
              {(
                [
                  ['all', 'Tous'],
                  ['new', 'Nouveaux'],
                  ['read', 'Lus'],
                  ['replied', 'Répondus'],
                ] as const
              ).map(([val, label]) => (
                <button
                  key={val}
                  type="button"
                  onClick={() => setMsgFilter(val)}
                  className={`px-3 py-1.5 text-xs font-bold rounded-md transition-colors whitespace-nowrap cursor-pointer ${
                    msgFilter === val
                      ? 'bg-[#2563EB] text-white'
                      : 'text-slate-600 hover:text-[#0F172A]'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {filteredMessages.length === 0 ? (
            <div className="p-12 text-center text-sm text-slate-500">
              Aucun message client dans cette catégorie.
            </div>
          ) : (
            <div className="divide-y divide-slate-200">
              {filteredMessages.map((msg) => (
                <div key={msg.id} className="p-6 space-y-3 hover:bg-slate-50 transition-colors">
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                    <div className="space-y-0.5">
                      <div className="flex flex-wrap items-center gap-2 text-sm">
                        <span className="font-extrabold text-[#0F172A]">{msg.subject}</span>
                        <span className="text-slate-400">·</span>
                        <span
                          className={`text-xs font-bold ${
                            msg.status === 'new'
                              ? 'text-amber-700'
                              : msg.status === 'replied'
                                ? 'text-emerald-700'
                                : 'text-slate-500'
                          }`}
                        >
                          {msg.status === 'new'
                            ? 'Nouveau'
                            : msg.status === 'replied'
                              ? 'Répondu'
                              : 'Lu'}
                        </span>
                      </div>
                      <div className="text-xs text-slate-600">
                        De <span className="text-[#0F172A] font-bold">{msg.name}</span> (
                        <span className="font-mono">{msg.email}</span>)
                        {msg.phone ? ` · Tél : ${msg.phone}` : ''}
                        {msg.macAddress ? ` · MAC : ${msg.macAddress}` : ''}
                      </div>
                    </div>
                    <div className="text-xs font-mono text-slate-500 tabular-nums">
                      {new Date(msg.createdAt).toLocaleString('fr-FR')}
                    </div>
                  </div>

                  <p className="text-sm text-slate-700 leading-relaxed whitespace-pre-wrap">
                    {msg.message}
                  </p>

                  <div className="flex flex-wrap items-center gap-2 pt-2">
                    <a
                      href={`mailto:${msg.email}?subject=${encodeURIComponent(`Re: ${msg.subject}`)}`}
                      onClick={() => void handleMessageStatus(msg.id, 'replied')}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-bold rounded-md transition-colors"
                    >
                      <Mail className="w-3.5 h-3.5" />
                      Répondre par Email
                    </a>
                    {msg.status !== 'replied' && (
                      <button
                        type="button"
                        onClick={() => void handleMessageStatus(msg.id, 'replied')}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-emerald-50 hover:bg-emerald-100 border border-emerald-300 text-xs font-bold text-emerald-800 rounded-md cursor-pointer"
                      >
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        Marquer répondu
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setTermName(msg.name);
                        setTermPhone(msg.phone);
                        if (msg.macAddress && isValidMac(msg.macAddress)) {
                          setTermMac(formatMacInput(msg.macAddress));
                        }
                        setActiveTab('resellers');
                      }}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-blue-50 hover:bg-blue-100 border border-blue-200 text-xs font-bold text-[#2563EB] rounded-md cursor-pointer"
                    >
                      <UserPlus className="w-3.5 h-3.5" />
                      Créer comme revendeur MAC+Key
                    </button>
                    <button
                      type="button"
                      onClick={() => void handleDeleteMessage(msg.id)}
                      className="inline-flex items-center gap-1.5 px-2.5 py-1.5 bg-slate-100 hover:bg-red-50 text-xs text-slate-600 hover:text-red-600 rounded-md cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* =================================================================== */}
      {/* TAB 4: INTEGRATED ADMIN GMAIL WORKSPACE                             */}
      {/* =================================================================== */}
      {activeTab === 'gmail' && (
        <GmailWorkspacePortal
          authUser={authUser}
          gmailAccessToken={gmailAccessToken}
          devices={devices}
          onSignInGoogle={onSignInGoogle}
          onTokenExpired={onTokenExpired}
        />
      )}

      {/* =================================================================== */}
      {/* TAB 5: GLOBAL ACTIVATIONS AUDIT LOG                                 */}
      {/* =================================================================== */}
      {activeTab === 'history' && (
        <div className="rounded-2xl bg-white border border-slate-200 shadow-xs overflow-hidden">
          <div className="p-6 border-b border-slate-200">
            <h2 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
              Historique complet des activations ({activations.length})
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
                      Aucune activation enregistrée.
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
                      <td className="py-3 px-4 font-mono font-bold text-[#0F172A] tabular-nums">
                        {act.creditsUsed === 0 ? 'Admin (∞)' : `-${act.creditsUsed} cr.`}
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
      )}

      {/* =================================================================== */}
      {/* MODAL: SELL / ADJUST CREDITS FOR A GMAIL RESELLER                   */}
      {/* =================================================================== */}
      {creditModalTarget && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-xs flex items-center justify-center p-4"
        >
          <div className="w-full max-w-md rounded-2xl bg-white border border-slate-200 shadow-lg p-6 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-extrabold text-[#0F172A] font-['Outfit']">
                Vendre / Ajuster des crédits
              </h3>
              <button
                type="button"
                onClick={() => setCreditModalTarget(null)}
                className="p-1 text-slate-500 hover:text-[#0F172A] cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="rounded-xl bg-[#F8FAFC] border border-slate-200 p-4 space-y-1 text-xs">
              <div className="font-bold text-[#0F172A]">{creditModalTarget.displayName}</div>
              <div className="font-mono text-slate-600">{creditModalTarget.email}</div>
              <div className="text-slate-700 pt-1">
                Solde actuel :{' '}
                <span className="font-mono font-bold text-[#2563EB] tabular-nums">
                  {creditModalTarget.credits} crédits
                </span>
              </div>
            </div>

            <div className="flex flex-wrap gap-2">
              {[10, 25, 50, 100, -10].map((preset) => (
                <button
                  key={preset}
                  type="button"
                  onClick={() => setCreditDeltaInput(String(preset))}
                  className={`px-3 py-1.5 rounded-lg border text-xs font-mono font-bold tabular-nums cursor-pointer ${
                    creditDeltaInput === String(preset)
                      ? 'bg-[#2563EB] border-[#2563EB] text-white'
                      : 'bg-[#F8FAFC] border-slate-300 text-slate-700 hover:bg-slate-100'
                  }`}
                >
                  {preset > 0 ? `+${preset}` : preset}
                </button>
              ))}
            </div>

            <div className="space-y-3">
              <div className="space-y-1">
                <label className="text-xs font-bold text-slate-700">
                  Nombre de crédits à ajouter (ou négatif pour retirer)
                </label>
                <input
                  type="number"
                  value={creditDeltaInput}
                  onChange={(e) => setCreditDeltaInput(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>
              <div className="space-y-1">
                <label className="text-xs font-bold text-slate-700">Note / Référence paiement</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={creditNoteInput}
                  onChange={(e) => setCreditNoteInput(e.target.value)}
                  placeholder="Ex: Virement reçu — Pack 50 crédits"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-[#2563EB] focus:bg-white focus:outline-none text-sm text-[#0F172A]"
                />
              </div>
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setCreditModalTarget(null)}
                className="px-4 py-2 text-xs font-bold text-slate-600 hover:text-[#0F172A] cursor-pointer"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={mutating}
                onClick={() => void handleConfirmAdjustCredits()}
                className="px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-bold rounded-lg cursor-pointer"
              >
                {mutating ? 'Mise à jour...' : 'Valider les crédits'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* =================================================================== */}
      {/* MODAL: BLOCK RESELLER (UNPAID / SUSPENDED)                          */}
      {/* =================================================================== */}
      {blockModalTarget && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-xs flex items-center justify-center p-4"
        >
          <div className="w-full max-w-md rounded-2xl bg-white border border-slate-200 shadow-lg p-6 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-extrabold text-[#0F172A] flex items-center gap-2 font-['Outfit']">
                <Ban className="w-5 h-5 text-red-600" />
                Bloquer ce revendeur
              </h3>
              <button
                type="button"
                onClick={() => setBlockModalTarget(null)}
                className="p-1 text-slate-500 hover:text-[#0F172A] cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <p className="text-xs text-slate-600 leading-relaxed">
              Le revendeur{' '}
              <span className="font-bold text-[#0F172A]">{blockModalTarget.displayName}</span> (
              <span className="font-mono">{blockModalTarget.email}</span>) sera immédiatement bloqué
              côté serveur Firestore et ne pourra plus utiliser ses crédits ni activer d’appareils.
            </p>

            <div className="space-y-1.5">
              <label className="text-xs font-bold text-slate-700">
                Motif du blocage (affiché au revendeur)
              </label>
              <input
                type="text"
                maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                value={blockReasonInput}
                onChange={(e) => setBlockReasonInput(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-lg bg-[#F8FAFC] border border-slate-300 focus:border-red-500 focus:bg-white focus:outline-none text-sm text-[#0F172A]"
              />
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setBlockModalTarget(null)}
                className="px-4 py-2 text-xs font-bold text-slate-600 hover:text-[#0F172A] cursor-pointer"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={mutating}
                onClick={() =>
                  void handleConfirmBlockToggle(blockModalTarget, true, blockReasonInput)
                }
                className="inline-flex items-center gap-1.5 px-5 py-2.5 bg-red-600 hover:bg-red-700 disabled:opacity-50 text-white text-xs font-bold rounded-lg cursor-pointer"
              >
                <KeyRound className="w-3.5 h-3.5" />
                {mutating ? 'Blocage...' : 'Confirmer le blocage'}
              </button>
            </div>
          </div>
        </div>
      )}
    </section>
  );
};

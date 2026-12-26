import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Ban,
  Check,
  CheckCircle2,
  Coins,
  CreditCard,
  Crown,
  Dices,
  Download,
  FileSpreadsheet,
  Infinity as InfinityIcon,
  Inbox,
  KeyRound,
  Mail,
  MessageCircle,
  MessageSquare,
  Plus,
  RefreshCw,
  Save,
  Search,
  Settings,
  ShieldCheck,
  Trash2,
  Unlock,
  Upload,
  UserPlus,
  Users,
  Wallet,
  X,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEFAULT_PORTAL_SETTINGS,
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
  bulkImportCustomersAdmin,
  bulkImportResellerTerminalsAdmin,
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
import {
  downloadCustomersExcelTemplate,
  downloadResellersExcelTemplate,
  exportCustomersToExcel,
  exportResellersToExcel,
  parseCustomersFromExcelFile,
  parseResellersFromExcelFile,
} from '../lib/excelBackup';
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
  onRefreshWorkspace?: () => Promise<void>;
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
  lang = 'fr',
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
  onRefreshWorkspace,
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
  const [termMac, setTermMac] = useState('');
  const [termKey, setTermKey] = useState('');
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

  // Excel Import / Export state (Customers & Resellers)
  const customerFileInputRef = useRef<HTMLInputElement | null>(null);
  const resellerFileInputRef = useRef<HTMLInputElement | null>(null);
  const [customerFallbackPlan, setCustomerFallbackPlan] = useState<'active_yearly' | 'active_lifetime'>('active_yearly');
  const [resellerCreditMode, setResellerCreditMode] = useState<'set' | 'add'>('set');
  const [importingCustomers, setImportingCustomers] = useState(false);
  const [importingResellers, setImportingResellers] = useState(false);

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
        <div className="rounded-2xl diamond-glass diamond-gradient-border p-7 sm:p-10 space-y-6 text-center">
          <div className="w-12 h-12 rounded-xl bg-[#E2AF3B]/12 border border-[#E2AF3B]/35 flex items-center justify-center mx-auto">
            <ShieldCheck className="w-6 h-6 text-[#E2AF3B]" />
          </div>
          <div className="space-y-2">
            <h1 className="text-2xl font-extrabold text-white tracking-tight">
              {lang === 'en' ? (
                <>
                  <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span> Administrator Portal
                </>
              ) : (
                <>
                  Espace Administrateur <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span>
                </>
              )}
            </h1>
            <p className="text-sm text-[#9BA3B0] max-w-md mx-auto leading-relaxed">
              {t(
                lang,
                `This portal is strictly reserved for the primary administrator (${BOOTSTRAPPED_ADMIN_EMAIL}) to edit the Downloader code, app version, pricing, and manage resellers by MAC Address & Device Key.`,
                `Cet espace est strictement réservé à l’administrateur principal (${BOOTSTRAPPED_ADMIN_EMAIL}) pour modifier le code Downloader, la version de l’application, les prix, et gérer les revendeurs par Adresse MAC & Device Key.`
              )}
            </p>
          </div>
          {authUser ? (
            <div className="rounded-xl bg-rose-500/12 border border-rose-500/35 px-5 py-4 text-xs text-rose-200">
              {t(lang, 'Currently signed in as', 'Connecté actuellement avec')}{' '}
              <span className="font-mono font-bold text-white">{authUser.email}</span>.{' '}
              {t(
                lang,
                'Sign out and sign in with',
                'Déconnectez-vous puis connectez-vous avec'
              )}{' '}
              <span className="font-mono font-bold text-[#E2AF3B]">{BOOTSTRAPPED_ADMIN_EMAIL}</span>.
            </div>
          ) : (
            <button
              type="button"
              onClick={() => void onSignInGoogle()}
              className="inline-flex items-center justify-center gap-2 px-6 py-3 diamond-gradient-cta text-[#0D1017] text-sm font-bold rounded-xl transition-all cursor-pointer"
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
      const activeGateways = [
        updated.paymentStripeEnabled ? 'Stripe' : null,
        updated.paymentPaypalEnabled ? 'PayPal' : null,
        updated.paymentWhatsappEnabled ? 'WhatsApp' : null,
      ].filter(Boolean);
      const gatewaysLabel =
        activeGateways.length > 0 ? activeGateways.join(', ') : t(lang, 'None (Support fallback)', 'Aucun (Support)');
      notify(
        'ok',
        t(
          lang,
          `Settings saved: Downloader ${updated.downloaderCode} · ${updated.appVersion} · Active Payments: ${gatewaysLabel}.`,
          `Paramètres enregistrés : Downloader ${updated.downloaderCode} · ${updated.appVersion} · Paiements actifs : ${gatewaysLabel}.`
        )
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

  const handleExportCustomersExcel = () => {
    try {
      const count = exportCustomersToExcel(allAdminDevices);
      notify(
        'ok',
        t(
          lang,
          `Exported ${count} customer device(s) (MAC Address + Device Key + License) to Excel (.xlsx).`,
          `${count} appareil(s) client(s) exporté(s) (Adresse MAC + Device Key + Licence) au format Excel (.xlsx).`
        )
      );
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Excel export failed.');
    }
  };

  const handleImportCustomersFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !authUser) return;

    setImportingCustomers(true);
    try {
      const { rows, skipped } = await parseCustomersFromExcelFile(file, customerFallbackPlan);
      if (rows.length === 0) {
        notify(
          'error',
          skipped.length > 0
            ? `No valid rows found (${skipped[0].reason}).`
            : t(lang, 'No customer rows found in this file.', 'Aucune ligne client trouvée dans ce fichier.')
        );
        return;
      }

      const result = await bulkImportCustomersAdmin(authUser, rows, {
        existingDevices: allAdminDevices,
      });
      await onRefreshWorkspace?.();

      const totalOk = result.createdCount + result.updatedCount;
      const totalSkipped = skipped.length + result.failed.length;
      const firstIssue = skipped[0]?.reason || result.failed[0]?.reason || '';
      notify(
        totalOk > 0 ? 'ok' : 'error',
        t(
          lang,
          `Customer Excel import finished: ${result.createdCount} restored/added, ${result.updatedCount} reactivated/updated${totalSkipped > 0 ? `, ${totalSkipped} skipped (${firstIssue})` : ''}.`,
          `Import Excel clients terminé : ${result.createdCount} restauré(s)/ajouté(s), ${result.updatedCount} réactivé(s)/mis à jour${totalSkipped > 0 ? `, ${totalSkipped} ignoré(s) (${firstIssue})` : ''}.`
        )
      );
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Customer Excel import failed.');
    } finally {
      setImportingCustomers(false);
    }
  };

  const handleExportResellersExcel = () => {
    try {
      const gmailRows = unifiedResellers
        .filter((r) => r.role !== 'admin')
        .map((r) => ({
          displayName: r.displayName,
          email: r.email,
          credits: r.credits,
          isBlocked: r.isBlocked,
          blockedReason: r.blockedReason,
          phone: r.phone,
          note: r.note,
          statusLabel: r.statusLabel,
        }));
      const count = exportResellersToExcel(resellerTerminals, gmailRows);
      notify(
        'ok',
        t(
          lang,
          `Exported ${count} reseller account(s) (MAC + Device Key + Credits) to Excel (.xlsx).`,
          `${count} compte(s) revendeur(s) exporté(s) (MAC + Device Key + Crédits) au format Excel (.xlsx).`
        )
      );
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Reseller Excel export failed.');
    }
  };

  const handleImportResellersFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !authUser) return;

    setImportingResellers(true);
    try {
      const { rows, skipped } = await parseResellersFromExcelFile(file);
      if (rows.length === 0) {
        notify(
          'error',
          skipped.length > 0
            ? `No valid reseller rows found (${skipped[0].reason}).`
            : t(lang, 'No reseller rows found in this file.', 'Aucune ligne revendeur trouvée dans ce fichier.')
        );
        return;
      }

      const result = await bulkImportResellerTerminalsAdmin(authUser, rows, {
        creditMode: resellerCreditMode,
      });
      await refreshAdminData();

      const totalOk = result.createdCount + result.updatedCount;
      const totalSkipped = skipped.length + result.failed.length;
      const firstIssue = skipped[0]?.reason || result.failed[0]?.reason || '';
      notify(
        totalOk > 0 ? 'ok' : 'error',
        t(
          lang,
          `Reseller Excel import finished: ${result.createdCount} created, ${result.updatedCount} updated${totalSkipped > 0 ? `, ${totalSkipped} skipped (${firstIssue})` : ''}.`,
          `Import Excel revendeurs terminé : ${result.createdCount} créé(s), ${result.updatedCount} mis à jour${totalSkipped > 0 ? `, ${totalSkipped} ignoré(s) (${firstIssue})` : ''}.`
        )
      );
    } catch (err) {
      notify('error', err instanceof Error ? err.message : 'Reseller Excel import failed.');
    } finally {
      setImportingResellers(false);
    }
  };

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-8 sm:py-10 space-y-8 animate-fade-up">
      {/* Header */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-bold uppercase tracking-wider text-[#E2AF3B]">
            {t(lang, 'Super-Admin Console', 'Console Super-Administrateur')} · {authUser?.email}
          </div>
          <h1 className="text-2xl sm:text-4xl font-extrabold text-white tracking-tight">
            {lang === 'en' ? (
              <>
                <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span> Administration · Settings, Pricing &amp; Resellers
              </>
            ) : (
              <>
                Administration <span className="text-white">Diamond</span><span className="text-[#E2AF3B]">+</span> · Paramètres, Prix &amp; Revendeurs
              </>
            )}
          </h1>
          <p className="text-sm sm:text-base text-[#9BA3B0] max-w-2xl leading-relaxed">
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
          className="inline-flex items-center gap-2 px-4 py-2.5 diamond-glass hover:border-[#E2AF3B]/50 text-xs font-bold text-white rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
        >
          <RefreshCw className={`w-4 h-4 text-[#E2AF3B] ${loading ? 'animate-spin' : ''}`} />
          {t(lang, 'Refresh Firestore', 'Actualiser Firestore')}
        </button>
      </div>

      {/* KPI Strip */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
        <div className="rounded-2xl diamond-glass diamond-gradient-border p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
            <span>{t(lang, 'Administrator Credits', 'Crédits Administrateur')}</span>
            <InfinityIcon className="w-4 h-4 text-[#E2AF3B]" />
          </div>
          <div className="text-3xl font-extrabold diamond-gold-text font-mono tabular-nums flex items-baseline gap-2">
            <span>∞</span>
            <span className="text-sm font-sans font-bold text-white">
              {t(lang, 'Unlimited', 'Illimité')}
            </span>
          </div>
          <div className="text-xs text-[#9BA3B0]">
            {t(lang, '0 credits deducted on your activations', '0 crédit débité sur vos activations')}
          </div>
        </div>

        <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
            <span>{t(lang, 'Downloader Code & Version', 'Code Downloader & Version')}</span>
            <Settings className="w-4 h-4 text-[#E2AF3B]" />
          </div>
          <div className="text-2xl font-extrabold text-white font-mono tabular-nums">
            {portalSettings.downloaderCode}{' '}
            <span className="text-sm font-bold text-[#F8DF8C]">({portalSettings.appVersion})</span>
          </div>
          <div className="text-xs text-[#9BA3B0]">
            1 Yr: {portalSettings.priceYearlyMad} · Lifetime: {portalSettings.priceLifetimeMad}
          </div>
        </div>

        <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
            <span>{t(lang, 'Resellers (MAC+Key & Gmail)', 'Revendeurs (MAC+Key & Gmail)')}</span>
            <Users className="w-4 h-4 text-[#F8DF8C]" />
          </div>
          <div className="text-3xl font-extrabold text-white font-mono tabular-nums">
            {totalResellerCount}
          </div>
          <div className="text-xs text-[#9BA3B0]">
            {resellerTerminals.length} MAC+Key ·{' '}
            <span className={blockedResellerCount > 0 ? 'text-rose-400 font-bold' : ''}>
              {blockedResellerCount} {t(lang, 'blocked', 'bloqué(s)')}
            </span>
          </div>
        </div>

        <div className="rounded-2xl diamond-glass p-6 space-y-2 card-interactive">
          <div className="flex items-center justify-between text-xs font-semibold text-[#9BA3B0]">
            <span>{t(lang, 'Contact Messages', 'Messages Contact')}</span>
            <MessageSquare className="w-4 h-4 text-[#E2AF3B]" />
          </div>
          <div className="text-3xl font-extrabold text-white font-mono tabular-nums">
            {messages.length}
          </div>
          <div className="text-xs text-[#9BA3B0]">
            <span className={unreadMessagesCount > 0 ? 'text-[#F8DF8C] font-bold' : ''}>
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
              ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-200'
              : 'bg-rose-500/12 border-rose-500/35 text-rose-200'
          }`}
        >
          <Check className="w-4 h-4 shrink-0" />
          <span>{feedback.text}</span>
        </div>
      )}

      {/* Navigation Tabs */}
      <div className="flex flex-wrap items-center gap-1.5 p-1.5 bg-[#0D1017] border border-[rgba(110,119,135,0.25)] rounded-xl w-full sm:w-fit">
        {(
          [
            ['settings', t(lang, 'Site Settings, Pricing & Payments', 'Paramètres Site, Prix & Paiements')],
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
            className={`px-3.5 sm:px-4 py-2.5 text-xs sm:text-sm font-bold rounded-lg transition-all whitespace-nowrap cursor-pointer ${
              activeTab === id
                ? 'diamond-gold-gradient text-[#0D1017] diamond-neon-glow'
                : 'text-[#9BA3B0] hover:text-white'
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
          className="rounded-2xl diamond-glass p-6 sm:p-8 space-y-6"
        >
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-[rgba(110,119,135,0.25)] pb-5">
            <div className="space-y-1">
              <div className="inline-flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#E2AF3B]">
                <Settings className="w-4 h-4" />
                Configuration Globale du Site &amp; de l’Application
              </div>
              <h2 className="text-xl sm:text-2xl font-extrabold text-white">
                Changer le Code Downloader, la Version APK, les Prix et les Informations
              </h2>
              <p className="text-sm text-[#9BA3B0]">
                Toutes les modifications enregistrées ici sont synchronisées instantanément sur
                l’ensemble du site web (Page d’accueil, Activation, Playlists et Contact).
              </p>
            </div>

            <button
              type="submit"
              disabled={savingSettings}
              className="inline-flex items-center gap-2 px-6 py-3 diamond-gradient-cta disabled:opacity-50 text-[#0D1017] text-sm font-bold rounded-xl transition-all whitespace-nowrap shrink-0 cursor-pointer"
            >
              <Save className="w-4 h-4" />
              {savingSettings ? 'Enregistrement...' : 'Enregistrer les Paramètres'}
            </button>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
            {/* Application & Downloader Section */}
            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-4">
              <h3 className="text-base font-extrabold text-white">
                1. Application TV &amp; Code Downloader
              </h3>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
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
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-base font-mono font-bold text-[#E2AF3B] tabular-nums placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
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
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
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
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs font-mono text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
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
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white tabular-nums"
                />
              </div>
            </div>

            {/* Pricing Section */}
            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-4">
              <h3 className="text-base font-extrabold text-white">
                2. Prix des Licences (1 An &amp; À vie)
              </h3>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
                  Prix Licence 1 An (Principal / USD)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceYearlyMad}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceYearlyMad: e.target.value }))
                  }
                  placeholder="4,00 $"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
                  Prix Licence 1 An (Secondaire)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceYearlyEur}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceYearlyEur: e.target.value }))
                  }
                  placeholder="4,00 $"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
                  Prix Licence À vie / Lifetime (Principal / USD)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceLifetimeMad}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceLifetimeMad: e.target.value }))
                  }
                  placeholder="10,00 $"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
                  Prix Licence À vie / Lifetime (Secondaire)
                </label>
                <input
                  type="text"
                  required
                  maxLength={40}
                  value={settingsForm.priceLifetimeEur}
                  onChange={(e) =>
                    setSettingsForm((prev) => ({ ...prev, priceLifetimeEur: e.target.value }))
                  }
                  placeholder="10,00 $"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787]"
                />
              </div>
            </div>

            {/* Contact & Announcement Information Section */}
            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-4">
              <h3 className="text-base font-extrabold text-white">
                3. Informations &amp; Contact du Site
              </h3>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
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
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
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
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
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
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white leading-relaxed placeholder:text-[#6E7787]"
                />
              </div>
            </div>
          </div>

          {/* =============================================================== */}
          {/* 4. PAYMENT METHODS CONTROL CENTER (STRIPE, PAYPAL & WHATSAPP)   */}
          {/* =============================================================== */}
          {(() => {
            const activePaymentCount =
              (settingsForm.paymentStripeEnabled ? 1 : 0) +
              (settingsForm.paymentPaypalEnabled ? 1 : 0) +
              (settingsForm.paymentWhatsappEnabled ? 1 : 0);

            return (
              <div className="pt-6 border-t border-[rgba(110,119,135,0.25)] space-y-5">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                  <div className="space-y-1">
                    <div className="inline-flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#E2AF3B]">
                      <CreditCard className="w-4 h-4" />
                      {t(
                        lang,
                        '4. Payment Methods (ON / OFF Control)',
                        '4. Méthodes de Paiement (Contrôle ON / OFF)'
                      )}
                    </div>
                    <h3 className="text-lg sm:text-xl font-extrabold text-white">
                      {t(
                        lang,
                        'Stripe, PayPal & WhatsApp Checkout Gateways',
                        'Passerelles de Paiement Stripe, PayPal & WhatsApp'
                      )}
                    </h3>
                    <p className="text-xs sm:text-sm text-[#9BA3B0]">
                      {t(
                        lang,
                        'Switch any method ON or OFF at any time. Changes sync live to both the Home Pricing Checkout and the Activation page.',
                        'Activez (ON) ou désactivez (OFF) chaque méthode à tout moment. Synchronisé en direct sur le Checkout Accueil et la page d’Activation.'
                      )}
                    </p>
                  </div>

                  <div className="flex items-center gap-3 shrink-0">
                    <span
                      className={`px-3 py-1.5 rounded-lg border text-xs font-mono font-bold tabular-nums ${
                        activePaymentCount > 0
                          ? 'bg-[#E2AF3B]/15 border-[#E2AF3B]/45 text-[#F8DF8C]'
                          : 'bg-rose-500/12 border-rose-500/40 text-rose-300'
                      }`}
                    >
                      {activePaymentCount}/3 {t(lang, 'ACTIVE', 'ACTIF(S)')}
                    </span>
                    <button
                      type="submit"
                      disabled={savingSettings}
                      className="inline-flex items-center gap-2 px-4 py-2.5 diamond-gradient-cta disabled:opacity-50 text-[#0D1017] text-xs font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer"
                    >
                      <Save className="w-3.5 h-3.5" />
                      {savingSettings
                        ? t(lang, 'Saving...', 'Sauvegarde...')
                        : t(lang, 'Save Payments', 'Enregistrer Paiements')}
                    </button>
                  </div>
                </div>

                {activePaymentCount === 0 && (
                  <div className="rounded-xl bg-amber-500/10 border border-[#E2AF3B]/40 px-4 py-3 text-xs text-[#F8DF8C] flex items-center gap-2.5">
                    <ShieldCheck className="w-4 h-4 shrink-0 text-[#E2AF3B]" />
                    <span>
                      {t(
                        lang,
                        'All three payment methods are currently OFF. Customers will see a Contact Support fallback card instead of checkout buttons.',
                        'Les trois méthodes de paiement sont actuellement sur OFF. Les clients verront un message « Contacter le Support » à la place des boutons de paiement.'
                      )}
                    </span>
                  </div>
                )}

                <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
                  {/* STRIPE CARD */}
                  <div
                    className={`rounded-xl bg-[#0D1017] border p-5 space-y-4 transition-all ${
                      settingsForm.paymentStripeEnabled
                        ? 'border-[#E2AF3B]/55 shadow-[0_0_24px_rgba(226,175,59,0.08)]'
                        : 'border-[rgba(110,119,135,0.25)] opacity-80'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-3">
                      <div className="flex items-center gap-2.5">
                        <div
                          className={`w-10 h-10 rounded-xl flex items-center justify-center border ${
                            settingsForm.paymentStripeEnabled
                              ? 'bg-[#E2AF3B]/15 border-[#E2AF3B]/45 text-[#F8DF8C]'
                              : 'bg-[#1A1F29] border-[rgba(110,119,135,0.25)] text-[#6E7787]'
                          }`}
                        >
                          <CreditCard className="w-5 h-5" />
                        </div>
                        <div>
                          <div className="text-base font-extrabold text-white">Stripe</div>
                          <div
                            className={`text-[11px] font-mono font-bold tracking-wider ${
                              settingsForm.paymentStripeEnabled
                                ? 'text-[#E2AF3B]'
                                : 'text-[#6E7787]'
                            }`}
                          >
                            {settingsForm.paymentStripeEnabled
                              ? t(lang, 'ON · ACTIVE', 'ON · ACTIVÉ')
                              : t(lang, 'OFF · DISABLED', 'OFF · DÉSACTIVÉ')}
                          </div>
                        </div>
                      </div>

                      <button
                        type="button"
                        role="switch"
                        aria-checked={settingsForm.paymentStripeEnabled}
                        aria-label="Toggle Stripe payment"
                        onClick={() =>
                          setSettingsForm((prev) => ({
                            ...prev,
                            paymentStripeEnabled: !prev.paymentStripeEnabled,
                          }))
                        }
                        className={`relative inline-flex h-8 w-16 shrink-0 items-center rounded-full border transition-all cursor-pointer ${
                          settingsForm.paymentStripeEnabled
                            ? 'bg-[#E2AF3B]/25 border-[#E2AF3B] justify-end pr-1'
                            : 'bg-[#1A1F29] border-[rgba(110,119,135,0.35)] justify-start pl-1'
                        }`}
                      >
                        <span
                          className={`absolute text-[10px] font-mono font-extrabold select-none ${
                            settingsForm.paymentStripeEnabled
                              ? 'left-2 text-[#F8DF8C]'
                              : 'right-2 text-[#6E7787]'
                          }`}
                        >
                          {settingsForm.paymentStripeEnabled ? 'ON' : 'OFF'}
                        </span>
                        <span
                          className={`h-6 w-6 rounded-full transition-all ${
                            settingsForm.paymentStripeEnabled
                              ? 'diamond-gold-gradient shadow-md'
                              : 'bg-[#6E7787]'
                          }`}
                        />
                      </button>
                    </div>

                    <div
                      className={`space-y-3 transition-opacity ${
                        settingsForm.paymentStripeEnabled ? 'opacity-100' : 'opacity-50'
                      }`}
                    >
                      <div className="space-y-1">
                        <label className="text-xs font-bold text-[#9BA3B0]">
                          {t(
                            lang,
                            'Stripe Payment Link — 1 Year (HTTPS)',
                            'Lien de Paiement Stripe — 1 An (HTTPS)'
                          )}
                        </label>
                        <input
                          type="url"
                          maxLength={2000}
                          value={settingsForm.stripeYearlyUrl}
                          onChange={(e) =>
                            setSettingsForm((prev) => ({
                              ...prev,
                              stripeYearlyUrl: e.target.value,
                            }))
                          }
                          placeholder="https://buy.stripe.com/..."
                          className="w-full px-3 py-2 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs font-mono text-white placeholder:text-[#6E7787]"
                        />
                      </div>

                      <div className="space-y-1">
                        <label className="text-xs font-bold text-[#9BA3B0]">
                          {t(
                            lang,
                            'Stripe Payment Link — Lifetime (HTTPS)',
                            'Lien de Paiement Stripe — À Vie (HTTPS)'
                          )}
                        </label>
                        <input
                          type="url"
                          maxLength={2000}
                          value={settingsForm.stripeLifetimeUrl}
                          onChange={(e) =>
                            setSettingsForm((prev) => ({
                              ...prev,
                              stripeLifetimeUrl: e.target.value,
                            }))
                          }
                          placeholder="https://buy.stripe.com/..."
                          className="w-full px-3 py-2 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs font-mono text-white placeholder:text-[#6E7787]"
                        />
                      </div>
                    </div>
                  </div>

                  {/* PAYPAL CARD */}
                  <div
                    className={`rounded-xl bg-[#0D1017] border p-5 space-y-4 transition-all ${
                      settingsForm.paymentPaypalEnabled
                        ? 'border-[#E2AF3B]/55 shadow-[0_0_24px_rgba(226,175,59,0.08)]'
                        : 'border-[rgba(110,119,135,0.25)] opacity-80'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-3">
                      <div className="flex items-center gap-2.5">
                        <div
                          className={`w-10 h-10 rounded-xl flex items-center justify-center border ${
                            settingsForm.paymentPaypalEnabled
                              ? 'bg-[#E2AF3B]/15 border-[#E2AF3B]/45 text-[#F8DF8C]'
                              : 'bg-[#1A1F29] border-[rgba(110,119,135,0.25)] text-[#6E7787]'
                          }`}
                        >
                          <Wallet className="w-5 h-5" />
                        </div>
                        <div>
                          <div className="text-base font-extrabold text-white">PayPal</div>
                          <div
                            className={`text-[11px] font-mono font-bold tracking-wider ${
                              settingsForm.paymentPaypalEnabled
                                ? 'text-[#E2AF3B]'
                                : 'text-[#6E7787]'
                            }`}
                          >
                            {settingsForm.paymentPaypalEnabled
                              ? t(lang, 'ON · ACTIVE', 'ON · ACTIVÉ')
                              : t(lang, 'OFF · DISABLED', 'OFF · DÉSACTIVÉ')}
                          </div>
                        </div>
                      </div>

                      <button
                        type="button"
                        role="switch"
                        aria-checked={settingsForm.paymentPaypalEnabled}
                        aria-label="Toggle PayPal payment"
                        onClick={() =>
                          setSettingsForm((prev) => ({
                            ...prev,
                            paymentPaypalEnabled: !prev.paymentPaypalEnabled,
                          }))
                        }
                        className={`relative inline-flex h-8 w-16 shrink-0 items-center rounded-full border transition-all cursor-pointer ${
                          settingsForm.paymentPaypalEnabled
                            ? 'bg-[#E2AF3B]/25 border-[#E2AF3B] justify-end pr-1'
                            : 'bg-[#1A1F29] border-[rgba(110,119,135,0.35)] justify-start pl-1'
                        }`}
                      >
                        <span
                          className={`absolute text-[10px] font-mono font-extrabold select-none ${
                            settingsForm.paymentPaypalEnabled
                              ? 'left-2 text-[#F8DF8C]'
                              : 'right-2 text-[#6E7787]'
                          }`}
                        >
                          {settingsForm.paymentPaypalEnabled ? 'ON' : 'OFF'}
                        </span>
                        <span
                          className={`h-6 w-6 rounded-full transition-all ${
                            settingsForm.paymentPaypalEnabled
                              ? 'diamond-gold-gradient shadow-md'
                              : 'bg-[#6E7787]'
                          }`}
                        />
                      </button>
                    </div>

                    <div
                      className={`space-y-3 transition-opacity ${
                        settingsForm.paymentPaypalEnabled ? 'opacity-100' : 'opacity-50'
                      }`}
                    >
                      <div className="space-y-1">
                        <label className="text-xs font-bold text-[#9BA3B0]">
                          {t(
                            lang,
                            'PayPal Checkout Link — 1 Year (HTTPS)',
                            'Lien de Paiement PayPal — 1 An (HTTPS)'
                          )}
                        </label>
                        <input
                          type="url"
                          maxLength={2000}
                          value={settingsForm.paypalYearlyUrl}
                          onChange={(e) =>
                            setSettingsForm((prev) => ({
                              ...prev,
                              paypalYearlyUrl: e.target.value,
                            }))
                          }
                          placeholder="https://www.paypal.com/ncp/payment/..."
                          className="w-full px-3 py-2 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs font-mono text-white placeholder:text-[#6E7787]"
                        />
                      </div>

                      <div className="space-y-1">
                        <label className="text-xs font-bold text-[#9BA3B0]">
                          {t(
                            lang,
                            'PayPal Checkout Link — Lifetime (HTTPS)',
                            'Lien de Paiement PayPal — À Vie (HTTPS)'
                          )}
                        </label>
                        <input
                          type="url"
                          maxLength={2000}
                          value={settingsForm.paypalLifetimeUrl}
                          onChange={(e) =>
                            setSettingsForm((prev) => ({
                              ...prev,
                              paypalLifetimeUrl: e.target.value,
                            }))
                          }
                          placeholder="https://www.paypal.com/ncp/payment/..."
                          className="w-full px-3 py-2 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs font-mono text-white placeholder:text-[#6E7787]"
                        />
                      </div>
                    </div>
                  </div>

                  {/* WHATSAPP CARD */}
                  <div
                    className={`rounded-xl bg-[#0D1017] border p-5 space-y-4 transition-all ${
                      settingsForm.paymentWhatsappEnabled
                        ? 'border-[#E2AF3B]/55 shadow-[0_0_24px_rgba(226,175,59,0.08)]'
                        : 'border-[rgba(110,119,135,0.25)] opacity-80'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-3">
                      <div className="flex items-center gap-2.5">
                        <div
                          className={`w-10 h-10 rounded-xl flex items-center justify-center border ${
                            settingsForm.paymentWhatsappEnabled
                              ? 'bg-[#E2AF3B]/15 border-[#E2AF3B]/45 text-[#F8DF8C]'
                              : 'bg-[#1A1F29] border-[rgba(110,119,135,0.25)] text-[#6E7787]'
                          }`}
                        >
                          <MessageCircle className="w-5 h-5" />
                        </div>
                        <div>
                          <div className="text-base font-extrabold text-white">WhatsApp</div>
                          <div
                            className={`text-[11px] font-mono font-bold tracking-wider ${
                              settingsForm.paymentWhatsappEnabled
                                ? 'text-[#E2AF3B]'
                                : 'text-[#6E7787]'
                            }`}
                          >
                            {settingsForm.paymentWhatsappEnabled
                              ? t(lang, 'ON · ACTIVE', 'ON · ACTIVÉ')
                              : t(lang, 'OFF · DISABLED', 'OFF · DÉSACTIVÉ')}
                          </div>
                        </div>
                      </div>

                      <button
                        type="button"
                        role="switch"
                        aria-checked={settingsForm.paymentWhatsappEnabled}
                        aria-label="Toggle WhatsApp payment"
                        onClick={() =>
                          setSettingsForm((prev) => ({
                            ...prev,
                            paymentWhatsappEnabled: !prev.paymentWhatsappEnabled,
                          }))
                        }
                        className={`relative inline-flex h-8 w-16 shrink-0 items-center rounded-full border transition-all cursor-pointer ${
                          settingsForm.paymentWhatsappEnabled
                            ? 'bg-[#E2AF3B]/25 border-[#E2AF3B] justify-end pr-1'
                            : 'bg-[#1A1F29] border-[rgba(110,119,135,0.35)] justify-start pl-1'
                        }`}
                      >
                        <span
                          className={`absolute text-[10px] font-mono font-extrabold select-none ${
                            settingsForm.paymentWhatsappEnabled
                              ? 'left-2 text-[#F8DF8C]'
                              : 'right-2 text-[#6E7787]'
                          }`}
                        >
                          {settingsForm.paymentWhatsappEnabled ? 'ON' : 'OFF'}
                        </span>
                        <span
                          className={`h-6 w-6 rounded-full transition-all ${
                            settingsForm.paymentWhatsappEnabled
                              ? 'diamond-gold-gradient shadow-md'
                              : 'bg-[#6E7787]'
                          }`}
                        />
                      </button>
                    </div>

                    <div
                      className={`space-y-3 transition-opacity ${
                        settingsForm.paymentWhatsappEnabled ? 'opacity-100' : 'opacity-50'
                      }`}
                    >
                      <div className="space-y-1">
                        <label className="text-xs font-bold text-[#9BA3B0]">
                          {t(
                            lang,
                            'WhatsApp Payment & Activation Number',
                            'Numéro WhatsApp de Paiement & Activation'
                          )}
                        </label>
                        <input
                          type="text"
                          required
                          maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                          value={settingsForm.supportWhatsapp}
                          onChange={(e) =>
                            setSettingsForm((prev) => ({
                              ...prev,
                              supportWhatsapp: e.target.value,
                            }))
                          }
                          placeholder="+212 600 000 000"
                          className="w-full px-3 py-2 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs font-mono font-bold text-[#F8DF8C] placeholder:text-[#6E7787]"
                        />
                      </div>

                      <p className="text-[11px] text-[#9BA3B0] leading-relaxed">
                        {t(
                          lang,
                          'Automatically opens WhatsApp with the customer’s MAC address, selected license plan, and price pre-filled.',
                          'Ouvre automatiquement WhatsApp avec l’adresse MAC du client, la formule choisie et le prix pré-remplis.'
                        )}
                      </p>
                    </div>
                  </div>
                </div>
              </div>
            );
          })()}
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
            className="rounded-2xl diamond-glass diamond-gradient-border p-6 sm:p-7 space-y-5"
          >
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <KeyRound className="w-5 h-5 text-[#E2AF3B]" />
                <div>
                  <h2 className="text-xl font-extrabold text-white">
                    Créer / Recharger un Revendeur avec Adresse MAC &amp; Device Key
                  </h2>
                  <p className="text-xs text-[#9BA3B0]">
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
                className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#E2AF3B]/12 hover:bg-[#E2AF3B]/22 border border-[#E2AF3B]/40 text-[#E2AF3B] text-xs font-bold rounded-xl transition-colors whitespace-nowrap cursor-pointer"
              >
                <Dices className="w-4 h-4" />
                Générer MAC &amp; Clé aléatoires
              </button>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">
                  Nom / Boutique du revendeur
                </label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={termName}
                  onChange={(e) => setTermName(e.target.value)}
                  placeholder="Ex: Revendeur Casablanca"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-medium text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Adresse MAC Revendeur</label>
                <input
                  type="text"
                  required
                  maxLength={17}
                  value={termMac}
                  onChange={(e) => setTermMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:55:66:77"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white tabular-nums placeholder:text-[#6E7787]"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Device Key (6 chiffres)</label>
                <input
                  type="text"
                  required
                  inputMode="numeric"
                  maxLength={6}
                  value={termKey}
                  onChange={(e) => setTermKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder="654321"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-[#E2AF3B] tabular-nums placeholder:text-[#6E7787]"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Crédits à attribuer</label>
                <input
                  type="number"
                  min={0}
                  max={1000000}
                  value={termCredits}
                  onChange={(e) => setTermCredits(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Téléphone / Note</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={termPhone}
                  onChange={(e) => setTermPhone(e.target.value)}
                  placeholder="+212 6..."
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-4 pt-3 border-t border-[rgba(110,119,135,0.25)]">
              <div className="flex flex-wrap items-center gap-2 text-xs font-bold text-[#9BA3B0]">
                <span>Packs rapides :</span>
                {[10, 25, 50, 100, 250].map((pack) => (
                  <button
                    key={pack}
                    type="button"
                    onClick={() => setTermCredits(String(pack))}
                    className={`px-2.5 py-1 rounded-md border text-xs font-mono font-bold tabular-nums cursor-pointer transition-colors ${
                      termCredits === String(pack)
                        ? 'diamond-gold-gradient border-[#E2AF3B] text-[#0D1017] diamond-neon-glow'
                        : 'bg-[#0D1017] border-[rgba(110,119,135,0.25)] text-[#9BA3B0] hover:text-white hover:border-[#E2AF3B]/50'
                    }`}
                  >
                    {pack} cr.
                  </button>
                ))}
              </div>

              <button
                type="submit"
                disabled={creatingTerminal}
                className="inline-flex items-center gap-2 px-5 py-2.5 diamond-gradient-cta disabled:opacity-50 text-[#0D1017] text-xs font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                {creatingTerminal
                  ? 'Enregistrement...'
                  : 'Créer / Créditer ce Revendeur (MAC + Key)'}
              </button>
            </div>
          </form>

          {/* MAC + Device Key Reseller Terminals Table */}
          <div className="rounded-2xl diamond-glass overflow-hidden">
            <div className="p-6 border-b border-[rgba(110,119,135,0.25)] space-y-4">
              <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
                <div>
                  <h2 className="text-lg font-extrabold text-white">
                    Terminaux Revendeurs par Adresse MAC &amp; Device Key ({filteredTerminals.length})
                  </h2>
                  <p className="text-xs text-[#9BA3B0] mt-0.5">
                    Ces revendeurs se connectent directement avec leur Adresse MAC et leur Device Key à
                    6 chiffres pour vendre des crédits et activer des clients.
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-3">
                  <div className="relative">
                    <Search className="w-4 h-4 text-[#9BA3B0] absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type="text"
                      value={resellerSearch}
                      onChange={(e) => setResellerSearch(e.target.value)}
                      placeholder="Rechercher MAC, clé, nom..."
                      className="pl-9 pr-3.5 py-2 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs text-white placeholder:text-[#6E7787] w-56"
                    />
                  </div>
                  <div className="inline-flex items-center p-1 bg-[#0D1017] border border-[rgba(110,119,135,0.25)] rounded-lg">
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

              {/* Resellers Excel Backup / Import / Export Bar */}
              <div className="rounded-xl bg-[#0D1017]/80 border border-[rgba(110,119,135,0.25)] p-4 flex flex-col lg:flex-row lg:items-center justify-between gap-3">
                <div className="flex items-start gap-2.5">
                  <FileSpreadsheet className="w-4 h-4 text-[#E2AF3B] shrink-0 mt-0.5" />
                  <div className="text-xs">
                    <div className="font-bold text-white">
                      {t(
                        lang,
                        'Reseller Panel Import & Export (Excel .xlsx)',
                        'Import & Export Panel Revendeurs (Format Excel .xlsx)'
                      )}
                    </div>
                    <div className="text-[#9BA3B0]">
                      {t(
                        lang,
                        'Export all reseller MACs, Device Keys, and credit balances, or restore/import from Excel when migrating hosting.',
                        'Exportez tous les revendeurs (MAC, Device Key, Crédits) ou importez un fichier Excel lors d’un changement d’hébergement.'
                      )}
                    </div>
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-2 shrink-0">
                  <select
                    value={resellerCreditMode}
                    onChange={(e) => setResellerCreditMode(e.target.value as 'set' | 'add')}
                    aria-label={t(lang, 'Import credit mode', 'Mode crédits import')}
                    className="px-2.5 py-2 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] text-xs font-semibold text-white focus:border-[#E2AF3B] focus:outline-none"
                  >
                    <option value="set">
                      {t(lang, 'Restore exact credits', 'Restaurer solde exact')}
                    </option>
                    <option value="add">
                      {t(lang, 'Add credits to existing', 'Ajouter aux crédits actuels')}
                    </option>
                  </select>

                  <button
                    type="button"
                    onClick={() => downloadResellersExcelTemplate()}
                    className="inline-flex items-center gap-1.5 px-3 py-2 bg-[#1A1F29] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-bold text-[#9BA3B0] hover:text-white rounded-lg transition-colors cursor-pointer"
                  >
                    <FileSpreadsheet className="w-3.5 h-3.5 text-[#E2AF3B]" />
                    {t(lang, 'Template', 'Modèle')}
                  </button>

                  <button
                    type="button"
                    onClick={handleExportResellersExcel}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 bg-[#E2AF3B]/12 hover:bg-[#E2AF3B]/22 border border-[#E2AF3B]/40 text-xs font-bold text-[#E2AF3B] rounded-lg transition-colors cursor-pointer"
                  >
                    <Download className="w-3.5 h-3.5" />
                    {t(lang, 'Export Excel', 'Exporter Excel')}
                  </button>

                  <input
                    ref={resellerFileInputRef}
                    type="file"
                    accept=".xlsx,.xls,.csv"
                    onChange={(e) => void handleImportResellersFile(e)}
                    className="hidden"
                  />
                  <button
                    type="button"
                    disabled={importingResellers}
                    onClick={() => resellerFileInputRef.current?.click()}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 diamond-gradient-cta disabled:opacity-50 text-xs font-bold text-[#0D1017] rounded-lg transition-all cursor-pointer"
                  >
                    <Upload className="w-3.5 h-3.5" />
                    {importingResellers
                      ? t(lang, 'Importing...', 'Importation...')
                      : t(lang, 'Import Excel', 'Importer Excel')}
                  </button>
                </div>
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[rgba(110,119,135,0.25)] bg-[#0D1017]/60 text-xs font-bold text-[#9BA3B0]">
                    <th className="py-3.5 px-6">Boutique / Revendeur</th>
                    <th className="py-3.5 px-4">Adresse MAC Login</th>
                    <th className="py-3.5 px-4">Device Key Login</th>
                    <th className="py-3.5 px-4">Statut</th>
                    <th className="py-3.5 px-4 text-right">Solde Crédits</th>
                    <th className="py-3.5 px-6 text-right">Actions rapides</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[rgba(110,119,135,0.18)] text-sm">
                  {filteredTerminals.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="py-8 px-6 text-center text-sm text-[#9BA3B0]">
                        Aucun terminal revendeur MAC + Device Key trouvé.
                      </td>
                    </tr>
                  ) : (
                    filteredTerminals.map((term) => (
                      <tr key={term.syncId} className="hover:bg-[#222938]/55 transition-colors">
                        <td className="py-4 px-6">
                          <div className="font-bold text-white">{term.displayName}</div>
                          {term.phone && (
                            <div className="text-xs text-[#9BA3B0]">{term.phone}</div>
                          )}
                        </td>
                        <td className="py-4 px-4 font-mono font-bold text-white tabular-nums">
                          {term.macAddress}
                        </td>
                        <td className="py-4 px-4 font-mono font-bold text-[#E2AF3B] tabular-nums">
                          {term.deviceKey}
                        </td>
                        <td className="py-4 px-4 text-xs font-bold">
                          <span className={term.isBlocked ? 'text-rose-400' : 'text-emerald-400'}>
                            {term.isBlocked ? 'Bloqué' : 'Actif'}
                          </span>
                        </td>
                        <td className="py-4 px-4 text-right font-mono text-base font-extrabold text-white tabular-nums">
                          {term.credits} cr.
                        </td>
                        <td className="py-4 px-6 text-right">
                          <div className="inline-flex items-center gap-1.5">
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleAdjustTerminalCredits(term, 10)}
                              className="px-2.5 py-1.5 diamond-gold-gradient hover:brightness-105 text-[#0D1017] text-xs font-bold rounded-md cursor-pointer transition-colors"
                            >
                              +10 cr.
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleAdjustTerminalCredits(term, 50)}
                              className="px-2.5 py-1.5 bg-[#E2AF3B]/12 hover:bg-[#E2AF3B]/22 border border-[#E2AF3B]/40 text-[#E2AF3B] text-xs font-bold rounded-md cursor-pointer transition-colors"
                            >
                              +50 cr.
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleAdjustTerminalCredits(term, -10)}
                              className="px-2.5 py-1.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-[#9BA3B0] hover:text-white text-xs font-bold rounded-md cursor-pointer transition-colors"
                            >
                              -10
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleToggleTerminalBlock(term)}
                              className={`px-2.5 py-1.5 text-xs font-bold rounded-md cursor-pointer transition-colors ${
                                term.isBlocked
                                  ? 'bg-emerald-500/15 hover:bg-emerald-500/25 border border-emerald-500/40 text-emerald-300'
                                  : 'bg-rose-500/12 hover:bg-rose-500/22 border border-rose-500/35 text-rose-200'
                              }`}
                            >
                              {term.isBlocked ? 'Débloquer' : 'Bloquer'}
                            </button>
                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleDeleteTerminal(term)}
                              className="p-1.5 bg-[#0D1017] hover:bg-rose-500/20 border border-[rgba(110,119,135,0.25)] text-[#9BA3B0] hover:text-rose-400 rounded-md cursor-pointer transition-colors"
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
            className="rounded-2xl diamond-glass p-6 sm:p-7 space-y-5"
          >
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <UserPlus className="w-5 h-5 text-[#F8DF8C]" />
                <h2 className="text-lg font-extrabold text-white">
                  Créer aussi un revendeur par compte Gmail ({filteredResellers.length})
                </h2>
              </div>
              <span className="text-xs text-[#9BA3B0]">
                Optionnel · Pour les revendeurs qui se connectent avec Google
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Nom / Boutique</label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={newName}
                  onChange={(e) => setNewName(e.target.value)}
                  placeholder="Ex: Boutique Atlas TV"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Adresse Gmail</label>
                <input
                  type="email"
                  required
                  maxLength={120}
                  value={newEmail}
                  onChange={(e) => setNewEmail(e.target.value)}
                  placeholder="revendeur@gmail.com"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Crédits initiaux</label>
                <input
                  type="number"
                  min={0}
                  max={1000000}
                  value={newCredits}
                  onChange={(e) => setNewCredits(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Téléphone</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={newPhone}
                  onChange={(e) => setNewPhone(e.target.value)}
                  placeholder="+212 6..."
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="md:col-span-2 flex items-end">
                <button
                  type="submit"
                  disabled={creatingReseller}
                  className="w-full py-2.5 px-4 diamond-gold-gradient hover:brightness-105 disabled:opacity-50 text-[#0D1017] text-xs font-bold rounded-lg transition-colors cursor-pointer diamond-neon-glow"
                >
                  {creatingReseller ? 'Création...' : 'Ajouter Gmail'}
                </button>
              </div>
            </div>

            {filteredResellers.length > 0 && (
              <div className="overflow-x-auto pt-4 border-t border-[rgba(110,119,135,0.25)]">
                <table className="w-full text-left border-collapse">
                  <thead>
                    <tr className="border-b border-[rgba(110,119,135,0.25)] text-xs font-bold text-[#9BA3B0]">
                      <th className="py-2.5 px-4">Revendeur Gmail</th>
                      <th className="py-2.5 px-4">Statut</th>
                      <th className="py-2.5 px-4 text-right">Crédits</th>
                      <th className="py-2.5 px-4 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[rgba(110,119,135,0.18)] text-sm">
                    {filteredResellers.map((row) => (
                      <tr key={`${row.targetType}_${row.targetId}`} className="hover:bg-[#222938]/55 transition-colors">
                        <td className="py-3 px-4">
                          <div className="font-bold text-white">{row.displayName}</div>
                          <div className="text-xs font-mono text-[#9BA3B0]">{row.email}</div>
                        </td>
                        <td className="py-3 px-4 text-xs font-bold">
                          <span className={row.isBlocked ? 'text-rose-400' : 'text-emerald-400'}>
                            {row.statusLabel}
                          </span>
                        </td>
                        <td className="py-3 px-4 text-right font-mono font-bold text-white tabular-nums">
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
                              className="inline-flex items-center gap-1 px-2.5 py-1 diamond-gold-gradient hover:brightness-105 text-[#0D1017] text-xs font-bold rounded-md cursor-pointer transition-colors"
                            >
                              <Coins className="w-3.5 h-3.5" />
                              Crédits
                            </button>
                            {row.isBlocked ? (
                              <button
                                type="button"
                                onClick={() => void handleConfirmBlockToggle(row, false, '')}
                                className="px-2.5 py-1 bg-emerald-500/15 hover:bg-emerald-500/25 border border-emerald-500/40 text-emerald-300 text-xs font-bold rounded-md cursor-pointer transition-colors"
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
                                className="px-2.5 py-1 bg-rose-500/12 hover:bg-rose-500/22 border border-rose-500/35 text-rose-200 text-xs font-bold rounded-md cursor-pointer transition-colors"
                              >
                                Bloquer
                              </button>
                            )}
                            <button
                              type="button"
                              onClick={() => void handleDeleteReseller(row)}
                              className="p-1 text-[#9BA3B0] hover:text-rose-400 cursor-pointer transition-colors"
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
          <div className="rounded-2xl diamond-glass overflow-hidden">
            <div className="p-6 border-b border-[rgba(110,119,135,0.25)]">
              <h2 className="text-lg font-extrabold text-white">
                Journal des ventes &amp; transferts de crédits ({transfers.length})
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[rgba(110,119,135,0.25)] bg-[#0D1017]/60 text-xs font-bold text-[#9BA3B0]">
                    <th className="py-3 px-6">Date</th>
                    <th className="py-3 px-4">Revendeur</th>
                    <th className="py-3 px-4 text-right">Variation</th>
                    <th className="py-3 px-4 text-right">Nouveau solde</th>
                    <th className="py-3 px-6">Note</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[rgba(110,119,135,0.18)] text-xs">
                  {transfers.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-8 px-6 text-center text-[#9BA3B0]">
                        Aucune attribution de crédit enregistrée pour le moment.
                      </td>
                    </tr>
                  ) : (
                    transfers.slice(0, 25).map((tr) => (
                      <tr key={tr.id} className="hover:bg-[#222938]/55 transition-colors">
                        <td className="py-3 px-6 font-mono text-[#9BA3B0] tabular-nums">
                          {new Date(tr.createdAt).toLocaleString('fr-FR')}
                        </td>
                        <td className="py-3 px-4">
                          <span className="text-white font-bold">{tr.targetName}</span>{' '}
                          <span className="text-[#9BA3B0] font-mono">({tr.targetEmail})</span>
                        </td>
                        <td
                          className={`py-3 px-4 text-right font-mono font-bold tabular-nums ${
                            tr.deltaCredits >= 0 ? 'text-emerald-400' : 'text-rose-400'
                          }`}
                        >
                          {tr.deltaCredits >= 0 ? `+${tr.deltaCredits}` : tr.deltaCredits} cr.
                        </td>
                        <td className="py-3 px-4 text-right font-mono font-bold text-white tabular-nums">
                          {tr.newBalance} cr.
                        </td>
                        <td className="py-3 px-6 text-[#9BA3B0]">{tr.note || '—'}</td>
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
          <div className="rounded-2xl diamond-glass p-6 sm:p-7 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-xl font-extrabold text-white">
                Activation rapide Administrateur (Crédits ∞ Illimités)
              </h2>
              <span className="text-xs font-bold text-[#E2AF3B]">
                Synchronisation directe vers l’application Android (MAC + Device Key)
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Adresse MAC</label>
                <input
                  type="text"
                  maxLength={17}
                  value={quickMac}
                  onChange={(e) => setQuickMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white tabular-nums placeholder:text-[#6E7787]"
                />
              </div>
              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Device Key (6 chiffres)</label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={quickKey}
                  onChange={(e) => setQuickKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder="688586"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-[#E2AF3B] tabular-nums placeholder:text-[#6E7787]"
                />
              </div>
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs font-bold text-[#9BA3B0]">Note client</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={quickNote}
                  onChange={(e) => setQuickNote(e.target.value)}
                  placeholder="Ex: Client Salon VIP"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>
              <div className="md:col-span-4 flex items-center gap-2.5">
                <button
                  type="button"
                  disabled={mutating}
                  onClick={() => void handleQuickAdminActivate('active_yearly')}
                  className="flex-1 py-2.5 px-3 diamond-gold-gradient hover:brightness-105 text-[#0D1017] text-xs font-bold rounded-lg transition-colors whitespace-nowrap cursor-pointer diamond-neon-glow"
                >
                  Activer 1 An (∞)
                </button>
                <button
                  type="button"
                  disabled={mutating}
                  onClick={() => void handleQuickAdminActivate('active_lifetime')}
                  className="flex-1 py-2.5 px-3 diamond-gradient-cta text-[#0D1017] text-xs font-bold rounded-lg transition-all whitespace-nowrap cursor-pointer"
                >
                  Activer À vie (∞)
                </button>
              </div>
            </div>
          </div>

          {/* Customer Backup & Hosting Migration (Import / Export Excel) */}
          <div className="rounded-2xl diamond-glass border border-[#E2AF3B]/35 p-5 sm:p-6 space-y-4">
            <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div className="flex items-start gap-3">
                <div className="w-10 h-10 rounded-xl bg-[#E2AF3B]/12 border border-[#E2AF3B]/30 flex items-center justify-center shrink-0">
                  <FileSpreadsheet className="w-5 h-5 text-[#E2AF3B]" />
                </div>
                <div className="space-y-1">
                  <h2 className="text-base sm:text-lg font-extrabold text-white">
                    {t(
                      lang,
                      'Import & Export Customers (MAC Address + Device Key — Excel .xlsx)',
                      'Import & Export Clients (Adresse MAC + Device Key — Format Excel .xlsx)'
                    )}
                  </h2>
                  <p className="text-xs text-[#9BA3B0] max-w-2xl leading-relaxed">
                    {t(
                      lang,
                      'Back up all 1-Year and Lifetime customers to Excel or import them anytime after deletion or a hosting change so every customer device reactivates automatically.',
                      'Sauvegardez tous vos clients (1 An et À vie) au format Excel ou réimportez-les à tout moment après suppression ou changement d’hébergement pour réactiver leurs appareils automatiquement.'
                    )}
                  </p>
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-2.5 shrink-0">
                <select
                  value={customerFallbackPlan}
                  onChange={(e) =>
                    setCustomerFallbackPlan(e.target.value as 'active_yearly' | 'active_lifetime')
                  }
                  aria-label={t(lang, 'Default plan if omitted in Excel', 'Formule par défaut si absente')}
                  className="px-3 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] text-xs font-bold text-white focus:border-[#E2AF3B] focus:outline-none"
                >
                  <option value="active_yearly">
                    {t(lang, 'Default Plan: 1 Year', 'Défaut : 1 An')}
                  </option>
                  <option value="active_lifetime">
                    {t(lang, 'Default Plan: Lifetime', 'Défaut : À vie (Lifetime)')}
                  </option>
                </select>

                <button
                  type="button"
                  onClick={() => downloadCustomersExcelTemplate()}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-bold text-[#9BA3B0] hover:text-white rounded-xl transition-colors cursor-pointer"
                >
                  <FileSpreadsheet className="w-4 h-4 text-[#E2AF3B]" />
                  {t(lang, 'Template (.xlsx)', 'Modèle (.xlsx)')}
                </button>

                <button
                  type="button"
                  onClick={handleExportCustomersExcel}
                  className="inline-flex items-center gap-1.5 px-4 py-2.5 bg-[#E2AF3B]/12 hover:bg-[#E2AF3B]/22 border border-[#E2AF3B]/40 text-xs font-bold text-[#E2AF3B] rounded-xl transition-colors cursor-pointer"
                >
                  <Download className="w-4 h-4" />
                  {t(lang, 'Export Excel (.xlsx)', 'Exporter Excel (.xlsx)')}
                </button>

                <input
                  ref={customerFileInputRef}
                  type="file"
                  accept=".xlsx,.xls,.csv"
                  onChange={(e) => void handleImportCustomersFile(e)}
                  className="hidden"
                />
                <button
                  type="button"
                  disabled={importingCustomers}
                  onClick={() => customerFileInputRef.current?.click()}
                  className="inline-flex items-center gap-1.5 px-4 py-2.5 diamond-gradient-cta disabled:opacity-50 text-xs font-bold text-[#0D1017] rounded-xl transition-all cursor-pointer"
                >
                  <Upload className="w-4 h-4" />
                  {importingCustomers
                    ? t(lang, 'Importing...', 'Importation...')
                    : t(lang, 'Import Excel (.xlsx)', 'Importer Excel (.xlsx)')}
                </button>
              </div>
            </div>
          </div>

          <div className="rounded-2xl diamond-glass overflow-hidden">
            <div className="p-5 sm:p-6 border-b border-[rgba(110,119,135,0.25)] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div>
                <h2 className="text-lg font-extrabold text-white">
                  {t(lang, 'Devices & Users', 'Appareils & Utilisateurs')} ({filteredDevices.length})
                </h2>
                <p className="text-xs text-[#9BA3B0] mt-0.5">
                  {t(
                    lang,
                    'Administrator view: displays MAC addresses activated by the Administrator and by Resellers.',
                    'Vue Administrateur : affiche les adresses MAC activées par l’administrateur et celles activées par les revendeurs.'
                  )}
                </p>
              </div>
              <div className="relative w-full sm:w-64">
                <Search className="w-4 h-4 text-[#9BA3B0] absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={deviceSearch}
                  onChange={(e) => setDeviceSearch(e.target.value)}
                  placeholder={t(
                    lang,
                    'Search MAC or Device Key...',
                    'Rechercher MAC ou Device Key...'
                  )}
                  className="w-full pl-9 pr-3.5 py-2 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs text-white placeholder:text-[#6E7787]"
                />
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[rgba(110,119,135,0.25)] bg-[#0D1017]/60 text-xs font-bold text-[#9BA3B0]">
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
                <tbody className="divide-y divide-[rgba(110,119,135,0.18)] text-sm">
                  {filteredDevices.map((dev) => (
                    <tr key={dev.id} className="hover:bg-[#222938]/55 transition-colors">
                      <td className="py-3.5 px-6 font-mono font-bold text-white tabular-nums">
                        {dev.macAddress}
                      </td>
                      <td className="py-3.5 px-4 font-mono font-semibold text-[#E2AF3B] tabular-nums">
                        {dev.deviceKey}
                      </td>
                      <td className="py-3.5 px-4 text-xs font-bold">
                        <span
                          className={
                            dev.licenseType === 'active_lifetime' ||
                            dev.licenseType === 'active_yearly'
                              ? 'text-emerald-400'
                              : dev.licenseType === 'trial_7_days'
                                ? 'text-[#F8DF8C]'
                                : 'text-rose-400'
                          }
                        >
                          {getLicenseLabel(dev.licenseType)}
                        </span>
                      </td>
                      <td className="py-3.5 px-4 text-xs font-semibold text-[#D0D6E0]">
                        {getActivatedByLabel(dev)}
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
                            onClick={() => void onOpenDevicePlaylists(dev.macAddress, dev.deviceKey)}
                            className="px-2.5 py-1.5 bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-bold text-white rounded-md whitespace-nowrap cursor-pointer transition-colors"
                          >
                            Playlists
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              const r = await onForceSyncDevice(dev);
                              notify(r.ok ? 'ok' : 'error', r.message);
                            }}
                            className="px-2.5 py-1.5 bg-[#E2AF3B]/12 hover:bg-[#E2AF3B]/22 border border-[#E2AF3B]/40 text-xs font-bold text-[#E2AF3B] rounded-md whitespace-nowrap cursor-pointer transition-colors"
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
                              className="px-2.5 py-1.5 diamond-gradient-cta text-xs font-bold text-[#0D1017] rounded-md whitespace-nowrap cursor-pointer"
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
                            className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-rose-500/12 hover:bg-rose-500/22 border border-rose-500/35 text-xs font-bold text-rose-200 rounded-md whitespace-nowrap cursor-pointer transition-colors"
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
        <div className="rounded-2xl diamond-glass overflow-hidden">
          <div className="p-6 border-b border-[rgba(110,119,135,0.25)] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div className="flex items-center gap-2.5">
              <Inbox className="w-5 h-5 text-[#E2AF3B]" />
              <h2 className="text-lg font-extrabold text-white">
                Demandes reçues via « Contactez-nous » ({filteredMessages.length})
              </h2>
            </div>
            <div className="inline-flex items-center p-1 bg-[#0D1017] border border-[rgba(110,119,135,0.25)] rounded-lg">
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
                      ? 'diamond-gold-gradient text-[#0D1017]'
                      : 'text-[#9BA3B0] hover:text-white'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {filteredMessages.length === 0 ? (
            <div className="p-12 text-center text-sm text-[#9BA3B0]">
              Aucun message client dans cette catégorie.
            </div>
          ) : (
            <div className="divide-y divide-[rgba(110,119,135,0.18)]">
              {filteredMessages.map((msg) => (
                <div key={msg.id} className="p-6 space-y-3 hover:bg-[#222938]/55 transition-colors">
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                    <div className="space-y-0.5">
                      <div className="flex flex-wrap items-center gap-2 text-sm">
                        <span className="font-extrabold text-white">{msg.subject}</span>
                        <span className="text-slate-600">·</span>
                        <span
                          className={`text-xs font-bold ${
                            msg.status === 'new'
                              ? 'text-[#F8DF8C]'
                              : msg.status === 'replied'
                                ? 'text-emerald-400'
                                : 'text-[#9BA3B0]'
                          }`}
                        >
                          {msg.status === 'new'
                            ? 'Nouveau'
                            : msg.status === 'replied'
                              ? 'Répondu'
                              : 'Lu'}
                        </span>
                      </div>
                      <div className="text-xs text-[#9BA3B0]">
                        De <span className="text-white font-bold">{msg.name}</span> (
                        <span className="font-mono text-[#E2AF3B]">{msg.email}</span>)
                        {msg.phone ? ` · Tél : ${msg.phone}` : ''}
                        {msg.macAddress ? ` · MAC : ${msg.macAddress}` : ''}
                      </div>
                    </div>
                    <div className="text-xs font-mono text-[#9BA3B0] tabular-nums">
                      {new Date(msg.createdAt).toLocaleString('fr-FR')}
                    </div>
                  </div>

                  <p className="text-sm text-[#D0D6E0] leading-relaxed whitespace-pre-wrap">
                    {msg.message}
                  </p>

                  <div className="flex flex-wrap items-center gap-2 pt-2">
                    <a
                      href={`mailto:${msg.email}?subject=${encodeURIComponent(`Re: ${msg.subject}`)}`}
                      onClick={() => void handleMessageStatus(msg.id, 'replied')}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 diamond-gold-gradient hover:brightness-105 text-[#0D1017] text-xs font-bold rounded-md transition-colors"
                    >
                      <Mail className="w-3.5 h-3.5" />
                      Répondre par Email
                    </a>
                    {msg.status !== 'replied' && (
                      <button
                        type="button"
                        onClick={() => void handleMessageStatus(msg.id, 'replied')}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-emerald-500/15 hover:bg-emerald-500/25 border border-emerald-500/40 text-xs font-bold text-emerald-300 rounded-md cursor-pointer transition-colors"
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
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#E2AF3B]/12 hover:bg-[#E2AF3B]/22 border border-[#E2AF3B]/40 text-xs font-bold text-[#E2AF3B] rounded-md cursor-pointer transition-colors"
                    >
                      <UserPlus className="w-3.5 h-3.5" />
                      Créer comme revendeur MAC+Key
                    </button>
                    <button
                      type="button"
                      onClick={() => void handleDeleteMessage(msg.id)}
                      className="inline-flex items-center gap-1.5 px-2.5 py-1.5 bg-[#0D1017] hover:bg-rose-500/20 border border-[rgba(110,119,135,0.25)] text-xs text-[#9BA3B0] hover:text-rose-400 rounded-md cursor-pointer transition-colors"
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
        <div className="rounded-2xl diamond-glass overflow-hidden">
          <div className="p-6 border-b border-[rgba(110,119,135,0.25)]">
            <h2 className="text-lg font-extrabold text-white">
              Historique complet des activations ({activations.length})
            </h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-[rgba(110,119,135,0.25)] bg-[#0D1017]/60 text-xs font-bold text-[#9BA3B0]">
                  <th className="py-3 px-6">Date</th>
                  <th className="py-3 px-4">Adresse MAC</th>
                  <th className="py-3 px-4">Formule</th>
                  <th className="py-3 px-4">Crédits</th>
                  <th className="py-3 px-4">Note</th>
                  <th className="py-3 px-6 text-right">Opérateur</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[rgba(110,119,135,0.18)] text-xs">
                {activations.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="py-8 px-6 text-center text-[#9BA3B0]">
                      Aucune activation enregistrée.
                    </td>
                  </tr>
                ) : (
                  activations.map((act) => (
                    <tr key={act.id} className="hover:bg-[#222938]/55 transition-colors">
                      <td className="py-3 px-6 font-mono text-[#9BA3B0] tabular-nums">
                        {new Date(act.createdAt).toLocaleString('fr-FR')}
                      </td>
                      <td className="py-3 px-4 font-mono text-white font-bold tabular-nums">
                        {act.macAddress}
                      </td>
                      <td className="py-3 px-4 text-emerald-400 font-bold">
                        {act.plan === 'active_lifetime' ? 'À vie (Lifetime)' : '1 An'}
                      </td>
                      <td className="py-3 px-4 font-mono font-bold text-[#E2AF3B] tabular-nums">
                        {act.creditsUsed === 0 ? 'Admin (∞)' : `-${act.creditsUsed} cr.`}
                      </td>
                      <td className="py-3 px-4 text-[#D0D6E0]">{act.note || '—'}</td>
                      <td className="py-3 px-6 text-right font-mono text-[#9BA3B0]">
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
          className="fixed inset-0 z-50 bg-[#0D1017]/80 backdrop-blur-md flex items-center justify-center p-4"
        >
          <div className="w-full max-w-md rounded-2xl diamond-glass border border-[#E2AF3B]/30 shadow-2xl p-6 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-extrabold text-white">
                Vendre / Ajuster des crédits
              </h3>
              <button
                type="button"
                onClick={() => setCreditModalTarget(null)}
                className="p-1 text-[#9BA3B0] hover:text-white cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 space-y-1 text-xs">
              <div className="font-bold text-white">{creditModalTarget.displayName}</div>
              <div className="font-mono text-[#9BA3B0]">{creditModalTarget.email}</div>
              <div className="text-[#D0D6E0] pt-1">
                Solde actuel :{' '}
                <span className="font-mono font-bold text-[#E2AF3B] tabular-nums">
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
                  className={`px-3 py-1.5 rounded-lg border text-xs font-mono font-bold tabular-nums cursor-pointer transition-colors ${
                    creditDeltaInput === String(preset)
                      ? 'diamond-gold-gradient border-[#E2AF3B] text-[#0D1017] diamond-neon-glow'
                      : 'bg-[#0D1017] border-[rgba(110,119,135,0.25)] text-[#9BA3B0] hover:text-white hover:border-[#E2AF3B]/50'
                  }`}
                >
                  {preset > 0 ? `+${preset}` : preset}
                </button>
              ))}
            </div>

            <div className="space-y-3">
              <div className="space-y-1">
                <label className="text-xs font-bold text-[#9BA3B0]">
                  Nombre de crédits à ajouter (ou négatif pour retirer)
                </label>
                <input
                  type="number"
                  value={creditDeltaInput}
                  onChange={(e) => setCreditDeltaInput(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-white tabular-nums"
                />
              </div>
              <div className="space-y-1">
                <label className="text-xs font-bold text-[#9BA3B0]">Note / Référence paiement</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={creditNoteInput}
                  onChange={(e) => setCreditNoteInput(e.target.value)}
                  placeholder="Ex: Virement reçu — Pack 50 crédits"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setCreditModalTarget(null)}
                className="px-4 py-2 text-xs font-bold text-[#9BA3B0] hover:text-white cursor-pointer"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={mutating}
                onClick={() => void handleConfirmAdjustCredits()}
                className="px-5 py-2.5 diamond-gradient-cta disabled:opacity-50 text-[#0D1017] text-xs font-bold rounded-lg cursor-pointer"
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
          className="fixed inset-0 z-50 bg-[#0D1017]/80 backdrop-blur-md flex items-center justify-center p-4"
        >
          <div className="w-full max-w-md rounded-2xl diamond-glass border border-rose-500/35 shadow-2xl p-6 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-extrabold text-white flex items-center gap-2">
                <Ban className="w-5 h-5 text-rose-400" />
                Bloquer ce revendeur
              </h3>
              <button
                type="button"
                onClick={() => setBlockModalTarget(null)}
                className="p-1 text-[#9BA3B0] hover:text-white cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <p className="text-xs text-[#9BA3B0] leading-relaxed">
              Le revendeur{' '}
              <span className="font-bold text-white">{blockModalTarget.displayName}</span> (
              <span className="font-mono text-[#E2AF3B]">{blockModalTarget.email}</span>) sera immédiatement bloqué
              côté serveur Firestore et ne pourra plus utiliser ses crédits ni activer d’appareils.
            </p>

            <div className="space-y-1.5">
              <label className="text-xs font-bold text-[#9BA3B0]">
                Motif du blocage (affiché au revendeur)
              </label>
              <input
                type="text"
                maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                value={blockReasonInput}
                onChange={(e) => setBlockReasonInput(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-rose-400 focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
              />
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setBlockModalTarget(null)}
                className="px-4 py-2 text-xs font-bold text-[#9BA3B0] hover:text-white cursor-pointer"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={mutating}
                onClick={() =>
                  void handleConfirmBlockToggle(blockModalTarget, true, blockReasonInput)
                }
                className="inline-flex items-center gap-1.5 px-5 py-2.5 bg-rose-600 hover:bg-rose-700 disabled:opacity-50 text-white text-xs font-bold rounded-lg cursor-pointer transition-colors"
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

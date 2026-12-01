import React, { useCallback, useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  Ban,
  Check,
  CheckCircle2,
  Coins,
  Crown,
  Infinity as InfinityIcon,
  Inbox,
  KeyRound,
  Mail,
  MessageSquare,
  Plus,
  RefreshCw,
  Search,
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
  formatMacInput,
  getLicenseLabel,
  getPlatformLabel,
  isValidMac,
  type ActivationRecord,
  type ContactMessage,
  type ContactMessageStatus,
  type CreditTransfer,
  type DiamondDevice,
  type ResellerInvite,
  type ResellerProfile,
} from '../types/diamond';
import {
  adjustResellerCreditsAdmin,
  createResellerAccountAdmin,
  deleteContactMessageAdmin,
  deleteResellerOrInviteAdmin,
  fetchAllResellersAndInvitesAdmin,
  fetchContactMessagesAdmin,
  fetchCreditTransfersAdmin,
  setResellerBlockStatusAdmin,
  updateContactMessageStatusAdmin,
} from '../lib/diamondService';
import { GmailWorkspacePortal } from './GmailWorkspacePortal';

interface AdminDashboardProps {
  authUser: User | null;
  gmailAccessToken: string | null;
  currentProfile: ResellerProfile;
  devices: DiamondDevice[];
  activations: ActivationRecord[];
  onSignInGoogle: () => Promise<void>;
  onTokenExpired: () => void;
  onActivateMac: (params: {
    macAddress: string;
    deviceKey?: string;
    plan: 'active_yearly' | 'active_lifetime';
    note: string;
  }) => Promise<{ ok: boolean; message: string }>;
  onOpenDevicePlaylists: (mac: string, key: string) => Promise<void>;
  onForceSyncDevice: (device: DiamondDevice) => Promise<{ ok: boolean; message: string }>;
}

type AdminTab = 'resellers' | 'devices' | 'messages' | 'gmail' | 'history';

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
  authUser,
  gmailAccessToken,
  currentProfile,
  devices,
  activations,
  onSignInGoogle,
  onTokenExpired,
  onActivateMac,
  onOpenDevicePlaylists,
  onForceSyncDevice,
}) => {
  const isAdmin =
    Boolean(authUser) &&
    ((authUser?.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase() ||
      currentProfile.role === 'admin');

  const [activeTab, setActiveTab] = useState<AdminTab>('resellers');
  const [loading, setLoading] = useState(false);
  const [resellers, setResellers] = useState<ResellerProfile[]>([]);
  const [invites, setInvites] = useState<ResellerInvite[]>([]);
  const [transfers, setTransfers] = useState<CreditTransfer[]>([]);
  const [messages, setMessages] = useState<ContactMessage[]>([]);
  const [feedback, setFeedback] = useState<{ type: 'ok' | 'error'; text: string } | null>(null);

  // Create Reseller form state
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
      const [resData, trData, msgData] = await Promise.all([
        fetchAllResellersAndInvitesAdmin(),
        fetchCreditTransfersAdmin(),
        fetchContactMessagesAdmin(),
      ]);
      setResellers(resData.resellers);
      setInvites(resData.invites);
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
      if (row.role === 'admin') return false; // Keep admin out of reseller block/sell list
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

  const totalResellerCount = useMemo(
    () => unifiedResellers.filter((r) => r.role !== 'admin').length,
    [unifiedResellers]
  );
  const blockedResellerCount = useMemo(
    () => unifiedResellers.filter((r) => r.role !== 'admin' && r.isBlocked).length,
    [unifiedResellers]
  );
  const unreadMessagesCount = useMemo(
    () => messages.filter((m) => m.status === 'new').length,
    [messages]
  );

  const filteredDevices = useMemo(() => {
    const q = deviceSearch.trim().toLowerCase();
    return devices.filter(
      (d) =>
        !q ||
        d.macAddress.toLowerCase().includes(q) ||
        d.deviceKey.includes(q) ||
        getPlatformLabel(d.platform).toLowerCase().includes(q)
    );
  }, [devices, deviceSearch]);

  const filteredMessages = useMemo(() => {
    return messages.filter((m) => msgFilter === 'all' || m.status === msgFilter);
  }, [messages, msgFilter]);

  // =========================================================================
  // ADMIN ACCESS GATE
  // =========================================================================
  if (!isAdmin) {
    return (
      <section className="max-w-3xl mx-auto px-6 py-16">
        <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-8 sm:p-10 space-y-6 text-center">
          <div className="w-12 h-12 rounded-xl bg-[#08090D] border border-[#1F2433] flex items-center justify-center mx-auto">
            <ShieldCheck className="w-6 h-6 text-[#38BDF8]" />
          </div>
          <div className="space-y-2">
            <h1 className="text-2xl font-bold text-white tracking-tight">
              Espace Administrateur Diamond+
            </h1>
            <p className="text-sm text-slate-400 max-w-md mx-auto leading-relaxed">
              Cet espace est strictement réservé à l’administrateur principal (
              <span className="font-mono text-slate-200">{BOOTSTRAPPED_ADMIN_EMAIL}</span>) pour
              créer des comptes revendeurs, vendre des crédits (solde infini), bloquer les comptes
              impayés et gérer les appareils.
            </p>
          </div>
          {authUser ? (
            <div className="rounded-xl bg-red-950/30 border border-red-900/50 px-5 py-4 text-xs text-red-300">
              Connecté actuellement avec <span className="font-mono">{authUser.email}</span>.
              Déconnectez-vous puis connectez-vous avec{' '}
              <span className="font-mono font-semibold">{BOOTSTRAPPED_ADMIN_EMAIL}</span>.
            </div>
          ) : (
            <button
              type="button"
              onClick={() => void onSignInGoogle()}
              className="inline-flex items-center justify-center gap-2 px-6 py-3 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-sm font-semibold rounded-xl transition-colors cursor-pointer"
            >
              Connexion Administrateur Google
            </button>
          )}
        </div>
      </section>
    );
  }

  // =========================================================================
  // HANDLERS
  // =========================================================================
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
          : `Nouveau revendeur ${res.email} créé avec ${creditsNum} crédits. Ses crédits seront actifs dès sa connexion Google.`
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

  const handleConfirmBlockToggle = async (target: UnifiedResellerRow, nextBlocked: boolean, reason: string) => {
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
          ? `Revendeur ${target.displayName} bloqué. Il ne peut plus activer d’appareils.`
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
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-8">
      {/* Header */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-6">
        <div className="space-y-2">
          <div className="text-xs font-medium text-[#38BDF8]">
            Console Super-Administrateur · {authUser?.email}
          </div>
          <h1 className="text-3xl font-bold text-white tracking-tight">
            Administration Diamond+ & Gestion Revendeurs
          </h1>
          <p className="text-sm text-slate-400 max-w-2xl">
            Créez des revendeurs, attribuez ou retirez des crédits depuis votre réserve infinie,
            bloquez instantanément les comptes impayés et synchronisez les appareils Android.
          </p>
        </div>

        <button
          type="button"
          onClick={() => void refreshAdminData()}
          disabled={loading}
          className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#12151E] hover:bg-[#1A1F2E] border border-[#1F2433] text-xs font-semibold text-white rounded-xl transition-colors whitespace-nowrap shrink-0 cursor-pointer"
        >
          <RefreshCw className={`w-3.5 h-3.5 text-[#38BDF8] ${loading ? 'animate-spin' : ''}`} />
          Actualiser
        </button>
      </div>

      {/* KPI Strip */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
        <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Crédits Administrateur</span>
            <InfinityIcon className="w-4 h-4 text-[#38BDF8]" />
          </div>
          <div className="text-3xl font-bold text-[#38BDF8] font-mono tabular-nums flex items-baseline gap-2">
            <span>∞</span>
            <span className="text-sm font-sans font-medium text-slate-300">Illimité</span>
          </div>
          <div className="text-xs text-slate-500">0 crédit débité sur vos activations</div>
        </div>

        <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Revendeurs</span>
            <Users className="w-4 h-4 text-[#38BDF8]" />
          </div>
          <div className="text-3xl font-bold text-white font-mono tabular-nums">
            {totalResellerCount}
          </div>
          <div className="text-xs text-slate-400">
            {totalResellerCount - blockedResellerCount} actif(s) ·{' '}
            <span className={blockedResellerCount > 0 ? 'text-red-400 font-medium' : ''}>
              {blockedResellerCount} bloqué(s)
            </span>
          </div>
        </div>

        <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Appareils & Activations</span>
            <Crown className="w-4 h-4 text-emerald-400" />
          </div>
          <div className="text-3xl font-bold text-white font-mono tabular-nums">
            {devices.length}
          </div>
          <div className="text-xs text-slate-400">
            {activations.length} activation(s) enregistrée(s)
          </div>
        </div>

        <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-2">
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Messages Contact</span>
            <MessageSquare className="w-4 h-4 text-[#38BDF8]" />
          </div>
          <div className="text-3xl font-bold text-white font-mono tabular-nums">
            {messages.length}
          </div>
          <div className="text-xs text-slate-400">
            <span className={unreadMessagesCount > 0 ? 'text-amber-400 font-medium' : ''}>
              {unreadMessagesCount} nouveau(x)
            </span>
          </div>
        </div>
      </div>

      {/* Feedback Banner */}
      {feedback && (
        <div
          className={`rounded-xl px-5 py-3.5 text-sm border flex items-center gap-2.5 ${
            feedback.type === 'ok'
              ? 'bg-[#12151E] border-emerald-500/40 text-emerald-300'
              : 'bg-red-950/40 border-red-900/60 text-red-300'
          }`}
        >
          <Check className="w-4 h-4 shrink-0" />
          <span>{feedback.text}</span>
        </div>
      )}

      {/* Navigation Tabs */}
      <div className="flex flex-wrap items-center gap-1 p-1 bg-[#12151E] border border-[#1F2433] rounded-xl w-fit">
        {(
          [
            ['resellers', 'Revendeurs & Crédits'],
            ['devices', 'Appareils & Sync MAC'],
            ['messages', `Messages Contact (${unreadMessagesCount})`],
            ['gmail', 'Boîte Gmail'],
            ['history', 'Historique'],
          ] as const
        ).map(([id, label]) => (
          <button
            key={id}
            type="button"
            onClick={() => setActiveTab(id)}
            className={`px-4 py-2 text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
              activeTab === id
                ? 'bg-[#2563EB] text-white'
                : 'text-slate-400 hover:text-white'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* =================================================================== */}
      {/* TAB 1: RESELLERS, INFINITE CREDIT SALES & BLOCKING                  */}
      {/* =================================================================== */}
      {activeTab === 'resellers' && (
        <div className="space-y-8">
          {/* Create Reseller Form */}
          <form
            onSubmit={handleCreateReseller}
            className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 sm:p-7 space-y-5"
          >
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <UserPlus className="w-5 h-5 text-[#38BDF8]" />
                <h2 className="text-lg font-bold text-white">
                  Créer un nouveau revendeur & attribuer des crédits
                </h2>
              </div>
              <span className="text-xs text-slate-400">
                Réserve admin : ∞ illimitée · Activé dès la connexion Google du revendeur
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs text-slate-400">Nom / Boutique du revendeur</label>
                <input
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={newName}
                  onChange={(e) => setNewName(e.target.value)}
                  placeholder="Ex: Boutique Atlas TV"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>

              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs text-slate-400">Adresse Gmail du revendeur</label>
                <input
                  type="email"
                  required
                  maxLength={120}
                  value={newEmail}
                  onChange={(e) => setNewEmail(e.target.value)}
                  placeholder="revendeur@gmail.com"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs text-slate-400">Crédits initiaux</label>
                <input
                  type="number"
                  min={0}
                  max={1000000}
                  value={newCredits}
                  onChange={(e) => setNewCredits(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white tabular-nums"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs text-slate-400">Téléphone / WhatsApp</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={newPhone}
                  onChange={(e) => setNewPhone(e.target.value)}
                  placeholder="+212 6..."
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>

              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs text-slate-400">Note paiement</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={newNote}
                  onChange={(e) => setNewNote(e.target.value)}
                  placeholder="Payé / À crédit"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-4 pt-2 border-t border-[#1F2433]">
              <div className="flex flex-wrap items-center gap-2 text-xs text-slate-400">
                <span>Packs rapides :</span>
                {[10, 25, 50, 100, 250].map((pack) => (
                  <button
                    key={pack}
                    type="button"
                    onClick={() => setNewCredits(String(pack))}
                    className={`px-2.5 py-1 rounded-md border text-xs font-mono tabular-nums cursor-pointer transition-colors ${
                      newCredits === String(pack)
                        ? 'bg-[#2563EB] border-[#2563EB] text-white'
                        : 'bg-[#08090D] border-[#1F2433] text-slate-300 hover:text-white'
                    }`}
                  >
                    {pack} cr.
                  </button>
                ))}
              </div>

              <button
                type="submit"
                disabled={creatingReseller}
                className="inline-flex items-center gap-2 px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                {creatingReseller ? 'Création en cours...' : 'Créer / Créditer le revendeur'}
              </button>
            </div>
          </form>

          {/* Resellers Management Table */}
          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
            <div className="p-6 border-b border-[#1F2433] flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div>
                <h2 className="text-base font-bold text-white">
                  Liste des revendeurs ({filteredResellers.length})
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  Vendez des crédits ou bloquez immédiatement un revendeur qui ne vous paie pas.
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-3">
                <div className="relative">
                  <Search className="w-4 h-4 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={resellerSearch}
                    onChange={(e) => setResellerSearch(e.target.value)}
                    placeholder="Nom, Gmail, téléphone..."
                    className="pl-9 pr-3.5 py-2 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-xs text-white w-56"
                  />
                </div>
                <div className="inline-flex items-center p-0.5 bg-[#08090D] border border-[#1F2433] rounded-lg">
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
                      className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
                        resellerFilter === val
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
                    <th className="py-3.5 px-6 font-medium">Revendeur</th>
                    <th className="py-3.5 px-4 font-medium">Téléphone / Note</th>
                    <th className="py-3.5 px-4 font-medium">Statut</th>
                    <th className="py-3.5 px-4 font-medium text-right">Crédits</th>
                    <th className="py-3.5 px-6 font-medium text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#1F2433] text-sm">
                  {filteredResellers.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-10 px-6 text-center text-xs text-slate-400">
                        Aucun revendeur trouvé. Utilisez le formulaire ci-dessus pour créer votre
                        premier revendeur.
                      </td>
                    </tr>
                  ) : (
                    filteredResellers.map((row) => (
                      <tr key={`${row.targetType}_${row.targetId}`} className="hover:bg-[#171B27]/50">
                        <td className="py-4 px-6">
                          <div className="font-semibold text-white">{row.displayName}</div>
                          <div className="text-xs font-mono text-slate-400">{row.email}</div>
                        </td>
                        <td className="py-4 px-4 text-xs text-slate-300">
                          <div>{row.phone || '—'}</div>
                          {row.note && <div className="text-slate-500 mt-0.5">{row.note}</div>}
                        </td>
                        <td className="py-4 px-4 text-xs">
                          <div
                            className={`font-semibold ${
                              row.isBlocked
                                ? 'text-red-400'
                                : row.statusLabel === 'Actif'
                                  ? 'text-emerald-400'
                                  : 'text-amber-400'
                            }`}
                          >
                            {row.statusLabel}
                          </div>
                          {row.isBlocked && row.blockedReason && (
                            <div className="text-[11px] text-red-300/80 mt-0.5 max-w-xs truncate">
                              {row.blockedReason}
                            </div>
                          )}
                        </td>
                        <td className="py-4 px-4 text-right font-mono font-bold text-white tabular-nums">
                          {row.credits}
                        </td>
                        <td className="py-4 px-6 text-right">
                          <div className="inline-flex items-center gap-2">
                            <button
                              type="button"
                              onClick={() => {
                                setCreditModalTarget(row);
                                setCreditDeltaInput('25');
                                setCreditNoteInput('Vente pack crédits');
                              }}
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer"
                            >
                              <Coins className="w-3.5 h-3.5" />
                              Crédits
                            </button>

                            {row.isBlocked ? (
                              <button
                                type="button"
                                disabled={mutating}
                                onClick={() => void handleConfirmBlockToggle(row, false, '')}
                                className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-emerald-600/20 hover:bg-emerald-600/30 border border-emerald-500/40 text-emerald-300 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer"
                              >
                                <Unlock className="w-3.5 h-3.5" />
                                Débloquer
                              </button>
                            ) : (
                              <button
                                type="button"
                                onClick={() => {
                                  setBlockModalTarget(row);
                                  setBlockReasonInput('Facture impayée — compte suspendu');
                                }}
                                className="inline-flex items-center gap-1 px-2.5 py-1.5 bg-red-950/50 hover:bg-red-950 border border-red-800/60 text-red-300 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer"
                              >
                                <Ban className="w-3.5 h-3.5" />
                                Bloquer
                              </button>
                            )}

                            <button
                              type="button"
                              disabled={mutating}
                              onClick={() => void handleDeleteReseller(row)}
                              title="Supprimer ce revendeur"
                              className="p-1.5 bg-[#08090D] hover:bg-red-950/60 border border-[#1F2433] text-slate-400 hover:text-red-300 rounded-md transition-colors cursor-pointer"
                            >
                              <Trash2 className="w-3.5 h-3.5" />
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

          {/* Credit Sales Ledger */}
          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
            <div className="p-6 border-b border-[#1F2433]">
              <h2 className="text-base font-bold text-white">
                Journal des ventes & attributions de crédits ({transfers.length})
              </h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#1F2433] text-xs text-slate-400">
                    <th className="py-3 px-6 font-medium">Date</th>
                    <th className="py-3 px-4 font-medium">Revendeur</th>
                    <th className="py-3 px-4 font-medium text-right">Variation</th>
                    <th className="py-3 px-4 font-medium text-right">Nouveau solde</th>
                    <th className="py-3 px-6 font-medium">Note</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#1F2433] text-xs">
                  {transfers.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-8 px-6 text-center text-slate-400">
                        Aucune attribution de crédit enregistrée pour le moment.
                      </td>
                    </tr>
                  ) : (
                    transfers.slice(0, 25).map((tr) => (
                      <tr key={tr.id} className="hover:bg-[#171B27]/50">
                        <td className="py-3 px-6 font-mono text-slate-400 tabular-nums">
                          {new Date(tr.createdAt).toLocaleString('fr-FR')}
                        </td>
                        <td className="py-3 px-4">
                          <span className="text-white font-medium">{tr.targetName}</span>{' '}
                          <span className="text-slate-500 font-mono">({tr.targetEmail})</span>
                        </td>
                        <td
                          className={`py-3 px-4 text-right font-mono font-bold tabular-nums ${
                            tr.deltaCredits >= 0 ? 'text-emerald-400' : 'text-red-400'
                          }`}
                        >
                          {tr.deltaCredits >= 0 ? `+${tr.deltaCredits}` : tr.deltaCredits} cr.
                        </td>
                        <td className="py-3 px-4 text-right font-mono text-white tabular-nums">
                          {tr.newBalance} cr.
                        </td>
                        <td className="py-3 px-6 text-slate-300">{tr.note || '—'}</td>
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
          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 sm:p-7 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <h2 className="text-lg font-bold text-white">
                Activation rapide Administrateur (Crédits ∞ Illimités)
              </h2>
              <span className="text-xs text-[#38BDF8]">
                Synchronisation directe vers l’application Android (MAC + Device Key)
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end">
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs text-slate-400">Adresse MAC</label>
                <input
                  type="text"
                  maxLength={17}
                  value={quickMac}
                  onChange={(e) => setQuickMac(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white tabular-nums"
                />
              </div>
              <div className="md:col-span-2 space-y-1.5">
                <label className="text-xs text-slate-400">Device Key (6 chiffres)</label>
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  value={quickKey}
                  onChange={(e) => setQuickKey(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
                  placeholder="688586"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white tabular-nums"
                />
              </div>
              <div className="md:col-span-3 space-y-1.5">
                <label className="text-xs text-slate-400">Note client</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={quickNote}
                  onChange={(e) => setQuickNote(e.target.value)}
                  placeholder="Ex: Client Salon VIP"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>
              <div className="md:col-span-4 flex items-center gap-2.5">
                <button
                  type="button"
                  disabled={mutating}
                  onClick={() => void handleQuickAdminActivate('active_yearly')}
                  className="flex-1 py-2.5 px-3 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  Activer 1 An (∞)
                </button>
                <button
                  type="button"
                  disabled={mutating}
                  onClick={() => void handleQuickAdminActivate('active_lifetime')}
                  className="flex-1 py-2.5 px-3 bg-[#08090D] hover:bg-[#171B27] border border-[#38BDF8]/50 text-[#38BDF8] text-xs font-semibold rounded-lg transition-colors whitespace-nowrap cursor-pointer"
                >
                  Activer À vie (∞)
                </button>
              </div>
            </div>
          </div>

          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
            <div className="p-6 border-b border-[#1F2433] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <h2 className="text-base font-bold text-white">
                Tous les appareils enregistrés ({filteredDevices.length})
              </h2>
              <div className="relative">
                <Search className="w-4 h-4 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={deviceSearch}
                  onChange={(e) => setDeviceSearch(e.target.value)}
                  placeholder="Rechercher MAC ou Device Key..."
                  className="pl-9 pr-3.5 py-2 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-xs text-white w-64"
                />
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="border-b border-[#1F2433] text-xs text-slate-400">
                    <th className="py-3.5 px-6 font-medium">Adresse MAC</th>
                    <th className="py-3.5 px-4 font-medium">Device Key</th>
                    <th className="py-3.5 px-4 font-medium">Licence</th>
                    <th className="py-3.5 px-4 font-medium">Expiration</th>
                    <th className="py-3.5 px-6 font-medium text-right">Gestion & Sync</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#1F2433] text-sm">
                  {filteredDevices.map((dev) => (
                    <tr key={dev.id} className="hover:bg-[#171B27]/50">
                      <td className="py-3.5 px-6 font-mono font-medium text-white tabular-nums">
                        {dev.macAddress}
                      </td>
                      <td className="py-3.5 px-4 font-mono text-slate-300 tabular-nums">
                        {dev.deviceKey}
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
                            className="px-2.5 py-1.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-white rounded-md whitespace-nowrap cursor-pointer"
                          >
                            Playlists
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              const r = await onForceSyncDevice(dev);
                              notify(r.ok ? 'ok' : 'error', r.message);
                            }}
                            className="px-2.5 py-1.5 bg-[#08090D] hover:bg-[#171B27] border border-[#38BDF8]/40 text-xs font-medium text-[#38BDF8] rounded-md whitespace-nowrap cursor-pointer"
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
                              className="px-2.5 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-xs font-medium text-white rounded-md whitespace-nowrap cursor-pointer"
                            >
                              À vie (∞)
                            </button>
                          )}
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
        <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
          <div className="p-6 border-b border-[#1F2433] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div className="flex items-center gap-2.5">
              <Inbox className="w-5 h-5 text-[#38BDF8]" />
              <h2 className="text-base font-bold text-white">
                Demandes reçues via « Contactez-nous » ({filteredMessages.length})
              </h2>
            </div>
            <div className="inline-flex items-center p-0.5 bg-[#08090D] border border-[#1F2433] rounded-lg">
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
                  className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap cursor-pointer ${
                    msgFilter === val
                      ? 'bg-[#171B27] text-white'
                      : 'text-slate-400 hover:text-white'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {filteredMessages.length === 0 ? (
            <div className="p-12 text-center text-xs text-slate-400">
              Aucun message client dans cette catégorie.
            </div>
          ) : (
            <div className="divide-y divide-[#1F2433]">
              {filteredMessages.map((msg) => (
                <div key={msg.id} className="p-6 space-y-3 hover:bg-[#171B27]/40 transition-colors">
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                    <div className="space-y-0.5">
                      <div className="flex flex-wrap items-center gap-2 text-sm">
                        <span className="font-bold text-white">{msg.subject}</span>
                        <span className="text-slate-500">·</span>
                        <span
                          className={`text-xs font-semibold ${
                            msg.status === 'new'
                              ? 'text-amber-400'
                              : msg.status === 'replied'
                                ? 'text-emerald-400'
                                : 'text-slate-400'
                          }`}
                        >
                          {msg.status === 'new'
                            ? 'Nouveau'
                            : msg.status === 'replied'
                              ? 'Répondu'
                              : 'Lu'}
                        </span>
                      </div>
                      <div className="text-xs text-slate-400">
                        De <span className="text-slate-200 font-medium">{msg.name}</span> (
                        <span className="font-mono">{msg.email}</span>)
                        {msg.phone ? ` · Tél : ${msg.phone}` : ''}
                        {msg.macAddress ? ` · MAC : ${msg.macAddress}` : ''}
                      </div>
                    </div>
                    <div className="text-xs font-mono text-slate-500 tabular-nums">
                      {new Date(msg.createdAt).toLocaleString('fr-FR')}
                    </div>
                  </div>

                  <p className="text-sm text-slate-300 leading-relaxed whitespace-pre-wrap">
                    {msg.message}
                  </p>

                  <div className="flex flex-wrap items-center gap-2 pt-2">
                    <a
                      href={`mailto:${msg.email}?subject=${encodeURIComponent(`Re: ${msg.subject}`)}`}
                      onClick={() => void handleMessageStatus(msg.id, 'replied')}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#2563EB] hover:bg-[#1D4ED8] text-white text-xs font-medium rounded-md transition-colors"
                    >
                      <Mail className="w-3.5 h-3.5" />
                      Répondre par Email
                    </a>
                    {msg.status !== 'replied' && (
                      <button
                        type="button"
                        onClick={() => void handleMessageStatus(msg.id, 'replied')}
                        className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-emerald-300 rounded-md cursor-pointer"
                      >
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        Marquer répondu
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setNewName(msg.name);
                        setNewEmail(msg.email);
                        setNewPhone(msg.phone);
                        setActiveTab('resellers');
                      }}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-[#08090D] hover:bg-[#171B27] border border-[#1F2433] text-xs font-medium text-[#38BDF8] rounded-md cursor-pointer"
                    >
                      <UserPlus className="w-3.5 h-3.5" />
                      Créer comme revendeur
                    </button>
                    <button
                      type="button"
                      onClick={() => void handleDeleteMessage(msg.id)}
                      className="inline-flex items-center gap-1.5 px-2.5 py-1.5 bg-[#08090D] hover:bg-red-950/60 border border-[#1F2433] text-xs text-slate-400 hover:text-red-300 rounded-md cursor-pointer"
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
        <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] overflow-hidden">
          <div className="p-6 border-b border-[#1F2433]">
            <h2 className="text-base font-bold text-white">
              Historique complet des activations ({activations.length})
            </h2>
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
                      Aucune activation enregistrée.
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
                      <td className="py-3 px-4 font-mono text-slate-200 tabular-nums">
                        {act.creditsUsed === 0 ? 'Admin (∞)' : `-${act.creditsUsed} cr.`}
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
      )}

      {/* =================================================================== */}
      {/* MODAL: SELL / ADJUST CREDITS FOR A RESELLER                         */}
      {/* =================================================================== */}
      {creditModalTarget && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-black/75 backdrop-blur-xs flex items-center justify-center p-4"
        >
          <div className="w-full max-w-md rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold text-white">Vendre / Ajuster des crédits</h3>
              <button
                type="button"
                onClick={() => setCreditModalTarget(null)}
                className="p-1 text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="rounded-xl bg-[#08090D] border border-[#1F2433] p-4 space-y-1 text-xs">
              <div className="font-semibold text-white">{creditModalTarget.displayName}</div>
              <div className="font-mono text-slate-400">{creditModalTarget.email}</div>
              <div className="text-slate-300 pt-1">
                Solde actuel :{' '}
                <span className="font-mono font-bold text-[#38BDF8] tabular-nums">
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
                  className={`px-3 py-1.5 rounded-lg border text-xs font-mono tabular-nums cursor-pointer ${
                    creditDeltaInput === String(preset)
                      ? 'bg-[#2563EB] border-[#2563EB] text-white'
                      : 'bg-[#08090D] border-[#1F2433] text-slate-300 hover:text-white'
                  }`}
                >
                  {preset > 0 ? `+${preset}` : preset}
                </button>
              ))}
            </div>

            <div className="space-y-3">
              <div className="space-y-1">
                <label className="text-xs text-slate-400">
                  Nombre de crédits à ajouter (ou négatif pour retirer)
                </label>
                <input
                  type="number"
                  value={creditDeltaInput}
                  onChange={(e) => setCreditDeltaInput(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white tabular-nums"
                />
              </div>
              <div className="space-y-1">
                <label className="text-xs text-slate-400">Note / Référence paiement</label>
                <input
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                  value={creditNoteInput}
                  onChange={(e) => setCreditNoteInput(e.target.value)}
                  placeholder="Ex: Virement reçu — Pack 50 crédits"
                  className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setCreditModalTarget(null)}
                className="px-4 py-2 text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={mutating}
                onClick={() => void handleConfirmAdjustCredits()}
                className="px-5 py-2.5 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-xs font-semibold rounded-lg cursor-pointer"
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
          className="fixed inset-0 z-50 bg-black/75 backdrop-blur-xs flex items-center justify-center p-4"
        >
          <div className="w-full max-w-md rounded-2xl bg-[#12151E] border border-[#1F2433] p-6 space-y-5">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold text-white flex items-center gap-2">
                <Ban className="w-5 h-5 text-red-400" />
                Bloquer ce revendeur
              </h3>
              <button
                type="button"
                onClick={() => setBlockModalTarget(null)}
                className="p-1 text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <p className="text-xs text-slate-300 leading-relaxed">
              Le revendeur <span className="font-semibold text-white">{blockModalTarget.displayName}</span>{' '}
              (<span className="font-mono">{blockModalTarget.email}</span>) sera immédiatement
              bloqué côté serveur Firestore et ne pourra plus utiliser ses crédits ni activer
              d’appareils tant que vous ne le débloquez pas.
            </p>

            <div className="space-y-1.5">
              <label className="text-xs text-slate-400">Motif du blocage (affiché au revendeur)</label>
              <input
                type="text"
                maxLength={BLUEPRINT_LIMITS.NOTE_MAX}
                value={blockReasonInput}
                onChange={(e) => setBlockReasonInput(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-lg bg-[#08090D] border border-[#1F2433] focus:border-red-500 focus:outline-none text-sm text-white"
              />
            </div>

            <div className="flex items-center justify-end gap-3 pt-2">
              <button
                type="button"
                onClick={() => setBlockModalTarget(null)}
                className="px-4 py-2 text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={mutating}
                onClick={() =>
                  void handleConfirmBlockToggle(blockModalTarget, true, blockReasonInput)
                }
                className="inline-flex items-center gap-1.5 px-5 py-2.5 bg-red-600 hover:bg-red-700 disabled:opacity-50 text-white text-xs font-semibold rounded-lg cursor-pointer"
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

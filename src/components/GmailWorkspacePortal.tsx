import React, { useCallback, useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  AlertTriangle,
  Check,
  FileEdit,
  Inbox,
  Mail,
  MailOpen,
  RefreshCw,
  Reply,
  Search,
  Send,
  Star,
  Trash2,
  X,
} from 'lucide-react';
import {
  DOWNLOADER_CODE,
  getLicenseLabel,
  type DiamondDevice,
} from '../types/diamond';
import {
  createGmailDraft,
  getGmailMessageDetail,
  GmailAuthExpiredError,
  listGmailMessages,
  modifyGmailMessageLabels,
  sendGmailMessage,
  trashGmailMessage,
  type GmailMessageDetail,
  type GmailMessageSummary,
} from '../lib/gmailService';

interface GmailWorkspacePortalProps {
  authUser: User | null;
  gmailAccessToken: string | null;
  devices: DiamondDevice[];
  onSignInGoogle: () => Promise<void>;
  onTokenExpired: () => void;
}

type MailboxFilter = 'INBOX' | 'UNREAD' | 'SENT' | 'STARRED';

type PendingMutation =
  | {
      kind: 'send';
      to: string;
      subject: string;
      body: string;
    }
  | {
      kind: 'draft';
      to: string;
      subject: string;
      body: string;
    }
  | {
      kind: 'trash';
      message: GmailMessageSummary;
    }
  | {
      kind: 'toggleRead';
      message: GmailMessageSummary;
      markAsUnread: boolean;
    }
  | {
      kind: 'toggleStar';
      message: GmailMessageSummary;
      star: boolean;
    };

function extractEmailAddress(rawHeader: string): string {
  const match = rawHeader.match(/<([^>]+)>/);
  return (match ? match[1] : rawHeader).trim();
}

export const GmailWorkspacePortal: React.FC<GmailWorkspacePortalProps> = ({
  authUser,
  gmailAccessToken,
  devices,
  onSignInGoogle,
  onTokenExpired,
}) => {
  const [activeFolder, setActiveFolder] = useState<MailboxFilter>('INBOX');
  const [searchQuery, setSearchQuery] = useState('');
  const [messages, setMessages] = useState<GmailMessageSummary[]>([]);
  const [selectedMessage, setSelectedMessage] = useState<GmailMessageDetail | null>(null);
  const [loadingList, setLoadingList] = useState(false);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [isConnecting, setIsConnecting] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  // Composer state
  const [mode, setMode] = useState<'reader' | 'compose'>('reader');
  const [toInput, setToInput] = useState('');
  const [subjectInput, setSubjectInput] = useState('');
  const [bodyInput, setBodyInput] = useState('');
  const [selectedDeviceId, setSelectedDeviceId] = useState<string>(devices[0]?.id ?? '');

  // Explicit confirmation modal state (mandatory for all mutating Gmail API calls)
  const [pendingMutation, setPendingMutation] = useState<PendingMutation | null>(null);
  const [executingMutation, setExecutingMutation] = useState(false);

  const showToast = (msg: string) => {
    setSuccessMsg(msg);
    setTimeout(() => setSuccessMsg(''), 4000);
  };

  const handleApiError = useCallback(
    (err: unknown) => {
      if (err instanceof GmailAuthExpiredError) {
        onTokenExpired();
        setErrorMsg(err.message);
        return;
      }
      setErrorMsg(err instanceof Error ? err.message : 'Erreur lors de la communication avec Gmail.');
    },
    [onTokenExpired]
  );

  const loadMessages = useCallback(
    async (folder: MailboxFilter, queryText: string) => {
      if (!gmailAccessToken) return;
      setLoadingList(true);
      setErrorMsg('');
      try {
        const list = await listGmailMessages(gmailAccessToken, {
          labelId: folder,
          query: queryText,
          maxResults: 15,
        });
        setMessages(list);
      } catch (err) {
        handleApiError(err);
      } finally {
        setLoadingList(false);
      }
    },
    [gmailAccessToken, handleApiError]
  );

  useEffect(() => {
    if (gmailAccessToken) {
      void loadMessages(activeFolder, '');
    } else {
      setMessages([]);
      setSelectedMessage(null);
    }
  }, [gmailAccessToken, activeFolder, loadMessages]);

  const handleOpenMessage = async (msg: GmailMessageSummary) => {
    if (!gmailAccessToken) return;
    setMode('reader');
    setLoadingDetail(true);
    setErrorMsg('');
    try {
      const detail = await getGmailMessageDetail(gmailAccessToken, msg.id);
      setSelectedMessage(detail);
    } catch (err) {
      handleApiError(err);
    } finally {
      setLoadingDetail(false);
    }
  };

  const handleGoogleConnectClick = async () => {
    setIsConnecting(true);
    setErrorMsg('');
    try {
      await onSignInGoogle();
    } catch (err) {
      setErrorMsg(
        err instanceof Error ? err.message : 'Connexion Google interrompue. Veuillez réessayer.'
      );
    } finally {
      setIsConnecting(false);
    }
  };

  const applyDeviceTemplate = (templateType: 'activation' | 'setup') => {
    const dev = devices.find((d) => d.id === selectedDeviceId) || devices[0];
    if (!dev) return;

    if (templateType === 'activation') {
      const expText =
        dev.expiresAt === 'LIFETIME'
          ? 'Illimitée (À vie)'
          : dev.expiresAt
            ? new Date(dev.expiresAt).toLocaleDateString('fr-FR')
            : '7 jours';
      setSubjectInput(`Confirmation d'activation Diamond+ — MAC ${dev.macAddress}`);
      setBodyInput(
        [
          'Bonjour,',
          '',
          'Votre licence Diamond+ Media Player a bien été activée.',
          '',
          `• Adresse MAC : ${dev.macAddress}`,
          `• Device Key : ${dev.deviceKey}`,
          `• Statut de licence : ${getLicenseLabel(dev.licenseType)}`,
          `• Date d'expiration : ${expText}`,
          '',
          'Redémarrez simplement l’application Diamond+ sur votre téléviseur ou appareil Android pour appliquer les changements.',
          '',
          'Rappel légal : Diamond+ est strictement un lecteur multimédia et ne fournit aucun contenu.',
          '',
          'Cordialement,',
          'L’équipe Diamond+',
        ].join('\n')
      );
    } else {
      setSubjectInput(`Guide d'installation Diamond+ Android TV — MAC ${dev.macAddress}`);
      setBodyInput(
        [
          'Bonjour,',
          '',
          'Voici vos informations de connexion pour configurer votre lecteur multimédia Diamond+ :',
          '',
          `1. Téléchargez Diamond+ sur Android TV / Fire Stick avec le code Downloader : ${DOWNLOADER_CODE}`,
          `2. Adresse MAC de votre appareil : ${dev.macAddress}`,
          `3. Device Key (6 chiffres) : ${dev.deviceKey}`,
          '4. Connectez-vous sur le portail web Diamond+ « Manage Playlist » pour ajouter votre playlist M3U ou Xtream Codes.',
          '',
          'Rappel légal : Diamond+ est uniquement un lecteur multimédia et ne fournit ni chaînes ni playlists.',
          '',
          'Cordialement,',
          'Support Diamond+',
        ].join('\n')
      );
    }
  };

  const handleReplyToSelected = () => {
    if (!selectedMessage) return;
    const replyTo = extractEmailAddress(selectedMessage.from);
    const subj = selectedMessage.subject.toLowerCase().startsWith('re:')
      ? selectedMessage.subject
      : `Re: ${selectedMessage.subject}`;
    setToInput(replyTo);
    setSubjectInput(subj);
    setBodyInput(`\n\n--- Message original de ${selectedMessage.from} ---\n${selectedMessage.snippet}`);
    setMode('compose');
  };

  const requestSendEmail = (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    if (!toInput.trim() || !toInput.includes('@')) {
      setErrorMsg('Veuillez saisir une adresse e-mail de destinataire valide.');
      return;
    }
    if (!subjectInput.trim()) {
      setErrorMsg('Veuillez saisir un objet pour votre e-mail.');
      return;
    }
    if (!bodyInput.trim()) {
      setErrorMsg('Le contenu du message ne peut pas être vide.');
      return;
    }
    setPendingMutation({
      kind: 'send',
      to: toInput.trim(),
      subject: subjectInput.trim(),
      body: bodyInput,
    });
  };

  const requestSaveDraft = () => {
    setErrorMsg('');
    if (!subjectInput.trim() && !bodyInput.trim()) {
      setErrorMsg('Saisissez un objet ou un message avant d’enregistrer un brouillon.');
      return;
    }
    setPendingMutation({
      kind: 'draft',
      to: toInput.trim(),
      subject: subjectInput.trim() || '(Sans objet)',
      body: bodyInput,
    });
  };

  const executeConfirmedMutation = async () => {
    if (!pendingMutation || !gmailAccessToken) return;
    setExecutingMutation(true);
    setErrorMsg('');

    try {
      if (pendingMutation.kind === 'send') {
        await sendGmailMessage(gmailAccessToken, {
          to: pendingMutation.to,
          subject: pendingMutation.subject,
          body: pendingMutation.body,
        });
        setToInput('');
        setSubjectInput('');
        setBodyInput('');
        setMode('reader');
        showToast(`E-mail envoyé à ${pendingMutation.to}.`);
        await loadMessages(activeFolder, searchQuery);
      } else if (pendingMutation.kind === 'draft') {
        await createGmailDraft(gmailAccessToken, {
          to: pendingMutation.to,
          subject: pendingMutation.subject,
          body: pendingMutation.body,
        });
        showToast('Brouillon enregistré dans votre compte Gmail.');
      } else if (pendingMutation.kind === 'trash') {
        await trashGmailMessage(gmailAccessToken, pendingMutation.message.id);
        setMessages((prev) => prev.filter((m) => m.id !== pendingMutation.message.id));
        if (selectedMessage?.id === pendingMutation.message.id) {
          setSelectedMessage(null);
        }
        showToast('Message déplacé vers la corbeille Gmail.');
      } else if (pendingMutation.kind === 'toggleRead') {
        await modifyGmailMessageLabels(gmailAccessToken, pendingMutation.message.id, {
          addLabelIds: pendingMutation.markAsUnread ? ['UNREAD'] : [],
          removeLabelIds: pendingMutation.markAsUnread ? [] : ['UNREAD'],
        });
        setMessages((prev) =>
          prev.map((m) =>
            m.id === pendingMutation.message.id
              ? { ...m, isUnread: pendingMutation.markAsUnread }
              : m
          )
        );
        if (selectedMessage?.id === pendingMutation.message.id) {
          setSelectedMessage((prev) =>
            prev ? { ...prev, isUnread: pendingMutation.markAsUnread } : null
          );
        }
        showToast(
          pendingMutation.markAsUnread ? 'Message marqué comme non lu.' : 'Message marqué comme lu.'
        );
      } else if (pendingMutation.kind === 'toggleStar') {
        await modifyGmailMessageLabels(gmailAccessToken, pendingMutation.message.id, {
          addLabelIds: pendingMutation.star ? ['STARRED'] : [],
          removeLabelIds: pendingMutation.star ? [] : ['STARRED'],
        });
        setMessages((prev) =>
          prev.map((m) =>
            m.id === pendingMutation.message.id ? { ...m, isStarred: pendingMutation.star } : m
          )
        );
        if (selectedMessage?.id === pendingMutation.message.id) {
          setSelectedMessage((prev) =>
            prev ? { ...prev, isStarred: pendingMutation.star } : null
          );
        }
        showToast(pendingMutation.star ? 'Ajouté aux favoris Gmail.' : 'Retiré des favoris Gmail.');
      }
      setPendingMutation(null);
    } catch (err) {
      setPendingMutation(null);
      handleApiError(err);
    } finally {
      setExecutingMutation(false);
    }
  };

  // ===========================================================================
  // AUTH GATE (Official Sign in with Google button whenever token unavailable)
  // ===========================================================================
  if (!gmailAccessToken) {
    return (
      <section className="max-w-4xl mx-auto px-6 py-16">
        <div className="rounded-2xl diamond-glass p-8 sm:p-12 space-y-8">
          <div className="space-y-3">
            <div className="text-xs font-mono font-bold text-[#E2AF3B]">
              Intégration Google Workspace · Gmail
            </div>
            <h1 className="text-3xl font-extrabold text-white tracking-tight">
              Centre E-mail & Support Clients Gmail
            </h1>
            <p className="text-sm text-[#9BA3B0] leading-relaxed max-w-2xl">
              Connectez votre compte Gmail pour consulter vos demandes clients, répondre directement
              depuis <span className="font-bold text-white">Diamond</span><span className="font-bold text-[#E2AF3B]">+</span> et envoyer en un clic les
              confirmations d’activation de licences (Adresse MAC, Device Key et guide
              d’installation).
            </p>
          </div>

          {errorMsg && (
            <div
              role="alert"
              className="text-xs text-red-300 bg-red-950/40 border border-red-900/60 rounded-xl px-4 py-3"
            >
              {errorMsg}
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-1.5">
              <div className="text-sm font-semibold text-white">Boîte de réception</div>
              <p className="text-xs text-[#9BA3B0] leading-relaxed">
                Lisez, recherchez et organisez vos messages clients directement dans votre espace.
              </p>
            </div>
            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-1.5">
              <div className="text-sm font-semibold text-white">Reçus d’activation</div>
              <p className="text-xs text-[#9BA3B0] leading-relaxed">
                Pré-remplissez automatiquement la MAC, la Device Key et la date d’expiration.
              </p>
            </div>
            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 space-y-1.5">
              <div className="text-sm font-semibold text-white">Contrôle explicite</div>
              <p className="text-xs text-[#9BA3B0] leading-relaxed">
                Chaque envoi, brouillon ou suppression demande votre confirmation explicite.
              </p>
            </div>
          </div>

          <div className="pt-2 flex flex-col sm:flex-row sm:items-center gap-4">
            {/* Official Google Sign-In Button Styling */}
            <button
              type="button"
              onClick={handleGoogleConnectClick}
              disabled={isConnecting}
              className="inline-flex items-center justify-center gap-3 px-5 py-3 rounded-lg bg-white hover:bg-slate-100 text-[#1F1F1F] text-sm font-medium border border-[#747775] shadow-sm transition-colors disabled:opacity-60 cursor-pointer"
            >
              <svg
                version="1.1"
                xmlns="http://www.w3.org/2000/svg"
                viewBox="0 0 48 48"
                className="w-5 h-5 shrink-0 block"
                aria-hidden="true"
              >
                <path
                  fill="#EA4335"
                  d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"
                />
                <path
                  fill="#4285F4"
                  d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"
                />
                <path
                  fill="#FBBC05"
                  d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"
                />
                <path
                  fill="#34A853"
                  d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"
                />
                <path fill="none" d="M0 0h48v48H0z" />
              </svg>
              <span>{isConnecting ? 'Connexion à Google...' : 'Sign in with Google'}</span>
            </button>

            {authUser?.email && (
              <span className="text-xs text-[#9BA3B0]">
                Session active : {authUser.email} — autorisez l’accès Gmail pour continuer.
              </span>
            )}
          </div>
        </div>
      </section>
    );
  }

  // ===========================================================================
  // AUTHENTICATED GMAIL WORKSPACE
  // ===========================================================================
  const folders: { id: MailboxFilter; label: string }[] = [
    { id: 'INBOX', label: 'Boîte de réception' },
    { id: 'UNREAD', label: 'Non lus' },
    { id: 'SENT', label: 'Envoyés' },
    { id: 'STARRED', label: 'Favoris' },
  ];

  return (
    <section className="max-w-7xl mx-auto px-6 py-10 space-y-6">
      {/* Header Bar */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <div className="text-xs font-medium text-[#E2AF3B]">
            Gmail connecté · {authUser?.email ?? 'Compte Google'}
          </div>
          <h1 className="text-2xl sm:text-3xl font-bold text-white tracking-tight">
            Messagerie Support & Notifications
          </h1>
        </div>
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => void loadMessages(activeFolder, searchQuery)}
            disabled={loadingList}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl diamond-glass hover:border-[#E2AF3B]/50 text-xs font-semibold text-white transition-colors cursor-pointer"
          >
            <RefreshCw className={`w-3.5 h-3.5 text-[#E2AF3B] ${loadingList ? 'animate-spin' : ''}`} />
            Actualiser
          </button>
          <button
            type="button"
            onClick={() => {
              setMode('compose');
              setErrorMsg('');
            }}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl diamond-gradient-cta text-xs font-bold text-[#0D1017] transition-all cursor-pointer"
          >
            <FileEdit className="w-3.5 h-3.5" />
            Nouveau message
          </button>
        </div>
      </div>

      {errorMsg && (
        <div
          role="alert"
          className="text-xs text-rose-200 bg-rose-500/12 border border-rose-500/35 rounded-xl px-4 py-3 flex items-center justify-between gap-4"
        >
          <span>{errorMsg}</span>
          <button
            type="button"
            onClick={() => setErrorMsg('')}
            className="text-rose-200 hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {successMsg && (
        <div className="text-xs text-emerald-200 bg-emerald-500/15 border border-emerald-500/40 rounded-xl px-4 py-3 flex items-center gap-2">
          <Check className="w-4 h-4 shrink-0" />
          <span>{successMsg}</span>
        </div>
      )}

      {/* Main 2-Column Split */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left Column: Folders + Search + Message List */}
        <div className="lg:col-span-5 rounded-2xl diamond-glass overflow-hidden">
          <div className="p-4 border-b border-[rgba(110,119,135,0.25)] space-y-3">
            <div className="flex flex-wrap gap-2">
              {folders.map((f) => (
                <button
                  key={f.id}
                  type="button"
                  onClick={() => setActiveFolder(f.id)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                    activeFolder === f.id
                      ? 'diamond-gold-gradient text-[#0D1017] diamond-neon-glow'
                      : 'bg-[#0D1017] text-[#9BA3B0] hover:text-white border border-[rgba(110,119,135,0.25)]'
                  }`}
                >
                  {f.label}
                </button>
              ))}
            </div>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                void loadMessages(activeFolder, searchQuery);
              }}
              className="flex gap-2"
            >
              <div className="relative flex-1">
                <Search className="w-3.5 h-3.5 text-[#9BA3B0] absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Rechercher un client, une MAC..."
                  className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-xs text-white placeholder:text-[#6E7787]"
                />
              </div>
              <button
                type="submit"
                className="px-3 py-2 rounded-lg bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-medium text-white cursor-pointer"
              >
                Filtrer
              </button>
            </form>
          </div>

          <div className="divide-y divide-[rgba(110,119,135,0.18)] max-h-[560px] overflow-y-auto">
            {loadingList ? (
              <div className="p-8 text-center text-xs text-[#9BA3B0]">
                Chargement des messages Gmail...
              </div>
            ) : messages.length === 0 ? (
              <div className="p-8 text-center space-y-2">
                <Inbox className="w-6 h-6 text-[#9BA3B0] mx-auto" />
                <p className="text-xs text-[#9BA3B0]">Aucun message dans ce dossier.</p>
              </div>
            ) : (
              messages.map((msg) => {
                const isSelected = mode === 'reader' && selectedMessage?.id === msg.id;
                return (
                  <button
                    key={msg.id}
                    type="button"
                    onClick={() => void handleOpenMessage(msg)}
                    className={`w-full text-left p-4 transition-colors cursor-pointer ${
                      isSelected ? 'bg-[#E2AF3B]/12 ring-1 ring-inset ring-[#E2AF3B]/35' : 'hover:bg-[#222938]/55'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2 mb-1">
                      <span
                        className={`text-xs truncate ${
                          msg.isUnread ? 'font-bold text-white' : 'font-medium text-[#D0D6E0]'
                        }`}
                      >
                        {msg.from}
                      </span>
                      <div className="flex items-center gap-1.5 shrink-0">
                        {msg.isStarred && <Star className="w-3 h-3 text-[#E2AF3B] fill-[#E2AF3B]" />}
                        {msg.isUnread && (
                          <span className="w-2 h-2 rounded-full bg-[#E2AF3B]" aria-label="Non lu" />
                        )}
                      </div>
                    </div>
                    <div
                      className={`text-xs truncate mb-1 ${
                        msg.isUnread ? 'font-semibold text-white' : 'text-[#E5E9F0]'
                      }`}
                    >
                      {msg.subject}
                    </div>
                    <p className="text-[11px] text-[#9BA3B0] line-clamp-2">{msg.snippet}</p>
                  </button>
                );
              })
            )}
          </div>
        </div>

        {/* Right Column: Message Reader OR Composer */}
        <div className="lg:col-span-7 rounded-2xl diamond-glass p-6 sm:p-7 min-h-[560px]">
          {mode === 'compose' ? (
            <form onSubmit={requestSendEmail} className="space-y-5">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pb-4 border-b border-[rgba(110,119,135,0.25)]">
                <div>
                  <h2 className="text-lg font-bold text-white">Rédiger un e-mail via Gmail</h2>
                  <p className="text-xs text-[#9BA3B0]">
                    Utilisez un modèle Diamond+ ou rédigez un message personnalisé.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setMode('reader')}
                  className="text-xs text-[#9BA3B0] hover:text-white cursor-pointer self-start sm:self-auto"
                >
                  Fermer l’éditeur
                </button>
              </div>

              {/* Quick Diamond+ Device Template Bar */}
              {devices.length > 0 && (
                <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 space-y-3">
                  <div className="text-xs font-medium text-[#E2AF3B]">
                    Modèles rapides Diamond+ (pré-remplissage MAC & Device Key)
                  </div>
                  <div className="flex flex-col sm:flex-row gap-2">
                    <select
                      value={selectedDeviceId}
                      onChange={(e) => setSelectedDeviceId(e.target.value)}
                      className="flex-1 px-3 py-2 rounded-lg bg-[#1A1F29] border border-[rgba(110,119,135,0.25)] text-xs font-mono text-white"
                    >
                      {devices.map((d) => (
                        <option key={d.id} value={d.id}>
                          {d.macAddress} · Key {d.deviceKey} ({getLicenseLabel(d.licenseType)})
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      onClick={() => applyDeviceTemplate('activation')}
                      className="px-3 py-2 rounded-lg bg-[#1A1F29] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-medium text-white whitespace-nowrap cursor-pointer"
                    >
                      Reçu d’activation
                    </button>
                    <button
                      type="button"
                      onClick={() => applyDeviceTemplate('setup')}
                      className="px-3 py-2 rounded-lg bg-[#1A1F29] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-medium text-white whitespace-nowrap cursor-pointer"
                    >
                      Guide d’installation
                    </button>
                  </div>
                </div>
              )}

              <div className="space-y-4">
                <div className="space-y-1.5">
                  <label htmlFor="gmail-to" className="block text-xs font-medium text-[#9BA3B0]">
                    Destinataire (À)
                  </label>
                  <input
                    id="gmail-to"
                    type="email"
                    required
                    value={toInput}
                    onChange={(e) => setToInput(e.target.value)}
                    placeholder="client@exemple.com"
                    className="w-full px-3.5 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                  />
                </div>

                <div className="space-y-1.5">
                  <label htmlFor="gmail-subject" className="block text-xs font-medium text-[#9BA3B0]">
                    Objet
                  </label>
                  <input
                    id="gmail-subject"
                    type="text"
                    required
                    value={subjectInput}
                    onChange={(e) => setSubjectInput(e.target.value)}
                    placeholder="Confirmation d'activation Diamond+"
                    className="w-full px-3.5 py-2.5 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                  />
                </div>

                <div className="space-y-1.5">
                  <label htmlFor="gmail-body" className="block text-xs font-medium text-[#9BA3B0]">
                    Message
                  </label>
                  <textarea
                    id="gmail-body"
                    rows={10}
                    required
                    value={bodyInput}
                    onChange={(e) => setBodyInput(e.target.value)}
                    placeholder="Saisissez votre message..."
                    className="w-full px-3.5 py-3 rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787] leading-relaxed"
                  />
                </div>
              </div>

              <div className="flex flex-wrap items-center justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={requestSaveDraft}
                  className="px-4 py-2.5 rounded-xl bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-semibold text-white cursor-pointer"
                >
                  Enregistrer en brouillon
                </button>
                <button
                  type="submit"
                  className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl diamond-gradient-cta text-xs font-bold text-[#0D1017] cursor-pointer"
                >
                  <Send className="w-3.5 h-3.5" />
                  Envoyer via Gmail
                </button>
              </div>
            </form>
          ) : loadingDetail ? (
            <div className="h-full flex items-center justify-center py-24 text-xs text-[#9BA3B0]">
              Chargement du contenu de l’e-mail...
            </div>
          ) : selectedMessage ? (
            <div className="space-y-6">
              <div className="space-y-3 pb-5 border-b border-[rgba(110,119,135,0.25)]">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <h2 className="text-xl font-bold text-white leading-snug">
                    {selectedMessage.subject}
                  </h2>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={handleReplyToSelected}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg diamond-gold-gradient hover:brightness-105 text-xs font-bold text-[#0D1017] cursor-pointer"
                    >
                      <Reply className="w-3.5 h-3.5" />
                      Répondre
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setPendingMutation({
                          kind: 'toggleRead',
                          message: selectedMessage,
                          markAsUnread: !selectedMessage.isUnread,
                        })
                      }
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-medium text-white cursor-pointer"
                    >
                      {selectedMessage.isUnread ? (
                        <>
                          <MailOpen className="w-3.5 h-3.5" />
                          Marquer lu
                        </>
                      ) : (
                        <>
                          <Mail className="w-3.5 h-3.5" />
                          Non lu
                        </>
                      )}
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setPendingMutation({
                          kind: 'toggleStar',
                          message: selectedMessage,
                          star: !selectedMessage.isStarred,
                        })
                      }
                      className="p-1.5 rounded-lg bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-[#9BA3B0] hover:text-[#E2AF3B] cursor-pointer"
                      aria-label={
                        selectedMessage.isStarred ? 'Retirer des favoris' : 'Ajouter aux favoris'
                      }
                    >
                      <Star
                        className={`w-4 h-4 ${
                          selectedMessage.isStarred ? 'text-[#E2AF3B] fill-[#E2AF3B]' : ''
                        }`}
                      />
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setPendingMutation({
                          kind: 'trash',
                          message: selectedMessage,
                        })
                      }
                      className="p-1.5 rounded-lg bg-[#0D1017] hover:bg-rose-500/20 border border-[rgba(110,119,135,0.25)] hover:border-rose-500/35 text-[#9BA3B0] hover:text-rose-400 cursor-pointer"
                      aria-label="Déplacer vers la corbeille"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>

                <div className="text-xs text-[#9BA3B0] space-y-1">
                  <div>
                    <span className="text-[#6E7787]">De :</span>{' '}
                    <span className="text-white">{selectedMessage.from}</span>
                  </div>
                  {selectedMessage.to && (
                    <div>
                      <span className="text-[#6E7787]">À :</span>{' '}
                      <span className="text-[#D0D6E0]">{selectedMessage.to}</span>
                    </div>
                  )}
                  {selectedMessage.date && (
                    <div>
                      <span className="text-[#6E7787]">Date :</span> {selectedMessage.date}
                    </div>
                  )}
                </div>
              </div>

              <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-5 text-sm text-[#E5E9F0] whitespace-pre-wrap break-words leading-relaxed max-h-[380px] overflow-y-auto">
                {selectedMessage.bodyText || selectedMessage.snippet || '(Message vide)'}
              </div>
            </div>
          ) : (
            <div className="h-full flex flex-col items-center justify-center py-24 text-center space-y-3">
              <Mail className="w-8 h-8 text-[#9BA3B0]" />
              <div className="text-sm font-medium text-white">
                Sélectionnez un e-mail pour le lire
              </div>
              <p className="text-xs text-[#9BA3B0] max-w-sm">
                Ou cliquez sur « Nouveau message » pour envoyer une confirmation d’activation
                Diamond+ directement depuis votre adresse Gmail.
              </p>
            </div>
          )}
        </div>
      </div>

      {/* =================================================================== */}
      {/* EXPLICIT USER CONFIRMATION MODAL (Mandatory before Gmail mutations) */}
      {/* =================================================================== */}
      {pendingMutation && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-[#0D1017]/80 backdrop-blur-md flex items-center justify-center p-4"
        >
          <div className="w-full max-w-lg rounded-2xl diamond-glass border border-[#E2AF3B]/30 p-6 space-y-5 shadow-2xl">
            <div className="flex items-start gap-3">
              <div className="p-2 rounded-lg bg-[#E2AF3B]/15 border border-[#E2AF3B]/40 shrink-0">
                <AlertTriangle className="w-5 h-5 text-[#E2AF3B]" />
              </div>
              <div className="space-y-1">
                <h3 className="text-base font-bold text-white">
                  {pendingMutation.kind === 'send' && 'Confirmer l’envoi de l’e-mail via Gmail'}
                  {pendingMutation.kind === 'draft' && 'Confirmer la création du brouillon Gmail'}
                  {pendingMutation.kind === 'trash' && 'Déplacer cet e-mail vers la corbeille ?'}
                  {pendingMutation.kind === 'toggleRead' &&
                    (pendingMutation.markAsUnread
                      ? 'Marquer ce message comme non lu ?'
                      : 'Marquer ce message comme lu ?')}
                  {pendingMutation.kind === 'toggleStar' &&
                    (pendingMutation.star
                      ? 'Ajouter ce message aux favoris Gmail ?'
                      : 'Retirer ce message des favoris Gmail ?')}
                </h3>
                <p className="text-xs text-[#9BA3B0]">
                  Vérifiez les détails ci-dessous avant d’appliquer cette action sur votre compte
                  Gmail.
                </p>
              </div>
            </div>

            <div className="rounded-xl bg-[#0D1017] border border-[rgba(110,119,135,0.25)] p-4 space-y-2 text-xs">
              {(pendingMutation.kind === 'send' || pendingMutation.kind === 'draft') && (
                <>
                  <div className="text-[#9BA3B0]">
                    <span className="text-[#6E7787]">Destinataire :</span>{' '}
                    <span className="text-white font-medium">
                      {pendingMutation.to || '(Non spécifié)'}
                    </span>
                  </div>
                  <div className="text-[#9BA3B0]">
                    <span className="text-[#6E7787]">Objet :</span>{' '}
                    <span className="text-white font-medium">{pendingMutation.subject}</span>
                  </div>
                  <div className="pt-2 border-t border-[rgba(110,119,135,0.25)] text-[#D0D6E0] whitespace-pre-wrap max-h-40 overflow-y-auto">
                    {pendingMutation.body}
                  </div>
                </>
              )}

              {(pendingMutation.kind === 'trash' ||
                pendingMutation.kind === 'toggleRead' ||
                pendingMutation.kind === 'toggleStar') && (
                <>
                  <div className="text-[#9BA3B0]">
                    <span className="text-[#6E7787]">Expéditeur :</span>{' '}
                    <span className="text-white font-medium">{pendingMutation.message.from}</span>
                  </div>
                  <div className="text-[#9BA3B0]">
                    <span className="text-[#6E7787]">Objet :</span>{' '}
                    <span className="text-white font-medium">
                      {pendingMutation.message.subject}
                    </span>
                  </div>
                </>
              )}
            </div>

            <div className="flex items-center justify-end gap-3">
              <button
                type="button"
                disabled={executingMutation}
                onClick={() => setPendingMutation(null)}
                className="px-4 py-2 rounded-lg bg-[#0D1017] hover:bg-[#222938] border border-[rgba(110,119,135,0.25)] text-xs font-semibold text-[#9BA3B0] hover:text-white cursor-pointer"
              >
                Annuler
              </button>
              <button
                type="button"
                disabled={executingMutation}
                onClick={() => void executeConfirmedMutation()}
                className={`px-4 py-2 rounded-lg text-xs font-bold cursor-pointer disabled:opacity-60 ${
                  pendingMutation.kind === 'trash'
                    ? 'bg-rose-600 hover:bg-rose-700 text-white'
                    : 'diamond-gradient-cta text-[#0D1017]'
                }`}
              >
                {executingMutation
                  ? 'Exécution...'
                  : pendingMutation.kind === 'send'
                    ? 'Confirmer et envoyer'
                    : pendingMutation.kind === 'trash'
                      ? 'Confirmer la suppression'
                      : 'Confirmer'}
              </button>
            </div>
          </div>
        </div>
      )}
    </section>
  );
};

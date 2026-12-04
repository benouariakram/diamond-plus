import React, { useState } from 'react';
import type { User } from 'firebase/auth';
import {
  CheckCircle2,
  Clock,
  ExternalLink,
  Mail,
  MessageCircle,
  Send,
  ShieldCheck,
  Users,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEFAULT_PORTAL_SETTINGS,
  formatMacInput,
  type PortalSettings,
} from '../types/diamond';
import { submitContactMessageFirestore } from '../lib/diamondService';

interface ContactPageProps {
  authUser: User | null;
  portalSettings?: PortalSettings;
  onSignInGoogle: () => Promise<void>;
}

const CONTACT_SUBJECTS = [
  'Devenir Revendeur / Acheter des crédits (MAC + Device Key)',
  'Activation licence MAC (1 An ou À vie)',
  'Assistance synchronisation Android / TV',
  'Question facturation / Déblocage compte',
  'Autre demande',
];

const RESELLER_CREDIT_PACKS = [
  { pack: 'Pack Démarrage', credits: '10 crédits', detail: 'Jusqu’à 10 licences 1 An ou 5 À vie' },
  { pack: 'Pack Pro', credits: '25 crédits', detail: 'Idéal pour boutiques et installateurs TV' },
  { pack: 'Pack Business', credits: '50 crédits', detail: 'Tarif préférentiel revendeur agréé' },
  { pack: 'Pack Grossiste', credits: '100+ crédits', detail: 'Support prioritaire et recharge rapide' },
];

export const ContactPage: React.FC<ContactPageProps> = ({
  authUser,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  onSignInGoogle,
}) => {
  const [name, setName] = useState(authUser?.displayName || '');
  const [email, setEmail] = useState(authUser?.email || '');
  const [phone, setPhone] = useState('');
  const [subject, setSubject] = useState(CONTACT_SUBJECTS[0]);
  const [macAddress, setMacAddress] = useState('');
  const [message, setMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [sentSuccess, setSentSuccess] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const targetSupportEmail = portalSettings.supportEmail || BOOTSTRAPPED_ADMIN_EMAIL;
  const whatsappDigits = portalSettings.supportWhatsapp.replace(/[^0-9]/g, '') || '212600000000';

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setSentSuccess(false);

    const effectiveName = (name || authUser?.displayName || '').trim();
    const effectiveEmail = (email || authUser?.email || '').trim();

    if (!effectiveName) {
      setErrorMsg('Veuillez saisir votre nom.');
      return;
    }
    if (!effectiveEmail || !effectiveEmail.includes('@')) {
      setErrorMsg('Veuillez saisir une adresse email valide.');
      return;
    }
    if (message.trim().length < 5) {
      setErrorMsg('Veuillez détailler votre message (minimum 5 caractères).');
      return;
    }

    if (!authUser) {
      const mailtoBody = [
        `Nom : ${effectiveName}`,
        `Email : ${effectiveEmail}`,
        phone ? `Téléphone / WhatsApp : ${phone}` : '',
        macAddress ? `Adresse MAC : ${macAddress}` : '',
        '',
        message.trim(),
      ]
        .filter(Boolean)
        .join('\n');
      window.location.href = `mailto:${targetSupportEmail}?subject=${encodeURIComponent(
        `[Diamond+] ${subject}`
      )}&body=${encodeURIComponent(mailtoBody)}`;
      setSentSuccess(true);
      return;
    }

    setSubmitting(true);
    try {
      await submitContactMessageFirestore(authUser, {
        name: effectiveName,
        email: effectiveEmail,
        phone,
        subject,
        macAddress,
        message,
      });
      setSentSuccess(true);
      setMessage('');
      setMacAddress('');
    } catch (err) {
      setErrorMsg(
        err instanceof Error ? err.message : 'Erreur lors de l’envoi de votre message.'
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="max-w-7xl mx-auto px-6 py-12 lg:py-16 space-y-12">
      {/* Header */}
      <div className="space-y-3 max-w-2xl">
        <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#1D4ED8]">
          Support Client · Espace Revendeurs · Achat de Crédits
        </div>
        <h1 className="text-3xl sm:text-4xl font-extrabold text-[#0F172A] tracking-tight">
          Contactez l’équipe Diamond+
        </h1>
        <p className="text-base sm:text-lg text-slate-600 leading-relaxed">
          Besoin d’activer un appareil, d’ouvrir un terminal revendeur (MAC + Device Key) ou
          d’acheter un pack de crédits ? Envoyez-nous un message directement ici ou contactez-nous
          par email et WhatsApp.
        </p>
      </div>

      {/* Main 2-Column Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Left: Direct Contact Form (7 cols) */}
        <div className="lg:col-span-7 rounded-2xl bg-[#F8FAFC] border border-slate-200 p-7 sm:p-9 space-y-6 shadow-xs">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <h2 className="text-2xl font-extrabold text-[#0F172A]">Envoyer un message</h2>
            {!authUser && (
              <button
                type="button"
                onClick={() => void onSignInGoogle()}
                className="text-sm font-bold text-[#1D4ED8] hover:underline transition-colors cursor-pointer text-left sm:text-right"
              >
                Connexion Google (envoi direct au panel admin)
              </button>
            )}
          </div>

          {sentSuccess && (
            <div className="rounded-xl bg-emerald-50 border border-emerald-300 px-5 py-4 text-base text-emerald-900 flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 shrink-0 mt-0.5 text-emerald-600" />
              <div>
                <div className="font-bold">Message envoyé avec succès</div>
                <p className="text-sm text-emerald-800 mt-0.5">
                  L’administrateur ({targetSupportEmail}) a bien reçu votre demande et vous
                  répondra rapidement.
                </p>
              </div>
            </div>
          )}

          {errorMsg && (
            <div className="rounded-xl bg-red-50 border border-red-200 px-4 py-3 text-sm font-semibold text-red-700">
              {errorMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-name" className="text-sm font-bold text-[#0F172A]">
                  Votre nom / Boutique
                </label>
                <input
                  id="contact-name"
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="Ex: Karim — Boutique TV"
                  className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-email" className="text-sm font-bold text-[#0F172A]">
                  Adresse Email (Gmail)
                </label>
                <input
                  id="contact-email"
                  type="email"
                  required
                  maxLength={120}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="vous@gmail.com"
                  className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base text-[#0F172A]"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-phone" className="text-sm font-bold text-[#0F172A]">
                  Téléphone / WhatsApp (optionnel)
                </label>
                <input
                  id="contact-phone"
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="+212 6 00 00 00 00"
                  className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base text-[#0F172A]"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-mac" className="text-sm font-bold text-[#0F172A]">
                  Adresse MAC (optionnelle)
                </label>
                <input
                  id="contact-mac"
                  type="text"
                  maxLength={17}
                  value={macAddress}
                  onChange={(e) => setMacAddress(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base font-mono font-bold text-[#0F172A] tabular-nums"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-subject" className="text-sm font-bold text-[#0F172A]">
                Objet de votre demande
              </label>
              <select
                id="contact-subject"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base font-semibold text-[#0F172A]"
              >
                {CONTACT_SUBJECTS.map((subj) => (
                  <option key={subj} value={subj}>
                    {subj}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-message" className="text-sm font-bold text-[#0F172A]">
                Message
              </label>
              <textarea
                id="contact-message"
                required
                rows={5}
                maxLength={BLUEPRINT_LIMITS.MESSAGE_MAX}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                placeholder="Décrivez votre besoin (ouverture terminal revendeur MAC + Key, nombre de crédits souhaités, activation MAC, etc.)..."
                className="w-full px-4 py-3 rounded-xl bg-white border border-slate-300 focus:border-[#1D4ED8] focus:outline-none text-base text-[#0F172A] resize-y"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full inline-flex items-center justify-center gap-2 py-4 px-6 bg-[#1D4ED8] hover:bg-[#1E40AF] disabled:opacity-50 text-white text-base font-bold rounded-xl transition-colors cursor-pointer"
            >
              <Send className="w-4 h-4" />
              {submitting
                ? 'Envoi en cours...'
                : authUser
                  ? 'Envoyer directement à l’administrateur'
                  : 'Envoyer par Email'}
            </button>
          </form>
        </div>

        {/* Right: Direct Channels + Reseller Packs (5 cols) */}
        <div className="lg:col-span-5 space-y-6">
          <div className="rounded-2xl bg-[#F8FAFC] border border-slate-200 p-7 space-y-5">
            <h2 className="text-xl font-extrabold text-[#0F172A]">Coordonnées directes</h2>

            <div className="space-y-4 text-base">
              <div className="flex items-start gap-3">
                <Mail className="w-5 h-5 text-[#1D4ED8] mt-1 shrink-0" />
                <div>
                  <div className="text-xs font-bold text-slate-500">Email Administrateur</div>
                  <a
                    href={`mailto:${targetSupportEmail}`}
                    className="font-mono font-bold text-[#0F172A] hover:text-[#1D4ED8] transition-colors"
                  >
                    {targetSupportEmail}
                  </a>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <Clock className="w-5 h-5 text-[#1D4ED8] mt-1 shrink-0" />
                <div>
                  <div className="text-xs font-bold text-slate-500">Disponibilité support</div>
                  <div className="text-[#0F172A] font-medium">
                    7j/7 · Réponse rapide sous quelques heures
                  </div>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <ShieldCheck className="w-5 h-5 text-[#1D4ED8] mt-1 shrink-0" />
                <div>
                  <div className="text-xs font-bold text-slate-500">Rappel légal</div>
                  <div className="text-sm text-slate-600 leading-relaxed">
                    Diamond+ fournit uniquement le lecteur multimédia et les licences d’activation
                    d’appareils. Aucune playlist ni chaîne n’est vendue.
                  </div>
                </div>
              </div>
            </div>

            <a
              href={`https://wa.me/${whatsappDigits}?text=${encodeURIComponent(
                'Bonjour, je vous contacte au sujet de Diamond+ (activation / crédits revendeur).'
              )}`}
              target="_blank"
              rel="noopener noreferrer"
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-3.5 bg-[#16A34A] hover:bg-[#15803D] text-white text-base font-bold rounded-xl transition-colors"
            >
              <MessageCircle className="w-5 h-5" />
              Contacter sur WhatsApp ({portalSettings.supportWhatsapp})
              <ExternalLink className="w-4 h-4 opacity-80" />
            </a>
          </div>

          <div className="rounded-2xl bg-[#F8FAFC] border border-slate-200 p-7 space-y-4">
            <div className="flex items-center gap-2">
              <Users className="w-5 h-5 text-[#1D4ED8]" />
              <h2 className="text-lg font-extrabold text-[#0F172A]">Packs Crédits Revendeurs</h2>
            </div>
            <p className="text-sm text-slate-600 leading-relaxed">
              1 crédit active 1 licence annuelle (1 An) · 2 crédits activent 1 licence permanente
              (À vie). Connectez-vous avec votre Adresse MAC et Device Key revendeur pour vendre
              vos crédits.
            </p>
            <div className="divide-y divide-slate-200 border-t border-slate-200">
              {RESELLER_CREDIT_PACKS.map((item) => (
                <div key={item.pack} className="py-3.5 flex items-center justify-between gap-3">
                  <div>
                    <div className="text-base font-bold text-[#0F172A]">{item.pack}</div>
                    <div className="text-sm text-slate-600">{item.detail}</div>
                  </div>
                  <div className="font-mono text-base font-extrabold text-[#1D4ED8] tabular-nums whitespace-nowrap">
                    {item.credits}
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </section>
  );
};

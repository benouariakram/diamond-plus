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
  formatMacInput,
} from '../types/diamond';
import { submitContactMessageFirestore } from '../lib/diamondService';

interface ContactPageProps {
  authUser: User | null;
  onSignInGoogle: () => Promise<void>;
}

const CONTACT_SUBJECTS = [
  'Devenir Revendeur / Acheter des crédits',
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

export const ContactPage: React.FC<ContactPageProps> = ({ authUser, onSignInGoogle }) => {
  const [name, setName] = useState(authUser?.displayName || '');
  const [email, setEmail] = useState(authUser?.email || '');
  const [phone, setPhone] = useState('');
  const [subject, setSubject] = useState(CONTACT_SUBJECTS[0]);
  const [macAddress, setMacAddress] = useState('');
  const [message, setMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [sentSuccess, setSentSuccess] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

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
      window.location.href = `mailto:${BOOTSTRAPPED_ADMIN_EMAIL}?subject=${encodeURIComponent(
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
        <div className="text-xs font-medium text-[#38BDF8]">
          Support Client · Espace Revendeurs · Achat de Crédits
        </div>
        <h1 className="text-3xl sm:text-4xl font-bold text-white tracking-tight">
          Contactez l’équipe Diamond+
        </h1>
        <p className="text-sm sm:text-base text-slate-400 leading-relaxed">
          Besoin d’activer un appareil, d’ouvrir un compte revendeur ou d’acheter un pack de
          crédits ? Envoyez-nous un message directement ici ou contactez-nous par email et WhatsApp.
        </p>
      </div>

      {/* Main 2-Column Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Left: Direct Contact Form (7 cols) */}
        <div className="lg:col-span-7 rounded-2xl bg-[#12151E] border border-[#1F2433] p-7 sm:p-9 space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <h2 className="text-xl font-bold text-white">Envoyer un message</h2>
            {!authUser && (
              <button
                type="button"
                onClick={() => void onSignInGoogle()}
                className="text-xs font-medium text-[#38BDF8] hover:text-white transition-colors cursor-pointer text-left sm:text-right"
              >
                Connexion Google (envoi direct au panel admin)
              </button>
            )}
          </div>

          {sentSuccess && (
            <div className="rounded-xl bg-emerald-950/30 border border-emerald-500/40 px-5 py-4 text-sm text-emerald-300 flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 shrink-0 mt-0.5" />
              <div>
                <div className="font-semibold">Message envoyé avec succès</div>
                <p className="text-xs text-emerald-200/80 mt-0.5">
                  L’administrateur ({BOOTSTRAPPED_ADMIN_EMAIL}) a bien reçu votre demande et vous
                  répondra rapidement.
                </p>
              </div>
            </div>
          )}

          {errorMsg && (
            <div className="rounded-xl bg-red-950/40 border border-red-900/60 px-4 py-3 text-xs text-red-300">
              {errorMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-name" className="text-xs font-medium text-slate-300">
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
                  className="w-full px-4 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-email" className="text-xs font-medium text-slate-300">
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
                  className="w-full px-4 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-phone" className="text-xs font-medium text-slate-300">
                  Téléphone / WhatsApp (optionnel)
                </label>
                <input
                  id="contact-phone"
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="+212 6 00 00 00 00"
                  className="w-full px-4 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-mac" className="text-xs font-medium text-slate-300">
                  Adresse MAC (optionnelle)
                </label>
                <input
                  id="contact-mac"
                  type="text"
                  maxLength={17}
                  value={macAddress}
                  onChange={(e) => setMacAddress(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-4 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm font-mono text-white tabular-nums"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-subject" className="text-xs font-medium text-slate-300">
                Objet de votre demande
              </label>
              <select
                id="contact-subject"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                className="w-full px-4 py-2.5 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white"
              >
                {CONTACT_SUBJECTS.map((subj) => (
                  <option key={subj} value={subj}>
                    {subj}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-message" className="text-xs font-medium text-slate-300">
                Message
              </label>
              <textarea
                id="contact-message"
                required
                rows={5}
                maxLength={BLUEPRINT_LIMITS.MESSAGE_MAX}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                placeholder="Décrivez votre besoin (nombre de crédits souhaités, problème d’activation, etc.)..."
                className="w-full px-4 py-3 rounded-xl bg-[#08090D] border border-[#1F2433] focus:border-[#38BDF8] focus:outline-none text-sm text-white resize-y"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full inline-flex items-center justify-center gap-2 py-3.5 px-6 bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-50 text-white text-sm font-semibold rounded-xl transition-colors cursor-pointer"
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
          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-7 space-y-5">
            <h2 className="text-lg font-bold text-white">Coordonnées directes</h2>

            <div className="space-y-4 text-sm">
              <div className="flex items-start gap-3">
                <Mail className="w-4 h-4 text-[#38BDF8] mt-1 shrink-0" />
                <div>
                  <div className="text-xs text-slate-400">Email Administrateur</div>
                  <a
                    href={`mailto:${BOOTSTRAPPED_ADMIN_EMAIL}`}
                    className="font-mono text-white hover:text-[#38BDF8] transition-colors"
                  >
                    {BOOTSTRAPPED_ADMIN_EMAIL}
                  </a>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <Clock className="w-4 h-4 text-[#38BDF8] mt-1 shrink-0" />
                <div>
                  <div className="text-xs text-slate-400">Disponibilité support</div>
                  <div className="text-slate-200">7j/7 · Réponse rapide sous quelques heures</div>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <ShieldCheck className="w-4 h-4 text-[#38BDF8] mt-1 shrink-0" />
                <div>
                  <div className="text-xs text-slate-400">Rappel légal</div>
                  <div className="text-xs text-slate-400 leading-relaxed">
                    Diamond+ fournit uniquement le lecteur multimédia et les licences d’activation
                    d’appareils. Aucune playlist ni chaîne n’est vendue.
                  </div>
                </div>
              </div>
            </div>

            <a
              href={`https://wa.me/212600000000?text=${encodeURIComponent(
                'Bonjour, je vous contacte au sujet de Diamond+ (activation / crédits revendeur).'
              )}`}
              target="_blank"
              rel="noopener noreferrer"
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-3 bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold rounded-xl transition-colors"
            >
              <MessageCircle className="w-4 h-4" />
              Contacter sur WhatsApp
              <ExternalLink className="w-3.5 h-3.5 opacity-80" />
            </a>
          </div>

          <div className="rounded-2xl bg-[#12151E] border border-[#1F2433] p-7 space-y-4">
            <div className="flex items-center gap-2">
              <Users className="w-4 h-4 text-[#38BDF8]" />
              <h2 className="text-base font-bold text-white">Packs Crédits Revendeurs</h2>
            </div>
            <p className="text-xs text-slate-400 leading-relaxed">
              1 crédit active 1 licence annuelle (1 An) · 2 crédits activent 1 licence permanente
              (À vie). Contactez-nous pour ouvrir votre compte revendeur.
            </p>
            <div className="divide-y divide-[#1F2433] border-t border-[#1F2433]">
              {RESELLER_CREDIT_PACKS.map((item) => (
                <div key={item.pack} className="py-3 flex items-center justify-between gap-3">
                  <div>
                    <div className="text-sm font-semibold text-white">{item.pack}</div>
                    <div className="text-xs text-slate-400">{item.detail}</div>
                  </div>
                  <div className="font-mono text-sm font-bold text-[#38BDF8] tabular-nums whitespace-nowrap">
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

import React, { useState } from 'react';
import type { User } from 'firebase/auth';
import { motion } from 'motion/react';
import {
  CheckCircle2,
  Clock,
  Mail,
  Send,
  ShieldCheck,
} from 'lucide-react';
import {
  BLUEPRINT_LIMITS,
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEFAULT_PORTAL_SETTINGS,
  formatMacInput,
  type PortalSettings,
} from '../types/diamond';
import { submitContactMessageFirestore } from '../lib/diamondService';
import { t, type WebLanguage } from '../lib/i18n';

interface ContactPageProps {
  lang?: WebLanguage;
  authUser: User | null;
  portalSettings?: PortalSettings;
  onSignInGoogle: () => Promise<void>;
}

export const ContactPage: React.FC<ContactPageProps> = ({
  lang = 'fr',
  authUser,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  onSignInGoogle,
}) => {
  const contactSubjects = [
    t(lang, 'Software License Activation (Annual / Lifetime)', 'Activation licence logicielle (Annuelle / À Vie)'),
    t(lang, 'License Transfer to New Device (MAC)', 'Transfert de licence vers un nouvel appareil (MAC)'),
    t(lang, 'Playlist Sync & Technical Assistance', 'Synchronisation playlist & Assistance technique'),
    t(lang, 'Billing / Refund Request', 'Facturation / Demande de remboursement'),
    t(lang, 'Reseller Credits & Partnership', 'Crédits revendeur & Partenariat'),
  ];

  const [name, setName] = useState(authUser?.displayName || '');
  const [email, setEmail] = useState(authUser?.email || '');
  const [phone, setPhone] = useState('');
  const [subject, setSubject] = useState(contactSubjects[0]);
  const [macAddress, setMacAddress] = useState('');
  const [message, setMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [sentSuccess, setSentSuccess] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const targetSupportEmail = portalSettings.supportEmail || BOOTSTRAPPED_ADMIN_EMAIL;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    setSentSuccess(false);

    const effectiveName = (name || authUser?.displayName || '').trim();
    const effectiveEmail = (email || authUser?.email || '').trim();

    if (!effectiveName) {
      setErrorMsg(t(lang, 'Please enter your name.', 'Veuillez saisir votre nom.'));
      return;
    }
    if (!effectiveEmail || !effectiveEmail.includes('@')) {
      setErrorMsg(t(lang, 'Please enter a valid email address.', 'Veuillez saisir une adresse email valide.'));
      return;
    }
    if (message.trim().length < 5) {
      setErrorMsg(
        t(
          lang,
          'Please provide a brief description of your request.',
          'Veuillez détailler brièvement votre demande.'
        )
      );
      return;
    }

    if (!authUser) {
      const mailtoBody = [
        `Name: ${effectiveName}`,
        `Email: ${effectiveEmail}`,
        phone ? `Phone: ${phone}` : '',
        macAddress ? `MAC Address: ${macAddress}` : '',
        '',
        message.trim(),
      ]
        .filter(Boolean)
        .join('\n');
      window.location.href = `mailto:${targetSupportEmail}?subject=${encodeURIComponent(
        `[Diamond+ Support] ${subject}`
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
        err instanceof Error
          ? err.message
          : t(lang, 'Error sending your message.', 'Erreur lors de l’envoi de votre message.')
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <motion.section
      initial={{ opacity: 0, y: 14 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.35, ease: [0.16, 1, 0.3, 1] }}
      className="max-w-6xl mx-auto px-4 sm:px-6 py-12 sm:py-16 space-y-10"
    >
      <div className="space-y-3 max-w-2xl">
        <div className="text-xs font-semibold text-[#F8DF8C] tracking-wide">
          {t(lang, 'Technical Support · Reply under 24h', 'Support Technique · Réponse sous 24h')}
        </div>
        <h1 className="text-3xl sm:text-5xl font-extrabold text-white tracking-tight">
          {t(lang, 'Support ', 'Support ')}
          <span className="text-white">Diamond</span>
          <span className="text-[#E2AF3B]">+</span>
        </h1>
        <p className="text-sm sm:text-base text-[#9BA3B0]">
          {t(
            lang,
            'Need help activating a software license, syncing a device, or transferring a MAC address? Write to us.',
            'Besoin d’aide pour activer une licence, synchroniser votre appareil ou transférer une adresse MAC ? Écrivez-nous.'
          )}
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Support Form */}
        <div className="lg:col-span-7 rounded-2xl diamond-glass p-6 sm:p-8 space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
            <h2 className="text-xl font-bold text-white">
              {t(lang, 'Send a support message', 'Envoyer une demande')}
            </h2>
            {!authUser && (
              <button
                type="button"
                onClick={() => void onSignInGoogle()}
                className="text-xs font-semibold text-[#F8DF8C] hover:underline cursor-pointer text-left sm:text-right"
              >
                {t(lang, 'Sign in with Google for instant ticket tracking', 'Connexion Google pour suivi direct')}
              </button>
            )}
          </div>

          {sentSuccess && (
            <div className="rounded-xl bg-[#E2AF3B]/12 border border-[#E2AF3B]/45 px-5 py-4 text-sm text-white flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 shrink-0 mt-0.5 text-[#F8DF8C]" />
              <div>
                <div className="font-bold">
                  {t(lang, 'Message sent', 'Message envoyé avec succès')}
                </div>
                <p className="text-xs text-[#9BA3B0] mt-0.5">
                  {t(
                    lang,
                    `Our team (${targetSupportEmail}) will reply within 24 hours.`,
                    `Notre équipe (${targetSupportEmail}) vous répondra sous 24 heures.`
                  )}
                </p>
              </div>
            </div>
          )}

          {errorMsg && (
            <div className="rounded-xl bg-red-500/10 border border-red-400/35 px-4 py-3 text-sm text-red-200">
              {errorMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-name" className="text-xs font-semibold text-[#9BA3B0]">
                  {t(lang, 'Full Name', 'Nom complet')}
                </label>
                <input
                  id="contact-name"
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder={t(lang, 'Alex Martin', 'Alex Martin')}
                  className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-email" className="text-xs font-semibold text-[#9BA3B0]">
                  {t(lang, 'Email Address', 'Adresse Email')}
                </label>
                <input
                  id="contact-email"
                  type="email"
                  required
                  maxLength={120}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="nom@domaine.com"
                  className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-mac" className="text-xs font-semibold text-[#9BA3B0]">
                  {t(lang, 'Device MAC Address (optional)', 'Adresse MAC (optionnelle)')}
                </label>
                <input
                  id="contact-mac"
                  type="text"
                  maxLength={17}
                  value={macAddress}
                  onChange={(e) => setMacAddress(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-[#F8DF8C] placeholder:text-[#6E7787] tabular-nums"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-phone" className="text-xs font-semibold text-[#9BA3B0]">
                  {t(lang, 'Phone (optional)', 'Téléphone (optionnel)')}
                </label>
                <input
                  id="contact-phone"
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="+33 6 00 00 00 00"
                  className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-subject" className="text-xs font-semibold text-[#9BA3B0]">
                {t(lang, 'Topic', 'Objet')}
              </label>
              <select
                id="contact-subject"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm font-medium text-white"
              >
                {contactSubjects.map((subj) => (
                  <option key={subj} value={subj}>
                    {subj}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-message" className="text-xs font-semibold text-[#9BA3B0]">
                Message
              </label>
              <textarea
                id="contact-message"
                required
                rows={4}
                maxLength={BLUEPRINT_LIMITS.MESSAGE_MAX}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                placeholder={t(
                  lang,
                  'Describe your device model or software license question...',
                  'Décrivez votre appareil ou votre question sur votre licence logicielle...'
                )}
                className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787] resize-y"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full inline-flex items-center justify-center gap-2 py-3.5 px-6 diamond-gradient-cta disabled:opacity-50 text-sm font-extrabold rounded-xl cursor-pointer"
            >
              <Send className="w-4 h-4" />
              <span>
                {submitting
                  ? t(lang, 'Sending...', 'Envoi en cours...')
                  : t(lang, 'Send Support Request', 'Envoyer au Support')}
              </span>
            </button>
          </form>
        </div>

        {/* Direct Support Details */}
        <div className="lg:col-span-5 space-y-5">
          <div className="rounded-2xl diamond-glass p-6 sm:p-7 space-y-5">
            <h2 className="text-lg font-bold text-white">
              {t(lang, 'Direct Support Channels', 'Coordonnées Support')}
            </h2>

            <div className="space-y-4 text-sm">
              <div className="flex items-start gap-3">
                <Mail className="w-5 h-5 text-[#E2AF3B] mt-0.5 shrink-0" />
                <div>
                  <div className="text-xs font-semibold text-[#9BA3B0]">
                    {t(lang, 'Support Email', 'Email Support')}
                  </div>
                  <a
                    href={`mailto:${targetSupportEmail}`}
                    className="font-mono font-bold text-white hover:text-[#F8DF8C] transition-colors break-all"
                  >
                    {targetSupportEmail}
                  </a>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <Clock className="w-5 h-5 text-[#E2AF3B] mt-0.5 shrink-0" />
                <div>
                  <div className="text-xs font-semibold text-[#9BA3B0]">
                    {t(lang, 'Response Time', 'Délai de réponse')}
                  </div>
                  <div className="text-white font-semibold">
                    {t(lang, 'Guaranteed reply within 24 hours', 'Réponse garantie sous 24 heures')}
                  </div>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <ShieldCheck className="w-5 h-5 text-[#E2AF3B] mt-0.5 shrink-0" />
                <div>
                  <div className="text-xs font-semibold text-[#9BA3B0]">
                    {t(lang, 'Software Compliance', 'Statut logiciel')}
                  </div>
                  <p className="text-xs text-[#9BA3B0] leading-relaxed">
                    {t(
                      lang,
                      'Diamond+ provides strictly the media player application and software licenses. We do not sell or provide playlists.',
                      'Diamond+ fournit exclusivement le lecteur multimédia logiciel et ses licences. Aucune playlist ni flux n’est fourni.'
                    )}
                  </p>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </motion.section>
  );
};

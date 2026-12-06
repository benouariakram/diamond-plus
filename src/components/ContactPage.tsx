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
import { t, type WebLanguage } from '../lib/i18n';

interface ContactPageProps {
  lang?: WebLanguage;
  authUser: User | null;
  portalSettings?: PortalSettings;
  onSignInGoogle: () => Promise<void>;
}

export const ContactPage: React.FC<ContactPageProps> = ({
  lang = 'en',
  authUser,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  onSignInGoogle,
}) => {
  const contactSubjects = [
    t(
      lang,
      'Become a Reseller / Buy Credits (MAC + Device Key)',
      'Devenir Revendeur / Acheter des crédits (MAC + Device Key)'
    ),
    t(
      lang,
      'MAC License Activation (1 Year or Lifetime)',
      'Activation licence MAC (1 An ou À vie)'
    ),
    t(
      lang,
      'Android / TV Sync Support',
      'Assistance synchronisation Android / TV'
    ),
    t(
      lang,
      'Billing Question / Account Unlock',
      'Question facturation / Déblocage compte'
    ),
    t(lang, 'Other Inquiry', 'Autre demande'),
  ];

  const resellerCreditPacks = [
    {
      pack: t(lang, 'Starter Pack', 'Pack Démarrage'),
      credits: t(lang, '10 credits', '10 crédits'),
      detail: t(
        lang,
        'Up to 10 Yearly licenses or 5 Lifetime licenses',
        'Jusqu’à 10 licences 1 An ou 5 À vie'
      ),
    },
    {
      pack: t(lang, 'Pro Pack', 'Pack Pro'),
      credits: t(lang, '25 credits', '25 crédits'),
      detail: t(
        lang,
        'Ideal for TV shops and installers',
        'Idéal pour boutiques et installateurs TV'
      ),
    },
    {
      pack: t(lang, 'Business Pack', 'Pack Business'),
      credits: t(lang, '50 credits', '50 crédits'),
      detail: t(
        lang,
        'Preferential authorized reseller pricing',
        'Tarif préférentiel revendeur agréé'
      ),
    },
    {
      pack: t(lang, 'Wholesale Pack', 'Pack Grossiste'),
      credits: t(lang, '100+ credits', '100+ crédits'),
      detail: t(
        lang,
        'Priority support and instant top-ups',
        'Support prioritaire et recharge rapide'
      ),
    },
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
  const whatsappDigits = portalSettings.supportWhatsapp.replace(/[^0-9]/g, '') || '212600000000';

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
      setErrorMsg(
        t(
          lang,
          'Please enter a valid email address.',
          'Veuillez saisir une adresse email valide.'
        )
      );
      return;
    }
    if (message.trim().length < 5) {
      setErrorMsg(
        t(
          lang,
          'Please provide more detail in your message (minimum 5 characters).',
          'Veuillez détailler votre message (minimum 5 caractères).'
        )
      );
      return;
    }

    if (!authUser) {
      const mailtoBody = [
        `Name: ${effectiveName}`,
        `Email: ${effectiveEmail}`,
        phone ? `Phone / WhatsApp: ${phone}` : '',
        macAddress ? `MAC Address: ${macAddress}` : '',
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
        err instanceof Error
          ? err.message
          : t(lang, 'Error sending your message.', 'Erreur lors de l’envoi de votre message.')
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="max-w-7xl mx-auto px-4 sm:px-6 py-10 sm:py-16 space-y-10 sm:space-y-12 animate-fade-up">
      {/* Header */}
      <div className="space-y-3 max-w-2xl">
        <div className="text-xs sm:text-sm font-mono font-bold uppercase tracking-wider text-[#00E5FF]">
          {t(
            lang,
            'Customer Support · Reseller Portal · Credit Packages',
            'Support Client · Espace Revendeurs · Achat de Crédits'
          )}
        </div>
        <h1 className="text-2xl sm:text-4xl font-extrabold text-white tracking-tight">
          {lang === 'en' ? (
            <>
              Contact the <span className="text-white">DIAMOND</span>
              <span className="text-[#00E5FF]">Plus</span> Team
            </>
          ) : (
            <>
              Contactez l’équipe <span className="text-white">DIAMOND</span>
              <span className="text-[#00E5FF]">Plus</span>
            </>
          )}
        </h1>
        <p className="text-sm sm:text-lg text-[#94A3B8] leading-relaxed">
          {t(
            lang,
            'Need to activate a device, open a reseller terminal (MAC + Device Key), or purchase a credit pack? Send us a message directly here or reach out via email and WhatsApp.',
            'Besoin d’activer un appareil, d’ouvrir un terminal revendeur (MAC + Device Key) ou d’acheter un pack de crédits ? Envoyez-nous un message directement ici ou contactez-nous par email et WhatsApp.'
          )}
        </p>
      </div>

      {/* Main 2-Column Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Left: Direct Contact Form (7 cols) */}
        <div className="lg:col-span-7 rounded-2xl diamond-glass p-5 sm:p-9 space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <h2 className="text-xl sm:text-2xl font-extrabold text-white">
              {t(lang, 'Send a Message', 'Envoyer un message')}
            </h2>
            {!authUser && (
              <button
                type="button"
                onClick={() => void onSignInGoogle()}
                className="text-sm font-bold text-[#00E5FF] hover:underline transition-colors cursor-pointer text-left sm:text-right"
              >
                {t(
                  lang,
                  'Google Sign-In (send directly to admin panel)',
                  'Connexion Google (envoi direct au panel admin)'
                )}
              </button>
            )}
          </div>

          {sentSuccess && (
            <div className="rounded-xl bg-emerald-500/15 border border-emerald-500/40 px-5 py-4 text-base text-emerald-200 flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 shrink-0 mt-0.5 text-emerald-400" />
              <div>
                <div className="font-bold text-white">
                  {t(lang, 'Message sent successfully', 'Message envoyé avec succès')}
                </div>
                <p className="text-sm text-emerald-200/90 mt-0.5">
                  {t(
                    lang,
                    `The administrator (${targetSupportEmail}) has received your request and will reply promptly.`,
                    `L’administrateur (${targetSupportEmail}) a bien reçu votre demande et vous répondra rapidement.`
                  )}
                </p>
              </div>
            </div>
          )}

          {errorMsg && (
            <div className="rounded-xl bg-pink-500/15 border border-pink-500/40 px-4 py-3 text-sm font-semibold text-pink-200">
              {errorMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-name" className="text-sm font-bold text-[#94A3B8]">
                  {t(lang, 'Your Name / Store', 'Votre nom / Boutique')}
                </label>
                <input
                  id="contact-name"
                  type="text"
                  required
                  maxLength={BLUEPRINT_LIMITS.DISPLAY_NAME_MAX}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder={t(lang, 'Ex: Karim — TV Store', 'Ex: Karim — Boutique TV')}
                  className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base text-white placeholder:text-slate-500"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-email" className="text-sm font-bold text-[#94A3B8]">
                  {t(lang, 'Email Address (Gmail)', 'Adresse Email (Gmail)')}
                </label>
                <input
                  id="contact-email"
                  type="email"
                  required
                  maxLength={120}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="you@gmail.com"
                  className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base text-white placeholder:text-slate-500"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label htmlFor="contact-phone" className="text-sm font-bold text-[#94A3B8]">
                  {t(lang, 'Phone / WhatsApp (optional)', 'Téléphone / WhatsApp (optionnel)')}
                </label>
                <input
                  id="contact-phone"
                  type="text"
                  maxLength={BLUEPRINT_LIMITS.PHONE_MAX}
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="+212 6 00 00 00 00"
                  className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base text-white placeholder:text-slate-500"
                />
              </div>

              <div className="space-y-1.5">
                <label htmlFor="contact-mac" className="text-sm font-bold text-[#94A3B8]">
                  {t(lang, 'MAC Address (optional)', 'Adresse MAC (optionnelle)')}
                </label>
                <input
                  id="contact-mac"
                  type="text"
                  maxLength={17}
                  value={macAddress}
                  onChange={(e) => setMacAddress(formatMacInput(e.target.value))}
                  placeholder="00:1A:79:XX:XX:XX"
                  className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base font-mono font-bold text-[#00E5FF] placeholder:text-slate-500 tabular-nums"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-subject" className="text-sm font-bold text-[#94A3B8]">
                {t(lang, 'Subject', 'Objet de votre demande')}
              </label>
              <select
                id="contact-subject"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base font-semibold text-white"
              >
                {contactSubjects.map((subj) => (
                  <option key={subj} value={subj}>
                    {subj}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="contact-message" className="text-sm font-bold text-[#94A3B8]">
                Message
              </label>
              <textarea
                id="contact-message"
                required
                rows={5}
                maxLength={BLUEPRINT_LIMITS.MESSAGE_MAX}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                placeholder={t(
                  lang,
                  'Describe your request (open MAC + Key reseller terminal, number of credits needed, MAC activation, etc.)...',
                  'Décrivez votre besoin (ouverture terminal revendeur MAC + Key, nombre de crédits souhaités, activation MAC, etc.)...'
                )}
                className="w-full px-4 py-3 rounded-xl bg-[#070B14] border border-[#1E293B] focus:border-[#00E5FF] focus:outline-none text-base text-white placeholder:text-slate-500 resize-y"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full inline-flex items-center justify-center gap-2 py-4 px-6 diamond-gradient-cta disabled:opacity-50 text-white text-base font-bold rounded-xl transition-all cursor-pointer"
            >
              <Send className="w-4 h-4" />
              {submitting
                ? t(lang, 'Sending...', 'Envoi en cours...')
                : authUser
                  ? t(lang, 'Send directly to administrator', 'Envoyer directement à l’administrateur')
                  : t(lang, 'Send via Email', 'Envoyer par Email')}
            </button>
          </form>
        </div>

        {/* Right: Direct Channels + Reseller Packs (5 cols) */}
        <div className="lg:col-span-5 space-y-6">
          <div className="rounded-2xl diamond-glass p-6 sm:p-7 space-y-5 card-interactive">
            <h2 className="text-xl font-extrabold text-white">
              {t(lang, 'Direct Contact Channels', 'Coordonnées directes')}
            </h2>

            <div className="space-y-4 text-base">
              <div className="flex items-start gap-3">
                <Mail className="w-5 h-5 text-[#00E5FF] mt-1 shrink-0" />
                <div>
                  <div className="text-xs font-bold text-[#94A3B8]">
                    {t(lang, 'Administrator Email', 'Email Administrateur')}
                  </div>
                  <a
                    href={`mailto:${targetSupportEmail}`}
                    className="font-mono font-bold text-white hover:text-[#00E5FF] transition-colors break-all"
                  >
                    {targetSupportEmail}
                  </a>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <Clock className="w-5 h-5 text-[#A855F7] mt-1 shrink-0" />
                <div>
                  <div className="text-xs font-bold text-[#94A3B8]">
                    {t(lang, 'Support Availability', 'Disponibilité support')}
                  </div>
                  <div className="text-white font-medium">
                    {t(
                      lang,
                      '7 days a week · Fast response within a few hours',
                      '7j/7 · Réponse rapide sous quelques heures'
                    )}
                  </div>
                </div>
              </div>

              <div className="flex items-start gap-3">
                <ShieldCheck className="w-5 h-5 text-[#EC4899] mt-1 shrink-0" />
                <div>
                  <div className="text-xs font-bold text-[#94A3B8]">
                    {t(lang, 'Legal Notice', 'Rappel légal')}
                  </div>
                  <div className="text-sm text-[#94A3B8] leading-relaxed">
                    {t(
                      lang,
                      'DIAMONDPlus provides only the media player application and device activation licenses. No playlists or channels are sold.',
                      'DIAMONDPlus fournit uniquement le lecteur multimédia et les licences d’activation d’appareils. Aucune playlist ni chaîne n’est vendue.'
                    )}
                  </div>
                </div>
              </div>
            </div>

            <a
              href={`https://wa.me/${whatsappDigits}?text=${encodeURIComponent(
                t(
                  lang,
                  'Hello, I am contacting you regarding DIAMONDPlus (activation / reseller credits).',
                  'Bonjour, je vous contacte au sujet de DIAMONDPlus (activation / crédits revendeur).'
                )
              )}`}
              target="_blank"
              rel="noopener noreferrer"
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-3.5 bg-emerald-500 hover:bg-emerald-400 text-[#070B14] text-sm sm:text-base font-extrabold rounded-xl transition-colors text-center"
            >
              <MessageCircle className="w-5 h-5 shrink-0" />
              <span>
                {t(lang, 'Contact on WhatsApp', 'Contacter sur WhatsApp')} ({portalSettings.supportWhatsapp})
              </span>
              <ExternalLink className="w-4 h-4 opacity-80 shrink-0" />
            </a>
          </div>

          <div className="rounded-2xl diamond-glass p-6 sm:p-7 space-y-4 card-interactive">
            <div className="flex items-center gap-2">
              <Users className="w-5 h-5 text-[#00E5FF]" />
              <h2 className="text-lg font-extrabold text-white">
                {t(lang, 'Reseller Credit Packages', 'Packs Crédits Revendeurs')}
              </h2>
            </div>
            <p className="text-sm text-[#94A3B8] leading-relaxed">
              {t(
                lang,
                '1 credit activates 1 Yearly license (1 Year) · 2 credits activate 1 Lifetime license. Log in with your reseller MAC Address and Device Key to sell your credits.',
                '1 crédit active 1 licence annuelle (1 An) · 2 crédits activent 1 licence permanente (À vie). Connectez-vous avec votre Adresse MAC et Device Key revendeur pour vendre vos crédits.'
              )}
            </p>
            <div className="divide-y divide-[#1E293B] border-t border-[#1E293B]">
              {resellerCreditPacks.map((item) => (
                <div key={item.pack} className="py-3.5 flex items-center justify-between gap-3">
                  <div>
                    <div className="text-base font-bold text-white">{item.pack}</div>
                    <div className="text-sm text-[#94A3B8]">{item.detail}</div>
                  </div>
                  <div className="font-mono text-base font-extrabold text-[#00E5FF] tabular-nums whitespace-nowrap">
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

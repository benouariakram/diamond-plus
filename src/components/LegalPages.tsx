import React from 'react';
import { motion } from 'motion/react';
import {
  AlertTriangle,
  ArrowLeft,
  Building2,
  FileText,
  Lock,
  Mail,
  RefreshCcw,
  ShieldCheck,
} from 'lucide-react';
import {
  BOOTSTRAPPED_ADMIN_EMAIL,
  DEFAULT_PORTAL_SETTINGS,
  type AppSection,
  type PortalSettings,
} from '../types/diamond';
import { t, type WebLanguage } from '../lib/i18n';

export type LegalPageId =
  | 'terms'
  | 'refund-policy'
  | 'privacy-policy'
  | 'disclaimer'
  | 'about';

interface LegalPagesProps {
  page: LegalPageId;
  lang: WebLanguage;
  portalSettings?: PortalSettings;
  onNavigate: (section: AppSection) => void;
}

interface LegalSectionBlock {
  heading: string;
  body: string[];
}

export const LegalPages: React.FC<LegalPagesProps> = ({
  page,
  lang,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  onNavigate,
}) => {
  const supportEmail = portalSettings.supportEmail || BOOTSTRAPPED_ADMIN_EMAIL;
  const updatedDate = '26/12/2026';

  const legalNav: Array<{ id: LegalPageId; label: string }> = [
    { id: 'terms', label: t(lang, 'Terms & Sale (CGV)', 'CGU & CGV') },
    { id: 'refund-policy', label: t(lang, 'Refund Policy', 'Remboursement') },
    { id: 'privacy-policy', label: t(lang, 'Privacy (GDPR)', 'Confidentialité') },
    { id: 'disclaimer', label: t(lang, 'Disclaimer & DMCA', 'Avertissement & DMCA') },
    { id: 'about', label: t(lang, 'About & Legal Notice', 'À propos & Mentions') },
  ];

  const contentMap: Record<
    LegalPageId,
    {
      icon: React.ComponentType<{ className?: string }>;
      kicker: string;
      title: string;
      summary: string;
      sections: LegalSectionBlock[];
    }
  > = {
    terms: {
      icon: FileText,
      kicker: t(lang, 'Terms of Service & Sale', 'Conditions Générales d’Utilisation et de Vente'),
      title: t(lang, 'Terms of Use & Software License', 'Conditions Générales (CGU / CGV)'),
      summary: t(
        lang,
        'Diamond+ is sold exclusively as an empty media player software license. No media streams, channels, or playlists are provided.',
        'Diamond+ est commercialisé exclusivement en tant que licence logicielle de lecteur multimédia vide. Aucun flux, chaîne ni playlist n’est fourni.'
      ),
      sections: [
        {
          heading: t(lang, '1. Software Nature (Media Player Only)', '1. Nature du logiciel (Media Player uniquement)'),
          body: [
            t(
              lang,
              'Diamond+ is a standalone software application enabling users to organize and play their own personal media files and playlists (M3U, XMLTV, Xtream API) on compatible Android devices.',
              'Diamond+ est une application logicielle autonome permettant aux utilisateurs d’organiser et de lire leurs propres fichiers multimédias et playlists personnelles (M3U, XMLTV, Xtream API) sur appareils compatibles.'
            ),
            t(
              lang,
              'Diamond+ does not sell, host, stream, index, or distribute any audiovisual content, live channels, movies, series, or subscriptions.',
              'Diamond+ ne vend, n’héberge, ne diffuse, n’indexe et ne distribue aucun contenu audiovisuel, flux, chaîne ou abonnement multimédia.'
            ),
          ],
        },
        {
          heading: t(lang, '2. Software License & Pricing', '2. Licence logicielle et tarification'),
          body: [
            t(
              lang,
              'Every new installation includes a 7-day free trial so users can fully evaluate compatibility before purchasing. Paid activations (Annual or Lifetime) are one-time software license fees bound to a single device MAC address.',
              'Chaque nouvelle installation inclut un essai gratuit de 7 jours afin de vérifier la compatibilité avant tout achat. Les activations payantes (Annuelle ou À Vie) constituent un paiement unique pour une licence logicielle liée à une adresse MAC.'
            ),
            t(
              lang,
              'No recurring automatic billing is applied. Licenses may be transferred to a replacement device upon verified technical support request.',
              'Aucun prélèvement récurrent automatique n’est effectué. Une licence active peut être transférée vers un appareil de remplacement sur demande auprès du support.'
            ),
          ],
        },
        {
          heading: t(lang, '3. User Responsibility & Lawful Use', '3. Responsabilité de l’utilisateur'),
          body: [
            t(
              lang,
              'The user is solely responsible for the legality, copyright authorization, and quality of any external URLs or personal playlists loaded into the player.',
              'L’utilisateur est seul responsable de la légalité, des droits d’auteur et de la qualité des liens externes ou playlists personnelles qu’il importe dans le lecteur.'
            ),
            t(
              lang,
              'Any unlawful use of third-party protected works is strictly prohibited and may result in license termination without compensation.',
              'Toute utilisation illicite de contenus protégés par le droit d’auteur est strictement interdite et peut entraîner la suspension de la licence.'
            ),
          ],
        },
        {
          heading: t(lang, '4. Intellectual Property & Limitation of Liability', '4. Propriété intellectuelle & responsabilité'),
          body: [
            t(
              lang,
              'The Diamond+ brand, interface, source code, and visual assets remain the exclusive property of the publisher. Diamond+ cannot be held liable for third-party playlist outages or external server downtime.',
              'La marque Diamond+, l’interface, le code source et les éléments visuels restent la propriété exclusive de l’éditeur. Diamond+ ne saurait être tenu responsable des coupures de serveurs tiers ou playlists externes.'
            ),
          ],
        },
      ],
    },
    'refund-policy': {
      icon: RefreshCcw,
      kicker: t(lang, 'Transparent Refund Guarantee', 'Garantie et Politique de Remboursement'),
      title: t(lang, 'Refund Policy', 'Politique de Remboursement'),
      summary: t(
        lang,
        'Try Diamond+ free for 7 days first. If an unresolved technical defect prevents the software from working on your device, we issue a fast refund.',
        'Testez Diamond+ gratuitement pendant 7 jours avant d’acheter. En cas de dysfonctionnement technique avéré et non résolu, nous procédons à un remboursement rapide.'
      ),
      sections: [
        {
          heading: t(lang, '1. Mandatory 7-Day Free Evaluation Period', '1. Essai gratuit de 7 jours avant achat'),
          body: [
            t(
              lang,
              'Diamond+ provides a full-featured 7-day free trial on every device without requiring a payment card. We strongly recommend testing performance on your TV or mobile device before activating a paid software license.',
              'Diamond+ offre 7 jours d’essai complet sur chaque appareil sans carte bancaire. Nous recommandons vivement de tester la compatibilité sur votre écran avant toute activation payante.'
            ),
          ],
        },
        {
          heading: t(lang, '2. Eligible Refund Cases', '2. Conditions d’éligibilité au remboursement'),
          body: [
            t(
              lang,
              'A full refund is granted within 14 calendar days of purchase if: (a) a verified technical bug in the Diamond+ player prevents normal software operation and our support team cannot resolve it within 48 hours, or (b) a duplicate payment occurred by mistake.',
              'Un remboursement intégral est accordé sous 14 jours calendaires si : (a) un défaut technique avéré du logiciel Diamond+ empêche son fonctionnement malgré l’intervention du support sous 48h, ou (b) un paiement en double a été effectué par erreur.'
            ),
          ],
        },
        {
          heading: t(lang, '3. Non-Eligible Situations', '3. Exclusions'),
          body: [
            t(
              lang,
              'Because Diamond+ is a blank media player software that supplies no media content, refunds cannot be issued based on third-party playlist buffering, expired external links, or expectations of included TV channels.',
              'Diamond+ étant un lecteur multimédia logiciel vide ne fournissant aucun contenu, les dysfonctionnements liés à une playlist tierce ou l’attente de chaînes incluses ne constituent pas un défaut du logiciel.'
            ),
          ],
        },
        {
          heading: t(lang, '4. Fast Refund Procedure (Stripe & PayPal)', '4. Procédure de remboursement rapide'),
          body: [
            t(
              lang,
              `Send your transaction reference, email, and device MAC address to ${supportEmail}. Validated requests are processed within 24–48 business hours back to your original Stripe card or PayPal account.`,
              `Envoyez votre référence de commande, votre email et votre adresse MAC à ${supportEmail}. Toute demande validée est remboursée sous 24 à 48h ouvrées directement sur votre carte (Stripe) ou compte PayPal d’origine.`
            ),
          ],
        },
      ],
    },
    'privacy-policy': {
      icon: Lock,
      kicker: t(lang, 'GDPR Compliant Data Protection', 'Protection des Données & Conformité RGPD'),
      title: t(lang, 'Privacy Policy', 'Politique de Confidentialité'),
      summary: t(
        lang,
        'We collect only the minimum technical identifiers needed to sync your software license. No payment card details are ever stored on our servers.',
        'Nous collectons uniquement les identifiants techniques strictement nécessaires à la synchronisation de votre licence. Aucune donnée bancaire n’est stockée localement.'
      ),
      sections: [
        {
          heading: t(lang, '1. Data Collected', '1. Données collectées'),
          body: [
            t(
              lang,
              'To activate licenses and sync your settings, Diamond+ processes only: your device MAC identifier, 6-digit Device Key, app preferences (theme, language), and your email address when contacting support or requesting an invoice.',
              'Pour activer votre licence et synchroniser vos réglages, Diamond+ traite uniquement : l’identifiant MAC de l’appareil, le Device Key à 6 chiffres, vos préférences d’affichage (thème, langue) et votre email lors d’une demande de support ou facturation.'
            ),
          ],
        },
        {
          heading: t(lang, '2. Zero Banking Data Storage', '2. Aucun stockage de données bancaires'),
          body: [
            t(
              lang,
              'All online payments are processed exclusively through PCI-DSS Level 1 certified payment processors (Stripe and PayPal). Diamond+ never sees, logs, or stores credit card numbers or CVV codes.',
              'Tous les paiements en ligne sont traités exclusivement par des prestataires certifiés PCI-DSS Niveau 1 (Stripe et PayPal). Diamond+ ne consulte ni ne stocke jamais vos numéros de carte bancaire.'
            ),
          ],
        },
        {
          heading: t(lang, '3. Playlist Privacy', '3. Confidentialité de vos playlists'),
          body: [
            t(
              lang,
              'User-added playlists are linked strictly to your private MAC + Device Key pairing. We never sell, share, or disclose user data to third-party advertisers.',
              'Les playlists ajoutées par l’utilisateur sont associées uniquement à votre paire privée MAC + Device Key. Aucune donnée personnelle n’est vendue ou partagée à des tiers publicitaires.'
            ),
          ],
        },
        {
          heading: t(lang, '4. Your GDPR Rights', '4. Vos droits RGPD'),
          body: [
            t(
              lang,
              `Under the EU GDPR, you have the right to access, correct, export, or permanently delete your device record and contact messages at any time by writing to ${supportEmail}.`,
              `Conformément au RGPD, vous disposez d’un droit d’accès, de rectification, de portabilité et de suppression définitive de vos données en écrivant à ${supportEmail}.`
            ),
          ],
        },
      ],
    },
    disclaimer: {
      icon: AlertTriangle,
      kicker: t(lang, 'Legal Notice & Copyright Compliance', 'Avertissement Légal & Politique DMCA'),
      title: t(lang, 'Legal Disclaimer & DMCA Policy', 'Avertissement Légal & DMCA'),
      summary: t(
        lang,
        'Diamond+ is a neutral media player tool with zero hosted content. We respect intellectual property and respond promptly to valid DMCA notices.',
        'Diamond+ est un outil logiciel neutre n’hébergeant aucun contenu. Nous respectons la propriété intellectuelle et traitons rapidement tout signalement DMCA.'
      ),
      sections: [
        {
          heading: t(lang, '1. Strict No-Content Policy', '1. Absence totale de contenu multimédia'),
          body: [
            t(
              lang,
              'Diamond+ does not include, pre-load, recommend, sell, or host any media streams, channels, VOD catalogs, or playlists. The application opens completely empty until the user configures their own media source.',
              'Diamond+ n’inclut, ne précharge, ne recommande, ne vend et n’héberge aucun flux, chaîne, catalogue VOD ou playlist. L’application démarre totalement vide tant que l’utilisateur n’ajoute pas sa propre source.'
            ),
          ],
        },
        {
          heading: t(lang, '2. Non-Responsibility for External Links', '2. Non-responsabilité sur les liens externes'),
          body: [
            t(
              lang,
              'Diamond+ acts strictly as local playback software, comparable to a web browser or standard video player. We have no control over and assume zero liability for third-party URLs entered by users.',
              'Diamond+ agit strictement comme un lecteur vidéo local, au même titre qu’un lecteur multimédia standard. Nous n’exerçons aucun contrôle et déclinons toute responsabilité sur les liens externes saisis par les utilisateurs.'
            ),
          ],
        },
        {
          heading: t(lang, '3. DMCA & Copyright Takedown Procedure', '3. Procédure de signalement DMCA'),
          body: [
            t(
              lang,
              `If you are a copyright owner and believe any website asset or user-reported reference infringes your rights, please email ${supportEmail} with: (1) identification of the protected work, (2) exact URL or technical evidence, and (3) your contact details and authorized signature.`,
              `Si vous êtes titulaire de droits d’auteur et souhaitez signaler une atteinte sur notre site, écrivez à ${supportEmail} en précisant : (1) l’œuvre protégée concernée, (2) l’URL ou preuve technique précise, et (3) vos coordonnées et qualité de représentant autorisé.`
            ),
            t(
              lang,
              'Verified copyright notices are reviewed and acted upon within 24 to 48 hours.',
              'Tout signalement conforme est vérifié et traité sous 24 à 48 heures.'
            ),
          ],
        },
      ],
    },
    about: {
      icon: Building2,
      kicker: t(lang, 'Publisher & Corporate Information', 'À Propos & Mentions Légales'),
      title: t(lang, 'About Diamond+ & Legal Notice', 'À Propos & Mentions Légales'),
      summary: t(
        lang,
        'Built for cinema-grade playback on TV and mobile screens, with full transparency on publisher identity and compliance.',
        'Développé pour une lecture multimédia fluide sur TV et mobile, en toute transparence juridique et commerciale.'
      ),
      sections: [
        {
          heading: t(lang, '1. About the Software', '1. À propos du logiciel Diamond+'),
          body: [
            t(
              lang,
              'Diamond+ is engineered as a modern, lightweight 4K UHD media player software for Android TV, Google TV, Amazon Fire TV, smartphones, and tablets, combining hardware decoding with secure cloud configuration.',
              'Diamond+ est conçu comme un lecteur multimédia logiciel 4K UHD moderne et léger pour Android TV, Google TV, Amazon Fire TV, smartphones et tablettes, alliant décodage matériel et synchronisation cloud.'
            ),
          ],
        },
        {
          heading: t(lang, '2. Publisher Identification (Ready to Complete)', '2. Éditeur du site & Mentions légales'),
          body: [
            t(
              lang,
              'Publisher / Company Name: [Your Company / Legal Entity Name — e.g., Diamond+ Software SAS / LLC]',
              'Raison sociale / Éditeur : [Nom de votre société / Auto-entreprise — ex. Diamond+ Software SAS]'
            ),
            t(
              lang,
              'Registration Number (SIRET / Company ID): [Insert Registration Number]',
              'Numéro d’immatriculation (SIRET / RC) : [Votre numéro SIRET / RC]'
            ),
            t(
              lang,
              'Registered Business Address: [Insert Street, Postal Code, City, Country]',
              'Adresse du siège social : [Adresse complète, Code postal, Ville, Pays]'
            ),
            t(
              lang,
              `Official Support & Legal Email: ${supportEmail} (Response within 24h)`,
              `Email officiel Support & Juridique : ${supportEmail} (Réponse sous 24h)`
            ),
          ],
        },
        {
          heading: t(lang, '3. Hosting & Payment Security', '3. Hébergement & Sécurité des paiements'),
          body: [
            t(
              lang,
              'Web infrastructure and cloud configuration run on encrypted HTTPS / Google Cloud infrastructure. Payments are secured by Stripe and PayPal under PCI-DSS compliance.',
              'L’infrastructure web et la synchronisation cloud reposent sur des serveurs sécurisés HTTPS / Google Cloud. Les paiements sont sécurisés par Stripe et PayPal selon les normes PCI-DSS.'
            ),
          ],
        },
      ],
    },
  };

  const current = contentMap[page];
  const HeaderIcon = current.icon;

  return (
    <motion.section
      key={page}
      initial={{ opacity: 0, y: 14 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.35, ease: [0.16, 1, 0.3, 1] }}
      className="max-w-5xl mx-auto px-4 sm:px-6 py-12 sm:py-16 space-y-10"
    >
      {/* Back + Legal Page Switcher */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <button
          type="button"
          onClick={() => onNavigate('landing')}
          className="inline-flex items-center gap-2 text-sm font-semibold text-[#9BA3B0] hover:text-[#F8DF8C] transition-colors cursor-pointer"
        >
          <ArrowLeft className="w-4 h-4" />
          <span>{t(lang, 'Back to Home', 'Retour à l’accueil')}</span>
        </button>

        <nav
          aria-label={t(lang, 'Legal navigation', 'Navigation légale')}
          className="flex flex-wrap items-center gap-2"
        >
          {legalNav.map((item) => {
            const active = item.id === page;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onNavigate(item.id)}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all cursor-pointer ${
                  active
                    ? 'diamond-gold-gradient text-[#0D1017] font-bold'
                    : 'bg-[#1A1F29] text-[#9BA3B0] border border-[#6E7787]/25 hover:text-white hover:border-[#E2AF3B]/45'
                }`}
              >
                {item.label}
              </button>
            );
          })}
        </nav>
      </div>

      {/* Document Header */}
      <header className="rounded-3xl diamond-glass p-7 sm:p-10 space-y-4">
        <div className="inline-flex items-center gap-2.5 text-xs font-semibold text-[#F8DF8C]">
          <HeaderIcon className="w-4 h-4 text-[#E2AF3B]" />
          <span>{current.kicker}</span>
          <span aria-hidden="true" className="text-[#6E7787]">·</span>
          <span className="font-mono text-[#9BA3B0] tabular-nums">
            {t(lang, `Updated ${updatedDate}`, `Mis à jour le ${updatedDate}`)}
          </span>
        </div>
        <h1 className="text-3xl sm:text-4xl font-extrabold text-white tracking-tight">
          {current.title}
        </h1>
        <p className="text-sm sm:text-base text-[#9BA3B0] max-w-3xl leading-relaxed">
          {current.summary}
        </p>
      </header>

      {/* Structured Legal Articles */}
      <div className="space-y-5">
        {current.sections.map((sec) => (
          <article key={sec.heading} className="rounded-2xl diamond-glass p-6 sm:p-8 space-y-3">
            <h2 className="text-lg sm:text-xl font-bold text-white">{sec.heading}</h2>
            <div className="space-y-2.5">
              {sec.body.map((paragraph, idx) => (
                <p key={idx} className="text-sm sm:text-base text-[#9BA3B0] leading-relaxed">
                  {paragraph}
                </p>
              ))}
            </div>
          </article>
        ))}
      </div>

      {/* Support Footer Callout */}
      <div className="rounded-2xl bg-[#1A1F29] border border-[#E2AF3B]/35 p-6 sm:p-7 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-start gap-3">
          <ShieldCheck className="w-5 h-5 text-[#E2AF3B] shrink-0 mt-0.5" />
          <div className="space-y-0.5">
            <div className="text-sm font-bold text-white">
              {t(lang, 'Questions about compliance or your license?', 'Une question juridique ou sur votre licence ?')}
            </div>
            <div className="text-xs sm:text-sm text-[#9BA3B0]">
              {t(
                lang,
                `Reach our support team at ${supportEmail} — guaranteed reply under 24h.`,
                `Contactez notre équipe à ${supportEmail} — réponse garantie sous 24h.`
              )}
            </div>
          </div>
        </div>
        <button
          type="button"
          onClick={() => onNavigate('contact')}
          className="inline-flex items-center justify-center gap-2 px-5 py-2.5 rounded-xl diamond-gradient-cta text-xs sm:text-sm font-extrabold whitespace-nowrap cursor-pointer"
        >
          <Mail className="w-4 h-4" />
          <span>{t(lang, 'Contact Support', 'Contacter le Support')}</span>
        </button>
      </div>
    </motion.section>
  );
};

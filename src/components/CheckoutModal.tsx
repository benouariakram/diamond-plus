import React, { useEffect, useMemo, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import {
  CheckCircle2,
  CreditCard,
  ExternalLink,
  Headphones,
  Lock,
  Mail,
  MessageCircle,
  ShieldCheck,
  Wallet,
  X,
} from 'lucide-react';
import {
  DEFAULT_PORTAL_SETTINGS,
  formatMacInput,
  isValidMac,
  type AppSection,
  type PaymentMethodId,
  type PortalSettings,
} from '../types/diamond';
import {
  buildWhatsappActivationUrl,
  getEnabledPaymentMethods,
  getPaymentCheckoutUrl,
} from '../lib/payments';
import { t, type WebLanguage } from '../lib/i18n';

export interface CheckoutPlan {
  id: 'yearly' | 'lifetime';
  nameFr: string;
  nameEn: string;
  price: string;
  durationFr: string;
  durationEn: string;
}

interface CheckoutModalProps {
  open: boolean;
  plan: CheckoutPlan | null;
  lang: WebLanguage;
  portalSettings?: PortalSettings;
  onClose: () => void;
  onNavigate: (section: AppSection) => void;
}

export const CheckoutModal: React.FC<CheckoutModalProps> = ({
  open,
  plan,
  lang,
  portalSettings = DEFAULT_PORTAL_SETTINGS,
  onClose,
  onNavigate,
}) => {
  const enabledMethods = useMemo(
    () => getEnabledPaymentMethods(portalSettings),
    [portalSettings]
  );

  const [macAddress, setMacAddress] = useState('');
  const [email, setEmail] = useState('');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethodId>(
    enabledMethods[0] || 'stripe'
  );
  const [acceptedCompliance, setAcceptedCompliance] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [processing, setProcessing] = useState(false);
  const [completedRef, setCompletedRef] = useState<string | null>(null);

  useEffect(() => {
    if (enabledMethods.length > 0 && !enabledMethods.includes(paymentMethod)) {
      setPaymentMethod(enabledMethods[0]);
    }
  }, [enabledMethods, paymentMethod, open]);

  const resetAndClose = () => {
    setErrorMsg('');
    setProcessing(false);
    setCompletedRef(null);
    onClose();
  };

  const handleConfirmCheckout = (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');

    if (enabledMethods.length === 0) {
      return;
    }

    if (!isValidMac(macAddress)) {
      setErrorMsg(
        t(
          lang,
          'Please enter a valid device MAC address (XX:XX:XX:XX:XX:XX).',
          'Veuillez saisir une adresse MAC valide (XX:XX:XX:XX:XX:XX).'
        )
      );
      return;
    }

    if (paymentMethod !== 'whatsapp' && (!email.trim() || !email.includes('@'))) {
      setErrorMsg(
        t(
          lang,
          'Please enter a valid email address for your software license receipt.',
          'Veuillez saisir une adresse email valide pour votre reçu de licence.'
        )
      );
      return;
    }

    if (!acceptedCompliance) {
      setErrorMsg(
        t(
          lang,
          'You must confirm that Diamond+ is a blank media player software and accept the Terms & Refund Policy.',
          'Vous devez confirmer que Diamond+ est un lecteur multimédia vide et accepter les CGV et la politique de remboursement.'
        )
      );
      return;
    }

    setProcessing(true);
    window.setTimeout(() => {
      const refCode = `DMP-${Math.floor(100000 + Math.random() * 900000)}`;
      setProcessing(false);
      setCompletedRef(refCode);
    }, 450);
  };

  const externalPaymentUrl = useMemo(() => {
    if (!plan) return null;
    if (paymentMethod === 'whatsapp') {
      return buildWhatsappActivationUrl({
        settings: portalSettings,
        lang,
        plan: plan.id,
        priceLabel: plan.price,
        macAddress,
        email,
        refCode: completedRef || undefined,
      });
    }
    return getPaymentCheckoutUrl(portalSettings, paymentMethod, plan.id);
  }, [plan, paymentMethod, portalSettings, lang, macAddress, email, completedRef]);

  const paymentGridClass =
    enabledMethods.length === 1
      ? 'grid-cols-1'
      : enabledMethods.length === 2
        ? 'grid-cols-2'
        : 'grid-cols-1 sm:grid-cols-3';

  const getMethodLabel = (method: PaymentMethodId) => {
    if (method === 'stripe') return t(lang, 'Stripe Card', 'Carte Stripe');
    if (method === 'paypal') return 'PayPal';
    return 'WhatsApp';
  };

  return (
    <AnimatePresence>
      {open && plan && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.2 }}
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md"
          role="dialog"
          aria-modal="true"
          aria-labelledby="diamond-checkout-title"
          onClick={resetAndClose}
        >
          <motion.div
            initial={{ opacity: 0, scale: 0.96, y: 12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 12 }}
            transition={{ duration: 0.22, ease: [0.16, 1, 0.3, 1] }}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-lg rounded-2xl bg-[#1A1F29] border border-[#E2AF3B]/35 shadow-2xl overflow-hidden max-h-[92vh] overflow-y-auto"
          >
            {/* Header */}
            <div className="px-6 py-5 border-b border-[#6E7787]/25 flex items-center justify-between gap-4 bg-[#0D1017]/60">
              <div className="flex items-center gap-3">
                <span className="inline-flex w-9 h-9 rounded-lg overflow-hidden ring-1 ring-[#E2AF3B]/50 bg-[#0D1017] shrink-0">
                  <img
                    src="/assets/aistudio/1798293681493_b7d5f257.jpg"
                    alt="Diamond+"
                    className="w-full h-full object-cover object-center scale-[1.18]"
                  />
                </span>
                <div>
                  <h2 id="diamond-checkout-title" className="text-lg font-bold text-white leading-tight">
                    {t(lang, 'Software License Checkout', 'Activation de licence logicielle')}
                  </h2>
                  <p className="text-xs text-[#9BA3B0]">
                    {t(lang, 'One-time secure payment · No subscription', 'Paiement unique sécurisé · Sans abonnement')}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={resetAndClose}
                aria-label={t(lang, 'Close checkout', 'Fermer le paiement')}
                className="p-2 rounded-lg text-[#9BA3B0] hover:text-white hover:bg-white/5 transition-colors cursor-pointer"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            {enabledMethods.length === 0 ? (
              /* ============================================================ */
              /* ALL PAYMENT METHODS OFF -> CONTACT SUPPORT FALLBACK          */
              /* ============================================================ */
              <div className="p-6 sm:p-7 space-y-6 text-center">
                <div className="w-14 h-14 rounded-2xl mx-auto flex items-center justify-center bg-[#E2AF3B]/15 border border-[#E2AF3B]/45">
                  <Headphones className="w-7 h-7 text-[#F8DF8C]" />
                </div>
                <div className="space-y-2">
                  <h3 className="text-xl font-bold text-white">
                    {t(lang, 'Contact Support to Activate', 'Contactez le Support pour Activer')}
                  </h3>
                  <p className="text-sm text-[#9BA3B0] max-w-sm mx-auto leading-relaxed">
                    {t(
                      lang,
                      'Online payment gateways are temporarily paused. Contact our official support team to activate your software license.',
                      'Les passerelles de paiement en ligne sont temporairement en pause. Contactez notre support officiel pour activer votre licence logicielle.'
                    )}
                  </p>
                </div>

                <div className="rounded-xl bg-[#0D1017] border border-[#6E7787]/25 p-4 text-left space-y-2 text-xs font-mono">
                  <div className="flex justify-between gap-2">
                    <span className="text-[#9BA3B0]">{t(lang, 'Selected License', 'Licence choisie')}</span>
                    <span className="text-white font-semibold">
                      {lang === 'fr' ? plan.nameFr : plan.nameEn} ({plan.price})
                    </span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-[#9BA3B0]">{t(lang, 'Support Email', 'Email Support')}</span>
                    <a
                      href={`mailto:${portalSettings.supportEmail}`}
                      className="text-[#F8DF8C] hover:underline truncate"
                    >
                      {portalSettings.supportEmail}
                    </a>
                  </div>
                </div>

                <div className="flex flex-col sm:flex-row gap-3">
                  <button
                    type="button"
                    onClick={() => {
                      resetAndClose();
                      onNavigate('contact');
                    }}
                    className="flex-1 py-3 px-4 rounded-xl diamond-gradient-cta text-sm font-bold inline-flex items-center justify-center gap-2 cursor-pointer"
                  >
                    <Mail className="w-4 h-4" />
                    <span>{t(lang, 'Contact Support', 'Contacter le Support')}</span>
                  </button>
                  <button
                    type="button"
                    onClick={resetAndClose}
                    className="flex-1 py-3 px-4 rounded-xl diamond-gold-outline text-sm font-semibold cursor-pointer"
                  >
                    {t(lang, 'Close', 'Fermer')}
                  </button>
                </div>
              </div>
            ) : completedRef ? (
              /* ============================================================ */
              /* CHECKOUT CONFIRMATION & VERIFIED PAYMENT REDIRECT            */
              /* ============================================================ */
              <div className="p-6 sm:p-7 space-y-6 text-center">
                <div className="w-14 h-14 rounded-2xl mx-auto flex items-center justify-center bg-[#E2AF3B]/15 border border-[#E2AF3B]/45">
                  <CheckCircle2 className="w-8 h-8 text-[#F8DF8C]" />
                </div>
                <div className="space-y-2">
                  <h3 className="text-xl font-bold text-white">
                    {externalPaymentUrl
                      ? t(lang, 'Order Ready — Complete Payment', 'Commande Prête — Finaliser le Paiement')
                      : t(lang, 'Checkout Request Confirmed', 'Commande de licence confirmée')}
                  </h3>
                  <p className="text-sm text-[#9BA3B0] max-w-sm mx-auto">
                    {externalPaymentUrl
                      ? t(
                          lang,
                          `Reference ${completedRef} prepared for MAC ${macAddress}. Click below to complete your secure ${getMethodLabel(paymentMethod)} payment.`,
                          `Référence ${completedRef} prête pour la MAC ${macAddress}. Cliquez ci-dessous pour finaliser votre paiement sécurisé via ${getMethodLabel(paymentMethod)}.`
                        )
                      : t(
                          lang,
                          `Reference ${completedRef} registered for MAC ${macAddress}. Software license only — add your personal playlist anytime.`,
                          `Référence ${completedRef} enregistrée pour la MAC ${macAddress}. Licence logicielle uniquement — synchronisez votre playlist personnelle à tout moment.`
                        )}
                  </p>
                </div>

                <div className="rounded-xl bg-[#0D1017] border border-[#6E7787]/25 p-4 text-left space-y-2 text-xs font-mono tabular-nums">
                  <div className="flex justify-between">
                    <span className="text-[#9BA3B0]">{t(lang, 'Reference', 'Référence')}</span>
                    <span className="text-[#F8DF8C] font-bold">{completedRef}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-[#9BA3B0]">{t(lang, 'License', 'Licence')}</span>
                    <span className="text-white font-semibold">
                      {lang === 'fr' ? plan.nameFr : plan.nameEn} · {plan.price}
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-[#9BA3B0]">{t(lang, 'Device MAC', 'Adresse MAC')}</span>
                    <span className="text-[#F8DF8C] font-semibold">{macAddress}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-[#9BA3B0]">{t(lang, 'Provider', 'Prestataire')}</span>
                    <span className="text-white font-semibold">{getMethodLabel(paymentMethod)}</span>
                  </div>
                </div>

                <div className="space-y-3">
                  {externalPaymentUrl && (
                    <a
                      href={externalPaymentUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="w-full py-3.5 px-5 rounded-xl diamond-gradient-cta text-sm font-extrabold inline-flex items-center justify-center gap-2"
                    >
                      {paymentMethod === 'whatsapp' ? (
                        <MessageCircle className="w-4 h-4" />
                      ) : paymentMethod === 'paypal' ? (
                        <Wallet className="w-4 h-4" />
                      ) : (
                        <CreditCard className="w-4 h-4" />
                      )}
                      <span>
                        {paymentMethod === 'whatsapp'
                          ? t(lang, 'Continue on WhatsApp', 'Continuer sur WhatsApp')
                          : paymentMethod === 'paypal'
                            ? t(lang, 'Proceed to PayPal Checkout', 'Payer sur PayPal')
                            : t(lang, 'Proceed to Stripe Checkout', 'Payer sur Stripe')}
                      </span>
                      <ExternalLink className="w-4 h-4 opacity-80" />
                    </a>
                  )}

                  <div className="flex flex-col sm:flex-row gap-3">
                    <button
                      type="button"
                      onClick={() => {
                        resetAndClose();
                        onNavigate('portal');
                      }}
                      className={`flex-1 py-3 px-4 rounded-xl text-sm font-bold cursor-pointer ${
                        externalPaymentUrl ? 'diamond-gold-outline' : 'diamond-gradient-cta'
                      }`}
                    >
                      {t(lang, 'Manage Playlist', 'Gérer ma Playlist')}
                    </button>
                    <button
                      type="button"
                      onClick={resetAndClose}
                      className="flex-1 py-3 px-4 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 text-[#9BA3B0] hover:text-white text-sm font-semibold cursor-pointer"
                    >
                      {t(lang, 'Done', 'Fermer')}
                    </button>
                  </div>
                </div>
              </div>
            ) : (
              /* ============================================================ */
              /* CHECKOUT FORM                                                */
              /* ============================================================ */
              <form onSubmit={handleConfirmCheckout} className="p-6 space-y-5">
                {/* Selected Plan Summary */}
                <div className="rounded-xl bg-[#0D1017] border border-[#E2AF3B]/30 p-4 flex items-center justify-between gap-4">
                  <div>
                    <div className="text-sm font-bold text-white">
                      {lang === 'fr' ? plan.nameFr : plan.nameEn}
                    </div>
                    <div className="text-xs text-[#9BA3B0]">
                      {lang === 'fr' ? plan.durationFr : plan.durationEn}
                    </div>
                  </div>
                  <div className="text-right">
                    <div className="text-2xl font-extrabold diamond-gold-text font-mono tabular-nums">
                      {plan.price}
                    </div>
                    <div className="text-[11px] text-[#9BA3B0]">
                      {t(lang, 'One-time fee', 'Paiement unique')}
                    </div>
                  </div>
                </div>

                {/* Device MAC & Receipt Email */}
                <div className="space-y-3.5">
                  <div className="space-y-1.5">
                    <label htmlFor="checkout-mac" className="text-xs font-semibold text-[#9BA3B0]">
                      {t(lang, 'Device MAC Address (shown in Diamond+)', 'Adresse MAC de votre appareil (affichée dans Diamond+)')}
                    </label>
                    <input
                      id="checkout-mac"
                      type="text"
                      required
                      maxLength={17}
                      value={macAddress}
                      onChange={(e) => setMacAddress(formatMacInput(e.target.value))}
                      placeholder="00:1A:79:XX:XX:XX"
                      className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm font-mono font-bold text-[#F8DF8C] placeholder:text-[#6E7787] tabular-nums"
                    />
                  </div>

                  <div className="space-y-1.5">
                    <label htmlFor="checkout-email" className="text-xs font-semibold text-[#9BA3B0]">
                      {paymentMethod === 'whatsapp'
                        ? t(lang, 'Email address (optional for WhatsApp)', 'Adresse email (optionnelle pour WhatsApp)')
                        : t(lang, 'Email address (invoice & license receipt)', 'Adresse email (facture & reçu de licence)')}
                    </label>
                    <input
                      id="checkout-email"
                      type="email"
                      required={paymentMethod !== 'whatsapp'}
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      placeholder="nom@domaine.com"
                      className="w-full px-4 py-3 rounded-xl bg-[#0D1017] border border-[#6E7787]/35 focus:border-[#E2AF3B] focus:outline-none text-sm text-white placeholder:text-[#6E7787]"
                    />
                  </div>
                </div>

                {/* Dynamic Payment Method Switcher (Driven by Admin ON/OFF Toggles) */}
                <div className="space-y-1.5">
                  <div className="text-xs font-semibold text-[#9BA3B0]">
                    {t(lang, 'Secure payment method', 'Moyen de paiement sécurisé')}
                  </div>
                  <div className={`grid ${paymentGridClass} gap-2.5`}>
                    {enabledMethods.includes('stripe') && (
                      <button
                        type="button"
                        onClick={() => setPaymentMethod('stripe')}
                        className={`py-3 px-3.5 rounded-xl border text-xs sm:text-sm font-semibold flex items-center justify-center gap-2 transition-all cursor-pointer ${
                          paymentMethod === 'stripe'
                            ? 'bg-[#E2AF3B]/15 border-[#E2AF3B] text-[#F8DF8C]'
                            : 'bg-[#0D1017] border-[#6E7787]/30 text-[#9BA3B0] hover:text-white'
                        }`}
                      >
                        <CreditCard className="w-4 h-4 shrink-0" />
                        <span>{t(lang, 'Stripe Card', 'Stripe')}</span>
                      </button>
                    )}

                    {enabledMethods.includes('paypal') && (
                      <button
                        type="button"
                        onClick={() => setPaymentMethod('paypal')}
                        className={`py-3 px-3.5 rounded-xl border text-xs sm:text-sm font-semibold flex items-center justify-center gap-2 transition-all cursor-pointer ${
                          paymentMethod === 'paypal'
                            ? 'bg-[#E2AF3B]/15 border-[#E2AF3B] text-[#F8DF8C]'
                            : 'bg-[#0D1017] border-[#6E7787]/30 text-[#9BA3B0] hover:text-white'
                        }`}
                      >
                        <Wallet className="w-4 h-4 shrink-0" />
                        <span>PayPal</span>
                      </button>
                    )}

                    {enabledMethods.includes('whatsapp') && (
                      <button
                        type="button"
                        onClick={() => setPaymentMethod('whatsapp')}
                        className={`py-3 px-3.5 rounded-xl border text-xs sm:text-sm font-semibold flex items-center justify-center gap-2 transition-all cursor-pointer ${
                          paymentMethod === 'whatsapp'
                            ? 'bg-[#E2AF3B]/15 border-[#E2AF3B] text-[#F8DF8C]'
                            : 'bg-[#0D1017] border-[#6E7787]/30 text-[#9BA3B0] hover:text-white'
                        }`}
                      >
                        <MessageCircle className="w-4 h-4 shrink-0" />
                        <span>WhatsApp</span>
                      </button>
                    )}
                  </div>
                </div>

                {/* Mandatory Stripe & PayPal Compliance Checkbox */}
                <label className="flex items-start gap-3 p-3.5 rounded-xl bg-[#0D1017] border border-[#E2AF3B]/35 cursor-pointer select-none">
                  <input
                    type="checkbox"
                    checked={acceptedCompliance}
                    onChange={(e) => setAcceptedCompliance(e.target.checked)}
                    className="mt-0.5 w-4 h-4 rounded accent-[#E2AF3B] shrink-0 cursor-pointer"
                  />
                  <span className="text-xs text-[#9BA3B0] leading-relaxed">
                    {lang === 'fr' ? (
                      <>
                        Je comprends que <strong className="text-white">Diamond+</strong> est un
                        lecteur multimédia vide ne fournissant aucun contenu ni abonnement TV, et
                        j’accepte les{' '}
                        <button
                          type="button"
                          onClick={(e) => {
                            e.preventDefault();
                            resetAndClose();
                            onNavigate('terms');
                          }}
                          className="text-[#F8DF8C] underline hover:text-white cursor-pointer"
                        >
                          CGV
                        </button>{' '}
                        et la{' '}
                        <button
                          type="button"
                          onClick={(e) => {
                            e.preventDefault();
                            resetAndClose();
                            onNavigate('refund-policy');
                          }}
                          className="text-[#F8DF8C] underline hover:text-white cursor-pointer"
                        >
                          politique de remboursement
                        </button>
                        .
                      </>
                    ) : (
                      <>
                        I understand that <strong className="text-white">Diamond+</strong> is a
                        blank media player providing no media content or TV subscription, and I
                        accept the{' '}
                        <button
                          type="button"
                          onClick={(e) => {
                            e.preventDefault();
                            resetAndClose();
                            onNavigate('terms');
                          }}
                          className="text-[#F8DF8C] underline hover:text-white cursor-pointer"
                        >
                          Terms of Sale
                        </button>{' '}
                        and{' '}
                        <button
                          type="button"
                          onClick={(e) => {
                            e.preventDefault();
                            resetAndClose();
                            onNavigate('refund-policy');
                          }}
                          className="text-[#F8DF8C] underline hover:text-white cursor-pointer"
                        >
                          Refund Policy
                        </button>
                        .
                      </>
                    )}
                  </span>
                </label>

                {errorMsg && (
                  <div className="rounded-xl bg-red-500/10 border border-red-400/35 px-4 py-2.5 text-xs font-medium text-red-200">
                    {errorMsg}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={!acceptedCompliance || processing}
                  className="w-full py-3.5 px-5 rounded-xl diamond-gradient-cta disabled:opacity-40 disabled:pointer-events-none text-sm font-extrabold flex items-center justify-center gap-2 cursor-pointer"
                >
                  {paymentMethod === 'whatsapp' ? (
                    <MessageCircle className="w-4 h-4" />
                  ) : (
                    <Lock className="w-4 h-4" />
                  )}
                  <span>
                    {processing
                      ? t(lang, 'Preparing checkout...', 'Préparation sécurisée...')
                      : paymentMethod === 'whatsapp'
                        ? t(
                            lang,
                            `Order ${plan.price} via WhatsApp`,
                            `Commander ${plan.price} par WhatsApp`
                          )
                        : t(
                            lang,
                            `Pay ${plan.price} with ${getMethodLabel(paymentMethod)}`,
                            `Payer ${plan.price} via ${getMethodLabel(paymentMethod)}`
                          )}
                  </span>
                </button>

                <p className="text-center text-[11px] text-[#9BA3B0] flex items-center justify-center gap-1.5">
                  <ShieldCheck className="w-3.5 h-3.5 text-[#E2AF3B]" />
                  <span>
                    {t(
                      lang,
                      '256-bit SSL encrypted checkout · No card data stored locally.',
                      'Paiement chiffré SSL 256-bit · Aucune donnée bancaire stockée localement.'
                    )}
                  </span>
                </p>
              </form>
            )}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};

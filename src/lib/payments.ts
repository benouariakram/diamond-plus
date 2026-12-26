import type { PaymentMethodId, PortalSettings } from '../types/diamond';
import { t, type WebLanguage } from './i18n';

/**
 * Validates that a non-empty payment link strictly uses HTTPS and is within Firestore size bounds.
 * Blocks javascript:, data:, and insecure http:// URLs.
 */
export function isSafeHttpsPaymentUrl(rawUrl: string): boolean {
  const trimmed = rawUrl.trim();
  if (!trimmed || trimmed.length > 2000) return false;
  try {
    const parsed = new URL(trimmed);
    return parsed.protocol === 'https:' && Boolean(parsed.hostname);
  } catch {
    return false;
  }
}

export function isOptionalHttpsPaymentUrl(rawUrl: string): boolean {
  const trimmed = rawUrl.trim();
  if (!trimmed) return true;
  return isSafeHttpsPaymentUrl(trimmed);
}

/**
 * Returns the ordered list of payment methods currently turned ON in Admin Settings.
 */
export function getEnabledPaymentMethods(settings: PortalSettings): PaymentMethodId[] {
  const enabled: PaymentMethodId[] = [];
  if (settings.paymentStripeEnabled !== false) enabled.push('stripe');
  if (settings.paymentPaypalEnabled !== false) enabled.push('paypal');
  if (settings.paymentWhatsappEnabled !== false) enabled.push('whatsapp');
  return enabled;
}

/**
 * Returns a validated HTTPS hosted checkout URL for Stripe or PayPal, or null if not configured.
 */
export function getPaymentCheckoutUrl(
  settings: PortalSettings,
  method: 'stripe' | 'paypal',
  plan: 'yearly' | 'lifetime'
): string | null {
  const raw =
    method === 'stripe'
      ? plan === 'lifetime'
        ? settings.stripeLifetimeUrl
        : settings.stripeYearlyUrl
      : plan === 'lifetime'
        ? settings.paypalLifetimeUrl
        : settings.paypalYearlyUrl;

  if (!raw || !isSafeHttpsPaymentUrl(raw)) {
    return null;
  }
  return raw.trim();
}

/**
 * Builds a pre-filled WhatsApp activation deep-link using the official Admin WhatsApp number.
 */
export function buildWhatsappActivationUrl(params: {
  settings: PortalSettings;
  lang: WebLanguage;
  plan: 'yearly' | 'lifetime';
  priceLabel: string;
  macAddress?: string;
  deviceKey?: string;
  email?: string;
  refCode?: string;
}): string {
  const digits = (params.settings.supportWhatsapp || '+212600000000').replace(/[^0-9]/g, '');
  const planTitle =
    params.plan === 'lifetime'
      ? t(params.lang, 'Lifetime Software License', 'Licence Logicielle À Vie')
      : t(params.lang, '1-Year Software License', 'Licence Logicielle 1 An');

  const lines: string[] = [
    t(
      params.lang,
      `Hello Diamond+ Support, I would like to activate my ${planTitle} (${params.priceLabel}).`,
      `Bonjour Support Diamond+, je souhaite activer ma ${planTitle} (${params.priceLabel}).`
    ),
  ];

  if (params.macAddress?.trim()) {
    lines.push(`MAC: ${params.macAddress.trim().toUpperCase()}`);
  }
  if (params.deviceKey?.trim()) {
    lines.push(`Device Key: ${params.deviceKey.trim()}`);
  }
  if (params.email?.trim()) {
    lines.push(`Email: ${params.email.trim()}`);
  }
  if (params.refCode?.trim()) {
    lines.push(`Ref: ${params.refCode.trim()}`);
  }

  return `https://wa.me/${digits}?text=${encodeURIComponent(lines.join('\n'))}`;
}

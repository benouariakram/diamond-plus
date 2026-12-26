import type { AppSection } from '../types/diamond';

export type WebLanguage = 'en' | 'fr';

const WEB_LANG_STORAGE_KEY = 'diamondplus_web_lang_v3';

export function loadWebLanguage(): WebLanguage {
  try {
    const raw = localStorage.getItem(WEB_LANG_STORAGE_KEY);
    if (raw === 'fr' || raw === 'en') {
      return raw;
    }
  } catch {
    // Fallback to French default matching brand brief
  }
  return 'fr';
}

export function saveWebLanguage(lang: WebLanguage): void {
  try {
    localStorage.setItem(WEB_LANG_STORAGE_KEY, lang);
  } catch {
    // Ignore storage quota
  }
}

export function t(lang: WebLanguage, en: string, fr: string): string {
  return lang === 'fr' ? fr : en;
}

export const SECTION_ROUTES: Record<AppSection, string> = {
  landing: '/',
  portal: '/playlist',
  activation: '/revendeur',
  admin: '/admin',
  contact: '/contact',
  'tv-preview': '/tv-preview',
  terms: '/terms',
  'refund-policy': '/refund-policy',
  'privacy-policy': '/privacy-policy',
  disclaimer: '/disclaimer',
  about: '/about',
};

export function resolveSectionFromUrl(pathname: string, search: string): AppSection {
  const cleanPath = pathname.trim().toLowerCase().replace(/\/+$/, '');
  if (cleanPath === '' || cleanPath === '/accueil' || cleanPath === '/home') return 'landing';
  if (cleanPath === '/playlist' || cleanPath === '/playlists') return 'portal';
  if (cleanPath === '/revendeur' || cleanPath === '/reseller' || cleanPath === '/activation') {
    return 'activation';
  }
  if (cleanPath === '/admin') return 'admin';
  if (cleanPath === '/contact' || cleanPath === '/support') return 'contact';
  if (cleanPath === '/tv-preview') return 'tv-preview';
  if (cleanPath === '/terms' || cleanPath === '/cgv' || cleanPath === '/cgu') return 'terms';
  if (cleanPath === '/refund-policy' || cleanPath === '/remboursement') return 'refund-policy';
  if (cleanPath === '/privacy-policy' || cleanPath === '/confidentialite') return 'privacy-policy';
  if (cleanPath === '/disclaimer' || cleanPath === '/dmca') return 'disclaimer';
  if (cleanPath === '/about' || cleanPath === '/mentions-legales') return 'about';

  const params = new URLSearchParams(search);
  const tabParam = (params.get('tab') || '').toLowerCase();
  const hasMacParam = Boolean(params.get('mac'));

  if (tabParam === 'activate' || tabParam === 'activation' || tabParam === 'revendeur') {
    return 'activation';
  }
  if (tabParam === 'portal' || tabParam === 'playlist' || hasMacParam) {
    return 'portal';
  }
  if (tabParam === 'admin') return 'admin';
  if (tabParam === 'contact') return 'contact';
  if (tabParam === 'terms') return 'terms';
  if (tabParam === 'refund-policy') return 'refund-policy';
  if (tabParam === 'privacy-policy') return 'privacy-policy';
  if (tabParam === 'disclaimer') return 'disclaimer';
  if (tabParam === 'about') return 'about';
  if (tabParam === 'accueil') return 'landing';

  return 'landing';
}

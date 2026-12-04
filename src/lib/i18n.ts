import type { AppSection } from '../types/diamond';

export type WebLanguage = 'en' | 'fr';

const WEB_LANG_STORAGE_KEY = 'diamondplus_web_lang_v2';

export function loadWebLanguage(): WebLanguage {
  try {
    const raw = localStorage.getItem(WEB_LANG_STORAGE_KEY);
    if (raw === 'fr' || raw === 'en') {
      return raw;
    }
  } catch {
    // Fallback to English default
  }
  return 'en';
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
  landing: '/accueil',
  portal: '/playlist',
  activation: '/revendeur',
  admin: '/admin',
  contact: '/contact',
  'tv-preview': '/tv-preview',
};

export function resolveSectionFromUrl(pathname: string, search: string): AppSection {
  const cleanPath = pathname.trim().toLowerCase().replace(/\/+$/, '');
  if (cleanPath === '/accueil' || cleanPath === '/home') return 'landing';
  if (cleanPath === '/playlist' || cleanPath === '/playlists') return 'portal';
  if (cleanPath === '/revendeur' || cleanPath === '/reseller' || cleanPath === '/activation') {
    return 'activation';
  }
  if (cleanPath === '/admin') return 'admin';
  if (cleanPath === '/contact') return 'contact';
  if (cleanPath === '/tv-preview') return 'tv-preview';

  const params = new URLSearchParams(search);
  const tabParam = (params.get('tab') || '').toLowerCase();
  const hasMacParam = Boolean(params.get('mac'));

  if (tabParam === 'activate' || tabParam === 'activation' || tabParam === 'revendeur') {
    return 'activation';
  }
  if (tabParam === 'portal' || tabParam === 'playlist' || hasMacParam) {
    return 'portal';
  }
  if (tabParam === 'admin') {
    return 'admin';
  }
  if (tabParam === 'contact') {
    return 'contact';
  }
  if (tabParam === 'accueil') {
    return 'landing';
  }

  return 'landing';
}

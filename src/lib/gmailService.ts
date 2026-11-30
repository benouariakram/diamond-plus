/**
 * Client-Side Gmail REST API Service
 * Uses in-memory OAuth access token obtained from Firebase GoogleAuthProvider.
 */

const GMAIL_API_BASE = 'https://gmail.googleapis.com/gmail/v1/users/me';

export class GmailAuthExpiredError extends Error {
  constructor(message = 'Votre session Gmail a expiré. Veuillez vous reconnecter avec Google.') {
    super(message);
    this.name = 'GmailAuthExpiredError';
  }
}

export interface GmailHeader {
  name: string;
  value: string;
}

export interface GmailMessagePart {
  mimeType?: string;
  body?: { data?: string; size?: number };
  parts?: GmailMessagePart[];
}

export interface GmailMessageSummary {
  id: string;
  threadId: string;
  snippet: string;
  labelIds: string[];
  subject: string;
  from: string;
  to: string;
  date: string;
  isUnread: boolean;
  isStarred: boolean;
}

export interface GmailMessageDetail extends GmailMessageSummary {
  bodyText: string;
}

function getHeader(headers: GmailHeader[] | undefined, name: string): string {
  if (!headers) return '';
  const match = headers.find((h) => h.name.toLowerCase() === name.toLowerCase());
  return match?.value ?? '';
}

function decodeBase64UrlToUtf8(input: string): string {
  const base64 = input.replace(/-/g, '+').replace(/_/g, '/');
  const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
  return new TextDecoder('utf-8').decode(bytes);
}

function encodeUtf8ToBase64Url(text: string): string {
  const bytes = new TextEncoder().encode(text);
  let binary = '';
  for (let i = 0; i < bytes.length; i += 1) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function encodeRfc2047Subject(subject: string): string {
  // Encode UTF-8 subject cleanly so French accents display reliably in Gmail
  const bytes = new TextEncoder().encode(subject);
  let binary = '';
  for (let i = 0; i < bytes.length; i += 1) {
    binary += String.fromCharCode(bytes[i]);
  }
  return `=?UTF-8?B?${btoa(binary)}?=`;
}

function stripHtmlToPlainText(html: string): string {
  const doc = new DOMParser().parseFromString(html, 'text/html');
  return (doc.body.textContent ?? '').replace(/\n{3,}/g, '\n\n').trim();
}

function extractPlainTextFromPayload(payload?: GmailMessagePart): string {
  if (!payload) return '';

  if (payload.mimeType === 'text/plain' && payload.body?.data) {
    return decodeBase64UrlToUtf8(payload.body.data);
  }

  if (payload.parts && payload.parts.length > 0) {
    for (const part of payload.parts) {
      if (part.mimeType === 'text/plain' && part.body?.data) {
        return decodeBase64UrlToUtf8(part.body.data);
      }
      if (part.parts) {
        const nested = extractPlainTextFromPayload(part);
        if (nested) return nested;
      }
    }

    for (const part of payload.parts) {
      if (part.mimeType === 'text/html' && part.body?.data) {
        return stripHtmlToPlainText(decodeBase64UrlToUtf8(part.body.data));
      }
    }
  }

  if (payload.mimeType === 'text/html' && payload.body?.data) {
    return stripHtmlToPlainText(decodeBase64UrlToUtf8(payload.body.data));
  }

  if (payload.body?.data) {
    return decodeBase64UrlToUtf8(payload.body.data);
  }

  return '';
}

async function gmailFetch<T>(
  accessToken: string,
  path: string,
  init?: RequestInit
): Promise<T> {
  const res = await fetch(`${GMAIL_API_BASE}${path}`, {
    ...init,
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
  });

  if (res.status === 401) {
    throw new GmailAuthExpiredError();
  }

  if (!res.ok) {
    let errorDetail = `Erreur Gmail API (${res.status})`;
    try {
      const errJson = (await res.json()) as { error?: { message?: string } };
      if (errJson.error?.message) {
        errorDetail = errJson.error.message;
      }
    } catch {
      // Ignore parse failure
    }
    throw new Error(errorDetail);
  }

  if (res.status === 204) {
    return {} as T;
  }

  return (await res.json()) as T;
}

function buildRawMimeEmail(params: { to: string; subject: string; body: string }): string {
  const safeTo = params.to.replace(/[\r\n]/g, '').trim();
  const safeSubject = params.subject.replace(/[\r\n]/g, '').trim();
  const mime = [
    `To: ${safeTo}`,
    `Subject: ${encodeRfc2047Subject(safeSubject)}`,
    'MIME-Version: 1.0',
    'Content-Type: text/plain; charset="UTF-8"',
    'Content-Transfer-Encoding: 8bit',
    '',
    params.body,
  ].join('\r\n');

  return encodeUtf8ToBase64Url(mime);
}

export async function listGmailMessages(
  accessToken: string,
  options: {
    labelId?: 'INBOX' | 'SENT' | 'UNREAD' | 'STARRED';
    query?: string;
    maxResults?: number;
  } = {}
): Promise<GmailMessageSummary[]> {
  const params = new URLSearchParams();
  params.set('maxResults', String(options.maxResults ?? 15));
  if (options.labelId) {
    params.append('labelIds', options.labelId);
  }
  if (options.query?.trim()) {
    params.set('q', options.query.trim());
  }

  const listData = await gmailFetch<{ messages?: { id: string; threadId: string }[] }>(
    accessToken,
    `/messages?${params.toString()}`
  );

  const refs = listData.messages ?? [];
  if (refs.length === 0) return [];

  const details = await Promise.all(
    refs.map(async (ref) => {
      const msg = await gmailFetch<{
        id: string;
        threadId: string;
        snippet?: string;
        labelIds?: string[];
        payload?: { headers?: GmailHeader[] };
      }>(
        accessToken,
        `/messages/${encodeURIComponent(ref.id)}?format=metadata&metadataHeaders=Subject&metadataHeaders=From&metadataHeaders=To&metadataHeaders=Date`
      );
      const labels = msg.labelIds ?? [];
      return {
        id: msg.id,
        threadId: msg.threadId,
        snippet: msg.snippet ?? '',
        labelIds: labels,
        subject: getHeader(msg.payload?.headers, 'Subject') || '(Sans objet)',
        from: getHeader(msg.payload?.headers, 'From') || 'Expéditeur inconnu',
        to: getHeader(msg.payload?.headers, 'To'),
        date: getHeader(msg.payload?.headers, 'Date'),
        isUnread: labels.includes('UNREAD'),
        isStarred: labels.includes('STARRED'),
      };
    })
  );

  return details;
}

export async function getGmailMessageDetail(
  accessToken: string,
  messageId: string
): Promise<GmailMessageDetail> {
  const msg = await gmailFetch<{
    id: string;
    threadId: string;
    snippet?: string;
    labelIds?: string[];
    payload?: GmailMessagePart & { headers?: GmailHeader[] };
  }>(accessToken, `/messages/${encodeURIComponent(messageId)}?format=full`);

  const labels = msg.labelIds ?? [];
  const bodyText = extractPlainTextFromPayload(msg.payload) || msg.snippet || '';

  return {
    id: msg.id,
    threadId: msg.threadId,
    snippet: msg.snippet ?? '',
    labelIds: labels,
    subject: getHeader(msg.payload?.headers, 'Subject') || '(Sans objet)',
    from: getHeader(msg.payload?.headers, 'From') || 'Expéditeur inconnu',
    to: getHeader(msg.payload?.headers, 'To'),
    date: getHeader(msg.payload?.headers, 'Date'),
    isUnread: labels.includes('UNREAD'),
    isStarred: labels.includes('STARRED'),
    bodyText,
  };
}

export async function sendGmailMessage(
  accessToken: string,
  params: { to: string; subject: string; body: string }
): Promise<{ id: string }> {
  const raw = buildRawMimeEmail(params);
  return gmailFetch<{ id: string }>(accessToken, '/messages/send', {
    method: 'POST',
    body: JSON.stringify({ raw }),
  });
}

export async function createGmailDraft(
  accessToken: string,
  params: { to: string; subject: string; body: string }
): Promise<{ id: string }> {
  const raw = buildRawMimeEmail(params);
  return gmailFetch<{ id: string }>(accessToken, '/drafts', {
    method: 'POST',
    body: JSON.stringify({ message: { raw } }),
  });
}

export async function modifyGmailMessageLabels(
  accessToken: string,
  messageId: string,
  params: { addLabelIds?: string[]; removeLabelIds?: string[] }
): Promise<void> {
  await gmailFetch(accessToken, `/messages/${encodeURIComponent(messageId)}/modify`, {
    method: 'POST',
    body: JSON.stringify({
      addLabelIds: params.addLabelIds ?? [],
      removeLabelIds: params.removeLabelIds ?? [],
    }),
  });
}

export async function trashGmailMessage(accessToken: string, messageId: string): Promise<void> {
  await gmailFetch(accessToken, `/messages/${encodeURIComponent(messageId)}/trash`, {
    method: 'POST',
  });
}

import { InjectionToken } from '@angular/core';

/** OpenID Connect settings: Keycloak locally, Amazon Cognito on AWS. */
export interface AuthConfig {
  /** Issuer URL; its `/.well-known/openid-configuration` is discovered at runtime. */
  authority: string;
  clientId: string;
  /**
   * Logout endpoint for providers that do not advertise one in discovery (Cognito's managed login
   * `https://<domain>/logout`). Without it, the discovered `end_session_endpoint` is used.
   */
  signOutUrl?: string;
}

/** Served as `/config.json` so one build runs in every environment. `auth: null` disables sign-in. */
export interface RuntimeConfig {
  auth: AuthConfig | null;
}

export const RUNTIME_CONFIG = new InjectionToken<RuntimeConfig>('RUNTIME_CONFIG', {
  factory: () => ({ auth: null }),
});

export async function loadRuntimeConfig(url = '/config.json'): Promise<RuntimeConfig> {
  const response = await fetch(url, { cache: 'no-store' });
  if (!response.ok) {
    throw new Error(`Cannot load ${url}: HTTP ${response.status}`);
  }
  return parseRuntimeConfig(await response.json());
}

export function parseRuntimeConfig(value: unknown): RuntimeConfig {
  if (typeof value !== 'object' || value === null || !('auth' in value)) {
    throw new Error('config.json must contain an "auth" entry (an object, or null to disable sign-in)');
  }
  const auth = (value as { auth: unknown }).auth;
  if (auth === null) {
    return { auth: null };
  }
  const candidate = auth as Partial<AuthConfig>;
  if (typeof candidate.authority !== 'string' || typeof candidate.clientId !== 'string') {
    throw new Error('config.json "auth" needs string "authority" and "clientId"');
  }
  return {
    auth: {
      authority: candidate.authority,
      clientId: candidate.clientId,
      ...(typeof candidate.signOutUrl === 'string' ? { signOutUrl: candidate.signOutUrl } : {}),
    },
  };
}

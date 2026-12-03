import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { computed, inject, Injectable, InjectionToken, signal } from '@angular/core';
import { CanActivateChildFn } from '@angular/router';
import { User, UserManager } from 'oidc-client-ts';
import { catchError, throwError } from 'rxjs';
import { AuthConfig, RUNTIME_CONFIG } from './runtime-config';

export const CALLBACK_PATH = '/auth/callback';

/** The OIDC client; a token so tests can swap in a fake. `null` when sign-in is disabled. */
export const OIDC_USER_MANAGER = new InjectionToken<UserManager | null>('OIDC_USER_MANAGER', {
  factory: () => {
    const config = inject(RUNTIME_CONFIG).auth;
    return config ? createUserManager(config) : null;
  },
});

function createUserManager(config: AuthConfig): UserManager {
  const origin = window.location.origin;
  return new UserManager({
    authority: config.authority,
    client_id: config.clientId,
    redirect_uri: origin + CALLBACK_PATH,
    post_logout_redirect_uri: origin + '/',
    response_type: 'code',
    scope: 'openid profile email',
    // Renews with the refresh token shortly before the access token expires.
    automaticSilentRenew: true,
  });
}

/** Only same-origin paths are accepted as return targets, so the login round trip cannot redirect elsewhere. */
export function safeReturnUrl(value: unknown): string {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') ? value : '/';
}

/**
 * Authorization code flow with PKCE against any OpenID Connect provider. Tokens live in session
 * storage, are attached only to this app's own `/api` calls and never to pre-signed S3 uploads.
 */
@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly manager = inject(OIDC_USER_MANAGER);
  private readonly config = inject(RUNTIME_CONFIG).auth;
  private readonly user = signal<User | null>(null);

  /** False when `config.json` disables sign-in (local dev mode against the backend's `dev` profile). */
  readonly enabled = this.manager !== null;
  readonly signedIn = computed(() => {
    const user = this.user();
    return user !== null && !user.expired;
  });
  readonly displayName = computed(() => {
    const profile = this.user()?.profile;
    return profile?.name ?? profile?.preferred_username ?? profile?.email ?? null;
  });

  /** Runs before the first navigation: completes a login redirect or restores the stored session. */
  async initialize(): Promise<void> {
    const manager = this.manager;
    if (!manager) {
      return;
    }
    manager.events.addUserLoaded((user) => this.user.set(user));
    manager.events.addUserUnloaded(() => this.user.set(null));
    manager.events.addSilentRenewError(() => void manager.removeUser());

    if (window.location.pathname === CALLBACK_PATH) {
      try {
        const user = await manager.signinRedirectCallback();
        this.user.set(user);
        window.history.replaceState(null, '', safeReturnUrl(user.url_state));
      } catch (error) {
        console.error('Sign-in failed', error);
        window.history.replaceState(null, '', '/');
      }
      return;
    }
    const stored = await manager.getUser();
    this.user.set(stored && !stored.expired ? stored : null);
  }

  accessToken(): string | null {
    const user = this.user();
    return user && !user.expired ? user.access_token : null;
  }

  async signIn(returnUrl: string): Promise<void> {
    await this.manager?.signinRedirect({ url_state: safeReturnUrl(returnUrl) });
  }

  async signOut(): Promise<void> {
    const manager = this.manager;
    if (!manager) {
      return;
    }
    const signOutUrl = this.config?.signOutUrl;
    if (signOutUrl) {
      await manager.removeUser();
      const url = new URL(signOutUrl);
      url.searchParams.set('client_id', this.config!.clientId);
      url.searchParams.set('logout_uri', window.location.origin + '/');
      window.location.assign(url.toString());
      return;
    }
    await manager.signoutRedirect();
  }
}

/** Every route requires a session when sign-in is enabled; unauthenticated visits start the login. */
export const authGuard: CanActivateChildFn = (_route, state) => {
  const auth = inject(Auth);
  if (!auth.enabled || auth.signedIn()) {
    return true;
  }
  void auth.signIn(state.url);
  return false;
};

function isApiRequest(url: string): boolean {
  return url === '/api' || url.startsWith('/api/');
}

/** Adds the Bearer token to API calls and restarts the login when the API answers 401. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isApiRequest(request.url)) {
    return next(request);
  }
  const auth = inject(Auth);
  const token = auth.accessToken();
  const authorized = token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request;
  return next(authorized).pipe(
    catchError((error: unknown) => {
      if (auth.enabled && error instanceof HttpErrorResponse && error.status === 401) {
        void auth.signIn(window.location.pathname + window.location.search);
      }
      return throwError(() => error);
    }),
  );
};

import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { User, UserManager } from 'oidc-client-ts';
import { Auth, authGuard, authInterceptor, OIDC_USER_MANAGER, safeReturnUrl } from './auth';
import { RUNTIME_CONFIG } from './runtime-config';

function fakeManager(stored: User | null) {
  const listeners = { addUserLoaded: vi.fn(), addUserUnloaded: vi.fn(), addSilentRenewError: vi.fn() };
  return {
    events: listeners,
    getUser: vi.fn().mockResolvedValue(stored),
    signinRedirect: vi.fn().mockResolvedValue(undefined),
    signinRedirectCallback: vi.fn(),
    signoutRedirect: vi.fn().mockResolvedValue(undefined),
    removeUser: vi.fn().mockResolvedValue(undefined),
  };
}

function user(expiresInSeconds: number): User {
  return new User({
    access_token: 'access-token',
    token_type: 'Bearer',
    profile: { sub: 'u1', iss: 'https://idp.test', aud: 'web', exp: 0, iat: 0, name: 'Local Athlete' },
    expires_at: Math.floor(Date.now() / 1000) + expiresInSeconds,
  });
}

function setUp(manager: ReturnType<typeof fakeManager> | null) {
  TestBed.configureTestingModule({
    providers: [
      { provide: RUNTIME_CONFIG, useValue: { auth: manager ? { authority: 'https://idp.test', clientId: 'web' } : null } },
      { provide: OIDC_USER_MANAGER, useValue: manager as unknown as UserManager | null },
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
    ],
  });
  return {
    auth: TestBed.inject(Auth),
    http: TestBed.inject(HttpClient),
    backend: TestBed.inject(HttpTestingController),
  };
}

function runGuard(url: string) {
  return TestBed.runInInjectionContext(() =>
    authGuard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
  );
}

describe('safeReturnUrl', () => {
  it('keeps in-app paths', () => {
    expect(safeReturnUrl('/progress/42?x=1')).toBe('/progress/42?x=1');
  });

  it.each([undefined, 'https://evil.test', '//evil.test', 'progress'])('replaces %s with the home page', (value) => {
    expect(safeReturnUrl(value)).toBe('/');
  });
});

describe('Auth', () => {
  it('restores a stored session and shows the user name', async () => {
    const { auth } = setUp(fakeManager(user(300)));

    await auth.initialize();

    expect(auth.signedIn()).toBe(true);
    expect(auth.displayName()).toBe('Local Athlete');
    expect(auth.accessToken()).toBe('access-token');
  });

  it('ignores an expired stored session', async () => {
    const { auth } = setUp(fakeManager(user(-60)));

    await auth.initialize();

    expect(auth.signedIn()).toBe(false);
    expect(auth.accessToken()).toBeNull();
  });

  it('lets every route through when sign-in is disabled', async () => {
    const { auth } = setUp(null);

    await auth.initialize();

    expect(auth.enabled).toBe(false);
    expect(runGuard('/imports')).toBe(true);
  });

  it('starts the login and remembers the page when there is no session', async () => {
    const manager = fakeManager(null);
    const { auth } = setUp(manager);
    await auth.initialize();

    expect(runGuard('/imports')).toBe(false);
    expect(manager.signinRedirect).toHaveBeenCalledWith({ url_state: '/imports' });
  });

  it('logs out through a configured sign-out URL for providers without end_session_endpoint', async () => {
    const manager = fakeManager(user(300));
    TestBed.configureTestingModule({
      providers: [
        {
          provide: RUNTIME_CONFIG,
          useValue: { auth: { authority: 'https://idp.test', clientId: 'web', signOutUrl: 'https://login.test/logout' } },
        },
        { provide: OIDC_USER_MANAGER, useValue: manager as unknown as UserManager },
      ],
    });
    const assign = vi.fn();
    vi.stubGlobal('location', { ...window.location, origin: 'http://localhost:4200', assign });
    try {
      await TestBed.inject(Auth).signOut();
    } finally {
      vi.unstubAllGlobals();
    }

    expect(manager.removeUser).toHaveBeenCalled();
    expect(manager.signoutRedirect).not.toHaveBeenCalled();
    expect(assign).toHaveBeenCalledWith(
      'https://login.test/logout?client_id=web&logout_uri=http%3A%2F%2Flocalhost%3A4200%2F',
    );
  });
});

describe('authInterceptor', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('sends the access token to the API only', async () => {
    const { auth, http, backend } = setUp(fakeManager(user(300)));
    await auth.initialize();

    http.get('/api/exercises').subscribe();
    http.put('http://localhost:4566/hit-telemetry-imports/imports/x.csv', 'csv').subscribe();

    expect(backend.expectOne('/api/exercises').request.headers.get('Authorization')).toBe('Bearer access-token');
    expect(backend.expectOne((r) => r.url.includes(':4566/')).request.headers.has('Authorization')).toBe(false);
  });

  it('restarts the login when the API rejects the session', async () => {
    const manager = fakeManager(user(300));
    const { auth, http, backend } = setUp(manager);
    await auth.initialize();

    http.get('/api/exercises').subscribe({ error: () => undefined });
    backend.expectOne('/api/exercises').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(manager.signinRedirect).toHaveBeenCalledOnce();
  });
});

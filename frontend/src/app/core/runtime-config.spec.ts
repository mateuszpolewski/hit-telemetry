import { parseRuntimeConfig } from './runtime-config';

describe('parseRuntimeConfig', () => {
  it('accepts disabled sign-in', () => {
    expect(parseRuntimeConfig({ auth: null })).toEqual({ auth: null });
  });

  it('keeps the provider settings and drops unknown keys', () => {
    const config = parseRuntimeConfig({
      auth: { authority: 'https://idp.test/realm', clientId: 'web', signOutUrl: 'https://idp.test/logout', extra: 1 },
    });

    expect(config).toEqual({
      auth: { authority: 'https://idp.test/realm', clientId: 'web', signOutUrl: 'https://idp.test/logout' },
    });
  });

  it('rejects a missing auth entry, so a typo cannot silently turn sign-in off', () => {
    expect(() => parseRuntimeConfig({})).toThrow(/"auth" entry/);
  });

  it('rejects incomplete provider settings', () => {
    expect(() => parseRuntimeConfig({ auth: { authority: 'https://idp.test' } })).toThrow(/clientId/);
  });
});

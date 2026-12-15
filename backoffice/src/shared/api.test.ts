import { afterEach, expect, test, vi } from 'vitest';
import { loadEquipment, login, logout, refresh, unauthorized } from './api';

afterEach(() => vi.unstubAllGlobals());

test('SOC01_web uses the server cookie and keeps bearer traffic separate', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json({ accessToken: 'access-test-1' }))
    .mockResolvedValueOnce(Response.json({ accessToken: 'access-test-2' }))
    .mockResolvedValueOnce(Response.json([{ id: 'eq-1', name: 'Pompe de démonstration' }]))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal('fetch', fetcher);

  expect(await login('tester@example.test', 'fictional-value')).toBe('access-test-1');
  const token = await refresh();
  expect(await loadEquipment(token)).toEqual([{ id: 'eq-1', name: 'Pompe de démonstration' }]);
  await logout();
  expect(fetcher).toHaveBeenNthCalledWith(1, '/api/v1/auth/login', expect.objectContaining({
    method: 'POST',
    redirect: 'error',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web', 'Content-Type': 'application/json' },
  }));
  expect(fetcher).toHaveBeenNthCalledWith(2, '/api/v1/auth/refresh', expect.objectContaining({
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web' },
  }));
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/equipment', expect.objectContaining({
    headers: { Authorization: 'Bearer access-test-2' },
  }));
  expect(fetcher).toHaveBeenNthCalledWith(4, '/api/v1/auth/logout', expect.objectContaining({
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web' },
  }));
});

test('SOC01_expired session preserves the 401 response for UI recovery', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 401 })));
  await expect(refresh()).rejects.toSatisfy(unauthorized);
});

test.each([{}, { accessToken: ' ' }, { accessToken: 42 }])(
  'SOC01_rejects malformed session data %j before any equipment request',
  async (body) => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json(body)));
    await expect(login('member@example.invalid', 'fictional-value')).rejects.toThrow();
    await expect(refresh()).rejects.toThrow();
  },
);

test('SOC01_rejects an invalid equipment list instead of rendering partial results', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => Response.json([{ id: 'a', name: 'Pump' }, null])));
  await expect(loadEquipment('fictional-token')).rejects.toThrow();
});

test('SOC01_logout requires confirmation from the session endpoint', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => new Response('<html></html>')));
  await expect(logout()).rejects.toThrow();
});

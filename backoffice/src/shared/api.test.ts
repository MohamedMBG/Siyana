import { afterEach, expect, test, vi } from 'vitest';
import {
  AccountChanged, closeSession, equipmentSession, loadEquipment, login, logout, refresh, unauthorized,
} from './api';

afterEach(() => vi.unstubAllGlobals());

const equipment = { id: 'e80ab88f-77d7-468d-a7a0-238a162b7084', name: 'Pompe de démonstration' };
const accountX = '3f9a1c2e-7b4d-4e8f-9a6b-1c2d3e4f5a6b';
const accountY = '8c7b6a5d-4e3f-4a1b-8c9d-0e1f2a3b4c5d';
const sessionX = { accessToken: 'access-x-1', accountId: accountX };
const sessionXRenewed = { accessToken: 'access-x-2', accountId: accountX };
const sessionY = { accessToken: 'access-y-1', accountId: accountY };

test('SOC01_web uses the server cookie and keeps bearer traffic separate', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json(sessionX))
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(Response.json([equipment]))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal('fetch', fetcher);

  expect(await login('tester@example.test', 'fictional-value')).toEqual(sessionX);
  const renewed = await refresh();
  expect(renewed).toEqual(sessionXRenewed);
  expect(await loadEquipment(renewed.accessToken)).toEqual([equipment]);
  await logout();
  expect(fetcher).toHaveBeenNthCalledWith(1, '/api/v1/auth/login', expect.objectContaining({
    method: 'POST',
    redirect: 'error',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web', 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: 'tester@example.test', password: 'fictional-value' }),
  }));
  expect(fetcher).toHaveBeenNthCalledWith(2, '/api/v1/auth/refresh', expect.objectContaining({
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web' },
  }));
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/equipment', expect.objectContaining({
    method: 'GET',
    credentials: 'omit',
    headers: { Authorization: 'Bearer access-x-2' },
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

test.each([
  {},
  { accessToken: ' ', accountId: accountX },
  { accessToken: 42, accountId: accountX },
  { accessToken: 'access-x-1' },
  { accessToken: 'access-x-1', accountId: 'invalid-uuid' },
])(
  'SOC01_rejects malformed session data %j before any equipment request',
  async (body) => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json(body)));
    await expect(login('member@example.invalid', 'fictional-value')).rejects.toThrow();
    await expect(refresh()).rejects.toThrow();
  },
);

test.each([null, { ...equipment, id: 'invalid-uuid' }])(
  'SOC01_rejects equipment list containing %j instead of rendering partial results',
  async (invalid) => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json([equipment, invalid])));
    await expect(loadEquipment('fictional-token')).rejects.toThrow();
  },
);

test('SOC01_logout requires confirmation from the session endpoint', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => new Response('<html></html>')));
  await expect(logout()).rejects.toThrow();
});

test('SOC01_equipment refused after another tab renewed is loaded once more with a renewed token', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(Response.json([equipment]));
  vi.stubGlobal('fetch', fetcher);

  expect(await equipmentSession(sessionX)).toEqual({ session: sessionXRenewed, items: [equipment] });
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/equipment', expect.objectContaining({
    headers: { Authorization: 'Bearer access-x-2' },
  }));
});

test('SOC01_equipment is not loaded with a renewal for another account', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json(sessionY));
  vi.stubGlobal('fetch', fetcher);

  await expect(equipmentSession(sessionX)).rejects.toBeInstanceOf(AccountChanged);
  expect(fetcher).toHaveBeenCalledTimes(2);
});

test('SOC01_sign-out revokes the session of the cookie when it belongs to the same account', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal('fetch', fetcher);

  await closeSession(sessionX);
  expect(fetcher).toHaveBeenNthCalledWith(2, '/api/v1/auth/logout', expect.objectContaining({ method: 'POST' }));
});

test('SOC01_sign-out never revokes the session of another account', async () => {
  const fetcher = vi.fn(async () => Response.json(sessionY));
  vi.stubGlobal('fetch', fetcher);

  await expect(closeSession(sessionX)).rejects.toBeInstanceOf(AccountChanged);
  expect(fetcher).toHaveBeenCalledTimes(1);
});

test('SOC01_sign-out of an already ended session needs no logout call', async () => {
  const fetcher = vi.fn(async () => new Response(null, { status: 401 }));
  vi.stubGlobal('fetch', fetcher);

  await closeSession(sessionX);
  expect(fetcher).toHaveBeenCalledTimes(1);
});

test('SOC01_sign-out failure is reported when the session check cannot reach the server', async () => {
  const fetcher = vi.fn(async () => new Response(null, { status: 503 }));
  vi.stubGlobal('fetch', fetcher);

  await expect(closeSession(sessionX)).rejects.toMatchObject({ status: 503 });
  expect(fetcher).toHaveBeenCalledTimes(1);
});

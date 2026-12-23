import { operations, webClientHeader, type Credentials, type Equipment, type Tokens } from './openapi';

export type { Equipment } from './openapi';

type Operation = (typeof operations)[keyof typeof operations];

const uuid = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

export class ApiError extends Error {
  constructor(readonly status: number) {
    super(`HTTP ${status}`);
  }
}

async function request(operation: Operation, init: RequestInit) {
  const response = await fetch(operation.path, {
    credentials: 'same-origin',
    ...init,
    method: operation.method,
    redirect: 'error',
    cache: 'no-store',
  });
  if (response.status !== operation.status) throw new ApiError(response.status);
  return response;
}

function auth(operation: Operation, body?: Credentials) {
  return request(operation, {
    headers: {
      ...webClientHeader,
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body && JSON.stringify(body),
  });
}

function hasAccessToken(data: unknown): data is Pick<Tokens, 'accessToken'> {
  return data !== null && typeof data === 'object' && 'accessToken' in data &&
    typeof data.accessToken === 'string' && data.accessToken.trim().length > 0;
}

async function session(operation: Operation, body?: Credentials): Promise<string> {
  const response = await auth(operation, body);
  const data: unknown = await response.json();
  if (!hasAccessToken(data)) throw new Error('Invalid session response');
  return data.accessToken;
}

export function login(email: string, password: string) {
  return session(operations.login, { email, password });
}

export function refresh() {
  return session(operations.refreshSession);
}

export async function logout() {
  await auth(operations.logout);
}

function isEquipment(item: unknown): item is Equipment {
  return item !== null && typeof item === 'object' &&
    'id' in item && typeof item.id === 'string' && uuid.test(item.id) &&
    'name' in item && typeof item.name === 'string';
}

export async function loadEquipment(accessToken: string): Promise<Equipment[]> {
  const response = await request(operations.listEquipment, {
    credentials: 'omit',
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  const items: unknown = await response.json();
  if (!Array.isArray(items) || !items.every(isEquipment)) {
    throw new Error('Invalid equipment response');
  }
  return items;
}

export function unauthorized(error: unknown) {
  return error instanceof ApiError && error.status === 401;
}

function accountOf(accessToken: string): unknown {
  try {
    const payload = (accessToken.split('.')[1] ?? '').replace(/-/g, '+').replace(/_/g, '/');
    const claims: unknown = JSON.parse(atob(payload));
    return claims !== null && typeof claims === 'object' && 'sub' in claims ? claims.sub : undefined;
  } catch {
    return undefined;
  }
}

// Reads the unverified `sub` claim only to detect an account switch; the server verifies tokens.
export function sameAccount(current: string, renewed: string) {
  const account = accountOf(current);
  return typeof account === 'string' && account.length > 0 && account === accountOf(renewed);
}

export class AccountChanged extends Error {}

// The refresh cookie is shared by every tab and may now belong to another account.
export async function renewSession(accessToken: string) {
  const next = await refresh();
  if (!sameAccount(accessToken, next)) throw new AccountChanged();
  return next;
}

// Logout revokes the session of the shared cookie, so it must still be this tab's account.
export async function closeSession(accessToken: string) {
  try {
    await renewSession(accessToken);
  } catch (failure) {
    if (unauthorized(failure)) return;
    throw failure;
  }
  await logout();
}

export async function equipmentSession(accessToken: string) {
  try {
    return { accessToken, items: await loadEquipment(accessToken) };
  } catch (failure) {
    if (!unauthorized(failure)) throw failure;
    const next = await renewSession(accessToken);
    return { accessToken: next, items: await loadEquipment(next) };
  }
}

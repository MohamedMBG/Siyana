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

export type Session = Pick<Tokens, 'accessToken' | 'accountId'>;

function isSession(data: unknown): data is Session {
  return data !== null && typeof data === 'object' && 'accessToken' in data &&
    typeof data.accessToken === 'string' && data.accessToken.trim().length > 0 &&
    'accountId' in data && typeof data.accountId === 'string' && uuid.test(data.accountId);
}

async function session(operation: Operation, body?: Credentials): Promise<Session> {
  const response = await auth(operation, body);
  const data: unknown = await response.json();
  if (!isSession(data)) throw new Error('Invalid session response');
  return { accessToken: data.accessToken, accountId: data.accountId };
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

export class AccountChanged extends Error {}

// The refresh cookie is shared by every tab and may now belong to another account.
async function renewSession(current: Session) {
  const next = await refresh();
  if (next.accountId !== current.accountId) throw new AccountChanged();
  return next;
}

// Logout revokes the session of the shared cookie, so it must still be this tab's account.
export async function closeSession(current: Session) {
  try {
    await renewSession(current);
  } catch (failure) {
    if (unauthorized(failure)) return;
    throw failure;
  }
  await logout();
}

export async function equipmentSession(current: Session) {
  try {
    return { session: current, items: await loadEquipment(current.accessToken) };
  } catch (failure) {
    if (!unauthorized(failure)) throw failure;
    const next = await renewSession(current);
    return { session: next, items: await loadEquipment(next.accessToken) };
  }
}

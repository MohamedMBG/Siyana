import {
  operations, webClientHeader, type Credentials, type Equipment, type PasswordChange, type Tokens,
} from './openapi';

export type { Equipment } from './openapi';

type Operation = (typeof operations)[keyof typeof operations];

const uuid = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

export class ApiError extends Error {
  constructor(readonly status: number, readonly code?: string) {
    super(`HTTP ${status}`);
  }
}

// The problem code tells apart refusals that share a status, such as the two password errors.
async function problemCode(response: Response) {
  const problem: unknown = await response.json().catch(() => undefined);
  return problem !== null && typeof problem === 'object' && 'code' in problem &&
    typeof problem.code === 'string' ? problem.code : undefined;
}

const requestTimeoutMs = 15_000;

// A stalled request must not keep the session lock from the other tabs. The timer stays armed
// after the headers arrive so that the limit also covers reading the body.
function deadline() {
  const controller = new AbortController();
  setTimeout(() => controller.abort(), requestTimeoutMs);
  return controller.signal;
}

async function request(operation: Operation, init: RequestInit) {
  const response = await fetch(operation.path, {
    credentials: 'same-origin',
    ...init,
    method: operation.method,
    redirect: 'error',
    cache: 'no-store',
    signal: deadline(),
  });
  if (response.status !== operation.status) {
    throw new ApiError(response.status, await problemCode(response));
  }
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

export type Session = Pick<Tokens, 'accessToken' | 'accountId' | 'passwordChangeRequired'>;

function isSession(data: unknown): data is Session {
  return data !== null && typeof data === 'object' && 'accessToken' in data &&
    typeof data.accessToken === 'string' && data.accessToken.trim().length > 0 &&
    'accountId' in data && typeof data.accountId === 'string' && uuid.test(data.accountId) &&
    'passwordChangeRequired' in data && typeof data.passwordChangeRequired === 'boolean';
}

async function session(operation: Operation, body?: Credentials): Promise<Session> {
  const response = await auth(operation, body);
  const data: unknown = await response.json();
  if (!isSession(data)) throw new Error('Invalid session response');
  return {
    accessToken: data.accessToken,
    accountId: data.accountId,
    passwordChangeRequired: data.passwordChangeRequired,
  };
}

// Every tab shares the refresh cookie, so tabs run their session requests one at a time.
function exclusive<T>(task: () => Promise<T>) {
  return navigator.locks.request('siyana-session', task);
}

export function login(email: string, password: string) {
  return exclusive(() => session(operations.login, { email, password }));
}

function renew() {
  return session(operations.refreshSession);
}

export function refresh() {
  return exclusive(renew);
}

function isEquipment(item: unknown): item is Equipment {
  return item !== null && typeof item === 'object' &&
    'id' in item && typeof item.id === 'string' && uuid.test(item.id) &&
    'name' in item && typeof item.name === 'string';
}

async function loadEquipment(accessToken: string): Promise<Equipment[]> {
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

export function passwordChangeRequired(error: unknown) {
  return error instanceof ApiError && error.status === 403 && error.code === 'PASSWORD_CHANGE_REQUIRED';
}

export class AccountChanged extends Error {}

// The refresh cookie may now belong to another account signed in from another tab.
async function renewFor(current: Session) {
  const next = await renew();
  if (next.accountId !== current.accountId) throw new AccountChanged();
  return next;
}

// Logout revokes the session of the shared cookie, so it must still be this tab's account.
export function closeSession(current: Session) {
  return exclusive(async () => {
    try {
      await renewFor(current);
    } catch (failure) {
      if (unauthorized(failure)) return;
      throw failure;
    }
    await auth(operations.logout);
  });
}

// `keep` receives a renewed session before the retry, so a failed retry does not lose it.
async function authorized<T>(
  current: Session, keep: (renewed: Session) => void, call: (accessToken: string) => Promise<T>,
) {
  try {
    return await call(current.accessToken);
  } catch (failure) {
    if (!unauthorized(failure)) throw failure;
  }
  return exclusive(async () => {
    const next = await renewFor(current);
    keep(next);
    return call(next.accessToken);
  });
}

export function listEquipment(current: Session, keep: (renewed: Session) => void) {
  return authorized(current, keep, loadEquipment);
}

// A refused access token changes nothing on the server, so the change is sent once more after renewal.
export async function changePassword(
  current: Session, keep: (renewed: Session) => void, change: PasswordChange,
) {
  await authorized(current, keep, (accessToken) => request(operations.changePassword, {
    credentials: 'omit',
    headers: { Authorization: `Bearer ${accessToken}`, 'Content-Type': 'application/json' },
    body: JSON.stringify(change),
  }));
}

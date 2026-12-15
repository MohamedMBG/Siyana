export type Equipment = { id: string; name: string };

export class ApiError extends Error {
  constructor(readonly status: number) {
    super(`HTTP ${status}`);
  }
}

async function request(path: string, init: RequestInit = {}) {
  const response = await fetch(`/api/v1${path}`, {
    ...init,
    credentials: 'same-origin',
    redirect: 'error',
    cache: 'no-store',
  });
  if (!response.ok) throw new ApiError(response.status);
  return response;
}

async function auth(action: 'login' | 'refresh' | 'logout', body?: object) {
  return request(`/auth/${action}`, {
    method: 'POST',
    headers: {
      'X-Siyana-Client': 'web',
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body && JSON.stringify(body),
  });
}

async function session(action: 'login' | 'refresh', body?: object): Promise<string> {
  const response = await auth(action, body);
  const data: unknown = await response.json();
  if (!data || typeof data !== 'object' || !('accessToken' in data) ||
      typeof data.accessToken !== 'string' || !data.accessToken.trim()) {
    throw new Error('Invalid session response');
  }
  return data.accessToken;
}

export function login(email: string, password: string) {
  return session('login', { email, password });
}

export function refresh() {
  return session('refresh');
}

export async function logout() {
  const response = await auth('logout');
  if (response.status !== 204) throw new Error('Unconfirmed logout');
}

function isEquipment(item: unknown): item is Equipment {
  return item !== null && typeof item === 'object' &&
    'id' in item && typeof item.id === 'string' &&
    'name' in item && typeof item.name === 'string';
}

export async function loadEquipment(accessToken: string): Promise<Equipment[]> {
  const response = await request('/equipment', {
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

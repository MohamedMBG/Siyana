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

export async function login(email: string, password: string): Promise<string> {
  const response = await auth('login', { email, password });
  return (await response.json()).accessToken;
}

export async function refresh(): Promise<string> {
  const response = await auth('refresh');
  return (await response.json()).accessToken;
}

export async function logout() {
  await auth('logout');
}

export async function loadEquipment(accessToken: string): Promise<Equipment[]> {
  const response = await request('/equipment', {
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  return response.json();
}

export function unauthorized(error: unknown) {
  return error instanceof ApiError && error.status === 401;
}

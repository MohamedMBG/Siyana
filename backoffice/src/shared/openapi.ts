// Derived from docs/openapi-v0.yml and docs/openapi/auth.yml.
export const operations = {
  login: { method: 'POST', path: '/api/v1/auth/login', status: 200 },
  refreshSession: { method: 'POST', path: '/api/v1/auth/refresh', status: 200 },
  logout: { method: 'POST', path: '/api/v1/auth/logout', status: 204 },
  changePassword: { method: 'POST', path: '/api/v1/auth/password', status: 204 },
  listEquipment: { method: 'GET', path: '/api/v1/equipment', status: 200 },
} as const;

export const webClientHeader = { 'X-Siyana-Client': 'web' } as const;

export type Credentials = {
  email: string;
  password: string;
};

export type Tokens = {
  accessToken: string;
  accountId: string;
  refreshToken?: string;
  passwordChangeRequired: boolean;
};

export type PasswordChange = {
  currentPassword: string;
  newPassword: string;
};

export type Equipment = {
  id: string;
  name: string;
};

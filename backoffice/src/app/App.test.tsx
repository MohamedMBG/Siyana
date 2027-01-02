import { renderToStaticMarkup } from 'react-dom/server';
import { afterEach, expect, test, vi } from 'vitest';
import { ApiError, type Session } from '../shared/api';
import { App, SectionNavigation, failureMessage, passwordFailureMessage, passwordProblem } from './App';
import { fr } from './fr';
import { allowedSections, sections } from './sections';

afterEach(() => {
  vi.unstubAllGlobals();
});

test('SOC01 renders a labelled login form with browser credential hints', () => {
  const html = renderToStaticMarkup(<App />);
  expect(html).toContain('<main>');
  expect(html).toContain('<h1>Connexion</h1>');
  expect(html).toContain('autoComplete="username"');
  expect(html).toContain('type="password"');
  expect(html).toContain('autoComplete="current-password"');
  expect(html).toContain('Se connecter');
});

test('SOC01_throttled login asks the user to wait instead of reporting an outage', () => {
  expect(failureMessage(new ApiError(429))).toBe(fr.throttled);
});

test('SOC01_login refused as invalid input asks the user to check the fields', () => {
  expect(failureMessage(new ApiError(400))).toBe(fr.invalidInput);
});

const temporary = 'fictional-temporary';
const chosen = 'fictional-new-value';

test('SOC07_valid new password with a matching confirmation is accepted', () => {
  expect(passwordProblem(temporary, chosen, chosen)).toBe('');
  expect(passwordProblem(temporary, 'a'.repeat(72), 'a'.repeat(72))).toBe('');
});

test.each([
  ['shorter than 12 characters', 'a'.repeat(11)],
  ['longer than 72 characters', 'a'.repeat(73)],
  ['longer than 72 UTF-8 bytes', 'é'.repeat(37)],
  ['blank', ' '.repeat(12)],
])('SOC07_new password %s is refused before any request', (_case, value) => {
  expect(passwordProblem(temporary, value, value)).toBe(fr.passwordLength);
});

test('SOC07_new password equal to the current one is refused before any request', () => {
  expect(passwordProblem(chosen, chosen, chosen)).toBe(fr.passwordUnchanged);
});

test('SOC07_confirmation that differs from the new password is refused before any request', () => {
  expect(passwordProblem(temporary, chosen, `${chosen}x`)).toBe(fr.passwordMismatch);
});

test.each([
  [new ApiError(400, 'CURRENT_PASSWORD_INVALID'), fr.currentPasswordInvalid],
  [new ApiError(400, 'INVALID_REQUEST'), fr.currentPasswordInvalid],
  [new ApiError(400, 'PASSWORD_POLICY'), fr.passwordPolicy],
  [new ApiError(429, 'LOGIN_THROTTLED'), fr.throttled],
])('SOC07_password change refusal %s is explained in French', (failure, message) => {
  expect(passwordFailureMessage(failure)).toBe(message);
});

test.each([true, false])('INT01_navigation and sign-out are disabled only while busy (%s)', (busy) => {
  const html = renderToStaticMarkup(
    <SectionNavigation sections={sections} view="requests" busy={busy} show={() => undefined} signOut={() => undefined} />,
  );
  const buttons = html.match(/<button[^>]*>/g) ?? [];
  expect(buttons).toHaveLength(7);
  for (const button of buttons) expect(button.includes('disabled=""')).toBe(busy);
});

const session: Session = { accessToken: 'access-x-1', accountId: '3f9a1c2e-7b4d-4e8f-9a6b-1c2d3e4f5a6b', passwordChangeRequired: false };
const requests = '/api/v1/intervention-requests/mine';
const queue = '/api/v1/intervention-requests?status=SUBMITTED';

// Answers each read of the navigation check with its own refusal, or with an empty list.
function server(refusals: Record<string, [number, string]>) {
  vi.stubGlobal('fetch', vi.fn(async (path: string) => {
    const refusal = refusals[path];
    return refusal ? Response.json({ code: refusal[1] }, { status: refusal[0] }) : Response.json([]);
  }));
}

async function navigation() {
  const allowed = await allowedSections(session, () => undefined);
  return allowed.map(({ id }) => id);
}

test.each([
  ['a manager', {}, ['equipment', 'requests', 'decisions', 'workOrders', 'plans']],
  ['an operator or a technician', { [queue]: [403, 'ACCESS_DENIED'] }, ['equipment', 'requests']],
  ['a storekeeper', { [requests]: [403, 'ACCESS_DENIED'], [queue]: [403, 'ACCESS_DENIED'] }, ['equipment']],
  ['a manager during an outage', { [requests]: [503, 'INTERNAL_ERROR'], [queue]: [503, 'INTERNAL_ERROR'] },
    ['equipment', 'requests', 'decisions', 'workOrders', 'plans']],
] as [string, Record<string, [number, string]>, string[]][])('SOC02_navigation of %s shows only the sections of the role', async (_case, refusals, expected) => {
  server(refusals);
  expect(await navigation()).toEqual(expected);
});

test('SOC07_navigation check reports a required password change instead of hiding sections', async () => {
  server({ [queue]: [403, 'PASSWORD_CHANGE_REQUIRED'] });
  await expect(navigation()).rejects.toMatchObject({ code: 'PASSWORD_CHANGE_REQUIRED' });
});

import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test } from 'vitest';
import { ApiError } from '../shared/api';
import { App, SectionNavigation, failureMessage, passwordFailureMessage, passwordProblem } from './App';
import { fr } from './fr';

test('SOC01 renders a labelled login form with browser credential hints', () => {
  const html = renderToStaticMarkup(<App />);
  expect(html).toContain('<main>');
  expect(html).toContain('<h1>Back-office de maintenance</h1>');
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
    <SectionNavigation view="requests" busy={busy} show={() => undefined} signOut={() => undefined} />,
  );
  const buttons = html.match(/<button[^>]*>/g) ?? [];
  expect(buttons).toHaveLength(3);
  for (const button of buttons) expect(button.includes('disabled=""')).toBe(busy);
});

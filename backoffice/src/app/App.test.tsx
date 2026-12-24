import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test } from 'vitest';
import { ApiError } from '../shared/api';
import { App, failureMessage } from './App';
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

import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test } from 'vitest';
import { App } from './App';

test('renders a labelled, credential-safe login form', () => {
  const html = renderToStaticMarkup(<App />);
  expect(html).toContain('<h1>Back-office de maintenance</h1>');
  expect(html).toContain('autoComplete="username"');
  expect(html).toContain('type="password"');
  expect(html).toContain('Se connecter');
});

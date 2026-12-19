import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test } from 'vitest';
import { App } from './App';

test('renders the French back-office shell without fixture data', () => {
  const html = renderToStaticMarkup(<App />);
  expect(html).toContain('<main>');
  expect(html).toContain('<h1>Back-office de maintenance</h1>');
  expect(html).toContain('Le parc sera disponible');
});

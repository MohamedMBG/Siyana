import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test } from 'vitest';
import { App } from './App';

test('NFRQUAL01 renders the French back-office shell', () => {
  const html = renderToStaticMarkup(<App />);
  expect(html).toContain('<main>');
  expect(html).toContain('<h1>Back-office de maintenance</h1>');
  expect(html).toContain('<p>Le parc sera disponible après intégration de la connexion et de son API.</p>');
});

import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test } from 'vitest';
import { fr } from '../../app/fr';
import type { MachineSummary } from '../../shared/api';
import { MachineLabel, MachineQr } from './MachineLabel';

const machine: MachineSummary = {
  id: 'e80ab88f-77d7-468d-a7a0-238a162b7084', siteId: '0d8f1c2b-3a4e-4f5a-9b6c-7d8e9f0a1b2c',
  lineId: '9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', code: 'PR-01', name: 'Presse fictive',
};
const qr = (id: string) => renderToStaticMarkup(<MachineQr id={id} />);

test('EQ03_the label shows the code and name next to the QR of the machine', () => {
  const html = renderToStaticMarkup(<MachineLabel machine={machine} onBack={() => undefined} />);
  expect(html).toContain(qr(machine.id));
  expect(html).toContain('<strong>PR-01</strong><span>Presse fictive</span>');
  expect(html).toContain(fr.print);
});

test('EQ03_the QR depends on the machine UUID only, so a printed label survives a new code', () => {
  const label = (item: MachineSummary) => renderToStaticMarkup(<MachineLabel machine={item} onBack={() => undefined} />);
  expect(label({ ...machine, code: 'PR-02', name: 'Presse renommée' })).toContain(qr(machine.id));
  expect(qr('e80ab88f-77d7-468d-a7a0-238a162b7085')).not.toBe(qr(machine.id));
});

// An independent decoder read this exact drawing as the bare UUID that the mobile application accepts.
test('EQ03_the drawn QR stays the one that was decoded as the bare UUID', async () => {
  const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(qr(machine.id))));
  expect(Array.from(digest, (byte) => byte.toString(16).padStart(2, '0')).join(''))
    .toBe('2c031dab15a2e419de81f59510965ce3ff0f775790797238b69192b30b66c7c2');
});

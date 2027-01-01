import { renderToStaticMarkup } from 'react-dom/server';
import { afterEach, expect, test, vi } from 'vitest';
import { fr } from '../../app/fr';
import { ApiError, type InterventionRequest, type Session } from '../../shared/api';
import { fieldError, formErrorId } from '../../shared/ui';
import {
  readRequest, RequestDetail, RequestForm, requestFailureMessage, Requests, RequestTable, submitFailureMessage,
} from './Requests';

afterEach(() => {
  vi.unstubAllGlobals();
});

const machine = {
  id: 'e80ab88f-77d7-468d-a7a0-238a162b7084', siteId: '0d8f1c2b-3a4e-4f5a-9b6c-7d8e9f0a1b2c',
  lineId: '5b6c7d8e-9f0a-4b1c-8d2e-3f4a5b6c7d8e', code: 'PMP-01', name: 'Pompe de démonstration',
};
const manager = '8c7b6a5d-4e3f-4a1b-8c9d-0e1f2a3b4c5d';
const pending: InterventionRequest = {
  id: '9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', siteId: machine.siteId, equipmentId: machine.id,
  symptom: 'Fuite au joint', severity: 'HIGH', machineStopped: true, stoppedAt: '2026-12-25T09:00:00Z',
  status: 'SUBMITTED', requestedBy: '3f9a1c2e-7b4d-4e8f-9a6b-1c2d3e4f5a6b', requestedAt: '2026-12-25T09:05:00Z',
  decidedBy: null, decidedAt: null, decisionReason: null, version: 0,
};
const rejected: InterventionRequest = {
  ...pending, id: '1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e', machineStopped: false, stoppedAt: null,
  severity: 'LOW', status: 'REJECTED', decidedBy: manager, decidedAt: '2026-12-25T10:00:00Z',
  decisionReason: 'Doublon de la demande du matin', version: 1,
};

function form(fields: Record<string, string>) {
  const data = new FormData();
  Object.entries(fields).forEach(([name, value]) => data.append(name, value));
  return data;
}

const complete = { equipmentId: machine.id, symptom: '  Fuite au joint  ', severity: 'HIGH', machineStopped: 'false' };

test('INT01_complete request without a stoppage is sent trimmed with no stop time', () => {
  expect(readRequest(form(complete))).toEqual({
    equipmentId: machine.id, symptom: 'Fuite au joint', severity: 'HIGH', machineStopped: false, stoppedAt: null,
  });
});

test('INT01_stop time typed in site time is sent in UTC', () => {
  expect(readRequest(form({ ...complete, machineStopped: 'true', stoppedAt: '2026-12-25T10:00' })))
    .toMatchObject({ machineStopped: true, stoppedAt: '2026-12-25T09:00:00.000Z' });
});

test.each([
  ['without equipment', { equipmentId: '' }, 'equipmentId', fr.missingEquipment],
  ['with a blank symptom', { symptom: '   ' }, 'symptom', fr.invalidSymptom],
  ['with a symptom over 1 000 characters', { symptom: 'é'.repeat(1001) }, 'symptom', fr.invalidSymptom],
  ['with a multiline symptom', { symptom: 'Fuite\nau joint' }, 'symptom', fr.invalidSymptom],
  ['without severity', { severity: '' }, 'severity', fr.missingSeverity],
  ['with an unknown severity', { severity: 'URGENT' }, 'severity', fr.missingSeverity],
  ['without stoppage presence', { machineStopped: '' }, 'machineStopped', fr.missingStop],
  ['with a stoppage but no time', { machineStopped: 'true', stoppedAt: '' }, 'stoppedAt', fr.missingStopTime],
  ['with a stop time in month 13', { machineStopped: 'true', stoppedAt: '2026-13-01T10:00' }, 'stoppedAt', fr.missingStopTime],
  ['with a stop time on February 31', { machineStopped: 'true', stoppedAt: '2026-02-31T10:00' }, 'stoppedAt', fr.missingStopTime],
  ['with a stop time at hour 24', { machineStopped: 'true', stoppedAt: '2026-12-25T24:00' }, 'stoppedAt', fr.missingStopTime],
])('INT01_incomplete request %s is refused before any request', (_case, change, field, message) => {
  expect(readRequest(form({ ...complete, ...change }))).toEqual({ field, message });
});

test.each([
  [new ApiError(400, 'INVALID_REQUEST'), fr.requestInvalid],
  [new ApiError(404, 'EQUIPMENT_NOT_FOUND'), fr.requestEquipmentNotFound],
  [new ApiError(403, 'ACCESS_DENIED'), fr.requestsForbidden],
])('INT01_server refusal %s is explained in French', (failure, message) => {
  expect(requestFailureMessage(failure)).toBe(message);
});

test.each([[true, fr.unavailable], [false, fr.offline]])(
  'INT01_unreachable server with navigator.onLine %s is reported as "%s"',
  (onLine, message) => {
    vi.stubGlobal('navigator', { onLine });
    expect(requestFailureMessage(new TypeError('Failed to fetch'))).toBe(message);
  },
);

test('INT01_form asks for every mandatory field and the stop time only after a stoppage', () => {
  const html = renderToStaticMarkup(<RequestForm machines={[machine]} busy={false} onSubmit={() => undefined} onCancel={() => undefined} />);
  for (const name of ['equipmentId', 'symptom', 'severity', 'machineStopped']) {
    expect(html.match(new RegExp(`<(input|select)[^>]*name="${name}"[^>]*>`))?.[0]).toContain('required=""');
  }
  expect(html).toContain('PMP-01 — Pompe de démonstration');
  for (const label of Object.values(fr.severityLabels)) expect(html).toContain(label);
  expect(html).toContain('<legend>Arrêt de la machine</legend>');
  expect(html).not.toContain('stoppedAt');
});

test('INT01_no machine on the requester sites offers no form', () => {
  const html = renderToStaticMarkup(<RequestForm machines={[]} busy={false} onSubmit={() => undefined} onCancel={() => undefined} />);
  expect(html).toBe(`<p>${fr.noMachines}</p>`);
});

test('INT01_requester sees state, decision, its author and reason of each request', () => {
  const table = renderToStaticMarkup(<RequestTable items={[pending, rejected]} machines={[machine]} busy={false} onOpen={() => undefined} />);
  expect(table).toContain('scope="col">État</th>');
  for (const text of ['>Soumise</span>', '>Rejetée</span>', '>PMP-01 — Pompe de démonstration</td>', 'aria-label="Suivre : Fuite au joint"']) {
    expect(table).toContain(text);
  }
  const undecided = renderToStaticMarkup(<RequestDetail item={pending} machines={[machine]} />);
  expect(undecided).toContain(`<p>${fr.notDecided}</p>`);
  expect(undecided).toContain('<dd>Oui, depuis le 25/12/2026 10:00</dd>');
  const decided = renderToStaticMarkup(<RequestDetail item={rejected} machines={[machine]} />);
  for (const text of ['>Rejetée</span>', `<dd>${manager}</dd>`, '<dd>Doublon de la demande du matin</dd>']) expect(decided).toContain(text);
});

test('INT01_requester without any request is told so', () => {
  expect(renderToStaticMarkup(<RequestTable items={[]} machines={[machine]} busy={false} onOpen={() => undefined} />)).toBe(`<p class="card empty">${fr.emptyRequests}</p>`);
});

test('INT01_requests view shows loading and no form before the server answers', () => {
  const session: Session = { accessToken: 'access-x-1', accountId: pending.requestedBy, passwordChangeRequired: false };
  const html = renderToStaticMarkup(<Requests session={session} keep={() => undefined} onSessionFailure={() => false} onSubmittingChange={() => undefined} />);
  expect(html).toContain(`<p role="status">${fr.loading}</p>`);
  expect(html).not.toContain('<form');
});

test.each([
  ['equipmentId', /<select[^>]*name="equipmentId"[^>]*>/],
  ['symptom', /<input[^>]*name="symptom"[^>]*>/],
  ['severity', /<select[^>]*name="severity"[^>]*>/],
])('INT01_invalid %s is flagged and points to the error message', (field, control) => {
  const html = renderToStaticMarkup(
    <RequestForm machines={[machine]} busy={false} invalid={field as 'symptom'} onSubmit={() => undefined} onCancel={() => undefined} />,
  );
  const tag = html.match(control)?.[0] ?? '';
  expect(tag).toContain('aria-invalid="true"');
  expect(tag).toMatch(new RegExp(`aria-describedby="[^"]*\\b${formErrorId}\\b`));
  expect(html.match(/aria-invalid/g)).toHaveLength(1);
});

test('INT01_invalid stoppage presence flags both choices, an unflagged form flags nothing', () => {
  const flagged = renderToStaticMarkup(
    <RequestForm machines={[machine]} busy={false} invalid="machineStopped" onSubmit={() => undefined} onCancel={() => undefined} />,
  );
  expect(flagged.match(/<input[^>]*type="radio"[^>]*aria-invalid="true"[^>]*aria-describedby="form-error"/g)).toHaveLength(2);
  const clean = renderToStaticMarkup(<RequestForm machines={[machine]} busy={false} onSubmit={() => undefined} onCancel={() => undefined} />);
  expect(clean).not.toContain('aria-invalid');
  expect(clean).not.toContain(formErrorId);
});

test('INT01_invalid stop time and symptom keep their own description next to the error message', () => {
  expect(fieldError('stoppedAt', 'stoppedAt')).toEqual({ 'aria-invalid': true, 'aria-describedby': formErrorId });
  expect(fieldError('symptom', 'symptom', 'symptom-rule'))
    .toEqual({ 'aria-invalid': true, 'aria-describedby': `symptom-rule ${formErrorId}` });
  expect(fieldError('symptom', 'severity', 'symptom-rule')).toEqual({ 'aria-describedby': 'symptom-rule' });
  expect(fieldError(undefined, 'severity')).toEqual({});
});

test.each([
  [new TypeError('Failed to fetch')],
  [new DOMException('The operation was aborted', 'AbortError')],
  [new Error('Invalid intervention request response')],
  [new ApiError(200)],
])('INT01_submission failing without an answer (%s) warns that the request may be recorded', (failure) => {
  for (const onLine of [true, false]) {
    vi.stubGlobal('navigator', { onLine });
    expect(submitFailureMessage(failure)).toBe(fr.submitUncertain);
  }
  expect(fr.submitUncertain).toContain('peut-être déjà enregistrée');
  expect(fr.submitUncertain).toContain('Mes demandes');
});

test('INT01_submission refused by the server keeps its specific message', () => {
  expect(submitFailureMessage(new ApiError(404, 'EQUIPMENT_NOT_FOUND'))).toBe(fr.requestEquipmentNotFound);
});

test('INT01_submission answered by a gateway failure warns that the request may be recorded', () => {
  expect(submitFailureMessage(new ApiError(502))).toBe(fr.submitUncertain);
});

test('INT01_pending submission freezes the form controls and submit button', () => {
  const html = renderToStaticMarkup(<RequestForm machines={[machine]} busy onSubmit={() => undefined} onCancel={() => undefined} />);
  for (const name of ['equipmentId', 'symptom', 'severity']) {
    expect(html.match(new RegExp(`<(input|select)[^>]*name="${name}"[^>]*>`))?.[0]).toContain('disabled=""');
  }
  expect(html).toContain('<fieldset disabled="">');
  expect(html).toContain('<button type="submit" disabled="">');
});

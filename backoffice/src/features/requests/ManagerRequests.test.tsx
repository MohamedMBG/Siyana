import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test, vi } from 'vitest';
import { fr } from '../../app/fr';
import { AccountChanged, ApiError, type InterventionRequest } from '../../shared/api';
import { readReason } from '../../shared/ui';
import { DecisionForm, acceptanceChoice, decideOrReload, decisionFailure } from './ManagerRequests';
import { RequestDetail } from './Requests';

const submitted: InterventionRequest = {
  id: '9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', siteId: '0d8f1c2b-3a4e-4f5a-9b6c-7d8e9f0a1b2c',
  equipmentId: 'e80ab88f-77d7-468d-a7a0-238a162b7084', symptom: 'Fuite fictive', severity: 'HIGH',
  machineStopped: false, stoppedAt: null, status: 'SUBMITTED', requestedBy: '3f9a1c2e-7b4d-4e8f-9a6b-1c2d3e4f5a6b',
  requestedAt: '2026-12-25T09:05:00Z', decidedBy: null, decidedAt: null, decisionReason: null, version: 0,
};

test.each(['', '   ', 'a'.repeat(1001), 'Ligne\nsuivante', 'a\u0000b'])('INT02_invalid reason %j is rejected', (value) => {
  expect(readReason(value)).toBeNull();
});
test('INT02_decision reason is trimmed and counted in Unicode characters', () => {
  expect(readReason('  Motif fictif  ')).toBe('Motif fictif');
  expect(readReason('é'.repeat(1000))).toBe('é'.repeat(1000));
});
test.each([400, 403, 404, 409, 500])('INT02_decision failure %s has a safe message', (status) => {
  const messages: Record<number, string> = {
    400: fr.decisionInvalid, 403: fr.managerForbidden, 404: fr.decisionNotFound,
    409: fr.decisionConflict, 500: fr.decisionUncertain,
  };
  expect(decisionFailure(new ApiError(status))).toBe(messages[status]);
});
test.each([
  ['the list is read again', () => Promise.resolve(), fr.decisionConflict],
  ['the network fails', () => Promise.reject(new TypeError('fetch failed')), fr.decisionNotReloaded],
  ['the server fails', () => Promise.reject(new ApiError(500)), fr.decisionNotReloaded],
])('INT02_a request already decided is never reported as uncertain when %s', async (_, reload, message) => {
  expect(await decideOrReload(() => Promise.reject(new ApiError(409)), reload)).toBe(message);
});
test('INT02_only a conflict reloads the list and a withdrawn access is left to the page', async () => {
  const reload = vi.fn(() => Promise.reject(new ApiError(403)));
  expect(await decideOrReload(() => Promise.resolve(), reload)).toBeUndefined();
  await expect(decideOrReload(() => Promise.reject(new ApiError(404)), reload)).rejects.toMatchObject({ status: 404 });
  expect(reload).not.toHaveBeenCalled();
  await expect(decideOrReload(() => Promise.reject(new ApiError(409)), reload)).rejects.toMatchObject({ status: 403 });
});
test('INT02_an account changed during the reload is left to the app', async () => {
  const reload = () => Promise.reject(new AccountChanged());
  await expect(decideOrReload(() => Promise.reject(new ApiError(409)), reload)).rejects.toBeInstanceOf(AccountChanged);
});
test('INT02_form requires explicit choice and reason without a default decision', () => {
  const html = renderToStaticMarkup(<DecisionForm request={submitted} busy={false} onDecide={() => undefined} />);
  expect(html.match(/<input[^>]*name="reason"[^>]*>/)?.[0]).toContain('required=""');
  expect(html).toContain(`>${fr.acceptRequest}</button>`);
  expect(html).toContain(`>${fr.rejectRequest}</button>`);
  expect(html).not.toContain('type="submit"');
});
test('INT02_manager sees the author and reason of every decided request', () => {
  const decided: InterventionRequest = { ...submitted, status: 'REJECTED', decidedBy: submitted.requestedBy,
    decidedAt: '2026-12-25T10:00:00Z', decisionReason: 'Doublon fictif', version: 1 };
  const html = renderToStaticMarkup(<RequestDetail item={decided} machines={[]} />);
  expect(html).toContain(fr.requestedBy);
  expect(html).toContain('Doublon fictif');
});

test('PAN01_a stopped request requires an explicit choice and an explanation for a corrected start', () => {
  const stopped = { ...submitted, machineStopped: true, stoppedAt: '2026-08-09T09:00:00Z' };
  expect(acceptanceChoice(stopped, '', '', '', [])).toBeUndefined();
  expect(acceptanceChoice(stopped, 'new', '', '', [])).toEqual({ startedAt: stopped.stoppedAt });
  expect(acceptanceChoice(stopped, 'new', '2026-08-09T09:30', '', [])).toBeUndefined();
  expect(acceptanceChoice(stopped, 'new', '2026-08-09T09:30', ' Heure vérifiée ', [])).toEqual({
    startedAt: '2026-08-09T08:30:00.000Z', startReason: 'Heure vérifiée',
  });
  expect(acceptanceChoice(submitted, '', '', '', [])).toEqual({});
  expect(acceptanceChoice(submitted, 'new', '', '', [])).toBeUndefined();
});

test('PAN01_only a stopped request explains that accepting needs an episode', () => {
  const form = (machineStopped: boolean) => renderToStaticMarkup(
    <DecisionForm request={{ ...submitted, machineStopped, stoppedAt: machineStopped ? submitted.requestedAt : null }} busy={false} onDecide={() => undefined} />);
  expect(form(true)).toContain(fr.failureEpisodeRule);
  expect(form(false)).not.toContain(fr.failureEpisodeRule);
});

test('PAN01_the open-episode conflict preserves the form instead of reloading the requests', async () => {
  const reload = vi.fn();
  const conflict = new ApiError(409, 'FAILURE_EPISODE_ALREADY_OPEN');
  expect(await decideOrReload(() => Promise.reject(conflict), reload)).toBe(fr.failureEpisodeAlreadyOpen);
  expect(reload).not.toHaveBeenCalled();
});

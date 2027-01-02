import { renderToStaticMarkup } from 'react-dom/server';
import { afterEach, expect, test, vi } from 'vitest';
import { fr } from '../../app/fr';
import {
  AccountChanged, ApiError, createPlan, deactivatePlan, editPlan, listPlans, type PlanDetail, type PlanSummary, type Session,
} from '../../shared/api';
import { PlanForm, readRule } from './PlanForm';
import { changeOrReload, InactivePlan, planFailure, PlanTable } from './PreventivePlans';

const summary: PlanSummary = {
  id: '9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', siteId: '0d8f1c2b-3a4e-4f5a-9b6c-7d8e9f0a1b2c',
  equipmentId: 'e80ab88f-77d7-468d-a7a0-238a162b7084', frequencyDays: 30, anchorDate: '2027-01-15', active: true,
  version: 2, createdAt: '2027-01-02T09:00:00Z', updatedAt: '2027-01-02T09:00:00Z',
};
const plan: PlanDetail = { ...summary, checklist: ['Contrôler <l’huile>', 'Serrer'] };
const machine = { id: plan.equipmentId, siteId: plan.siteId, lineId: plan.id, code: 'PR-01', name: 'Presse fictive' };
const session: Session = { accessToken: 'access-x-1', accountId: '3f9a1c2e-7b4d-4e8f-9a6b-1c2d3e4f5a6b', passwordChangeRequired: false };
const ignore = () => undefined;

afterEach(() => { vi.unstubAllGlobals(); });

function rule(fields: Record<string, string>) {
  const data = new FormData();
  for (const [name, value] of Object.entries({ frequencyDays: '30', anchorDate: '2027-01-15', checklist: '', ...fields })) data.set(name, value);
  return readRule(data);
}

test('PRE01_the checklist keeps the order of its lines without blank ones', () => {
  expect(rule({ checklist: '  Contrôler\r\n\n Serrer \n' }))
    .toEqual({ frequencyDays: 30, anchorDate: '2027-01-15', checklist: ['Contrôler', 'Serrer'] });
  expect(rule({ checklist: '😀'.repeat(160) })).toMatchObject({ checklist: ['😀'.repeat(160)] });
});

test.each([
  ['frequencyDays', ''], ['frequencyDays', '0'], ['frequencyDays', '1.5'], ['frequencyDays', '2147483648'],
  ['anchorDate', ''], ['anchorDate', '0000-01-01'], ['anchorDate', '12027-01-01'],
  ['checklist', 'a'.repeat(161)], ['checklist', 'a\tb'], ['checklist', 'a\n'.repeat(101)],
])('PRE01_%s refuses %j before any request', (field, value) => {
  expect(rule({ [field]: value })).toMatchObject({ field });
});

test.each([
  [new ApiError(403, 'ACCESS_DENIED'), fr.plansForbidden],
  [new ApiError(404, 'EQUIPMENT_NOT_FOUND'), fr.planEquipmentNotFound],
  [new ApiError(404, 'PREVENTIVE_PLAN_NOT_FOUND'), fr.planNotFound],
  [new ApiError(409, 'PREVENTIVE_PLAN_PENDING_DATES'), fr.planPendingDates],
  [new ApiError(409, 'VERSION_CONFLICT'), fr.planConflict],
  [new ApiError(400), fr.planInvalid],
  [new TypeError('fetch failed'), fr.planUncertain],
])('PRE01_failure %s is explained', (failure, message) => {
  expect(planFailure(failure)).toBe(message);
});

test('PRE01_a stale change shows the current plan and is not sent again', async () => {
  const change = vi.fn(() => Promise.reject(new ApiError(409, 'VERSION_CONFLICT')));
  expect(await changeOrReload(change, async () => plan)).toEqual({ reloaded: plan, message: fr.planConflict });
  expect(change).toHaveBeenCalledOnce();
  expect(await changeOrReload(change, () => Promise.reject(new TypeError('fetch failed')))).toEqual({ message: fr.planNotReloaded });
  await expect(changeOrReload(change, () => Promise.reject(new AccountChanged()))).rejects.toBeInstanceOf(AccountChanged);
});

test('PRE01_only a new plan chooses its machine and the edited one keeps its values', () => {
  const form = (edited?: PlanDetail) => renderToStaticMarkup(
    <PlanForm plan={edited} machines={[machine]} busy={false} invalid="anchorDate" onSubmit={ignore} onCancel={ignore} />);
  expect(form()).toContain('name="equipmentId"');
  expect(form(plan)).not.toContain('name="equipmentId"');
  expect(form(plan)).toContain('value="2027-01-15"');
  expect(form(plan)).toContain('Contrôler &lt;l’huile&gt;\nSerrer</textarea>');
  expect(form(plan)).toContain('aria-invalid="true" aria-describedby="anchor-rule form-error"');
});

test('PRE01_the list names the machine, the rule and the state, and a deactivated plan stays readable', () => {
  const html = renderToStaticMarkup(
    <PlanTable items={[summary, { ...summary, id: machine.siteId, active: false }]} machines={[machine]} busy={false} onOpen={ignore} />);
  for (const text of ['PR-01 — Presse fictive', 'Tous les 30 jours', '15/01/2027', fr.planActive, fr.planInactive]) expect(html).toContain(text);
  expect(renderToStaticMarkup(<InactivePlan plan={{ ...plan, active: false }} />)).toContain('<li>Serrer</li>');
});

test('PRE01_the list reads every page and refuses a cursor that does not advance', async () => {
  const second: PlanSummary = { ...summary, id: 'ab8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d' };
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json({ items: [summary], nextAfter: summary.id }))
    .mockResolvedValueOnce(Response.json({ items: [second], nextAfter: null }));
  vi.stubGlobal('fetch', fetcher);
  expect(await listPlans(session, ignore)).toEqual([summary, second]);
  expect(fetcher.mock.calls.map(([path]) => path)).toEqual([
    '/api/v1/preventive-plans?limit=100', `/api/v1/preventive-plans?limit=100&after=${summary.id}`]);

  vi.stubGlobal('fetch', vi.fn(async () => Response.json({ items: [summary], nextAfter: summary.id })));
  await expect(listPlans(session, ignore)).rejects.toThrow('Invalid preventive plan page');
});

test('PRE01_changes carry the version and refuse an answer about another state', async () => {
  const fetcher = vi.fn<(path: string, init: RequestInit) => Promise<Response>>(async () => Response.json(plan));
  vi.stubGlobal('fetch', fetcher);
  const input = { frequencyDays: 30, anchorDate: '2027-01-15', checklist: [] };
  const edit = { version: 1, ...input };
  expect(await editPlan(session, ignore, plan.id, edit)).toEqual(plan);
  expect(fetcher.mock.calls[0]).toMatchObject([`/api/v1/preventive-plans/${plan.id}`, { method: 'PUT', body: JSON.stringify(edit) }]);
  await expect(deactivatePlan(session, ignore, plan.id, 2)).rejects.toThrow('Invalid preventive plan response');
  expect(fetcher.mock.calls[1]).toMatchObject([`/api/v1/preventive-plans/${plan.id}/deactivate`, { body: '{"version":2}' }]);

  vi.stubGlobal('fetch', vi.fn(async () => Response.json(plan, { status: 201 })));
  expect(await createPlan(session, ignore, { equipmentId: plan.equipmentId, ...input })).toEqual(plan);
  await expect(createPlan(session, ignore, { equipmentId: plan.siteId, ...input })).rejects.toThrow('Invalid preventive plan response');
});

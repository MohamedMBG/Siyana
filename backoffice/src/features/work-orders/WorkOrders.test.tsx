import { renderToStaticMarkup } from 'react-dom/server';
import { afterEach, expect, test, vi } from 'vitest';
import { fr } from '../../app/fr';
import {
  AccountChanged, ApiError, assignWorkOrder, WorkOrderStatus, type InterventionRequest, type Session, type WorkOrder,
} from '../../shared/api';
import type { Call } from '../../shared/section';
import { EndForm, PlanningForm, readPlanning, readWorkOrder, WorkOrderForm } from './WorkOrderForms';
import { changeOrReload, WorkOrderDetail, workOrderFailure, WorkOrderTable } from './WorkOrders';

afterEach(() => {
  vi.unstubAllGlobals();
});

const machine = {
  id: 'e80ab88f-77d7-468d-a7a0-238a162b7084', siteId: '0d8f1c2b-3a4e-4f5a-9b6c-7d8e9f0a1b2c',
  lineId: '1d8f1c2b-3a4e-4f5a-9b6c-7d8e9f0a1b2c', code: 'PR-12', name: 'Presse fictive',
};
const technician = { id: '3f9a1c2e-7b4d-4e8f-9a6b-1c2d3e4f5a6b', email: 'technicien@example.invalid' };
const accepted: InterventionRequest = {
  id: '9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', siteId: machine.siteId, equipmentId: machine.id, symptom: 'Fuite fictive',
  severity: 'HIGH', machineStopped: false, stoppedAt: null, status: 'ACCEPTED', requestedBy: technician.id,
  requestedAt: '2026-12-25T09:05:00Z', decidedBy: technician.id, decidedAt: '2026-12-25T10:00:00Z',
  decisionReason: 'Motif fictif', version: 1,
};
const order: WorkOrder = {
  id: '5a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', siteId: machine.siteId, equipmentId: machine.id, requestId: null,
  kind: 'CORRECTIVE', priority: 'HIGH', dueAt: '2026-07-15T09:00:00Z', status: 'NEW', assigneeId: null, plannedAt: null,
  version: 3, createdBy: technician.id, createdAt: '2026-12-25T11:00:00Z',
};

function form(fields: Record<string, string>) {
  const data = new FormData();
  for (const [name, value] of Object.entries(fields)) data.set(name, value);
  return data;
}
const complete = { equipmentId: machine.id, kind: 'PREVENTIVE', priority: 'LOW', dueAt: '2026-07-15T10:00' };

test('INT03_an order without a request keeps the chosen kind and sends its due date in UTC', () => {
  expect(readWorkOrder(form(complete), [accepted])).toEqual({ ...complete, dueAt: '2026-07-15T09:00:00.000Z' });
});
test('INT03_an order from an accepted request is corrective and concerns its machine', () => {
  expect(readWorkOrder(form({ requestId: accepted.id, priority: 'HIGH', dueAt: '2026-07-15T10:00' }), [accepted])).toEqual({
    equipmentId: machine.id, kind: 'CORRECTIVE', priority: 'HIGH', dueAt: '2026-07-15T09:00:00.000Z', requestId: accepted.id,
  });
});
test.each([
  ['equipmentId', '', fr.missingEquipment], ['kind', 'OTHER', fr.missingKind], ['priority', '', fr.missingPriority],
  ['dueAt', '2027-02-31T10:00', fr.missingDueAt],
])('INT03_an invalid %s is refused before sending', (field, value, message) => {
  expect(readWorkOrder(form({ ...complete, [field]: value }), [])).toEqual({ field, message });
});
test('INT04_planning carries the version it was decided on', () => {
  expect(readPlanning(form({ technicianId: technician.id, plannedAt: '2026-07-14T08:30' }), 3))
    .toEqual({ technicianId: technician.id, plannedAt: '2026-07-14T07:30:00.000Z', version: 3 });
  expect(readPlanning(form({ plannedAt: '2026-07-14T08:30' }), 3)).toEqual({ field: 'technicianId', message: fr.missingTechnician });
  expect(readPlanning(form({ technicianId: technician.id }), 3)).toEqual({ field: 'plannedAt', message: fr.missingPlannedAt });
});
test.each([
  [403, 'ACCESS_DENIED', fr.workOrdersForbidden], [404, 'TECHNICIAN_NOT_FOUND', fr.technicianUnavailable],
  [404, 'EQUIPMENT_NOT_FOUND', fr.workOrderSourceChanged], [409, 'REQUEST_NOT_ACCEPTED', fr.workOrderSourceChanged],
  [404, 'WORK_ORDER_NOT_FOUND', fr.workOrderNotFound], [409, 'VERSION_CONFLICT', fr.workOrderConflict],
  [400, 'INVALID_REQUEST', fr.workOrderInvalid], [500, undefined, fr.workOrderUncertain],
])('INT04_failure %s %s has its own message', (status, code, message) => {
  expect(workOrderFailure(new ApiError(status, code))).toBe(message);
});
test('INT03_the form offers accepted requests and their machine', () => {
  const html = renderToStaticMarkup(
    <WorkOrderForm machines={[machine]} accepted={[accepted]} busy={false} onSubmit={() => undefined} onCancel={() => undefined} />,
  );
  expect(html).toContain('PR-12 — Presse fictive · Fuite fictive');
  expect(html).toContain(fr.noSourceRequest);
});
test('INT04_every order of the list can be opened by a distinct button', () => {
  const other = { ...order, id: accepted.id, kind: 'PREVENTIVE' } as const;
  const html = renderToStaticMarkup(
    <WorkOrderTable items={[order, other]} machines={[machine]} busy={false} onOpen={() => undefined} />,
  );
  for (const kind of ['Correctif', 'Préventif']) expect(html).toContain(`aria-label="${fr.open} : PR-12 — Presse fictive, ${kind}, 15/07/2026 10:00"`);
});
test.each(WorkOrderStatus)('INT05_an order in state %s offers only the commands the server allows', (status) => {
  const current: WorkOrder = { ...order, status, ...(status === 'NEW' ? {} : { assigneeId: technician.id, plannedAt: '2027-01-14T07:30:00Z' }) };
  const planning = renderToStaticMarkup(
    <PlanningForm order={current} technicians={[technician]} busy={false} onSubmit={() => undefined} />,
  );
  const ending = renderToStaticMarkup(<EndForm status={status} busy={false} onEnd={() => undefined} />);
  expect(planning.includes('<form')).toBe(status === 'NEW' || status === 'PLANNED');
  expect(ending.includes(`>${fr.cancelWorkOrder}</button>`)).toBe(status === 'NEW' || status === 'PLANNED');
  expect(ending.includes(`>${fr.interruptWorkOrder}</button>`)).toBe(status === 'IN_PROGRESS' || status === 'WAITING_PART');
  expect(/<input[^>]*required=""[^>]*name="reason"/.test(ending)).toBe(status !== 'CANCELLED');
  const detail = renderToStaticMarkup(<WorkOrderDetail order={current} technicians={[technician]} />);
  expect(detail).toContain(`<dd>${fr.workOrderStatusLabels[status]}</dd>`);
  expect(detail).toContain(`<dd>${status === 'NEW' ? fr.notAssigned : technician.email}</dd>`);
});
test('INT04_the planning form starts from the current planning, or says there is no technician', () => {
  const render = (current: WorkOrder, technicians: (typeof technician)[]) => renderToStaticMarkup(
    <PlanningForm order={current} technicians={technicians} busy={false} onSubmit={() => undefined} />,
  );
  expect(render(order, [technician])).toContain(technician.email);
  expect(render(order, [])).toContain(fr.noTechnicians);
  const planned = render({ ...order, status: 'PLANNED', assigneeId: technician.id, plannedAt: '2026-07-14T07:30:00Z' }, [technician]);
  expect(planned).toContain(`<option value="${technician.id}" selected="">`);
  expect(planned).toContain('value="2026-07-14T08:30"');
});

const session: Session = { accessToken: 'access-x-1', accountId: technician.id, passwordChangeRequired: false };
const call: Call = (operation) => operation(session, () => undefined);
const assignment = { technicianId: technician.id, plannedAt: '2027-01-14T07:30:00.000Z', version: 3 };
const assign = () => call((current, keep) => assignWorkOrder(current, keep, order.id, assignment));

test.each([
  [409, 'VERSION_CONFLICT', fr.workOrderConflict], [409, 'TRANSITION_NOT_ALLOWED', fr.workOrderConflict],
  [404, 'TECHNICIAN_NOT_FOUND', fr.technicianUnavailable],
])('INT04_a command refused with %s %s is explained and reloads the order without sending it again', async (status, code, message) => {
  const current = { ...order, version: 4 };
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json({ code }, { status }))
    .mockResolvedValueOnce(Response.json(current))
    .mockResolvedValueOnce(Response.json([technician]));
  vi.stubGlobal('fetch', fetcher);
  expect(await changeOrReload(call, order.id, assign)).toEqual({ reloaded: { order: current, technicians: [technician] }, message });
  expect(fetcher.mock.calls.map(([, init]) => init.method)).toEqual(['PUT', 'GET', 'GET']);
});
test('INT04_no technician is preselected when the assigned one is no longer offered', () => {
  const html = renderToStaticMarkup(
    <PlanningForm order={{ ...order, status: 'PLANNED', assigneeId: machine.id, plannedAt: order.dueAt }}
      technicians={[technician]} busy={false} onSubmit={() => undefined} />,
  );
  expect(html.match(/<option[^>]*selected=""[^>]*>/g)).toEqual(['<option value="" disabled="" selected="">']);
});
test.each([
  ['the network fails', () => Promise.reject(new TypeError('fetch failed'))],
  ['the server fails', () => Promise.resolve(Response.json({}, { status: 500 }))],
])('INT04_a refused command is never reported as uncertain when %s during the reload', async (_, reload) => {
  const fetcher = vi.fn().mockResolvedValueOnce(Response.json({ code: 'VERSION_CONFLICT' }, { status: 409 })).mockImplementation(reload);
  vi.stubGlobal('fetch', fetcher);
  expect(await changeOrReload(call, order.id, assign)).toEqual({ message: fr.workOrderNotReloaded });
});
test('INT04_an order withdrawn during the reload is left to the page', async () => {
  vi.stubGlobal('fetch', vi.fn()
    .mockResolvedValueOnce(Response.json({ code: 'VERSION_CONFLICT' }, { status: 409 }))
    .mockResolvedValueOnce(Response.json({ code: 'WORK_ORDER_NOT_FOUND' }, { status: 404 })));
  await expect(changeOrReload(call, order.id, assign)).rejects.toMatchObject({ status: 404 });
});
test('INT04_an account changed during the reload is left to the app', async () => {
  const changed: Call = () => Promise.reject(new AccountChanged());
  await expect(changeOrReload(changed, order.id, () => Promise.reject(new ApiError(409, 'VERSION_CONFLICT')))).rejects.toBeInstanceOf(AccountChanged);
});
test('INT04_any other failure is left to the page without a reload', async () => {
  const fetcher = vi.fn(async () => Response.json({ code: 'WORK_ORDER_NOT_FOUND' }, { status: 404 }));
  vi.stubGlobal('fetch', fetcher);
  await expect(changeOrReload(call, order.id, assign)).rejects.toMatchObject({ code: 'WORK_ORDER_NOT_FOUND' });
  expect(fetcher).toHaveBeenCalledTimes(1);
});

import { renderToStaticMarkup } from 'react-dom/server';
import { expect, test } from 'vitest';
import { fr } from '../../app/fr';
import { ApiError, type InterventionRequest, type WorkOrder } from '../../shared/api';
import { readWorkOrder, WorkOrderForm } from './WorkOrderForms';
import { workOrderFailure, WorkOrderTable } from './WorkOrders';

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
test.each([
  [403, 'ACCESS_DENIED', fr.workOrdersForbidden],
  [404, 'EQUIPMENT_NOT_FOUND', fr.workOrderSourceChanged], [409, 'REQUEST_NOT_ACCEPTED', fr.workOrderSourceChanged],
  [400, 'INVALID_REQUEST', fr.workOrderInvalid], [500, undefined, fr.workOrderUncertain],
])('INT03_failure %s %s has its own message', (status, code, message) => {
  expect(workOrderFailure(new ApiError(status, code))).toBe(message);
});
test('INT03_the form offers accepted requests and their machine', () => {
  const html = renderToStaticMarkup(
    <WorkOrderForm machines={[machine]} accepted={[accepted]} busy={false} onSubmit={() => undefined} onCancel={() => undefined} />,
  );
  expect(html).toContain('PR-12 — Presse fictive · Fuite fictive');
  expect(html).toContain(fr.noSourceRequest);
});
test('INT03_every order of the list shows its machine, kind, state and due date', () => {
  const html = renderToStaticMarkup(<WorkOrderTable items={[order]} machines={[machine]} />);
  for (const text of ['PR-12 — Presse fictive', 'Correctif', fr.notAssigned, 'Haute', 'Nouveau', fr.notPlanned, '15/07/2026 10:00']) {
    expect(html).toContain(text);
  }
  expect(renderToStaticMarkup(<WorkOrderTable items={[]} machines={[machine]} />)).toContain(fr.emptyWorkOrders);
});

import { afterEach, expect, test, vi } from 'vitest';
import {
  AccountChanged, ApiError, changePassword, closeSession, listMachines, listMyInterventionRequests,
  assignWorkOrder, createWorkOrder, decideInterventionRequest, endWorkOrder, getWorkOrder, listAssignableTechnicians, listInterventionRequests,
  listWorkOrders, type WorkOrderInput,
  login, passwordChangeRequired, refresh, submitInterventionRequest, unauthorized,
} from './api';

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

const machine = {
  id: 'e80ab88f-77d7-468d-a7a0-238a162b7084', siteId: '0d8f1c2b-3a4e-4f5a-9b6c-7d8e9f0a1b2c',
  lineId: '5b6c7d8e-9f0a-4b1c-8d2e-3f4a5b6c7d8e', code: 'PMP-01', name: 'Pompe de démonstration',
};
const accountX = '3f9a1c2e-7b4d-4e8f-9a6b-1c2d3e4f5a6b';
const accountY = '8c7b6a5d-4e3f-4a1b-8c9d-0e1f2a3b4c5d';
const sessionX = { accessToken: 'access-x-1', accountId: accountX, passwordChangeRequired: false };
const sessionXRenewed = { accessToken: 'access-x-2', accountId: accountX, passwordChangeRequired: false };
const sessionY = { accessToken: 'access-y-1', accountId: accountY, passwordChangeRequired: false };
const temporaryX = { ...sessionX, passwordChangeRequired: true };
const temporaryXRenewed = { ...sessionXRenewed, passwordChangeRequired: true };
const change = { currentPassword: 'fictional-temporary', newPassword: 'fictional-new-value' };
const ignore = () => undefined;

function paths(fetcher: ReturnType<typeof vi.fn>) {
  return fetcher.mock.calls.map(([path]) => path);
}

test('SOC01_web uses the server cookie and keeps bearer traffic separate', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json(sessionX))
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(Response.json([machine]))
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal('fetch', fetcher);

  expect(await login('tester@example.test', 'fictional-value')).toEqual(sessionX);
  const renewed = await refresh();
  expect(renewed).toEqual(sessionXRenewed);
  expect(await listMachines(renewed, ignore)).toEqual([machine]);
  await closeSession(renewed);
  expect(fetcher).toHaveBeenNthCalledWith(1, '/api/v1/auth/login', expect.objectContaining({
    method: 'POST',
    redirect: 'error',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web', 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: 'tester@example.test', password: 'fictional-value' }),
  }));
  expect(fetcher).toHaveBeenNthCalledWith(2, '/api/v1/auth/refresh', expect.objectContaining({
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web' },
  }));
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/machines', expect.objectContaining({
    method: 'GET',
    credentials: 'omit',
    headers: { Authorization: 'Bearer access-x-2' },
  }));
  expect(fetcher).toHaveBeenNthCalledWith(5, '/api/v1/auth/logout', expect.objectContaining({
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'X-Siyana-Client': 'web' },
  }));
});

test('SOC01_expired session preserves the 401 response for UI recovery', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 401 })));
  await expect(refresh()).rejects.toSatisfy(unauthorized);
});

test.each([
  {},
  { accessToken: ' ', accountId: accountX },
  { accessToken: 42, accountId: accountX },
  { accessToken: 'access-x-1' },
  { accessToken: 'access-x-1', accountId: 'invalid-uuid' },
  { accessToken: 'access-x-1', accountId: accountX },
  { accessToken: 'access-x-1', accountId: accountX, passwordChangeRequired: 'false' },
])(
  'SOC01_rejects malformed session data %j before any equipment request',
  async (body) => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json(body)));
    await expect(login('member@example.invalid', 'fictional-value')).rejects.toThrow();
    await expect(refresh()).rejects.toThrow();
  },
);

test.each([null, { ...machine, id: 'invalid-uuid' }])(
  'SOC01_rejects equipment list containing %j instead of rendering partial results',
  async (invalid) => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json([machine, invalid])));
    await expect(listMachines(sessionX, ignore)).rejects.toThrow();
  },
);

test('SOC01_logout requires confirmation from the session endpoint', async () => {
  vi.stubGlobal('fetch', vi.fn()
    .mockResolvedValueOnce(Response.json(sessionX))
    .mockResolvedValueOnce(new Response('<html></html>')));
  await expect(closeSession(sessionX)).rejects.toThrow();
});

test('SOC01_equipment refused after another tab renewed is loaded once more with a renewed token', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(Response.json([machine]));
  vi.stubGlobal('fetch', fetcher);
  const keep = vi.fn();

  expect(await listMachines(sessionX, keep)).toEqual([machine]);
  expect(keep).toHaveBeenCalledWith(sessionXRenewed);
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/machines', expect.objectContaining({
    headers: { Authorization: 'Bearer access-x-2' },
  }));
});

test('SOC01_renewed session is kept when the reload of the list fails', async () => {
  vi.stubGlobal('fetch', vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(new Response(null, { status: 503 })));
  const keep = vi.fn();

  await expect(listMachines(sessionX, keep)).rejects.toMatchObject({ status: 503 });
  expect(keep).toHaveBeenCalledWith(sessionXRenewed);
});

test('SOC01_equipment is not loaded with a renewal for another account', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json(sessionY));
  vi.stubGlobal('fetch', fetcher);
  const keep = vi.fn();

  await expect(listMachines(sessionX, keep)).rejects.toBeInstanceOf(AccountChanged);
  expect(keep).not.toHaveBeenCalled();
  expect(fetcher).toHaveBeenCalledTimes(2);
});

test('SOC01_renewal of another tab waits until this tab has reloaded its list', async () => {
  let otherTab: Promise<unknown> = Promise.resolve();
  const fetcher = vi.fn(async (path: string) => {
    if (path === '/api/v1/machines') {
      return fetcher.mock.calls.length === 1 ? new Response(null, { status: 401 }) : Response.json([machine]);
    }
    if (fetcher.mock.calls.length === 2) otherTab = refresh();
    return Response.json(sessionXRenewed);
  });
  vi.stubGlobal('fetch', fetcher);

  expect(await listMachines(sessionX, ignore)).toEqual([machine]);
  await otherTab;
  expect(paths(fetcher)).toEqual([
    '/api/v1/machines', '/api/v1/auth/refresh', '/api/v1/machines', '/api/v1/auth/refresh',
  ]);
});

test('SOC01_sign-out revokes the session of the cookie when it belongs to the same account', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal('fetch', fetcher);

  await closeSession(sessionX);
  expect(paths(fetcher)).toEqual(['/api/v1/auth/refresh', '/api/v1/auth/logout']);
});

test('SOC01_sign-out never revokes the session of another account', async () => {
  const fetcher = vi.fn(async () => Response.json(sessionY));
  vi.stubGlobal('fetch', fetcher);

  await expect(closeSession(sessionX)).rejects.toBeInstanceOf(AccountChanged);
  expect(paths(fetcher)).toEqual(['/api/v1/auth/refresh']);
});

test('SOC01_sign-in in another tab waits until this tab has signed out', async () => {
  const fetcher = vi.fn(async (path: string) => {
    if (path === '/api/v1/auth/logout') return new Response(null, { status: 204 });
    return Response.json(path === '/api/v1/auth/login' ? sessionY : sessionX);
  });
  vi.stubGlobal('fetch', fetcher);

  const signOut = closeSession(sessionX);
  const otherTab = login('other@example.invalid', 'fictional-value');
  await Promise.all([signOut, otherTab]);
  expect(paths(fetcher)).toEqual(['/api/v1/auth/refresh', '/api/v1/auth/logout', '/api/v1/auth/login']);
});

function stalled(_path: string, init: RequestInit) {
  return new Promise<Response>((_resolve, reject) => {
    init.signal?.addEventListener('abort', () => reject(init.signal?.reason));
  });
}

test('SOC01_stalled session request fails after 15 seconds and releases the other tabs', async () => {
  vi.useFakeTimers();
  const fetcher = vi.fn()
    .mockImplementationOnce(stalled)
    .mockResolvedValueOnce(Response.json(sessionY));
  vi.stubGlobal('fetch', fetcher);

  const signOut = closeSession(sessionX);
  const signOutFailed = expect(signOut).rejects.toThrow();
  const otherTab = login('other@example.invalid', 'fictional-value');
  await vi.advanceTimersByTimeAsync(14_999);
  expect(paths(fetcher)).toEqual(['/api/v1/auth/refresh']);
  await vi.advanceTimersByTimeAsync(1);
  await signOutFailed;
  expect(await otherTab).toEqual(sessionY);
  expect(paths(fetcher)).toEqual(['/api/v1/auth/refresh', '/api/v1/auth/login']);
});

test('SOC01_sign-out of an already ended session needs no logout call', async () => {
  const fetcher = vi.fn(async () => new Response(null, { status: 401 }));
  vi.stubGlobal('fetch', fetcher);

  await closeSession(sessionX);
  expect(fetcher).toHaveBeenCalledTimes(1);
});

test('SOC01_sign-out failure is reported when the session check cannot reach the server', async () => {
  const fetcher = vi.fn(async () => new Response(null, { status: 503 }));
  vi.stubGlobal('fetch', fetcher);

  await expect(closeSession(sessionX)).rejects.toMatchObject({ status: 503 });
  expect(fetcher).toHaveBeenCalledTimes(1);
});

function problem(status: number, code: string) {
  return Response.json({ code }, { status, headers: { 'Content-Type': 'application/problem+json' } });
}

test('SOC07_session with a temporary password carries the change requirement', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => Response.json({ ...temporaryX, refreshToken: 'ignored' })));

  expect(await login('member@example.invalid', 'fictional-temporary')).toEqual(temporaryX);
  expect(await refresh()).toEqual(temporaryX);
});

test('SOC07_protected call refused for a temporary password is reported without renewal', async () => {
  const fetcher = vi.fn(async () => problem(403, 'PASSWORD_CHANGE_REQUIRED'));
  vi.stubGlobal('fetch', fetcher);

  await expect(listMachines(sessionX, ignore)).rejects.toSatisfy(passwordChangeRequired);
  expect(paths(fetcher)).toEqual(['/api/v1/machines']);
});

test('SOC07_other refusals are not taken for a required password change', () => {
  expect(passwordChangeRequired(new ApiError(403, 'ACCESS_DENIED'))).toBe(false);
  expect(passwordChangeRequired(new ApiError(403))).toBe(false);
  expect(passwordChangeRequired(new ApiError(401, 'PASSWORD_CHANGE_REQUIRED'))).toBe(false);
});

test('SOC07_password change keeps the session: no new sign-in before the equipment list', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json(temporaryX))
    .mockResolvedValueOnce(new Response(null, { status: 204 }))
    .mockResolvedValueOnce(Response.json([machine]));
  vi.stubGlobal('fetch', fetcher);

  const current = await login('member@example.invalid', change.currentPassword);
  await changePassword(current, ignore, change);
  expect(await listMachines(current, ignore)).toEqual([machine]);
  expect(paths(fetcher)).toEqual(['/api/v1/auth/login', '/api/v1/auth/password', '/api/v1/machines']);
  expect(fetcher).toHaveBeenNthCalledWith(2, '/api/v1/auth/password', expect.objectContaining({
    method: 'POST',
    redirect: 'error',
    credentials: 'omit',
    headers: { Authorization: 'Bearer access-x-1', 'Content-Type': 'application/json' },
    body: JSON.stringify(change),
  }));
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/machines', expect.objectContaining({
    headers: { Authorization: 'Bearer access-x-1' },
  }));
});

test.each(['CURRENT_PASSWORD_INVALID', 'PASSWORD_POLICY'])(
  'SOC07_password change refused with %s keeps the problem code',
  async (code) => {
    const fetcher = vi.fn(async () => problem(400, code));
    vi.stubGlobal('fetch', fetcher);

    await expect(changePassword(temporaryX, ignore, change)).rejects.toMatchObject({ status: 400, code });
    expect(fetcher).toHaveBeenCalledTimes(1);
  },
);

test('SOC07_password change after the access token expired is sent again with a renewed token', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(problem(401, 'SESSION_REJECTED'))
    .mockResolvedValueOnce(Response.json(temporaryXRenewed))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal('fetch', fetcher);
  const keep = vi.fn();

  await changePassword(temporaryX, keep, change);
  expect(keep).toHaveBeenCalledWith(temporaryXRenewed);
  expect(paths(fetcher)).toEqual(['/api/v1/auth/password', '/api/v1/auth/refresh', '/api/v1/auth/password']);
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/auth/password', expect.objectContaining({
    headers: { Authorization: 'Bearer access-x-2', 'Content-Type': 'application/json' },
  }));
});

test('SOC07_password change in an expired session is refused as unauthorized after one renewal', async () => {
  const fetcher = vi.fn(async () => problem(401, 'SESSION_REJECTED'));
  vi.stubGlobal('fetch', fetcher);
  const keep = vi.fn();

  await expect(changePassword(temporaryX, keep, change)).rejects.toSatisfy(unauthorized);
  expect(keep).not.toHaveBeenCalled();
  expect(paths(fetcher)).toEqual(['/api/v1/auth/password', '/api/v1/auth/refresh']);
});

test('SOC07_throttled password change is reported as such', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => problem(429, 'LOGIN_THROTTLED')));

  await expect(changePassword(temporaryX, ignore, change)).rejects.toMatchObject({ status: 429 });
});

const input = {
  equipmentId: machine.id, symptom: 'Fuite au joint', severity: 'HIGH', machineStopped: true,
  stoppedAt: '2026-12-25T09:00:00.000Z',
} as const;
const submitted = {
  ...input, id: '9a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', siteId: machine.siteId, status: 'SUBMITTED',
  requestedBy: accountX, requestedAt: '2026-12-25T09:05:00Z', decidedBy: null, decidedAt: null,
  decisionReason: null, version: 0,
};

test('INT01_submission is posted with the bearer token and returns the created request', async () => {
  const fetcher = vi.fn().mockResolvedValueOnce(Response.json(submitted, { status: 201 }));
  vi.stubGlobal('fetch', fetcher);

  expect(await submitInterventionRequest(sessionX, ignore, input)).toEqual(submitted);
  expect(fetcher).toHaveBeenCalledWith('/api/v1/intervention-requests', expect.objectContaining({
    method: 'POST',
    credentials: 'omit',
    headers: { Authorization: 'Bearer access-x-1', 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  }));
});

test.each([['INVALID_REQUEST', 400], ['EQUIPMENT_NOT_FOUND', 404], ['ACCESS_DENIED', 403]])(
  'INT01_submission refused with %s keeps the problem code',
  async (code, status) => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json({ code }, { status })));
    await expect(submitInterventionRequest(sessionX, ignore, input)).rejects.toMatchObject({ status, code });
  },
);

test('INT01_submission after the access token expired is sent again with a renewed token', async () => {
  const fetcher = vi.fn()
    .mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json(sessionXRenewed))
    .mockResolvedValueOnce(Response.json(submitted, { status: 201 }));
  vi.stubGlobal('fetch', fetcher);
  const keep = vi.fn();

  expect(await submitInterventionRequest(sessionX, keep, input)).toEqual(submitted);
  expect(keep).toHaveBeenCalledWith(sessionXRenewed);
  expect(fetcher).toHaveBeenNthCalledWith(3, '/api/v1/intervention-requests', expect.objectContaining({
    headers: { Authorization: 'Bearer access-x-2', 'Content-Type': 'application/json' },
  }));
});

test('INT01_requester lists their requests with the decision and the machines of their sites', async () => {
  const rejected = {
    ...submitted, status: 'REJECTED', decidedBy: accountY, decidedAt: '2026-12-25T10:00:00Z',
    decisionReason: 'Doublon', version: 1,
  };
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json([rejected]))
    .mockResolvedValueOnce(Response.json([machine]));
  vi.stubGlobal('fetch', fetcher);

  expect(await listMyInterventionRequests(sessionX, ignore)).toEqual([rejected]);
  expect(await listMachines(sessionX, ignore)).toEqual([machine]);
  expect(paths(fetcher)).toEqual(['/api/v1/intervention-requests/mine', '/api/v1/machines']);
});

test.each([
  { ...submitted, status: 'CLOSED' },
  { ...submitted, severity: 'URGENT' },
  { ...submitted, decidedBy: 'invalid-uuid' },
  { ...submitted, requestedAt: 'yesterday' },
  { ...submitted, requestedAt: 'Dec 25 2026' },
  { ...submitted, requestedAt: '2026-12-25' },
  { ...submitted, requestedAt: '2026-12-25 09:05:00Z' },
  { ...submitted, requestedAt: '2026-12-25T09:05:00' },
  { ...submitted, requestedAt: '2026-12-25T09:05:00+01:00' },
  { ...submitted, requestedAt: '2026-12-25T09:05:00.1234567Z' },
  { ...submitted, requestedAt: '2026-13-25T09:05:00Z' },
  { ...submitted, stoppedAt: 'Dec 25 2026' },
  { ...submitted, status: 'REJECTED', decidedBy: accountY, decidedAt: '2026-12-25', decisionReason: 'Doublon', version: 1 },
  { ...submitted, version: -1 },
  { ...submitted, decisionReason: undefined },
])('INT01_rejects request list containing %j instead of rendering partial results', async (invalid) => {
  vi.stubGlobal('fetch', vi.fn(async () => Response.json([submitted, invalid])));
  await expect(listMyInterventionRequests(sessionX, ignore)).rejects.toThrow();
});

const accepted = { ...submitted, status: 'ACCEPTED', decidedBy: accountY, decidedAt: '2026-12-25T10:00:00Z', decisionReason: 'Vérification nécessaire', version: 1 };
test('INT02_manager lists submitted requests and sends only the reason to accept or reject', async () => {
  const rejected = { ...accepted, status: 'REJECTED' };
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json([submitted]))
    .mockResolvedValueOnce(Response.json(accepted))
    .mockResolvedValueOnce(Response.json(rejected));
  vi.stubGlobal('fetch', fetcher);
  expect(await listInterventionRequests(sessionX, ignore, 'SUBMITTED')).toEqual([submitted]);
  const reason = { reason: accepted.decisionReason };
  expect(await decideInterventionRequest(sessionX, ignore, submitted.id, 'accept', reason)).toEqual(accepted);
  expect(await decideInterventionRequest(sessionX, ignore, submitted.id, 'reject', reason)).toEqual(rejected);
  expect(paths(fetcher)).toEqual(['/api/v1/intervention-requests?status=SUBMITTED',
    `/api/v1/intervention-requests/${submitted.id}/accept`, `/api/v1/intervention-requests/${submitted.id}/reject`]);
  expect(fetcher).toHaveBeenNthCalledWith(2, expect.any(String), expect.objectContaining({
    method: 'POST', credentials: 'omit', headers: { Authorization: 'Bearer access-x-1', 'Content-Type': 'application/json' },
    body: JSON.stringify(reason),
  }));
});
test.each([403, 404, 409, 500])('INT02_decision refusal %s is not replayed', async (status) => {
  const fetcher = vi.fn(async () => Response.json({ code: 'REQUEST_ALREADY_DECIDED' }, { status }));
  vi.stubGlobal('fetch', fetcher);
  await expect(decideInterventionRequest(sessionX, ignore, submitted.id, 'accept', { reason: 'Fictional' })).rejects.toMatchObject({ status });
  expect(fetcher).toHaveBeenCalledTimes(1);
});
test('INT02_an invalid success or wrong request must not count as accepted', async () => {
  const fetcher = vi.fn().mockResolvedValueOnce(Response.json(submitted))
    .mockResolvedValueOnce(Response.json({ ...accepted, id: accountX }));
  vi.stubGlobal('fetch', fetcher);
  for (let i = 0; i < 2; i++) {
    await expect(decideInterventionRequest(sessionX, ignore, submitted.id, 'accept', { reason: 'Fictional' })).rejects.toThrow();
  }
  expect(fetcher).toHaveBeenCalledTimes(2);
});
test('INT02_pending list rejects decided records rather than displaying action controls', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => Response.json([submitted, accepted])));
  await expect(listInterventionRequests(sessionX, ignore, 'SUBMITTED')).rejects.toThrow();
});
test('INT02_expired session renews once then sends the same decision', async () => {
  const fetcher = vi.fn().mockResolvedValueOnce(new Response(null, { status: 401 }))
    .mockResolvedValueOnce(Response.json(sessionXRenewed)).mockResolvedValueOnce(Response.json(accepted));
  vi.stubGlobal('fetch', fetcher);
  const keep = vi.fn();
  const reason = { reason: accepted.decisionReason };
  expect(await decideInterventionRequest(sessionX, keep, submitted.id, 'accept', reason)).toEqual(accepted);
  expect(keep).toHaveBeenCalledWith(sessionXRenewed);
  expect(fetcher).toHaveBeenNthCalledWith(3, expect.any(String), expect.objectContaining({
    headers: { Authorization: 'Bearer access-x-2', 'Content-Type': 'application/json' }, body: JSON.stringify(reason),
  }));
});

const order = {
  id: '5a8b7c6d-5e4f-4a3b-9c2d-1e0f9a8b7c6d', siteId: submitted.siteId, equipmentId: submitted.equipmentId, requestId: submitted.id,
  kind: 'CORRECTIVE', priority: 'HIGH', dueAt: '2027-01-15T09:00:00Z', status: 'NEW', assigneeId: null, plannedAt: null,
  version: 0, createdBy: accountX, createdAt: '2026-12-25T11:00:00Z',
};
const orderInput: WorkOrderInput = {
  equipmentId: submitted.equipmentId, kind: 'CORRECTIVE', priority: 'HIGH', dueAt: '2027-01-15T09:00:00.000Z', requestId: submitted.id,
};
const assignment = { technicianId: accountY, plannedAt: '2027-01-14T07:30:00.000Z', version: 0 };
test('INT04_manager creates, lists and plans a work order', async () => {
  const planned = { ...order, status: 'PLANNED', assigneeId: accountY, plannedAt: '2027-01-14T07:30:00Z', version: 1 };
  const technicians = [{ id: accountY, email: 'technicien@example.invalid' }];
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json(order, { status: 201 }))
    .mockResolvedValueOnce(Response.json([order]))
    .mockResolvedValueOnce(Response.json(technicians))
    .mockResolvedValueOnce(Response.json(planned));
  vi.stubGlobal('fetch', fetcher);
  expect(await createWorkOrder(sessionX, ignore, orderInput)).toEqual(order);
  expect(await listWorkOrders(sessionX, ignore, 'NEW')).toEqual([order]);
  expect(await listAssignableTechnicians(sessionX, ignore, order.id)).toEqual(technicians);
  expect(await assignWorkOrder(sessionX, ignore, order.id, assignment)).toEqual(planned);
  expect(paths(fetcher)).toEqual(['/api/v1/work-orders', '/api/v1/work-orders?status=NEW',
    `/api/v1/work-orders/${order.id}/technicians`, `/api/v1/work-orders/${order.id}/assignment`]);
  expect(fetcher).toHaveBeenNthCalledWith(1, expect.any(String), expect.objectContaining({
    method: 'POST', body: JSON.stringify(orderInput),
  }));
  expect(fetcher).toHaveBeenNthCalledWith(4, expect.any(String), expect.objectContaining({
    method: 'PUT', credentials: 'omit', body: JSON.stringify(assignment),
  }));
});
test('INT04_a mismatched answer or a stale version never counts as planned', async () => {
  const fetcher = vi.fn().mockResolvedValueOnce(Response.json(order))
    .mockResolvedValueOnce(Response.json({ code: 'VERSION_CONFLICT' }, { status: 409 }));
  vi.stubGlobal('fetch', fetcher);
  await expect(assignWorkOrder(sessionX, ignore, order.id, assignment)).rejects.toThrow();
  await expect(assignWorkOrder(sessionX, ignore, order.id, assignment)).rejects.toMatchObject({ code: 'VERSION_CONFLICT' });
  expect(fetcher).toHaveBeenCalledTimes(2);
});
test('INT05_manager reads an order then cancels or interrupts it with the version and the reason', async () => {
  const cancelled = { ...order, status: 'CANCELLED', version: 1 };
  const fetcher = vi.fn()
    .mockResolvedValueOnce(Response.json(order))
    .mockResolvedValueOnce(Response.json(cancelled))
    .mockResolvedValueOnce(Response.json(cancelled))
    .mockResolvedValueOnce(Response.json(order));
  vi.stubGlobal('fetch', fetcher);
  const input = { version: 0, reason: 'Doublon fictif' };
  expect(await getWorkOrder(sessionX, ignore, order.id)).toEqual(order);
  expect(await endWorkOrder(sessionX, ignore, order.id, 'cancel', input)).toEqual(cancelled);
  expect(await endWorkOrder(sessionX, ignore, order.id, 'interrupt', input)).toEqual(cancelled);
  await expect(endWorkOrder(sessionX, ignore, order.id, 'cancel', input)).rejects.toThrow();
  const path = `/api/v1/work-orders/${order.id}`;
  expect(paths(fetcher)).toEqual([path, `${path}/cancel`, `${path}/interrupt`, `${path}/cancel`]);
  expect(fetcher).toHaveBeenNthCalledWith(1, path, expect.objectContaining({ method: 'GET', body: undefined }));
  expect(fetcher).toHaveBeenNthCalledWith(2, expect.any(String), expect.objectContaining({
    method: 'POST', credentials: 'omit', body: JSON.stringify(input),
  }));
});

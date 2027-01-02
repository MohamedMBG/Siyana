import {
  Kind, operations, Priority, Severity, Status, webClientHeader, WorkOrderStatus, type AssignmentInput,
  type Credentials, type InterventionRequest, type InterventionRequestInput, type MachineSummary,
  type PasswordChange, type RequestDecision, type Technician, type Tokens, type TransitionInput, type WorkOrder,
  type WorkOrderInput,
} from './openapi';

export { Kind, Priority, Severity, Status, WorkOrderStatus } from './openapi';
export type {
  AssignmentInput, InterventionRequest, InterventionRequestInput, MachineSummary, RequestDecision, Technician,
  WorkOrder, WorkOrderInput,
} from './openapi';

type Operation = Omit<(typeof operations)[keyof typeof operations], 'path'> & { path: string };

const uuid = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

export class ApiError extends Error {
  constructor(readonly status: number, readonly code?: string) {
    super(`HTTP ${status}`);
  }
}

// The problem code tells apart refusals that share a status, such as the two password errors.
async function problemCode(response: Response) {
  const problem: unknown = await response.json().catch(() => undefined);
  return problem !== null && typeof problem === 'object' && 'code' in problem &&
    typeof problem.code === 'string' ? problem.code : undefined;
}

const requestTimeoutMs = 15_000;

// A stalled request must not keep the session lock from the other tabs. The timer stays armed
// after the headers arrive so that the limit also covers reading the body.
function deadline() {
  const controller = new AbortController();
  setTimeout(() => controller.abort(), requestTimeoutMs);
  return controller.signal;
}

async function request(operation: Operation, init: RequestInit) {
  const response = await fetch(operation.path, {
    credentials: 'same-origin',
    ...init,
    method: operation.method,
    redirect: 'error',
    cache: 'no-store',
    signal: deadline(),
  });
  if (response.status !== operation.status) {
    throw new ApiError(response.status, await problemCode(response));
  }
  return response;
}

function auth(operation: Operation, body?: Credentials) {
  return request(operation, {
    headers: {
      ...webClientHeader,
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body && JSON.stringify(body),
  });
}

export type Session = Pick<Tokens, 'accessToken' | 'accountId' | 'passwordChangeRequired'>;

function isSession(data: unknown): data is Session {
  return data !== null && typeof data === 'object' && 'accessToken' in data &&
    typeof data.accessToken === 'string' && data.accessToken.trim().length > 0 &&
    'accountId' in data && typeof data.accountId === 'string' && uuid.test(data.accountId) &&
    'passwordChangeRequired' in data && typeof data.passwordChangeRequired === 'boolean';
}

async function session(operation: Operation, body?: Credentials): Promise<Session> {
  const response = await auth(operation, body);
  const data: unknown = await response.json();
  if (!isSession(data)) throw new Error('Invalid session response');
  return {
    accessToken: data.accessToken,
    accountId: data.accountId,
    passwordChangeRequired: data.passwordChangeRequired,
  };
}

// Every tab shares the refresh cookie, so tabs run their session requests one at a time.
function exclusive<T>(task: () => Promise<T>) {
  return navigator.locks.request('siyana-session', task);
}

export function login(email: string, password: string) {
  return exclusive(() => session(operations.login, { email, password }));
}

function renew() {
  return session(operations.refreshSession);
}

export function refresh() {
  return exclusive(renew);
}

type Check = (value: unknown) => boolean;

const isText: Check = (value) => typeof value === 'string';
const isId: Check = (value) => typeof value === 'string' && uuid.test(value);
// The contract fixes the UTC form (requests.yml); Date.parse alone also reads free text such as "Dec 25 2026".
const utcInstant = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,6})?Z$/;
const isInstant: Check = (value) => typeof value === 'string' && utcInstant.test(value) && !Number.isNaN(Date.parse(value));
const isVersion: Check = (value) => Number.isSafeInteger(value) && Number(value) >= 0;
const orNull = (check: Check): Check => (value) => value === null || check(value);
const oneOf = (values: readonly string[]): Check => (value) => typeof value === 'string' && values.includes(value);

function matches<T>(fields: Record<keyof T, Check>) {
  return (item: unknown): item is T => item !== null && typeof item === 'object' &&
    Object.entries<Check>(fields).every(([field, check]) => check((item as Record<string, unknown>)[field]));
}

const isMachine = matches<MachineSummary>({ id: isId, siteId: isId, lineId: isId, code: isText, name: isText });

const isInterventionRequest = matches<InterventionRequest>({
  id: isId,
  siteId: isId,
  equipmentId: isId,
  symptom: isText,
  severity: oneOf(Severity),
  machineStopped: (value) => typeof value === 'boolean',
  stoppedAt: orNull(isInstant),
  status: oneOf(Status),
  requestedBy: isId,
  requestedAt: isInstant,
  decidedBy: orNull(isId),
  decidedAt: orNull(isInstant),
  decisionReason: orNull(isText),
  version: isVersion,
});

const isWorkOrder = matches<WorkOrder>({
  id: isId,
  siteId: isId,
  equipmentId: isId,
  requestId: orNull(isId),
  kind: oneOf(Kind),
  priority: oneOf(Priority),
  dueAt: isInstant,
  status: oneOf(WorkOrderStatus),
  assigneeId: orNull(isId),
  plannedAt: orNull(isInstant),
  version: isVersion,
  createdBy: isId,
  createdAt: isInstant,
});

const isTechnician = matches<Technician>({ id: isId, email: isText });

function bearer(accessToken: string, body?: unknown): RequestInit {
  return {
    credentials: 'omit',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  };
}

async function readList<T>(operation: Operation, accessToken: string, valid: (item: unknown) => item is T) {
  const response = await request(operation, bearer(accessToken));
  const items: unknown = await response.json();
  if (!Array.isArray(items) || !items.every(valid)) {
    throw new Error(`Invalid response to ${operation.path}`);
  }
  return items;
}

function withStatus(operation: Operation, status: string): Operation {
  return { ...operation, path: `${operation.path}?status=${encodeURIComponent(status)}` };
}

function withId(operation: Operation, parameter: string, id: string): Operation {
  if (!uuid.test(id)) throw new Error('Invalid identifier');
  return { ...operation, path: operation.path.replace(`{${parameter}}`, id) };
}

export function unauthorized(error: unknown) {
  return error instanceof ApiError && error.status === 401;
}

export function passwordChangeRequired(error: unknown) {
  return error instanceof ApiError && error.status === 403 && error.code === 'PASSWORD_CHANGE_REQUIRED';
}

export class AccountChanged extends Error {}

// The refresh cookie may now belong to another account signed in from another tab.
async function renewFor(current: Session) {
  const next = await renew();
  if (next.accountId !== current.accountId) throw new AccountChanged();
  return next;
}

// Logout revokes the session of the shared cookie, so it must still be this tab's account.
export function closeSession(current: Session) {
  return exclusive(async () => {
    try {
      await renewFor(current);
    } catch (failure) {
      if (unauthorized(failure)) return;
      throw failure;
    }
    await auth(operations.logout);
  });
}

// `keep` receives a renewed session before the retry, so a failed retry does not lose it.
async function authorized<T>(
  current: Session, keep: (renewed: Session) => void, call: (accessToken: string) => Promise<T>,
) {
  try {
    return await call(current.accessToken);
  } catch (failure) {
    if (!unauthorized(failure)) throw failure;
  }
  return exclusive(async () => {
    const next = await renewFor(current);
    keep(next);
    return call(next.accessToken);
  });
}

// A refused access token changes nothing on the server, so the change is sent once more after renewal.
export async function changePassword(
  current: Session, keep: (renewed: Session) => void, change: PasswordChange,
) {
  await authorized(current, keep, (accessToken) => request(operations.changePassword, bearer(accessToken, change)));
}

export function listMachines(current: Session, keep: (renewed: Session) => void) {
  return authorized(current, keep, (accessToken) => readList(operations.listMachines, accessToken, isMachine));
}

export function listMyInterventionRequests(current: Session, keep: (renewed: Session) => void) {
  return authorized(current, keep, (accessToken) =>
    readList(operations.listMyInterventionRequests, accessToken, isInterventionRequest));
}

export function listInterventionRequests(current: Session, keep: (renewed: Session) => void, status: Status) {
  const route = withStatus(operations.listInterventionRequests, status);
  return authorized(current, keep, (accessToken) => readList(route, accessToken,
    (item): item is InterventionRequest => isInterventionRequest(item) && item.status === status));
}

export function decideInterventionRequest(
  current: Session, keep: (renewed: Session) => void, id: string,
  decision: 'accept' | 'reject', input: RequestDecision,
) {
  const operation = decision === 'accept' ? operations.acceptInterventionRequest : operations.rejectInterventionRequest;
  const route = withId(operation, 'requestId', id);
  return authorized(current, keep, async (accessToken) => {
    const response = await request(route, bearer(accessToken, input));
    const decided: unknown = await response.json();
    if (!isInterventionRequest(decided) || decided.id !== id ||
        decided.status !== (decision === 'accept' ? 'ACCEPTED' : 'REJECTED') ||
        !decided.decidedBy || !decided.decidedAt || !decided.decisionReason) {
      throw new Error('Invalid decision response');
    }
    return decided;
  });
}

// Like a password change, a submission refused for its access token creates nothing and is sent once more.
export function submitInterventionRequest(
  current: Session, keep: (renewed: Session) => void, input: InterventionRequestInput,
) {
  return authorized(current, keep, async (accessToken) => {
    const response = await request(operations.submitInterventionRequest, bearer(accessToken, input));
    const created: unknown = await response.json();
    if (!isInterventionRequest(created)) throw new Error('Invalid intervention request response');
    return created;
  });
}

export function listWorkOrders(current: Session, keep: (renewed: Session) => void, status: WorkOrderStatus) {
  const route = withStatus(operations.listWorkOrders, status);
  return authorized(current, keep, (accessToken) => readList(route, accessToken,
    (item): item is WorkOrder => isWorkOrder(item) && item.status === status));
}

async function sendWorkOrder(operation: Operation, accessToken: string, input: unknown, expected: (order: WorkOrder) => boolean) {
  const response = await request(operation, bearer(accessToken, input));
  const order: unknown = await response.json();
  if (!isWorkOrder(order) || !expected(order)) throw new Error('Invalid work order response');
  return order;
}

export function createWorkOrder(current: Session, keep: (renewed: Session) => void, input: WorkOrderInput) {
  return authorized(current, keep, (accessToken) => sendWorkOrder(operations.createWorkOrder, accessToken, input,
    (order) => order.status === 'NEW' && order.equipmentId === input.equipmentId && order.requestId === (input.requestId ?? null)));
}

export function getWorkOrder(current: Session, keep: (renewed: Session) => void, id: string) {
  const route = withId(operations.getWorkOrder, 'workOrderId', id);
  return authorized(current, keep, (accessToken) => sendWorkOrder(route, accessToken, undefined, (order) => order.id === id));
}

export function listAssignableTechnicians(current: Session, keep: (renewed: Session) => void, id: string) {
  const route = withId(operations.listAssignableTechnicians, 'workOrderId', id);
  return authorized(current, keep, (accessToken) => readList(route, accessToken, isTechnician));
}

export function assignWorkOrder(current: Session, keep: (renewed: Session) => void, id: string, input: AssignmentInput) {
  const route = withId(operations.assignWorkOrder, 'workOrderId', id);
  return authorized(current, keep, (accessToken) => sendWorkOrder(route, accessToken, input,
    (order) => order.id === id && order.status === 'PLANNED' && order.assigneeId === input.technicianId));
}

// Cancels an order before execution or interrupts it once started; both need a reason (ADR-002).
export function endWorkOrder(
  current: Session, keep: (renewed: Session) => void, id: string, command: 'cancel' | 'interrupt', input: Required<TransitionInput>,
) {
  const route = withId(operations.transitionWorkOrder, 'workOrderId', id);
  const operation = { ...route, path: route.path.replace('{command}', command) };
  return authorized(current, keep, (accessToken) => sendWorkOrder(operation, accessToken, input,
    (order) => order.id === id && order.status === 'CANCELLED'));
}

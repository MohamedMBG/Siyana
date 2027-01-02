// Derived from docs/openapi-v0.yml and the files it references.
export const operations = {
  login: { method: 'POST', path: '/api/v1/auth/login', status: 200 },
  refreshSession: { method: 'POST', path: '/api/v1/auth/refresh', status: 200 },
  logout: { method: 'POST', path: '/api/v1/auth/logout', status: 204 },
  changePassword: { method: 'POST', path: '/api/v1/auth/password', status: 204 },
  listMachines: { method: 'GET', path: '/api/v1/machines', status: 200 },
  submitInterventionRequest: { method: 'POST', path: '/api/v1/intervention-requests', status: 201 },
  listMyInterventionRequests: { method: 'GET', path: '/api/v1/intervention-requests/mine', status: 200 },
  listInterventionRequests: { method: 'GET', path: '/api/v1/intervention-requests', status: 200 },
  acceptInterventionRequest: { method: 'POST', path: '/api/v1/intervention-requests/{requestId}/accept', status: 200 },
  rejectInterventionRequest: { method: 'POST', path: '/api/v1/intervention-requests/{requestId}/reject', status: 200 },
  listFailureEpisodes: { method: 'GET', path: '/api/v1/failure-episodes', status: 200 },
  listWorkOrders: { method: 'GET', path: '/api/v1/work-orders', status: 200 },
  createWorkOrder: { method: 'POST', path: '/api/v1/work-orders', status: 201 },
  getWorkOrder: { method: 'GET', path: '/api/v1/work-orders/{workOrderId}', status: 200 },
  listAssignableTechnicians: { method: 'GET', path: '/api/v1/work-orders/{workOrderId}/technicians', status: 200 },
  assignWorkOrder: { method: 'PUT', path: '/api/v1/work-orders/{workOrderId}/assignment', status: 200 },
  transitionWorkOrder: { method: 'POST', path: '/api/v1/work-orders/{workOrderId}/{command}', status: 200 },
  listPreventivePlans: { method: 'GET', path: '/api/v1/preventive-plans', status: 200 },
  createPreventivePlan: { method: 'POST', path: '/api/v1/preventive-plans', status: 201 },
  getPreventivePlan: { method: 'GET', path: '/api/v1/preventive-plans/{planId}', status: 200 },
  editPreventivePlan: { method: 'PUT', path: '/api/v1/preventive-plans/{planId}', status: 200 },
  deactivatePreventivePlan: { method: 'POST', path: '/api/v1/preventive-plans/{planId}/deactivate', status: 200 },
} as const;

export const webClientHeader = { 'X-Siyana-Client': 'web' } as const;

export type Credentials = {
  email: string;
  password: string;
};

export type Tokens = {
  accessToken: string;
  accountId: string;
  refreshToken?: string;
  passwordChangeRequired: boolean;
};

export type PasswordChange = {
  currentPassword: string;
  newPassword: string;
};

export type MachineSummary = {
  id: string;
  siteId: string;
  lineId: string;
  code: string;
  name: string;
};

export const Severity = ['LOW', 'NORMAL', 'HIGH', 'CRITICAL'] as const;
export type Severity = (typeof Severity)[number];

export type InterventionRequestInput = {
  equipmentId: string;
  symptom: string;
  severity: Severity;
  machineStopped: boolean;
  stoppedAt: string | null;
};

export const Status = ['SUBMITTED', 'ACCEPTED', 'REJECTED'] as const;
export type Status = (typeof Status)[number];

export type InterventionRequest = {
  id: string;
  siteId: string;
  equipmentId: string;
  symptom: string;
  severity: Severity;
  machineStopped: boolean;
  stoppedAt: string | null;
  status: Status;
  requestedBy: string;
  requestedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionReason: string | null;
  version: number;
  failureEpisodeId?: string;
};

export type RequestDecision = {
  reason: string;
};

export type AcceptRequestDecision = {
  reason: string;
  startedAt?: string;
  startReason?: string;
  failureEpisodeId?: string;
};

export type FailureEpisode = {
  id: string;
  equipmentId: string;
  siteId: string;
  startedAt: string;
  validatedAt: string;
  validatedBy: string;
  restoredAt: string | null;
  restoredBy: string | null;
  version: number;
};

export const Kind = ['CORRECTIVE', 'PREVENTIVE'] as const;
export type Kind = (typeof Kind)[number];

export const Priority = ['LOW', 'NORMAL', 'HIGH', 'CRITICAL'] as const;
export type Priority = (typeof Priority)[number];

export type WorkOrderInput = {
  equipmentId: string;
  kind: Kind;
  priority: Priority;
  dueAt: string;
  requestId?: string;
};

export const WorkOrderStatus = ['NEW', 'PLANNED', 'IN_PROGRESS', 'WAITING_PART', 'CANCELLED'] as const;
export type WorkOrderStatus = (typeof WorkOrderStatus)[number];

export type WorkOrder = {
  id: string;
  siteId: string;
  equipmentId: string;
  requestId: string | null;
  kind: Kind;
  priority: Priority;
  dueAt: string;
  status: WorkOrderStatus;
  assigneeId: string | null;
  plannedAt: string | null;
  version: number;
  createdBy: string;
  createdAt: string;
};

export type Technician = {
  id: string;
  email: string;
};

export type AssignmentInput = {
  technicianId: string;
  plannedAt: string;
  version: number;
};

export type TransitionInput = {
  version: number;
  reason?: string;
};

export type PlanInput = {
  equipmentId: string;
  frequencyDays: number;
  anchorDate: string;
  checklist: string[];
};

export type PlanEdit = {
  version: number;
  frequencyDays: number;
  anchorDate: string;
  checklist: string[];
};

export type PlanSummary = {
  id: string;
  equipmentId: string;
  siteId: string;
  frequencyDays: number;
  anchorDate: string;
  active: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
};

export type PlanDetail = {
  id: string;
  equipmentId: string;
  siteId: string;
  frequencyDays: number;
  anchorDate: string;
  active: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
  checklist: string[];
};

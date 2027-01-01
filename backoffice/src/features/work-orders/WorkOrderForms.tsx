import { useState, type FormEvent } from 'react';
import { fr } from '../../app/fr';
import {
  Kind, Priority, type AssignmentInput, type InterventionRequest, type MachineSummary, type Technician, type WorkOrder,
  type WorkOrderInput, type WorkOrderStatus,
} from '../../shared/api';
import { isSiteTime, siteTimeInput, siteTimeToUtc } from '../../shared/siteTime';
import { fieldError, machineLabel, ReasonForm, SendButton } from '../../shared/ui';

export type Refusal = { field: string; message: string };

// An OT that answers a DI is corrective and concerns its machine (ADR-041).
export function readWorkOrder(data: FormData, accepted: InterventionRequest[]): WorkOrderInput | Refusal {
  const source = accepted.find((item) => item.id === data.get('requestId'));
  const equipmentId = source?.equipmentId ?? String(data.get('equipmentId') ?? '');
  const kind = source ? 'CORRECTIVE' : Kind.find((value) => value === data.get('kind'));
  const priority = Priority.find((value) => value === data.get('priority'));
  const dueAt = String(data.get('dueAt') ?? '');
  if (!equipmentId) return { field: 'equipmentId', message: fr.missingEquipment };
  if (!kind) return { field: 'kind', message: fr.missingKind };
  if (!priority) return { field: 'priority', message: fr.missingPriority };
  if (!isSiteTime(dueAt)) return { field: 'dueAt', message: fr.missingDueAt };
  return { equipmentId, kind, priority, dueAt: siteTimeToUtc(dueAt), ...(source && { requestId: source.id }) };
}

export function readPlanning(data: FormData, version: number): AssignmentInput | Refusal {
  const technicianId = String(data.get('technicianId') ?? '');
  const plannedAt = String(data.get('plannedAt') ?? '');
  if (!technicianId) return { field: 'technicianId', message: fr.missingTechnician };
  if (!isSiteTime(plannedAt)) return { field: 'plannedAt', message: fr.missingPlannedAt };
  return { technicianId, plannedAt: siteTimeToUtc(plannedAt), version };
}

export function WorkOrderForm({ machines, accepted, busy, invalid, onSubmit, onCancel }: {
  machines: MachineSummary[]; accepted: InterventionRequest[]; busy: boolean; invalid?: string;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void; onCancel: () => void;
}) {
  const [requestId, setRequestId] = useState('');
  if (machines.length === 0) return <p className="card empty">{fr.noMachinesForOrder}</p>;
  const labels = new Map(machines.map((machine) => [machine.id, machineLabel(machine)]));

  return (
    <form className="card" noValidate onSubmit={onSubmit}>
      <h2>{fr.intervention}</h2>
      <label className="wide">{fr.sourceRequest}{' '}
        <select name="requestId" disabled={busy} value={requestId} onChange={(event) => setRequestId(event.target.value)}>
          <option value="">{fr.noSourceRequest}</option>
          {accepted.map((item) => (
            <option key={item.id} value={item.id}>{labels.get(item.equipmentId) ?? item.equipmentId} · {item.symptom}</option>
          ))}
        </select>
      </label>
      {!requestId && (
        <>
          <label>{fr.equipmentField}{' '}
            <select name="equipmentId" required disabled={busy} defaultValue="" {...fieldError(invalid, 'equipmentId')}>
              <option value="" disabled>{fr.chooseEquipment}</option>
              {machines.map((machine) => <option key={machine.id} value={machine.id}>{machineLabel(machine)}</option>)}
            </select>
          </label>
          <label>{fr.kind}{' '}
            <select name="kind" required disabled={busy} defaultValue="" {...fieldError(invalid, 'kind')}>
              <option value="" disabled>{fr.chooseKind}</option>
              {Kind.map((value) => <option key={value} value={value}>{fr.kindLabels[value]}</option>)}
            </select>
          </label>
        </>
      )}
      <label>{fr.priority}{' '}
        <select name="priority" required disabled={busy} defaultValue="" {...fieldError(invalid, 'priority')}>
          <option value="" disabled>{fr.choosePriority}</option>
          {Priority.map((value) => <option key={value} value={value}>{fr.severityLabels[value]}</option>)}
        </select>
      </label>
      <label>{fr.dueAt}{' '}
        <input name="dueAt" type="datetime-local" required disabled={busy} {...fieldError(invalid, 'dueAt')} />
      </label>
      <div className="actions">
        <button type="button" className="secondary" disabled={busy} onClick={onCancel}>{fr.cancel}</button>
        <SendButton type="submit" disabled={busy}>{fr.createWorkOrder}</SendButton>
      </div>
    </form>
  );
}

// Starts from the current planning of an OT already planned. The server allows both states only (ADR-038).
export function PlanningForm({ order, technicians, busy, invalid, onSubmit }: {
  order: WorkOrder; technicians: Technician[]; busy: boolean; invalid?: string;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void;
}) {
  if (order.status !== 'NEW' && order.status !== 'PLANNED') return null;
  if (technicians.length === 0) return <p className="card empty">{fr.noTechnicians}</p>;
  const assignee = technicians.find((item) => item.id === order.assigneeId)?.id ?? '';
  return (
    <form className="card" noValidate onSubmit={onSubmit}>
      <h2>{fr.planning}</h2>
      <p>{fr.planningIntro}</p>
      <label>{fr.assignee}{' '}
        <select name="technicianId" required disabled={busy} defaultValue={assignee} {...fieldError(invalid, 'technicianId')}>
          <option value="" disabled>{fr.chooseTechnician}</option>
          {technicians.map((item) => <option key={item.id} value={item.id}>{item.email}</option>)}
        </select>
      </label>
      <label>{fr.plannedAt}{' '}
        <input name="plannedAt" type="datetime-local" required disabled={busy}
          defaultValue={order.plannedAt ? siteTimeInput(order.plannedAt) : ''} {...fieldError(invalid, 'plannedAt')} />
      </label>
      <div className="actions">
        <SendButton type="submit" disabled={busy}>{fr.confirmPlan}</SendButton>
      </div>
    </form>
  );
}

// An OT is cancelled before its execution and interrupted once started (ADR-002).
const endings: Record<WorkOrderStatus, 'cancel' | 'interrupt' | undefined> = {
  NEW: 'cancel', PLANNED: 'cancel', IN_PROGRESS: 'interrupt', WAITING_PART: 'interrupt', CANCELLED: undefined,
};

export function EndForm({ status, busy, onEnd }: {
  status: WorkOrderStatus; busy: boolean; onEnd: (command: 'cancel' | 'interrupt', reason: string) => void;
}) {
  const command = endings[status];
  if (!command) return null;
  const [title, intro] = command === 'cancel' ? [fr.cancelWorkOrder, fr.cancelWorkOrderIntro] :
    [fr.interruptWorkOrder, fr.interruptWorkOrderIntro];
  return (
    <ReasonForm title={title} intro={intro} label={fr.endReason} busy={busy}
      actions={[{ label: title, danger: true, onConfirm: (reason) => onEnd(command, reason) }]} />
  );
}

import { useState, type FormEvent } from 'react';
import { fr } from '../../app/fr';
import { Kind, Priority, type InterventionRequest, type MachineSummary, type WorkOrderInput } from '../../shared/api';
import { isSiteTime, siteTimeToUtc } from '../../shared/siteTime';
import { fieldError, machineLabel, SendButton } from '../../shared/ui';

type Refusal = { field: string; message: string };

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

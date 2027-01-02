import type { FormEvent } from 'react';
import { fr } from '../../app/fr';
import type { MachineSummary, PlanDetail, PlanEdit } from '../../shared/api';
import { fieldError, machineLabel, SendButton, type Refusal } from '../../shared/ui';

export type PlanRule = Omit<PlanEdit, 'version'>;

const maxFrequency = 2_147_483_647;

// Mirrors the limits of the contract. The checklist has one item per line; blank lines are dropped.
export function readRule(data: FormData): PlanRule | Refusal {
  const frequency = String(data.get('frequencyDays') ?? '').trim();
  const anchorDate = String(data.get('anchorDate') ?? '');
  const checklist = String(data.get('checklist') ?? '').split(/\r\n|\r|\n/).map((line) => line.trim()).filter(Boolean);
  if (!/^\d+$/.test(frequency) || Number(frequency) < 1 || Number(frequency) > maxFrequency) {
    return { field: 'frequencyDays', message: fr.invalidFrequency };
  }
  if (!/^(?!0000)\d{4}-\d{2}-\d{2}$/.test(anchorDate)) return { field: 'anchorDate', message: fr.invalidAnchor };
  if (checklist.length > 100 || checklist.some((item) => [...item].length > 160 || /\p{Cc}/u.test(item))) {
    return { field: 'checklist', message: fr.invalidChecklist };
  }
  return { frequencyDays: Number(frequency), anchorDate, checklist };
}

export function PlanForm({ plan, machines, busy, invalid, onSubmit, onCancel }: {
  plan?: PlanDetail; machines: MachineSummary[]; busy: boolean; invalid?: string;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void; onCancel: () => void;
}) {
  if (!plan && machines.length === 0) return <p className="card empty">{fr.noMachinesForPlan}</p>;
  return (
    <form className="card" noValidate onSubmit={onSubmit}>
      <h2>{fr.planRule}</h2>
      {!plan && (
        <label className="wide">{fr.equipmentField}{' '}
          <select name="equipmentId" required disabled={busy} defaultValue="" {...fieldError(invalid, 'equipmentId')}>
            <option value="" disabled>{fr.chooseEquipment}</option>
            {machines.map((machine) => <option key={machine.id} value={machine.id}>{machineLabel(machine)}</option>)}
          </select>
        </label>
      )}
      <label>{fr.frequencyDays}{' '}
        <input name="frequencyDays" type="number" min={1} max={maxFrequency} step={1} required disabled={busy}
          defaultValue={plan?.frequencyDays} {...fieldError(invalid, 'frequencyDays')} />
      </label>
      <label>{fr.anchorDate}{' '}
        <input name="anchorDate" type="date" min="0001-01-01" max="9999-12-31" required disabled={busy}
          defaultValue={plan?.anchorDate} {...fieldError(invalid, 'anchorDate', 'anchor-rule')} />
      </label>
      <p className="hint" id="anchor-rule">{fr.anchorRule}</p>
      <label className="wide">{fr.checklist}{' '}
        <textarea name="checklist" rows={6} disabled={busy} defaultValue={plan?.checklist.join('\n')}
          {...fieldError(invalid, 'checklist', 'checklist-rule')} />
      </label>
      <p className="hint" id="checklist-rule">{fr.checklistRule}</p>
      <div className="actions">
        <button type="button" className="secondary" disabled={busy} onClick={onCancel}>{fr.cancel}</button>
        <SendButton type="submit" disabled={busy}>{plan ? fr.savePlan : fr.createPlan}</SendButton>
      </div>
    </form>
  );
}

import { useEffect, useEffectEvent, useRef, useState, type FormEvent } from 'react';
import { fr } from '../../app/fr';
import {
  ApiError, listMachines, listMyInterventionRequests, Severity, submitInterventionRequest,
  type InterventionRequest, type InterventionRequestInput, type MachineSummary, type Session, type Status,
} from '../../shared/api';
import { isSiteTime, siteTime, siteTimeToUtc } from '../../shared/siteTime';

const severityLabels: Record<Severity, string> = fr.severityLabels;
const statusLabels: Record<Status, string> = fr.statusLabels;

type Field = keyof InterventionRequestInput;
type Refusal = { field: Field; message: string };

export const requestErrorId = 'request-error';

// Marks the control of a refused field and ties it to the alert, keeping the description it already had.
export function fieldError(invalid: Field | undefined, field: Field, described?: string) {
  if (invalid !== field) return described ? { 'aria-describedby': described } : {};
  return { 'aria-invalid': true as const, 'aria-describedby': [described, requestErrorId].filter(Boolean).join(' ') };
}

// Mirrors the server rules of INT-01 (ADR-037) so that an incomplete request is refused before sending.
export function readRequest(data: FormData): InterventionRequestInput | Refusal {
  const equipmentId = String(data.get('equipmentId') ?? '');
  const symptom = String(data.get('symptom') ?? '').trim();
  const severity = Severity.find((level) => level === data.get('severity'));
  const stopped = data.get('machineStopped');
  const stoppedAt = String(data.get('stoppedAt') ?? '');
  if (!equipmentId) return { field: 'equipmentId', message: fr.missingEquipment };
  if (!symptom || [...symptom].length > 1000 || /\p{Cc}/u.test(symptom)) {
    return { field: 'symptom', message: fr.invalidSymptom };
  }
  if (!severity) return { field: 'severity', message: fr.missingSeverity };
  if (stopped !== 'true' && stopped !== 'false') return { field: 'machineStopped', message: fr.missingStop };
  if (stopped === 'true' && !isSiteTime(stoppedAt)) return { field: 'stoppedAt', message: fr.missingStopTime };
  return {
    equipmentId, symptom, severity, machineStopped: stopped === 'true',
    stoppedAt: stopped === 'true' ? siteTimeToUtc(stoppedAt) : null,
  };
}

export function requestFailureMessage(failure: unknown) {
  if (failure instanceof ApiError) {
    if (failure.code === 'INVALID_REQUEST') return fr.requestInvalid;
    if (failure.code === 'EQUIPMENT_NOT_FOUND') return fr.requestEquipmentNotFound;
    if (failure.code === 'ACCESS_DENIED') return fr.requestsForbidden;
  }
  return navigator.onLine ? fr.unavailable : fr.offline;
}

// The API has no idempotency key: a submission that got no answer, or whose answer was lost behind a gateway,
// may still have been recorded, so the requester is sent to the list before sending it again.
export function submitFailureMessage(failure: unknown) {
  return failure instanceof ApiError && failure.status >= 400 && failure.status < 500 ? requestFailureMessage(failure) : fr.submitUncertain;
}

const machineLabel = (machine: MachineSummary) => `${machine.code} — ${machine.name}`;

export function RequestForm({ machines, busy, invalid, onSubmit }: {
  machines: MachineSummary[];
  busy: boolean;
  invalid?: Field;
  onSubmit: (event: FormEvent<HTMLFormElement>) => Promise<boolean>;
}) {
  const [stopped, setStopped] = useState(false);
  if (machines.length === 0) return <p>{fr.noMachines}</p>;

  async function submit(event: FormEvent<HTMLFormElement>) {
    const form = event.currentTarget;
    if (await onSubmit(event)) {
      form.reset();
      setStopped(false);
    }
  }

  return (
    <form noValidate onSubmit={submit}>
      <label>
        {fr.equipmentField}{' '}
        <select name="equipmentId" required disabled={busy} defaultValue="" {...fieldError(invalid, 'equipmentId')}>
          <option value="" disabled>{fr.chooseEquipment}</option>
          {machines.map((machine) => <option key={machine.id} value={machine.id}>{machineLabel(machine)}</option>)}
        </select>
      </label>
      <label>
        {fr.symptom} <input name="symptom" required disabled={busy} {...fieldError(invalid, 'symptom', 'symptom-rule')} />
      </label>
      <p id="symptom-rule">{fr.symptomRule}</p>
      <label>
        {fr.severity}{' '}
        <select name="severity" required disabled={busy} defaultValue="" {...fieldError(invalid, 'severity')}>
          <option value="" disabled>{fr.chooseSeverity}</option>
          {Severity.map((level) => <option key={level} value={level}>{severityLabels[level]}</option>)}
        </select>
      </label>
      <fieldset disabled={busy}>
        <legend>{fr.machineStopped}</legend>
        <label>
          <input type="radio" name="machineStopped" value="true" required onChange={() => setStopped(true)}
            {...fieldError(invalid, 'machineStopped')} /> {fr.yes}
        </label>
        <label>
          <input type="radio" name="machineStopped" value="false" onChange={() => setStopped(false)}
            {...fieldError(invalid, 'machineStopped')} /> {fr.no}
        </label>
      </fieldset>
      {stopped && (
        <label>
          {fr.stoppedAt} <input name="stoppedAt" type="datetime-local" required disabled={busy} {...fieldError(invalid, 'stoppedAt')} />
        </label>
      )}
      <button type="submit" disabled={busy}>{fr.submitRequest}</button>
    </form>
  );
}

export function RequestTable({ items, machines }: { items: InterventionRequest[]; machines: MachineSummary[] }) {
  if (items.length === 0) return <p>{fr.emptyRequests}</p>;
  const labels = new Map(machines.map((machine) => [machine.id, machineLabel(machine)]));
  return (
    <table>
      <thead>
        <tr>
          {[fr.requestedAt, fr.equipmentField, fr.symptom, fr.severity, fr.machineStopped, fr.status, fr.decidedBy,
            fr.decisionReason].map((title) => <th key={title} scope="col">{title}</th>)}
        </tr>
      </thead>
      <tbody>
        {items.map((item) => (
          <tr key={item.id}>
            <td>{siteTime(item.requestedAt)}</td>
            <td>{labels.get(item.equipmentId) ?? item.equipmentId}</td>
            <td>{item.symptom}</td>
            <td>{severityLabels[item.severity]}</td>
            <td>{item.stoppedAt ? fr.stoppedSince(siteTime(item.stoppedAt)) : fr.no}</td>
            <td>{statusLabels[item.status]}</td>
            <td>{item.decidedBy ?? fr.notDecided}</td>
            <td>{item.decisionReason ?? fr.notDecided}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

type Props = {
  session: Session;
  keep: (renewed: Session) => void;
  // Returns true when the failure ended or restricted the session and the app has handled it.
  onSessionFailure: (failure: unknown) => boolean;
  onSubmittingChange: (submitting: boolean) => void;
};

export function Requests({ session, keep, onSessionFailure, onSubmittingChange }: Props) {
  const [machines, setMachines] = useState<MachineSummary[]>();
  const [items, setItems] = useState<InterventionRequest[]>();
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const [invalid, setInvalid] = useState<Field>();
  const [notice, setNotice] = useState('');
  const mounted = useRef(false);

  function fail(failure: unknown, message = requestFailureMessage) {
    if (!mounted.current || onSessionFailure(failure)) return;
    if (failure instanceof ApiError && failure.code === 'ACCESS_DENIED') {
      setItems(undefined);
      setMachines(undefined);
    }
    setError(message(failure));
  }

  async function load() {
    let current = session;
    const renew = (renewed: Session) => {
      current = renewed;
      if (mounted.current) keep(renewed);
    };
    try {
      const mine = await listMyInterventionRequests(current, renew);
      const scope = await listMachines(current, renew);
      if (!mounted.current) return;
      setItems(mine);
      setMachines(scope);
    } catch (failure) {
      fail(failure);
    } finally {
      if (mounted.current) setBusy(false);
    }
  }

  const loadOnOpen = useEffectEvent(load);
  useEffect(() => {
    mounted.current = true;
    void loadOnOpen();
    return () => { mounted.current = false; };
  }, []);

  async function reload() {
    setBusy(true);
    setError('');
    setInvalid(undefined);
    setNotice('');
    await load();
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return false;
    const form = event.currentTarget;
    const input = readRequest(new FormData(form));
    setNotice('');
    if ('message' in input) {
      setError(input.message);
      setInvalid(input.field);
      form.querySelector<HTMLElement>(`[name="${input.field}"]`)?.focus();
      return false;
    }
    setBusy(true);
    setError('');
    setInvalid(undefined);
    onSubmittingChange(true);
    try {
      const created = await submitInterventionRequest(session, (renewed) => {
        if (mounted.current) keep(renewed);
      }, input);
      if (!mounted.current) return false;
      setItems((list) => [created, ...(list ?? [])]);
      setNotice(fr.requestSubmitted);
      return true;
    } catch (failure) {
      fail(failure, submitFailureMessage);
      return false;
    } finally {
      onSubmittingChange(false);
      if (mounted.current) setBusy(false);
    }
  }

  return (
    <section aria-labelledby="requests-title">
      <h2 id="requests-title">{fr.requests}</h2>
      {error && <p id={requestErrorId} role="alert">{error}</p>}
      {busy && <p role="status">{fr.loading}</p>}
      {notice && <p role="status">{notice}</p>}
      <button disabled={busy} onClick={reload}>{fr.refresh}</button>
      {items && machines && (
        <>
          <h3>{fr.newRequest}</h3>
          <RequestForm machines={machines} busy={busy} invalid={invalid} onSubmit={submit} />
          <h3>{fr.myRequests}</h3>
          <RequestTable items={items} machines={machines} />
        </>
      )}
    </section>
  );
}

import { useEffect, useEffectEvent, useState, type FormEvent } from 'react';
import { fr } from '../../app/fr';
import {
  ApiError, listMachines, listMyInterventionRequests, Severity, submitInterventionRequest,
  type InterventionRequest, type InterventionRequestInput, type MachineSummary, type Status,
} from '../../shared/api';
import { connectionError, useTasks, type SectionProps } from '../../shared/section';
import {
  Badge, DataTable, Details, Feedback, fieldError, Icon, levelTones, machineLabel, Notice, PageHeader, SendButton, type Tone,
} from '../../shared/ui';
import { isSiteTime, siteTime, siteTimeToUtc } from '../../shared/siteTime';

const severityLabels: Record<Severity, string> = fr.severityLabels;
const statusLabels: Record<Status, string> = fr.statusLabels;
const statusTones: Record<Status, Tone> = { SUBMITTED: 'blue', ACCEPTED: 'green', REJECTED: 'red' };

type Field = keyof InterventionRequestInput;
type Refusal = { field: Field; message: string };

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
  return connectionError();
}

// The API has no idempotency key: a submission that got no answer, or whose answer was lost behind a gateway,
// may still have been recorded, so the requester is sent to the list before sending it again.
export function submitFailureMessage(failure: unknown) {
  return failure instanceof ApiError && failure.status >= 400 && failure.status < 500 ? requestFailureMessage(failure) : fr.submitUncertain;
}

export function RequestForm({ machines, busy, invalid, onSubmit, onCancel }: {
  machines: MachineSummary[];
  busy: boolean;
  invalid?: Field;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void;
  onCancel: () => void;
}) {
  const [stopped, setStopped] = useState(false);
  if (machines.length === 0) return <p>{fr.noMachines}</p>;

  return (
    <form className="card" noValidate onSubmit={onSubmit}>
      <h2>{fr.requestReport}</h2>
      <p>{fr.requestReportIntro}</p>
      <label>
        {fr.equipmentField}{' '}
        <select name="equipmentId" required disabled={busy} defaultValue="" {...fieldError(invalid, 'equipmentId')}>
          <option value="" disabled>{fr.chooseEquipment}</option>
          {machines.map((machine) => <option key={machine.id} value={machine.id}>{machineLabel(machine)}</option>)}
        </select>
      </label>
      <label>
        {fr.severity}{' '}
        <select name="severity" required disabled={busy} defaultValue="" {...fieldError(invalid, 'severity')}>
          <option value="" disabled>{fr.chooseSeverity}</option>
          {Severity.map((level) => <option key={level} value={level}>{severityLabels[level]}</option>)}
        </select>
      </label>
      <label className="wide">
        {fr.symptom} <input name="symptom" required disabled={busy} {...fieldError(invalid, 'symptom', 'symptom-rule')} />
      </label>
      <p className="hint" id="symptom-rule">{fr.symptomRule}</p>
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
      <div className="actions">
        <button type="button" className="secondary" disabled={busy} onClick={onCancel}>{fr.cancel}</button>
        <SendButton type="submit" disabled={busy}>{fr.submitRequest}</SendButton>
      </div>
    </form>
  );
}

export function RequestTable({ items, machines, manager, busy, onOpen }: {
  items: InterventionRequest[]; machines: MachineSummary[]; manager?: boolean; busy: boolean;
  onOpen: (item: InterventionRequest) => void;
}) {
  if (items.length === 0) return <p className="card empty">{manager ? fr.managerEmpty : fr.emptyRequests}</p>;
  const labels = new Map(machines.map((machine) => [machine.id, machineLabel(machine)]));
  const open = manager ? fr.open : fr.follow;
  return (
    <DataTable title={manager ? fr.siteRequests : fr.myRequests} count={fr.count(items.length, 'demande', 'demandes')} items={items}
      columns={[
        { title: fr.requestColumn, cell: (item) => <strong>{item.symptom}</strong> },
        { title: fr.severity, cell: (item) => <Badge tone={levelTones[item.severity]}>{severityLabels[item.severity]}</Badge> },
        { title: fr.equipmentField, cell: (item) => labels.get(item.equipmentId) ?? item.equipmentId },
        { title: fr.status, cell: (item) => <Badge tone={statusTones[item.status]}>{statusLabels[item.status]}</Badge> },
        { title: fr.requestedAt, cell: (item) => siteTime(item.requestedAt) },
      ]}
      action={{ title: open, cell: (item) => (
        <button type="button" className="link" disabled={busy} aria-label={`${open} : ${item.symptom}`} onClick={() => onOpen(item)}>
          {open}<Icon name="chevron" />
        </button>
      ) }} />
  );
}

export function RequestDetail({ item, machines }: { item: InterventionRequest; machines: MachineSummary[] }) {
  const machine = machines.find((candidate) => candidate.id === item.equipmentId);
  return (
    <section className="card" aria-label={fr.requestReport}>
      <p className="badges">
        <Badge tone={statusTones[item.status]}>{statusLabels[item.status]}</Badge>
        <Badge tone={levelTones[item.severity]}>{severityLabels[item.severity]}</Badge>
      </p>
      <h2>{item.symptom}</h2>
      <Details entries={[
        [fr.equipmentField, machine ? machineLabel(machine) : item.equipmentId],
        [fr.machineStopped, item.stoppedAt ? fr.stoppedSince(siteTime(item.stoppedAt)) : fr.no],
        [fr.requestedBy, item.requestedBy],
      ]} />
      <h2>{fr.decision}</h2>
      {item.decidedBy && item.decidedAt ? (
        <Details entries={[[fr.decidedBy, item.decidedBy], [fr.decisionDate, siteTime(item.decidedAt)], [fr.decisionReason, item.decisionReason]]} />
      ) : <p>{fr.notDecided}</p>}
    </section>
  );
}

export function Requests(props: SectionProps) {
  const { busy, error, notice, report, run } = useTasks(props);
  const [machines, setMachines] = useState<MachineSummary[]>();
  const [items, setItems] = useState<InterventionRequest[]>();
  const [invalid, setInvalid] = useState<Field>();
  const [page, setPage] = useState<'list' | 'new' | InterventionRequest>('list');

  function fail(failure: unknown, message = requestFailureMessage) {
    if (failure instanceof ApiError && failure.code === 'ACCESS_DENIED') {
      setItems(undefined);
      setMachines(undefined);
      setPage('list');
    }
    report(message(failure));
  }

  function load() {
    return run(async (call) => {
      const mine = await call(listMyInterventionRequests);
      const scope = await call(listMachines);
      setItems(mine);
      setMachines(scope);
    }, fail);
  }

  const loadOnOpen = useEffectEvent(load);
  useEffect(() => { void loadOnOpen(); }, []);

  function show(next: typeof page) {
    setPage(next);
    setInvalid(undefined);
    report('');
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const input = readRequest(new FormData(form));
    if ('message' in input) {
      report(input.message);
      setInvalid(input.field);
      form.querySelector<HTMLElement>(`[name="${input.field}"]`)?.focus();
      return;
    }
    setInvalid(undefined);
    void run(async (call) => {
      const created = await call((session, keep) => submitInterventionRequest(session, keep, input));
      setItems((list) => [created, ...(list ?? [])]);
      setPage('list');
      report('', fr.requestSubmitted);
    }, (failure) => fail(failure, submitFailureMessage), true);
  }

  const feedback = <Feedback busy={busy} error={error} notice={notice} />;
  const back = { label: fr.requests, disabled: busy, onClick: () => show('list') };
  if (page === 'new' && machines) {
    return (
      <>
        <PageHeader key="new" title={fr.newRequest} intro={fr.newRequestIntro} back={back} />
        {feedback}
        <div className="columns">
          <RequestForm machines={machines} busy={busy} invalid={invalid} onSubmit={submit} onCancel={back.onClick} />
          <Notice tone="blue" title={fr.afterSubmit}>{fr.afterSubmitNotice}</Notice>
        </div>
      </>
    );
  }
  if (typeof page === 'object' && machines) {
    return (
      <>
        <PageHeader key={page.id} title={fr.requestDetail} intro={`${fr.requestedAt} ${siteTime(page.requestedAt)}`} back={back} />
        <RequestDetail item={page} machines={machines} />
      </>
    );
  }
  return (
    <>
      <PageHeader key="list" title={fr.requests} intro={fr.requestsIntro} action={(
        <div className="actions">
          <button className="secondary" disabled={busy} onClick={load}>{fr.refresh}</button>
          <button disabled={busy || !machines} onClick={() => show('new')}><Icon name="plus" />{fr.newRequest}</button>
        </div>
      )} />
      {feedback}
      {items && machines && <RequestTable items={items} machines={machines} busy={busy} onOpen={show} />}
    </>
  );
}

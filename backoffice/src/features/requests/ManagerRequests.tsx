import { useEffect, useEffectEvent, useState } from 'react';
import { fr } from '../../app/fr';
import {
  AccountChanged, ApiError, decideInterventionRequest, listInterventionRequests, listMachines, Status,
  type InterventionRequest, type MachineSummary,
} from '../../shared/api';
import { connectionError, useTasks, type Call, type SectionProps } from '../../shared/section';
import { siteTime } from '../../shared/siteTime';
import { Feedback, PageHeader, ReasonForm, Tabs } from '../../shared/ui';
import { RequestDetail, RequestTable } from './Requests';

export function decisionFailure(failure: unknown) {
  if (failure instanceof ApiError) {
    if (failure.status === 400) return fr.decisionInvalid;
    if (failure.status === 403) return fr.managerForbidden;
    if (failure.status === 404) return fr.decisionNotFound;
    if (failure.status === 409) return fr.decisionConflict;
  }
  return fr.decisionUncertain;
}

// A request already decided changes nothing: the list is read again and the returned message explains the refusal.
export async function decideOrReload(decide: () => Promise<unknown>, reload: () => Promise<void>) {
  try {
    await decide();
    return undefined;
  } catch (failure) {
    if (!(failure instanceof ApiError && failure.status === 409)) throw failure;
    try {
      await reload();
    } catch (unread) {
      if (unread instanceof AccountChanged || (unread instanceof ApiError && [401, 403, 404].includes(unread.status))) throw unread;
      return fr.decisionNotReloaded;
    }
    return decisionFailure(failure);
  }
}

export function DecisionForm({ request, busy, onDecide }: {
  request: InterventionRequest; busy: boolean; onDecide: (id: string, decision: 'accept' | 'reject', reason: string) => void;
}) {
  return (
    <ReasonForm title={fr.decision} label={fr.decisionReason} busy={busy} actions={[
      { label: fr.rejectRequest, danger: true, onConfirm: (reason) => onDecide(request.id, 'reject', reason) },
      { label: fr.acceptRequest, onConfirm: (reason) => onDecide(request.id, 'accept', reason) },
    ]} />
  );
}

export function ManagerRequests(props: SectionProps) {
  const { busy, error, notice, report, run } = useTasks(props);
  const [status, setStatus] = useState<Status>('SUBMITTED');
  const [items, setItems] = useState<InterventionRequest[]>();
  const [machines, setMachines] = useState<MachineSummary[]>([]);
  const [selected, setSelected] = useState<InterventionRequest>();

  function clear() {
    setItems(undefined);
    setSelected(undefined);
  }

  async function read(call: Call, next: Status) {
    clear();
    const requests = await call((session, keep) => listInterventionRequests(session, keep, next));
    const scope = await call(listMachines);
    setItems(requests);
    setMachines(scope);
  }

  function load(next: Status) {
    setStatus(next);
    return run((call) => read(call, next), (failure) => {
      report(failure instanceof ApiError && failure.status === 403 ? fr.managerForbidden : connectionError());
    });
  }

  const loadOnOpen = useEffectEvent(load);
  useEffect(() => { void loadOnOpen('SUBMITTED'); }, []);

  function decide(id: string, decision: 'accept' | 'reject', reason: string) {
    void run(async (call) => {
      const refusal = await decideOrReload(
        () => call((session, keep) => decideInterventionRequest(session, keep, id, decision, { reason })),
        () => read(call, status),
      );
      if (refusal) {
        report(refusal);
        return;
      }
      setItems((list) => list?.filter((item) => item.id !== id));
      setSelected(undefined);
      report('', fr.decisionSaved);
    }, (failure) => {
      // A role or site withdrawal hides the request; any other failure keeps the typed reason.
      if (failure instanceof ApiError && (failure.status === 403 || failure.status === 404)) clear();
      report(decisionFailure(failure));
    }, true);
  }

  function open(item?: InterventionRequest) {
    setSelected(item);
    report('');
  }

  const feedback = <Feedback busy={busy} error={error} notice={notice} />;
  if (selected) {
    return (
      <>
        <PageHeader key={selected.id} title={fr.requestDetail} intro={`${fr.requestedAt} ${siteTime(selected.requestedAt)}`}
          back={{ label: fr.managerRequests, disabled: busy, onClick: () => open() }} />
        {feedback}
        <div className="columns">
          <RequestDetail item={selected} machines={machines} />
          {selected.status === 'SUBMITTED' && <DecisionForm request={selected} busy={busy} onDecide={decide} />}
        </div>
      </>
    );
  }
  return (
    <>
      <PageHeader key="list" title={fr.managerRequests} intro={fr.managerRequestsIntro}
        action={<button className="secondary" disabled={busy} onClick={() => load(status)}>{fr.refresh}</button>} />
      <Tabs label={fr.requestsByStatus} values={Status} labels={fr.statusLabels} value={status} disabled={busy} onChange={load} />
      {feedback}
      {items && <RequestTable items={items} machines={machines} manager busy={busy} onOpen={open} />}
    </>
  );
}

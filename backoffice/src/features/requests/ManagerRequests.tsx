import { useEffect, useEffectEvent, useState } from 'react';
import { fr } from '../../app/fr';
import {
  AccountChanged, ApiError, decideInterventionRequest, listFailureEpisodes, listInterventionRequests, listMachines, Status,
  type AcceptRequestDecision, type FailureEpisode, type InterventionRequest, type MachineSummary,
} from '../../shared/api';
import { connectionError, useTasks, type Call, type SectionProps } from '../../shared/section';
import { isSiteTime, siteTime, siteTimeToUtc } from '../../shared/siteTime';
import { Feedback, PageHeader, ReasonForm, readReason, Tabs } from '../../shared/ui';
import { RequestDetail, RequestTable } from './Requests';

export function decisionFailure(failure: unknown) {
  if (failure instanceof ApiError) {
    if (failure.status === 400) return fr.decisionInvalid;
    if (failure.status === 403) return fr.managerForbidden;
    if (failure.status === 404) return fr.decisionNotFound;
    if (failure.code === 'FAILURE_EPISODE_ALREADY_OPEN') return fr.failureEpisodeAlreadyOpen;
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
    if (failure.code === 'FAILURE_EPISODE_ALREADY_OPEN') return fr.failureEpisodeAlreadyOpen;
    try {
      await reload();
    } catch (unread) {
      if (unread instanceof AccountChanged || (unread instanceof ApiError && [401, 403, 404].includes(unread.status))) throw unread;
      return fr.decisionNotReloaded;
    }
    return decisionFailure(failure);
  }
}

export function acceptanceChoice(request: InterventionRequest, selected: string, correction: string, reason: string,
  episodes: FailureEpisode[]): Omit<AcceptRequestDecision, 'reason'> | undefined {
  if (!selected) return request.machineStopped ? undefined : {};
  if (selected !== 'new') return episodes.some((item) => item.id === selected) ? { failureEpisodeId: selected } : undefined;
  if (!request.stoppedAt) return undefined;
  if (!correction) return { startedAt: request.stoppedAt };
  const startReason = readReason(reason);
  return startReason && isSiteTime(correction) ? { startedAt: siteTimeToUtc(correction), startReason } : undefined;
}

export function DecisionForm({ request, busy, episodes = [], onDecide }: {
  request: InterventionRequest; busy: boolean; episodes?: FailureEpisode[];
  onDecide: (id: string, decision: 'accept' | 'reject', input: AcceptRequestDecision) => void;
}) {
  const [selected, setSelected] = useState('');
  const [correction, setCorrection] = useState('');
  const [startReason, setStartReason] = useState('');
  const choice = acceptanceChoice(request, selected, correction, startReason, episodes);
  return (
    <ReasonForm title={fr.decision} label={fr.decisionReason} busy={busy} actions={[
      { label: fr.rejectRequest, danger: true, onConfirm: (reason) => onDecide(request.id, 'reject', { reason }) },
      { label: fr.acceptRequest, disabled: !choice, onConfirm: (reason) => {
        if (choice) onDecide(request.id, 'accept', { reason, ...choice });
      } },
    ]}>
      <label>{fr.failureEpisode}{' '}
        <select name="failureEpisode" value={selected} disabled={busy}
          aria-describedby={request.machineStopped ? 'episode-rule' : undefined}
          onChange={(event) => setSelected(event.target.value)}>
          <option value="">{request.machineStopped ? fr.chooseFailureEpisode : fr.noFailureEpisode}</option>
          {request.machineStopped && <option value="new">{fr.openFailureEpisode}</option>}
          {episodes.map((item) => <option key={item.id} value={item.id}>
            {siteTime(item.startedAt)} — {item.restoredAt ? `${fr.episodeRestored} ${siteTime(item.restoredAt)}` : fr.episodeOpen}
          </option>)}
        </select>
      </label>
      {request.machineStopped && <p className="hint" id="episode-rule">{fr.failureEpisodeRule}</p>}
      {selected === 'new' && <>
        <label>{fr.correctedEpisodeStart}{' '}
          <input type="datetime-local" name="startedAt" value={correction} disabled={busy}
            onChange={(event) => setCorrection(event.target.value)} />
        </label>
        {correction && <label>{fr.episodeStartReason}{' '}
          <input name="startReason" required value={startReason} disabled={busy} aria-describedby="start-rule"
            onChange={(event) => setStartReason(event.target.value)} />
        </label>}
        {correction && <p className="hint" id="start-rule">{fr.episodeStartRule}</p>}
      </>}
    </ReasonForm>
  );
}

export function ManagerRequests(props: SectionProps) {
  const { busy, error, notice, report, run } = useTasks(props);
  const [status, setStatus] = useState<Status>('SUBMITTED');
  const [items, setItems] = useState<InterventionRequest[]>();
  const [machines, setMachines] = useState<MachineSummary[]>([]);
  const [selected, setSelected] = useState<InterventionRequest>();
  const [episodes, setEpisodes] = useState<FailureEpisode[]>([]);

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

  function decide(id: string, decision: 'accept' | 'reject', input: AcceptRequestDecision) {
    void run(async (call) => {
      const refusal = await decideOrReload(
        () => call((session, keep) => decideInterventionRequest(session, keep, id, decision, input)),
        () => read(call, status),
      );
      if (refusal) {
        if (refusal === fr.failureEpisodeAlreadyOpen && selected) await readEpisodes(call, selected.equipmentId);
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

  async function readEpisodes(call: Call, equipmentId: string) {
    setEpisodes(await call((session, keep) => listFailureEpisodes(session, keep, equipmentId)));
  }

  function open(item?: InterventionRequest) {
    setSelected(item);
    setEpisodes([]);
    report('');
    if (item?.status === 'SUBMITTED') {
      void run((call) => readEpisodes(call, item.equipmentId), (failure) => {
        if (failure instanceof ApiError && (failure.status === 403 || failure.status === 404)) clear();
        report(decisionFailure(failure));
      });
    }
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
          {selected.status === 'SUBMITTED' && <DecisionForm key={selected.id} request={selected} busy={busy} episodes={episodes} onDecide={decide} />}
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

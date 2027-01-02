import { useEffect, useEffectEvent, useState, type FormEvent } from 'react';
import { fr } from '../../app/fr';
import {
  AccountChanged, ApiError, createPlan, deactivatePlan, editPlan, getPlan, listMachines, listPlans,
  type MachineSummary, type PlanDetail, type PlanSummary,
} from '../../shared/api';
import { connectionError, useTasks, type Call, type SectionProps } from '../../shared/section';
import { Badge, DataTable, Details, Feedback, Icon, machineLabel, PageHeader, SendButton, type Refusal } from '../../shared/ui';
import { PlanForm, readRule } from './PlanForm';

export function planFailure(failure: unknown, uncertain = fr.planUncertain) {
  if (failure instanceof ApiError) {
    if (failure.status === 403) return fr.plansForbidden;
    if (failure.code === 'EQUIPMENT_NOT_FOUND') return fr.planEquipmentNotFound;
    if (failure.code === 'PREVENTIVE_PLAN_PENDING_DATES') return fr.planPendingDates;
    if (failure.status === 404) return fr.planNotFound;
    if (failure.status === 409) return fr.planConflict;
    if (failure.status === 400) return fr.planInvalid;
  }
  return uncertain;
}

// A refused change is never sent again: the current plan is read and shown with the reason.
export async function changeOrReload(
  change: () => Promise<PlanDetail>, reload: () => Promise<PlanDetail>,
): Promise<{ changed?: PlanDetail; reloaded?: PlanDetail; message?: string }> {
  try {
    return { changed: await change() };
  } catch (failure) {
    if (!(failure instanceof ApiError) || failure.status !== 409) throw failure;
    try {
      return { reloaded: await reload(), message: planFailure(failure) };
    } catch (unread) {
      if (unread instanceof AccountChanged || (unread instanceof ApiError && [401, 403, 404].includes(unread.status))) throw unread;
      return { message: fr.planNotReloaded };
    }
  }
}

const civilDate = (date: string) => date.split('-').reverse().join('/');

const PlanState = ({ active }: { active: boolean }) => (
  <Badge tone={active ? 'green' : 'neutral'}>{active ? fr.planActive : fr.planInactive}</Badge>
);

export function PlanTable({ items, machines, busy, onOpen }: {
  items: PlanSummary[]; machines: MachineSummary[]; busy: boolean; onOpen: (plan: PlanSummary) => void;
}) {
  if (items.length === 0) return <p className="card empty">{fr.emptyPlans}</p>;
  const labels = new Map(machines.map((machine) => [machine.id, machineLabel(machine)]));
  const label = (item: PlanSummary) => labels.get(item.equipmentId) ?? item.equipmentId;
  return (
    <DataTable title={fr.sitePlans} count={fr.count(items.length, 'plan', 'plans')} items={items}
      columns={[
        { title: fr.equipmentField, cell: (item) => <strong>{label(item)}</strong> },
        { title: fr.frequency, cell: (item) => fr.everyDays(item.frequencyDays) },
        { title: fr.anchorDate, cell: (item) => civilDate(item.anchorDate) },
        { title: fr.status, cell: (item) => <PlanState active={item.active} /> },
      ]}
      action={{ title: fr.open, cell: (item) => (
        <button type="button" className="link" disabled={busy}
          aria-label={`${fr.open} : ${label(item)}, ${fr.everyDays(item.frequencyDays)}`} onClick={() => onOpen(item)}>
          {fr.open}<Icon name="chevron" />
        </button>
      ) }} />
  );
}

export function InactivePlan({ plan }: { plan: PlanDetail }) {
  return (
    <section className="card" aria-label={fr.plan}>
      <p className="badges"><PlanState active={plan.active} /></p>
      <Details entries={[
        [fr.frequency, fr.everyDays(plan.frequencyDays)],
        [fr.anchorDate, civilDate(plan.anchorDate)],
        [fr.checklist, plan.checklist.length > 0
          ? <ol>{plan.checklist.map((item, index) => <li key={index}>{item}</li>)}</ol> : fr.emptyChecklist],
      ]} />
    </section>
  );
}

export function PreventivePlans(props: SectionProps) {
  const { busy, error, notice, report, run } = useTasks(props);
  const [items, setItems] = useState<PlanSummary[]>();
  const [machines, setMachines] = useState<MachineSummary[]>([]);
  const [page, setPage] = useState<'list' | 'new' | PlanDetail>('list');
  const [invalid, setInvalid] = useState<string>();

  function fail(failure: unknown, uncertain = connectionError()) {
    report(planFailure(failure, uncertain));
    // The role, the site or the plan was withdrawn: what is displayed can no longer be trusted.
    if (failure instanceof ApiError && (failure.status === 403 || failure.code === 'PREVENTIVE_PLAN_NOT_FOUND')) {
      setItems(undefined);
      setPage('list');
    }
  }

  function load() {
    return run(async (call) => {
      const plans = await call(listPlans);
      setMachines(await call(listMachines));
      setItems(plans);
    }, fail);
  }

  const loadOnOpen = useEffectEvent(load);
  useEffect(() => { void loadOnOpen(); }, []);

  function show(next: typeof page) {
    setPage(next);
    setInvalid(undefined);
    report('');
  }

  function open(plan: PlanSummary) {
    void run(async (call) => setPage(await call((session, keep) => getPlan(session, keep, plan.id))), fail);
  }

  function send(work: (call: Call) => Promise<void>) {
    setInvalid(undefined);
    void run(work, (failure) => fail(failure, fr.planUncertain), true);
  }

  function refuse(form: HTMLFormElement, refusal: Refusal) {
    report(refusal.message);
    setInvalid(refusal.field);
    form.querySelector<HTMLElement>(`[name="${refusal.field}"]`)?.focus();
  }

  function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const equipmentId = String(data.get('equipmentId') ?? '');
    const rule = equipmentId ? readRule(data) : { field: 'equipmentId', message: fr.missingEquipment };
    if ('message' in rule) {
      refuse(event.currentTarget, rule);
      return;
    }
    send(async (call) => {
      const created = await call((session, keep) => createPlan(session, keep, { equipmentId, ...rule }));
      setItems((list) => list && [created, ...list]);
      setPage('list');
      report('', fr.planCreated);
    });
  }

  function change(id: string, command: (call: Call) => Promise<PlanDetail>, success: string) {
    send(async (call) => {
      const { changed, reloaded, message } = await changeOrReload(() => command(call),
        () => call((session, keep) => getPlan(session, keep, id)));
      const current = changed ?? reloaded;
      setItems((list) => current && list?.map((item) => (item.id === id ? current : item)));
      setPage(reloaded ?? 'list');
      report(message ?? '', changed && success);
    });
  }

  function edit(event: FormEvent<HTMLFormElement>, plan: PlanDetail) {
    event.preventDefault();
    const rule = readRule(new FormData(event.currentTarget));
    if ('message' in rule) {
      refuse(event.currentTarget, rule);
      return;
    }
    change(plan.id, (call) => call((session, keep) => editPlan(session, keep, plan.id, { version: plan.version, ...rule })), fr.planSaved);
  }

  function deactivate(event: FormEvent<HTMLFormElement>, plan: PlanDetail) {
    event.preventDefault();
    if (!window.confirm(fr.deactivatePlanIntro)) return;
    change(plan.id, (call) => call((session, keep) => deactivatePlan(session, keep, plan.id, plan.version)), fr.planDeactivated);
  }

  const feedback = <Feedback busy={busy} error={error} notice={notice} />;
  const back = { label: fr.plans, disabled: busy, onClick: () => show('list') };
  if (page === 'new') {
    return (
      <>
        <PageHeader key="new" title={fr.newPlan} intro={fr.newPlanIntro} back={back} />
        {feedback}
        <PlanForm machines={machines} busy={busy} invalid={invalid} onSubmit={create} onCancel={back.onClick} />
      </>
    );
  }
  if (page !== 'list') {
    const machine = machines.find((item) => item.id === page.equipmentId);
    return (
      <>
        <PageHeader key={page.id} title={fr.plan} intro={machine ? machineLabel(machine) : page.equipmentId} back={back} />
        {feedback}
        {page.active ? (
          <div className="columns">
            {/* A new version drops the values typed on the stale plan, which it would otherwise carry. */}
            <PlanForm key={page.version} plan={page} machines={machines} busy={busy} invalid={invalid}
              onSubmit={(event) => edit(event, page)} onCancel={back.onClick} />
            <form className="card" onSubmit={(event) => deactivate(event, page)}>
              <h2>{fr.deactivatePlan}</h2>
              <p>{fr.deactivatePlanIntro}</p>
              <div className="actions">
                <SendButton type="submit" className="danger" disabled={busy}>{fr.deactivatePlan}</SendButton>
              </div>
            </form>
          </div>
        ) : <InactivePlan plan={page} />}
      </>
    );
  }
  return (
    <>
      <PageHeader key="list" title={fr.plans} intro={fr.plansIntro} action={(
        <div className="actions">
          <button className="secondary" disabled={busy} onClick={load}>{fr.refresh}</button>
          <button disabled={busy || !items} onClick={() => show('new')}><Icon name="plus" />{fr.newPlan}</button>
        </div>
      )} />
      {feedback}
      {items && <PlanTable items={items} machines={machines} busy={busy} onOpen={open} />}
    </>
  );
}

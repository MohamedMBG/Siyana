import { useEffect, useEffectEvent, useState, type FormEvent } from 'react';
import { fr } from '../../app/fr';
import {
  AccountChanged, ApiError, assignWorkOrder, createWorkOrder, endWorkOrder, getWorkOrder, listAssignableTechnicians,
  listInterventionRequests, listMachines, listWorkOrders, WorkOrderStatus, type InterventionRequest, type MachineSummary, type Technician, type WorkOrder,
} from '../../shared/api';
import { connectionError, useTasks, type Call, type SectionProps } from '../../shared/section';
import { siteTime } from '../../shared/siteTime';
import {
  Badge, DataTable, Details, Feedback, Icon, levelTones, machineLabel, Notice, PageHeader, Tabs, type Tone,
} from '../../shared/ui';
import { EndForm, PlanningForm, readPlanning, readWorkOrder, WorkOrderForm, type Refusal } from './WorkOrderForms';

const statusTones: Record<WorkOrderStatus, Tone> = {
  NEW: 'blue', PLANNED: 'green', IN_PROGRESS: 'blue', WAITING_PART: 'amber', CANCELLED: 'neutral',
};

export function workOrderFailure(failure: unknown, uncertain = fr.workOrderUncertain) {
  if (failure instanceof ApiError) {
    if (failure.status === 403) return fr.workOrdersForbidden;
    if (failure.code === 'TECHNICIAN_NOT_FOUND') return fr.technicianUnavailable;
    if (['EQUIPMENT_NOT_FOUND', 'REQUEST_NOT_FOUND', 'REQUEST_NOT_ACCEPTED'].includes(failure.code ?? '')) {
      return fr.workOrderSourceChanged;
    }
    if (failure.status === 404) return fr.workOrderNotFound;
    if (failure.status === 409) return fr.workOrderConflict;
    if (failure.status === 400) return fr.workOrderInvalid;
  }
  return uncertain;
}

type Opened = { order: WorkOrder; technicians: Technician[] };

export async function readOpened(call: Call, id: string): Promise<Opened> {
  const order = await call((session, keep) => getWorkOrder(session, keep, id));
  return { order, technicians: await call((session, keep) => listAssignableTechnicians(session, keep, id)) };
}

// A command decided on stale data changes nothing: the current order comes back with the explanation, never a silent retry.
export async function changeOrReload(
  call: Call, id: string, change: () => Promise<WorkOrder>,
): Promise<{ changed?: WorkOrder; reloaded?: Opened; message?: string }> {
  try {
    return { changed: await change() };
  } catch (failure) {
    const stale = failure instanceof ApiError && (failure.status === 409 || failure.code === 'TECHNICIAN_NOT_FOUND');
    if (!stale) throw failure;
    try {
      return { reloaded: await readOpened(call, id), message: workOrderFailure(failure) };
    } catch (unread) {
      if (unread instanceof AccountChanged || (unread instanceof ApiError && [401, 403, 404].includes(unread.status))) throw unread;
      return { message: fr.workOrderNotReloaded };
    }
  }
}

export function WorkOrderTable({ items, machines, busy, onOpen }: {
  items: WorkOrder[]; machines: MachineSummary[]; busy: boolean; onOpen: (order: WorkOrder) => void;
}) {
  if (items.length === 0) return <p className="card empty">{fr.emptyWorkOrders}</p>;
  const labels = new Map(machines.map((machine) => [machine.id, machineLabel(machine)]));
  const label = (item: WorkOrder) => labels.get(item.equipmentId) ?? item.equipmentId;
  return (
    <DataTable title={fr.siteWorkOrders} count={fr.count(items.length, 'ordre de travail', 'ordres de travail')} items={items}
      columns={[
        { title: fr.equipmentField, cell: (item) => <strong>{label(item)}</strong> },
        { title: fr.kind, cell: (item) => fr.kindLabels[item.kind] },
        { title: fr.assignee, cell: (item) => (item.assigneeId ? fr.assigned : fr.notAssigned) },
        { title: fr.priority, cell: (item) => <Badge tone={levelTones[item.priority]}>{fr.severityLabels[item.priority]}</Badge> },
        { title: fr.status, cell: (item) => <Badge tone={statusTones[item.status]}>{fr.workOrderStatusLabels[item.status]}</Badge> },
        { title: fr.plannedAt, cell: (item) => (item.plannedAt ? siteTime(item.plannedAt) : fr.notPlanned) },
        { title: fr.dueAt, cell: (item) => siteTime(item.dueAt) },
      ]}
      action={{ title: fr.open, cell: (item) => (
        <button type="button" className="link" disabled={busy}
          aria-label={`${fr.open} : ${label(item)}, ${fr.kindLabels[item.kind]}, ${siteTime(item.dueAt)}`} onClick={() => onOpen(item)}>
          {fr.open}<Icon name="chevron" />
        </button>
      ) }} />
  );
}

export function WorkOrderDetail({ order, technicians, source }: Opened & { source?: InterventionRequest }) {
  return (
    <section className="card" aria-label={fr.workOrder}>
      <p className="badges">
        <Badge tone={statusTones[order.status]}>{fr.workOrderStatusLabels[order.status]}</Badge>
        <Badge tone={levelTones[order.priority]}>{fr.severityLabels[order.priority]}</Badge>
      </p>
      <Details entries={[
        [fr.sourceRequest, order.requestId ? source?.symptom ?? order.requestId : fr.noSourceRequest],
        [fr.kind, fr.kindLabels[order.kind]],
        [fr.priority, fr.severityLabels[order.priority]],
        [fr.status, fr.workOrderStatusLabels[order.status]],
        [fr.dueAt, siteTime(order.dueAt)],
        [fr.assignee, order.assigneeId
          ? technicians.find((item) => item.id === order.assigneeId)?.email ?? order.assigneeId : fr.notAssigned],
        [fr.plannedAt, order.plannedAt ? siteTime(order.plannedAt) : fr.notPlanned],
      ]} />
    </section>
  );
}

export function WorkOrders(props: SectionProps) {
  const { busy, error, notice, report, run } = useTasks(props);
  const [status, setStatus] = useState<WorkOrderStatus>('NEW');
  const [items, setItems] = useState<WorkOrder[]>();
  const [machines, setMachines] = useState<MachineSummary[]>([]);
  const [accepted, setAccepted] = useState<InterventionRequest[]>([]);
  const [page, setPage] = useState<'list' | 'new' | Opened>('list');
  const [invalid, setInvalid] = useState<string>();
  const [changes, setChanges] = useState(0);

  function fail(failure: unknown, uncertain = connectionError()) {
    report(workOrderFailure(failure, uncertain));
    // The role, the site or the order was withdrawn: what is displayed can no longer be trusted.
    if (failure instanceof ApiError && (failure.status === 403 || failure.code === 'WORK_ORDER_NOT_FOUND')) {
      setItems(undefined);
      setPage('list');
    }
  }

  function load(next: WorkOrderStatus) {
    setStatus(next);
    setItems(undefined);
    return run(async (call) => {
      const orders = await call((session, keep) => listWorkOrders(session, keep, next));
      const scope = await call(listMachines);
      const requests = await call((session, keep) => listInterventionRequests(session, keep, 'ACCEPTED'));
      setItems(orders);
      setMachines(scope);
      setAccepted(requests);
    }, fail);
  }

  const loadOnOpen = useEffectEvent(load);
  useEffect(() => { void loadOnOpen('NEW'); }, []);

  function show(next: typeof page) {
    setPage(next);
    setInvalid(undefined);
    report('');
  }

  function open(order: WorkOrder) {
    void run(async (call) => setPage(await readOpened(call, order.id)), fail);
  }

  function send(work: (call: Call) => Promise<void>) {
    setInvalid(undefined);
    void run(work, (failure) => fail(failure, fr.workOrderUncertain), true);
  }

  function refuse(form: HTMLFormElement, refusal: Refusal) {
    report(refusal.message);
    setInvalid(refusal.field);
    form.querySelector<HTMLElement>(`[name="${refusal.field}"]`)?.focus();
  }

  function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const input = readWorkOrder(new FormData(event.currentTarget), accepted);
    if ('message' in input) {
      refuse(event.currentTarget, input);
      return;
    }
    send(async (call) => {
      const created = await call((session, keep) => createWorkOrder(session, keep, input));
      if (status === 'NEW') {
        setItems((list) => list && [...list, created].sort((a, b) => Date.parse(a.dueAt) - Date.parse(b.dueAt)));
      }
      setPage('list');
      report('', fr.workOrderCreated);
    });
  }

  function change(id: string, command: (call: Call) => Promise<WorkOrder>, success: string) {
    send(async (call) => {
      const { changed, reloaded, message } = await changeOrReload(call, id, () => command(call));
      const current = changed ?? reloaded?.order;
      setChanges((count) => count + 1);
      setItems((list) => current && list?.map((item) => (item.id === id ? current : item)).filter((item) => item.status === status));
      setPage(reloaded ?? 'list');
      report(message ?? '', changed && success);
    });
  }

  function plan(event: FormEvent<HTMLFormElement>, order: WorkOrder) {
    event.preventDefault();
    const input = readPlanning(new FormData(event.currentTarget), order.version);
    if ('message' in input) {
      refuse(event.currentTarget, input);
      return;
    }
    change(order.id, (call) => call((session, keep) => assignWorkOrder(session, keep, order.id, input)), fr.workOrderPlanned);
  }

  function end(order: WorkOrder, command: 'cancel' | 'interrupt', reason: string) {
    change(order.id, (call) => call((session, keep) =>
      endWorkOrder(session, keep, order.id, command, { version: order.version, reason })),
    command === 'cancel' ? fr.workOrderCancelled : fr.workOrderInterrupted);
  }

  const feedback = <Feedback busy={busy} error={error} notice={notice} />;
  const back = { label: fr.workOrders, disabled: busy, onClick: () => show('list') };
  if (page === 'new') {
    return (
      <>
        <PageHeader key="new" title={fr.newWorkOrderTitle} intro={fr.newWorkOrderIntro} back={back} />
        {feedback}
        <div className="columns">
          <WorkOrderForm machines={machines} accepted={accepted} busy={busy} invalid={invalid} onSubmit={create} onCancel={back.onClick} />
          <Notice tone="blue" title={fr.directCreation}>{fr.directCreationNotice}</Notice>
        </div>
      </>
    );
  }
  if (page !== 'list') {
    const { order, technicians } = page;
    const machine = machines.find((item) => item.id === order.equipmentId);
    return (
      <>
        <PageHeader key={order.id} title={fr.workOrder} intro={machine ? machineLabel(machine) : order.equipmentId} back={back} />
        {feedback}
        <div className="columns">
          <div>
            <WorkOrderDetail order={order} technicians={technicians} source={accepted.find((item) => item.id === order.requestId)} />
            {/* A new key drops the values chosen on the stale order, which the new version would otherwise carry. */}
            <PlanningForm key={changes} order={order} technicians={technicians} busy={busy} invalid={invalid} onSubmit={(event) => plan(event, order)} />
          </div>
          <div>
            {(order.status === 'NEW' || order.status === 'PLANNED') && <Notice tone="blue" title={fr.sync}>{fr.syncNotice}</Notice>}
            <EndForm status={order.status} busy={busy} onEnd={(command, reason) => end(order, command, reason)} />
          </div>
        </div>
      </>
    );
  }
  return (
    <>
      <PageHeader key="list" title={fr.workOrders} intro={fr.workOrdersIntro} action={(
        <div className="actions">
          <button className="secondary" disabled={busy} onClick={() => load(status)}>{fr.refresh}</button>
          <button disabled={busy || !items} onClick={() => show('new')}><Icon name="plus" />{fr.newWorkOrder}</button>
        </div>
      )} />
      <Tabs label={fr.workOrdersByStatus} values={WorkOrderStatus} labels={fr.workOrderStatusLabels} value={status} disabled={busy} onChange={load} />
      {feedback}
      {items && <WorkOrderTable items={items} machines={machines} busy={busy} onOpen={open} />}
    </>
  );
}

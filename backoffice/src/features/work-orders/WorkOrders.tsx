import { useEffect, useEffectEvent, useState, type FormEvent } from 'react';
import { fr } from '../../app/fr';
import {
  ApiError, createWorkOrder, listInterventionRequests, listMachines, listWorkOrders, WorkOrderStatus,
  type InterventionRequest, type MachineSummary, type WorkOrder,
} from '../../shared/api';
import { connectionError, useTasks, type SectionProps } from '../../shared/section';
import { siteTime } from '../../shared/siteTime';
import { Badge, DataTable, Feedback, Icon, levelTones, machineLabel, Notice, PageHeader, Tabs, type Tone } from '../../shared/ui';
import { readWorkOrder, WorkOrderForm } from './WorkOrderForms';

const statusTones: Record<WorkOrderStatus, Tone> = {
  NEW: 'blue', PLANNED: 'green', IN_PROGRESS: 'blue', WAITING_PART: 'amber', CANCELLED: 'neutral',
};

export function workOrderFailure(failure: unknown, uncertain = fr.workOrderUncertain) {
  if (failure instanceof ApiError) {
    if (failure.status === 403) return fr.workOrdersForbidden;
    if (['EQUIPMENT_NOT_FOUND', 'REQUEST_NOT_FOUND', 'REQUEST_NOT_ACCEPTED'].includes(failure.code ?? '')) {
      return fr.workOrderSourceChanged;
    }
    if (failure.status === 400) return fr.workOrderInvalid;
  }
  return uncertain;
}

export function WorkOrderTable({ items, machines }: { items: WorkOrder[]; machines: MachineSummary[] }) {
  if (items.length === 0) return <p className="card empty">{fr.emptyWorkOrders}</p>;
  const labels = new Map(machines.map((machine) => [machine.id, machineLabel(machine)]));
  return (
    <DataTable title={fr.siteWorkOrders} count={fr.count(items.length, 'ordre de travail', 'ordres de travail')} items={items}
      columns={[
        { title: fr.equipmentField, cell: (item) => <strong>{labels.get(item.equipmentId) ?? item.equipmentId}</strong> },
        { title: fr.kind, cell: (item) => fr.kindLabels[item.kind] },
        { title: fr.assignee, cell: (item) => (item.assigneeId ? fr.assigned : fr.notAssigned) },
        { title: fr.priority, cell: (item) => <Badge tone={levelTones[item.priority]}>{fr.severityLabels[item.priority]}</Badge> },
        { title: fr.status, cell: (item) => <Badge tone={statusTones[item.status]}>{fr.workOrderStatusLabels[item.status]}</Badge> },
        { title: fr.plannedAt, cell: (item) => (item.plannedAt ? siteTime(item.plannedAt) : fr.notPlanned) },
        { title: fr.dueAt, cell: (item) => siteTime(item.dueAt) },
      ]} />
  );
}

export function WorkOrders(props: SectionProps) {
  const { busy, error, notice, report, run } = useTasks(props);
  const [status, setStatus] = useState<WorkOrderStatus>('NEW');
  const [items, setItems] = useState<WorkOrder[]>();
  const [machines, setMachines] = useState<MachineSummary[]>([]);
  const [accepted, setAccepted] = useState<InterventionRequest[]>([]);
  const [page, setPage] = useState<'list' | 'new'>('list');
  const [invalid, setInvalid] = useState<string>();

  function fail(failure: unknown, uncertain = connectionError()) {
    report(workOrderFailure(failure, uncertain));
    // The role was withdrawn: what is displayed can no longer be trusted.
    if (failure instanceof ApiError && failure.status === 403) {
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

  function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const input = readWorkOrder(new FormData(event.currentTarget), accepted);
    if ('message' in input) {
      report(input.message);
      setInvalid(input.field);
      event.currentTarget.querySelector<HTMLElement>(`[name="${input.field}"]`)?.focus();
      return;
    }
    setInvalid(undefined);
    void run(async (call) => {
      const created = await call((session, keep) => createWorkOrder(session, keep, input));
      if (status === 'NEW') {
        setItems((list) => list && [...list, created].sort((a, b) => Date.parse(a.dueAt) - Date.parse(b.dueAt)));
      }
      setPage('list');
      report('', fr.workOrderCreated);
    }, (failure) => fail(failure, fr.workOrderUncertain), true);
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
      {items && <WorkOrderTable items={items} machines={machines} />}
    </>
  );
}

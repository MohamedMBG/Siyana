import { useEffect, useEffectEvent, useState } from 'react';
import { fr } from '../../app/fr';
import { ApiError, listMachines, type MachineSummary } from '../../shared/api';
import { connectionError, useTasks, type SectionProps } from '../../shared/section';
import { DataTable, Feedback, machineLabel, PageHeader } from '../../shared/ui';
import { MachineLabel } from './MachineLabel';

export function Equipment(props: SectionProps) {
  const { busy, error, notice, report, run } = useTasks(props);
  const [items, setItems] = useState<MachineSummary[]>();
  const [labelled, setLabelled] = useState<MachineSummary>();

  function load() {
    return run(async (call) => setItems(await call(listMachines)), (failure) => {
      const denied = failure instanceof ApiError && failure.code === 'ACCESS_DENIED';
      if (denied) setItems(undefined);
      report(denied ? fr.equipmentForbidden : connectionError());
    });
  }

  const loadOnOpen = useEffectEvent(load);
  useEffect(() => { void loadOnOpen(); }, []);

  if (labelled) return <MachineLabel machine={labelled} onBack={() => setLabelled(undefined)} />;
  return (
    <>
      <PageHeader title={fr.equipment} intro={fr.equipmentIntro}
        action={<button className="secondary" disabled={busy} onClick={load}>{fr.refresh}</button>} />
      <Feedback busy={busy} error={error} notice={notice} />
      {items?.length === 0 && <p className="card empty">{fr.emptyEquipment}</p>}
      {items && items.length > 0 && (
        <DataTable title={fr.equipment} count={fr.count(items.length, 'équipement', 'équipements')} items={items} columns={[
          { title: fr.equipmentName, cell: (item) => <strong>{item.name}</strong> },
          { title: fr.equipmentCode, cell: (item) => item.code },
        ]} action={{
          title: fr.machineLabelTitle,
          cell: (item) => (
            <button type="button" className="secondary" aria-label={fr.openMachineLabel(machineLabel(item))}
              onClick={() => setLabelled(item)}>{fr.machineQr}</button>
          ),
        }} />
      )}
    </>
  );
}

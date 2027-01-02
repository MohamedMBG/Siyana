import { encode } from 'uqr';
import { fr } from '../../app/fr';
import type { MachineSummary } from '../../shared/api';
import { PageHeader } from '../../shared/ui';

// The QR holds the machine UUID and nothing else: the code can change, the UUID never does (ADR-042).
export function MachineQr({ id }: { id: string }) {
  const { data, size } = encode(id, { ecc: 'Q', border: 4 });
  const modules = data.flatMap((row, y) => row.map((dark, x) => (dark ? `M${x} ${y}h1v1h-1z` : ''))).join('');
  return (
    <svg role="img" aria-label={fr.machineQr} viewBox={`0 0 ${size} ${size}`} shapeRendering="crispEdges">
      <rect width={size} height={size} fill="#fff" />
      <path d={modules} fill="#000" />
    </svg>
  );
}

export function MachineLabel({ machine, onBack }: { machine: MachineSummary; onBack: () => void }) {
  return (
    <>
      <PageHeader title={fr.machineLabelTitle} intro={fr.machineLabelIntro}
        back={{ label: fr.equipment, disabled: false, onClick: onBack }}
        action={<button type="button" onClick={() => window.print()}>{fr.print}</button>} />
      <section className="card machine-label" aria-label={fr.machineLabelTitle}>
        <MachineQr id={machine.id} />
        <strong>{machine.code}</strong>
        <span>{machine.name}</span>
      </section>
    </>
  );
}

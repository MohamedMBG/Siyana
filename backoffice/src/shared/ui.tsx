import { useEffect, useRef, useState, useSyncExternalStore, type ComponentProps, type ReactNode } from 'react';
import { fr } from '../app/fr';
import type { MachineSummary } from './api';

// Stroke paths of the approved interface, drawn in the box given by width and height.
const icons = {
  machine: [18, 20, 'M0 4L9 0L18 4L18 16L9 20L0 16L0 4M0 4L9 8L18 4M9 8L9 20M4.5 2L13.5 6'],
  request: [14, 18, 'M0 0L10 0L14 4L14 18L0 18L0 0M9 0L9 5L14 5M3 9L11 9M3 13L9 13'],
  jobs: [18, 18, 'M6 2L2 2C.9 2 0 2.9 0 4L0 18L18 18L18 4C18 2.9 17.1 2 16 2L12 2M6 0L12 0L12 5L6 5L6 0M5 11L7 13L12 8'],
  check: [14, 10, 'M0 6L4 10L14 0'],
  calendar: [18, 18, 'M0 3L18 3L18 18L0 18L0 3M0 8L18 8M5 0L5 5M13 0L13 5'],
  exit: [17, 18, 'M7 0L0 0L0 18L7 18M4 9L17 9M13 5L17 9L13 13'],
  plus: [14, 14, 'M7 0L7 14M0 7L14 7'],
  chevron: [6, 12, 'M0 0L6 6L0 12'],
  back: [6, 12, 'M6 0L0 6L6 12'],
  menu: [16, 12, 'M0 0L16 0M0 6L16 6M0 12L16 12'],
  info: [20, 20, 'M10 20C15.52 20 20 15.52 20 10C20 4.48 15.52 0 10 0C4.48 0 0 4.48 0 10C0 15.52 4.48 20 10 20M10 9L10 15M10 5L10.1 5'],
  alert: [18.62, 16.54, 'M8.31.54C8.53.2 8.91 0 9.31 0C9.71 0 10.09.2 10.31.54L18.31 14.54C18.64 14.9 18.71 15.44 18.49 15.88C18.27 16.32 17.8 16.58 17.31 16.54L1.31 16.54C.82 16.58.35 16.32.13 15.88C-.09 15.44-.02 14.9.31 14.54L8.31.54M9.31 5.54L9.31 9.54M9.31 12.54L9.41 12.54'],
  eye: [20, 12, 'M0 6C0 6 4 0 10 0C16 0 20 6 20 6C20 6 16 12 10 12C4 12 0 6 0 6M10 9C11.66 9 13 7.66 13 6C13 4.34 11.66 3 10 3C8.34 3 7 4.34 7 6C7 7.66 8.34 9 10 9'],
} as const;

export type IconName = keyof typeof icons;

export function Icon({ name }: { name: IconName }) {
  const [width, height, path] = icons[name];
  return (
    <svg className="icon" aria-hidden="true" width={width + 2} height={height + 2} viewBox={`-1 -1 ${width + 2} ${height + 2}`}>
      <path d={path} />
    </svg>
  );
}

export function Logo() {
  return (
    <svg className="logo" role="img" aria-label={fr.productName} viewBox="0 0 44 44">
      <rect width="44" height="44" rx="9.6" />
      <path transform="translate(11 9.97)" d="M15.47 0L5.84 0L0 5.84L0 7.56L3.78 11.34L13.06 11.34L17.53 15.81L17.53 17.88L11.34 24.06L1.38 24.06" />
      <rect className="signal" x="30.94" y="7.9" width="4.13" height="4.13" />
    </svg>
  );
}

export type Tone = 'neutral' | 'blue' | 'green' | 'amber' | 'red';

export function Badge({ tone, children }: { tone: Tone; children: ReactNode }) {
  return <span className={`badge ${tone}`}>{children}</span>;
}

export const levelTones: Record<'LOW' | 'NORMAL' | 'HIGH' | 'CRITICAL', Tone> = {
  LOW: 'neutral', NORMAL: 'neutral', HIGH: 'amber', CRITICAL: 'red',
};

export function Notice({ tone, id, role, title, children }: {
  tone: 'blue' | 'green' | 'red'; id?: string; role?: 'alert' | 'status'; title?: string; children: ReactNode;
}) {
  return (
    <div className={`notice ${tone}`} id={id} role={role}>
      <Icon name={tone === 'red' ? 'alert' : tone === 'green' ? 'check' : 'info'} />
      <div>{title && <strong>{title}</strong>}<p>{children}</p></div>
    </div>
  );
}

// What a form refuses before any request: the name of the field and the message to show.
export type Refusal = { field: string; message: string };

export const formErrorId = 'form-error';

// The outcome of the last action of a page. A form ties its refused field to the error with fieldError.
export function Feedback({ busy, error, notice }: { busy: boolean; error: string; notice?: string }) {
  return (
    <>
      {error && <Notice tone="red" id={formErrorId} role="alert">{error}</Notice>}
      {notice && <Notice tone="green" role="status">{notice}</Notice>}
      {busy && <p role="status">{fr.loading}</p>}
    </>
  );
}

// Marks the control of a refused field and ties it to the alert, keeping the description it already had.
export function fieldError(invalid: string | undefined, field: string, described?: string) {
  if (invalid !== field) return described ? { 'aria-describedby': described } : {};
  return { 'aria-invalid': true as const, 'aria-describedby': [described, formErrorId].filter(Boolean).join(' ') };
}

function subscribeToConnection(onChange: () => void) {
  window.addEventListener('online', onChange);
  window.addEventListener('offline', onChange);
  return () => {
    window.removeEventListener('online', onChange);
    window.removeEventListener('offline', onChange);
  };
}

export function useOnline() {
  return useSyncExternalStore(subscribeToConnection, () => navigator.onLine, () => true);
}

// Sends data: unavailable offline, while the fields stay editable.
export function SendButton(props: ComponentProps<'button'>) {
  const online = useOnline();
  return <button {...props} disabled={props.disabled || !online} />;
}

export const machineLabel = (machine: MachineSummary) => `${machine.code} — ${machine.name}`;

// Mirrors the server rule of every reason: one line of 1 to 1,000 characters (ADR-037, ADR-038).
export function readReason(value: string) {
  const reason = value.trim();
  return reason && [...reason].length <= 1000 && !/\p{Cc}/u.test(reason) ? reason : null;
}

export function ReasonForm({ title, intro, label, busy, actions, children }: {
  title: string; intro?: string; label: string; busy: boolean;
  actions: { label: string; danger?: boolean; disabled?: boolean; onConfirm: (reason: string) => void }[];
  children?: ReactNode;
}) {
  const [invalid, setInvalid] = useState(false);
  const input = useRef<HTMLInputElement>(null);
  function confirm(onConfirm: (reason: string) => void) {
    const reason = readReason(input.current?.value ?? '');
    setInvalid(!reason);
    if (reason) onConfirm(reason);
    else input.current?.focus();
  }
  // No button submits the form: Enter in the reason must not pick an action.
  return (
    <form className="card" noValidate onSubmit={(event) => event.preventDefault()}>
      <h2>{title}</h2>
      {intro && <p>{intro}</p>}
      <label>{label}{' '}
        <input ref={input} name="reason" required disabled={busy} aria-invalid={invalid} aria-describedby="reason-rule" />
      </label>
      <p className="hint" id="reason-rule" role={invalid ? 'alert' : undefined}>
        {invalid ? fr.missingReason : fr.reasonRule}
      </p>
      {children}
      <div className="actions">
        {actions.map((action) => (
          <SendButton key={action.label} type="button" className={action.danger ? 'danger' : undefined} disabled={busy || action.disabled}
            onClick={() => confirm(action.onConfirm)}>{action.label}</SendButton>
        ))}
      </div>
    </form>
  );
}

// The title takes the focus when its page opens, so that keyboard and screen reader users follow the change.
export function PageHeader({ title, intro, back, action }: {
  title: string; intro: string; back?: { label: string; disabled: boolean; onClick: () => void }; action?: ReactNode;
}) {
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => heading.current?.focus(), []);
  return (
    <header className="page-header">
      <div>
        {back && (
          <button type="button" className="link" disabled={back.disabled} onClick={back.onClick}><Icon name="back" />{back.label}</button>
        )}
        <h1 ref={heading} tabIndex={-1}>{title}</h1>
        <p>{intro}</p>
      </div>
      {action}
    </header>
  );
}

export function Tabs<T extends string>({ label, values, labels, value, disabled, onChange }: {
  label: string; values: readonly T[]; labels: Record<T, string>; value: T; disabled: boolean; onChange: (value: T) => void;
}) {
  return (
    <div className="tabs" role="group" aria-label={label}>
      {values.map((item) => (
        <button key={item} type="button" aria-pressed={item === value} disabled={disabled} onClick={() => onChange(item)}>{labels[item]}</button>
      ))}
    </div>
  );
}

export type Column<T> = { title: string; cell: (item: T) => ReactNode };

// Rows become cards on a phone. Browsers drop the table semantics once `display` changes, hence the explicit roles.
export function DataTable<T extends { id: string }>({ title, count, items, columns, action }: {
  title: string; count: string; items: T[]; columns: Column<T>[]; action?: Column<T>;
}) {
  return (
    <section className="card table-card" aria-label={title}>
      <h2>{title}</h2>
      <p>{count}</p>
      <table role="table">
        <thead role="rowgroup">
          <tr role="row">
            {columns.map((column) => <th key={column.title} role="columnheader" scope="col">{column.title}</th>)}
            {action && <th role="columnheader" scope="col"><span className="visually-hidden">{action.title}</span></th>}
          </tr>
        </thead>
        <tbody role="rowgroup">
          {items.map((item) => (
            <tr key={item.id} role="row">
              {columns.map((column) => <td key={column.title} role="cell" data-label={column.title}>{column.cell(item)}</td>)}
              {action && <td role="cell">{action.cell(item)}</td>}
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}

export function Details({ entries }: { entries: [string, ReactNode][] }) {
  return <dl>{entries.map(([term, value]) => <div key={term}><dt>{term}</dt><dd>{value}</dd></div>)}</dl>;
}

export function PasswordField({ label, name, autoComplete, describedBy }: {
  label: string; name: string; autoComplete: 'current-password' | 'new-password'; describedBy?: string;
}) {
  const [visible, setVisible] = useState(false);
  return (
    <div className="password">
      <label>{label}{' '}
        <input name={name} type={visible ? 'text' : 'password'} autoComplete={autoComplete} aria-describedby={describedBy} required />
      </label>
      <button type="button" aria-label={fr.showPassword(label)} aria-pressed={visible} onClick={() => setVisible(!visible)}><Icon name="eye" /></button>
    </div>
  );
}

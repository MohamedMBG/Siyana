import { useEffect, useState, type FormEvent } from 'react';
import {
  AccountChanged, ApiError, changePassword, closeSession, listMachines, login, passwordChangeRequired,
  refresh, unauthorized, type MachineSummary, type Session,
} from '../shared/api';
import { Requests } from '../features/requests/Requests';
import { fr } from './fr';

function connectionError(onlineMessage = fr.unavailable) {
  return navigator.onLine ? onlineMessage : fr.offline;
}

export function failureMessage(failure: unknown) {
  if (failure instanceof ApiError && failure.status === 429) return fr.throttled;
  if (failure instanceof ApiError && failure.status === 400) return fr.invalidInput;
  return connectionError();
}

// Mirrors the server policy of ADR-034 so that most mistakes do not spend a throttled attempt.
export function passwordProblem(currentPassword: string, newPassword: string, confirmation: string) {
  if (newPassword.trim().length === 0 || newPassword.length < 12 ||
    new TextEncoder().encode(newPassword).length > 72) return fr.passwordLength;
  if (newPassword === currentPassword) return fr.passwordUnchanged;
  if (newPassword !== confirmation) return fr.passwordMismatch;
  return '';
}

// Besides PASSWORD_POLICY, the form can only cause a 400 with a current password that cannot match:
// CURRENT_PASSWORD_INVALID, or INVALID_REQUEST when it is blank or longer than 72 bytes.
export function passwordFailureMessage(failure: unknown) {
  if (failure instanceof ApiError && failure.status === 400) {
    return failure.code === 'PASSWORD_POLICY' ? fr.passwordPolicy : fr.currentPasswordInvalid;
  }
  return failureMessage(failure);
}

type View = 'equipment' | 'requests';

export function SectionNavigation({ view, busy, show, signOut }: {
  view: View;
  busy: boolean;
  show: (view: View) => void;
  signOut: () => void;
}) {
  return (
    <nav aria-label={fr.navigation}>
      <button aria-pressed={view === 'equipment'} disabled={busy} onClick={() => show('equipment')}>{fr.equipment}</button>{' '}
      <button aria-pressed={view === 'requests'} disabled={busy} onClick={() => show('requests')}>{fr.requests}</button>{' '}
      <button disabled={busy} onClick={signOut}>{fr.signOut}</button>
    </nav>
  );
}

export function App() {
  const [session, setSession] = useState<Session>();
  const [items, setItems] = useState<MachineSummary[]>();
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const [view, setView] = useState<View>('equipment');
  const [submittingRequest, setSubmittingRequest] = useState(false);

  function endSession(message: string) {
    setSession(undefined);
    setItems(undefined);
    setView('equipment');
    setError(message);
  }

  async function showEquipment(current: Session) {
    setItems(await listMachines(current, setSession));
  }

  function requirePasswordChange() {
    setSession((current) => current && { ...current, passwordChangeRequired: true });
    setItems(undefined);
  }

  async function enter(current: Session) {
    setSession(current);
    if (!current.passwordChangeRequired) await showEquipment(current);
  }

  function sessionFailure(failure: unknown) {
    if (failure instanceof AccountChanged) {
      endSession(fr.accountChanged);
    } else if (unauthorized(failure)) {
      endSession(fr.rejected);
    } else if (passwordChangeRequired(failure)) {
      requirePasswordChange();
    } else {
      return false;
    }
    return true;
  }

  function showFailure(failure: unknown, message = failureMessage) {
    if (!sessionFailure(failure)) setError(message(failure));
  }

  function show(next: typeof view) {
    setView(next);
    setError('');
  }

  useEffect(() => {
    let active = true;
    async function restore() {
      try {
        const current = await refresh();
        if (!active) return;
        setSession(current);
        if (current.passwordChangeRequired) return;
        const items = await listMachines(current, (renewed) => {
          if (active) setSession(renewed);
        });
        if (active) setItems(items);
      } catch (failure) {
        if (!active) return;
        if (unauthorized(failure) || failure instanceof AccountChanged) {
          setSession(undefined);
          setItems(undefined);
        } else if (passwordChangeRequired(failure)) {
          requirePasswordChange();
        } else {
          setError(connectionError());
        }
      } finally {
        if (active) setBusy(false);
      }
    }
    void restore();
    return () => { active = false; };
  }, []);

  async function signIn(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    setBusy(true);
    setError('');
    try {
      const current = await login(String(data.get('email')), String(data.get('password')));
      form.reset();
      await enter(current);
    } catch (failure) {
      showFailure(failure);
    } finally {
      setBusy(false);
    }
  }

  async function submitPasswordChange(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!session) return;
    const form = event.currentTarget;
    const data = new FormData(form);
    const currentPassword = String(data.get('currentPassword'));
    const newPassword = String(data.get('newPassword'));
    const problem = passwordProblem(currentPassword, newPassword, String(data.get('confirmation')));
    setError(problem);
    if (problem) return;
    setBusy(true);
    let current = session;
    try {
      await changePassword(current, (renewed) => {
        current = renewed;
        setSession(renewed);
      }, { currentPassword, newPassword });
      await enter({ ...current, passwordChangeRequired: false });
    } catch (failure) {
      showFailure(failure, passwordFailureMessage);
    } finally {
      form.reset();
      setBusy(false);
    }
  }

  async function refreshList() {
    if (!session) return;
    setBusy(true);
    setError('');
    try {
      await showEquipment(session);
    } catch (failure) {
      showFailure(failure);
    } finally {
      setBusy(false);
    }
  }

  async function signOut() {
    if (!session) return;
    setBusy(true);
    setError('');
    try {
      await closeSession(session);
      endSession('');
    } catch (failure) {
      if (failure instanceof AccountChanged) endSession(fr.accountChanged);
      else setError(connectionError(fr.signOutFailed));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <header>{fr.productName}</header>
      <main>
        <h1>{fr.heading}</h1>
        {error && <p role="alert">{error}</p>}
        {busy && <p role="status">{fr.loading}</p>}
        {session?.passwordChangeRequired ? (
          <section aria-labelledby="password-title">
            <h2 id="password-title">{fr.passwordChange}</h2>
            <p>{fr.passwordChangeRequired}</p>
            <form onSubmit={submitPasswordChange}>
              <label>{fr.currentPassword} <input name="currentPassword" type="password" autoComplete="current-password" required /></label>
              <label>
                {fr.newPassword}{' '}
                <input name="newPassword" type="password" autoComplete="new-password" aria-describedby="password-rule" required />
              </label>
              <p id="password-rule">{fr.passwordRule}</p>
              <label>{fr.confirmPassword} <input name="confirmation" type="password" autoComplete="new-password" required /></label>
              <button type="submit" disabled={busy}>{fr.passwordChange}</button>
            </form>
            <button disabled={busy} onClick={signOut}>{fr.signOut}</button>
          </section>
        ) : session ? (
          <>
            <SectionNavigation view={view} busy={busy || submittingRequest} show={show} signOut={signOut} />
            {view === 'requests' ? (
              <Requests session={session} keep={setSession} onSessionFailure={sessionFailure}
                onSubmittingChange={setSubmittingRequest} />
            ) : (
              <section aria-labelledby="equipment-title">
                <h2 id="equipment-title">{fr.equipment}</h2>
                <button disabled={busy} onClick={refreshList}>{fr.refresh}</button>
                {items?.length === 0 && <p>{fr.emptyEquipment}</p>}
                {items && items.length > 0 && (
                  <ul>{items.map((item) => <li key={item.id}>{item.code} — {item.name}</li>)}</ul>
                )}
              </section>
            )}
          </>
        ) : (
          <form onSubmit={signIn}>
            <label>{fr.email} <input name="email" type="email" autoComplete="username" required /></label>
            <label>{fr.password} <input name="password" type="password" autoComplete="current-password" required /></label>
            <button type="submit" disabled={busy}>{fr.signIn}</button>
          </form>
        )}
      </main>
    </>
  );
}

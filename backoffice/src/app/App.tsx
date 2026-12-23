import { useEffect, useState, type FormEvent } from 'react';
import {
  AccountChanged, ApiError, closeSession, equipmentSession, login, refresh, unauthorized,
  type Equipment, type Session,
} from '../shared/api';
import { fr } from './fr';

function connectionError(onlineMessage = fr.unavailable) {
  return navigator.onLine ? onlineMessage : fr.offline;
}

export function failureMessage(failure: unknown) {
  if (failure instanceof ApiError && failure.status === 429) return fr.throttled;
  if (failure instanceof ApiError && failure.status === 400) return fr.invalidInput;
  return connectionError();
}

export function App() {
  const [session, setSession] = useState<Session>();
  const [items, setItems] = useState<Equipment[]>();
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');

  function endSession(message: string) {
    setSession(undefined);
    setItems(undefined);
    setError(message);
  }

  async function showEquipment(current: Session) {
    const loaded = await equipmentSession(current);
    setSession(loaded.session);
    setItems(loaded.items);
  }

  function showFailure(failure: unknown) {
    if (failure instanceof AccountChanged) {
      endSession(fr.accountChanged);
    } else if (unauthorized(failure)) {
      endSession(fr.rejected);
    } else {
      setError(failureMessage(failure));
    }
  }

  useEffect(() => {
    let active = true;
    async function restore() {
      try {
        const current = await refresh();
        if (!active) return;
        setSession(current);
        const loaded = await equipmentSession(current);
        if (!active) return;
        setSession(loaded.session);
        setItems(loaded.items);
      } catch (failure) {
        if (!active) return;
        if (unauthorized(failure) || failure instanceof AccountChanged) {
          setSession(undefined);
          setItems(undefined);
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
      setSession(current);
      await showEquipment(current);
    } catch (failure) {
      showFailure(failure);
    } finally {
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
        {session ? (
          <section aria-labelledby="equipment-title">
            <h2 id="equipment-title">{fr.equipment}</h2>
            <button disabled={busy} onClick={refreshList}>{fr.refresh}</button>{' '}
            <button disabled={busy} onClick={signOut}>{fr.signOut}</button>
            {items?.length === 0 && <p>{fr.emptyEquipment}</p>}
            {items && items.length > 0 && (
              <ul>{items.map((item) => <li key={item.id}>{item.name}</li>)}</ul>
            )}
          </section>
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

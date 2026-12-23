import { useEffect, useState, type FormEvent } from 'react';
import {
  AccountChanged, ApiError, equipmentSession, login, logout, refresh, renewSession, unauthorized,
  type Equipment,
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
  const [token, setToken] = useState<string>();
  const [items, setItems] = useState<Equipment[]>();
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');

  function endSession(message: string) {
    setToken(undefined);
    setItems(undefined);
    setError(message);
  }

  async function showEquipment(accessToken: string) {
    const session = await equipmentSession(accessToken);
    setToken(session.accessToken);
    setItems(session.items);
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
        const accessToken = await refresh();
        if (!active) return;
        setToken(accessToken);
        const session = await equipmentSession(accessToken);
        if (!active) return;
        setToken(session.accessToken);
        setItems(session.items);
      } catch (failure) {
        if (!active) return;
        if (unauthorized(failure) || failure instanceof AccountChanged) {
          setToken(undefined);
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
      const accessToken = await login(String(data.get('email')), String(data.get('password')));
      form.reset();
      setToken(accessToken);
      await showEquipment(accessToken);
    } catch (failure) {
      showFailure(failure);
    } finally {
      setBusy(false);
    }
  }

  async function refreshList() {
    if (!token) return;
    setBusy(true);
    setError('');
    try {
      await showEquipment(token);
    } catch (failure) {
      showFailure(failure);
    } finally {
      setBusy(false);
    }
  }

  async function signOut() {
    if (!token) return;
    setBusy(true);
    setError('');
    try {
      // Logout revokes the session of the shared cookie, so it must still be this tab's account.
      await renewSession(token);
      await logout();
      endSession('');
    } catch (failure) {
      if (failure instanceof AccountChanged) endSession(fr.accountChanged);
      else if (unauthorized(failure)) endSession('');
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
        {token ? (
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

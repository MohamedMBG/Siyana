import { useEffect, useState, type FormEvent } from 'react';
import { loadEquipment, login, logout, refresh, unauthorized, type Equipment } from '../shared/api';

export function App() {
  const [token, setToken] = useState<string>();
  const [items, setItems] = useState<Equipment[]>();
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');

  async function showEquipment(accessToken: string, retry = true) {
    try {
      setItems(await loadEquipment(accessToken));
    } catch (failure) {
      if (!unauthorized(failure) || !retry) throw failure;
      const next = await refresh();
      setToken(next);
      await showEquipment(next, false);
    }
  }

  function showFailure(failure: unknown) {
    if (unauthorized(failure)) {
      setToken(undefined);
      setItems(undefined);
      setError('Session expirée ou identifiants invalides.');
    } else {
      setError('Service indisponible. Réessayez.');
    }
  }

  useEffect(() => {
    let active = true;
    async function restore() {
      try {
        const accessToken = await refresh();
        if (!active) return;
        setToken(accessToken);
        const equipment = await loadEquipment(accessToken);
        if (active) setItems(equipment);
      } catch (failure) {
        if (!active) return;
        if (unauthorized(failure)) {
          setToken(undefined);
          setItems(undefined);
        } else {
          showFailure(failure);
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
    setBusy(true);
    setError('');
    try {
      await logout();
      setToken(undefined);
      setItems(undefined);
    } catch (failure) {
      showFailure(failure);
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <header>Siyana</header>
      <main>
        <h1>Back-office de maintenance</h1>
        {error && <p role="alert">{error}</p>}
        {busy && <p role="status">Chargement…</p>}
        {token ? (
          <section aria-labelledby="equipment-title">
            <h2 id="equipment-title">Équipements</h2>
            <button disabled={busy} onClick={refreshList}>Actualiser</button>{' '}
            <button disabled={busy} onClick={signOut}>Se déconnecter</button>
            {items?.length === 0 && <p>Aucun équipement disponible.</p>}
            {items && items.length > 0 && (
              <ul>{items.map((item) => <li key={item.id}>{item.name}</li>)}</ul>
            )}
          </section>
        ) : (
          <form onSubmit={signIn}>
            <label>Adresse e-mail <input name="email" type="email" autoComplete="username" required /></label>
            <label>Mot de passe <input name="password" type="password" autoComplete="current-password" required /></label>
            <button type="submit" disabled={busy}>Se connecter</button>
          </form>
        )}
      </main>
    </>
  );
}

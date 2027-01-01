import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import {
  AccountChanged, ApiError, changePassword, closeSession, login, passwordChangeRequired, refresh, unauthorized, type Session,
} from '../shared/api';
import { connectionError } from '../shared/section';
import { Icon, Logo, Notice, PasswordField, useOnline } from '../shared/ui';
import workshop from '../assets/atelier.webp';
import { fr } from './fr';
import { allowedSections, type Section } from './sections';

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

export function SectionNavigation({ sections, view, busy, show, signOut }: {
  sections: Section[];
  view: string;
  busy: boolean;
  show: (view: string) => void;
  signOut: () => void;
}) {
  const [open, setOpen] = useState(false);
  return (
    <header className="sidebar">
      <div className="brand">
        <Logo />
        <button className="menu" aria-expanded={open} aria-controls="sections" disabled={busy} onClick={() => setOpen(!open)}>
          <Icon name="menu" /><span className="visually-hidden">{fr.menu}</span>
        </button>
      </div>
      <nav id="sections" aria-label={fr.navigation} data-open={open}>
        {sections.map(({ id, icon, label }) => (
          <button key={id} aria-current={view === id ? 'page' : undefined} disabled={busy}
            onClick={() => { setOpen(false); show(id); }}><Icon name={icon} />{label}</button>
        ))}
        <button className="sign-out" disabled={busy} onClick={signOut}><Icon name="exit" />{fr.signOut}</button>
      </nav>
    </header>
  );
}

function Access({ title, intro, children }: { title: string; intro: string; children: ReactNode }) {
  return (
    <div className="access">
      <div className="showcase">
        <div className="brand"><Logo /><span aria-hidden="true">{fr.productName.toLowerCase()}</span></div>
        <p className="tagline">{fr.tagline}</p>
        <p>{fr.scope}</p>
        <img src={workshop} alt="" width="1100" height="733" />
      </div>
      <main>
        <h1>{title}</h1>
        <p>{intro}</p>
        {children}
      </main>
    </div>
  );
}

export function App() {
  const [session, setSession] = useState<Session>();
  const [sections, setSections] = useState<Section[]>();
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const [view, setView] = useState('equipment');
  const [submitting, setSubmitting] = useState(false);
  const online = useOnline();

  function endSession(message: string) {
    setSession(undefined);
    setSections(undefined);
    setView('equipment');
    setError(message);
  }

  function requirePasswordChange() {
    setSession((current) => current && { ...current, passwordChangeRequired: true });
    setSections(undefined);
  }

  async function enter(current: Session) {
    setSession(current);
    if (!current.passwordChangeRequired) setSections(await allowedSections(current, setSession));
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

  function show(next: string) {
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
        const allowed = await allowedSections(current, (renewed) => {
          if (active) setSession(renewed);
        });
        if (active) setSections(allowed);
      } catch (failure) {
        if (!active) return;
        if (unauthorized(failure) || failure instanceof AccountChanged) {
          setSession(undefined);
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

  const feedback = (
    <>
      {error && <Notice tone="red" role="alert">{error}</Notice>}
      {busy && <p role="status">{fr.loading}</p>}
    </>
  );
  if (!session) {
    return (
      <Access key="sign-in" title={fr.signInTitle} intro={fr.signInIntro}>
        {feedback}
        <form onSubmit={signIn}>
          <label>{fr.email} <input name="email" type="email" autoComplete="username" required /></label>
          <PasswordField label={fr.password} name="password" autoComplete="current-password" />
          <button type="submit" disabled={busy}>{fr.signIn}</button>
        </form>
        <p className="hint">{fr.passwordHelp}</p>
      </Access>
    );
  }
  if (session.passwordChangeRequired) {
    return (
      <Access key="password" title={fr.passwordChange} intro={fr.passwordChangeRequired}>
        {feedback}
        <form onSubmit={submitPasswordChange}>
          <PasswordField label={fr.currentPassword} name="currentPassword" autoComplete="current-password" />
          <PasswordField label={fr.newPassword} name="newPassword" autoComplete="new-password" describedBy="password-rule" />
          <p className="hint" id="password-rule">{fr.passwordRule}</p>
          <PasswordField label={fr.confirmPassword} name="confirmation" autoComplete="new-password" />
          <button type="submit" disabled={busy}>{fr.passwordChange}</button>
          <button type="button" className="secondary" disabled={busy} onClick={signOut}>{fr.signOut}</button>
        </form>
      </Access>
    );
  }
  const Page = sections?.find((section) => section.id === view)?.Page;
  return (
    <div className="shell">
      <SectionNavigation sections={sections ?? []} view={view} busy={busy || submitting} show={show} signOut={signOut} />
      <main>
        {!online && <Notice tone="red" role="alert" title={fr.connectionLost}>{fr.connectionLostNotice}</Notice>}
        {feedback}
        {Page && <Page session={session} keep={setSession} onSessionFailure={sessionFailure} onSubmittingChange={setSubmitting} />}
      </main>
    </div>
  );
}

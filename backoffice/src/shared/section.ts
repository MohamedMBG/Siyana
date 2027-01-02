import { useEffect, useRef, useState } from 'react';
import { fr } from '../app/fr';
import type { Session } from './api';

export type SectionProps = {
  session: Session;
  keep: (renewed: Session) => void;
  // Returns true when the failure ended or restricted the session and the app has handled it.
  onSessionFailure: (failure: unknown) => boolean;
  onSubmittingChange: (submitting: boolean) => void;
};

export type Call = <T>(operation: (session: Session, keep: (renewed: Session) => void) => Promise<T>) => Promise<T>;

export function connectionError(onlineMessage = fr.unavailable) {
  return navigator.onLine ? onlineMessage : fr.offline;
}

// Runs the requests of a page one task at a time. A session renewed by one call is passed on to the next,
// but not to the app once the page is closed: the session may have ended since.
export function useTasks({ session, keep, onSessionFailure, onSubmittingChange }: SectionProps) {
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const mounted = useRef(false);
  const locked = useRef(false);

  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  function report(problem: string, success = '') {
    setError(problem);
    setNotice(success);
  }

  async function run(work: (call: Call) => Promise<void>, fail: (failure: unknown) => void, sending = false) {
    if (locked.current) return;
    locked.current = true;
    let current = session;
    setBusy(true);
    report('');
    if (sending) onSubmittingChange(true);
    try {
      await work((operation) => operation(current, (renewed) => {
        current = renewed;
        if (mounted.current) keep(renewed);
      }));
    } catch (failure) {
      if (mounted.current && !onSessionFailure(failure)) fail(failure);
    } finally {
      locked.current = false;
      setBusy(false);
      if (sending) onSubmittingChange(false);
    }
  }

  return { busy, error, notice, report, run };
}

import { useCallback, useEffect, useRef, useState } from 'preact/hooks';
import {
  CHANGE_EVENT,
  STORAGE_KEY,
  emptyProgress,
  loadProgress,
  saveProgress,
  type ProgressData,
} from '../../lib/progress.ts';
import { toLocalDate, type LocalDate } from '../../lib/revision.ts';

export interface ProgressState {
  data: ProgressData;
  /** False during the build and the first render; true once storage was read. */
  ready: boolean;
  /** False when localStorage is blocked: changes last only until the page closes. */
  available: boolean;
  corrupted: boolean;
  today: LocalDate;
  update: (change: (data: ProgressData) => ProgressData) => void;
}

/**
 * Shared progress for every island on the page. Storage is read only in
 * useEffect, so the Astro build never touches localStorage.
 */
export function useProgress(): ProgressState {
  const [data, setData] = useState<ProgressData>(emptyProgress);
  const [ready, setReady] = useState(false);
  const [available, setAvailable] = useState(true);
  const [corrupted, setCorrupted] = useState(false);
  const [today, setToday] = useState<LocalDate>(() => toLocalDate());
  const latest = useRef<ProgressData>(data);

  useEffect(() => {
    const load = () => {
      const result = loadProgress();
      latest.current = result.data;
      setData(result.data);
      setAvailable(result.available);
      setCorrupted(result.corrupted);
      setToday(toLocalDate());
      setReady(true);
    };
    load();
    const onChange = (event: Event) => {
      const detail = (event as CustomEvent<ProgressData>).detail;
      if (detail) {
        latest.current = detail;
        setData(detail);
      }
    };
    const onStorage = (event: StorageEvent) => {
      if (event.key === null || event.key === STORAGE_KEY) load();
    };
    window.addEventListener(CHANGE_EVENT, onChange);
    window.addEventListener('storage', onStorage);
    return () => {
      window.removeEventListener(CHANGE_EVENT, onChange);
      window.removeEventListener('storage', onStorage);
    };
  }, []);

  const update = useCallback((change: (data: ProgressData) => ProgressData) => {
    const next = change(latest.current);
    if (next === latest.current) return;
    latest.current = next;
    setData(next);
    if (!saveProgress(next)) setAvailable(false);
  }, []);

  return { data, ready, available, corrupted, today, update };
}

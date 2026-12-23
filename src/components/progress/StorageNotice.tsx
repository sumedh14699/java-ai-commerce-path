import { withBase } from '../../lib/paths.ts';

interface Props {
  available: boolean;
  corrupted: boolean;
  /** Show the reminder that progress lives in this browser, even when storage works. */
  always?: boolean;
}

export default function StorageNotice({ available, corrupted, always = false }: Props) {
  if (!available) {
    return (
      <p class="notice notice--warning" role="alert">
        This browser is blocking local storage, so your progress will be lost when you close the page. Allow site data,
        or use <a href={withBase('/settings/')}>Settings</a> to export a backup before you leave.
      </p>
    );
  }
  if (corrupted) {
    return (
      <p class="notice notice--warning" role="alert">
        Saved progress in this browser could not be read, so it was ignored. If you have a backup, import it in{' '}
        <a href={withBase('/settings/')}>Settings</a>.
      </p>
    );
  }
  if (always) {
    return (
      <p class="notice">
        Progress is saved only in this browser on this device. Export a backup in{' '}
        <a href={withBase('/settings/')}>Settings</a> now and then.
      </p>
    );
  }
  return null;
}

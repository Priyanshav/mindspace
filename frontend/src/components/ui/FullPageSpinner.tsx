/**
 * A whole-page wait, used only while restoring a session on first load.
 *
 * Everywhere else uses skeletons. This one exists because at this point the
 * app does not yet know who the user is, so it does not know which page's
 * shape to draw.
 */
import './FullPageSpinner.css';

export function FullPageSpinner({ label = 'Loading' }: { label?: string }) {
  return (
    <div className="fullpage" role="status" aria-live="polite">
      <span className="fullpage__spinner" aria-hidden="true" />
      <p className="fullpage__label">{label}</p>
    </div>
  );
}

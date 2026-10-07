/**
 * What a list shows when it has nothing in it.
 *
 * The wording rules for this app, which is why it is a component and not an
 * inline paragraph:
 *
 *   - Never blame the user. "No check-ins yet" and not "You have not logged
 *     anything."
 *   - Say what to do next, and make it one action.
 *   - Do not be relentlessly cheerful. Somebody looking at an empty mood
 *     history may have had a hard month.
 */
import type { ReactNode } from 'react';
import './EmptyState.css';

interface EmptyStateProps {
  title: string;
  /** One or two sentences. Optional - sometimes the title is enough. */
  description?: string;
  /** A single next action. More than one is a menu, not an empty state. */
  action?: ReactNode;
  /** Decorative only. Never the sole carrier of meaning. */
  icon?: string;
}

export function EmptyState({ title, description, action, icon }: EmptyStateProps) {
  return (
    <div className="empty">
      {icon && <span className="empty__icon" aria-hidden="true">{icon}</span>}
      <p className="empty__title">{title}</p>
      {description && <p className="empty__description">{description}</p>}
      {action && <div className="empty__action">{action}</div>}
    </div>
  );
}

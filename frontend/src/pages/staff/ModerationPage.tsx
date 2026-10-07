/**
 * The moderation queue.
 *
 * THE MOST IMPORTANT PROPERTY OF THIS SCREEN
 * A moderator can act on posts, comments, library items and accounts -
 * nothing else. Mood entries, clinical notes and assistant conversations are
 * not reachable from here, and not because this page chooses not to show
 * them: the backend keeps a whitelist of target types and rejects anything
 * else outright. Asking it to act on an APPOINTMENT_NOTE returns an error
 * explaining that moderation does not apply to clinical records.
 *
 * That wall is the reason a moderator role can exist at all in a product
 * holding this kind of data.
 *
 * SECOND: a removal hides content, it does not delete it. Decisions get
 * appealed, and a moderator who was wrong needs to be able to put it back.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { formatRelative } from '../../lib/dates';
import { Badge, humaniseStatus } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { EmptyState } from '../../components/ui/EmptyState';
import { Modal } from '../../components/ui/Modal';
import { SkeletonGroup, SkeletonTable } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import { useAuth } from '../../context/AuthContext';
import { PERMISSIONS } from '../../lib/permissions';
import type { ModerationQueueItem, ModerationStatsResponse } from '../../lib/types';
import './StaffPages.css';

/**
 * What a moderator can decide.
 *
 * SUSPEND is in the list but gated on a separate permission, because
 * suspending an account can cut somebody off from their upcoming appointment
 * and their support network. The backend refuses it for moderators with an
 * explanation rather than a bare 403, and this page does not offer it to
 * people who cannot use it.
 */
const ACTIONS: ReadonlyArray<{ code: string; label: string; needs?: string }> = [
  { code: 'DISMISS', label: 'Nothing wrong with it' },
  { code: 'WARN', label: 'Warn the author' },
  { code: 'REMOVE', label: 'Remove the content' },
  { code: 'SUSPEND', label: 'Suspend the account', needs: PERMISSIONS.USER_SUSPEND },
];

/**
 * Puts crisis flags first, then leaves the server's order alone.
 *
 * The server sends the queue oldest-first, which is right for fairness: the
 * thing that has been waiting longest gets dealt with. But a self-harm flag
 * that arrived a minute ago cannot wait behind two days of spam reports, so
 * those move to the front while everything else keeps its position.
 *
 * Sorting here rather than asking the server for a different order keeps the
 * "why" visible next to the screen that depends on it.
 */
function sortUrgentFirst(items: ModerationQueueItem[]): ModerationQueueItem[] {
  const urgent = items.filter((one) => one.safetySignal !== null);
  const ordinary = items.filter((one) => one.safetySignal === null);
  return [...urgent, ...ordinary];
}

/** Turns AUTO_KEYWORD into something a moderator can read at a glance. */
function sourceLabel(source: string): string {
  if (source === 'AUTO_KEYWORD') return 'Caught by a word filter';
  if (source === 'AUTO_NSFW') return 'Caught by an image check';
  if (source === 'HUMAN_REPORT') return 'Reported by a person';
  // A source we have not seen before is still worth showing rather than
  // hiding, so a new backend flag type does not silently look like nothing.
  return humaniseStatus(source);
}

export function ModerationPage() {
  const { show } = useToast();
  const { can } = useAuth();

  const [queue, setQueue] = useState<ModerationQueueItem[]>([]);
  const [stats, setStats] = useState<ModerationStatsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [acting, setActing] = useState<ModerationQueueItem | null>(null);
  const [action, setAction] = useState('DISMISS');
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async () => {
    // Loaded together but tolerated separately. If the stats endpoint fails
    // the moderator can still work the queue, which is the part that matters.
    const [queueResult, statsResult] = await Promise.allSettled([
      api.moderation.queue(),
      api.moderation.stats(),
    ]);
    if (queueResult.status === 'fulfilled') setQueue(sortUrgentFirst(queueResult.value));
    if (statsResult.status === 'fulfilled') setStats(statsResult.value);
    setLoading(false);
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function submit() {
    if (!acting) return;
    setSubmitting(true);
    try {
      await api.moderation.applyAction({
        targetType: acting.targetType,
        targetId: acting.targetId,
        action,
        reason,
        flagId: acting.flagId,
      });
      setActing(null);
      setReason('');
      show('Decision recorded.');
      void load();
    } catch (caught) {
      // The backend's refusals here are written to be read by a moderator -
      // they explain the reasoning rather than just denying. Show them as-is.
      show(caught instanceof ApiError ? caught.message : 'That did not go through.', 'danger');
    } finally {
      setSubmitting(false);
    }
  }

  const availableActions = ACTIONS.filter((one) => !one.needs || can(one.needs));

  return (
    <div className="page">
      <header className="page-header">
        <h1>Moderation</h1>
        <p className="page-header__subtitle">
          Reported posts, comments and library items. Every decision needs a
          written reason, because it may have to be defended in an appeal.
        </p>
      </header>

      {stats && (
        <div className="staff-stats">
          <div className="staff-stat">
            <span className="staff-stat__value">{stats.openFlags}</span>
            <span className="staff-stat__label">Open flags</span>
          </div>
          <div className="staff-stat">
            <span className="staff-stat__value">{stats.openReports}</span>
            <span className="staff-stat__label">Open reports</span>
          </div>
          <div className="staff-stat">
            <span className="staff-stat__value">{stats.unreviewedSafetyEvents}</span>
            <span className="staff-stat__label">Safety events waiting</span>
          </div>
        </div>
      )}

      {loading ? (
        <SkeletonGroup label="Loading the queue">
          <div className="card card--flush"><SkeletonTable rows={4} columns={4} /></div>
        </SkeletonGroup>
      ) : queue.length === 0 ? (
        <div className="card">
          <EmptyState icon="🛡️" title="The queue is empty" description="Nothing is waiting for a decision." />
        </div>
      ) : (
        <div className="stack">
          {queue.map((item) => (
            <article
              /* The urgent class only changes the border colour. The ordering
                 above is what actually gets this seen. */
              className={item.safetySignal ? 'card queue-item queue-item--urgent' : 'card queue-item'}
              key={item.flagId}
            >
              <div className="row row--wrap" style={{ marginBottom: 'var(--space-3)' }}>
                {/* A self-harm flag is a person in trouble, not a rule
                    violation, so it is labelled in words rather than shown as
                    another status chip among many. */}
                {item.safetySignal && (
                  <Badge tone="danger">Possible self-harm &middot; look at this first</Badge>
                )}
                <Badge tone="neutral">{humaniseStatus(item.targetType)}</Badge>
                <Badge tone="warning">{humaniseStatus(item.flagType)}</Badge>
                <Badge tone="neutral">{sourceLabel(item.source)}</Badge>
                {item.reportCount > 0 && (
                  <Badge tone="danger">
                    {item.reportCount} report{item.reportCount === 1 ? '' : 's'}
                  </Badge>
                )}
                {/* Worth knowing before deciding: an automatic filter may
                    already have hidden this, in which case "remove" is
                    confirming a machine's guess rather than acting first. */}
                {!item.currentlyVisible && (
                  <Badge tone="neutral">Already hidden from the platform</Badge>
                )}
              </div>

              <p className="queue-item__excerpt">{item.contentPreview}</p>

              <p className="subtle">
                {/* authorDisplayName is null when the account is gone. The
                    flag outlives the person, so this has to read sensibly
                    rather than printing "null". */}
                By {item.authorDisplayName ?? 'a deleted account'}
                {' \u00b7 '}
                flagged {formatRelative(item.flaggedAt)}
                {/* Only automated flags carry a score. Showing it stops a
                    moderator treating a 0.31 keyword guess as seriously as
                    five separate human reports. */}
                {item.score !== null && ` \u00b7 confidence ${Math.round(item.score * 100)}%`}
              </p>

              {item.reportReasons.length > 0 && (
                <p className="subtle">
                  Reported as: {item.reportReasons.map(humaniseStatus).join(', ')}
                </p>
              )}

              <div className="row" style={{ marginTop: 'var(--space-4)' }}>
                <Button size="sm" onClick={() => { setActing(item); setAction('DISMISS'); }}>
                  Decide
                </Button>
              </div>
            </article>
          ))}
        </div>
      )}

      <Modal
        open={acting !== null}
        onClose={() => setActing(null)}
        title="Record a decision"
        footer={
          <>
            <Button variant="secondary" onClick={() => setActing(null)}>Cancel</Button>
            <Button
              loading={submitting}
              onClick={() => void submit()}
              /* The backend requires a sentence. Matching that here means the
                 moderator finds out before they submit, not after. */
              disabled={reason.trim().length < 20}
            >
              Record it
            </Button>
          </>
        }
      >
        <div className="stack">
          <div className="field">
            <label className="field__label" htmlFor="moderation-action">What are you doing?</label>
            <select
              id="moderation-action"
              className="select"
              value={action}
              onChange={(event) => setAction(event.target.value)}
            >
              {availableActions.map((one) => (
                <option value={one.code} key={one.code}>{one.label}</option>
              ))}
            </select>
            {!can(PERMISSIONS.USER_SUSPEND) && (
              <span className="field__hint">
                Suspending an account needs an administrator. If that is what
                this needs, record your reasoning here and escalate it.
              </span>
            )}
          </div>

          <div className="field">
            <label className="field__label" htmlFor="moderation-reason">Why</label>
            <span className="field__hint">
              At least a sentence. This is shown to the author and may be
              reviewed on appeal.
            </span>
            <textarea
              id="moderation-reason"
              className="textarea"
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              maxLength={2000}
            />
          </div>

          {action === 'REMOVE' && (
            <p className="subtle">
              Removing hides the content. It is not deleted, so this can be
              reversed if the author appeals successfully.
            </p>
          )}
        </div>
      </Modal>
    </div>
  );
}

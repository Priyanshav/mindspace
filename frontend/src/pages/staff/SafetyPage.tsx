/**
 * The safety queue.
 *
 * WHAT THIS SCREEN IS FOR
 * When the crisis checker sees something that reads like self-harm, it does
 * two things immediately: it shows the person the helpline numbers, and it
 * writes a row here. This screen is the second half - the part where a human
 * confirms that an automated guess was handled.
 *
 * WHAT THIS SCREEN DELIBERATELY DOES NOT SHOW
 * The text that triggered it. A safety event records that something happened,
 * who it happened to, and how severe the checker thought it was. It does not
 * carry the message, the mood note or the chatbot conversation, and the
 * backend has no endpoint that would return them here.
 *
 * That is a deliberate trade against usefulness. A reviewer would obviously
 * make a better judgement with the words in front of them. But "staff can
 * read your private messages when a filter fires" is not a promise this
 * product can keep quietly, and a keyword checker fires on plenty of song
 * lyrics. So the reviewer gets the signal and reaches out to the person
 * instead of reading over their shoulder.
 *
 * The consequence to be honest about: this queue cannot be triaged from the
 * list alone. It is a prompt to contact somebody, not a document to skim.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { formatRelative, formatDateTime } from '../../lib/dates';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { EmptyState } from '../../components/ui/EmptyState';
import { Modal } from '../../components/ui/Modal';
import { SkeletonGroup, SkeletonTable } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import type { CrisisSeverity, SafetyEventResponse } from '../../lib/types';
import './StaffPages.css';

/** How long a HIGH event may sit unreviewed before this screen says so. */
const HIGH_SEVERITY_TARGET_MINUTES = 60;

/** Turns MOOD_TREND into a sentence a reviewer can act on. */
function sourceExplanation(source: string): string {
  if (source === 'CHATBOT') return 'Something they typed to the assistant';
  if (source === 'POST') return 'Something they posted publicly';
  if (source === 'COMMENT') return 'A comment they left';
  if (source === 'MOOD_ENTRY') return 'A note on a mood check-in';
  if (source === 'MOOD_TREND') {
    // This one is not a keyword match at all - it fires on several days of
    // very low scores in a row. Saying so matters, because there may be no
    // single alarming sentence anywhere and the reviewer should not go
    // looking for one.
    return 'A run of very low mood scores, not any single message';
  }
  return source;
}

/** HIGH is red, MEDIUM amber, LOW grey. */
function severityTone(severity: CrisisSeverity): 'danger' | 'warning' | 'neutral' {
  if (severity === 'HIGH') return 'danger';
  if (severity === 'MEDIUM') return 'warning';
  return 'neutral';
}

/** Minutes since an ISO instant, used only to flag a slow HIGH event. */
function minutesSince(isoInstant: string): number {
  const then = new Date(isoInstant).getTime();
  return Math.floor((Date.now() - then) / 60000);
}

export function SafetyPage() {
  const { show } = useToast();

  const [events, setEvents] = useState<SafetyEventResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [reviewing, setReviewing] = useState<SafetyEventResponse | null>(null);
  const [note, setNote] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [showReviewed, setShowReviewed] = useState(false);

  const load = useCallback(async () => {
    try {
      setEvents(await api.moderation.safetyEvents());
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not load the queue.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [show]);

  useEffect(() => {
    void load();
  }, [load]);

  async function submitReview() {
    if (!reviewing) return;
    setSubmitting(true);
    try {
      await api.moderation.reviewSafetyEvent(reviewing.id, { note });
      setReviewing(null);
      setNote('');
      show('Recorded. Thank you for closing that off.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not save.', 'danger');
    } finally {
      setSubmitting(false);
    }
  }

  // Unreviewed first, and within that the most severe first. Someone opening
  // this screen should not have to hunt for the thing that needs them.
  const waiting = events
    .filter((one) => one.reviewedAt === null)
    .sort((left, right) => severityRank(right.severity) - severityRank(left.severity));
  const done = events.filter((one) => one.reviewedAt !== null);

  return (
    <div className="page">
      <header className="page-header">
        <h1>Safety queue</h1>
        <p className="page-header__subtitle">
          Automatic crisis signals. Everyone here was already shown the
          helpline numbers at the moment it fired &mdash; this list is so a
          person checks that it was enough.
        </p>
      </header>

      {/* Said on the screen, not just in a code comment, because a reviewer
          who expects to read the message will otherwise assume the page is
          broken. */}
      <div className="notice notice--info">
        <strong>You will not see what they wrote.</strong> These records hold
        the signal and the person, never the message, the mood note or the
        assistant conversation. Reach out to them rather than reading back
        through their account.
      </div>

      {loading ? (
        <SkeletonGroup label="Loading the safety queue">
          <div className="card card--flush"><SkeletonTable rows={3} columns={4} /></div>
        </SkeletonGroup>
      ) : (
        <>
          <h2 className="section-heading">
            Waiting for a human {waiting.length > 0 && `(${waiting.length})`}
          </h2>

          {waiting.length === 0 ? (
            <div className="card">
              <EmptyState
                icon="✅"
                title="Nothing waiting"
                description="Every signal has been looked at by someone."
              />
            </div>
          ) : (
            <div className="stack">
              {waiting.map((event) => {
                const isOverdue =
                  event.severity === 'HIGH'
                  && minutesSince(event.detectedAt) > HIGH_SEVERITY_TARGET_MINUTES;

                return (
                  <article
                    className={isOverdue ? 'card queue-item queue-item--urgent' : 'card queue-item'}
                    key={event.id}
                  >
                    <div className="row row--wrap" style={{ marginBottom: 'var(--space-3)' }}>
                      <Badge tone={severityTone(event.severity)}>
                        {event.severity} concern
                      </Badge>
                      {isOverdue && (
                        <Badge tone="danger">
                          Unanswered for over {HIGH_SEVERITY_TARGET_MINUTES} minutes
                        </Badge>
                      )}
                    </div>

                    <p className="queue-item__excerpt">
                      <strong>{event.userName}</strong>
                    </p>
                    <p className="subtle">{sourceExplanation(event.source)}</p>
                    <p className="subtle">
                      Detected {formatRelative(event.detectedAt)}
                      {' \u00b7 '}
                      {formatDateTime(event.detectedAt)}
                    </p>

                    {/* What the platform already did, so the reviewer does not
                        repeat it or assume nothing happened. */}
                    <p className="subtle">
                      Automatic response: {event.actionTaken || 'helpline numbers shown'}
                    </p>

                    <div className="row" style={{ marginTop: 'var(--space-4)' }}>
                      <Button size="sm" onClick={() => setReviewing(event)}>
                        Record what you did
                      </Button>
                    </div>
                  </article>
                );
              })}
            </div>
          )}

          {done.length > 0 && (
            <>
              <h2 className="section-heading">
                <button
                  type="button"
                  className="link-button"
                  onClick={() => setShowReviewed(!showReviewed)}
                  aria-expanded={showReviewed}
                >
                  {showReviewed ? 'Hide' : 'Show'} the {done.length} already reviewed
                </button>
              </h2>

              {showReviewed && (
                <div className="stack">
                  {done.map((event) => (
                    <article className="card queue-item queue-item--done" key={event.id}>
                      <div className="row row--wrap" style={{ marginBottom: 'var(--space-3)' }}>
                        <Badge tone="neutral">{event.severity}</Badge>
                        <Badge tone="success">Reviewed</Badge>
                      </div>
                      <p className="queue-item__excerpt"><strong>{event.userName}</strong></p>
                      <p className="subtle">{sourceExplanation(event.source)}</p>
                      <p className="subtle">
                        {/* reviewerName is null if the reviewer's account has
                            since been deleted. The review still happened. */}
                        Reviewed by {event.reviewerName ?? 'a former staff member'}
                        {event.reviewedAt !== null && ` ${formatRelative(event.reviewedAt)}`}
                      </p>
                      {event.reviewerNote && (
                        <p className="queue-item__note">{event.reviewerNote}</p>
                      )}
                    </article>
                  ))}
                </div>
              )}
            </>
          )}
        </>
      )}

      <Modal
        open={reviewing !== null}
        onClose={() => setReviewing(null)}
        title="Record what you did"
        footer={
          <>
            <Button variant="secondary" onClick={() => setReviewing(null)}>Cancel</Button>
            <Button
              loading={submitting}
              onClick={() => void submitReview()}
              disabled={note.trim().length < 10}
            >
              Save
            </Button>
          </>
        }
      >
        <div className="stack">
          <p className="subtle">
            Write what actually happened, including if the answer was "nothing
            needed" &mdash; a false positive that is recorded as one is how the
            checker gets tuned. This is kept as part of the safety record.
          </p>
          <div className="field">
            <label className="field__label" htmlFor="safety-note">What you did</label>
            <textarea
              id="safety-note"
              className="textarea"
              value={note}
              onChange={(event) => setNote(event.target.value)}
              maxLength={2000}
              placeholder="Emailed them the crisis line for their country and offered a call."
            />
          </div>
        </div>
      </Modal>
    </div>
  );
}

/** Sort weight for severity. Kept separate so the sort call stays readable. */
function severityRank(severity: CrisisSeverity): number {
  if (severity === 'HIGH') return 3;
  if (severity === 'MEDIUM') return 2;
  return 1;
}

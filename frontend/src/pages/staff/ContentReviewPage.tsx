/**
 * Reviewing user-uploaded videos and audio before anyone else sees them.
 *
 * WHY UPLOADS ARE HELD AT ALL
 * Everything a user uploads to the library sits at PENDING until a human
 * approves it. That is slow and it is unpopular, and it is still the right
 * default here: this platform's library is browsed by people who are unwell,
 * and an unmoderated media feed aimed at that audience is a genuinely
 * dangerous thing to build. Official content skips this queue; user content
 * does not.
 *
 * WHAT A REVIEWER IS ACTUALLY DOING
 * Watching or listening to the thing. There is no automated check standing
 * behind this - no virus scanning and no NSFW classifier are wired up in this
 * build - so approval here means a person looked, and nothing else.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { EmptyState } from '../../components/ui/EmptyState';
import { Modal } from '../../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import type { ContentItemResponse } from '../../lib/types';
import './StaffPages.css';

/** Formats 245 as "4:05". Returns a dash when the length is not known. */
function formatDuration(seconds: number | null): string {
  if (seconds === null) return '\u2014';
  const minutes = Math.floor(seconds / 60);
  const remainder = seconds % 60;
  return `${minutes}:${String(remainder).padStart(2, '0')}`;
}

export function ContentReviewPage() {
  const { show } = useToast();

  const [items, setItems] = useState<ContentItemResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [deciding, setDeciding] = useState<ContentItemResponse | null>(null);
  const [approve, setApprove] = useState(true);
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async () => {
    try {
      setItems(await api.content.reviewQueue());
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not load the queue.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [show]);

  useEffect(() => {
    void load();
  }, [load]);

  function openDecision(item: ContentItemResponse, approving: boolean) {
    setDeciding(item);
    setApprove(approving);
    setReason('');
  }

  async function submit() {
    if (!deciding) return;
    setSubmitting(true);
    try {
      await api.content.review(deciding.id, { approve, reason });
      // Dropped from the local list straight away rather than refetching, so
      // a reviewer working through a long queue does not lose their place.
      setItems(items.filter((one) => one.id !== deciding.id));
      setDeciding(null);
      show(approve ? 'Published.' : 'Rejected, and the uploader has been told.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not go through.', 'danger');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="page">
      <header className="page-header">
        <h1>Content review</h1>
        <p className="page-header__subtitle">
          User uploads waiting to go into the library. Nobody but the uploader
          can see these until you approve them.
        </p>
      </header>

      {/* An honest statement of what approval means in this build. A reviewer
          who assumes a scanner already checked the file will be less careful
          than one who knows they are the only check. */}
      <div className="notice notice--warning">
        <strong>You are the only check.</strong> This build has no virus
        scanning and no automatic image or audio classification. If you approve
        it, it goes live as-is.
      </div>

      {loading ? (
        <SkeletonGroup label="Loading uploads waiting for review">
          <div className="stack">
            {Array.from({ length: 3 }, (_unused, index) => (
              <div className="card" key={index}><SkeletonText lines={4} /></div>
            ))}
          </div>
        </SkeletonGroup>
      ) : items.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="🎬"
            title="Nothing waiting"
            description="Every upload has been reviewed."
          />
        </div>
      ) : (
        <div className="stack">
          {items.map((item) => (
            <article className="card review-item" key={item.id}>
              <div className="row row--wrap" style={{ marginBottom: 'var(--space-3)' }}>
                <Badge tone="neutral">{item.kind === 'VIDEO' ? 'Video' : 'Audio'}</Badge>
                <Badge tone="warning">Waiting for review</Badge>
                {item.tags.map((tag) => (
                  <Badge tone="neutral" key={tag}>{tag}</Badge>
                ))}
              </div>

              <h3 className="review-item__title">{item.title}</h3>
              <p className="review-item__description">{item.description}</p>
              <p className="subtle">
                Uploaded by {item.uploaderName}
                {' \u00b7 '}
                {formatDuration(item.durationSeconds)}
              </p>

              {/* mediaUrl is a signed URL that expires, and it is null while
                  the file is still being prepared. There is nothing to review
                  until it can be played, so say that rather than showing a
                  broken player. */}
              {item.mediaUrl === null ? (
                <p className="notice notice--info" style={{ marginTop: 'var(--space-3)' }}>
                  {item.statusMessage || 'Still being prepared. Check back shortly.'}
                </p>
              ) : item.kind === 'VIDEO' ? (
                <video
                  className="review-item__player"
                  src={item.mediaUrl}
                  controls
                  /* No autoplay. A reviewer working through a queue does not
                     want five videos starting at once, and neither does
                     anyone sitting near them. */
                  preload="metadata"
                />
              ) : (
                <audio className="review-item__player" src={item.mediaUrl} controls preload="metadata" />
              )}

              <div className="row" style={{ marginTop: 'var(--space-4)' }}>
                <Button size="sm" onClick={() => openDecision(item, true)}>
                  Approve and publish
                </Button>
                <Button size="sm" variant="danger" onClick={() => openDecision(item, false)}>
                  Reject
                </Button>
              </div>
            </article>
          ))}
        </div>
      )}

      <Modal
        open={deciding !== null}
        onClose={() => setDeciding(null)}
        title={approve ? 'Publish this to the library' : 'Reject this upload'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setDeciding(null)}>Cancel</Button>
            <Button
              loading={submitting}
              variant={approve ? 'primary' : 'danger'}
              onClick={() => void submit()}
              /* The backend requires a reason for approvals too, not just
                 rejections, so the button matches that rather than letting
                 the reviewer find out from a 400. */
              disabled={reason.trim().length < 10}
            >
              {approve ? 'Publish it' : 'Reject it'}
            </Button>
          </>
        }
      >
        <div className="stack">
          <div className="field">
            <label className="field__label" htmlFor="review-reason">
              {approve ? 'Note for the record' : 'Why you are rejecting it'}
            </label>
            <span className="field__hint">
              {approve
                ? 'Only staff see this. It is the record of who approved what, and why.'
                : 'The uploader is shown this, so write it to them.'}
            </span>
            <textarea
              id="review-reason"
              className="textarea"
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              maxLength={2000}
              placeholder={approve
                ? 'Watched in full. Gentle breathing exercise, nothing concerning.'
                : 'The audio cuts out halfway through. Happy to publish a re-upload.'}
            />
          </div>
        </div>
      </Modal>
    </div>
  );
}

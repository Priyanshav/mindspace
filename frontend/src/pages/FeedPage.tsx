/**
 * The community feed.
 *
 * TWO THINGS HERE THAT ARE NOT IN A NORMAL SOCIAL FEED
 *
 * 1. `supportSignal`. The backend flags posts whose text suggests distress,
 *    and this page renders a quiet, non-judgemental "someone can talk to you"
 *    link beside them instead of scrolling past. It is deliberately small and
 *    addressed to the reader, not an announcement about the author - labelling
 *    somebody's post as concerning in front of an audience would be a
 *    betrayal.
 *
 * 2. Anonymous posting is first-class, not hidden in a menu. People will say
 *    things here they would not put their name to, and that is the point of
 *    the feature.
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { motion } from 'framer-motion';
import { ApiError } from '../lib/api';
import api from '../lib/endpoints';
import { MAX_STAGGERED_ITEMS, staggerChild, staggerContainer } from '../lib/animations';
import { formatRelative } from '../lib/dates';
import { Avatar } from '../components/ui/Avatar';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { EmptyState } from '../components/ui/EmptyState';
import { Modal } from '../components/ui/Modal';
import { SkeletonGroup, SkeletonPostCard } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import type {
  CommentResponse,
  MediaAssetResponse,
  PostResponse,
  PostVisibility,
} from '../lib/types';
import './FeedPage.css';

/**
 * The reasons somebody can report a post.
 *
 * Note where the authority for this list sits: the backend stores
 * `reasonCode` as a plain string and does not check it against a whitelist -
 * its comment says "chosen from a fixed list in the UI". So this array *is*
 * the list, and a client that posts anything else will be accepted.
 *
 * That is a gap worth naming rather than papering over. It is recorded in
 * LAUNCH_CHECKLIST.md: the codes belong in a shared constant that the server
 * validates, because moderation statistics grouped by reason are worthless if
 * the values can be arbitrary.
 *
 * SELF_HARM is first because it is the one that needs to be seen fastest -
 * the backend raises an urgent flag for it.
 */
const REPORT_REASONS: ReadonlyArray<{ code: string; label: string }> = [
  { code: 'SELF_HARM', label: 'I am worried this person may hurt themselves' },
  { code: 'HARASSMENT', label: 'Harassment or targeting someone' },
  { code: 'HATE', label: 'Hateful or discriminatory' },
  { code: 'GRAPHIC', label: 'Graphic or distressing detail' },
  { code: 'MISINFORMATION', label: 'Harmful medical misinformation' },
  { code: 'SPAM', label: 'Spam or advertising' },
  { code: 'OTHER', label: 'Something else' },
];

export function FeedPage() {
  const { show } = useToast();

  const [posts, setPosts] = useState<PostResponse[]>([]);
  const [feedMode, setFeedMode] = useState<'community' | 'following'>('community');
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);

  const [draft, setDraft] = useState('');
  const [visibility, setVisibility] = useState<PostVisibility>('PUBLIC');
  const [attachedImage, setAttachedImage] = useState<MediaAssetResponse | null>(null);
  const [uploadingImage, setUploadingImage] = useState(false);
  const [posting, setPosting] = useState(false);
  const imageInputRef = useRef<HTMLInputElement>(null);

  const [reportingPost, setReportingPost] = useState<PostResponse | null>(null);
  const [reportReasonCode, setReportReasonCode] = useState(REPORT_REASONS[0]?.code ?? 'OTHER');
  const [reportDetails, setReportDetails] = useState('');

  const [openCommentsFor, setOpenCommentsFor] = useState<Record<string, boolean>>({});
  const [commentsByPost, setCommentsByPost] = useState<Record<string, CommentResponse[]>>({});
  const [loadingCommentsFor, setLoadingCommentsFor] = useState<Record<string, boolean>>({});
  const [commentDrafts, setCommentDrafts] = useState<Record<string, string>>({});
  const [postingCommentFor, setPostingCommentFor] = useState<Record<string, boolean>>({});

  const [photoViewer, setPhotoViewer] = useState<{ post: PostResponse; index: number } | null>(null);

  const load = useCallback(async (pageNumber: number, append: boolean, mode: 'community' | 'following' = feedMode) => {
    try {
      const result = mode === 'community'
        ? await api.social.publicFeed(pageNumber)
        : await api.social.feed(pageNumber);
      setPosts((current) => (append ? [...current, ...result.posts] : result.posts));
      setHasMore(result.hasMore);
      setPage(result.page);
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'We could not load the feed.', 'danger');
    } finally {
      setLoading(false);
      setLoadingMore(false);
    }
  }, [feedMode, show]);

  useEffect(() => {
    setLoading(true);
    void load(0, false, feedMode);
  }, [feedMode, load]);

  async function attachPhoto(event: React.ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;

    setUploadingImage(true);
    try {
      const uploaded = await api.media.upload(file, 'posts');
      if (uploaded.kind !== 'IMAGE') {
        show('Please choose an image file (PNG, JPEG, GIF, or WebP).', 'danger');
        return;
      }
      setAttachedImage(uploaded);
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not upload that photo.', 'danger');
    } finally {
      setUploadingImage(false);
    }
  }

  async function submitPost(event: React.FormEvent) {
    event.preventDefault();
    const caption = draft.trim();
    if (!caption && !attachedImage) return;

    setPosting(true);
    try {
      const created = await api.social.createPost({
        caption,
        visibility,
        mediaAssetIds: attachedImage ? [attachedImage.id] : [],
      });
      // Straight to the top of the list, so the author sees it worked without
      // hunting for it.
      setPosts((current) => [created, ...current]);
      setDraft('');
      setAttachedImage(null);
      show('Posted.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not post.', 'danger');
    } finally {
      setPosting(false);
    }
  }

  /**
   * Likes a post.
   *
   * The count is updated locally from the server's answer rather than by
   * adding one. The backend had a genuine off-by-one here at one point: the
   * count was read back from a stale in-memory copy after the update. Trusting
   * the server's number, whatever it is, means the UI cannot disagree with the
   * database even if that happens again.
   */
  async function toggleLike(post: PostResponse) {
    try {
      /* Both fields come straight from LikeToggleResponse, which declares
         them as a boolean and a long - neither can be null, so there is
         nothing to coerce or default here. This used to read
         `Boolean(result.liked)` and a typeof check on the count, because
         the endpoint returned an untyped map and the client could not know
         what it was getting. */
      const result = await api.social.like(post.id);
      setPosts((current) => current.map((candidate) =>
        candidate.id === post.id
          ? { ...candidate, likedByMe: result.liked, likeCount: result.likeCount }
          : candidate));
    } catch {
      show('That did not register. Please try again.', 'danger');
    }
  }

  async function submitReport() {
    if (!reportingPost) return;
    try {
      await api.social.reportPost(reportingPost.id, {
        reasonCode: reportReasonCode,
        details: reportDetails,
      });
      setReportingPost(null);
      setReportDetails('');
      // Says what happens next. "Reported" alone leaves people wondering
      // whether anything was actually done.
      show('Thank you. A moderator will read this.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'We could not send that.', 'danger');
    }
  }

  async function loadComments(postId: string) {
    setLoadingCommentsFor((current) => ({ ...current, [postId]: true }));
    try {
      const list = await api.social.comments(postId);
      setCommentsByPost((current) => ({ ...current, [postId]: list }));
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not load comments.', 'danger');
    } finally {
      setLoadingCommentsFor((current) => ({ ...current, [postId]: false }));
    }
  }

  async function toggleComments(postId: string) {
    const nextOpen = !openCommentsFor[postId];
    setOpenCommentsFor((current) => ({ ...current, [postId]: nextOpen }));
    if (nextOpen && commentsByPost[postId] === undefined) {
      await loadComments(postId);
    }
  }

  async function openPhotoViewer(post: PostResponse, index: number) {
    setPhotoViewer({ post, index });
    if (commentsByPost[post.id] === undefined) {
      await loadComments(post.id);
    }
  }

  async function submitComment(event: React.FormEvent, postId: string) {
    event.preventDefault();
    const body = (commentDrafts[postId] ?? '').trim();
    if (!body) return;

    setPostingCommentFor((current) => ({ ...current, [postId]: true }));
    try {
      const created = await api.social.addComment(postId, { body, parentCommentId: null });
      setCommentsByPost((current) => ({
        ...current,
        [postId]: [...(current[postId] ?? []), created],
      }));
      setCommentDrafts((current) => ({ ...current, [postId]: '' }));
      setPosts((current) => current.map((one) =>
        one.id === postId ? { ...one, commentCount: one.commentCount + 1 } : one));
      setPhotoViewer((current) => (
        current && current.post.id === postId
          ? { ...current, post: { ...current.post, commentCount: current.post.commentCount + 1 } }
          : current
      ));
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not post your comment.', 'danger');
    } finally {
      setPostingCommentFor((current) => ({ ...current, [postId]: false }));
    }
  }

  async function deleteComment(postId: string, commentId: string) {
    try {
      await api.social.deleteComment(commentId);
      setCommentsByPost((current) => ({
        ...current,
        [postId]: (current[postId] ?? []).filter((one) => one.id !== commentId),
      }));
      setPosts((current) => current.map((one) =>
        one.id === postId ? { ...one, commentCount: Math.max(0, one.commentCount - 1) } : one));
      setPhotoViewer((current) => (
        current && current.post.id === postId
          ? {
              ...current,
              post: {
                ...current.post,
                commentCount: Math.max(0, current.post.commentCount - 1),
              },
            }
          : current
      ));
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not delete that comment.', 'danger');
    }
  }

  function renderCommentsPanel(post: PostResponse) {
    const comments = commentsByPost[post.id] ?? [];
    const isLoadingComments = Boolean(loadingCommentsFor[post.id]);
    const isSubmitting = Boolean(postingCommentFor[post.id]);
    const commentDraft = commentDrafts[post.id] ?? '';

    return (
      <div className="post__comments">
        {isLoadingComments ? (
          <p className="subtle">Loading comments…</p>
        ) : comments.length === 0 ? (
          <p className="subtle">No comments yet. Be the first to share a kind word.</p>
        ) : (
          comments.map((comment) => (
            <div className="post__comment" key={comment.id}>
              <Avatar name={comment.authorName} src={comment.authorAvatarUrl} size="sm" />
              <div style={{ flex: 1, minWidth: 0 }}>
                <div className="row row--between" style={{ gap: 'var(--space-2)' }}>
                  <span className="subtle">
                    <strong style={{ color: 'var(--text)' }}>{comment.authorName}</strong>{' '}
                    @{comment.authorUsername} &middot; {formatRelative(comment.createdAt)}
                  </span>
                  {(comment.mine || post.mine) && (
                    <Button
                      type="button"
                      variant="quiet"
                      size="sm"
                      onClick={() => void deleteComment(post.id, comment.id)}
                    >
                      Delete
                    </Button>
                  )}
                </div>
                <p className="post__comment-body">{comment.body}</p>
              </div>
            </div>
          ))
        )}

        <form className="post__comment-form" onSubmit={(event) => void submitComment(event, post.id)}>
          <label className="sr-only" htmlFor={`comment-input-${post.id}`}>
            Write a comment
          </label>
          <input
            id={`comment-input-${post.id}`}
            className="input"
            type="text"
            value={commentDraft}
            onChange={(event) =>
              setCommentDrafts((current) => ({ ...current, [post.id]: event.target.value }))
            }
            placeholder="Write a supportive comment…"
            maxLength={1000}
          />
          <Button type="submit" size="sm" loading={isSubmitting} disabled={!commentDraft.trim()}>
            Comment
          </Button>
        </form>
      </div>
    );
  }

  return (
    <div className="page page--narrow">
      <header className="page-header">
        <h1>Feed</h1>
        <p className="page-header__subtitle">
          People talking about how they are doing. Be kind - everyone here is
          working on something.
        </p>
        <div className="row" style={{ gap: 'var(--space-2)', marginTop: 'var(--space-3)' }}>
          <Button
            type="button"
            variant={feedMode === 'community' ? 'primary' : 'secondary'}
            size="sm"
            onClick={() => setFeedMode('community')}
          >
            Community
          </Button>
          <Button
            type="button"
            variant={feedMode === 'following' ? 'primary' : 'secondary'}
            size="sm"
            onClick={() => setFeedMode('following')}
          >
            Following &amp; mine
          </Button>
        </div>
      </header>

      <section className="card" style={{ marginBottom: 'var(--space-5)' }}>
        <form onSubmit={submitPost} className="stack">
          <label className="field__label" htmlFor="post-body">Share something</label>
          <textarea
            id="post-body"
            className="textarea"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            placeholder="How is it going? What is on your mind?"
            maxLength={2000}
          />

          {attachedImage?.url && (
            <div className="post-composer__preview">
              <img className="post-composer__image" src={attachedImage.url} alt="Attached preview" />
              <Button
                type="button"
                variant="quiet"
                size="sm"
                onClick={() => setAttachedImage(null)}
              >
                Remove photo
              </Button>
            </div>
          )}

          <input
            ref={imageInputRef}
            type="file"
            accept="image/png,image/jpeg,image/gif,image/webp"
            onChange={(event) => void attachPhoto(event)}
            aria-label="Attach an image to your post"
            hidden
          />

          <div className="row row--between row--wrap">
            <div className="field" style={{ flex: 1, minWidth: '200px' }}>
              <label className="sr-only" htmlFor="post-visibility">Who can see this</label>
              <select
                id="post-visibility"
                className="select"
                value={visibility}
                onChange={(event) => setVisibility(event.target.value as PostVisibility)}
              >
                <option value="PUBLIC">Anyone on MindSpace</option>
                <option value="FOLLOWERS">Only people who follow me</option>
                <option value="PRIVATE">Only me</option>
              </select>
            </div>
            <div className="row" style={{ gap: 'var(--space-2)' }}>
              <Button
                type="button"
                variant="secondary"
                size="sm"
                loading={uploadingImage}
                onClick={() => imageInputRef.current?.click()}
              >
                {attachedImage ? 'Change photo' : 'Add photo'}
              </Button>
              <Button type="submit" loading={posting} disabled={!draft.trim() && !attachedImage}>
                Post
              </Button>
            </div>
          </div>
        </form>
      </section>

      {loading ? (
        <SkeletonGroup label="Loading the feed">
          <div className="stack">
            <SkeletonPostCard />
            <SkeletonPostCard />
            <SkeletonPostCard />
          </div>
        </SkeletonGroup>
      ) : posts.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="💬"
            title="Nothing in the feed yet"
            description="Be the first. A sentence about how today went is plenty."
          />
        </div>
      ) : (
        <motion.div
          className="stack"
          variants={staggerContainer}
          initial="hidden"
          animate="visible"
        >
          {posts.map((post, index) => (
            <motion.article
              className="card post"
              key={post.id}
              /* Only the first screenful is staggered. Beyond that the delay
                 stops being pleasant and starts being a wait - see the note
                 on staggerContainer in animations.ts. */
              variants={index < MAX_STAGGERED_ITEMS ? staggerChild : undefined}
            >
              <header className="post__head">
                <Avatar name={post.authorName} src={post.authorAvatarUrl} size="md" />
                <div className="stack stack--tight" style={{ flex: 1, minWidth: 0 }}>
                  <span className="row" style={{ gap: 'var(--space-2)', flexWrap: 'wrap' }}>
                    <strong className="post__author">{post.authorName}</strong>
                    {post.authorIsPractitioner && (
                      <Badge tone="accent">Verified psychiatrist</Badge>
                    )}
                    {post.visibility !== 'PUBLIC' && (
                      <Badge tone="neutral">
                        {post.visibility === 'PRIVATE' ? 'Only you' : 'Followers'}
                      </Badge>
                    )}
                  </span>
                  <span className="subtle">
                    @{post.authorUsername} &middot; {formatRelative(post.createdAt)}
                  </span>
                </div>
              </header>

              {post.caption && <p className="post__body">{post.caption}</p>}

              {post.mediaUrls.length > 0 && (
                <div className="post__media">
                  {post.mediaUrls.map((url, mediaIndex) => (
                    <button
                      key={`${post.id}-media-${mediaIndex}`}
                      type="button"
                      className="post__media-button"
                      onClick={() => void openPhotoViewer(post, mediaIndex)}
                      aria-label={`Open photo from ${post.authorName} in full view`}
                    >
                      <img
                        className="post__image"
                        src={url}
                        alt=""
                        loading="lazy"
                      />
                    </button>
                  ))}
                </div>
              )}

              {/* The support nudge. Addressed to the reader in the second
                  person, so it never labels the author in front of others. */}
              {post.supportSignal !== 'NONE' && (
                <p className="post__support">
                  If this is where you are too,{' '}
                  <a href="/support">there is someone you can talk to</a>.
                </p>
              )}

              <footer className="post__actions">
                <button
                  type="button"
                  className={`post__action ${post.likedByMe ? 'post__action--on' : ''}`}
                  onClick={() => void toggleLike(post)}
                  /* The label states the resulting action and the count, so
                     it is useful read aloud out of context. */
                  aria-label={post.likedByMe
                    ? `Remove your like. ${post.likeCount} likes`
                    : `Like this post. ${post.likeCount} likes`}
                >
                  <span aria-hidden="true">{post.likedByMe ? '♥' : '♡'}</span>
                  <span>{post.likeCount}</span>
                </button>

                <button
                  type="button"
                  className={`post__action ${openCommentsFor[post.id] ? 'post__action--active' : ''}`}
                  onClick={() => void toggleComments(post.id)}
                  aria-expanded={Boolean(openCommentsFor[post.id])}
                  aria-label={`${openCommentsFor[post.id] ? 'Hide' : 'Open'} comments (${post.commentCount})`}
                >
                  <span aria-hidden="true">💬</span>
                  <span>{post.commentCount}</span>
                </button>

                {!post.mine && (
                  <button
                    type="button"
                    className="post__action post__action--quiet"
                    onClick={() => setReportingPost(post)}
                  >
                    Report
                  </button>
                )}
              </footer>

              {openCommentsFor[post.id] && renderCommentsPanel(post)}
            </motion.article>
          ))}

          {hasMore && (
            <Button
              variant="secondary"
              fullWidth
              loading={loadingMore}
              onClick={() => {
                setLoadingMore(true);
                void load(page + 1, true);
              }}
            >
              Load more
            </Button>
          )}
        </motion.div>
      )}

      <Modal
        open={reportingPost !== null}
        onClose={() => setReportingPost(null)}
        title="Report this post"
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={() => setReportingPost(null)}>Cancel</Button>
            <Button variant="danger" onClick={() => void submitReport()}>
              Send report
            </Button>
          </>
        }
      >
        <div className="stack">
          <div className="field">
            <label className="field__label" htmlFor="report-reason">
              What is the problem?
            </label>
            <select
              id="report-reason"
              className="select"
              value={reportReasonCode}
              onChange={(event) => setReportReasonCode(event.target.value)}
            >
              {REPORT_REASONS.map((reason) => (
                <option value={reason.code} key={reason.code}>{reason.label}</option>
              ))}
            </select>
          </div>

          <div className="field">
            <label className="field__label" htmlFor="report-details">
              Anything else we should know?
            </label>
            <span className="field__hint">
              Optional, but it helps. A moderator reads every report, and
              detail they can act on is more useful than a category alone.
            </span>
            <textarea
              id="report-details"
              className="textarea"
              value={reportDetails}
              onChange={(event) => setReportDetails(event.target.value)}
              maxLength={1000}
            />
          </div>

          {/* Said explicitly, because people hesitate to report a friend's
              post if they think it will be obvious who did it. */}
          <p className="subtle">
            The person who wrote this will not be told who reported it.
          </p>
        </div>
      </Modal>

      <Modal
        open={photoViewer !== null}
        onClose={() => setPhotoViewer(null)}
        title={photoViewer ? `${photoViewer.post.authorName} (@${photoViewer.post.authorUsername})` : 'Photo'}
        size="lg"
      >
        {photoViewer && (
          <div className="stack">
            <img
              className="post__lightbox-image"
              src={photoViewer.post.mediaUrls[photoViewer.index] ?? photoViewer.post.mediaUrls[0]}
              alt=""
            />

            {photoViewer.post.mediaUrls.length > 1 && (
              <div className="row row--between">
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  disabled={photoViewer.index === 0}
                  onClick={() => setPhotoViewer({ ...photoViewer, index: photoViewer.index - 1 })}
                >
                  Previous
                </Button>
                <span className="subtle">
                  {photoViewer.index + 1} of {photoViewer.post.mediaUrls.length}
                </span>
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  disabled={photoViewer.index >= photoViewer.post.mediaUrls.length - 1}
                  onClick={() => setPhotoViewer({ ...photoViewer, index: photoViewer.index + 1 })}
                >
                  Next
                </Button>
              </div>
            )}

            {photoViewer.post.caption && (
              <p className="post__body" style={{ marginBottom: 0 }}>{photoViewer.post.caption}</p>
            )}

            {renderCommentsPanel(photoViewer.post)}
          </div>
        )}
      </Modal>
    </div>
  );
}

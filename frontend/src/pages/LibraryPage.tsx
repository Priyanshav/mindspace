/**
 * The audio and video library.
 *
 * The player is a plain <audio>/<video> element rather than a custom one.
 * That is not laziness: the browser's native player already has keyboard
 * controls, screen reader support, playback speed, AirPlay, picture-in-picture
 * and OS media keys. A hand-built player would have to reimplement all of it
 * and would get some of it wrong.
 *
 * The one thing added on top is `ready`. Uploads are not transcoded in this
 * build, so an item can exist before it is playable, and the UI has to say so
 * rather than showing a broken player.
 */
import { useCallback, useEffect, useState } from 'react';
import { motion } from 'framer-motion';
import api from '../lib/endpoints';
import { cardIn, respectMotion } from '../lib/animations';
import { formatDuration } from '../lib/dates';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { EmptyState } from '../components/ui/EmptyState';
import { SkeletonContentCard, SkeletonGroup } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import type { ContentItemResponse, MediaKind } from '../lib/types';
import './LibraryPage.css';

export function LibraryPage() {
  const { show } = useToast();
  const [items, setItems] = useState<ContentItemResponse[]>([]);
  const [tags, setTags] = useState<string[]>([]);
  const [activeTag, setActiveTag] = useState<string | null>(null);
  const [activeKind, setActiveKind] = useState<MediaKind | null>(null);
  const [playing, setPlaying] = useState<ContentItemResponse | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const page = await api.content.published({
        tag: activeTag ?? undefined,
        kind: activeKind ?? undefined,
      });
      setItems(page.items);
      /* Only refresh the tag list when nothing is filtered. Otherwise the
         chips shrink to just the tags present in the filtered results, and
         the user cannot get back to the others. */
      if (!activeTag && !activeKind) setTags(page.availableTags);
    } catch {
      show('We could not load the library.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [activeTag, activeKind, show]);

  useEffect(() => {
    void load();
  }, [load]);

  async function toggleFavourite(item: ContentItemResponse) {
    try {
      const result = await api.content.toggleFavourite(item.id);
      setItems((current) => current.map((candidate) =>
        candidate.id === item.id
          ? { ...candidate, favourited: result.favourited }
          : candidate));
    } catch {
      show('That did not save.', 'danger');
    }
  }

  /**
   * Opens an item and re-reads it, because the view count is incremented
   * server-side on this call and the list's copy is now one behind.
   */
  async function play(item: ContentItemResponse) {
    setPlaying(item);
    try {
      const fresh = await api.content.byId(item.id);
      setPlaying(fresh);
    } catch {
      // The list's copy still has a playable URL, so leave it alone.
    }
  }

  return (
    <div className="page">
      <header className="page-header">
        <h1>Library</h1>
        <p className="page-header__subtitle">
          Things to listen to or watch. Useful with headphones at 2am.
        </p>
      </header>

      {playing && (
        <section className="card library__player">
          <div className="row row--between row--wrap" style={{ marginBottom: 'var(--space-4)' }}>
            <div>
              <h2 style={{ fontSize: 'var(--text-lg)' }}>{playing.title}</h2>
              <p className="subtle">{playing.uploaderName}</p>
            </div>
            <Button variant="quiet" size="sm" onClick={() => setPlaying(null)}>
              Close player
            </Button>
          </div>

          {!playing.ready || !playing.mediaUrl ? (
            /* Says what is happening rather than showing a player that will
               not play. `statusMessage` comes from the server. */
            <p className="muted">{playing.statusMessage || 'This is not ready to play yet.'}</p>
          ) : playing.kind === 'VIDEO' ? (
            <video
              className="library__media"
              src={playing.mediaUrl}
              controls
              /* Never autoplay. Sound starting by itself is unpleasant in
                 general and genuinely startling at 2am with headphones on. */
              preload="metadata"
            >
              {/* No caption track exists for user uploads. Saying so is more
                  honest than an empty <track> that implies one. */}
              Your browser cannot play this video.
            </video>
          ) : (
            <audio className="library__media" src={playing.mediaUrl} controls preload="metadata">
              Your browser cannot play this audio.
            </audio>
          )}

          {playing.description && (
            <p className="muted" style={{ marginTop: 'var(--space-4)' }}>{playing.description}</p>
          )}
        </section>
      )}

      <div className="row row--wrap library__filters" role="group" aria-label="Filters">
        <button
          type="button"
          className={`chip ${!activeTag && !activeKind ? 'chip--on' : ''}`}
          aria-pressed={!activeTag && !activeKind}
          onClick={() => { setActiveTag(null); setActiveKind(null); }}
        >
          Everything
        </button>
        <button
          type="button"
          className={`chip ${activeKind === 'AUDIO' ? 'chip--on' : ''}`}
          aria-pressed={activeKind === 'AUDIO'}
          onClick={() => setActiveKind(activeKind === 'AUDIO' ? null : 'AUDIO')}
        >
          Audio
        </button>
        <button
          type="button"
          className={`chip ${activeKind === 'VIDEO' ? 'chip--on' : ''}`}
          aria-pressed={activeKind === 'VIDEO'}
          onClick={() => setActiveKind(activeKind === 'VIDEO' ? null : 'VIDEO')}
        >
          Video
        </button>
        {tags.map((tag) => (
          <button
            key={tag}
            type="button"
            className={`chip ${activeTag === tag ? 'chip--on' : ''}`}
            aria-pressed={activeTag === tag}
            onClick={() => setActiveTag(activeTag === tag ? null : tag)}
          >
            {tag}
          </button>
        ))}
      </div>

      {loading ? (
        <SkeletonGroup label="Loading the library">
          <div className="grid grid--cards">
            <SkeletonContentCard /><SkeletonContentCard /><SkeletonContentCard />
          </div>
        </SkeletonGroup>
      ) : items.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="🎧"
            title="Nothing matches that"
            description="Try clearing the filters."
          />
        </div>
      ) : (
        <div className="grid grid--cards">
          {items.map((item) => (
            <motion.article
              className="card library__item"
              key={item.id}
              variants={cardIn}
              initial="hidden"
              animate="visible"
              transition={respectMotion()}
            >
              <div className="row row--wrap" style={{ marginBottom: 'var(--space-3)' }}>
                <Badge tone="neutral">{item.kind === 'VIDEO' ? 'Video' : 'Audio'}</Badge>
                {item.durationSeconds !== null && (
                  <Badge tone="neutral">{formatDuration(item.durationSeconds)}</Badge>
                )}
                {item.source === 'OFFICIAL' && <Badge tone="accent">Official</Badge>}
                {!item.ready && <Badge tone="warning">Processing</Badge>}
              </div>

              <h2 className="library__title">{item.title}</h2>
              {item.description && (
                <p className="library__description muted">{item.description}</p>
              )}

              <div className="row row--wrap library__tags">
                {item.tags.map((tag) => (
                  <span className="library__tag" key={tag}>{tag}</span>
                ))}
              </div>

              <div className="row row--between library__actions">
                <Button size="sm" onClick={() => void play(item)} disabled={!item.ready}>
                  {item.kind === 'VIDEO' ? 'Watch' : 'Listen'}
                </Button>
                <button
                  type="button"
                  className={`library__favourite ${item.favourited ? 'library__favourite--on' : ''}`}
                  onClick={() => void toggleFavourite(item)}
                  aria-label={item.favourited
                    ? `Remove ${item.title} from your saved items`
                    : `Save ${item.title}`}
                >
                  <span aria-hidden="true">{item.favourited ? '★' : '☆'}</span>
                </button>
              </div>
            </motion.article>
          ))}
        </div>
      )}
    </div>
  );
}

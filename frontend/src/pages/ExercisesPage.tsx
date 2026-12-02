/**
 * Guided exercises.
 *
 * The body arrives as markdown. It is rendered by `renderSafeMarkdown` below,
 * which supports a deliberately tiny subset and escapes everything else -
 * see that function for why a markdown library is not used here.
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { motion } from 'framer-motion';
import api from '../lib/endpoints';
import { cardIn, prefersReducedMotion, respectMotion } from '../lib/animations';
import { formatMinutes } from '../lib/dates';
import { ExerciseAnimator, ExerciseCardVisual } from '../components/exercises/ExerciseAnimator';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { EmptyState } from '../components/ui/EmptyState';
import { Modal } from '../components/ui/Modal';
import { SkeletonGroup, SkeletonContentCard } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import type { ExerciseKind, ExerciseResponse } from '../lib/types';
import './ExercisesPage.css';

const KIND_LABELS: Record<ExerciseKind, string> = {
  BREATHING: 'Breathing',
  GROUNDING: 'Grounding',
  CBT_WORKSHEET: 'Thought work',
  JOURNAL_PROMPT: 'Writing',
  GUIDED_MEDITATION: 'Meditation',
};

/**
 * Renders a very small subset of markdown as React elements.
 *
 * WHY NOT A MARKDOWN LIBRARY
 * Every markdown renderer's natural output is an HTML string, which in React
 * means `dangerouslySetInnerHTML`. That is fine for content you wrote and a
 * cross-site scripting hole for content you did not - and exercises can be
 * contributed by verified practitioners, so this text is not entirely ours.
 *
 * Returning React elements instead means React escapes every piece of text
 * automatically. There is no HTML string anywhere in this function, so there
 * is nothing to sanitise and nothing to get wrong. The cost is that only
 * headings, paragraphs, list items and bold are supported, which is all the
 * exercises actually use.
 *
 * This app contains no `dangerouslySetInnerHTML` at all. That is a deliberate
 * property worth keeping.
 */
function renderSafeMarkdown(markdown: string): React.ReactNode[] {
  const blocks: React.ReactNode[] = [];
  const lines = markdown.split('\n');
  let listBuffer: string[] = [];

  /** Turns **bold** into <strong>, leaving all other text as text. */
  function withBold(text: string, keyPrefix: string): React.ReactNode[] {
    return text.split(/(\*\*[^*]+\*\*)/g).map((piece, index) => {
      if (piece.startsWith('**') && piece.endsWith('**') && piece.length > 4) {
        return <strong key={`${keyPrefix}-b${index}`}>{piece.slice(2, -2)}</strong>;
      }
      return piece;
    });
  }

  function flushList() {
    if (listBuffer.length === 0) return;
    blocks.push(
      <ul key={`list-${blocks.length}`}>
        {listBuffer.map((item, index) => (
          <li key={index}>{withBold(item, `li-${blocks.length}-${index}`)}</li>
        ))}
      </ul>,
    );
    listBuffer = [];
  }

  lines.forEach((rawLine, lineIndex) => {
    const line = rawLine.trim();

    if (line.startsWith('- ') || line.startsWith('* ')) {
      listBuffer.push(line.slice(2));
      return;
    }
    flushList();

    if (line.length === 0) return;

    if (line.startsWith('### ')) {
      blocks.push(<h4 key={lineIndex}>{withBold(line.slice(4), `h4-${lineIndex}`)}</h4>);
    } else if (line.startsWith('## ')) {
      blocks.push(<h3 key={lineIndex}>{withBold(line.slice(3), `h3-${lineIndex}`)}</h3>);
    } else if (line.startsWith('# ')) {
      blocks.push(<h2 key={lineIndex}>{withBold(line.slice(2), `h2-${lineIndex}`)}</h2>);
    } else {
      blocks.push(<p key={lineIndex}>{withBold(line, `p-${lineIndex}`)}</p>);
    }
  });

  flushList();
  return blocks;
}

export function ExercisesPage() {
  const { show } = useToast();
  const [exercises, setExercises] = useState<ExerciseResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [filter, setFilter] = useState<ExerciseKind | 'ALL'>('ALL');
  const [open, setOpen] = useState<ExerciseResponse | null>(null);
  const [completing, setCompleting] = useState(false);
  const sessionRef = useRef<{ elapsedSeconds: number; note: string }>({
    elapsedSeconds: 0,
    note: '',
  });
  const reduced = prefersReducedMotion();

  const handleSessionUpdate = useCallback((info: { elapsedSeconds: number; note: string }) => {
    sessionRef.current = info;
  }, []);

  useEffect(() => {
    api.exercises.list()
      .then(setExercises)
      .catch(() => show('We could not load the exercises.', 'danger'))
      .finally(() => setLoading(false));
  }, [show]);

  const visible = useMemo(
    () => (filter === 'ALL' ? exercises : exercises.filter((one) => one.kind === filter)),
    [exercises, filter]);

  /** The kinds actually present, so the filter never offers an empty option. */
  const availableKinds = useMemo(
    () => Array.from(new Set(exercises.map((one) => one.kind))),
    [exercises]);

  async function markComplete(exercise: ExerciseResponse) {
    setCompleting(true);
    try {
      const { elapsedSeconds, note } = sessionRef.current;
      const streak = await api.exercises.complete(exercise.id, {
        durationSeconds: elapsedSeconds > 0 ? elapsedSeconds : null,
        privateNote: note,
      });
      setExercises((current) => current.map((candidate) =>
        candidate.id === exercise.id
          ? { ...candidate, completedByMe: true, completionCount: candidate.completionCount + 1 }
          : candidate));
      setOpen(null);
      show(streak.currentCount > 1
        ? `Done. That is ${streak.currentCount} days in a row.`
        : 'Done. Well done for making the time.');
    } catch {
      show('We could not record that.', 'danger');
    } finally {
      setCompleting(false);
    }
  }

  return (
    <div className="page">
      <header className="page-header">
        <h1>Exercises</h1>
        <p className="page-header__subtitle">
          Short practices you can do now. There is no streak to protect and
          nothing here will nag you.
        </p>
      </header>

      {availableKinds.length > 1 && (
        <div className="row row--wrap exercise-filters" role="group" aria-label="Filter by kind">
          <button
            type="button"
            className={`chip ${filter === 'ALL' ? 'chip--on' : ''}`}
            aria-pressed={filter === 'ALL'}
            onClick={() => setFilter('ALL')}
          >
            Everything
          </button>
          {availableKinds.map((kind) => (
            <button
              key={kind}
              type="button"
              className={`chip ${filter === kind ? 'chip--on' : ''}`}
              aria-pressed={filter === kind}
              onClick={() => setFilter(kind)}
            >
              {KIND_LABELS[kind] ?? kind}
            </button>
          ))}
        </div>
      )}

      {loading ? (
        <SkeletonGroup label="Loading the exercises">
          <div className="grid grid--cards">
            <SkeletonContentCard />
            <SkeletonContentCard />
            <SkeletonContentCard />
          </div>
        </SkeletonGroup>
      ) : visible.length === 0 ? (
        <div className="card">
          <EmptyState icon="🧘" title="Nothing here yet" />
        </div>
      ) : (
        <div className="grid grid--cards">
          {visible.map((exercise, index) => (
            <motion.button
              type="button"
              className="card exercise"
              key={exercise.id}
              variants={cardIn}
              initial="hidden"
              animate="visible"
              whileHover={reduced ? undefined : { y: -3 }}
              whileTap={reduced ? undefined : { scale: 0.99 }}
              transition={respectMotion({ delay: Math.min(index * 0.04, 0.32) })}
              onClick={() => {
                sessionRef.current = { elapsedSeconds: 0, note: '' };
                setOpen(exercise);
              }}
            >
              <div className="exercise__top">
                <div className="row row--wrap">
                  <Badge tone="accent">{KIND_LABELS[exercise.kind] ?? exercise.kind}</Badge>
                  {exercise.durationMinutes !== null && (
                    <Badge tone="neutral">{formatMinutes(exercise.durationMinutes)}</Badge>
                  )}
                  {exercise.completedByMe && <Badge tone="success">Done before</Badge>}
                </div>
                <ExerciseCardVisual exercise={exercise} />
              </div>
              <h2 className="exercise__title">{exercise.title}</h2>
              <p className="exercise__summary muted">{exercise.summary}</p>
              <p className="subtle exercise__meta">
                {exercise.source === 'PSYCHIATRIST'
                  ? `Contributed by ${exercise.authorName}`
                  : 'From the MindSpace team'}
              </p>
            </motion.button>
          ))}
        </div>
      )}

      <Modal
        open={open !== null}
        onClose={() => setOpen(null)}
        title={open?.title ?? ''}
        size="lg"
        footer={
          <>
            <Button variant="secondary" onClick={() => setOpen(null)}>Close</Button>
            {open && (
              <Button loading={completing} onClick={() => void markComplete(open)}>
                I have done this
              </Button>
            )}
          </>
        }
      >
        {open && (
          <div>
            <ExerciseAnimator exercise={open} onSessionUpdate={handleSessionUpdate} />
            <div className="prose">
              <p className="muted">{open.summary}</p>
              {renderSafeMarkdown(open.bodyMarkdown)}
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}

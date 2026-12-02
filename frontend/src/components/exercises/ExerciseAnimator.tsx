/**
 * Interactive guided animation engine for mental health exercises.
 *
 * Every exercise in the library renders an animated guide inside its modal:
 * - Breathing exercises run a smooth phase-synced visual pacer (box tracer,
 *   expanding breathing orb, or continuous breath wave) with live countdowns.
 * - Grounding, meditation, CBT thought-work, and journal exercises run a
 *   step-by-step animated card guide with optional auto-advance timers,
 *   drifting-thought visualizers, and optional private reflection prompts.
 *
 * Also exports `ExerciseCardVisual`, a subtle continuous/reduced-motion-safe
 * emblem rendered on every exercise card in the library grid.
 */
import { useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { prefersReducedMotion, respectMotion } from '../../lib/animations';
import type { ExerciseKind, ExerciseResponse } from '../../lib/types';
import { Button } from '../ui/Button';
import './ExerciseAnimator.css';

export interface BreathPhase {
  label: string;
  cue: string;
  seconds: number;
  mode: 'inhale' | 'topup' | 'hold' | 'exhale' | 'rest';
}

interface BreathingConfig {
  type: 'breathing';
  eyebrow: string;
  shape: 'box' | 'orb' | 'wave';
  rounds: number;
  phases: BreathPhase[];
}

interface GuidedStep {
  badge: string;
  title: string;
  prompt: string;
  /** If set (> 0), auto-advances after this many seconds while playing. */
  seconds?: number;
  /** Optional text placeholder for CBT / journaling prompts. */
  inputPlaceholder?: string;
}

interface GuidedConfig {
  type: 'guided';
  eyebrow: string;
  autoPlayDefault: boolean;
  showDefusionStream?: boolean;
  steps: GuidedStep[];
}

export type ExerciseAnimationConfig = BreathingConfig | GuidedConfig;

const SLUG_CONFIGS: Record<string, ExerciseAnimationConfig> = {
  'box-breathing': {
    type: 'breathing',
    eyebrow: '4-4-4-4 Box Pacer',
    shape: 'box',
    rounds: 4,
    phases: [
      { label: 'Inhale', cue: 'Breathe in slowly through your nose', seconds: 4, mode: 'inhale' },
      { label: 'Hold', cue: 'Rest with your lungs comfortably full', seconds: 4, mode: 'hold' },
      { label: 'Exhale', cue: 'Breathe out evenly through your mouth', seconds: 4, mode: 'exhale' },
      { label: 'Hold', cue: 'Pause softly before the next breath', seconds: 4, mode: 'rest' },
    ],
  },
  '4-7-8-breathing': {
    type: 'breathing',
    eyebrow: '4-7-8 Calming Breath',
    shape: 'orb',
    rounds: 4,
    phases: [
      { label: 'Inhale', cue: 'Draw air quietly through your nose', seconds: 4, mode: 'inhale' },
      { label: 'Hold', cue: 'Let your shoulders drop while holding', seconds: 7, mode: 'hold' },
      { label: 'Exhale', cue: 'Release in one slow, soft whoosh', seconds: 8, mode: 'exhale' },
    ],
  },
  'physiological-sigh': {
    type: 'breathing',
    eyebrow: 'Double-Inhale Sigh Reset',
    shape: 'orb',
    rounds: 5,
    phases: [
      { label: 'Inhale', cue: 'Take a deep breath in through your nose', seconds: 2, mode: 'inhale' },
      { label: 'Top-up', cue: 'Take one quick extra sip of air at the top', seconds: 1, mode: 'topup' },
      { label: 'Long Sigh', cue: 'Let it all out slowly through your mouth', seconds: 6, mode: 'exhale' },
    ],
  },
  'coherent-breathing': {
    type: 'breathing',
    eyebrow: '5-5 Steady Breath Wave',
    shape: 'wave',
    rounds: 6,
    phases: [
      { label: 'Inhale', cue: 'Rise smoothly like an incoming wave', seconds: 5, mode: 'inhale' },
      { label: 'Exhale', cue: 'Fall gently back without pausing', seconds: 5, mode: 'exhale' },
    ],
  },
  'five-things-around-you': {
    type: 'guided',
    eyebrow: '5-4-3-2-1 Sensory Grounding',
    autoPlayDefault: false,
    steps: [
      { badge: '5', title: 'Five things you can see', prompt: 'Look around slowly and name 5 colours, shapes, or objects in view.' },
      { badge: '4', title: 'Four things you can feel', prompt: 'Notice textures: fabric, your chair, warm air, or your feet on the floor.' },
      { badge: '3', title: 'Three things you can hear', prompt: 'Listen for distant traffic, a fan hum, birds, or your own breath.' },
      { badge: '2', title: 'Two things you can smell', prompt: 'Notice whatever faint scent is in the room or on your clothes.' },
      { badge: '1', title: 'One thing you can taste', prompt: 'Just notice what taste is present right now — water, tea, or neutral.' },
    ],
  },
  'three-three-three-anchor': {
    type: 'guided',
    eyebrow: '3-3-3 Quick Anchor',
    autoPlayDefault: false,
    steps: [
      { badge: '3', title: 'Name 3 sights', prompt: 'Spot three ordinary things around you and silently name them.' },
      { badge: '3', title: 'Notice 3 sounds', prompt: 'Tune in to three separate sounds, near or far, without judging them.' },
      { badge: '3', title: 'Move 3 parts gently', prompt: 'Wiggle your fingers, roll your ankles, and slowly turn your head left to right.' },
    ],
  },
  'progressive-muscle-relaxation': {
    type: 'guided',
    eyebrow: 'Guided Tension & Release',
    autoPlayDefault: true,
    steps: [
      { badge: '1', title: 'Hands — gently tense', prompt: 'Curl both hands into loose fists and notice the tension.', seconds: 6 },
      { badge: '2', title: 'Hands — let go', prompt: 'Unfurl your fingers completely and feel the warmth returning.', seconds: 10 },
      { badge: '3', title: 'Shoulders — lift & hold', prompt: 'Lift your shoulders softly toward your ears without straining.', seconds: 6 },
      { badge: '4', title: 'Shoulders — drop & soften', prompt: 'Let your shoulders sink down with a slow exhale.', seconds: 10 },
      { badge: '5', title: 'Jaw & forehead — release', prompt: 'Unclench your back teeth and smooth the space between your brows.', seconds: 12 },
      { badge: '6', title: 'Feet — press & rest heavy', prompt: 'Press your heels gently into the floor, then let your legs rest loose.', seconds: 12 },
    ],
  },
  'two-minute-body-scan': {
    type: 'guided',
    eyebrow: 'Guided Head-to-Toe Scan',
    autoPlayDefault: true,
    steps: [
      { badge: '1', title: 'Forehead, eyes & jaw', prompt: 'Simply notice if anything feels tight here. Allow your jaw to rest slightly open.', seconds: 25 },
      { badge: '2', title: 'Chest & steady breath', prompt: 'Feel the quiet rise and fall behind your ribs without forcing the pace.', seconds: 30 },
      { badge: '3', title: 'Arms & hands', prompt: 'Notice warmth, coolness, or weight wherever your hands are resting.', seconds: 25 },
      { badge: '4', title: 'Legs & feet on the ground', prompt: 'Sense the floor holding your weight steadily underneath you.', seconds: 30 },
    ],
  },
  'naming-the-thought': {
    type: 'guided',
    eyebrow: 'Interactive Thought Check',
    autoPlayDefault: false,
    steps: [
      {
        badge: '1',
        title: 'The situation',
        prompt: 'What happened, in one calm, factual sentence?',
        inputPlaceholder: 'Optional: write one sentence (kept private to you)...',
      },
      {
        badge: '2',
        title: 'The automatic thought',
        prompt: 'What exact story or worry popped up in your mind?',
        inputPlaceholder: 'Optional: write the thought word-for-word...',
      },
      {
        badge: '3',
        title: 'The evidence',
        prompt: 'What facts support this worry — and what facts point another way?',
        inputPlaceholder: 'Optional: list one piece of counter-evidence...',
      },
      {
        badge: '4',
        title: 'A fairer version',
        prompt: 'If a kind friend told you this story, what balanced response would you offer them?',
        inputPlaceholder: 'Optional: write the kinder perspective...',
      },
    ],
  },
  'cognitive-defusion': {
    type: 'guided',
    eyebrow: 'Drifting-Thought Practice',
    autoPlayDefault: false,
    showDefusionStream: true,
    steps: [
      {
        badge: '1',
        title: 'Catch the sticky sentence',
        prompt: 'Write down or hold in mind the worrying thought pulling at your attention.',
        inputPlaceholder: 'Type a worry here to watch it drift (never shared unless you save)...',
      },
      {
        badge: '2',
        title: 'Step back one pace',
        prompt: 'Read it silently starting with: "I notice I am having the thought that..."',
      },
      {
        badge: '3',
        title: 'Watch it drift past',
        prompt: 'Notice that a thought is just passing words — not an order you must obey right now.',
      },
      {
        badge: '4',
        title: 'Choose one tiny next step',
        prompt: 'Pick one grounded, kind thing for the next 5 minutes (water, stretch, fresh air).',
      },
    ],
  },
  'three-lines-before-bed': {
    type: 'guided',
    eyebrow: 'Three-Line Wind Down',
    autoPlayDefault: false,
    steps: [
      {
        badge: '1',
        title: 'One thing that happened today',
        prompt: 'Keep it brief and ordinary — no need for big insights.',
        inputPlaceholder: 'Line 1 (optional)...',
      },
      {
        badge: '2',
        title: 'One thing harder than expected',
        prompt: 'Name it honestly so you do not have to keep carrying it silently.',
        inputPlaceholder: 'Line 2 (optional)...',
      },
      {
        badge: '3',
        title: 'One thing you are taking into tomorrow',
        prompt: 'A quiet intention, reminder, or permission to rest tonight.',
        inputPlaceholder: 'Line 3 (optional)...',
      },
    ],
  },
  'one-minute-gratitude-note': {
    type: 'guided',
    eyebrow: 'Three Small Anchors',
    autoPlayDefault: false,
    steps: [
      {
        badge: '1',
        title: 'One small sensory detail',
        prompt: 'Warm tea, soft light, quiet rain, or a comfortable chair.',
        inputPlaceholder: 'Optional note...',
      },
      {
        badge: '2',
        title: 'One steady helper',
        prompt: 'A person, pet, message, or quiet tool that eased your day a little.',
        inputPlaceholder: 'Optional note...',
      },
      {
        badge: '3',
        title: 'One kindness for yourself',
        prompt: 'Finish with one gentle sentence you actually deserve to hear right now.',
        inputPlaceholder: 'Optional note...',
      },
    ],
  },
};

function parseMarkdownSteps(markdown: string, fallbackKind: ExerciseKind): GuidedStep[] {
  const lines = markdown.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const steps: GuidedStep[] = [];
  for (const line of lines) {
    const numbered = /^\d+\.\s+(.+)$/.exec(line);
    const bulleted = /^[-*]\s+(.+)$/.exec(line);
    const text = (numbered?.[1] ?? bulleted?.[1] ?? '').replace(/\*\*/g, '').trim();
    if (text) {
      steps.push({
        badge: String(steps.length + 1),
        title: `Step ${steps.length + 1}`,
        prompt: text,
        seconds: fallbackKind === 'GUIDED_MEDITATION' ? 20 : undefined,
        inputPlaceholder:
          fallbackKind === 'CBT_WORKSHEET' || fallbackKind === 'JOURNAL_PROMPT'
            ? 'Optional reflection note...'
            : undefined,
      });
    }
  }
  if (steps.length > 0) return steps;
  return [
    {
      badge: '1',
      title: 'Take a steady pause',
      prompt: 'Read through the guide below at your own comfortable pace.',
      seconds: fallbackKind === 'GUIDED_MEDITATION' ? 20 : undefined,
    },
  ];
}

function getAnimationConfig(exercise: ExerciseResponse): ExerciseAnimationConfig {
  const preset = SLUG_CONFIGS[exercise.slug];
  if (preset) return preset;

  if (exercise.kind === 'BREATHING') {
    return {
      type: 'breathing',
      eyebrow: 'Guided Breathing Pacer',
      shape: 'orb',
      rounds: 4,
      phases: [
        { label: 'Inhale', cue: 'Breathe in gently', seconds: 4, mode: 'inhale' },
        { label: 'Hold', cue: 'Pause comfortably', seconds: 4, mode: 'hold' },
        { label: 'Exhale', cue: 'Let your breath go slowly', seconds: 6, mode: 'exhale' },
      ],
    };
  }

  const eyebrowByKind: Record<ExerciseKind, string> = {
    BREATHING: 'Guided Breathing',
    GROUNDING: 'Guided Grounding',
    CBT_WORKSHEET: 'Interactive Thought Guide',
    JOURNAL_PROMPT: 'Quiet Writing Prompts',
    GUIDED_MEDITATION: 'Timed Guided Meditation',
  };

  return {
    type: 'guided',
    eyebrow: eyebrowByKind[exercise.kind] ?? 'Guided Practice',
    autoPlayDefault: exercise.kind === 'GUIDED_MEDITATION',
    steps: parseMarkdownSteps(exercise.bodyMarkdown, exercise.kind),
  };
}

/** Subtle animated emblem rendered inside every exercise library card. */
export function ExerciseCardVisual({ exercise }: { exercise: ExerciseResponse }) {
  const reduced = prefersReducedMotion();

  if (exercise.kind === 'BREATHING') {
    const isBox = exercise.slug === 'box-breathing';
    return (
      <div className="ex-card-visual" aria-hidden="true">
        {isBox ? (
          <motion.span
            className="ex-card-visual__square"
            animate={reduced ? undefined : { rotate: [0, 90, 90, 180, 180, 270, 270, 360], scale: [0.9, 1.12, 1.12, 0.9, 0.9, 1.12, 1.12, 0.9] }}
            transition={{ duration: 8, repeat: Infinity, ease: 'easeInOut' }}
          />
        ) : (
          <motion.span
            className="ex-card-visual__dot"
            animate={reduced ? undefined : { scale: [0.75, 1.35, 0.75], opacity: [0.65, 1, 0.65] }}
            transition={{ duration: 4.5, repeat: Infinity, ease: 'easeInOut' }}
          />
        )}
      </div>
    );
  }

  if (exercise.kind === 'GUIDED_MEDITATION') {
    return (
      <div className="ex-card-visual" aria-hidden="true">
        <div className="ex-card-visual__bars">
          {[0, 0.25, 0.5].map((delay, idx) => (
            <motion.span
              key={idx}
              className="ex-card-visual__bar"
              animate={reduced ? { height: 10 } : { height: [6, 15, 7, 13, 6] }}
              transition={{ duration: 2.8, delay, repeat: Infinity, ease: 'easeInOut' }}
            />
          ))}
        </div>
      </div>
    );
  }

  if (exercise.kind === 'GROUNDING') {
    return (
      <div className="ex-card-visual" aria-hidden="true">
        <motion.span
          className="ex-card-visual__dot"
          animate={reduced ? undefined : { scale: [0.85, 1.15, 0.85] }}
          transition={{ duration: 3.2, repeat: Infinity, ease: 'easeInOut' }}
        />
      </div>
    );
  }

  return (
    <div className="ex-card-visual" aria-hidden="true">
      <motion.span
        className="ex-card-visual__square"
        animate={reduced ? undefined : { y: [1, -2, 1], opacity: [0.7, 1, 0.7] }}
        transition={{ duration: 3.4, repeat: Infinity, ease: 'easeInOut' }}
      />
    </div>
  );
}

interface ExerciseAnimatorProps {
  exercise: ExerciseResponse;
  onSessionUpdate?: (info: { elapsedSeconds: number; note: string }) => void;
}

export function ExerciseAnimator({ exercise, onSessionUpdate }: ExerciseAnimatorProps) {
  const config = useMemo(() => getAnimationConfig(exercise), [exercise]);
  const [elapsedSeconds, setElapsedSeconds] = useState(0);
  const [notesByStep, setNotesByStep] = useState<Record<number, string>>({});

  // Reset state cleanly whenever a different exercise is opened.
  useEffect(() => {
    setElapsedSeconds(0);
    setNotesByStep({});
  }, [exercise.id]);

  // Bubble elapsed session time + combined reflection notes upward.
  useEffect(() => {
    if (!onSessionUpdate) return;
    const noteLines = Object.entries(notesByStep)
      .sort(([a], [b]) => Number(a) - Number(b))
      .map(([, val]) => val.trim())
      .filter(Boolean);
    onSessionUpdate({
      elapsedSeconds,
      note: noteLines.join('\n').slice(0, 1000),
    });
  }, [elapsedSeconds, notesByStep, onSessionUpdate]);

  if (config.type === 'breathing') {
    return (
      <BreathingPacer
        key={exercise.id}
        config={config}
        elapsedSeconds={elapsedSeconds}
        onTickSecond={() => setElapsedSeconds((s) => s + 1)}
      />
    );
  }

  return (
    <GuidedStepPlayer
      key={exercise.id}
      config={config}
      elapsedSeconds={elapsedSeconds}
      onTickSecond={() => setElapsedSeconds((s) => s + 1)}
      notesByStep={notesByStep}
      onChangeNote={(idx, value) => setNotesByStep((prev) => ({ ...prev, [idx]: value }))}
    />
  );
}

function BreathingPacer({
  config,
  elapsedSeconds,
  onTickSecond,
}: {
  config: BreathingConfig;
  elapsedSeconds: number;
  onTickSecond: () => void;
}) {
  const firstPhase: BreathPhase = config.phases[0] ?? {
    label: 'Inhale',
    cue: 'Breathe gently',
    seconds: 4,
    mode: 'inhale',
  };
  const reduced = prefersReducedMotion();
  const [running, setRunning] = useState(true);
  const [round, setRound] = useState(1);
  const [phaseIdx, setPhaseIdx] = useState(0);
  const [secondsLeft, setSecondsLeft] = useState(firstPhase.seconds);
  const [finished, setFinished] = useState(false);

  const currentPhase = config.phases[phaseIdx] ?? firstPhase;
  const tickRef = useRef(onTickSecond);
  tickRef.current = onTickSecond;

  useEffect(() => {
    if (!running || finished) return;
    const timer = window.setInterval(() => {
      tickRef.current();
      setSecondsLeft((prev) => {
        if (prev > 1) return prev - 1;
        const nextPhaseIdx = phaseIdx + 1;
        if (nextPhaseIdx < config.phases.length) {
          setPhaseIdx(nextPhaseIdx);
          return config.phases[nextPhaseIdx]?.seconds ?? firstPhase.seconds;
        }
        if (round < config.rounds) {
          setRound((r) => r + 1);
          setPhaseIdx(0);
          return firstPhase.seconds;
        }
        setFinished(true);
        setRunning(false);
        return 0;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [running, finished, phaseIdx, round, config, firstPhase.seconds]);

  function reset() {
    setRound(1);
    setPhaseIdx(0);
    setSecondsLeft(firstPhase.seconds);
    setFinished(false);
    setRunning(true);
  }

  const orbScale = (() => {
    if (finished) return 0.92;
    switch (currentPhase.mode) {
      case 'inhale':
        return 1.06;
      case 'topup':
        return 1.2;
      case 'hold':
        return 1.12;
      case 'exhale':
        return 0.72;
      case 'rest':
        return 0.72;
    }
  })();

  const phaseElapsedRatio =
    currentPhase.seconds > 0
      ? (currentPhase.seconds - secondsLeft + 1) / currentPhase.seconds
      : 1;

  // Box tracer corner coordinates (in a 220x220 viewBox).
  const boxPoint = (() => {
    const min = 18;
    const max = 202;
    const t = Math.min(1, Math.max(0, phaseElapsedRatio));
    switch (phaseIdx % 4) {
      case 0:
        return { x: min + (max - min) * t, y: min };
      case 1:
        return { x: max, y: min + (max - min) * t };
      case 2:
        return { x: max - (max - min) * t, y: max };
      default:
        return { x: min, y: max - (max - min) * t };
    }
  })();

  return (
    <section className="ex-anim" aria-label={config.eyebrow}>
      <div className="ex-anim__header">
        <span className="ex-anim__eyebrow">{config.eyebrow}</span>
        <div className="ex-anim__stats">
          <span>Round {round} of {config.rounds}</span>
          <span>{elapsedSeconds}s elapsed</span>
        </div>
      </div>

      <div className="ex-breath">
        <div className="ex-breath__stage">
          {config.shape === 'box' && (
            <svg className="ex-breath__box-svg" viewBox="0 0 220 220" aria-hidden="true">
              <rect
                x="18"
                y="18"
                width="184"
                height="184"
                rx="22"
                fill="none"
                stroke="var(--border-strong)"
                strokeWidth="3"
              />
              {!finished && (
                <motion.circle
                  cx={0}
                  cy={0}
                  r="8"
                  fill="var(--accent)"
                  initial={{ x: boxPoint.x, y: boxPoint.y }}
                  animate={{ x: boxPoint.x, y: boxPoint.y }}
                  transition={reduced ? { duration: 0 } : { duration: 0.9, ease: 'linear' }}
                />
              )}
            </svg>
          )}

          {config.shape === 'wave' && (
            <svg className="ex-breath__wave-svg" viewBox="0 0 220 220" aria-hidden="true">
              <motion.path
                d="M 12 110 Q 64 55 110 110 T 208 110"
                fill="none"
                stroke="var(--border-strong)"
                strokeWidth="3"
                strokeLinecap="round"
                initial={{ d: 'M 12 110 Q 64 55 110 110 T 208 110' }}
                animate={
                  reduced
                    ? undefined
                    : {
                        d:
                          currentPhase.mode === 'inhale'
                            ? 'M 12 124 Q 64 46 110 110 T 208 96'
                            : 'M 12 96 Q 64 172 110 110 T 208 124',
                      }
                }
                transition={{ duration: currentPhase.seconds, ease: 'easeInOut' }}
              />
            </svg>
          )}

          {config.shape === 'orb' && (
            <>
              <motion.div
                className="ex-breath__halo"
                animate={reduced ? undefined : { scale: orbScale * 1.06, opacity: [0.45, 0.85, 0.45] }}
                transition={{ duration: Math.max(1, currentPhase.seconds), ease: 'easeInOut' }}
              />
              <motion.div
                className="ex-breath__ring"
                animate={reduced ? undefined : { scale: orbScale }}
                transition={{ duration: 0.95, ease: 'easeInOut' }}
              />
            </>
          )}

          <motion.div
            className="ex-breath__orb"
            animate={reduced ? undefined : { scale: orbScale }}
            transition={{ duration: 0.95, ease: 'easeInOut' }}
          >
            <span className="ex-breath__count">{finished ? '✓' : secondsLeft}</span>
            <span className="ex-breath__phase-label">
              {finished ? 'Complete' : currentPhase.label}
            </span>
          </motion.div>
        </div>

        <p className="ex-breath__cue" aria-live="polite">
          {finished
            ? 'All rounds complete. Take a quiet moment to notice how your body feels.'
            : currentPhase.cue}
        </p>

        <div className="ex-breath__phases" aria-hidden="true">
          {config.phases.map((p, idx) => (
            <span
              key={`${p.label}-${idx}`}
              className={`ex-breath__pill ${!finished && idx === phaseIdx ? 'ex-breath__pill--active' : ''}`}
            >
              {p.label} {p.seconds}s
            </span>
          ))}
        </div>

        <div className="ex-anim__controls">
          {!finished ? (
            <Button
              size="sm"
              variant={running ? 'secondary' : 'primary'}
              onClick={() => setRunning((r) => !r)}
            >
              {running ? 'Pause pacer' : 'Resume pacer'}
            </Button>
          ) : null}
          <Button size="sm" variant="ghost" onClick={reset}>
            Restart
          </Button>
        </div>
      </div>
    </section>
  );
}

function GuidedStepPlayer({
  config,
  elapsedSeconds,
  onTickSecond,
  notesByStep,
  onChangeNote,
}: {
  config: GuidedConfig;
  elapsedSeconds: number;
  onTickSecond: () => void;
  notesByStep: Record<number, string>;
  onChangeNote: (stepIdx: number, value: string) => void;
}) {
  const firstStep: GuidedStep = config.steps[0] ?? {
    badge: '1',
    title: 'Pause',
    prompt: 'Take a calm breath.',
  };
  const reduced = prefersReducedMotion();
  const [stepIdx, setStepIdx] = useState(0);
  const [autoPlay, setAutoPlay] = useState(config.autoPlayDefault);
  const step = config.steps[stepIdx] ?? firstStep;
  const [stepRemaining, setStepRemaining] = useState(step.seconds ?? 0);

  const tickRef = useRef(onTickSecond);
  tickRef.current = onTickSecond;

  useEffect(() => {
    setStepRemaining(config.steps[stepIdx]?.seconds ?? 0);
  }, [stepIdx, config.steps]);

  useEffect(() => {
    const timer = window.setInterval(() => {
      tickRef.current();
      if (autoPlay && step.seconds) {
        setStepRemaining((prev) => {
          if (prev > 1) return prev - 1;
          if (stepIdx < config.steps.length - 1) {
            setStepIdx((idx) => idx + 1);
            return config.steps[stepIdx + 1]?.seconds ?? 0;
          }
          setAutoPlay(false);
          return 0;
        });
      }
    }, 1000);
    return () => window.clearInterval(timer);
  }, [autoPlay, step.seconds, stepIdx, config.steps]);

  const hasTimedSteps = config.steps.some((s) => typeof s.seconds === 'number' && s.seconds > 0);
  const isLastStep = stepIdx === config.steps.length - 1;
  const defusionText = (notesByStep[0] ?? '').trim() || 'I might get everything wrong today';

  return (
    <section className="ex-anim" aria-label={config.eyebrow}>
      <div className="ex-anim__header">
        <span className="ex-anim__eyebrow">{config.eyebrow}</span>
        <div className="ex-anim__stats">
          <span>Step {stepIdx + 1} of {config.steps.length}</span>
          <span>{elapsedSeconds}s elapsed</span>
        </div>
      </div>

      <div className="ex-guided">
        <div className="ex-guided__progress" role="tablist" aria-label="Exercise steps">
          {config.steps.map((s, idx) => (
            <button
              key={s.title}
              type="button"
              role="tab"
              aria-selected={idx === stepIdx}
              aria-label={`Step ${idx + 1}: ${s.title}`}
              className="ex-guided__seg"
              onClick={() => setStepIdx(idx)}
            >
              <motion.span
                className="ex-guided__seg-fill"
                initial={false}
                animate={{ scaleX: idx <= stepIdx ? 1 : 0 }}
                transition={respectMotion({ duration: 0.25 })}
              />
            </button>
          ))}
        </div>

        <AnimatePresence mode="wait">
          <motion.div
            key={`${stepIdx}-${step.title}`}
            className="ex-guided__stage"
            initial={reduced ? { opacity: 1 } : { opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={reduced ? { opacity: 1 } : { opacity: 0, y: -10 }}
            transition={respectMotion({ duration: 0.24 })}
          >
            <div className="ex-guided__visual">
              <div className="ex-guided__orb-wrap" aria-hidden="true">
                <motion.span
                  className="ex-guided__ripple"
                  animate={reduced ? undefined : { scale: [0.92, 1.24, 0.92], opacity: [0.7, 0.25, 0.7] }}
                  transition={{ duration: 3.6, repeat: Infinity, ease: 'easeInOut' }}
                />
                <span className="ex-guided__badge">{step.badge}</span>
              </div>
              <div>
                <h3 className="ex-guided__step-title">{step.title}</h3>
                <p className="ex-guided__step-body">{step.prompt}</p>
              </div>
            </div>

            {config.showDefusionStream && stepIdx >= 1 && (
              <div className="ex-guided__defusion-stream" aria-live="polite">
                <motion.p
                  className="ex-guided__defusion-thought"
                  animate={
                    reduced || stepIdx < 2
                      ? { x: 0, opacity: 1 }
                      : { x: [0, 36, 72], opacity: [1, 0.7, 0.25] }
                  }
                  transition={{ duration: 6, repeat: stepIdx >= 2 ? Infinity : 0, ease: 'easeInOut' }}
                >
                  &ldquo;I notice I am having the thought that {defusionText}&rdquo;
                </motion.p>
              </div>
            )}

            {step.inputPlaceholder && (
              <textarea
                className="ex-guided__input"
                value={notesByStep[stepIdx] ?? ''}
                onChange={(e) => onChangeNote(stepIdx, e.target.value)}
                placeholder={step.inputPlaceholder}
                aria-label={step.title}
              />
            )}

            {step.seconds && step.seconds > 0 && (
              <div>
                <div className="ex-anim__stats" style={{ marginBottom: 'var(--space-1)' }}>
                  <span>Guided cue timer</span>
                  <span>{stepRemaining}s left</span>
                </div>
                <div className="ex-guided__timer-bar" aria-hidden="true">
                  <motion.div
                    className="ex-guided__timer-fill"
                    initial={{ width: '100%' }}
                    animate={{ width: `${Math.max(0, (stepRemaining / step.seconds) * 100)}%` }}
                    transition={reduced ? { duration: 0 } : { duration: 0.4, ease: 'linear' }}
                  />
                </div>
              </div>
            )}
          </motion.div>
        </AnimatePresence>

        <div className="ex-anim__controls">
          <Button
            size="sm"
            variant="ghost"
            disabled={stepIdx === 0}
            onClick={() => setStepIdx((i) => Math.max(0, i - 1))}
          >
            Previous
          </Button>
          {hasTimedSteps && (
            <Button
              size="sm"
              variant="secondary"
              onClick={() => setAutoPlay((v) => !v)}
            >
              {autoPlay ? 'Pause auto-advance' : 'Auto-advance'}
            </Button>
          )}
          <Button
            size="sm"
            variant={isLastStep ? 'secondary' : 'primary'}
            disabled={isLastStep}
            onClick={() => setStepIdx((i) => Math.min(config.steps.length - 1, i + 1))}
          >
            {isLastStep ? 'Final step' : 'Next step'}
          </Button>
        </div>
      </div>
    </section>
  );
}

/**
 * Today's check-in: pick a face, optionally add a note.
 *
 * DESIGN CONSTRAINT THAT DRIVES EVERYTHING HERE
 * This has to be usable by somebody who has almost nothing left in the tank.
 * So the score is one tap and nothing else is required - no note, no
 * confirmation dialog. The note is visibly optional and comes *after* the
 * score is already saved, so the entry exists even if they close the tab
 * immediately.
 *
 * That ordering is the whole design. A form that collects everything and then
 * saves would lose the check-in of the person who most needed it to be easy.
 *
 * NOT BUILT: tagging a day with contributing factors ("Sleep", "Work").
 * It is a genuinely useful feature for spotting patterns, and it is not here
 * because `mood_entries` has no column for it. A UI for data the backend
 * cannot store would look finished and silently discard what people wrote,
 * which is worse than not offering it. See README.md, "What is deliberately
 * not built".
 */

import { useState } from 'react';
import { motion } from 'framer-motion';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { fadeInUp, pressable, respectMotion } from '../../lib/animations';
import type { MoodEntryResponse, MoodScore } from '../../lib/types';
import { Button } from '../ui/Button';
import './MoodCheckIn.css';

/** The five choices. Word, emoji and colour together - never colour alone. */
const CHOICES: ReadonlyArray<{ score: MoodScore; word: string; emoji: string }> = [
  { score: 1, word: 'Very low', emoji: '😔' },
  { score: 2, word: 'Low', emoji: '😕' },
  { score: 3, word: 'Okay', emoji: '😐' },
  { score: 4, word: 'Good', emoji: '🙂' },
  { score: 5, word: 'Great', emoji: '😄' },
];

interface MoodCheckInProps {
  /** Today's entry if there is one, so the control opens in the edited state. */
  existingEntry: MoodEntryResponse | null;
  /** Called after a successful save, so the parent can refresh the week. */
  onSaved: (entry: MoodEntryResponse) => void;
}

export function MoodCheckIn({ existingEntry, onSaved }: MoodCheckInProps) {
  const [score, setScore] = useState<MoodScore | null>(
    (existingEntry?.moodScore as MoodScore | undefined) ?? null);
  const [note, setNote] = useState(existingEntry?.note ?? '');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [justSaved, setJustSaved] = useState(false);

  const alreadyLogged = existingEntry !== null;

  /**
   * Saves the entry.
   *
   * POST for a first check-in, PUT to change one. Both hit /api/mood/today
   * and the server decides what "today" means using the user's own time zone,
   * so a check-in at 11pm in Auckland lands on the right day.
   */
  async function save(nextScore: MoodScore, nextNote: string) {
    setSaving(true);
    setError(null);
    try {
      // An empty note is sent as an empty string, not null: the backend's
      // LogMoodRequest declares it non-null, and sending null would fail
      // validation rather than clearing the note.
      const body = { moodScore: nextScore, note: nextNote };
      const saved = alreadyLogged
        ? await api.mood.updateToday(body)
        : await api.mood.logToday(body);
      onSaved(saved);
      setJustSaved(true);
      // The confirmation fades after a moment. It is not a modal, because
      // making somebody dismiss a dialog to acknowledge their own check-in
      // is exactly the kind of friction this screen is trying to avoid.
      window.setTimeout(() => setJustSaved(false), 2600);
    } catch (caught) {
      setError(caught instanceof ApiError
        ? caught.message
        : 'We could not save that. Please try again.');
    } finally {
      setSaving(false);
    }
  }

  /** Tapping a face saves immediately. This is the important interaction. */
  function chooseScore(next: MoodScore) {
    setScore(next);
    save(next, note);
  }

  return (
    <div className="checkin">
      <fieldset className="checkin__scores">
        <legend className="checkin__legend">
          {alreadyLogged ? 'How today is going' : 'How is today?'}
        </legend>

        <div className="checkin__options" role="radiogroup" aria-label="Today's mood">
          {CHOICES.map((choice) => (
            <motion.button
              key={choice.score}
              type="button"
              /* A radio group, not buttons: exactly one applies, and arrow
                 keys should move between them. */
              role="radio"
              aria-checked={score === choice.score}
              className={`checkin__option ${score === choice.score ? 'checkin__option--on' : ''}`}
              style={{ '--this-mood': `var(--mood-${choice.score})` } as React.CSSProperties}
              onClick={() => chooseScore(choice.score)}
              disabled={saving}
              {...pressable}
            >
              <span className="checkin__emoji" aria-hidden="true">{choice.emoji}</span>
              <span className="checkin__word">{choice.word}</span>
            </motion.button>
          ))}
        </div>
      </fieldset>

      {/* The note only appears once a score exists, because until then there
          is nothing to attach it to - and showing an empty form makes a
          one-tap action look like a two-field one. */}
      {score !== null && (
        <motion.div
          className="checkin__extras"
          variants={fadeInUp}
          initial="hidden"
          animate="visible"
          transition={respectMotion()}
        >
          <div className="field">
            <label className="field__label" htmlFor="mood-note">
              Anything you want to remember about today?
            </label>
            <span className="field__hint">Optional. Only you can see this.</span>
            <textarea
              id="mood-note"
              className="textarea"
              value={note}
              /* 500 is the column width in mood_entries. Enforcing it here
                 means somebody writing a long entry finds out before they
                 press save, not after the server rejects it. */
              maxLength={500}
              onChange={(event) => setNote(event.target.value)}
              placeholder="A sentence is plenty."
            />
          </div>


          <div className="row row--between checkin__footer">
            <span aria-live="polite" className="checkin__status">
              {justSaved && <span className="checkin__saved">Saved. Thank you.</span>}
              {error && <span className="field__error" role="alert">{error}</span>}
            </span>
            <Button
              onClick={() => save(score, note)}
              loading={saving}
              variant="secondary"
            >
              Save note
            </Button>
          </div>
        </motion.div>
      )}
    </div>
  );
}

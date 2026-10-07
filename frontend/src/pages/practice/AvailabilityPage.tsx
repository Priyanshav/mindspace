/**
 * Setting a practitioner's working hours.
 *
 * THE ONE THING TO UNDERSTAND ABOUT THIS SCREEN
 * The times here are wall-clock times in the practitioner's own zone, not
 * moments. "09:00" means nine in the morning where they are, permanently -
 * including after the clocks change. That is what a working pattern actually
 * means to a human, and it is why the backend stores a LocalTime plus a
 * timezone rather than an instant.
 *
 * If this screen converted to UTC before saving, every practitioner's whole
 * week would shift by an hour twice a year. So it does no timezone maths at
 * all: the strings the user types are the strings that get sent.
 *
 * THE SECOND THING
 * Saving replaces the entire pattern. The endpoint is a PUT of the complete
 * week, so a line the user deleted here is deleted on the server. That is
 * stated on the screen, because "I removed Friday and it came back" and "I
 * removed Friday and lost my whole week" are both bad surprises.
 *
 * Existing bookings are never touched by this. Narrowing your hours does not
 * cancel a session someone already booked - it only stops new ones.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import type { AvailabilityRuleRequest, AvailabilityRuleResponse } from '../../lib/types';
import './PracticePages.css';

/**
 * Day names in the backend's order: 0 is Monday.
 *
 * Written out rather than derived from a date, because deriving weekday names
 * from dates is where the Sunday-is-0 versus Monday-is-0 bugs come from. The
 * index into this array IS the value the API expects.
 */
const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

/** Session lengths offered. The backend accepts any value; these are sane. */
const SLOT_CHOICES = [30, 45, 50, 60, 90];

/** A line being edited on screen. Kept separate from the API shape. */
interface DraftRule {
  /** Lets React keep track of rows as they are added and removed. */
  key: string;
  dayOfWeek: number;
  startTime: string;
  endTime: string;
  slotMinutes: number;
}

/** Trims "09:00:00" down to "09:00" for an <input type="time">. */
function toInputTime(serverTime: string): string {
  return serverTime.slice(0, 5);
}

/** Counts how many sessions a line produces, so the user can sanity-check it. */
function slotsIn(rule: DraftRule): number {
  const [startHour = 0, startMinute = 0] = rule.startTime.split(':').map(Number);
  const [endHour = 0, endMinute = 0] = rule.endTime.split(':').map(Number);
  const minutes = (endHour * 60 + endMinute) - (startHour * 60 + startMinute);
  if (minutes <= 0 || rule.slotMinutes <= 0) return 0;
  return Math.floor(minutes / rule.slotMinutes);
}

let nextKey = 0;

export function AvailabilityPage() {
  const { show } = useToast();

  const [rules, setRules] = useState<DraftRule[]>([]);
  const [timezone, setTimezone] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [confirmingSave, setConfirmingSave] = useState(false);

  // Blocking out a single day is a different operation from the weekly
  // pattern - it is an exception to it, not part of it.
  const [blockDate, setBlockDate] = useState('');
  const [blockNote, setBlockNote] = useState('');
  const [blocking, setBlocking] = useState(false);

  const load = useCallback(async () => {
    try {
      const [saved, profile] = await Promise.all([
        api.appointments.myAvailabilityRules(),
        api.psychiatrists.myProfile(),
      ]);
      setRules(saved.map(toDraft));
      setTimezone(profile.timezone);
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not load your hours.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [show]);

  useEffect(() => {
    void load();
  }, [load]);

  function toDraft(rule: AvailabilityRuleResponse): DraftRule {
    nextKey += 1;
    return {
      key: `saved-${rule.id}-${nextKey}`,
      dayOfWeek: rule.dayOfWeek,
      startTime: toInputTime(rule.startTime),
      endTime: toInputTime(rule.endTime),
      slotMinutes: rule.slotMinutes,
    };
  }

  function addRule() {
    nextKey += 1;
    setRules([
      ...rules,
      {
        key: `new-${nextKey}`,
        dayOfWeek: 0,
        startTime: '09:00',
        endTime: '17:00',
        // Matches the backend's own default so a new line behaves the way the
        // rest of the system already assumes.
        slotMinutes: 50,
      },
    ]);
  }

  function updateRule(key: string, changes: Partial<DraftRule>) {
    setRules(rules.map((one) => (one.key === key ? { ...one, ...changes } : one)));
  }

  function removeRule(key: string) {
    setRules(rules.filter((one) => one.key !== key));
  }

  async function save() {
    setSaving(true);
    try {
      const body: AvailabilityRuleRequest[] = rules.map((one) => ({
        dayOfWeek: one.dayOfWeek,
        // Sent exactly as typed. No conversion, no Date object anywhere near
        // this - see the note at the top of the file.
        startTime: one.startTime,
        endTime: one.endTime,
        slotMinutes: one.slotMinutes,
      }));
      await api.appointments.setMyAvailabilityRules(body);
      setConfirmingSave(false);
      show('Your hours are saved.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not save.', 'danger');
    } finally {
      setSaving(false);
    }
  }

  async function blockOutDay() {
    setBlocking(true);
    try {
      // Omitting the times blocks the whole day, which is what this form does.
      await api.appointments.blockTime(blockDate, undefined, undefined, blockNote || undefined);
      setBlockDate('');
      setBlockNote('');
      show('That day is blocked out. Existing bookings are unaffected.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not save.', 'danger');
    } finally {
      setBlocking(false);
    }
  }

  // Lines the user has made impossible. Caught here so they find out while
  // looking at the row, not from a validation error after pressing save.
  const brokenRules = rules.filter((one) => slotsIn(one) === 0);

  return (
    <div className="page">
      <header className="page-header">
        <h1>My working hours</h1>
        <p className="page-header__subtitle">
          {timezone
            ? <>All times below are on your own clock in <strong>{timezone}</strong>. Patients see the same session at their local time.</>
            : 'All times below are on your own clock.'}
        </p>
      </header>

      {loading ? (
        <SkeletonGroup label="Loading your hours">
          <div className="card"><SkeletonText lines={4} /></div>
        </SkeletonGroup>
      ) : (
        <>
          <section className="card">
            <h2 className="card__title">Weekly pattern</h2>
            <p className="subtle">
              Add one line per block of time. Two lines on the same day are
              fine &mdash; that is how you leave a gap for lunch.
            </p>

            {rules.length === 0 ? (
              <p className="notice notice--info">
                You have no hours set, so nobody can book you. Add a line
                below to open your diary.
              </p>
            ) : (
              <div className="rules">
                {rules.map((rule) => {
                  const sessions = slotsIn(rule);
                  return (
                    <div
                      className={sessions === 0 ? 'rule rule--broken' : 'rule'}
                      key={rule.key}
                    >
                      <div className="field field--inline">
                        <label className="field__label" htmlFor={`day-${rule.key}`}>Day</label>
                        <select
                          id={`day-${rule.key}`}
                          className="select"
                          value={rule.dayOfWeek}
                          onChange={(event) =>
                            updateRule(rule.key, { dayOfWeek: Number(event.target.value) })}
                        >
                          {DAYS.map((day, index) => (
                            <option value={index} key={day}>{day}</option>
                          ))}
                        </select>
                      </div>

                      <div className="field field--inline">
                        <label className="field__label" htmlFor={`from-${rule.key}`}>From</label>
                        <input
                          id={`from-${rule.key}`}
                          className="input"
                          type="time"
                          value={rule.startTime}
                          onChange={(event) =>
                            updateRule(rule.key, { startTime: event.target.value })}
                        />
                      </div>

                      <div className="field field--inline">
                        <label className="field__label" htmlFor={`to-${rule.key}`}>To</label>
                        <input
                          id={`to-${rule.key}`}
                          className="input"
                          type="time"
                          value={rule.endTime}
                          onChange={(event) =>
                            updateRule(rule.key, { endTime: event.target.value })}
                        />
                      </div>

                      <div className="field field--inline">
                        <label className="field__label" htmlFor={`slot-${rule.key}`}>
                          Session length
                        </label>
                        <select
                          id={`slot-${rule.key}`}
                          className="select"
                          value={rule.slotMinutes}
                          onChange={(event) =>
                            updateRule(rule.key, { slotMinutes: Number(event.target.value) })}
                        >
                          {SLOT_CHOICES.map((minutes) => (
                            <option value={minutes} key={minutes}>{minutes} minutes</option>
                          ))}
                        </select>
                      </div>

                      <div className="rule__summary">
                        {sessions === 0 ? (
                          <span className="rule__error">
                            This makes no sessions &mdash; check the times.
                          </span>
                        ) : (
                          <span className="subtle">
                            {sessions} session{sessions === 1 ? '' : 's'}
                          </span>
                        )}
                      </div>

                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() => removeRule(rule.key)}
                        aria-label={`Remove ${DAYS[rule.dayOfWeek]} ${rule.startTime} to ${rule.endTime}`}
                      >
                        Remove
                      </Button>
                    </div>
                  );
                })}
              </div>
            )}

            <div className="row" style={{ marginTop: 'var(--space-4)' }}>
              <Button variant="secondary" onClick={addRule}>Add a block of time</Button>
              <Button
                onClick={() => setConfirmingSave(true)}
                disabled={brokenRules.length > 0}
              >
                Save my hours
              </Button>
            </div>
            {brokenRules.length > 0 && (
              <p className="subtle" style={{ marginTop: 'var(--space-2)' }}>
                Fix the highlighted lines first.
              </p>
            )}
          </section>

          <section className="card">
            <h2 className="card__title">Block out a day</h2>
            <p className="subtle">
              For a day off. This overrides your weekly pattern for that date
              only. Anything already booked stays booked &mdash; cancel those
              from your diary so the patient is told.
            </p>

            <div className="field">
              <label className="field__label" htmlFor="block-date">Date</label>
              <input
                id="block-date"
                className="input"
                type="date"
                value={blockDate}
                onChange={(event) => setBlockDate(event.target.value)}
              />
            </div>

            <div className="field">
              <label className="field__label" htmlFor="block-note">Note for yourself</label>
              <span className="field__hint">Only you see this.</span>
              <input
                id="block-note"
                className="input"
                type="text"
                value={blockNote}
                onChange={(event) => setBlockNote(event.target.value)}
                maxLength={200}
                placeholder="Conference"
              />
            </div>

            <Button
              variant="secondary"
              loading={blocking}
              onClick={() => void blockOutDay()}
              disabled={blockDate === ''}
            >
              Block that day out
            </Button>
          </section>
        </>
      )}

      <Modal
        open={confirmingSave}
        onClose={() => setConfirmingSave(false)}
        title="Save your working hours"
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmingSave(false)}>Cancel</Button>
            <Button loading={saving} onClick={() => void save()}>Save it</Button>
          </>
        }
      >
        <div className="stack">
          {/* The replace-everything behaviour is the surprising part, so it is
              spelled out at the moment of committing to it. */}
          <p>
            This replaces your whole weekly pattern with the{' '}
            {rules.length} line{rules.length === 1 ? '' : 's'} above. Anything
            you removed will no longer be bookable.
          </p>
          <p className="subtle">
            Sessions already in your diary are not affected. If you need to
            call one off, cancel it from your diary so the patient hears about
            it.
          </p>
        </div>
      </Modal>
    </div>
  );
}

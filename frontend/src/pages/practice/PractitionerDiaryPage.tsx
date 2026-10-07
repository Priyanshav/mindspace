/**
 * A practitioner's own diary: their upcoming and past sessions.
 *
 * WHAT MAKES THIS DIFFERENT FROM THE PATIENT'S APPOINTMENTS PAGE
 * A patient sees their bookings. A practitioner sees other people's health
 * information, so this screen is where clinical notes are written and where
 * the "who has read this note" trail lives.
 *
 * ABOUT THE NOTE BODY
 * The list endpoint tells us whether a note exists, never what it says. The
 * text only arrives from a separate read call, and that call writes an
 * access-log row before it returns. So opening a note is a recorded event,
 * including when the practitioner who wrote it opens it themselves. The UI
 * therefore does not pre-load notes to make the page feel faster - that would
 * fill the access log with reads nobody performed and make the trail useless
 * as evidence.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { formatDateTime, formatRelative } from '../../lib/dates';
import { Badge, statusTone, humaniseStatus } from '../../components/ui/Badge';
import { Button, LinkButton } from '../../components/ui/Button';
import { EmptyState } from '../../components/ui/EmptyState';
import { Modal } from '../../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import type { AppointmentResponse } from '../../lib/types';
import './PracticePages.css';

export function PractitionerDiaryPage() {
  const { show } = useToast();

  const [diary, setDiary] = useState<AppointmentResponse[]>([]);
  const [loading, setLoading] = useState(true);

  // Note editing state. `noteFor` is the appointment whose note is open.
  const [noteFor, setNoteFor] = useState<AppointmentResponse | null>(null);
  const [noteBody, setNoteBody] = useState('');
  const [shareWithPatient, setShareWithPatient] = useState(false);
  const [noteLoading, setNoteLoading] = useState(false);
  const [savingNote, setSavingNote] = useState(false);

  // Declining a request needs a reason, same as a cancellation.
  const [decliningId, setDecliningId] = useState<string | null>(null);
  const [declineReason, setDeclineReason] = useState('');
  const [declining, setDeclining] = useState(false);

  const load = useCallback(async () => {
    try {
      setDiary(await api.appointments.diary());
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not load your diary.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [show]);

  useEffect(() => {
    void load();
  }, [load]);

  async function confirm(appointmentId: string) {
    try {
      await api.appointments.confirm(appointmentId);
      show('Confirmed. The patient has been notified.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not go through.', 'danger');
    }
  }

  async function submitDecline() {
    if (decliningId === null) return;
    setDeclining(true);
    try {
      await api.appointments.reject(decliningId, declineReason);
      setDecliningId(null);
      setDeclineReason('');
      show('Declined, and they have been told why.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not go through.', 'danger');
    } finally {
      setDeclining(false);
    }
  }

  /**
   * Opens the note for a session.
   *
   * Fetches the existing text only when there is one to fetch. Calling the
   * read endpoint for a session with no note would 404, and more importantly
   * a read is logged - so we do not perform one speculatively.
   */
  async function openNote(appointment: AppointmentResponse) {
    setNoteFor(appointment);
    setNoteBody('');
    setShareWithPatient(false);

    if (!appointment.hasNote) return;

    setNoteLoading(true);
    try {
      const existing = await api.appointments.note(appointment.id);
      // body is null when the response is metadata-only. That should not
      // happen on this path - a practitioner reading their own note gets the
      // text - but the type says it can be, and silently rendering "null"
      // into a clinical record is worse than showing an empty box.
      setNoteBody(existing.body ?? '');
      setShareWithPatient(existing.sharedWithPatient);
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not open the note.', 'danger');
      setNoteFor(null);
    } finally {
      setNoteLoading(false);
    }
  }

  async function saveNote() {
    if (!noteFor) return;
    setSavingNote(true);
    try {
      await api.appointments.saveNote(noteFor.id, {
        body: noteBody,
        shareWithPatient,
      });
      setNoteFor(null);
      show(shareWithPatient ? 'Saved and shared with the patient.' : 'Saved.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'The note did not save.', 'danger');
    } finally {
      setSavingNote(false);
    }
  }

  // Split rather than sorted, because "needs me to do something" and "already
  // happened" are two different jobs and mixing them buries the first.
  const needsAnswer = diary.filter((one) => one.status === 'REQUESTED');
  const upcoming = diary.filter(
    (one) => one.status === 'CONFIRMED' && new Date(one.endsAt).getTime() > Date.now(),
  );
  const past = diary.filter(
    (one) => one.status !== 'REQUESTED'
      && !(one.status === 'CONFIRMED' && new Date(one.endsAt).getTime() > Date.now()),
  );

  return (
    <div className="page">
      <header className="page-header">
        <h1>My diary</h1>
        <p className="page-header__subtitle">
          Times are shown on your own clock. Patients see the same moment on
          theirs.
        </p>
      </header>

      {loading ? (
        <SkeletonGroup label="Loading your diary">
          <div className="card"><SkeletonText lines={5} /></div>
        </SkeletonGroup>
      ) : diary.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="🗓️"
            title="Nothing booked yet"
            description="Once your working hours are set, patients can request a session."
            action={<LinkButton to="/practice/availability">Set your hours</LinkButton>}
          />
        </div>
      ) : (
        <>
          {needsAnswer.length > 0 && (
            <section>
              <h2 className="section-heading">
                Waiting for you to confirm ({needsAnswer.length})
              </h2>
              <div className="stack">
                {needsAnswer.map((appointment) => (
                  <article className="card session session--pending" key={appointment.id}>
                    <div className="session__when">
                      <strong>{formatDateTime(appointment.startsAt)}</strong>
                      <span className="subtle">{formatRelative(appointment.startsAt)}</span>
                    </div>
                    <p className="session__who">{appointment.patientName}</p>
                    {appointment.patientNote && (
                      <blockquote className="session__note">{appointment.patientNote}</blockquote>
                    )}
                    <div className="row" style={{ marginTop: 'var(--space-3)' }}>
                      <Button size="sm" onClick={() => void confirm(appointment.id)}>
                        Confirm
                      </Button>
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() => { setDecliningId(appointment.id); setDeclineReason(''); }}
                      >
                        Decline
                      </Button>
                    </div>
                  </article>
                ))}
              </div>
            </section>
          )}

          <section>
            <h2 className="section-heading">Coming up</h2>
            {upcoming.length === 0 ? (
              <div className="card">
                <EmptyState icon="☕" title="Nothing coming up" description="Your diary is clear." />
              </div>
            ) : (
              <div className="stack">
                {upcoming.map((appointment) => (
                  <article className="card session" key={appointment.id}>
                    <div className="session__when">
                      <strong>{formatDateTime(appointment.startsAt)}</strong>
                      <span className="subtle">{formatRelative(appointment.startsAt)}</span>
                    </div>
                    <p className="session__who">{appointment.patientName}</p>
                    {appointment.patientNote && (
                      <blockquote className="session__note">{appointment.patientNote}</blockquote>
                    )}
                    <div className="row row--wrap" style={{ marginTop: 'var(--space-3)' }}>
                      {/* The join link only exists inside the session window.
                          A permanently visible button that fails when pressed
                          is worse than no button. */}
                      {appointment.canJoinNow && appointment.videoJoinUrl !== null ? (
                        <a
                          className="btn btn--primary btn--sm"
                          href={appointment.videoJoinUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                        >
                          Join the call
                        </a>
                      ) : (
                        <span className="subtle">
                          The call link opens shortly before the start time.
                        </span>
                      )}
                      <Button size="sm" variant="secondary" onClick={() => void openNote(appointment)}>
                        {appointment.hasNote ? 'Open the note' : 'Write a note'}
                      </Button>
                    </div>
                  </article>
                ))}
              </div>
            )}
          </section>

          {past.length > 0 && (
            <section>
              <h2 className="section-heading">Earlier</h2>
              <div className="stack">
                {past.map((appointment) => (
                  <article className="card session session--past" key={appointment.id}>
                    <div className="session__when">
                      <strong>{formatDateTime(appointment.startsAt)}</strong>
                      <Badge tone={statusTone(appointment.status)}>
                        {humaniseStatus(appointment.status)}
                      </Badge>
                    </div>
                    <p className="session__who">{appointment.patientName}</p>
                    {appointment.cancellationReason && (
                      <p className="subtle">Reason given: {appointment.cancellationReason}</p>
                    )}
                    <div className="row" style={{ marginTop: 'var(--space-3)' }}>
                      <Button size="sm" variant="secondary" onClick={() => void openNote(appointment)}>
                        {appointment.hasNote ? 'Open the note' : 'Write a note'}
                      </Button>
                    </div>
                  </article>
                ))}
              </div>
            </section>
          )}
        </>
      )}

      <Modal
        open={noteFor !== null}
        onClose={() => setNoteFor(null)}
        title={noteFor ? `Session note \u2014 ${noteFor.patientName}` : 'Session note'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setNoteFor(null)}>Cancel</Button>
            <Button
              loading={savingNote}
              onClick={() => void saveNote()}
              disabled={noteBody.trim().length === 0}
            >
              Save the note
            </Button>
          </>
        }
      >
        {noteLoading ? (
          <SkeletonText lines={5} />
        ) : (
          <div className="stack">
            {/* Both facts about this text box matter to the person typing in
                it, and neither is guessable from the UI. */}
            <p className="subtle">
              This is encrypted before it is stored, and every time it is
              opened &mdash; including by you &mdash; a row is added to its
              access log. Administrators cannot read it.
            </p>

            <div className="field">
              <label className="field__label" htmlFor="note-body">The note</label>
              <textarea
                id="note-body"
                className="textarea textarea--tall"
                value={noteBody}
                onChange={(event) => setNoteBody(event.target.value)}
                maxLength={20000}
              />
            </div>

            <label className="checkbox">
              <input
                type="checkbox"
                checked={shareWithPatient}
                onChange={(event) => setShareWithPatient(event.target.checked)}
              />
              <span>
                Let {noteFor?.patientName ?? 'the patient'} read this
              </span>
            </label>
            {shareWithPatient && (
              <p className="notice notice--info">
                They will be able to open this from their own appointments
                page. Write it as something for them to read.
              </p>
            )}

            {noteFor?.hasNote && (
              <p className="subtle">
                Saving replaces the previous version. There is one note per
                session, so there is never a question about which is the
                record.
              </p>
            )}
          </div>
        )}
      </Modal>

      <Modal
        open={decliningId !== null}
        onClose={() => setDecliningId(null)}
        title="Decline this request"
        footer={
          <>
            <Button variant="secondary" onClick={() => setDecliningId(null)}>Cancel</Button>
            <Button
              loading={declining}
              variant="danger"
              onClick={() => void submitDecline()}
              disabled={declineReason.trim().length < 5}
            >
              Decline
            </Button>
          </>
        }
      >
        <div className="stack">
          <div className="field">
            <label className="field__label" htmlFor="decline-reason">Why</label>
            <span className="field__hint">
              The patient is shown this. Someone who reached out for help and
              got a bare refusal may not try again, so if you can point them
              somewhere else, do.
            </span>
            <textarea
              id="decline-reason"
              className="textarea"
              value={declineReason}
              onChange={(event) => setDeclineReason(event.target.value)}
              maxLength={2000}
              placeholder="I'm not taking new patients this month, but Dr Lindqvist has space."
            />
          </div>
        </div>
      </Modal>
    </div>
  );
}

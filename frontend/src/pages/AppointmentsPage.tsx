/**
 * The patient's appointments.
 *
 * Split into what is coming and what has been, because those are two
 * different questions. Past sessions stay visible - there is no "clear
 * history", since a record of who you saw and when is exactly the sort of
 * thing people need for an insurance claim or a referral.
 */
import { useCallback, useEffect, useState } from 'react';
import api from '../lib/endpoints';
import { ApiError } from '../lib/api';
import { formatDateTime, isPast, minutesUntil } from '../lib/dates';
import { Badge, humaniseStatus, statusTone } from '../components/ui/Badge';
import { Button, LinkButton } from '../components/ui/Button';
import { EmptyState } from '../components/ui/EmptyState';
import { Modal } from '../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import type { AppointmentResponse } from '../lib/types';
import './AppointmentsPage.css';

export function AppointmentsPage() {
  const { show } = useToast();
  const [appointments, setAppointments] = useState<AppointmentResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [cancelling, setCancelling] = useState<AppointmentResponse | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async () => {
    try {
      setAppointments(await api.appointments.mine());
    } catch {
      show('We could not load your appointments.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [show]);

  useEffect(() => {
    void load();
  }, [load]);

  async function submitCancellation() {
    if (!cancelling) return;
    setSubmitting(true);
    try {
      await api.appointments.cancel(cancelling.id, cancelReason);
      setCancelling(null);
      setCancelReason('');
      show('Cancelled. They have been told.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'We could not cancel that.', 'danger');
    } finally {
      setSubmitting(false);
    }
  }

  const upcoming = appointments.filter((one) =>
    one.startsAt !== null && !isPast(one.startsAt));
  const past = appointments.filter((one) =>
    one.startsAt === null || isPast(one.startsAt));

  function renderCard(appointment: AppointmentResponse) {
    return (
      <article className="card appointment" key={appointment.id}>
        <div className="appointment__main">
          <div className="row row--wrap" style={{ marginBottom: 'var(--space-2)' }}>
            <strong>{appointment.psychiatristName}</strong>
            <Badge tone={statusTone(appointment.status)}>
              {humaniseStatus(appointment.status)}
            </Badge>
          </div>
          <p className="muted">
            {appointment.startsAt ? formatDateTime(appointment.startsAt) : 'Time to be confirmed'}
          </p>
          {appointment.patientNote && (
            <p className="subtle appointment__note">
              You wrote: &ldquo;{appointment.patientNote}&rdquo;
            </p>
          )}
          {appointment.cancellationReason && (
            <p className="subtle">Reason given: {appointment.cancellationReason}</p>
          )}

          {/* Only mentioned once a note exists, and only says whether it has
              been shared. The text itself is never fetched here - see the
              clinical note access rules in SECURITY.md. */}
          {appointment.hasNote && (
            <p className="subtle">
              {appointment.noteSharedWithMe
                ? 'Your practitioner has shared their notes from this session with you.'
                : 'Your practitioner wrote private notes after this session.'}
            </p>
          )}
        </div>

        <div className="appointment__actions">
          {appointment.canJoinNow && appointment.videoJoinUrl ? (
            <a
              className="btn btn--primary btn--md"
              href={appointment.videoJoinUrl}
              target="_blank"
              rel="noopener noreferrer"
            >
              Join the session
            </a>
          ) : appointment.status === 'CONFIRMED' && appointment.startsAt ? (
            /* Explains why there is no button yet, rather than showing a
               disabled one with no reason. */
            <p className="subtle">
              The link appears shortly before the start
              {minutesUntil(appointment.startsAt) > 0
                && ` — about ${Math.round(minutesUntil(appointment.startsAt) / 60)} hours away`}
            </p>
          ) : null}

          {(appointment.status === 'REQUESTED' || appointment.status === 'CONFIRMED')
            && appointment.startsAt && !isPast(appointment.startsAt) && (
            <Button variant="quiet" size="sm" onClick={() => setCancelling(appointment)}>
              Cancel
            </Button>
          )}
        </div>
      </article>
    );
  }

  return (
    <div className="page page--narrow">
      <header className="page-header">
        <h1>Appointments</h1>
      </header>

      {loading ? (
        <SkeletonGroup label="Loading your appointments">
          <div className="card"><SkeletonText lines={4} /></div>
        </SkeletonGroup>
      ) : appointments.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="📅"
            title="Nothing booked"
            description="Every practitioner in our directory has had their licence checked, and their prices are shown up front."
            action={<LinkButton to="/app/psychiatrists" size="sm">Find a psychiatrist</LinkButton>}
          />
        </div>
      ) : (
        <div className="stack stack--loose">
          <section>
            <h2 style={{ marginBottom: 'var(--space-4)' }}>Coming up</h2>
            {upcoming.length === 0
              ? <p className="muted">Nothing scheduled.</p>
              : <div className="stack">{upcoming.map(renderCard)}</div>}
          </section>

          {past.length > 0 && (
            <section>
              <h2 style={{ marginBottom: 'var(--space-4)' }}>Past sessions</h2>
              <div className="stack">{past.map(renderCard)}</div>
            </section>
          )}
        </div>
      )}

      <Modal
        open={cancelling !== null}
        onClose={() => setCancelling(null)}
        title="Cancel this appointment?"
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={() => setCancelling(null)}>
              Keep it
            </Button>
            <Button variant="danger" loading={submitting} onClick={() => void submitCancellation()}>
              Cancel it
            </Button>
          </>
        }
      >
        <div className="field">
          <label className="field__label" htmlFor="cancel-reason">
            Would you tell them why? (optional)
          </label>
          <span className="field__hint">
            It helps them plan, and you do not have to give a reason.
          </span>
          <textarea
            id="cancel-reason"
            className="textarea"
            value={cancelReason}
            onChange={(event) => setCancelReason(event.target.value)}
            maxLength={500}
          />
        </div>
      </Modal>
    </div>
  );
}

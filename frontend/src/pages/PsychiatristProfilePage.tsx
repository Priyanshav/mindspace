/**
 * One practitioner, their availability, and the booking flow.
 *
 * The confirmation step is not decoration. It restates the day, the time in
 * the patient's own words, the duration and the exact price before anything is
 * committed, because a mis-booked appointment costs somebody money and a
 * slot that a person who needed it could have had.
 */
import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { ApiError } from '../lib/api';
import api from '../lib/endpoints';
import { formatDateTime, formatMinutes } from '../lib/dates';
import { BookingCalendar } from '../components/appointments/BookingCalendar';
import { Avatar } from '../components/ui/Avatar';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Modal } from '../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import { formatMoney } from './PsychiatristsPage';
import type { AvailableSlot, DayAvailability, PractitionerResponse } from '../lib/types';

export function PsychiatristProfilePage() {
  const { profileId } = useParams<{ profileId: string }>();
  const { show } = useToast();

  const [practitioner, setPractitioner] = useState<PractitionerResponse | null>(null);
  const [days, setDays] = useState<DayAvailability[]>([]);
  const [loading, setLoading] = useState(true);
  const [selectedSlot, setSelectedSlot] = useState<AvailableSlot | null>(null);
  const [patientNote, setPatientNote] = useState('');
  const [booking, setBooking] = useState(false);
  const [booked, setBooked] = useState(false);

  const load = useCallback(async () => {
    if (!profileId) return;
    try {
      /* Both at once: the profile and the availability are independent, and
         waiting for one before asking for the other doubles the time to
         first paint for no reason. */
      const [profile, availability] = await Promise.all([
        api.psychiatrists.byId(profileId),
        api.appointments.availability(profileId),
      ]);
      setPractitioner(profile);
      setDays(availability);
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'We could not load this profile.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [profileId, show]);

  useEffect(() => {
    void load();
  }, [load]);

  async function confirmBooking() {
    if (!selectedSlot || !profileId) return;
    setBooking(true);
    try {
      await api.appointments.book({
        psychiatristProfileId: profileId,
        startsAt: selectedSlot.startsAt,
        patientNote,
      });
      setBooked(true);
      setSelectedSlot(null);
      setPatientNote('');
      /* Reload availability rather than marking the slot taken locally. Two
         people can book the same minute; the server decides who got it, and
         re-reading is the only way the calendar tells the truth. */
      void load();
    } catch (caught) {
      if (caught instanceof ApiError && caught.code === 'SLOT_TAKEN') {
        show('Someone just took that slot. Please pick another.', 'danger');
        setSelectedSlot(null);
        void load();
      } else {
        show(caught instanceof ApiError ? caught.message : 'We could not book that.', 'danger');
      }
    } finally {
      setBooking(false);
    }
  }

  if (loading) {
    return (
      <div className="page page--narrow">
        <SkeletonGroup label="Loading this practitioner">
          <div className="card"><SkeletonText lines={6} /></div>
        </SkeletonGroup>
      </div>
    );
  }

  if (!practitioner) {
    return (
      <div className="page page--narrow">
        <p className="muted">We could not find that practitioner.</p>
      </div>
    );
  }

  return (
    <div className="page page--narrow">
      <header className="card" style={{ marginBottom: 'var(--space-5)' }}>
        <div className="row" style={{ alignItems: 'flex-start', gap: 'var(--space-5)' }}>
          <Avatar name={practitioner.displayName} src={practitioner.avatarUrl} size="lg" />
          <div style={{ flex: 1 }}>
            <div className="row row--wrap" style={{ marginBottom: 'var(--space-2)' }}>
              <h1 style={{ fontSize: 'var(--text-2xl)' }}>{practitioner.displayName}</h1>
              {practitioner.verified && <Badge tone="success">Licence verified</Badge>}
            </div>
            <p className="muted">{practitioner.bio}</p>
            <p className="subtle" style={{ marginTop: 'var(--space-3)' }}>
              {formatMoney(practitioner.sessionRateCents, practitioner.currency)}
              {' '}per {formatMinutes(practitioner.sessionMinutes)} session
              {practitioner.specialties.length > 0
                && ` · ${practitioner.specialties.join(', ')}`}
            </p>
          </div>
        </div>
      </header>

      {booked && (
        <div className="card" style={{
          borderColor: 'var(--success)',
          background: 'var(--success-subtle)',
          marginBottom: 'var(--space-5)',
        }}>
          <p><strong>Requested.</strong></p>
          <p className="muted" style={{ marginTop: 'var(--space-2)' }}>
            {practitioner.displayName} will confirm it. You will get a
            notification, and it is in your appointments either way. The video
            link appears shortly before the session starts.
          </p>
        </div>
      )}

      <section className="card">
        <h2 style={{ marginBottom: 'var(--space-5)' }}>Availability</h2>

        {!practitioner.acceptingNewPatients ? (
          <p className="muted">
            {practitioner.displayName} is not taking new patients at the moment.
          </p>
        ) : (
          <BookingCalendar
            days={days}
            practitionerTimeZone={practitioner.timezone}
            selectedSlot={selectedSlot}
            onSelectSlot={setSelectedSlot}
          />
        )}
      </section>

      <Modal
        open={selectedSlot !== null}
        onClose={() => setSelectedSlot(null)}
        title="Confirm this booking"
        footer={
          <>
            <Button variant="secondary" onClick={() => setSelectedSlot(null)}>
              Choose another time
            </Button>
            <Button loading={booking} onClick={() => void confirmBooking()}>
              Request this appointment
            </Button>
          </>
        }
      >
        {selectedSlot && (
          <div className="stack">
            {/* Everything that matters, restated. */}
            <dl className="stack stack--tight">
              <div>
                <dt className="field__label">When</dt>
                <dd>{formatDateTime(selectedSlot.startsAt)}, your time</dd>
              </div>
              <div>
                <dt className="field__label">With</dt>
                <dd>{practitioner.displayName}</dd>
              </div>
              <div>
                <dt className="field__label">How long</dt>
                <dd>{formatMinutes(practitioner.sessionMinutes)}, by video</dd>
              </div>
              <div>
                <dt className="field__label">Price</dt>
                <dd>
                  {formatMoney(practitioner.sessionRateCents, practitioner.currency)}
                  <span className="subtle"> — nothing added at checkout</span>
                </dd>
              </div>
            </dl>

            <div className="field">
              <label className="field__label" htmlFor="patient-note">
                Anything you want them to know first?
              </label>
              <span className="field__hint">
                Optional. Only {practitioner.displayName} will see this.
              </span>
              <textarea
                id="patient-note"
                className="textarea"
                value={patientNote}
                onChange={(event) => setPatientNote(event.target.value)}
                maxLength={1000}
              />
            </div>

            <p className="subtle">
              This is a request until they confirm it. You can cancel any time
              before the session starts.
            </p>
          </div>
        )}
      </Modal>
    </div>
  );
}

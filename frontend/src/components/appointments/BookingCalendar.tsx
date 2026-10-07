/**
 * The booking calendar: pick a day, then a time.
 *
 * THE TIME ZONE PROBLEM, AND HOW THIS AVOIDS IT
 * A patient in Mumbai booking a psychiatrist in Berlin is the normal case, not
 * the edge case. There are three zones in play - the patient's, the
 * practitioner's, and the server's - and getting it wrong means somebody
 * misses an appointment.
 *
 * The rule this follows: the API sends every slot as an absolute instant
 * (`startsAt`, ISO-8601 with an offset), and this component formats it with
 * the browser's own locale. So a slot at 14:00 Berlin time renders as 18:30
 * for the patient in Mumbai without any arithmetic here at all.
 *
 * The practitioner's local time is shown alongside as a secondary line. Not
 * because the patient needs it to arrive on time, but because "that is 9pm for
 * them" is information people use when choosing a slot.
 *
 * Nothing in this file constructs a date from parts, and nothing adds or
 * subtracts an offset. If it ever needs to, something upstream is wrong.
 */
import { useState } from 'react';
import { motion } from 'framer-motion';
import { pressable } from '../../lib/animations';
import { formatShortDate, formatTime } from '../../lib/dates';
import type { AvailableSlot, DayAvailability } from '../../lib/types';
import './BookingCalendar.css';

interface BookingCalendarProps {
  days: DayAvailability[];
  /** The practitioner's IANA zone, for the secondary "their time" line. */
  practitionerTimeZone: string;
  selectedSlot: AvailableSlot | null;
  onSelectSlot: (slot: AvailableSlot) => void;
}

/** Formats an instant in a specific named zone, e.g. the practitioner's. */
function formatTimeInZone(isoInstant: string, timeZone: string): string {
  try {
    return new Date(isoInstant).toLocaleTimeString(undefined, {
      hour: 'numeric',
      minute: '2-digit',
      timeZone,
    });
  } catch {
    // An unrecognised zone name should not take the calendar down with it.
    // The patient's own time is the one that matters; this line is extra.
    return '';
  }
}

export function BookingCalendar({
  days, practitionerTimeZone, selectedSlot, onSelectSlot,
}: BookingCalendarProps) {
  /* Default to the first day that has anything free, rather than to today.
     Landing on a fully booked Monday makes it look as though there is no
     availability at all. */
  const firstOpenIndex = Math.max(0, days.findIndex((day) => day.anyAvailable));
  const [activeIndex, setActiveIndex] = useState(firstOpenIndex);

  const activeDay = days[activeIndex];

  /* The browser's zone, shown once in the heading so the times below need no
     per-row label. */
  const viewerZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  const zonesDiffer = viewerZone !== practitionerTimeZone;

  if (days.length === 0) {
    return (
      <p className="muted">
        This practitioner has not published any availability yet.
      </p>
    );
  }

  return (
    <div className="booking">
      {/* ---- Day strip ----

          A horizontal scroller rather than a month grid. A month grid implies
          you can book six weeks out, and it makes the fully-booked days as
          prominent as the free ones. */}
      <div className="booking__days" role="tablist" aria-label="Choose a day">
        {days.map((day, index) => (
          <button
            key={day.date}
            type="button"
            role="tab"
            aria-selected={index === activeIndex}
            className={[
              'booking__day',
              index === activeIndex ? 'booking__day--active' : '',
              day.anyAvailable ? '' : 'booking__day--full',
            ].filter(Boolean).join(' ')}
            onClick={() => setActiveIndex(index)}
            /* Fully booked days stay clickable so the user can see for
               themselves that there is nothing there. Disabling them makes it
               look like a bug. */
          >
            <span className="booking__day-label">{day.dayLabel}</span>
            <span className="booking__day-date">
              {new Date(`${day.date}T00:00:00`).getDate()}
            </span>
            {!day.anyAvailable && <span className="sr-only">, fully booked</span>}
          </button>
        ))}
      </div>

      {/* ---- Slots ---- */}
      {activeDay && (
        <div className="booking__slots-area">
          <h3 className="booking__date-heading">
            {formatShortDate(activeDay.date)}
            {zonesDiffer && (
              <span className="booking__zone"> times shown in {viewerZone}</span>
            )}
          </h3>

          {activeDay.slots.length === 0 ? (
            <p className="muted">Nothing scheduled for this day.</p>
          ) : (
            <div className="booking__slots">
              {activeDay.slots.map((slot) => {
                const isSelected = selectedSlot?.startsAt === slot.startsAt;
                return (
                  <motion.button
                    key={slot.startsAt}
                    type="button"
                    className={[
                      'booking__slot',
                      isSelected ? 'booking__slot--selected' : '',
                      slot.available ? '' : 'booking__slot--taken',
                    ].filter(Boolean).join(' ')}
                    disabled={!slot.available}
                    onClick={() => onSelectSlot(slot)}
                    {...(slot.available ? pressable : {})}
                  >
                    <span className="booking__slot-time">{formatTime(slot.startsAt)}</span>
                    {zonesDiffer && (
                      <span className="booking__slot-their-time">
                        {formatTimeInZone(slot.startsAt, practitionerTimeZone)} their time
                      </span>
                    )}
                    {!slot.available && <span className="sr-only">, already booked</span>}
                  </motion.button>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

/**
 * A practitioner editing their own public profile.
 *
 * WHAT IS EDITABLE AND WHAT IS NOT
 * Everything on this form goes straight through. But changing the licence
 * number or issuing body is a different kind of change from rewriting a bio:
 * it is the fact the platform verified. This screen says so, because a
 * practitioner who quietly edits their licence number after approval has
 * moved themselves outside the check that let them see patients.
 *
 * WHY THE PRICE IS IN WHOLE UNITS HERE
 * The API works in the smallest currency unit - cents - because storing money
 * as a decimal is how rounding errors get into invoices. But nobody prices
 * their session at "9000", so this form takes 90.00 and does the single
 * multiplication in one clearly named place.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { AvatarUpload } from '../../components/ui/AvatarUpload';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { SkeletonGroup, SkeletonText } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import { formatDateTime } from '../../lib/dates';
import { formatMoney } from '../PsychiatristsPage';
import type { PractitionerResponse } from '../../lib/types';
import './PracticePages.css';

/** Session lengths the availability screen also offers, kept consistent. */
const SESSION_LENGTHS = [30, 45, 50, 60, 90];

/**
 * Currencies the billing side can actually handle.
 *
 * Deliberately a short list. A practitioner who picks a currency the payment
 * provider does not support finds out at the moment a patient tries to pay,
 * which is the worst possible time.
 */
const CURRENCIES = ['EUR', 'GBP', 'USD'];

/** Turns 9000 cents into "90.00" for the text input. */
function centsToUnits(cents: number): string {
  return (cents / 100).toFixed(2);
}

/**
 * Turns "90.00" into 9000 cents.
 *
 * Rounds rather than truncating, because Math.floor(0.29 * 100) is 28 in
 * floating point and undercharging by a cent forever is a real bug.
 */
function unitsToCents(units: string): number {
  const asNumber = Number(units);
  if (!Number.isFinite(asNumber)) return 0;
  return Math.round(asNumber * 100);
}

/** Splits "anxiety, trauma" into ["anxiety", "trauma"], dropping blanks. */
function splitList(text: string): string[] {
  return text
    .split(',')
    .map((one) => one.trim())
    .filter((one) => one.length > 0);
}

export function PractitionerProfilePage() {
  const { show } = useToast();

  const [profile, setProfile] = useState<PractitionerResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  // One piece of state per field. Verbose on purpose - a single form object
  // needs a spread on every keystroke, and that is where stale-state bugs
  // come from.
  const [bio, setBio] = useState('');
  const [specialties, setSpecialties] = useState('');
  const [languages, setLanguages] = useState('');
  const [yearsExperience, setYearsExperience] = useState('');
  const [rateUnits, setRateUnits] = useState('');
  const [currency, setCurrency] = useState('EUR');
  const [sessionMinutes, setSessionMinutes] = useState(50);
  const [timezone, setTimezone] = useState('');
  const [acceptingNewPatients, setAcceptingNewPatients] = useState(true);

  const load = useCallback(async () => {
    try {
      const mine = await api.psychiatrists.myProfile();
      setProfile(mine);
      setBio(mine.bio ?? '');
      setSpecialties(mine.specialties.join(', '));
      setLanguages(mine.languages.join(', '));
      setYearsExperience(mine.yearsExperience === null ? '' : String(mine.yearsExperience));
      setRateUnits(centsToUnits(mine.sessionRateCents));
      setCurrency(mine.currency);
      setSessionMinutes(mine.sessionMinutes);
      setTimezone(mine.timezone);
      setAcceptingNewPatients(mine.acceptingNewPatients);
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not load your profile.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [show]);

  useEffect(() => {
    void load();
  }, [load]);

  async function save() {
    setSaving(true);
    try {
      await api.psychiatrists.updateMyProfile({
        // No licence fields here. The server does not accept them on this
        // endpoint, and a form that appeared to let someone edit their
        // registration number while silently discarding it would be worse
        // than not offering it.
        specialties: splitList(specialties),
        languages: splitList(languages),
        bio,
        yearsExperience: yearsExperience === '' ? null : Number(yearsExperience),
        sessionRateCents: unitsToCents(rateUnits),
        currency,
        sessionMinutes,
        timezone,
      });
      show('Your profile is updated.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not save.', 'danger');
    } finally {
      setSaving(false);
    }
  }

  async function toggleAccepting(accepting: boolean) {
    // Updated on screen first so the switch feels immediate, then put back if
    // the server disagrees. A switch that lags behind the finger feels broken.
    setAcceptingNewPatients(accepting);
    try {
      await api.psychiatrists.setAcceptingNewPatients(accepting);
      show(accepting
        ? 'You are listed as taking new patients.'
        : 'You are marked as full. Existing patients can still book.');
    } catch (caught) {
      setAcceptingNewPatients(!accepting);
      show(caught instanceof ApiError ? caught.message : 'That did not save.', 'danger');
    }
  }

  if (loading) {
    return (
      <div className="page">
        <SkeletonGroup label="Loading your profile">
          <div className="card"><SkeletonText lines={6} /></div>
        </SkeletonGroup>
      </div>
    );
  }

  return (
    <div className="page">
      <header className="page-header">
        <h1>My practitioner profile</h1>
        <p className="page-header__subtitle">
          This is what patients read before they decide whether to book you.
        </p>
      </header>

      {profile && (
        <div className="row row--wrap" style={{ marginBottom: 'var(--space-4)' }}>
          <Badge tone={profile.verified ? 'success' : 'warning'}>
            {profile.verified ? 'Verified' : 'Not yet verified'}
          </Badge>
          <Badge tone="neutral">
            {formatMoney(profile.sessionRateCents, profile.currency)} per{' '}
            {profile.sessionMinutes} minutes
          </Badge>
        </div>
      )}

      <section className="card">
        <h2 className="card__title">Profile photo</h2>
        <AvatarUpload onUpdated={load} />
      </section>

      <section className="card">
        <h2 className="card__title">Taking new patients</h2>
        <label className="switch">
          <input
            type="checkbox"
            checked={acceptingNewPatients}
            onChange={(event) => void toggleAccepting(event.target.checked)}
          />
          <span>
            {acceptingNewPatients
              ? 'Yes, show me in the directory as available'
              : 'No, I am full at the moment'}
          </span>
        </label>
        <p className="subtle">
          Turning this off keeps your profile visible but stops new booking
          requests. It does not affect anyone already in your diary.
        </p>
      </section>

      <section className="card">
        <h2 className="card__title">How you describe yourself</h2>

        <div className="field">
          <label className="field__label" htmlFor="bio">About you</label>
          <span className="field__hint">
            Written for someone who is anxious about asking for help. Plain
            language does more here than a list of qualifications.
          </span>
          <textarea
            id="bio"
            className="textarea textarea--tall"
            value={bio}
            onChange={(event) => setBio(event.target.value)}
            maxLength={2000}
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="specialties">What you treat</label>
          <span className="field__hint">Separate them with commas.</span>
          <input
            id="specialties"
            className="input"
            type="text"
            value={specialties}
            onChange={(event) => setSpecialties(event.target.value)}
            placeholder="anxiety, depression, trauma"
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="languages">Languages you work in</label>
          <span className="field__hint">Separate them with commas.</span>
          <input
            id="languages"
            className="input"
            type="text"
            value={languages}
            onChange={(event) => setLanguages(event.target.value)}
            placeholder="English, German"
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="years">Years in practice</label>
          <input
            id="years"
            className="input"
            type="number"
            min={0}
            max={70}
            value={yearsExperience}
            onChange={(event) => setYearsExperience(event.target.value)}
          />
        </div>
      </section>

      <section className="card">
        <h2 className="card__title">Sessions and fees</h2>

        <div className="field">
          <label className="field__label" htmlFor="rate">Price per session</label>
          <span className="field__hint">
            Shown to patients before they book. Enter it in whole {currency},
            for example 90.00.
          </span>
          <input
            id="rate"
            className="input"
            type="text"
            inputMode="decimal"
            value={rateUnits}
            onChange={(event) => setRateUnits(event.target.value)}
          />
        </div>

        <div className="field">
          <label className="field__label" htmlFor="currency">Currency</label>
          <select
            id="currency"
            className="select"
            value={currency}
            onChange={(event) => setCurrency(event.target.value)}
          >
            {CURRENCIES.map((one) => (
              <option value={one} key={one}>{one}</option>
            ))}
          </select>
        </div>

        <div className="field">
          <label className="field__label" htmlFor="session-length">Session length</label>
          <select
            id="session-length"
            className="select"
            value={sessionMinutes}
            onChange={(event) => setSessionMinutes(Number(event.target.value))}
          >
            {SESSION_LENGTHS.map((minutes) => (
              <option value={minutes} key={minutes}>{minutes} minutes</option>
            ))}
          </select>
          <span className="field__hint">
            Changing this does not change your existing working hours &mdash;
            set the session length per block on the working hours page.
          </span>
        </div>

        <div className="field">
          <label className="field__label" htmlFor="timezone">Your timezone</label>
          <span className="field__hint">
            Your working hours are written in this zone. Changing it moves your
            whole pattern, so check your hours afterwards.
          </span>
          <input
            id="timezone"
            className="input"
            type="text"
            value={timezone}
            onChange={(event) => setTimezone(event.target.value)}
            placeholder="Europe/Berlin"
          />
        </div>
      </section>

      <section className="card">
        <h2 className="card__title">Registration</h2>

        {/* Shown, not editable. A practitioner should be able to see what the
            platform believes about their registration - that is their own
            data - but this form is not the route to change it. Making the
            distinction visible is better than hiding the section, because
            then nobody wonders where it went. */}
        <dl className="application__facts">
          <div>
            <dt>Verified by</dt>
            <dd>{profile?.licenseIssuingBody || 'Not recorded'}</dd>
          </div>
          <div>
            <dt>Licence number</dt>
            <dd>
              Held encrypted. Not shown here, and not shown on your public
              profile.
            </dd>
          </div>
          <div>
            <dt>Verified on</dt>
            <dd>
              {profile?.verifiedAt
                ? formatDateTime(profile.verifiedAt)
                : 'Not verified yet'}
            </dd>
          </div>
        </dl>

        <p className="subtle">
          If your registration details have genuinely changed, contact support
          rather than editing them here &mdash; they are the fact we checked
          before letting you see patients, so a change means checking again.
        </p>
      </section>

      <div className="row">
        <Button loading={saving} onClick={() => void save()}>Save my profile</Button>
      </div>
    </div>
  );
}

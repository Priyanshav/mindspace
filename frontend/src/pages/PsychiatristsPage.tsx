/**
 * The practitioner directory.
 *
 * The verified badge is the point of this page. It means a human checked the
 * licence number against the issuing body, and the date we checked is shown,
 * because "verified" with no date is a claim rather than a fact.
 */
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { motion } from 'framer-motion';
import api from '../lib/endpoints';
import { cardIn, respectMotion } from '../lib/animations';
import { formatMinutes, formatShortDate } from '../lib/dates';
import { Avatar } from '../components/ui/Avatar';
import { Badge } from '../components/ui/Badge';
import { EmptyState } from '../components/ui/EmptyState';
import { SkeletonGroup, SkeletonPostCard } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import type { PractitionerResponse } from '../lib/types';
import './PsychiatristsPage.css';

/** "9000" and "EUR" -> "€90". Whole units when the price is round. */
export function formatMoney(cents: number, currency: string): string {
  const symbols: Record<string, string> = { USD: '$', EUR: '€', GBP: '£', INR: '₹' };
  const symbol = symbols[currency] ?? `${currency} `;
  const whole = cents % 100 === 0;
  return `${symbol}${whole ? cents / 100 : (cents / 100).toFixed(2)}`;
}

export function PsychiatristsPage() {
  const { show } = useToast();
  const [practitioners, setPractitioners] = useState<PractitionerResponse[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    api.psychiatrists.list()
      .then(setPractitioners)
      .catch(() => show('We could not load the directory.', 'danger'))
      .finally(() => setLoading(false));
  }, [show]);

  return (
    <div className="page">
      <header className="page-header">
        <h1>Find a psychiatrist</h1>
        <p className="page-header__subtitle">
          Everyone here has had their licence checked by us. They set their own
          prices, and the price you see is what you pay - nothing is added at
          checkout.
        </p>
      </header>

      {loading ? (
        <SkeletonGroup label="Loading the directory">
          <div className="stack"><SkeletonPostCard /><SkeletonPostCard /></div>
        </SkeletonGroup>
      ) : practitioners.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="🩺"
            title="No practitioners listed yet"
            description="We verify every licence by hand before anybody appears here, so this list grows slowly on purpose."
          />
        </div>
      ) : (
        <div className="stack">
          {practitioners.map((practitioner) => (
            <motion.article
              className="card practitioner"
              key={practitioner.id}
              variants={cardIn}
              initial="hidden"
              animate="visible"
              transition={respectMotion()}
            >
              <Avatar name={practitioner.displayName} src={practitioner.avatarUrl} size="lg" />

              <div className="practitioner__main">
                <div className="row row--wrap" style={{ marginBottom: 'var(--space-2)' }}>
                  <h2 className="practitioner__name">{practitioner.displayName}</h2>
                  {practitioner.verified && <Badge tone="success">Licence verified</Badge>}
                  {!practitioner.acceptingNewPatients && (
                    <Badge tone="warning">Not taking new patients</Badge>
                  )}
                </div>

                <p className="practitioner__bio muted">{practitioner.bio}</p>

                <dl className="practitioner__facts">
                  {practitioner.specialties.length > 0 && (
                    <div>
                      <dt>Works with</dt>
                      <dd>{practitioner.specialties.join(', ')}</dd>
                    </div>
                  )}
                  {practitioner.languages.length > 0 && (
                    <div>
                      <dt>Languages</dt>
                      <dd>{practitioner.languages.join(', ')}</dd>
                    </div>
                  )}
                  {practitioner.yearsExperience !== null && (
                    <div>
                      <dt>Experience</dt>
                      <dd>{practitioner.yearsExperience} years</dd>
                    </div>
                  )}
                  <div>
                    <dt>Registered with</dt>
                    <dd>
                      {practitioner.licenseIssuingBody}
                      {practitioner.verifiedAt && (
                        <span className="subtle">
                          {' '}(checked {formatShortDate(practitioner.verifiedAt.slice(0, 10))})
                        </span>
                      )}
                    </dd>
                  </div>
                </dl>
              </div>

              <div className="practitioner__side">
                <p className="practitioner__price">
                  {formatMoney(practitioner.sessionRateCents, practitioner.currency)}
                </p>
                <p className="subtle">
                  per {formatMinutes(practitioner.sessionMinutes)} session
                </p>
                <Link
                  to={`/app/psychiatrists/${practitioner.id}`}
                  className="btn btn--primary btn--md"
                  style={{ marginTop: 'var(--space-4)' }}
                >
                  See availability
                </Link>
              </div>
            </motion.article>
          ))}
        </div>
      )}
    </div>
  );
}

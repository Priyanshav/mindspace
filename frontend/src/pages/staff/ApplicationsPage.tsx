/**
 * Verifying practitioners.
 *
 * THIS IS THE HIGHEST-STAKES SCREEN IN THE PRODUCT
 * Approving somebody here turns their account into a psychiatrist that
 * unwell people can book and pay for, and gives them the ability to write
 * clinical notes. Getting it wrong does not produce a bad post - it puts a
 * person who is not a doctor in front of patients.
 *
 * So this screen is built to slow the reviewer down rather than speed them
 * up. It shows the licence number for checking against the real register,
 * requires an explicit confirmation that the check was actually done, and
 * does not offer a bulk-approve.
 *
 * WHAT IS NOT AUTOMATED
 * Nothing about the licence is verified by the platform. There is no
 * integration with the GMC, the Ärztekammer or any other register in this
 * build. The reviewer opens the register themselves and looks the number up.
 * That is a real operational cost and pretending otherwise would be worse.
 */
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { formatRelative } from '../../lib/dates';
import { Badge } from '../../components/ui/Badge';
import { Button } from '../../components/ui/Button';
import { EmptyState } from '../../components/ui/EmptyState';
import { Modal } from '../../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../../components/ui/Skeleton';
import { useToast } from '../../components/ui/Toast';
import type { ApplicationReviewResponse } from '../../lib/types';
import './StaffPages.css';

export function ApplicationsPage() {
  const { show } = useToast();

  const [applications, setApplications] = useState<ApplicationReviewResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [approving, setApproving] = useState<ApplicationReviewResponse | null>(null);
  const [rejecting, setRejecting] = useState<ApplicationReviewResponse | null>(null);
  const [confirmedCheck, setConfirmedCheck] = useState(false);
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(async () => {
    try {
      setApplications(await api.admin.psychiatristApplications());
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not load applications.', 'danger');
    } finally {
      setLoading(false);
    }
  }, [show]);

  useEffect(() => {
    void load();
  }, [load]);

  async function submitApproval() {
    if (!approving) return;
    setSubmitting(true);
    try {
      await api.admin.approvePsychiatrist(approving.id);
      setApproving(null);
      setConfirmedCheck(false);
      show(`${approving.displayName} can now take bookings.`);
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not go through.', 'danger');
    } finally {
      setSubmitting(false);
    }
  }

  async function submitRejection() {
    if (!rejecting) return;
    setSubmitting(true);
    try {
      await api.admin.rejectPsychiatrist(rejecting.id, reason);
      setRejecting(null);
      setReason('');
      show('Rejected, and they have been told why.');
      void load();
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'That did not go through.', 'danger');
    } finally {
      setSubmitting(false);
    }
  }

  const pending = applications.filter((one) => one.verificationStatus === 'PENDING');
  const decided = applications.filter((one) => one.verificationStatus !== 'PENDING');

  return (
    <div className="page">
      <header className="page-header">
        <h1>Practitioner applications</h1>
        <p className="page-header__subtitle">
          Approving someone here lets them take bookings, charge patients and
          write clinical notes.
        </p>
      </header>

      <div className="notice notice--warning">
        <strong>Check the licence in the issuing register before you approve.</strong>{' '}
        The platform does not verify it for you &mdash; there is no register
        integration in this build. Open the body's own search, find the number,
        and confirm the name matches.
      </div>

      {loading ? (
        <SkeletonGroup label="Loading applications">
          <div className="stack">
            {Array.from({ length: 2 }, (_unused, index) => (
              <div className="card" key={index}><SkeletonText lines={4} /></div>
            ))}
          </div>
        </SkeletonGroup>
      ) : (
        <>
          <h2 className="section-heading">
            Waiting {pending.length > 0 && `(${pending.length})`}
          </h2>

          {pending.length === 0 ? (
            <div className="card">
              <EmptyState
                icon="📋"
                title="No applications waiting"
                description="Every application has been decided."
              />
            </div>
          ) : (
            <div className="stack">
              {pending.map((application) => (
                <article className="card application" key={application.id}>
                  <h3 className="application__name">{application.displayName}</h3>

                  <dl className="application__facts">
                    <div>
                      <dt>Licence number</dt>
                      {/* Rendered in a monospace font because a reviewer is
                          about to copy it character by character into another
                          website, and a proportional font makes 1/l and 0/O
                          the same shape. */}
                      <dd className="application__licence">{application.licenseNumber}</dd>
                    </div>
                    <div>
                      <dt>Issued by</dt>
                      <dd>{application.licenseIssuingBody}</dd>
                    </div>
                    <div>
                      <dt>Contact</dt>
                      <dd><a href={`mailto:${application.email}`}>{application.email}</a></dd>
                    </div>
                    <div>
                      <dt>Experience</dt>
                      <dd>
                        {application.yearsExperience === null
                          ? 'Not stated'
                          : `${application.yearsExperience} years`}
                      </dd>
                    </div>
                    <div>
                      <dt>Documents uploaded</dt>
                      <dd>
                        {application.documentCount}
                        {/* Zero documents is not automatically a rejection,
                            but it is worth pointing at rather than leaving as
                            a number the reviewer might skim past. */}
                        {application.documentCount === 0 && (
                          <span className="application__flag"> &mdash; nothing attached</span>
                        )}
                      </dd>
                    </div>
                    <div>
                      <dt>Applied</dt>
                      <dd>{formatRelative(application.submittedAt)}</dd>
                    </div>
                  </dl>

                  <div className="row row--wrap" style={{ marginBottom: 'var(--space-3)' }}>
                    {application.specialties.map((one) => (
                      <Badge tone="neutral" key={one}>{one}</Badge>
                    ))}
                    {application.languages.map((one) => (
                      <Badge tone="info" key={one}>{one}</Badge>
                    ))}
                  </div>

                  <p className="application__bio">{application.bio}</p>

                  <div className="row" style={{ marginTop: 'var(--space-4)' }}>
                    <Button
                      size="sm"
                      onClick={() => { setApproving(application); setConfirmedCheck(false); }}
                    >
                      Approve
                    </Button>
                    <Button
                      size="sm"
                      variant="danger"
                      onClick={() => { setRejecting(application); setReason(''); }}
                    >
                      Reject
                    </Button>
                  </div>
                </article>
              ))}
            </div>
          )}

          {decided.length > 0 && (
            <>
              <h2 className="section-heading">Already decided</h2>
              <div className="card card--flush">
                <table className="table">
                  <thead>
                    <tr>
                      <th scope="col">Name</th>
                      <th scope="col">Issuing body</th>
                      <th scope="col">Outcome</th>
                      <th scope="col">Applied</th>
                    </tr>
                  </thead>
                  <tbody>
                    {decided.map((application) => (
                      <tr key={application.id}>
                        <td>{application.displayName}</td>
                        <td>{application.licenseIssuingBody}</td>
                        <td>
                          <Badge
                            tone={application.verificationStatus === 'APPROVED' ? 'success' : 'neutral'}
                          >
                            {application.verificationStatus}
                          </Badge>
                        </td>
                        <td>{formatRelative(application.submittedAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </>
      )}

      <Modal
        open={approving !== null}
        onClose={() => setApproving(null)}
        title="Approve this practitioner"
        footer={
          <>
            <Button variant="secondary" onClick={() => setApproving(null)}>Cancel</Button>
            <Button
              loading={submitting}
              onClick={() => void submitApproval()}
              /* The checkbox is the whole point of this dialog. Without it the
                 approve button is one click from the list, which is how an
                 unverified doctor ends up seeing patients. */
              disabled={!confirmedCheck}
            >
              Approve
            </Button>
          </>
        }
      >
        {approving && (
          <div className="stack">
            <p>
              <strong>{approving.displayName}</strong> will be able to take
              bookings, charge patients and write clinical notes.
            </p>
            <p className="subtle">
              Licence <span className="application__licence">{approving.licenseNumber}</span>,
              issued by {approving.licenseIssuingBody}.
            </p>
            <label className="checkbox">
              <input
                type="checkbox"
                checked={confirmedCheck}
                onChange={(event) => setConfirmedCheck(event.target.checked)}
              />
              <span>
                I have looked this licence number up in the {approving.licenseIssuingBody}{' '}
                register and it matches this person.
              </span>
            </label>
          </div>
        )}
      </Modal>

      <Modal
        open={rejecting !== null}
        onClose={() => setRejecting(null)}
        title="Reject this application"
        footer={
          <>
            <Button variant="secondary" onClick={() => setRejecting(null)}>Cancel</Button>
            <Button
              loading={submitting}
              variant="danger"
              onClick={() => void submitRejection()}
              disabled={reason.trim().length < 10}
            >
              Reject
            </Button>
          </>
        }
      >
        <div className="stack">
          <div className="field">
            <label className="field__label" htmlFor="reject-reason">Why</label>
            <span className="field__hint">
              They are shown this. If it is something they can fix, say so
              &mdash; most rejections are a missing document, not fraud.
            </span>
            <textarea
              id="reject-reason"
              className="textarea"
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              maxLength={2000}
              placeholder="We could not find this number in the GMC register. Please check it and reapply."
            />
          </div>
        </div>
      </Modal>
    </div>
  );
}

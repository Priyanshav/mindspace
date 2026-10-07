/**
 * The crisis support banner.
 *
 * READ THIS BEFORE CHANGING ANYTHING IN THIS FILE.
 *
 * This is the most important component in the application. It appears when
 * somebody may be in danger, and everything about it is deliberately
 * unlike the rest of the UI.
 *
 * 1. IT DOES NOT ANIMATE.
 *    Every other panel in this app fades and rises. This one appears
 *    instantly. An animation, however short, delays the moment a phone
 *    number is readable, and it also frames the message as a piece of
 *    interface polish rather than as something urgent. There is no
 *    `motion.div` here and there should never be one.
 *
 * 2. IT IS NOT DISMISSIBLE BY ACCIDENT.
 *    There is a close button, because refusing to let somebody put it away is
 *    patronising and they may simply have mistyped. But it is a deliberate,
 *    labelled button - not a click-anywhere-outside overlay - and closing it
 *    does not stop it appearing again next time.
 *
 * 3. THE NUMBERS ARE ALWAYS AVAILABLE.
 *    The helpline list comes from GET /api/support/resources, which is
 *    anonymous, needs no database, and is cacheable. If the database is down,
 *    if the user is signed out, if their subscription lapsed - the numbers
 *    still load. That endpoint exists in that shape for this component.
 *
 *    And if even that fails, `FALLBACK_RESOURCES` below is compiled into the
 *    bundle. A network error must never result in a person in crisis seeing
 *    an empty box.
 *
 * 4. IT NEVER SAYS "YOU SEEM SUICIDAL".
 *    The detection is keyword-based and will be wrong sometimes. The wording
 *    offers help without telling somebody what they are feeling, because
 *    being told you are in crisis when you are not is alienating, and being
 *    told what you are feeling when you are is worse.
 *
 * 5. IT IS ANNOUNCED, BUT DOES NOT STEAL FOCUS.
 *    role="alert" so a screen reader reads it immediately. Focus is left
 *    where it was: yanking focus out of a text box mid-sentence is
 *    disorienting, and this appears while somebody is typing.
 */

import { useEffect, useState } from 'react';
import api from '../../lib/endpoints';
import type { CrisisResource } from '../../lib/types';
import './CrisisSupportBanner.css';

/**
 * Compiled-in helplines, used only if the API call fails.
 *
 * Kept very short on purpose - two international directories rather than a
 * copy of the server's list, because a stale phone number is worse than a
 * directory that is always current. These two are chosen because they route
 * to the right local service from anywhere.
 *
 * VERIFY BEFORE LAUNCH, and re-verify quarterly. See LAUNCH_CHECKLIST.md;
 * this needs a named owner who has actually dialled them.
 */
const FALLBACK_RESOURCES: CrisisResource[] = [
  {
    name: 'Find A Helpline',
    description: 'Free, confidential support lines in over 130 countries.',
    phone: null,
    sms: null,
    webUrl: 'https://findahelpline.com',
    hours: 'Varies by country',
    countryCode: 'INT',
  },
  {
    name: 'International Association for Suicide Prevention',
    description: 'A directory of crisis centres worldwide.',
    phone: null,
    sms: null,
    webUrl: 'https://www.iasp.info/resources/Crisis_Centres/',
    hours: 'Varies by centre',
    countryCode: 'INT',
  },
];

const FALLBACK_NOTICE =
  'If you or someone else is in immediate danger, please call your local '
  + 'emergency number now.';

interface CrisisSupportBannerProps {
  /**
   * Why it is showing. Changes only the opening sentence.
   *
   *  - 'detected'  something in what the user wrote suggested they may need help
   *  - 'requested' the user opened it themselves, from the support link
   */
  reason: 'detected' | 'requested';
  onDismiss?: () => void;
}

export function CrisisSupportBanner({ reason, onDismiss }: CrisisSupportBannerProps) {
  // Starts with the fallback list already in place, not with an empty array.
  // That way the very first render shows real, usable information, and the
  // fetched list simply replaces it a moment later. There is no state in
  // which this component renders nothing useful.
  const [resources, setResources] = useState<CrisisResource[]>(FALLBACK_RESOURCES);
  const [notice, setNotice] = useState(FALLBACK_NOTICE);

  useEffect(() => {
    let cancelled = false;

    api.support.resources()
      .then((response) => {
        if (cancelled) return;
        // Guard against an empty list as well as an error. An API that
        // answers 200 with zero resources would otherwise wipe the fallback.
        if (response.resources.length > 0) {
          setResources(response.resources);
          setNotice(response.emergencyNotice);
        }
      })
      .catch(() => {
        // Intentionally silent. The fallback is already on screen and there
        // is nothing useful to say to somebody in this moment about a failed
        // HTTP request.
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const opening = reason === 'detected'
    ? 'It sounds like things are really hard right now. You do not have to '
      + 'handle this on your own.'
    : 'Whatever is going on, you can talk to someone about it right now.';

  return (
    <section
      className="crisis-banner"
      /* "alert" rather than "status": this is interruptive by design, and a
         screen reader should read it without waiting for a pause. */
      role="alert"
      aria-labelledby="crisis-banner-title"
    >
      <div className="crisis-banner__head">
        <h2 id="crisis-banner-title" className="crisis-banner__title">
          Support is available right now
        </h2>
        {onDismiss && (
          <button
            type="button"
            className="crisis-banner__close"
            onClick={onDismiss}
            /* A real label, not an X. "Close" alone would not say what is
               being closed, which matters when it is read aloud out of
               context. */
            aria-label="Hide the support information"
          >
            Hide
          </button>
        )}
      </div>

      <p className="crisis-banner__opening">{opening}</p>
      <p className="crisis-banner__notice">
        <strong>{notice}</strong>
      </p>

      <ul className="crisis-banner__list">
        {resources.map((resource) => (
          <li className="crisis-banner__item" key={resource.name}>
            <p className="crisis-banner__name">{resource.name}</p>
            <p className="crisis-banner__description">{resource.description}</p>

            <div className="crisis-banner__actions">
              {/* tel: and sms: links, so one tap dials on a phone. This is
                  the single most useful thing on the whole page. */}
              {resource.phone && (
                <a className="crisis-banner__action" href={`tel:${resource.phone.replace(/\s/g, '')}`}>
                  Call {resource.phone}
                </a>
              )}
              {/* The API sends this as human instructions - "Text HOME to
                  741741" - rather than a bare number, so it is shown as
                  written and not turned into an sms: link. Guessing which
                  part is the number and which is the keyword would get it
                  wrong for exactly the services people rely on most. */}
              {resource.sms && (
                <span className="crisis-banner__sms">{resource.sms}</span>
              )}
              {resource.webUrl && (
                <a
                  className="crisis-banner__action crisis-banner__action--quiet"
                  href={resource.webUrl}
                  target="_blank"
                  /* noreferrer as well as noopener: the referrer would tell
                     the helpline's site which page of a mental health app the
                     visitor came from, which is not ours to disclose. */
                  rel="noopener noreferrer"
                >
                  Open website
                </a>
              )}
            </div>

            <p className="crisis-banner__hours">{resource.hours}</p>
          </li>
        ))}
      </ul>

      <p className="crisis-banner__footnote">
        MindSpace is not an emergency service, and the assistant is not a
        clinician. If you are in danger, please use one of the numbers above.
      </p>
    </section>
  );
}

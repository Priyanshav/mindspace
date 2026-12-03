/**
 * Shared frontend hook & retry helper for cold-starting Render free-tier API instances.
 *
 * The frontend is served from a static CDN and normally never contacts the API
 * until a visitor submits Sign In or Create Account. Waking the backend on mount
 * and retrying once if a submit hits a gateway timeout prevents first-visit login
 * and signup failures after 15 minutes of inactivity.
 */
import { useEffect, useState } from 'react';
import {
  getBackendWarmupStatus,
  isTransientColdStartError,
  subscribeBackendWarmupStatus,
  warmBackend,
  type BackendWarmupStatus,
} from './api';

export function useBackendWarmup(): BackendWarmupStatus {
  const [status, setStatus] = useState<BackendWarmupStatus>(getBackendWarmupStatus);

  useEffect(() => {
    const unsubscribe = subscribeBackendWarmupStatus(setStatus);
    void warmBackend();
    return unsubscribe;
  }, []);

  return status;
}

/**
 * Runs an auth submission (`signIn` / `signUp`), waiting for the backend to
 * finish waking up and retrying once if the first attempt hits a proxy timeout.
 */
export async function submitWithWakeup(
  action: () => Promise<void>,
  onWakingNotice: (message: string) => void,
  wakingActionLabel: string,
): Promise<void> {
  try {
    await action();
  } catch (caught) {
    if (!isTransientColdStartError(caught)) {
      throw caught;
    }
    onWakingNotice(
      `Waking up the server after inactivity — ${wakingActionLabel} automatically once ready...`,
    );
    const awake = await warmBackend(150_000, true);
    if (!awake) {
      throw caught;
    }
    await action();
  }
}

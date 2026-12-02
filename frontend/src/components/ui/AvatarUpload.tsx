import { useRef, useState } from 'react';
import { ApiError } from '../../lib/api';
import api from '../../lib/endpoints';
import { useAuth } from '../../context/AuthContext';
import { Avatar } from './Avatar';
import { Button } from './Button';
import { useToast } from './Toast';

interface AvatarUploadProps {
  /** Optional callback after the avatar changes (e.g. to reload a practitioner profile). */
  onUpdated?: () => void | Promise<void>;
}

export function AvatarUpload({ onUpdated }: AvatarUploadProps) {
  const { user, refreshUser } = useAuth();
  const { show } = useToast();
  const inputRef = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);

  if (!user) return null;

  async function handleFileSelected(event: React.ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    // Reset so picking the same file again after an error still triggers onChange.
    event.target.value = '';
    if (!file) return;

    setBusy(true);
    try {
      const uploaded = await api.media.upload(file, 'avatars');
      await api.users.setAvatar(uploaded.id);
      await refreshUser();
      await onUpdated?.();
      show('Profile photo updated.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not upload that photo.', 'danger');
    } finally {
      setBusy(false);
    }
  }

  async function handleRemove() {
    setBusy(true);
    try {
      await api.users.removeAvatar();
      await refreshUser();
      await onUpdated?.();
      show('Profile photo removed.');
    } catch (caught) {
      show(caught instanceof ApiError ? caught.message : 'Could not remove your photo.', 'danger');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="row row--wrap" style={{ gap: 'var(--space-4)', alignItems: 'center' }}>
      <Avatar name={user.displayName} src={user.avatarUrl} size="lg" />

      <div className="stack stack--tight" style={{ flex: 1, minWidth: '200px' }}>
        <div>
          <strong>{user.displayName}</strong>
          <p className="subtle">@{user.username}</p>
        </div>

        <input
          ref={inputRef}
          type="file"
          accept="image/png,image/jpeg,image/gif,image/webp"
          onChange={(event) => void handleFileSelected(event)}
          aria-label="Choose a profile photo"
          hidden
        />

        <div className="row row--wrap" style={{ gap: 'var(--space-2)' }}>
          <Button
            type="button"
            variant="secondary"
            size="sm"
            loading={busy}
            onClick={() => inputRef.current?.click()}
          >
            {user.avatarMediaId ? 'Change photo' : 'Upload photo'}
          </Button>

          {user.avatarMediaId && (
            <Button
              type="button"
              variant="quiet"
              size="sm"
              disabled={busy}
              onClick={() => void handleRemove()}
            >
              Remove photo
            </Button>
          )}
        </div>

        <p className="subtle">PNG, JPEG, GIF, or WebP up to 10 MB.</p>
      </div>
    </div>
  );
}

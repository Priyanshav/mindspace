/**
 * Notifications.
 *
 * Each one carries a link to whatever it is about, so a notification is a way
 * in rather than just an announcement. Marking one read happens on click, not
 * on render - a list that clears itself as it scrolls past means people lose
 * things they meant to come back to.
 */
import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import api from '../lib/endpoints';
import { formatRelative } from '../lib/dates';
import { Button } from '../components/ui/Button';
import { EmptyState } from '../components/ui/EmptyState';
import { SkeletonGroup, SkeletonTable } from '../components/ui/Skeleton';
import type { NotificationResponse } from '../lib/types';
import './NotificationsPage.css';

export function NotificationsPage() {
  const navigate = useNavigate();
  const [notifications, setNotifications] = useState<NotificationResponse[]>([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    api.notifications.list()
      .then((page) => {
        setNotifications(page.notifications);
        setUnreadCount(page.unreadCount);
      })
      .catch(() => { /* The empty state below covers a failure adequately. */ })
      .finally(() => setLoading(false));
  }, []);

  async function open(notification: NotificationResponse) {
    if (!notification.read) {
      try {
        await api.notifications.markRead(notification.id);
        setNotifications((current) => current.map((candidate) =>
          candidate.id === notification.id ? { ...candidate, read: true } : candidate));
        setUnreadCount((count) => Math.max(0, count - 1));
      } catch {
        // Navigating matters more than the read flag. Worst case it is still
        // bold next time.
      }
    }
    if (notification.linkUrl) navigate(notification.linkUrl);
  }

  async function markAllRead() {
    try {
      await api.notifications.markAllRead();
      setNotifications((current) => current.map((one) => ({ ...one, read: true })));
      setUnreadCount(0);
    } catch { /* Nothing useful to say; the next load will be correct. */ }
  }

  return (
    <div className="page page--narrow">
      <header className="page-header">
        <div className="row row--between row--wrap">
          <h1>Notifications</h1>
          {unreadCount > 0 && (
            <Button variant="secondary" size="sm" onClick={() => void markAllRead()}>
              Mark all as read
            </Button>
          )}
        </div>
      </header>

      {loading ? (
        <SkeletonGroup label="Loading your notifications">
          <div className="card card--flush"><SkeletonTable rows={4} columns={2} /></div>
        </SkeletonGroup>
      ) : notifications.length === 0 ? (
        <div className="card">
          <EmptyState
            icon="🔔"
            title="Nothing here"
            description="We will let you know when somebody replies to you, when a booking changes, or when something you submitted is reviewed."
          />
        </div>
      ) : (
        <ul className="notifications card card--flush">
          {notifications.map((notification) => (
            <li key={notification.id}>
              <button
                type="button"
                className={`notification ${notification.read ? '' : 'notification--unread'}`}
                onClick={() => void open(notification)}
              >
                <span className="notification__body">
                  <span className="notification__title">{notification.title}</span>
                  {notification.body && (
                    <span className="notification__text">{notification.body}</span>
                  )}
                  <span className="notification__when">
                    {formatRelative(notification.createdAt)}
                  </span>
                </span>
                {!notification.read && (
                  /* A dot, plus the bold text, plus a screen-reader word.
                     Never colour alone. */
                  <>
                    <span className="notification__dot" aria-hidden="true" />
                    <span className="sr-only">Unread</span>
                  </>
                )}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

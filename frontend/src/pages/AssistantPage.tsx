/**
 * The assistant.
 *
 * THE MOST IMPORTANT BEHAVIOUR ON THIS PAGE
 * When the backend reports `crisisSupportShown`, the crisis banner appears
 * above the conversation and stays there. It is not a toast, it does not time
 * out, and it is not tucked into the reply. See CrisisSupportBanner for why it
 * also does not animate.
 *
 * The detection happens on the server, before the model is called, so the
 * resources appear even if the model is slow or unavailable. That ordering is
 * the whole point - a crisis prompt that depends on a third-party API
 * responding is not a safety feature.
 *
 * SECOND MOST IMPORTANT
 * The provider's name is always visible. During development that reads
 * "Mock (offline, no API key configured)", and it matters that a canned reply
 * is never mistaken for a real one - by a user or by whoever is testing.
 */
import { useEffect, useRef, useState } from 'react';
import { motion } from 'framer-motion';
import { ApiError } from '../lib/api';
import api from '../lib/endpoints';
import { fade, respectMotion } from '../lib/animations';
import { formatTime } from '../lib/dates';
import { CrisisSupportBanner } from '../components/safety/CrisisSupportBanner';
import { Button, LinkButton } from '../components/ui/Button';
import { Modal } from '../components/ui/Modal';
import { SkeletonGroup, SkeletonText } from '../components/ui/Skeleton';
import { useToast } from '../components/ui/Toast';
import type { ChatMessageResponse } from '../lib/types';
import './AssistantPage.css';

export function AssistantPage() {
  const { show } = useToast();

  const [messages, setMessages] = useState<ChatMessageResponse[]>([]);
  const [draft, setDraft] = useState('');
  const [usedToday, setUsedToday] = useState(0);
  const [dailyLimit, setDailyLimit] = useState<number | null>(null);
  const [providerName, setProviderName] = useState('');
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [showCrisis, setShowCrisis] = useState(false);
  const [limitHit, setLimitHit] = useState<string | null>(null);
  const [confirmClear, setConfirmClear] = useState(false);

  /** The bottom of the list, scrolled into view as messages arrive. */
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    api.chat.thread()
      .then((thread) => {
        setMessages(thread.messages);
        setUsedToday(thread.messagesUsedToday);
        setDailyLimit(thread.dailyMessageLimit);
        setProviderName(thread.providerName);
      })
      .catch(() => show('We could not load your conversation.', 'danger'))
      .finally(() => setLoading(false));
  }, [show]);

  /* Scroll to the newest message. `block: 'end'` rather than scrollIntoView's
     default so the composer stays visible underneath. */
  useEffect(() => {
    bottomRef.current?.scrollIntoView({ block: 'end', behavior: 'smooth' });
  }, [messages.length]);

  async function send(event: React.FormEvent) {
    event.preventDefault();
    const body = draft.trim();
    if (!body || sending) return;

    setSending(true);
    setLimitHit(null);

    /* The user's own message goes on screen immediately, with a temporary id.
       Waiting for the round trip makes the app feel broken on a slow
       connection - you type, press send, and your words vanish.

       Note that the response only carries the assistant's reply, not the
       user's message echoed back, so this optimistic entry is the permanent
       one. Its id stays a local `pending-` value, which is fine because
       nothing addresses a chat message by id. */
    const optimistic: ChatMessageResponse = {
      id: `pending-${Date.now()}`,
      role: 'USER',
      body,
      createdAt: new Date().toISOString(),
    };
    setMessages((current) => [...current, optimistic]);
    setDraft('');

    try {
      const reply = await api.chat.send({ body });

      // Keep the optimistic user message, append the assistant's answer.
      setMessages((current) => [...current, reply.reply]);
      setUsedToday(reply.messagesUsedToday);
      setDailyLimit(reply.dailyMessageLimit);
      // The provider can change between requests if configuration changes
      // under a running instance, so take it from the reply too.
      setProviderName(reply.providerName);

      if (reply.crisisSupportShown) {
        setShowCrisis(true);
      }
    } catch (caught) {
      // Take the optimistic message back off, and put the text back in the
      // box so it is not lost. Losing what somebody just wrote here would be
      // particularly bad.
      setMessages((current) => current.filter((message) => message.id !== optimistic.id));
      setDraft(body);

      if (caught instanceof ApiError && caught.needsUpgrade) {
        setLimitHit(caught.message);
      } else if (caught instanceof ApiError && caught.code === 'AI_UNAVAILABLE') {
        show('The assistant is unavailable right now. Your message was not sent.', 'danger');
      } else {
        show(caught instanceof ApiError ? caught.message : 'That did not send.', 'danger');
      }
    } finally {
      setSending(false);
    }
  }

  async function clearThread() {
    try {
      await api.chat.clearThread();
      setMessages([]);
      setConfirmClear(false);
      show('Conversation cleared.');
    } catch {
      show('We could not clear that.', 'danger');
    }
  }

  const remaining = dailyLimit === null ? null : Math.max(0, dailyLimit - usedToday);

  return (
    <div className="page page--narrow">
      <header className="page-header">
        <div className="row row--between row--wrap">
          <h1>Assistant</h1>
          {messages.length > 0 && (
            <Button variant="quiet" size="sm" onClick={() => setConfirmClear(true)}>
              Clear conversation
            </Button>
          )}
        </div>
        <p className="page-header__subtitle">
          Somewhere to think out loud. This is a language model, not a
          clinician - it cannot diagnose anything and it can be confidently
          wrong.
        </p>
      </header>

      {/* Not dismissible into oblivion: closing it hides it for now, and it
          comes straight back on the next message that triggers it. */}
      {showCrisis && (
        <CrisisSupportBanner reason="detected" onDismiss={() => setShowCrisis(false)} />
      )}

      <section className="card card--flush assistant">
        <div className="assistant__provider">
          <span className="subtle">Answering: {providerName || 'unknown'}</span>
          {remaining !== null && (
            <span className="subtle">
              {remaining} of {dailyLimit} messages left today
            </span>
          )}
          {remaining === null && dailyLimit === null && !loading && (
            <span className="subtle">Unlimited messages</span>
          )}
        </div>

        <div className="assistant__messages">
          {loading ? (
            <SkeletonGroup label="Loading your conversation">
              <div style={{ padding: 'var(--space-5)' }}><SkeletonText lines={4} /></div>
            </SkeletonGroup>
          ) : messages.length === 0 ? (
            <div className="assistant__intro">
              <p className="muted">
                Nothing here yet. You could start with how today has gone, or
                with the thing you have been going round in circles about.
              </p>
              <p className="subtle">
                Your messages are encrypted where they are stored. "Clear"
                hides a conversation from you rather than erasing it, because
                a safety review may need it - the{' '}
                <a href="/privacy">privacy notice</a> says exactly what is kept.
              </p>
            </div>
          ) : (
            messages.map((message) => (
              <motion.div
                key={message.id}
                className={`bubble bubble--${message.role.toLowerCase()}`}
                variants={fade}
                initial="hidden"
                animate="visible"
                transition={respectMotion()}
              >
                {/* Rendered as plain text, not markdown or HTML. The model's
                    output is untrusted input: rendering it as HTML would be a
                    cross-site scripting hole with a language model on the
                    other end of it. React escapes this automatically, and
                    there is no dangerouslySetInnerHTML anywhere in this app. */}
                <p className="bubble__body">{message.body}</p>
                <span className="bubble__time">{formatTime(message.createdAt)}</span>
              </motion.div>
            ))
          )}
          <div ref={bottomRef} />
        </div>

        {limitHit ? (
          <div className="assistant__limit">
            <p>{limitHit}</p>
            <LinkButton to="/app/billing" size="sm">See plans</LinkButton>
          </div>
        ) : (
          <form className="assistant__composer" onSubmit={send}>
            <label className="sr-only" htmlFor="assistant-input">Your message</label>
            <textarea
              id="assistant-input"
              className="textarea assistant__input"
              value={draft}
              onChange={(event) => setDraft(event.target.value)}
              placeholder="What is on your mind?"
              rows={2}
              maxLength={4000}
              onKeyDown={(event) => {
                /* Enter sends, Shift+Enter makes a new line. The convention
                   people expect from every other chat interface. */
                if (event.key === 'Enter' && !event.shiftKey) {
                  event.preventDefault();
                  void send(event);
                }
              }}
            />
            <Button type="submit" loading={sending} disabled={!draft.trim()}>
              Send
            </Button>
          </form>
        )}
      </section>

      <p className="subtle assistant__footnote">
        If you need to talk to a person right now,{' '}
        <a href="/support">the crisis lines are here</a>.
      </p>

      <Modal
        open={confirmClear}
        onClose={() => setConfirmClear(false)}
        title="Clear this conversation?"
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={() => setConfirmClear(false)}>
              Keep it
            </Button>
            <Button variant="danger" onClick={() => void clearThread()}>
              Clear it
            </Button>
          </>
        }
      >
        {/* Says what actually happens rather than implying deletion. The
            button in the UI says "clear" and never "delete", and this
            explains the difference. */}
        <p>
          This hides the conversation so you will not see it again. It is not
          erased from our systems - our safety team may need it if something
          serious was raised. Deleting your account removes it entirely.
        </p>
      </Modal>
    </div>
  );
}

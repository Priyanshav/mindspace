/**
 * Brief confirmations, bottom of the screen.
 *
 * Used for "Saved", "Post removed", "Link copied" - things worth confirming
 * but not worth interrupting for.
 *
 * NOT used for errors that need a decision, which belong next to the control
 * that failed, where the user is already looking. A toast that disappears
 * after four seconds is the wrong place for "your payment did not go through".
 */
import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import type { ReactNode } from 'react';
import { respectMotion, toastIn } from '../../lib/animations';
import './Toast.css';

type ToastTone = 'neutral' | 'success' | 'danger';

interface ToastMessage {
  id: number;
  text: string;
  tone: ToastTone;
}

interface ToastContextValue {
  /** Shows a message. Returns nothing - fire and forget. */
  show: (text: string, tone?: ToastTone) => void;
}

const ToastContext = createContext<ToastContextValue | null>(null);

/** Long enough to read a short sentence without rushing. */
const VISIBLE_MS = 4000;

let nextId = 1;

export function ToastProvider({ children }: { children: ReactNode }) {
  const [messages, setMessages] = useState<ToastMessage[]>([]);

  const show = useCallback((text: string, tone: ToastTone = 'neutral') => {
    const id = nextId;
    nextId += 1;
    setMessages((current) => [...current, { id, text, tone }]);
    window.setTimeout(() => {
      setMessages((current) => current.filter((message) => message.id !== id));
    }, VISIBLE_MS);
  }, []);

  const value = useMemo(() => ({ show }), [show]);

  return (
    <ToastContext.Provider value={value}>
      {children}
      {/* aria-live="polite" so these are announced after whatever the user
          is currently doing, rather than cutting across it. */}
      <div className="toasts" role="status" aria-live="polite">
        <AnimatePresence>
          {messages.map((message) => (
            <motion.div
              key={message.id}
              className={`toast toast--${message.tone}`}
              variants={toastIn}
              initial="hidden"
              animate="visible"
              exit="exit"
              transition={respectMotion()}
            >
              {message.text}
            </motion.div>
          ))}
        </AnimatePresence>
      </div>
    </ToastContext.Provider>
  );
}

export function useToast(): ToastContextValue {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error('useToast must be used inside a ToastProvider.');
  }
  return context;
}

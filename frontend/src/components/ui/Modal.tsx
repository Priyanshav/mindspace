/**
 * A dialog.
 *
 * The four things a modal has to get right, all of which are easy to miss
 * and all of which break keyboard and screen reader users:
 *
 *   1. Focus moves into the dialog when it opens, and back to whatever
 *      opened it when it closes.
 *   2. Tab is trapped inside it. Otherwise focus wanders behind the backdrop
 *      onto controls the user cannot see.
 *   3. Escape closes it.
 *   4. The page behind does not scroll.
 *
 * Doing this once here is the reason this file exists.
 */
import { useEffect, useRef } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import type { ReactNode } from 'react';
import { backdropIn, dialogIn, respectMotion } from '../../lib/animations';
import './Modal.css';

interface ModalProps {
  open: boolean;
  onClose: () => void;
  title: string;
  children: ReactNode;
  /** Buttons for the bottom bar. Usually a cancel and a confirm. */
  footer?: ReactNode;
  /** 'sm' for confirmations, 'md' for forms. */
  size?: 'sm' | 'md' | 'lg';
}

export function Modal({ open, onClose, title, children, footer, size = 'md' }: ModalProps) {
  const dialogRef = useRef<HTMLDivElement>(null);
  /** Whatever had focus before opening, so it can be given back. */
  const previouslyFocused = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (!open) return undefined;

    previouslyFocused.current = document.activeElement as HTMLElement | null;

    // Stop the page behind from scrolling. Without this, scrolling inside
    // the dialog "falls through" to the page once it reaches its end.
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    // Focus the dialog itself rather than its first input. Focusing an input
    // means a screen reader announces the field and skips the title, so the
    // user never hears what they are being asked.
    dialogRef.current?.focus();

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        onClose();
        return;
      }
      if (event.key !== 'Tab') return;

      // Trap Tab inside the dialog by wrapping at the ends.
      const focusable = dialogRef.current?.querySelectorAll<HTMLElement>(
        'a[href], button:not([disabled]), textarea, input, select, [tabindex]:not([tabindex="-1"])');
      if (!focusable || focusable.length === 0) return;

      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (!first || !last) return;

      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      document.body.style.overflow = previousOverflow;
      // Give focus back. Without this, focus resets to the top of the page
      // and a keyboard user has to tab all the way back to where they were.
      previouslyFocused.current?.focus();
    };
  }, [open, onClose]);

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          className="modal__backdrop"
          variants={backdropIn}
          initial="hidden"
          animate="visible"
          exit="exit"
          transition={respectMotion()}
          onClick={onClose}
        >
          <motion.div
            ref={dialogRef}
            className={`modal modal--${size}`}
            role="dialog"
            aria-modal="true"
            aria-labelledby="modal-title"
            tabIndex={-1}
            variants={dialogIn}
            initial="hidden"
            animate="visible"
            exit="exit"
            transition={respectMotion()}
            /* Clicks inside must not reach the backdrop's close handler. */
            onClick={(event) => event.stopPropagation()}
          >
            <div className="modal__head">
              <h2 id="modal-title" className="modal__title">{title}</h2>
              <button
                type="button"
                className="modal__close"
                onClick={onClose}
                aria-label="Close this dialog"
              >
                &times;
              </button>
            </div>
            <div className="modal__body">{children}</div>
            {footer && <div className="modal__footer">{footer}</div>}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}

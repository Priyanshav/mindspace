/**
 * The button.
 *
 * One component rather than a dozen styled <button> tags, because a button is
 * where accessibility bugs collect: a missing disabled state, a spinner that
 * hides the label so screen readers announce nothing, a link styled as a
 * button that a keyboard cannot activate. Fixing those once is the point.
 */

import { forwardRef } from 'react';
import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { Link } from 'react-router-dom';
import './Button.css';

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger' | 'quiet';
type Size = 'sm' | 'md' | 'lg';

interface CommonProps {
  variant?: Variant;
  size?: Size;
  /** Shows a spinner and blocks further clicks. Keeps the label visible. */
  loading?: boolean;
  fullWidth?: boolean;
  children: ReactNode;
  /** Rendered before the label. Decorative only - never the sole meaning. */
  icon?: ReactNode;
}

interface ButtonProps extends CommonProps, Omit<ButtonHTMLAttributes<HTMLButtonElement>, 'children'> {
  to?: never;
}

interface LinkButtonProps extends CommonProps {
  /** Renders a router Link that looks like a button. */
  to: string;
  onClick?: () => void;
}

function classNames(variant: Variant, size: Size, fullWidth: boolean, loading: boolean) {
  return [
    'btn',
    `btn--${variant}`,
    `btn--${size}`,
    fullWidth ? 'btn--full' : '',
    loading ? 'btn--loading' : '',
  ].filter(Boolean).join(' ');
}

/** The spinner shown while `loading`. Hidden from screen readers - the
    aria-busy attribute on the button is what announces the state. */
function Spinner() {
  return <span className="btn__spinner" aria-hidden="true" />;
}

export const Button = forwardRef<HTMLButtonElement, ButtonProps>(function Button(
  { variant = 'primary', size = 'md', loading = false, fullWidth = false,
    icon, children, disabled, type = 'button', ...rest }, ref) {
  return (
    <button
      ref={ref}
      type={type}
      className={classNames(variant, size, fullWidth, loading)}
      /* Disabled while loading so a double click cannot submit twice - the
         single most common cause of duplicate bookings. */
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      {...rest}
    >
      {loading ? <Spinner /> : icon}
      {/* The label stays in the DOM while loading, so assistive technology
          still knows what the button is. */}
      <span className="btn__label">{children}</span>
    </button>
  );
});

/** A link that looks like a button. Still a real <a>, so middle-click works. */
export function LinkButton({
  variant = 'primary', size = 'md', fullWidth = false, icon, children, to, onClick,
}: LinkButtonProps) {
  return (
    <Link to={to} className={classNames(variant, size, fullWidth, false)} onClick={onClick}>
      {icon}
      <span className="btn__label">{children}</span>
    </Link>
  );
}

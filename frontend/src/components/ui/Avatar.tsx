/**
 * A user's picture, or their initials when there is not one.
 *
 * Initials rather than a generic silhouette: in a feed of twenty posts, twenty
 * identical silhouettes make every author look like the same person.
 */
import './Avatar.css';

interface AvatarProps {
  name: string;
  /** A signed media URL, or null. */
  src?: string | null;
  size?: 'sm' | 'md' | 'lg';
  /** For anonymous posts, where showing initials would defeat the point. */
  anonymous?: boolean;
}

/**
 * "Amara Okafor" -> "AO". Handles single names and stray whitespace.
 *
 * Takes the first and last word rather than the first two, so "Dr Amara
 * Okafor" gives "DO"... which is wrong, so titles are dropped first.
 */
function initialsFor(name: string): string {
  const words = name
    .split(/\s+/)
    .filter((word) => word.length > 0)
    .filter((word) => !/^(dr|mr|mrs|ms|mx|prof)\.?$/i.test(word));
  if (words.length === 0) return '?';
  const first = words[0]?.[0] ?? '';
  const last = words.length > 1 ? words[words.length - 1]?.[0] ?? '' : '';
  return (first + last).toUpperCase();
}

/**
 * A stable colour per person, so the same author is always the same colour.
 *
 * A hash of the name rather than a random pick: random would change on every
 * render, which is visually noisy and makes the feed feel unstable.
 */
function hueFor(name: string): number {
  let hash = 0;
  for (let index = 0; index < name.length; index += 1) {
    hash = (hash * 31 + name.charCodeAt(index)) % 360;
  }
  return hash;
}

export function Avatar({ name, src, size = 'md', anonymous = false }: AvatarProps) {
  if (anonymous) {
    return (
      <span className={`avatar avatar--${size} avatar--anonymous`} aria-hidden="true">
        {/* A deliberately generic mark. Anonymous posts must not leak a
            recognisable colour or initial that links them to an account. */}
        &#183;&#183;&#183;
      </span>
    );
  }

  if (src) {
    return (
      <img
        className={`avatar avatar--${size}`}
        src={src}
        /* Empty alt, because the name is always rendered next to the avatar.
           Repeating it would make a screen reader say it twice. */
        alt=""
        loading="lazy"
      />
    );
  }

  return (
    <span
      className={`avatar avatar--${size} avatar--initials`}
      style={{ background: `hsl(${hueFor(name)} 42% 88%)`, color: `hsl(${hueFor(name)} 45% 28%)` }}
      aria-hidden="true"
    >
      {initialsFor(name)}
    </span>
  );
}

/**
 * The shapes the API sends and receives.
 *
 * GENERATED, then committed. `npm run generate:types` rebuilds this file from
 * the backend's Java DTO records - see scripts/generate-types.py. It is checked
 * in rather than built on the fly so that the frontend compiles without a
 * running backend, and so that a change to the API contract shows up as a
 * reviewable diff instead of a surprise.
 *
 * WHY THE NULLS ARE WHERE THEY ARE
 * A Java record says exactly which fields can be absent. `int` and `boolean`
 * can never be null; `Integer` and `Boolean` are boxed precisely because they
 * can be. Lists are always sent, though they may be empty. That is why some
 * fields below are `| null` and most are not, and it is why this is generated
 * from Java rather than from the OpenAPI document, where springdoc marks almost
 * nothing as required and every field would end up nullable.
 *
 * Dates and UUIDs are `string`. They arrive as JSON strings - ISO-8601 for
 * instants, YYYY-MM-DD for dates - and converting them to Date objects at the
 * edge would mean converting them back for every request. lib/dates.ts has the
 * few helpers that need to do real date work.
 */

/* eslint-disable @typescript-eslint/no-explicit-any */


/* ==========================================================================
   Values the backend sends as plain strings

   These arrive as `String` on the Java side, so the generator cannot infer
   them. They are written out by hand so that a mistyped status is a compile
   error rather than a condition that is quietly never true.

   Each list matches a constants class in the backend; the comment says which,
   because that is the file to check when one of these changes.
   ========================================================================== */

/** Matches com.mindspace.security.RoleCodes. */
export type RoleCode =
  | 'USER'
  | 'PSYCHIATRIST_PENDING'
  | 'PSYCHIATRIST_VERIFIED'
  | 'MODERATOR'
  | 'SUPER_ADMIN';

/** Matches the theme_preference enum in the users table. */
export type ThemeName =
  | 'LIGHT'
  | 'DARK'
  | 'TEAL_CALM'
  | 'LAVENDER_DUSK'
  | 'WARM_SAND'
  | 'HIGH_CONTRAST';

/** Matches com.mindspace.appointments.AppointmentStatus. */
export type AppointmentStatus =
  | 'REQUESTED'
  | 'CONFIRMED'
  | 'REJECTED'
  | 'CANCELLED'
  | 'COMPLETED'
  | 'NO_SHOW';

/** Matches com.mindspace.media.MediaKind. */
export type MediaKind = 'IMAGE' | 'AUDIO' | 'VIDEO' | 'DOCUMENT';

/**
 * Matches the kinds listed in Exercise.java.
 *
 * Note this is NOT MediaKind, despite both fields being called `kind`. They
 * were briefly conflated by an over-eager narrowing rule in the generator.
 */
export type ExerciseKind =
  | 'BREATHING'
  | 'CBT_WORKSHEET'
  | 'JOURNAL_PROMPT'
  | 'GUIDED_MEDITATION'
  | 'GROUNDING';

/** Content and practitioner applications share this vocabulary. */
export type ModerationStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

/** Matches com.mindspace.moderation.ModerationTargets - the whitelist. */
export type ModerationTargetType = 'POST' | 'COMMENT' | 'CONTENT_ITEM' | 'USER';

/** Matches com.mindspace.common.safety.CrisisLevel. */
export type CrisisSeverity = 'LOW' | 'MEDIUM' | 'HIGH';

/** Matches com.mindspace.social.PostVisibility. */
export type PostVisibility = 'PUBLIC' | 'FOLLOWERS' | 'PRIVATE';

/**
 * Matches Subscription.LIVE_STATUSES plus the terminal ones.
 *
 * Note that PAST_DUE still grants access. Stripe retries a failed card for
 * about a fortnight and most failures are an expired card, so this is a
 * deliberate product decision, not an oversight - see Subscription.java.
 */
export type SubscriptionStatus =
  | 'TRIALING'
  | 'ACTIVE'
  | 'PAST_DUE'
  | 'CANCELED'
  | 'INCOMPLETE';

/**
 * Mood scores are 1 to 5, lowest to highest.
 *
 * Narrowed to a union rather than left as `number` so that an off-by-one -
 * a 0 or a 6 - cannot reach the mood graph, where it would render off the
 * top of the chart or with no colour at all.
 */
export type MoodScore = 1 | 2 | 3 | 4 | 5;

/* ==========================================================================
   Authentication and accounts
   ========================================================================== */

/**
 * Everything the frontend needs about the signed-in user to draw the app
 * shell. Fetched once when the app loads, from GET /api/auth/me. It exists
 * because the sign-in response is not enough on its own: the browser may
 * still hold a valid refresh token from a previous visit, in which case
 * there was no sign-in this time and nothing told the app who the user is.
 */
export interface CurrentUserResponse {
  /** the user's id */
  id: string;
  /** the user's email address */
  email: string;
  /** the handle shown on posts */
  username: string;
  /** the name shown in the UI */
  displayName: string;
  /** short self-description, may be null */
  bio: string | null;
  /** id of the avatar image, null if none set */
  avatarMediaId: string | null;
  /** signed image URL for the avatar, null if none set */
  avatarUrl: string | null;
  /** IANA zone, decides what "today" means for this user */
  timezone: string;
  /** language preference */
  locale: string;
  /** whether the address has been confirmed */
  emailVerified: boolean;
  /** which of the six themes to render */
  theme: ThemeName;
  /** null means "follow the operating system setting" */
  reducedMotion: boolean | null;
  /** role codes, for showing and hiding whole sections */
  roles: RoleCode[];
  /** the flat permission set, for individual controls */
  permissions: string[];
}

/** Confirmation sent when deleting the signed-in user's own account. */
export interface DeleteAccountRequest {
  /**
   * current password to confirm deletion, may be null for accounts created
   * without a password
   */
  password: string | null;
}

export interface ForgotPasswordRequest {
  email: string;
}

export interface LoginRequest {
  email: string;
  password: string;
  /**
   * when true the refresh token lasts 30 days instead of 1 day. A shared
   * computer is a real scenario, so this is opt-in.
   */
  rememberMe: boolean;
}

export interface RefreshRequest {
  refreshToken: string;
}

export interface ResetPasswordRequest {
  token: string;
  newPassword: string;
}

/** The signed-in user's own preferences. */
export interface SettingsResponse {
  /** the theme they chose */
  theme: ThemeName;
  /**
   * their explicit choice, or null when they have not made one and the
   * client should defer to the operating system
   */
  reducedMotion: boolean | null;
}

/**
 * The result of signing out of every device. The count is included because
 * the settings screen shows it back to the user - "signed out of 3 other
 * devices" is reassuring in a way that a bare "done" is not, and if the
 * number is higher than they expected, that is exactly the sort of thing
 * they should be told about.
 */
export interface SignOutEverywhereResponse {
  /** always {@code SIGNED_OUT} */
  status: string;
  /**
   * how many refresh tokens were revoked. Can be 0, which is normal: it
   * means this was the only active session. An {@code int} rather than
   * {@code Integer} so it can never arrive as null.
   */
  sessionsEnded: number;
}

/**
 * What a new user sends to create an account. Every field is validated here,
 * at the edge, before any business logic runs. The messages are written to
 * be shown directly to a person, in a warm tone rather than a technical one.
 */
export interface SignupRequest {
  email: string;
  username: string;
  displayName: string;
  password: string;
  timezone: string;
  /**
   * when true the account starts as PSYCHIATRIST_PENDING instead of USER. It
   * grants almost nothing until an admin verifies them, so it is safe for
   * the applicant to choose this themselves.
   */
  applyAsPsychiatrist: boolean;
  acceptedTerms: boolean;
  consentedToHealthDataProcessing: boolean;
}

/**
 * What the client receives after a successful sign-in or refresh. The roles
 * and permissions are included so the frontend can hide menu items the user
 * cannot use. That is a convenience for the interface only - the server
 * checks permissions on every request regardless, so editing this list in
 * the browser achieves nothing.
 */
export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  accessTokenExpiresInSeconds: number;
  displayName: string;
  username: string;
  roles: RoleCode[];
  permissions: string[];
  emailVerified: boolean;
}

/** Sets the signed-in user's profile photo. */
export interface UpdateAvatarRequest {
  /** an image asset previously uploaded via POST /api/media */
  mediaAssetId: string;
}

/**
 * A change to the signed-in user's own preferences. Every field is optional.
 * A null means "leave this one alone", so the theme picker can save a theme
 * without having to echo back a reduced-motion setting it never showed the
 * user.
 */
export interface UpdateSettingsRequest {
  /** which of the six themes to use, or null to leave it */
  theme: ThemeName | null;
  /**
   * true to turn animation off, false to turn it on, or null to leave it.
   * Three states rather than two on purpose: null means "I have not chosen",
   * and the client then follows the operating system's own prefers-reduced-
   * motion setting instead of overriding it with a default we invented
   */
  reducedMotion: boolean | null;
}

/* ==========================================================================
   Mood tracking
   ========================================================================== */

/**
 * What the check-in form sends. There is no date field, on purpose. The
 * server works out the user's local date from their timezone. If the client
 * sent the date, a user could log moods for days they did not live through -
 * either by accident in a broken timezone, or deliberately to fill in a
 * streak.
 */
export interface LogMoodRequest {
  /** 1 to 5, where 1 is Very Sad and 5 is Great */
  moodScore: number | null;
  /** optional free text about the day */
  note: string;
}

/** One mood entry as the API returns it. */
export interface MoodEntryResponse {
  /** the entry's id */
  id: string;
  /** the user's local date this entry belongs to */
  entryDate: string;
  /** 1 to 5 */
  moodScore: number;
  /**
   * the human name for the score, so the UI and the API always agree on what
   * a 3 is called
   */
  moodLabel: string;
  /** the user's optional note, may be null */
  note: string | null;
  /** when it was first logged */
  createdAt: string;
  /** when it was last edited */
  updatedAt: string;
}

/**
 * The summary shown above the weekly graph. Every number here is
 * descriptive, never diagnostic. The product does not tell anyone what their
 * mood data means about their health; it shows them what they recorded and
 * lets them draw their own conclusions or take it to a professional.
 */
export interface MoodInsightsResponse {
  /** how many check-ins ever */
  totalEntries: number;
  /** consecutive days logged, counting back from today or yesterday */
  currentStreakDays: number;
  /** the best run so far */
  longestStreakDays: number;
  /** mean score for the current Monday-Sunday week */
  thisWeekAverage: number | null;
  /** mean score for the week before, null if no data */
  lastWeekAverage: number | null;
  /** this week minus last week, null if either is empty */
  weekOverWeekChange: number | null;
}

/** One practitioner a patient shares their mood history with. */
export interface MoodShareResponse {
  /** the practitioner's profile id */
  psychiatristProfileId: string;
  /**
   * their display name, so the settings screen can say "Dr Okafor" rather
   * than show a uuid
   */
  psychiatristName: string;
  /** when sharing started */
  grantedAt: string;
}

/**
 * Whether the user has checked in today, and the entry if they have. Two
 * fields rather than a bare nullable entry, because "no check-in yet" is a
 * normal state that the home screen asks about on every single load, not an
 * error. Returning 200 with logged: false keeps it out of the browser
 * console and the server logs. A 404 would be a lie: the endpoint exists and
 * answered correctly.
 */
export interface TodaysMoodResponse {
  /**
   * true when there is an entry for the user's own local today. A {@code
   * boolean} rather than {@code Boolean} so the client never has to consider
   * a third, null state.
   */
  logged: boolean;
  /**
   * today's check-in, or null when {@code logged} is false. The two fields
   * always agree; {@code logged} exists so that a client reads a flag rather
   * than testing an object for null.
   */
  entry: MoodEntryResponse | null;
}

/**
 * One column of the weekly graph. A day with no check-in is still returned,
 * with a null score. That is deliberate: the graph needs a gap on Thursday,
 * not a shorter week. Filtering missing days out client-side would silently
 * shift Friday's bar into Thursday's slot, quietly misrepresenting someone's
 * week.
 */
export interface WeeklyMoodDay {
  /** the calendar date */
  date: string;
  /** "Mon", "Tue", ... for the axis */
  dayLabel: string;
  /** 1 to 5, or null if nothing was logged that day */
  moodScore: number | null;
  /** the name for the score, or null */
  moodLabel: string | null;
  /** the user's note, or null */
  note: string | null;
  /** lets the UI highlight today's column */
  isToday: boolean;
  /** later this week; the UI draws these as empty, not missed */
  isFuture: boolean;
}

/**
 * A Monday-to-Sunday week of mood data, ready to draw. Weeks are fixed
 * Monday to Sunday rather than "the last seven days" so that "this week"
 * means the same thing every time the user looks at it, and so this week can
 * be compared with last week.
 */
export interface WeeklyMoodResponse {
  /** the Monday */
  weekStart: string;
  /** the Sunday */
  weekEnd: string;
  /** exactly seven days, Monday first, gaps included */
  days: WeeklyMoodDay[];
  /** mean of the days that were logged, null if none were */
  averageScore: number | null;
  /** how many of the seven have a check-in */
  daysLogged: number;
  /** the Monday before, for the "back" button */
  previousWeekStart: string;
  /** the Monday after, or null if that is in the future */
  nextWeekStart: string | null;
}

/* ==========================================================================
   Social feed
   ========================================================================== */

/** A comment as the UI shows it. */
export interface CommentResponse {
  /** the comment's id */
  id: string;
  /** the post it belongs to */
  postId: string;
  /** who wrote it */
  authorUserId: string;
  /** their display name */
  authorName: string;
  /** their handle */
  authorUsername: string;
  /** their avatar, may be null */
  authorAvatarMediaId: string | null;
  /** signed image URL for their avatar, may be null */
  authorAvatarUrl: string | null;
  /** the text */
  body: string;
  /** the comment it replies to, or null */
  parentCommentId: string | null;
  /** whether the viewer wrote it */
  mine: boolean;
  /** when it was written */
  createdAt: string;
}

/** A reply on a post. */
export interface CreateCommentRequest {
  /** the comment text */
  body: string;
  /** the comment being replied to, or null for top level */
  parentCommentId: string | null;
}

/** A new post. */
export interface CreatePostRequest {
  /** the text; may be empty if there is media */
  caption: string;
  /** PUBLIC, FOLLOWERS or PRIVATE */
  visibility: PostVisibility;
  /** already-uploaded images, in the order to show them */
  mediaAssetIds: string[];
}

/**
 * One page of a feed. A deliberately small wrapper rather than returning
 * Spring's Page directly. Spring's page object serialises to a large,
 * unstable JSON shape that has changed between Spring versions and includes
 * internals the frontend has no use for. This has the four things a "load
 * more" button needs.
 */
export interface FeedPage {
  /** the posts on this page */
  posts: PostResponse[];
  /** zero-based page number */
  page: number;
  /** how many pages there are */
  totalPages: number;
  /** whether there is another page after this one */
  hasMore: boolean;
}

/** The result of following or unfollowing someone. */
export interface FollowToggleResponse {
  /** whether the caller follows them now, after the toggle */
  following: boolean;
  /**
   * their follower count after the change, so the profile screen can show
   * the real number rather than adjusting its own copy by one
   */
  followerCount: number;
}

/**
 * The result of tapping like. Returns the new count as well as the new state
 * so the client can show the real number instead of adding one to the number
 * it happened to be holding. That matters when two people like the same post
 * within a second of each other: incrementing locally would show 4 to both
 * of them.
 */
export interface LikeToggleResponse {
  /** whether the caller likes the post now, after the toggle */
  liked: boolean;
  /**
   * the post's like count, counted from the likes table rather than read
   * back from {@code posts.like_count}. See SocialService.toggleLike for
   * why: a {@code @Modifying} update does not refresh the entity already in
   * the persistence context, so re-reading the post gives a number that is
   * always one behind. That was a real bug here.
   */
  likeCount: number;
}

/**
 * A post as the feed shows it. likedByMe and savedByMe are computed for the
 * whole page in one query, not per post. See
 * PostLikeRepository.findLikedTargetIds.
 */
export interface PostResponse {
  /** the post's id */
  id: string;
  /** who wrote it */
  authorUserId: string;
  /** their display name */
  authorName: string;
  /** their handle */
  authorUsername: string;
  /** their avatar, may be null */
  authorAvatarMediaId: string | null;
  /** signed image URL for their avatar, may be null */
  authorAvatarUrl: string | null;
  /** shows the verified badge in the feed */
  authorIsPractitioner: boolean;
  /** the text, or null for an image-only post */
  caption: string | null;
  /** PUBLIC, FOLLOWERS or PRIVATE */
  visibility: PostVisibility;
  /** attached images in display order */
  mediaAssetIds: string[];
  /** signed URLs for attached images, in display order */
  mediaUrls: string[];
  /** total likes */
  likeCount: number;
  /** total comments */
  commentCount: number;
  /** whether the viewer has liked it */
  likedByMe: boolean;
  /** whether the viewer has bookmarked it */
  savedByMe: boolean;
  /** whether the viewer wrote it, so the UI shows edit/delete */
  mine: boolean;
  /** when it was posted */
  createdAt: string;
  /**
   * ELEVATED or URGENT when the text suggested distress, so the UI can offer
   * support beside the post rather than scrolling past it. NONE most of the
   * time.
   */
  supportSignal: string;
}

/** A user reporting a post or comment. */
export interface ReportRequest {
  /** one of a fixed set chosen in the UI */
  reasonCode: string;
  /** optional free text explaining the report */
  details: string;
}

/**
 * The result of saving or unsaving a post. No count here, unlike likes: how
 * many people saved a post is private. Publishing it would tell an author
 * how many people quietly bookmarked their post about a bad week, which is
 * not information anyone asked to share.
 */
export interface SaveToggleResponse {
  /** whether the post is in the caller's saved list now */
  saved: boolean;
}

/**
 * Someone's public profile. Carries no email address and no mood data. A
 * profile page is visible to anyone signed in, so anything sensitive that
 * appeared here would effectively be public.
 */
export interface UserProfileResponse {
  /** the user's id */
  userId: string;
  /** their handle */
  username: string;
  /** their name */
  displayName: string;
  /** their self-description, may be null */
  bio: string | null;
  /** their avatar, may be null */
  avatarMediaId: string | null;
  /** signed image URL for their avatar, may be null */
  avatarUrl: string | null;
  /** whether to show the verified practitioner badge */
  isPractitioner: boolean;
  /**
   * their practitioner profile, or null if they are not a verified
   * practitioner. Note this is null for a practitioner whose application is
   * still pending, not only for ordinary users
   */
  psychiatristProfileId: string | null;
  /** how many posts they have */
  postCount: number;
  /** how many people follow them */
  followerCount: number;
  /** how many people they follow */
  followingCount: number;
  /** whether the viewer follows them */
  followedByMe: boolean;
  /** whether this is the viewer's own profile */
  mine: boolean;
  /** when they signed up */
  joinedAt: string;
}

/* ==========================================================================
   Psychiatrists
   ========================================================================== */

/**
 * An application as the reviewing administrator sees it. This is the only
 * response in the product that contains a decrypted licence number, because
 * checking it against a public register is the entire point of the review.
 * Every read of this is written to the audit log.
 */
export interface ApplicationReviewResponse {
  /** the profile id */
  id: string;
  /** the applicant's account */
  userId: string;
  /** their name */
  displayName: string;
  /** their email, so the reviewer can contact them */
  email: string;
  /** decrypted, for checking against the register */
  licenseNumber: string;
  /** which register to check */
  licenseIssuingBody: string;
  /** what they say they treat */
  specialties: string[];
  /** languages they work in */
  languages: string[];
  /** years in practice, or null if they did not say */
  yearsExperience: number | null;
  /** their self-description, or null if they left it blank */
  bio: string | null;
  /** PENDING, APPROVED, REJECTED or WITHDRAWN */
  verificationStatus: ModerationStatus;
  /** how many documents they uploaded */
  documentCount: number;
  /** when they applied */
  submittedAt: string;
}

/** A practitioner applying to be verified. */
export interface PractitionerApplicationRequest {
  /** their registration number; encrypted before storage */
  licenseNumber: string;
  /** who issued it, e.g. "GMC" or "Ärztekammer Berlin" */
  licenseIssuingBody: string;
  /** what they treat */
  specialties: string[];
  /** languages they can work in */
  languages: string[];
  /** how they describe themselves to patients */
  bio: string;
  /** years in practice */
  yearsExperience: number | null;
  /** price per session in the smallest currency unit */
  sessionRateCents: number | null;
  /** ISO currency code */
  currency: string;
  /** length of one session */
  sessionMinutes: number | null;
  /** their IANA timezone; availability is written in it */
  timezone: string;
}

/**
 * A practitioner as patients see them. There is no licence number here, in
 * any form. It is stored encrypted and only ever decrypted for an
 * administrator reviewing the application. A verified badge is what a
 * patient needs; the number itself would be a document identifier sitting in
 * a public API response.
 */
export interface PractitionerResponse {
  /** the practitioner profile id, used for booking */
  id: string;
  /** their user account */
  userId: string;
  /** their name */
  displayName: string;
  /** their handle, linking to their profile */
  username: string;
  /** their photo, may be null */
  avatarMediaId: string | null;
  /** signed image URL for their photo, may be null */
  avatarUrl: string | null;
  /** how they describe themselves, or null if they have not written one yet */
  bio: string | null;
  /** what they treat */
  specialties: string[];
  /** languages they work in */
  languages: string[];
  /** years in practice, may be null */
  yearsExperience: number | null;
  /** price per session in the smallest currency unit */
  sessionRateCents: number;
  /** ISO currency code */
  currency: string;
  /** length of one session */
  sessionMinutes: number;
  /** their timezone, so the UI can say "their local time" */
  timezone: string;
  /** whether verification is complete */
  verified: boolean;
  /** whether they have space */
  acceptingNewPatients: boolean;
  /** who verified them professionally, e.g. "GMC" */
  licenseIssuingBody: string;
  /**
   * when the platform checked their registration, so a patient can see how
   * recent that check is. null when they are not verified - which includes a
   * pending application and a rejected one, since rejecting clears the date
   * rather than leaving a stale 'verified on'
   */
  verifiedAt: string | null;
}

/**
 * Why a practitioner application is being rejected. Required here, in
 * contrast to declining a single booking. This decision stops someone
 * practising on the platform, and it is appealable: an applicant who is told
 * "rejected" and nothing else cannot fix a wrong licence number or re-upload
 * an unreadable document.
 */
export interface RejectApplicationRequest {
  /** what the applicant is told. Required, non-blank. */
  reason: string;
}

/**
 * Open or close a practitioner's books. Boolean with @NotNull rather than a
 * primitive, for the same reason as RecordOutcomeRequest: this endpoint
 * previously read an untyped map, so a missing or misspelled key silently
 * became false and CLOSED a practitioner's books. They would find out when
 * patients stopped booking. A missing field is now a 400 that says which
 * field.
 */
export interface SetAcceptingRequest {
  /**
   * true to appear in search and take bookings, false to hide from search.
   * Required.
   */
  acceptingNewPatients: boolean | null;
}

/**
 * The parts of their own profile a verified practitioner may change. WHY
 * THIS IS NOT PractitionerApplicationRequest
 */
export interface UpdatePractitionerProfileRequest {
  /** what they treat, or null to leave unchanged */
  specialties: string[] | null;
  /** languages they work in, or null to leave unchanged */
  languages: string[] | null;
  /**
   * how they describe themselves, or null to leave unchanged. An empty
   * string does clear it - somebody is allowed to delete their bio
   */
  bio: string | null;
  /** years in practice, or null to leave unchanged */
  yearsExperience: number | null;
  /**
   * price per session in the smallest currency unit, or null to leave
   * unchanged
   */
  sessionRateCents: number | null;
  /** ISO currency code, or null to leave unchanged */
  currency: string | null;
  /** length of one session, or null to leave unchanged */
  sessionMinutes: number | null;
  /**
   * their IANA timezone, or null to leave unchanged. Changing it re-
   * interprets their existing working hours, so the client warns about it
   */
  timezone: string | null;
}

/* ==========================================================================
   Appointments
   ========================================================================== */

/**
 * A booking as either side sees it. videoJoinUrl is only filled in when the
 * session is confirmed and close enough to start. A permanent link would sit
 * in an inbox for weeks, and a Jitsi room's only protection is that nobody
 * else knows its name.
 */
export interface AppointmentResponse {
  /** the booking id */
  id: string;
  /** the practitioner's profile */
  psychiatristProfileId: string;
  /** their name, so no second request is needed */
  psychiatristName: string;
  /** the patient */
  patientUserId: string;
  /** their name, for the practitioner's diary */
  patientName: string;
  /** start moment, always UTC in JSON */
  startsAt: string;
  /** end moment */
  endsAt: string;
  /** REQUESTED, CONFIRMED, and so on */
  status: AppointmentStatus;
  /** agreed price in the smallest currency unit */
  priceCents: number;
  /** ISO currency code */
  currency: string;
  /**
   * what the patient wrote when booking, or null if they wrote nothing. Most
   * bookings have no note, so this is the common case rather than the edge
   * one
   */
  patientNote: string | null;
  /** the room link, or null if not joinable yet */
  videoJoinUrl: string | null;
  /** whether the join button should be live */
  canJoinNow: boolean;
  /** why it was called off, or null if it was not cancelled */
  cancellationReason: string | null;
  /** whether a clinical note exists, without its text */
  hasNote: boolean;
  /** whether the patient may read that note */
  noteSharedWithMe: boolean;
}

/** One line of a practitioner's weekly working pattern. */
export interface AvailabilityRuleRequest {
  /** 0 for Monday through 6 for Sunday */
  dayOfWeek: number | null;
  /** when they start, on their own clock */
  startTime: string;
  /** when they finish */
  endTime: string;
  /** how long one session is */
  slotMinutes: number | null;
}

/**
 * One line of a practitioner's weekly working pattern. This used to be an
 * inline Map.of(...) built in the controller. That made it invisible to the
 * TypeScript generator, so the frontend had to describe it as Record and
 * cast its way through - meaning a renamed key would have been a runtime
 * blank rather than a compile error. It is a record now for the same reason
 * every other response is one.
 */
export interface AvailabilityRuleResponse {
  /** the rule id, needed to edit or delete this one line */
  id: string;
  /**
   * 0 for Monday through 6 for Sunday, matching java.time.DayOfWeek minus
   * one
   */
  dayOfWeek: number;
  /** when they start, on their own clock, as "HH:mm" */
  startTime: string;
  /** when they finish, on their own clock, as "HH:mm" */
  endTime: string;
  /**
   * how long one session is, so the UI can show how many appointments this
   * line actually creates
   */
  slotMinutes: number;
  /** the IANA zone the two times are written in */
  timezone: string;
}

/**
 * One bookable slot on the calendar. Taken slots are returned too, marked
 * available: false, rather than being left out. Showing "10:00 - taken"
 * tells the patient the practitioner works then and is busy; leaving it out
 * looks identical to not working then, and sends them to a different day for
 * no reason.
 */
export interface AvailableSlot {
  /** when the slot starts */
  startsAt: string;
  /** when it ends */
  endsAt: string;
  /** whether it can be booked */
  available: boolean;
}

/**
 * A patient booking a slot. Only the start time is sent. The end is worked
 * out from the practitioner's session length, so a client cannot ask for a
 * three-hour session in a fifty-minute slot.
 */
export interface BookAppointmentRequest {
  /** who to see */
  psychiatristProfileId: string;
  /** the exact moment the session starts */
  startsAt: string;
  /** what they want to talk about, optional */
  patientNote: string;
}

/**
 * Why a session is being cancelled. The reason is genuinely optional here,
 * unlike the practitioner rejecting an application. A patient cancelling a
 * therapy appointment should not have to explain themselves to a form before
 * they are allowed to, and requiring a reason would mean people type "." to
 * get past it - which is worse than a blank field, because it looks like an
 * answer.
 */
export interface CancelAppointmentRequest {
  /**
   * free text shown to the other party, or null/blank. Capped so a
   * cancellation cannot be used to store an essay in a column that is read
   * on every diary load.
   */
  reason: string | null;
}

/** A practitioner writing up a session. */
export interface ClinicalNoteRequest {
  /** the note text; encrypted before it is stored */
  body: string;
  /** whether the patient may read it */
  shareWithPatient: boolean;
}

/**
 * A clinical note, decrypted, for someone entitled to read it. Every
 * response of this type corresponds to a row in appointment_note_access_log.
 * If you add another way to return note text, add the log write too.
 */
export interface ClinicalNoteResponse {
  /** the note id */
  id: string;
  /** the session it belongs to */
  appointmentId: string;
  /**
   * the decrypted text, or null when this response is a metadata-only view.
   * The service builds notes without a body by default and only fills it in
   * on the read path, after it has checked entitlement and written an
   * access-log row. So a client must treat a missing body as "not shown to
   * you", never as "the note is empty"
   */
  body: string | null;
  /** whether the patient can see it */
  sharedWithPatient: boolean;
  /** when it was written */
  createdAt: string;
  /** when it was last changed */
  updatedAt: string;
  /**
   * how many times it has been opened, shown to the practitioner so
   * unexpected access is visible
   */
  readCount: number;
}

/** One day of a practitioner's calendar. */
export interface DayAvailability {
  /** the day, in the practitioner's timezone */
  date: string;
  /** "Mon", "Tue", ... for the header */
  dayLabel: string;
  /** every slot that day, taken ones included and marked */
  slots: AvailableSlot[];
  /** lets the UI dim a fully booked day at a glance */
  anyAvailable: boolean;
}

/**
 * One line of "who has opened this clinical note". Shown to the practitioner
 * who wrote the note, so that unexpected access is something they can notice
 * themselves rather than something only an administrator could find in an
 * audit table.
 */
export interface NoteAccessLogEntry {
  /**
   * the reader's display name, or "Deleted account" when the user record is
   * gone. Never null: an unattributed row in an access log is worse than
   * useless, because it looks like a rendering bug rather than a real event.
   */
  viewerName: string | null;
  /** when they opened it, as an ISO-8601 instant */
  viewedAt: string;
}

/**
 * "Did the patient turn up?" THIS RECORD FIXES A REAL BUG, and the reason is
 * worth reading before anyone simplifies it.
 */
export interface RecordOutcomeRequest {
  /**
   * true if the patient attended, false for a no-show. Required - there is
   * no sensible default.
   */
  patientAttended: boolean | null;
}

/**
 * Why a practitioner is declining a booking request. Optional, deliberately.
 * A practitioner declining a slot is often doing so for a reason they should
 * not write down - they already treat a member of the patient's family, say
 * - and forcing a text box would push that into a field the patient can
 * read.
 */
export interface RejectAppointmentRequest {
  /** free text shown to the patient, or null/blank */
  reason: string | null;
}

/** Confirmation that a practitioner's weekly working pattern was replaced. */
export interface SavedPatternResponse {
  /** always {@code PATTERN_SAVED} */
  status: string;
  /**
   * how many rules the pattern now contains. Worth returning: this endpoint
   * REPLACES the pattern rather than adding to it, so a client that sent
   * five rules and gets back one has found a real problem, and a count is
   * the cheapest way to notice.
   */
  rulesSaved: number;
}

/* ==========================================================================
   Exercises
   ========================================================================== */

/** Marking an exercise as done. */
export interface CompleteExerciseRequest {
  /** how long they spent, if the client timed it */
  durationSeconds: number | null;
  /** a note only they will ever see */
  privateNote: string;
}

/** One row of "exercises I have finished". */
export interface ExerciseCompletionResponse {
  /** the exercise that was completed */
  exerciseId: string;
  /**
   * the exercise's title at the time this is read, or "Removed exercise"
   * when the exercise has since been deleted. The completion is kept either
   * way: a streak someone earned should not disappear because we retired a
   * breathing exercise.
   */
  title: string;
  /** when they finished it */
  completedAt: string;
  /**
   * how long they spent, or null - the client sends this only when a timer
   * was actually running, and a guessed duration is worse than none
   */
  durationSeconds: number | null;
  /**
   * the user's own note, or null. Private to them; it is never shown to a
   * practitioner or included in any export a practitioner can read.
   */
  privateNote: string | null;
}

/** An exercise as the library shows it. */
export interface ExerciseResponse {
  /** the exercise id */
  id: string;
  /** readable identifier for the URL */
  slug: string;
  /** its name */
  title: string;
  /** BREATHING, CBT_WORKSHEET, and so on */
  kind: ExerciseKind;
  /** one line, for the card */
  summary: string;
  /** the full text, rendered client-side with escaping on */
  bodyMarkdown: string;
  /** roughly how long it takes, may be null */
  durationMinutes: number | null;
  /** BEGINNER, INTERMEDIATE or ADVANCED */
  difficulty: string;
  /** OFFICIAL or PSYCHIATRIST */
  source: string;
  /** who contributed it, for practitioner submissions */
  authorName: string;
  /** audio or video that goes with it, may be null */
  mediaAssetId: string | null;
  /** how many people have finished it */
  completionCount: number;
  /** whether the viewer has done it before */
  completedByMe: boolean;
}

/** A streak, and whether it is still alive. */
export interface StreakResponse {
  /** MOOD_LOG or EXERCISE */
  streakType: string;
  /** consecutive days right now */
  currentCount: number;
  /** the best run so far */
  longestCount: number;
  /** the last day that counted */
  lastActivityDate: string;
  /** whether today has already been counted */
  activeToday: boolean;
  /**
   * true when yesterday counted and today has not yet, so the UI can nudge
   * gently instead of announcing a loss after the fact
   */
  atRisk: boolean;
}

/* ==========================================================================
   Assistant chat
   ========================================================================== */

/** One message in the thread, decrypted for its owner. */
export interface ChatMessageResponse {
  /** the message id */
  id: string;
  /** USER or ASSISTANT */
  role: 'USER' | 'ASSISTANT';
  /** the decrypted text */
  body: string;
  /** when it was sent */
  createdAt: string;
}

/** The assistant's answer, plus everything the UI needs to react to it. */
export interface ChatReplyResponse {
  /** the assistant's message */
  reply: ChatMessageResponse;
  /**
   * true when the user's message suggested crisis, so the UI pins the crisis
   * resources panel open rather than leaving it to be noticed
   */
  crisisSupportShown: boolean;
  /** how many messages they have sent today */
  messagesUsedToday: number;
  /** their plan's allowance, or null for unlimited */
  dailyMessageLimit: number | null;
  /**
   * which model answered, shown in developer mode so a canned mock reply is
   * never mistaken for a real one
   */
  providerName: string;
}

/**
 * The whole visible conversation, plus the user's allowance for today. The
 * allowance is returned with the history rather than only on a rejected
 * send, so the UI can show "3 of 10 messages left today" before somebody
 * types a long message and then gets told no.
 */
export interface ChatThreadResponse {
  /** oldest first, decrypted, cleared messages excluded */
  messages: ChatMessageResponse[];
  /** how many they have sent today */
  messagesUsedToday: number;
  /** their plan's allowance, or null for unlimited */
  dailyMessageLimit: number | null;
  /**
   * which model is answering, so a canned mock reply is never mistaken for a
   * real one
   */
  providerName: string;
}

/** A message to the assistant. */
export interface SendChatMessageRequest {
  /** the user's message */
  body: string;
}

/* ==========================================================================
   Crisis support
   ========================================================================== */

/**
 * One crisis helpline or support service. Every field is something a person
 * in distress needs in order to actually make contact, which is why hours is
 * here and is not optional. "Call this number" is useless at 3am if the line
 * closed at six, and a person who rings an unanswered crisis line at 3am is
 * worse off than before they tried.
 */
export interface CrisisResource {
  /** the service's own name for itself */
  name: string;
  /** ISO 3166-1 alpha-2, or "INT" for services that help anyone anywhere */
  countryCode: string;
  /**
   * the number to call, already formatted for that country, or null if the
   * service is text or web only
   */
  phone: string | null;
  /** how to reach it by text, for example "Text HOME to 741741", or null */
  sms: string | null;
  /** a page with more ways to get help, or null */
  webUrl: string | null;
  /** when it is answered, in plain words */
  hours: string;
  /** one line on who it is for */
  description: string;
}

/** The support page's data. */
export interface CrisisResourcesResponse {
  /**
   * the line shown above everything else, telling people to call their local
   * emergency number if someone is in immediate danger
   */
  emergencyNotice: string;
  /** helplines for the requested country, then the international ones */
  resources: CrisisResource[];
  /**
   * every country code we have local entries for, so the page can offer a
   * picker
   */
  countriesCovered: string[];
  /** what MindSpace is and is not */
  disclaimer: string;
}

/* ==========================================================================
   Media uploads
   ========================================================================== */

/**
 * An uploaded file, as a client sees it. Note that url is a link that
 * expires, and that there is no storage key here. A client never learns
 * where a file really lives, so it can never construct its own URL and never
 * gets one that keeps working.
 */
export interface MediaAssetResponse {
  /** the asset id, which is what other records reference */
  id: string;
  /** IMAGE, VIDEO, AUDIO or DOCUMENT */
  kind: MediaKind;
  /** the type we determined by inspecting the bytes */
  mimeType: string;
  /** how big it is */
  sizeBytes: number;
  /** a signed URL, or null while the file is not yet safe to serve */
  url: string | null;
  /** false while the file is still being scanned or transcoded */
  ready: boolean;
  /** what to show the user while it is not ready */
  statusMessage: string;
  /** when it was uploaded */
  createdAt: string;
}

/* ==========================================================================
   Content library
   ========================================================================== */

/** One library item, as a client sees it. */
export interface ContentItemResponse {
  /** the item id */
  id: string;
  /** its name */
  title: string;
  /** what it is for */
  description: string;
  /** VIDEO or AUDIO */
  kind: MediaKind;
  /** OFFICIAL for platform content, USER for an upload */
  source: string;
  /** who made it */
  uploaderName: string;
  /** e.g. sleep, anxiety */
  tags: string[];
  /** how long, or null if not known yet */
  durationSeconds: number | null;
  /** a signed URL that expires, or null if not playable yet */
  mediaUrl: string | null;
  /** false while the file is being processed */
  ready: boolean;
  /** what to show while it is not ready */
  statusMessage: string;
  /** whether the viewer has saved it, false for a guest */
  favourited: boolean;
  /** how many people have saved it */
  favouriteCount: number;
  /** how many times it has been played */
  viewCount: number;
  /** PENDING, APPROVED or REJECTED, for the owner's own list */
  moderationStatus: ModerationStatus;
  /** when it went live, null if it has not */
  publishedAt: string | null;
}

/** A page of the library. */
export interface ContentLibraryPage {
  /** this page's items */
  items: ContentItemResponse[];
  /** every tag in use, so the filter chips can be drawn */
  availableTags: string[];
  /** which page this is, zero-based */
  page: number;
  /** whether another page exists */
  hasMore: boolean;
}

/** Adding something to the library. */
export interface CreateContentRequest {
  /** what to call it */
  title: string;
  /** what it helps with */
  description: string;
  /** the already-uploaded file */
  mediaAssetId: string;
  /** up to eight tags */
  tags: string[];
}

/** A new playlist. */
export interface CreatePlaylistRequest {
  /** what to call it */
  name: string;
  /** PUBLIC or PRIVATE; anything else is treated as PRIVATE */
  visibility: 'PRIVATE' | 'PUBLIC' | 'private' | 'public';
}

/** The result of favouriting or unfavouriting a library item. */
export interface FavouriteToggleResponse {
  /** whether the item is in the caller's favourites now */
  favourited: boolean;
}

/** A playlist, with its items when asked for individually. */
export interface PlaylistResponse {
  /** the playlist id */
  id: string;
  /** its name */
  name: string;
  /** PUBLIC or PRIVATE */
  visibility: 'PRIVATE' | 'PUBLIC';
  /** how many items it holds */
  itemCount: number;
  /** the items in order, or null in a list view */
  items: ContentItemResponse[] | null;
  /** when it was made */
  createdAt: string;
}

/** An administrator's decision on a library upload. */
export interface ReviewContentRequest {
  /** true to publish, false to reject */
  approve: boolean;
  /** why; required either way */
  reason: string;
}

/* ==========================================================================
   Billing and plans
   ========================================================================== */

/** Where to send the browser to pay. */
export interface CheckoutSessionResponse {
  /**
   * the payment provider's hosted checkout page, or NULL when billing is
   * running in mock mode (no Stripe key configured). In mock mode the
   * subscription is activated immediately and there is nowhere to send the
   * user, so the client must check this for null before navigating. <p>The
   * null case is the reason this is documented so loudly: the generated
   * TypeScript type follows this javadoc, and an earlier version of this
   * endpoint returned an untyped map, which produced a client type promising
   * a string that is always present. The code guarded against null anyway -
   * correctly - but the type said the guard was dead code, which is how a
   * guard gets deleted later.
   */
  checkoutUrl: string | null;
}

/** One line on the billing history page. */
export interface InvoiceResponse {
  /** what was charged, in the smallest currency unit */
  amountCents: number;
  /** ISO currency code */
  currency: string;
  /** DRAFT, OPEN, PAID, VOID or UNCOLLECTIBLE */
  status: string;
  /** when it was paid, null if it was not */
  paidAt: string | null;
  /** when it was issued */
  createdAt: string;
}

/**
 * One plan, as the pricing page shows it. features is a list of plain
 * sentences built from the plan's limits rather than the raw JSON. The
 * pricing page should not have to know that -1 means unlimited, and having
 * two places translate that convention is how the website ends up
 * disagreeing with the code.
 */
export interface PlanResponse {
  /** the plan id, needed to start checkout */
  id: string;
  /** FREE, PREMIUM or PSYCHIATRIST_LISTED */
  code: string;
  /** its display name */
  name: string;
  /** one line */
  description: string;
  /** the price in the smallest currency unit */
  priceCents: number;
  /** ISO currency code */
  currency: string;
  /** MONTH, YEAR or NONE */
  interval: string;
  /** human-readable bullet points */
  features: string[];
  /** whether this is the caller's current plan */
  current: boolean;
}

/** Starting an upgrade. */
export interface StartCheckoutRequest {
  /** which plan to buy, e.g. PREMIUM */
  planCode: string;
}

/** The caller's subscription. */
export interface SubscriptionResponse {
  /** which plan they are on; FREE when they have no subscription at all */
  planCode: string;
  /** its display name */
  planName: string;
  /** ACTIVE, TRIALING, PAST_DUE, CANCELED or NONE */
  status: SubscriptionStatus;
  /** when the paid period ends, null on the free plan */
  currentPeriodEnd: string | null;
  /** whether it stops at the end of the period */
  cancelAtPeriodEnd: boolean;
  /**
   * false when the platform is in mock payment mode, so a test subscription
   * is never mistaken for a real one
   */
  paymentsAreLive: boolean;
  /** what to tell the user about their billing state */
  statusMessage: string;
}

/* ==========================================================================
   Notifications
   ========================================================================== */

/** How many notifications "mark all read" actually marked. */
export interface MarkAllReadResponse {
  /**
   * the number updated. Zero when everything was already read, which is not
   * an error - the caller tapped a button whose work was already done.
   */
  marked: number;
}

/**
 * A page of notifications plus the unread count. The count comes back with
 * the list so the bell badge and the menu stay consistent. Fetching them
 * separately means two requests that can disagree, and a badge showing "3"
 * over an empty list looks broken.
 */
export interface NotificationPage {
  /** newest first */
  notifications: NotificationResponse[];
  /** across all of the user's notifications, not just this page */
  unreadCount: number;
  /** whether another page exists */
  hasMore: boolean;
}

/** One notification, as the bell menu shows it. */
export interface NotificationResponse {
  /** the notification id */
  id: string;
  /** e.g. APPOINTMENT_CONFIRMED, used to pick an icon */
  type: string;
  /** one line, safe to read on a lock screen */
  title: string;
  /** optional detail */
  body: string;
  /** a relative path to open when clicked, or null */
  linkUrl: string | null;
  /** whether it has been seen */
  read: boolean;
  /** when it arrived */
  createdAt: string;
}

/**
 * Just the number on the notification bell. A whole endpoint for one
 * integer, because the badge is polled on a timer and fetching the full
 * notification list to draw a number would transfer kilobytes every minute
 * for every signed-in user.
 */
export interface UnreadCountResponse {
  /** how many unread notifications the caller has. Zero is normal and common. */
  unreadCount: number;
}

/* ==========================================================================
   Moderation and safety
   ========================================================================== */

/** A moderator's decision. */
export interface ApplyModerationActionRequest {
  /** POST, COMMENT, CONTENT_ITEM or USER */
  targetType: ModerationTargetType;
  /** what the decision is about */
  targetId: string;
  /** REMOVE, RESTORE, WARN, SUSPEND or DISMISS */
  action: string;
  /** why, in the moderator's own words */
  reason: string;
  /** the queue item this answers, if any */
  flagId: string;
}

/** A recorded moderation decision. */
export interface ModerationActionResponse {
  /** the action id */
  id: string;
  /** what kind of thing it was about */
  targetType: ModerationTargetType;
  /** which one */
  targetId: string;
  /** what was done */
  action: string;
  /** why */
  reason: string;
  /** who decided, or "Deleted user" if they have left */
  moderatorName: string;
  /** when */
  createdAt: string;
}

/**
 * One thing waiting for a moderator's decision. Carries the content itself,
 * not just an id. A moderator who has to click through to see what they are
 * deciding about will make worse decisions and make them slower, and a queue
 * that is slow to work through is a queue that does not get worked through.
 */
export interface ModerationQueueItem {
  /** the flag to resolve */
  flagId: string;
  /** POST, COMMENT, CONTENT_ITEM or USER */
  targetType: ModerationTargetType;
  /** what was flagged */
  targetId: string;
  /** AUTO_KEYWORD, AUTO_NSFW or HUMAN_REPORT */
  source: string;
  /** e.g. SELF_HARM or HARASSMENT */
  flagType: string;
  /** automated confidence from 0 to 1, null for human reports */
  score: number | null;
  /** when it entered the queue */
  flaggedAt: string;
  /** the text being judged, or a note if it is gone */
  contentPreview: string;
  /** who wrote it, null if unknown */
  authorUserId: string | null;
  /**
   * who wrote it, for context. null when the author is unknown or has
   * deleted their account - the flag outlives the person, so the client has
   * to be ready for a missing name rather than assuming one
   */
  authorDisplayName: string | null;
  /** whether it is still on the platform right now */
  currentlyVisible: boolean;
  /** how many separate people reported it */
  reportCount: number;
  /** the distinct reasons they gave */
  reportReasons: string[];
  /**
   * URGENT when the crisis check fired, so the UI can put this at the top
   * and colour it differently. null - not the string "NONE" - for ordinary
   * flags, so the client can test it for truthiness
   */
  safetySignal: string | null;
}

/** The numbers on the moderator dashboard. */
export interface ModerationStatsResponse {
  /** unresolved flags */
  openFlags: number;
  /** reports nobody has answered */
  openReports: number;
  /** crisis signals nobody has looked at */
  unreviewedSafetyEvents: number;
}

/** A reviewer closing off a safety event. */
export interface ReviewSafetyEventRequest {
  /** what they did about it */
  note: string;
}

/**
 * One safety event in the review queue. There is no field here for what the
 * person wrote. That is not an omission - see SafetyEvent for the reasoning.
 * A reviewer sees who, when, how severe, and what the platform already did.
 * If they need to reach the person, they contact them; they do not read a
 * transcript.
 */
export interface SafetyEventResponse {
  /** the event id */
  id: string;
  /** who wrote the concerning thing */
  userId: string;
  /** their display name, so a reviewer can reach out */
  userName: string;
  /** CHATBOT, POST, COMMENT, MOOD_ENTRY or MOOD_TREND */
  source: string;
  /** HIGH, MEDIUM or LOW */
  severity: CrisisSeverity;
  /** what the platform did automatically */
  actionTaken: string;
  /** when */
  detectedAt: string;
  /** when a human looked, null if nobody has */
  reviewedAt: string | null;
  /** who looked, null if nobody has */
  reviewerName: string | null;
  /** what the reviewer recorded, or null while nobody has reviewed it */
  reviewerNote: string | null;
}

/* ==========================================================================
   Errors
   ========================================================================== */

/**
 * The single shape of every error this API returns. Having exactly one error
 * shape means the frontend can write one error handler instead of guessing
 * what each endpoint returns when it fails.
 */
export interface ApiErrorResponse {
  /** stable machine-readable code, e.g. "SLOT_TAKEN" */
  code: string;
  /** human-readable text safe to show a user */
  message: string;
  /** per-field validation messages, empty for non-validation errors */
  fieldErrors: Record<string, string>;
  /** when the error happened */
  timestamp: string;
}

/**
 * The body returned by endpoints that only need to acknowledge that
 * something happened: sign-out, email verification, "password updated". Why
 * this exists at all, when Map.of("status", "SIGNED_OUT") is one line
 * shorter: an ad-hoc map is invisible to every tool we have. The frontend's
 * types.ts is generated from these records (scripts/parse-java-dtos.py), and
 * a map generates nothing, so the client ends up typed as Record - which
 * means TypeScript will happily accept result.statsu and every other typo.
 */
export interface StatusResponse {
  /**
   * a short, stable, machine-readable constant such as {@code SIGNED_OUT}.
   * Deliberately not a human sentence: the client decides what to show the
   * user, and a wording change should never break a client that switches on
   * this value.
   */
  status: string;
}

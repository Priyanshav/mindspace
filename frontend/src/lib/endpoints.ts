/**
 * One function per API endpoint.
 *
 * Grouped by feature, named for what it does rather than for its HTTP verb.
 * `api.mood.logToday(entry)` reads better at a call site than
 * `post('/api/mood/today', entry)`, and it means a path change is one edit
 * here instead of a search-and-replace across forty components.
 *
 * Every function returns a typed promise and throws ApiError on failure, so
 * callers can use plain try/catch and switch on `error.code`.
 */

import request from './api';
import type {
  ApplicationReviewResponse,
  ApplyModerationActionRequest,
  AppointmentResponse,
  AvailabilityRuleRequest,
  AvailabilityRuleResponse,
  BookAppointmentRequest,
  CancelAppointmentRequest,
  ChatReplyResponse,
  ChatThreadResponse,
  CheckoutSessionResponse,
  ClinicalNoteRequest,
  ClinicalNoteResponse,
  CommentResponse,
  CompleteExerciseRequest,
  ContentItemResponse,
  ContentLibraryPage,
  CreateCommentRequest,
  CreateContentRequest,
  CreatePlaylistRequest,
  CreatePostRequest,
  CrisisResourcesResponse,
  CurrentUserResponse,
  DayAvailability,
  DeleteAccountRequest,
  ExerciseCompletionResponse,
  ExerciseResponse,
  FavouriteToggleResponse,
  FeedPage,
  FollowToggleResponse,
  ForgotPasswordRequest,
  InvoiceResponse,
  LikeToggleResponse,
  LoginRequest,
  LogMoodRequest,
  MarkAllReadResponse,
  MediaAssetResponse,
  MediaKind,
  ModerationActionResponse,
  ModerationQueueItem,
  ModerationStatsResponse,
  ModerationTargetType,
  MoodEntryResponse,
  MoodInsightsResponse,
  MoodShareResponse,
  NoteAccessLogEntry,
  NotificationPage,
  PlanResponse,
  PlaylistResponse,
  PostResponse,
  PractitionerApplicationRequest,
  PractitionerResponse,
  RecordOutcomeRequest,
  RefreshRequest,
  RejectApplicationRequest,
  RejectAppointmentRequest,
  ReportRequest,
  ResetPasswordRequest,
  ReviewContentRequest,
  ReviewSafetyEventRequest,
  SafetyEventResponse,
  SavedPatternResponse,
  SaveToggleResponse,
  SendChatMessageRequest,
  SetAcceptingRequest,
  SettingsResponse,
  SignOutEverywhereResponse,
  SignupRequest,
  StartCheckoutRequest,
  StatusResponse,
  StreakResponse,
  SubscriptionResponse,
  TodaysMoodResponse,
  TokenResponse,
  UnreadCountResponse,
  UpdateAvatarRequest,
  UpdatePractitionerProfileRequest,
  UpdateSettingsRequest,
  UserProfileResponse,
  WeeklyMoodResponse,
} from './types';

/**
 * Builds a query string, leaving out anything not set.
 *
 * Without this, an unset filter becomes `?tag=undefined` and the backend
 * dutifully searches for the literal text "undefined".
 */
function query(params: Record<string, string | number | boolean | null | undefined>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== null && value !== undefined && value !== '') {
      search.set(key, String(value));
    }
  }
  const text = search.toString();
  return text ? `?${text}` : '';
}

export const api = {
  /* ---- Authentication -------------------------------------------------- */
  auth: {
    signup: (body: SignupRequest) =>
      request<TokenResponse>('/api/auth/signup', {
        method: 'POST',
        body,
        anonymous: true,
        timeoutMs: 25_000,
      }),

    login: (body: LoginRequest) =>
      request<TokenResponse>('/api/auth/login', {
        method: 'POST',
        body,
        anonymous: true,
        timeoutMs: 25_000,
      }),

    /** Ends this one session. The refresh token is what identifies it. */
    logout: (refreshToken: string) => {
      const body: RefreshRequest = { refreshToken };
      return request<StatusResponse>('/api/auth/logout', { method: 'POST', body });
    },

    /** Ends every session, on every device. For "I think someone has my password". */
    logoutEverywhere: () =>
      request<SignOutEverywhereResponse>('/api/auth/logout-everywhere', { method: 'POST' }),

    me: () => request<CurrentUserResponse>('/api/auth/me'),

    forgotPassword: (email: string) => {
      const body: ForgotPasswordRequest = { email };
      return request<StatusResponse>('/api/auth/forgot-password', {
        method: 'POST',
        body,
        anonymous: true,
      });
    },

    resetPassword: (body: ResetPasswordRequest) =>
      request<StatusResponse>('/api/auth/reset-password', {
        method: 'POST',
        body,
        anonymous: true,
      }),

    verifyEmail: (token: string) =>
      request<StatusResponse>(`/api/auth/verify-email${query({ token })}`, {
        method: 'POST',
        anonymous: true,
      }),
  },

  /* ---- Mood ------------------------------------------------------------ */
  mood: {
    /**
     * The Monday-to-Sunday week.
     *
     * `weekOf` is any date inside the week you want; the backend snaps it to
     * that week's Monday. Passing the Monday itself also works, which means a
     * caller never has to do week arithmetic to page backwards.
     */
    week: (weekOf?: string) =>
      request<WeeklyMoodResponse>(`/api/mood/week${query({ weekOf })}`),

    today: () => request<TodaysMoodResponse>('/api/mood/today'),

    logToday: (body: LogMoodRequest) =>
      request<MoodEntryResponse>('/api/mood/today', { method: 'POST', body }),

    /** Same shape as logToday - the backend treats today's entry as editable. */
    updateToday: (body: LogMoodRequest) =>
      request<MoodEntryResponse>('/api/mood/today', { method: 'PUT', body }),

    insights: () => request<MoodInsightsResponse>('/api/mood/insights'),

    /* Sharing mood history with a named practitioner. Opt-in, per
       practitioner, and revocable - see the RBAC notes in SECURITY.md. */
    shares: () => request<MoodShareResponse[]>('/api/mood/shares'),

    shareWith: (psychiatristProfileId: string) =>
      request<MoodShareResponse>(`/api/mood/shares/${psychiatristProfileId}`, {
        method: 'POST',
      }),

    stopSharingWith: (psychiatristProfileId: string) =>
      request<StatusResponse>(`/api/mood/shares/${psychiatristProfileId}`, {
        method: 'DELETE',
      }),

    /** A practitioner reading a patient's week. Requires an active share. */
    patientWeek: (patientUserId: string, weekOf?: string) =>
      request<WeeklyMoodResponse>(
        `/api/mood/patients/${patientUserId}/week${query({ weekOf })}`),
  },

  /* ---- Social feed ----------------------------------------------------- */
  social: {
    feed: (page?: number) => request<FeedPage>(`/api/feed${query({ page })}`),

    /** Public posts; sends auth if signed in so likedByMe/mine are accurate. */
    publicFeed: (page?: number) =>
      request<FeedPage>(`/api/feed/public${query({ page })}`),

    saved: (page?: number) => request<FeedPage>(`/api/feed/saved${query({ page })}`),

    post: (postId: string) => request<PostResponse>(`/api/posts/${postId}`),

    createPost: (body: CreatePostRequest) =>
      request<PostResponse>('/api/posts', { method: 'POST', body }),

    deletePost: (postId: string) =>
      request<StatusResponse>(`/api/posts/${postId}`, { method: 'DELETE' }),

    like: (postId: string) =>
      request<LikeToggleResponse>(`/api/posts/${postId}/like`, { method: 'POST' }),

    save: (postId: string) =>
      request<SaveToggleResponse>(`/api/posts/${postId}/save`, { method: 'POST' }),

    reportPost: (postId: string, body: ReportRequest) =>
      request<StatusResponse>(`/api/posts/${postId}/report`, { method: 'POST', body }),

    comments: (postId: string) =>
      request<CommentResponse[]>(`/api/posts/${postId}/comments`),

    addComment: (postId: string, body: CreateCommentRequest) =>
      request<CommentResponse>(`/api/posts/${postId}/comments`, { method: 'POST', body }),

    deleteComment: (commentId: string) =>
      request<StatusResponse>(`/api/comments/${commentId}`, { method: 'DELETE' }),

    reportComment: (commentId: string, body: ReportRequest) =>
      request<StatusResponse>(`/api/comments/${commentId}/report`, {
        method: 'POST',
        body,
      }),

    follow: (userId: string) =>
      request<FollowToggleResponse>(`/api/users/${userId}/follow`, { method: 'POST' }),

    profile: (username: string) =>
      request<UserProfileResponse>(`/api/users/${username}`),

    profilePosts: (username: string, page?: number) =>
      request<FeedPage>(`/api/users/${username}/posts${query({ page })}`),
  },

  /* ---- Psychiatrists --------------------------------------------------- */
  psychiatrists: {
    list: (page?: number) =>
      request<PractitionerResponse[]>(`/api/psychiatrists${query({ page })}`),

    byId: (psychiatristProfileId: string) =>
      request<PractitionerResponse>(`/api/psychiatrists/${psychiatristProfileId}`),

    apply: (body: PractitionerApplicationRequest) =>
      request<PractitionerResponse>('/api/psychiatrists/apply', { method: 'POST', body }),

    myProfile: () => request<PractitionerResponse>('/api/psychiatrists/me'),

    /*
     * Note the request type: updating is NOT the same shape as applying.
     * Applying requires licence details; updating refuses them, because a
     * verified practitioner cannot edit the thing that was verified. Every
     * field here is optional and omitting one leaves it unchanged.
     */
    updateMyProfile: (body: UpdatePractitionerProfileRequest) =>
      request<PractitionerResponse>('/api/psychiatrists/me', { method: 'PUT', body }),

    /**
     * Open or close the practitioner's books.
     *
     * The body is declared as SetAcceptingRequest rather than written inline,
     * and that annotation is doing real work. This call used to send
     * `{ accepting }` while the server read `acceptingNewPatients`. The names
     * did not match, so the server saw a missing field, defaulted it to false,
     * and CLOSED the practitioner's books every time they tried to open them.
     * Nothing failed - the request returned 200. They would have found out
     * when the bookings stopped.
     *
     * With the annotation, that typo is a compile error: TypeScript checks the
     * literal against the generated type, and the generated type comes from
     * the Java record the server actually deserialises.
     */
    setAcceptingNewPatients: (acceptingNewPatients: boolean) => {
      const body: SetAcceptingRequest = { acceptingNewPatients };
      return request<PractitionerResponse>('/api/psychiatrists/me/accepting', {
        method: 'POST',
        body,
      });
    },
  },

  /* ---- Appointments ---------------------------------------------------- */
  appointments: {
    mine: () => request<AppointmentResponse[]>('/api/appointments/mine'),

    /** The practitioner's side of the same data. */
    diary: () => request<AppointmentResponse[]>('/api/appointments/diary'),

    availability: (psychiatristProfileId: string, from?: string, to?: string) =>
      request<DayAvailability[]>(
        `/api/appointments/availability/${psychiatristProfileId}${query({ from, to })}`),

    book: (body: BookAppointmentRequest) =>
      request<AppointmentResponse>('/api/appointments', { method: 'POST', body }),

    confirm: (appointmentId: string) =>
      request<AppointmentResponse>(`/api/appointments/${appointmentId}/confirm`, {
        method: 'POST',
      }),

    reject: (appointmentId: string, reason: string) => {
      const body: RejectAppointmentRequest = { reason };
      return request<AppointmentResponse>(`/api/appointments/${appointmentId}/reject`, {
        method: 'POST',
        body,
      });
    },

    cancel: (appointmentId: string, reason: string) => {
      const body: CancelAppointmentRequest = { reason };
      return request<AppointmentResponse>(`/api/appointments/${appointmentId}/cancel`, {
        method: 'POST',
        body,
      });
    },

    /**
     * Record whether the patient attended.
     *
     * Same story as setAcceptingNewPatients, and worse in its consequences.
     * This sent `{ attended }` while the server read `patientAttended`, so
     * marking a session as ATTENDED silently recorded a NO-SHOW - on a
     * patient's record, in a mental health platform, where a no-show may
     * affect what they are charged. The request returned 200 and the
     * practitioner had no way to tell.
     */
    recordOutcome: (appointmentId: string, patientAttended: boolean) => {
      const body: RecordOutcomeRequest = { patientAttended };
      return request<AppointmentResponse>(`/api/appointments/${appointmentId}/outcome`, {
        method: 'POST',
        body,
      });
    },

    /* The practitioner's own working hours. */
    myAvailabilityRules: () =>
      request<AvailabilityRuleResponse[]>('/api/appointments/availability/mine'),

    setMyAvailabilityRules: (rules: AvailabilityRuleRequest[]) =>
      request<SavedPatternResponse>('/api/appointments/availability/mine', {
        method: 'PUT',
        body: rules,
      }),

    blockTime: (date: string, from?: string, to?: string, note?: string) =>
      request<StatusResponse>(
        `/api/appointments/availability/block${query({ date, from, to, note })}`,
        { method: 'POST' }),

    /* Clinical notes. Read the access-control notes in SECURITY.md before
       touching these: even a SUPER_ADMIN cannot read them, deliberately and
       with no break-glass, and every read is logged. */
    note: (appointmentId: string) =>
      request<ClinicalNoteResponse>(`/api/appointments/${appointmentId}/note`),

    saveNote: (appointmentId: string, body: ClinicalNoteRequest) =>
      request<ClinicalNoteResponse>(`/api/appointments/${appointmentId}/note`, {
        method: 'PUT',
        body,
      }),

    noteAccessLog: (appointmentId: string) =>
      request<NoteAccessLogEntry[]>(
        `/api/appointments/${appointmentId}/note/access-log`),
  },

  /* ---- Exercises ------------------------------------------------------- */
  exercises: {
    list: (kind?: string) =>
      request<ExerciseResponse[]>(`/api/exercises${query({ kind })}`),

    bySlug: (slug: string) => request<ExerciseResponse>(`/api/exercises/${slug}`),

    complete: (exerciseId: string, body: CompleteExerciseRequest) =>
      request<StreakResponse>(`/api/exercises/${exerciseId}/complete`, {
        method: 'POST',
        body,
      }),

    streak: () => request<StreakResponse>('/api/exercises/streak'),

    history: (limit?: number) =>
      request<ExerciseCompletionResponse[]>(`/api/exercises/history${query({ limit })}`),
  },

  /* ---- Assistant chat -------------------------------------------------- */
  chat: {
    thread: () => request<ChatThreadResponse>('/api/chat/thread'),

    send: (body: SendChatMessageRequest) =>
      request<ChatReplyResponse>('/api/chat/messages', { method: 'POST', body }),

    /**
     * Hides the conversation from the user.
     *
     * Deliberately not a delete: the rows stay, because a safety review may
     * need them. The UI says "clear" and never "delete", and PRIVACY.md
     * explains what is kept and for how long.
     */
    clearThread: () => request<void>('/api/chat/thread', { method: 'DELETE' }),
  },

  /* ---- Crisis support -------------------------------------------------- */
  support: {
    /**
     * Helplines, ordered with the user's own country first.
     *
     * Anonymous on purpose, and served from a hardcoded list with no database
     * call, so it still answers when everything else is broken. That is the
     * whole point of this endpoint.
     */
    resources: (country?: string) =>
      request<CrisisResourcesResponse>(`/api/support/resources${query({ country })}`, {
        anonymous: true,
      }),
  },

  /* ---- Media uploads --------------------------------------------------- */
  media: {
    /**
     * Uploads a file.
     *
     * The browser sets the multipart Content-Type itself, including the
     * boundary, which is why this passes `formData` rather than `body`.
     *
     * The server decides the file's type from its leading bytes, not from its
     * name or from the Content-Type this sends. A `.png` full of HTML is
     * refused.
     */
    upload: (file: File, purpose: 'posts' | 'library' | 'avatars' | 'documents') => {
      const formData = new FormData();
      formData.append('file', file);
      return request<MediaAssetResponse>(`/api/media${query({ purpose })}`, {
        method: 'POST',
        formData,
      });
    },

    byId: (assetId: string) => request<MediaAssetResponse>(`/api/media/${assetId}`),

    remove: (assetId: string) =>
      request<void>(`/api/media/${assetId}`, { method: 'DELETE' }),
  },

  /* ---- Content library ------------------------------------------------- */
  content: {
    published: (options: { kind?: MediaKind; tag?: string; page?: number } = {}) =>
      request<ContentLibraryPage>(`/api/content/published${query(options)}`, {
        anonymous: true,
      }),

    byId: (contentItemId: string) =>
      request<ContentItemResponse>(`/api/content/${contentItemId}`),

    /** A member submitting something. Needs a paid plan, and goes to review. */
    submit: (body: CreateContentRequest) =>
      request<ContentItemResponse>('/api/content', { method: 'POST', body }),

    /** Staff publishing official content. Skips review. */
    publishOfficial: (body: CreateContentRequest) =>
      request<ContentItemResponse>('/api/content/official', { method: 'POST', body }),

    mine: () => request<ContentItemResponse[]>('/api/content/mine'),

    favourites: () => request<ContentItemResponse[]>('/api/content/favourites'),

    toggleFavourite: (contentItemId: string) =>
      request<FavouriteToggleResponse>(`/api/content/${contentItemId}/favourite`, {
        method: 'POST',
      }),

    reviewQueue: () => request<ContentItemResponse[]>('/api/content/review-queue'),

    review: (contentItemId: string, body: ReviewContentRequest) =>
      request<ContentItemResponse>(`/api/content/${contentItemId}/review`, {
        method: 'POST',
        body,
      }),

    playlists: () => request<PlaylistResponse[]>('/api/content/playlists'),

    playlist: (playlistId: string) =>
      request<PlaylistResponse>(`/api/content/playlists/${playlistId}`),

    createPlaylist: (body: CreatePlaylistRequest) =>
      request<PlaylistResponse>('/api/content/playlists', { method: 'POST', body }),

    deletePlaylist: (playlistId: string) =>
      request<void>(`/api/content/playlists/${playlistId}`, { method: 'DELETE' }),

    addToPlaylist: (playlistId: string, contentItemId: string) =>
      request<void>(`/api/content/playlists/${playlistId}/items/${contentItemId}`, {
        method: 'POST',
      }),

    removeFromPlaylist: (playlistId: string, contentItemId: string) =>
      request<void>(`/api/content/playlists/${playlistId}/items/${contentItemId}`, {
        method: 'DELETE',
      }),
  },

  /* ---- Billing --------------------------------------------------------- */
  billing: {
    /** Anonymous, so the pricing page works before anybody signs up. */
    plans: () => request<PlanResponse[]>('/api/plans', { anonymous: true }),

    subscription: () => request<SubscriptionResponse>('/api/billing/subscription'),

    /**
     * Starts a checkout and returns the URL to send the browser to.
     *
     * Note what this does NOT do: it does not grant anything. Access comes
     * only from the provider's signed webhook. If the redirect granted access,
     * typing the success URL would be a free subscription.
     */
    startCheckout: (planCode: string) => {
      const body: StartCheckoutRequest = { planCode };
      return request<CheckoutSessionResponse>('/api/billing/checkout', {
        method: 'POST',
        body,
      });
    },

    cancel: () =>
      request<SubscriptionResponse>('/api/billing/cancel', { method: 'POST' }),

    invoices: () => request<InvoiceResponse[]>('/api/billing/invoices'),
  },

  /* ---- Notifications --------------------------------------------------- */
  notifications: {
    list: (page?: number) =>
      request<NotificationPage>(`/api/notifications${query({ page })}`),

    unreadCount: () =>
      request<UnreadCountResponse>('/api/notifications/unread-count'),

    markRead: (notificationId: string) =>
      request<void>(`/api/notifications/${notificationId}/read`, { method: 'POST' }),

    markAllRead: () =>
      request<MarkAllReadResponse>('/api/notifications/read-all', { method: 'POST' }),
  },

  /* ---- Moderation ------------------------------------------------------ */
  /* A user's own preferences. */
  users: {
    settings: () => request<SettingsResponse>('/api/users/me/settings'),

    /*
     * PATCH, not PUT. Omitted fields are left alone, so saving a theme does
     * not wipe a reduced-motion choice the caller never showed the user.
     */
    updateSettings: (body: UpdateSettingsRequest) =>
      request<SettingsResponse>('/api/users/me/settings', {
        method: 'PATCH',
        body,
      }),

    setAvatar: (mediaAssetId: string) => {
      const body: UpdateAvatarRequest = { mediaAssetId };
      return request<CurrentUserResponse>('/api/users/me/avatar', {
        method: 'PUT',
        body,
      });
    },

    removeAvatar: () =>
      request<CurrentUserResponse>('/api/users/me/avatar', {
        method: 'DELETE',
      }),

    deleteAccount: (password: string) => {
      const body: DeleteAccountRequest = { password };
      return request<StatusResponse>('/api/users/me', {
        method: 'DELETE',
        body,
      });
    },
  },

  moderation: {
    queue: () => request<ModerationQueueItem[]>('/api/moderation/queue'),

    stats: () => request<ModerationStatsResponse>('/api/moderation/stats'),

    applyAction: (body: ApplyModerationActionRequest) =>
      request<ModerationActionResponse>('/api/moderation/actions', {
        method: 'POST',
        body,
      }),

    history: (targetType: ModerationTargetType, targetId: string) =>
      request<ModerationActionResponse[]>(
        `/api/moderation/history${query({ targetType, targetId })}`),

    /**
     * The safety queue.
     *
     * Separate from the moderation queue and holds no message text - only
     * that something happened, to whom, and how serious. See
     * SafetyEvent.java for why.
     */
    safetyEvents: () =>
      request<SafetyEventResponse[]>('/api/moderation/safety-events'),

    safetyEventsForUser: (userId: string) =>
      request<SafetyEventResponse[]>(`/api/moderation/safety-events/user/${userId}`),

    reviewSafetyEvent: (eventId: string, body: ReviewSafetyEventRequest) =>
      request<SafetyEventResponse>(`/api/moderation/safety-events/${eventId}/review`, {
        method: 'POST',
        body,
      }),
  },

  /* ---- Admin ----------------------------------------------------------- */
  admin: {
    psychiatristApplications: () =>
      request<ApplicationReviewResponse[]>('/api/admin/psychiatrist-applications'),

    psychiatristApplication: (psychiatristProfileId: string) =>
      request<ApplicationReviewResponse>(
        `/api/admin/psychiatrist-applications/${psychiatristProfileId}`),

    approvePsychiatrist: (psychiatristProfileId: string) =>
      request<PractitionerResponse>(
        `/api/admin/psychiatrist-applications/${psychiatristProfileId}/approve`,
        { method: 'POST' }),

    rejectPsychiatrist: (psychiatristProfileId: string, reason: string) => {
      const body: RejectApplicationRequest = { reason };
      return request<PractitionerResponse>(
        `/api/admin/psychiatrist-applications/${psychiatristProfileId}/reject`,
        { method: 'POST', body });
    },
  },
};

export default api;

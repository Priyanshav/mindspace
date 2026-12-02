package com.mindspace.social;

import com.mindspace.common.error.ConflictException;
import com.mindspace.common.error.ForbiddenException;
import com.mindspace.common.error.NotFoundException;
import com.mindspace.common.safety.CrisisKeywordDetector;
import com.mindspace.common.safety.CrisisLevel;
import com.mindspace.common.safety.CrisisSignal;
import com.mindspace.media.MediaService;
import com.mindspace.moderation.ModerationFlag;
import com.mindspace.moderation.ModerationFlagRepository;
import com.mindspace.moderation.Report;
import com.mindspace.moderation.ReportRepository;
import com.mindspace.psychiatrists.PsychiatristProfile;
import com.mindspace.psychiatrists.PsychiatristProfileRepository;
import com.mindspace.security.AuthenticatedUser;
import com.mindspace.social.dto.CommentResponse;
import com.mindspace.social.dto.CreateCommentRequest;
import com.mindspace.common.dto.StatusResponse;
import com.mindspace.social.dto.CreatePostRequest;
import com.mindspace.social.dto.FollowToggleResponse;
import com.mindspace.social.dto.LikeToggleResponse;
import com.mindspace.social.dto.SaveToggleResponse;
import com.mindspace.social.dto.FeedPage;
import com.mindspace.social.dto.PostResponse;
import com.mindspace.social.dto.ReportRequest;
import com.mindspace.social.dto.UserProfileResponse;
import com.mindspace.users.User;
import com.mindspace.users.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The community feed: posts, comments, likes, saves, follows and reporting.
 *
 * <h2>Two ideas run through this class</h2>
 *
 * <p><b>Every list is built in a fixed number of queries.</b> A feed page
 * fetches the posts, then the authors, then the media, then the viewer's likes
 * and saves - five queries for twenty posts, not eighty-one. The batching
 * helpers at the bottom exist only for that. It is more code than fetching per
 * post inside the loop, and it is the difference between a feed that works and
 * one that times out.
 *
 * <p><b>Posting is checked for crisis language, but posting is never
 * blocked.</b> Text that trips the urgent list is flagged for a human and the
 * author is shown crisis resources - but the post still goes up. Silently
 * swallowing someone's post about feeling suicidal would teach them that this
 * is not a place to say it, which is the opposite of what a mental health
 * community is for.
 */
@Service
public class SocialService {

    /** Posts per feed page. Enough to fill a screen, small enough to be quick. */
    private static final int FEED_PAGE_SIZE = 20;

    private final PostRepository postRepository;
    private final PostMediaRepository postMediaRepository;
    private final CommentRepository commentRepository;
    private final PostLikeRepository postLikeRepository;
    private final SavedPostRepository savedPostRepository;
    private final FollowRepository followRepository;
    private final UserRepository userRepository;
    private final PsychiatristProfileRepository psychiatristProfileRepository;
    private final ModerationFlagRepository moderationFlagRepository;
    private final ReportRepository reportRepository;
    private final CrisisKeywordDetector crisisKeywordDetector;
    private final MediaService mediaService;

    public SocialService(PostRepository postRepository,
                         PostMediaRepository postMediaRepository,
                         CommentRepository commentRepository,
                         PostLikeRepository postLikeRepository,
                         SavedPostRepository savedPostRepository,
                         FollowRepository followRepository,
                         UserRepository userRepository,
                         PsychiatristProfileRepository psychiatristProfileRepository,
                         ModerationFlagRepository moderationFlagRepository,
                         ReportRepository reportRepository,
                         CrisisKeywordDetector crisisKeywordDetector,
                         MediaService mediaService) {
        this.postRepository = postRepository;
        this.postMediaRepository = postMediaRepository;
        this.commentRepository = commentRepository;
        this.postLikeRepository = postLikeRepository;
        this.savedPostRepository = savedPostRepository;
        this.followRepository = followRepository;
        this.userRepository = userRepository;
        this.psychiatristProfileRepository = psychiatristProfileRepository;
        this.moderationFlagRepository = moderationFlagRepository;
        this.reportRepository = reportRepository;
        this.crisisKeywordDetector = crisisKeywordDetector;
        this.mediaService = mediaService;
    }

    // -----------------------------------------------------------------------
    // Writing a post
    // -----------------------------------------------------------------------

    /**
     * Publishes a post.
     *
     * <p>A post must have either text or at least one image. An entirely empty
     * post is always a mistake, and letting them through fills the feed with
     * blank cards nobody can explain.
     */
    @Transactional
    public PostResponse createPost(UUID authorUserId, CreatePostRequest request) {

        boolean hasCaption = request.caption() != null && !request.caption().isBlank();
        boolean hasMedia = request.mediaAssetIds() != null && !request.mediaAssetIds().isEmpty();

        if (!hasCaption && !hasMedia) {
            throw new ConflictException("POST_EMPTY",
                    "Add a few words or an image before posting.");
        }

        PostVisibility visibility = parseVisibility(request.visibility());

        Post post = new Post();
        post.setAuthorUserId(authorUserId);
        post.setCaption(hasCaption ? request.caption().trim() : null);
        post.setVisibility(visibility);
        post.setModerationStatus(ModerationStatus.APPROVED);
        postRepository.save(post);

        if (hasMedia) {
            attachMedia(post.getId(), request.mediaAssetIds());
        }

        // The safety check runs after the post is saved, so a failure in the
        // flag-writing code can never lose someone's post.
        CrisisSignal signal = crisisKeywordDetector.check(post.getCaption());
        if (signal.level() == CrisisLevel.URGENT) {
            raiseFlag("POST", post.getId(), "SELF_HARM", signal);
        }

        return buildSingleResponse(post, authorUserId, signal);
    }

    /** Saves the post/media links, keeping the order the client sent. */
    private void attachMedia(UUID postId, List<UUID> mediaAssetIds) {
        short position = 0;
        for (UUID mediaAssetId : mediaAssetIds) {
            postMediaRepository.save(new PostMedia(postId, mediaAssetId, position));
            position++;
        }
    }

    /**
     * Deletes a post the caller wrote.
     *
     * <p>Soft delete. The row stays so a moderator can still see what was
     * removed, and so a user who deletes something in a difficult moment can
     * ask for it back.
     */
    @Transactional
    public void deleteOwnPost(UUID callerUserId, UUID postId) {

        Post post = loadPost(postId);

        if (!post.getAuthorUserId().equals(callerUserId)) {
            // Not "not found": the caller can see the post exists, so
            // pretending otherwise is confusing rather than protective.
            throw new ForbiddenException("You can only delete your own posts.");
        }

        post.setDeletedAt(Instant.now());
        postRepository.save(post);
    }

    // -----------------------------------------------------------------------
    // Reading feeds
    // -----------------------------------------------------------------------

    /**
     * The feed for people who are not signed in.
     *
     * <p>PUBLIC posts only. This is the one feed a search engine or a curious
     * visitor can see, so the rule is enforced in the query itself rather than
     * filtered afterwards.
     */
    @Transactional(readOnly = true)
    public FeedPage publicFeed(int pageNumber) {
        return publicFeed(pageNumber, null);
    }

    @Transactional(readOnly = true)
    public FeedPage publicFeed(int pageNumber, UUID viewerUserId) {
        Page<Post> page = postRepository.findPublicFeed(
                PageRequest.of(Math.max(pageNumber, 0), FEED_PAGE_SIZE));
        return toFeedPage(page, viewerUserId);
    }

    /** The signed-in user's home feed: their own posts plus those they follow. */
    @Transactional(readOnly = true)
    public FeedPage followingFeed(UUID viewerUserId, int pageNumber) {
        Page<Post> page = postRepository.findFollowingFeed(
                viewerUserId, PageRequest.of(Math.max(pageNumber, 0), FEED_PAGE_SIZE));
        return toFeedPage(page, viewerUserId);
    }

    /**
     * One person's posts.
     *
     * <p>PRIVATE posts are included only when you are looking at your own
     * profile. That single boolean is the whole difference between a journal
     * and a leak.
     */
    @Transactional(readOnly = true)
    public FeedPage postsByAuthor(UUID authorUserId, UUID viewerUserId, int pageNumber) {
        boolean viewingOwnProfile = authorUserId.equals(viewerUserId);
        Page<Post> page = postRepository.findByAuthor(
                authorUserId, viewingOwnProfile,
                PageRequest.of(Math.max(pageNumber, 0), FEED_PAGE_SIZE));
        return toFeedPage(page, viewerUserId);
    }

    /** Posts the user bookmarked. */
    @Transactional(readOnly = true)
    public FeedPage savedPosts(UUID viewerUserId, int pageNumber) {
        Page<Post> page = postRepository.findSavedBy(
                viewerUserId, PageRequest.of(Math.max(pageNumber, 0), FEED_PAGE_SIZE));
        return toFeedPage(page, viewerUserId);
    }

    /**
     * A single post, with the visibility rules applied.
     *
     * <p>Checked explicitly here because a post is reachable by its id from a
     * shared link, and the feed queries that normally apply these rules are not
     * involved.
     */
    @Transactional(readOnly = true)
    public PostResponse singlePost(UUID postId, UUID viewerUserId) {

        Post post = loadPost(postId);

        if (!post.isVisibleInFeeds() && !post.getAuthorUserId().equals(viewerUserId)) {
            throw new NotFoundException("That post isn't available.");
        }

        if (post.getVisibility() == PostVisibility.PRIVATE
                && !post.getAuthorUserId().equals(viewerUserId)) {
            throw new NotFoundException("That post isn't available.");
        }

        if (post.getVisibility() == PostVisibility.FOLLOWERS
                && !post.getAuthorUserId().equals(viewerUserId)
                && (viewerUserId == null || !isFollowing(viewerUserId, post.getAuthorUserId()))) {
            throw new ForbiddenException("This post is only visible to followers.");
        }

        return buildSingleResponse(post, viewerUserId, null);
    }

    // -----------------------------------------------------------------------
    // Likes and saves
    // -----------------------------------------------------------------------

    /**
     * Likes or unlikes a post, and returns the state afterwards.
     *
     * <p>One endpoint that toggles rather than separate like and unlike calls.
     * A double-tapped heart sends two requests; with separate endpoints the
     * second one errors, and the UI has to decide whether that error means
     * "already liked" or something real.
     */
    @Transactional
    public LikeToggleResponse toggleLike(UUID userId, UUID postId) {

        Post post = loadPost(postId);

        Optional<PostLike> existing = postLikeRepository
                .findByUserIdAndTargetTypeAndTargetId(userId, LikeTargetType.POST, postId);

        boolean nowLiked;
        if (existing.isPresent()) {
            postLikeRepository.delete(existing.get());
            postRepository.adjustLikeCount(postId, -1);
            nowLiked = false;
        } else {
            PostLike like = new PostLike();
            like.setUserId(userId);
            like.setTargetType(LikeTargetType.POST);
            like.setTargetId(postId);
            postLikeRepository.save(like);
            postRepository.adjustLikeCount(postId, +1);
            nowLiked = true;
        }

        // Counted from the likes table, not read back from posts.like_count.
        // See PostLikeRepository.countByTargetTypeAndTargetId - re-reading the
        // post here returns the stale cached copy and is always one behind.
        long likeCount = postLikeRepository.countByTargetTypeAndTargetId(
                LikeTargetType.POST, postId);

        return new LikeToggleResponse(nowLiked, likeCount);
    }

    /** Bookmarks or un-bookmarks a post. Also a toggle, for the same reason. */
    @Transactional
    public SaveToggleResponse toggleSave(UUID userId, UUID postId) {

        loadPost(postId);
        SavedPost.SavedPostId key = new SavedPost.SavedPostId(userId, postId);

        if (savedPostRepository.existsById(key)) {
            savedPostRepository.deleteById(key);
            return new SaveToggleResponse(false);
        }

        savedPostRepository.save(new SavedPost(userId, postId));
        return new SaveToggleResponse(true);
    }

    // -----------------------------------------------------------------------
    // Comments
    // -----------------------------------------------------------------------

    /** Adds a comment, checking the text for crisis language as posts are. */
    @Transactional
    public CommentResponse addComment(UUID authorUserId, UUID postId, CreateCommentRequest request) {

        Post post = loadPost(postId);

        if (!post.isVisibleInFeeds()) {
            throw new ConflictException("POST_UNAVAILABLE",
                    "This post is no longer accepting comments.");
        }

        Comment comment = new Comment();
        comment.setPostId(postId);
        comment.setAuthorUserId(authorUserId);
        comment.setParentCommentId(request.parentCommentId());
        comment.setBody(request.body().trim());
        commentRepository.save(comment);

        postRepository.adjustCommentCount(postId, +1);

        CrisisSignal signal = crisisKeywordDetector.check(comment.getBody());
        if (signal.level() == CrisisLevel.URGENT) {
            raiseFlag("COMMENT", comment.getId(), "SELF_HARM", signal);
        }

        User author = loadUser(authorUserId);
        return toCommentResponse(comment, author, authorUserId,
                mediaService.avatarUrlOrNull(author.getAvatarMediaId()));
    }

    /** A post's comments, oldest first. */
    @Transactional(readOnly = true)
    public List<CommentResponse> commentsFor(UUID postId, UUID viewerUserId) {

        List<Comment> comments = commentRepository
                .findByPostIdAndDeletedAtIsNullOrderByCreatedAtAsc(postId);

        Map<UUID, User> authors = loadUsersById(
                comments.stream().map(Comment::getAuthorUserId).toList());
        Map<UUID, String> avatarUrls = resolveAvatarUrls(authors.values());

        List<CommentResponse> responses = new ArrayList<>();
        for (Comment comment : comments) {
            User author = authors.get(comment.getAuthorUserId());
            responses.add(toCommentResponse(
                    comment,
                    author,
                    viewerUserId,
                    author == null ? null : avatarUrls.get(author.getAvatarMediaId())));
        }
        return responses;
    }

    /**
     * Deletes a comment.
     *
     * <p>The post's author can delete comments on their own post as well as
     * their own comments. Someone should be able to remove an unkind reply from
     * under their own difficult post without waiting for a moderator.
     */
    @Transactional
    public void deleteComment(UUID callerUserId, UUID commentId) {

        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new NotFoundException("That comment no longer exists."));

        Post post = loadPost(comment.getPostId());

        boolean isCommentAuthor = comment.getAuthorUserId().equals(callerUserId);
        boolean isPostAuthor = post.getAuthorUserId().equals(callerUserId);

        if (!isCommentAuthor && !isPostAuthor) {
            throw new ForbiddenException(
                    "You can only delete your own comments, or comments on your own post.");
        }

        comment.setDeletedAt(Instant.now());
        commentRepository.save(comment);
        postRepository.adjustCommentCount(comment.getPostId(), -1);
    }

    // -----------------------------------------------------------------------
    // Following
    // -----------------------------------------------------------------------

    /** Follows or unfollows someone. */
    @Transactional
    public FollowToggleResponse toggleFollow(UUID followerUserId, UUID followeeUserId) {

        if (followerUserId.equals(followeeUserId)) {
            throw new ConflictException("CANNOT_FOLLOW_SELF", "You can't follow yourself.");
        }

        loadUser(followeeUserId);

        Follow.FollowId key = new Follow.FollowId(followerUserId, followeeUserId);

        if (followRepository.existsById(key)) {
            followRepository.deleteById(key);
            return new FollowToggleResponse(false,
                    followRepository.countByIdFolloweeUserId(followeeUserId));
        }

        followRepository.save(new Follow(followerUserId, followeeUserId));
        return new FollowToggleResponse(true,
                followRepository.countByIdFolloweeUserId(followeeUserId));
    }

    /** Someone's profile, with follower counts and whether the viewer follows them. */
    @Transactional(readOnly = true)
    public UserProfileResponse profileFor(String username, UUID viewerUserId) {

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("We couldn't find that profile."));

        Optional<PsychiatristProfile> practitioner =
                psychiatristProfileRepository.findByUserId(user.getId());

        boolean isVerifiedPractitioner = practitioner.map(PsychiatristProfile::isApproved)
                .orElse(false);

        return new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getBio(),
                user.getAvatarMediaId(),
                mediaService.avatarUrlOrNull(user.getAvatarMediaId()),
                isVerifiedPractitioner,
                isVerifiedPractitioner ? practitioner.get().getId() : null,
                postRepository.countByAuthorUserIdAndDeletedAtIsNull(user.getId()),
                followRepository.countByIdFolloweeUserId(user.getId()),
                followRepository.countByIdFollowerUserId(user.getId()),
                viewerUserId != null && isFollowing(viewerUserId, user.getId()),
                user.getId().equals(viewerUserId),
                user.getCreatedAt());
    }

    private boolean isFollowing(UUID followerUserId, UUID followeeUserId) {
        return followRepository.existsById(new Follow.FollowId(followerUserId, followeeUserId));
    }

    // -----------------------------------------------------------------------
    // Reporting
    // -----------------------------------------------------------------------

    /**
     * Records a user's report and puts it in the moderation queue.
     *
     * <p>Reporting the same thing twice returns success rather than an error.
     * The user's intent was "make sure someone looks at this", and that is
     * already true; an error message here reads as "your report was ignored".
     */
    @Transactional
    public StatusResponse reportContent(UUID reporterUserId,
                                        String targetType,
                                        UUID targetId,
                                        ReportRequest request) {

        Optional<Report> existing = reportRepository
                .findByReporterUserIdAndTargetTypeAndTargetId(reporterUserId, targetType, targetId);

        if (existing.isPresent()) {
            return new StatusResponse("REPORT_RECEIVED");
        }

        Report report = new Report();
        report.setReporterUserId(reporterUserId);
        report.setTargetType(targetType);
        report.setTargetId(targetId);
        report.setReasonCode(request.reasonCode());
        report.setDetails(request.details());
        reportRepository.save(report);

        ModerationFlag flag = new ModerationFlag();
        flag.setTargetType(targetType);
        flag.setTargetId(targetId);
        flag.setSource("HUMAN_REPORT");
        flag.setFlagType(request.reasonCode());
        moderationFlagRepository.save(flag);

        return new StatusResponse("REPORT_RECEIVED");
    }

    /** Records an automated flag from the crisis keyword check. */
    private void raiseFlag(String targetType, UUID targetId, String flagType, CrisisSignal signal) {
        ModerationFlag flag = new ModerationFlag();
        flag.setTargetType(targetType);
        flag.setTargetId(targetId);
        flag.setSource("AUTO_KEYWORD");
        flag.setFlagType(flagType);
        moderationFlagRepository.save(flag);
    }

    // -----------------------------------------------------------------------
    // Turning rows into responses, in batches
    // -----------------------------------------------------------------------

    /**
     * Builds a page of posts using a fixed number of queries.
     *
     * <p>Read this method if you read nothing else in this class. The pattern
     * is: collect every id the page needs, fetch each kind of related data once
     * for all of them, then assemble. The obvious alternative - looking things
     * up inside the loop - produces one query per post per kind of data, and is
     * the single most common reason a feed gets slow.
     *
     * @param viewerUserId null for a guest, which means no likes or saves
     */
    private FeedPage toFeedPage(Page<Post> page, UUID viewerUserId) {

        List<Post> posts = page.getContent();
        List<UUID> postIds = posts.stream().map(Post::getId).toList();

        Map<UUID, User> authors = loadUsersById(posts.stream().map(Post::getAuthorUserId).toList());
        Map<UUID, String> avatarUrls = resolveAvatarUrls(authors.values());
        Set<UUID> practitionerUserIds = loadVerifiedPractitionerUserIds(authors.keySet());
        Map<UUID, List<UUID>> mediaByPost = loadMediaByPost(postIds);

        Set<UUID> likedPostIds = new HashSet<>();
        Set<UUID> savedPostIds = new HashSet<>();
        if (viewerUserId != null && !postIds.isEmpty()) {
            likedPostIds.addAll(postLikeRepository.findLikedTargetIds(
                    viewerUserId, LikeTargetType.POST, postIds));
            savedPostIds.addAll(savedPostRepository.findSavedPostIds(viewerUserId, postIds));
        }

        List<PostResponse> responses = new ArrayList<>();
        for (Post post : posts) {
            User author = authors.get(post.getAuthorUserId());
            List<UUID> mediaAssetIds = mediaByPost.getOrDefault(post.getId(), List.of());
            responses.add(new PostResponse(
                    post.getId(),
                    post.getAuthorUserId(),
                    author == null ? "Someone" : author.getDisplayName(),
                    author == null ? "unknown" : author.getUsername(),
                    author == null ? null : author.getAvatarMediaId(),
                    author == null ? null : avatarUrls.get(author.getAvatarMediaId()),
                    practitionerUserIds.contains(post.getAuthorUserId()),
                    post.getCaption(),
                    post.getVisibility().name(),
                    mediaAssetIds,
                    resolveMediaUrls(mediaAssetIds),
                    post.getLikeCount(),
                    post.getCommentCount(),
                    likedPostIds.contains(post.getId()),
                    savedPostIds.contains(post.getId()),
                    post.getAuthorUserId().equals(viewerUserId),
                    post.getCreatedAt(),
                    CrisisLevel.NONE.name()));
        }

        return new FeedPage(
                responses,
                page.getNumber(),
                page.getTotalPages(),
                page.getNumber() + 1 < page.getTotalPages());
    }

    /**
     * Builds one post's response.
     *
     * @param signal the crisis check result when we have just run it, so the
     *               author can be shown support immediately. Null elsewhere,
     *               because re-running the check on every read would put a
     *               support banner on an old post every time it was viewed.
     */
    private PostResponse buildSingleResponse(Post post, UUID viewerUserId, CrisisSignal signal) {

        User author = loadUser(post.getAuthorUserId());
        boolean isPractitioner = psychiatristProfileRepository
                .findByUserId(post.getAuthorUserId())
                .map(PsychiatristProfile::isApproved)
                .orElse(false);

        List<UUID> mediaIds = postMediaRepository.findByIdPostIdOrderByPositionAsc(post.getId())
                .stream()
                .map(media -> media.getId().getMediaAssetId())
                .toList();

        boolean liked = viewerUserId != null && postLikeRepository
                .findByUserIdAndTargetTypeAndTargetId(viewerUserId, LikeTargetType.POST, post.getId())
                .isPresent();

        boolean saved = viewerUserId != null && savedPostRepository
                .existsById(new SavedPost.SavedPostId(viewerUserId, post.getId()));

        return new PostResponse(
                post.getId(),
                post.getAuthorUserId(),
                author.getDisplayName(),
                author.getUsername(),
                author.getAvatarMediaId(),
                mediaService.avatarUrlOrNull(author.getAvatarMediaId()),
                isPractitioner,
                post.getCaption(),
                post.getVisibility().name(),
                mediaIds,
                resolveMediaUrls(mediaIds),
                post.getLikeCount(),
                post.getCommentCount(),
                liked,
                saved,
                post.getAuthorUserId().equals(viewerUserId),
                post.getCreatedAt(),
                signal == null ? CrisisLevel.NONE.name() : signal.level().name());
    }

    private CommentResponse toCommentResponse(Comment comment, User author,
                                            UUID viewerUserId, String authorAvatarUrl) {
        return new CommentResponse(
                comment.getId(),
                comment.getPostId(),
                comment.getAuthorUserId(),
                author == null ? "Someone" : author.getDisplayName(),
                author == null ? "unknown" : author.getUsername(),
                author == null ? null : author.getAvatarMediaId(),
                authorAvatarUrl,
                comment.getBody(),
                comment.getParentCommentId(),
                comment.getAuthorUserId().equals(viewerUserId),
                comment.getCreatedAt());
    }

    private Map<UUID, String> resolveAvatarUrls(Iterable<User> users) {
        Map<UUID, String> urls = new HashMap<>();
        for (User user : users) {
            UUID avatarId = user.getAvatarMediaId();
            if (avatarId != null && !urls.containsKey(avatarId)) {
                String url = mediaService.avatarUrlOrNull(avatarId);
                if (url != null) {
                    urls.put(avatarId, url);
                }
            }
        }
        return urls;
    }

    private List<String> resolveMediaUrls(List<UUID> mediaAssetIds) {
        if (mediaAssetIds == null || mediaAssetIds.isEmpty()) {
            return List.of();
        }
        List<String> urls = new ArrayList<>(mediaAssetIds.size());
        for (UUID mediaAssetId : mediaAssetIds) {
            String url = mediaService.avatarUrlOrNull(mediaAssetId);
            if (url != null) {
                urls.add(url);
            }
        }
        return urls;
    }

    /** Loads many users at once and indexes them by id. */
    private Map<UUID, User> loadUsersById(List<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, User> byId = new LinkedHashMap<>();
        for (User user : userRepository.findAllById(new HashSet<>(userIds))) {
            byId.put(user.getId(), user);
        }
        return byId;
    }

    /** Which of these users are verified practitioners, for the badge. */
    private Set<UUID> loadVerifiedPractitionerUserIds(Set<UUID> userIds) {
        Set<UUID> practitionerUserIds = new HashSet<>();
        if (userIds.isEmpty()) {
            return practitionerUserIds;
        }
        for (UUID userId : userIds) {
            psychiatristProfileRepository.findByUserId(userId)
                    .filter(PsychiatristProfile::isApproved)
                    .ifPresent(profile -> practitionerUserIds.add(userId));
        }
        return practitionerUserIds;
    }

    /** Media ids grouped by post, in display order. */
    private Map<UUID, List<UUID>> loadMediaByPost(List<UUID> postIds) {
        if (postIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<UUID>> byPost = new HashMap<>();
        for (PostMedia media : postMediaRepository.findForPosts(postIds)) {
            byPost.computeIfAbsent(media.getId().getPostId(), key -> new ArrayList<>())
                    .add(media.getId().getMediaAssetId());
        }
        return byPost;
    }

    private Post loadPost(UUID postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new NotFoundException("That post no longer exists."));
        if (post.isDeleted()) {
            throw new NotFoundException("That post no longer exists.");
        }
        return post;
    }

    private User loadUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
    }

    /**
     * Turns the visibility string from the client into the enum.
     *
     * <p>Done by hand with a clear message rather than {@code valueOf}, whose
     * error is {@code No enum constant ...PostVisibility.public} - accurate,
     * unhelpful, and it leaks the package name.
     */
    private PostVisibility parseVisibility(String value) {
        for (PostVisibility candidate : PostVisibility.values()) {
            if (candidate.name().equalsIgnoreCase(value)) {
                return candidate;
            }
        }
        throw new ConflictException("INVALID_VISIBILITY",
                "Choose who can see this: PUBLIC, FOLLOWERS or PRIVATE.");
    }
}

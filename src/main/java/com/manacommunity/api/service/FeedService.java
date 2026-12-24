package com.manacommunity.api.service;

import com.manacommunity.common.enums.*;
import com.manacommunity.common.model.Community;
import com.manacommunity.common.model.Role;
import com.manacommunity.common.user.model.AppUser;

import com.manacommunity.api.dto.*;
import com.manacommunity.api.exception.InvalidInputException;
import com.manacommunity.common.exception.ResourceNotFoundException;
import com.manacommunity.common.exception.UnauthorizedActionException;
import com.manacommunity.api.model.*;
import com.manacommunity.api.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class FeedService {

    private final PostRepository postRepository;
    private final PostLikeRepository postLikeRepository;
    private final PostCommentRepository postCommentRepository;
    private final PostPollVoteRepository pollVoteRepository;
    private final PostReactionRepository postReactionRepository;
    private final PostBookmarkRepository postBookmarkRepository;
    private final PostMediaRepository postMediaRepository;
    private final PostHashtagRepository postHashtagRepository;
    private final HashtagRepository hashtagRepository;
    private final CommunityLeaderRepository communityLeaderRepository;
    private final ModerationService moderationService;

    private static final Pattern HASHTAG_PATTERN = Pattern.compile("#(\\w+)");

    @Transactional(readOnly = true)
    public Page<PostResponse> getFeed(AppUser currentUser, String type, int page, int size) {
        if (currentUser.getCommunity() == null) {
            throw new InvalidInputException("User is not associated with any community.");
        }
        Pageable pageable = PageRequest.of(page, size);
        Page<Post> posts;
        Long communityId = currentUser.getCommunity().getId();

        if (type == null || type.trim().isEmpty() || "ALL".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndDeletedFalseOrderByPinnedDescCreatedAtDesc(communityId, pageable);
        } else if ("OFFICIAL".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndOfficialTrueAndDeletedFalseOrderByCreatedAtDesc(communityId, pageable);
        } else if ("BOOKMARKED".equalsIgnoreCase(type)) {
            posts = postRepository.findBookmarkedByUser(currentUser.getId(), pageable);
        } else if ("NOTICES".equalsIgnoreCase(type) || "ANNOUNCEMENTS".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndPostTypeInAndDeletedFalseOrderByPinnedDescCreatedAtDesc(
                    communityId,
                    List.of(PostType.ANNOUNCEMENT, PostType.EMERGENCY, PostType.MAINTENANCE, PostType.COMMITTEE_NOTICE, PostType.COMMUNITY_NEWS),
                    pageable);
        } else if ("SPORTS_EVENTS".equalsIgnoreCase(type) || "ACTIVITIES".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndPostTypeInAndDeletedFalseOrderByPinnedDescCreatedAtDesc(
                    communityId,
                    List.of(PostType.SPORTS, PostType.EVENT),
                    pageable);
        } else if ("QA_RECOMMENDATIONS".equalsIgnoreCase(type) || "COMMUNITY_HELP".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndPostTypeInAndDeletedFalseOrderByPinnedDescCreatedAtDesc(
                    communityId,
                    List.of(PostType.QUESTION, PostType.RECOMMENDATION, PostType.LOST_FOUND),
                    pageable);
        } else if ("MARKETPLACE_FEED".equalsIgnoreCase(type) || "COMMERCE".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndPostTypeInAndDeletedFalseOrderByPinnedDescCreatedAtDesc(
                    communityId,
                    List.of(PostType.MARKETPLACE, PostType.CLASSIFIED, PostType.FOOD, PostType.VENDOR_PROMOTION, PostType.PROPERTY),
                    pageable);
        } else if ("ACHIEVEMENTS".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndPostTypeInAndDeletedFalseOrderByPinnedDescCreatedAtDesc(
                    communityId,
                    List.of(PostType.ACHIEVEMENT, PostType.APPRECIATION),
                    pageable);
        } else if ("POLLS".equalsIgnoreCase(type) || "POLL".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndPostTypeAndDeletedFalseOrderByCreatedAtDesc(communityId, PostType.POLL, pageable);
        } else if ("COMMUNITY".equalsIgnoreCase(type) || "DISCUSSIONS".equalsIgnoreCase(type) || "POST".equalsIgnoreCase(type)) {
            posts = postRepository.findByCommunityIdAndPostTypeAndDeletedFalseOrderByCreatedAtDesc(communityId, PostType.GENERAL, pageable);
        } else {
            try {
                PostType postType = PostType.valueOf(type.toUpperCase());
                posts = postRepository.findByCommunityIdAndPostTypeAndDeletedFalseOrderByCreatedAtDesc(communityId, postType, pageable);
            } catch (IllegalArgumentException e) {
                posts = postRepository.findByCommunityIdAndDeletedFalseOrderByPinnedDescCreatedAtDesc(communityId, pageable);
            }
        }
        return posts.map(post -> toPostResponse(post, currentUser.getId()));
    }

    @Transactional
    public PostResponse getPostById(AppUser currentUser, Long postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));
        if (post.isDeleted()) {
            throw new ResourceNotFoundException("Post", postId);
        }
        post.setViewsCount(post.getViewsCount() + 1);
        postRepository.save(post);
        return toPostResponse(post, currentUser.getId());
    }

    @Transactional(readOnly = true)
    public Page<PostResponse> getGroupFeed(AppUser currentUser, Long groupId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Post> posts = postRepository.findByGroupIdAndDeletedFalseOrderByPinnedDescCreatedAtDesc(groupId, pageable);
        return posts.map(post -> toPostResponse(post, currentUser.getId()));
    }

    @Transactional(readOnly = true)
    public Page<PostResponse> getInterCommunityFeed(AppUser currentUser, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Post> posts = postRepository.findByVisibilityAndDeletedFalseOrderByPinnedDescCreatedAtDesc(
                PostVisibility.PUBLIC, pageable);
        return posts.map(post -> toPostResponse(post, currentUser.getId()));
    }

    @Transactional
    public PostResponse createPost(AppUser currentUser, PostRequest request) {
        if (currentUser.getCommunity() == null) {
            throw new InvalidInputException("User is not associated with any community.");
        }
        boolean isOfficial = isAdminRole(currentUser.getRole());
        PostType type = request.type() != null ? request.type() : PostType.GENERAL;
        PostVisibility visibility = request.visibility() != null ? request.visibility() : PostVisibility.COMMUNITY;
        PostPriority priority = request.priority() != null ? request.priority() : PostPriority.NORMAL;

        if (type == PostType.EMERGENCY) {
            priority = PostPriority.EMERGENCY;
        }

        String initialImageUrl = request.imageUrl();
        if (initialImageUrl == null && request.mediaUrls() != null && !request.mediaUrls().isEmpty()) {
            initialImageUrl = request.mediaUrls().get(0);
        }

        String modStatus = moderationService.evaluateContent(request.content(), request.title());

        Post.PostBuilder builder = Post.builder()
                .user(currentUser)
                .community(currentUser.getCommunity())
                .content(request.content())
                .title(request.title())
                .imageUrl(initialImageUrl)
                .official(isOfficial)
                .postType(type)
                .visibility(visibility)
                .priority(priority)
                .price(request.price())
                .location(request.location())
                .pollQuestion(request.pollQuestion())
                .pollOptions(request.pollOptions())
                .pollEndDate(request.pollEndDate())
                .pollAnonymous(request.pollAnonymous() != null && request.pollAnonymous())
                .hashtags(request.hashtags())
                .mentions(request.mentions())
                .linkUrl(request.linkUrl())
                .linkTitle(request.linkTitle())
                .linkDescription(request.linkDescription())
                .linkImage(request.linkImage())
                .eventDate(request.eventDate())
                .eventEndDate(request.eventEndDate())
                .eventVenue(request.eventVenue())
                .category(request.category())
                .status(request.status())
                .rating(request.rating())
                .metadata(request.metadata())
                .moderationStatus(modStatus);

        if (request.groupId() != null) {
            builder.group(CommunityGroup.builder().id(request.groupId()).build());
        }

        Post post = builder.build();
        Post savedPost = postRepository.save(post);

        // Process mediaAttachments
        int order = 0;
        if (request.mediaAttachments() != null && !request.mediaAttachments().isEmpty()) {
            for (PostRequest.MediaAttachment ma : request.mediaAttachments()) {
                PostMedia media = PostMedia.builder()
                        .post(savedPost)
                        .mediaUrl(ma.mediaUrl())
                        .mediaType(ma.mediaType() != null ? ma.mediaType() : "IMAGE")
                        .thumbnailUrl(ma.thumbnailUrl())
                        .altText(ma.altText())
                        .sortOrder(ma.sortOrder() != null ? ma.sortOrder() : order++)
                        .build();
                postMediaRepository.save(media);
                if (savedPost.getMedia() != null) {
                    savedPost.getMedia().add(media);
                }
            }
        }

        // Process simple mediaUrls array
        if (request.mediaUrls() != null && !request.mediaUrls().isEmpty()) {
            for (String url : request.mediaUrls()) {
                if (url != null && !url.isBlank()) {
                    PostMedia media = PostMedia.builder()
                            .post(savedPost)
                            .mediaUrl(url.trim())
                            .mediaType("IMAGE")
                            .sortOrder(order++)
                            .build();
                    postMediaRepository.save(media);
                    if (savedPost.getMedia() != null) {
                        savedPost.getMedia().add(media);
                    }
                }
            }
        }

        processHashtags(savedPost);

        return toPostResponse(savedPost, currentUser.getId());
    }

    @Transactional
    public PostResponse addMediaToPost(AppUser currentUser, Long postId, String mediaUrl, String mediaType, String altText) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));
        if (!post.getUser().getId().equals(currentUser.getId()) && !isAdminRole(currentUser.getRole())) {
            throw new UnauthorizedActionException("modify post " + postId);
        }
        List<PostMedia> existing = postMediaRepository.findByPostIdOrderBySortOrderAsc(postId);
        PostMedia media = PostMedia.builder()
                .post(post)
                .mediaUrl(mediaUrl)
                .mediaType(mediaType != null ? mediaType : "IMAGE")
                .altText(altText)
                .sortOrder(existing.size())
                .build();
        postMediaRepository.save(media);
        if (post.getMedia() != null) {
            post.getMedia().add(media);
        }

        if (post.getImageUrl() == null || post.getImageUrl().isBlank()) {
            post.setImageUrl(mediaUrl);
            postRepository.save(post);
        }
        return toPostResponse(post, currentUser.getId());
    }

    @Transactional
    public void deletePost(AppUser currentUser, Long postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        boolean isAdmin = isAdminRole(currentUser.getRole());
        if (!post.getUser().getId().equals(currentUser.getId()) && !isAdmin) {
            throw new UnauthorizedActionException("delete post " + postId);
        }
        post.setDeleted(true);
        post.setDeletedAt(LocalDateTime.now());
        postRepository.save(post);
    }

    @Transactional
    public PostResponse pinPost(AppUser currentUser, Long postId) {
        if (!isAdminRole(currentUser.getRole())) {
            throw new UnauthorizedActionException("pin post " + postId);
        }
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));
        post.setPinned(!post.isPinned());
        postRepository.save(post);
        return toPostResponse(post, currentUser.getId());
    }

    @Transactional
    public LikeToggleResponse toggleLike(AppUser currentUser, Long postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        Optional<PostLike> existingLike = postLikeRepository.findByPostIdAndUserId(postId, currentUser.getId());
        boolean liked;
        if (existingLike.isPresent()) {
            postLikeRepository.delete(existingLike.get());
            post.setLikesCount(Math.max(0, post.getLikesCount() - 1));
            liked = false;
        } else {
            PostLike newLike = PostLike.builder()
                    .post(post)
                    .user(currentUser)
                    .build();
            postLikeRepository.save(newLike);
            post.setLikesCount(post.getLikesCount() + 1);
            liked = true;
        }
        postRepository.save(post);
        return new LikeToggleResponse(post.getLikesCount(), liked);
    }

    @Transactional
    public ReactionResponse toggleReaction(AppUser currentUser, Long postId, ReactionType reactionType) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        Optional<PostReaction> existing = postReactionRepository.findByPostIdAndUserId(postId, currentUser.getId());
        ReactionType activeType = null;

        if (existing.isPresent()) {
            PostReaction r = existing.get();
            if (r.getReactionType() == reactionType) {
                postReactionRepository.delete(r);
            } else {
                r.setReactionType(reactionType);
                postReactionRepository.save(r);
                activeType = reactionType;
            }
        } else {
            PostReaction nr = PostReaction.builder()
                    .post(post)
                    .user(currentUser)
                    .reactionType(reactionType)
                    .build();
            postReactionRepository.save(nr);
            activeType = reactionType;
        }

        Map<String, Long> counts = getReactionCounts(postId);
        int totalReactions = counts.values().stream().mapToInt(Long::intValue).sum();
        return new ReactionResponse(totalReactions, counts, activeType);
    }

    @Transactional
    public PostResponse toggleBookmark(AppUser currentUser, Long postId) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        Optional<PostBookmark> existing = postBookmarkRepository.findByPostIdAndUserId(postId, currentUser.getId());
        if (existing.isPresent()) {
            postBookmarkRepository.delete(existing.get());
            post.setBookmarksCount(Math.max(0, post.getBookmarksCount() - 1));
        } else {
            PostBookmark bm = PostBookmark.builder()
                    .post(post)
                    .user(currentUser)
                    .build();
            postBookmarkRepository.save(bm);
            post.setBookmarksCount(post.getBookmarksCount() + 1);
        }
        postRepository.save(post);
        return toPostResponse(post, currentUser.getId());
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> getComments(Long postId) {
        List<PostComment> rootComments = postCommentRepository.findRootCommentsByPostId(postId);
        List<PostComment> allComments = postCommentRepository.findAllByPostId(postId);

        Map<Long, List<PostComment>> repliesMap = new HashMap<>();
        for (PostComment c : allComments) {
            if (c.getParent() != null) {
                repliesMap.computeIfAbsent(c.getParent().getId(), k -> new ArrayList<>()).add(c);
            }
        }

        return rootComments.stream()
                .map(c -> toCommentResponseWithReplies(c, repliesMap))
                .toList();
    }

    @Transactional
    public CommentResponse addComment(AppUser currentUser, Long postId, CommentRequest request) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        PostComment.PostCommentBuilder builder = PostComment.builder()
                .post(post)
                .user(currentUser)
                .content(request.content());

        if (request.parentId() != null) {
            PostComment parent = postCommentRepository.findById(request.parentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent Comment", request.parentId()));
            builder.parent(parent);
            parent.setRepliesCount(parent.getRepliesCount() + 1);
            postCommentRepository.save(parent);
        }

        PostComment comment = builder.build();
        PostComment saved = postCommentRepository.save(comment);

        post.setCommentsCount(post.getCommentsCount() + 1);
        postRepository.save(post);

        return toCommentResponse(saved);
    }

    @Transactional
    public void deleteComment(AppUser currentUser, Long commentId) {
        PostComment comment = postCommentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", commentId));

        boolean isAdmin = isAdminRole(currentUser.getRole());
        if (!comment.getUser().getId().equals(currentUser.getId()) && !isAdmin) {
            throw new UnauthorizedActionException("delete comment " + commentId);
        }

        Post post = comment.getPost();
        post.setCommentsCount(Math.max(0, post.getCommentsCount() - 1));
        postRepository.save(post);

        if (comment.getParent() != null) {
            PostComment parent = comment.getParent();
            parent.setRepliesCount(Math.max(0, parent.getRepliesCount() - 1));
            postCommentRepository.save(parent);
        }

        postCommentRepository.delete(comment);
    }

    @Transactional
    public CommentResponse pinComment(AppUser currentUser, Long commentId) {
        PostComment comment = postCommentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", commentId));

        if (!comment.getPost().getUser().getId().equals(currentUser.getId()) && !isAdminRole(currentUser.getRole())) {
            throw new UnauthorizedActionException("pin comment on post " + comment.getPost().getId());
        }

        comment.setPinned(!comment.isPinned());
        postCommentRepository.save(comment);
        return toCommentResponse(comment);
    }

    @Transactional
    public CommentResponse markAcceptedAnswer(AppUser currentUser, Long commentId) {
        PostComment comment = postCommentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", commentId));

        if (!comment.getPost().getUser().getId().equals(currentUser.getId())) {
            throw new UnauthorizedActionException("mark accepted answer on post " + comment.getPost().getId());
        }

        comment.setAcceptedAnswer(!comment.isAcceptedAnswer());
        postCommentRepository.save(comment);
        return toCommentResponse(comment);
    }

    @Transactional
    public PostResponse voteOnPoll(AppUser currentUser, Long postId, String option) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        if (post.getPostType() != PostType.POLL) {
            throw new InvalidInputException("Post is not a poll.");
        }

        if (post.getPollEndDate() != null && post.getPollEndDate().isBefore(LocalDateTime.now())) {
            throw new InvalidInputException("Poll has ended.");
        }

        Optional<PollVote> existing = pollVoteRepository.findByPostIdAndUserId(postId, currentUser.getId());
        if (existing.isPresent()) {
            PollVote pv = existing.get();
            pv.setSelectedOption(option);
            pollVoteRepository.save(pv);
        } else {
            PollVote pv = PollVote.builder()
                    .post(post)
                    .user(currentUser)
                    .selectedOption(option)
                    .build();
            pollVoteRepository.save(pv);
        }

        return toPostResponse(post, currentUser.getId());
    }

    @Transactional(readOnly = true)
    public Page<PostResponse> searchPosts(AppUser currentUser, String query, int page, int size) {
        if (currentUser.getCommunity() == null) {
            throw new InvalidInputException("User is not associated with any community.");
        }
        Pageable pageable = PageRequest.of(page, size);
        Page<Post> posts = postRepository.searchPosts(currentUser.getCommunity().getId(), query, pageable);
        return posts.map(post -> toPostResponse(post, currentUser.getId()));
    }

    @Transactional(readOnly = true)
    public Page<PostResponse> getBookmarkedPosts(AppUser currentUser, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Post> posts = postRepository.findBookmarkedByUser(currentUser.getId(), pageable);
        return posts.map(post -> toPostResponse(post, currentUser.getId()));
    }

    private void processHashtags(Post post) {
        String text = (post.getContent() != null ? post.getContent() : "") + " " +
                      (post.getTitle() != null ? post.getTitle() : "");
        Matcher m = HASHTAG_PATTERN.matcher(text);
        Set<String> foundTags = new HashSet<>();
        while (m.find()) {
            foundTags.add(m.group(1).toLowerCase());
        }

        StringBuilder hashtagStr = new StringBuilder();
        for (String tag : foundTags) {
            Hashtag hashtag = hashtagRepository.findByNameAndCommunityId(tag, post.getCommunity().getId())
                    .orElseGet(() -> {
                        Hashtag nh = Hashtag.builder()
                                .name(tag)
                                .community(post.getCommunity())
                                .postCount(0)
                                .build();
                        return hashtagRepository.save(nh);
                    });
            hashtag.setPostCount(hashtag.getPostCount() + 1);
            hashtagRepository.save(hashtag);

            PostHashtag ph = PostHashtag.builder()
                    .post(post)
                    .hashtag(hashtag)
                    .build();
            postHashtagRepository.save(ph);

            if (!hashtagStr.isEmpty()) hashtagStr.append(",");
            hashtagStr.append(tag);
        }

        post.setHashtags(hashtagStr.toString());
        postRepository.save(post);
    }

    private Map<String, Long> getReactionCounts(Long postId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        List<Object[]> results = postReactionRepository.countReactionsByType(postId);
        for (Object[] row : results) {
            ReactionType rt = (ReactionType) row[0];
            Long count = (Long) row[1];
            counts.put(rt.name(), count);
        }
        return counts;
    }

    private PostResponse toPostResponse(Post post, Long currentUserId) {
        AppUser author = post.getUser();
        String initials = getInitials(author.getFullName());
        boolean liked = postLikeRepository.existsByPostIdAndUserId(post.getId(), currentUserId);
        boolean bookmarked = postBookmarkRepository.existsByPostIdAndUserId(post.getId(), currentUserId);

        Map<String, Long> reactionCounts = getReactionCounts(post.getId());
        Optional<ReactionType> userReaction = postReactionRepository.findReactionTypeByPostIdAndUserId(post.getId(), currentUserId);

        List<String> optionsList = null;
        Map<String, Long> pollVotes = null;
        String userVotedOption = null;

        if (post.getPostType() == PostType.POLL) {
            if (post.getPollOptions() != null) {
                optionsList = Arrays.stream(post.getPollOptions().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
            }

            pollVotes = new HashMap<>();
            if (optionsList != null) {
                for (String opt : optionsList) {
                    pollVotes.put(opt, 0L);
                }
            }

            List<Object[]> aggregatedVotes = pollVoteRepository.countVotesGroupByOption(post.getId());
            for (Object[] row : aggregatedVotes) {
                String opt = (String) row[0];
                Long count = (Long) row[1];
                pollVotes.put(opt, count);
            }

            Optional<PollVote> userVote = pollVoteRepository.findByPostIdAndUserId(post.getId(), currentUserId);
            if (userVote.isPresent()) {
                userVotedOption = userVote.get().getSelectedOption();
            }
        }

        List<PostMedia> mediaList = postMediaRepository != null ? postMediaRepository.findByPostIdOrderBySortOrderAsc(post.getId()) : null;
        if ((mediaList == null || mediaList.isEmpty()) && post.getMedia() != null && !post.getMedia().isEmpty()) {
            mediaList = post.getMedia();
        } else if (mediaList == null) {
            mediaList = Collections.emptyList();
        }
        List<PostResponse.MediaResponse> mediaResponses = mediaList.stream()
                .map(m -> new PostResponse.MediaResponse(m.getId(), m.getMediaUrl(), m.getMediaType(),
                        m.getThumbnailUrl(), m.getAltText(), m.getSortOrder()))
                .toList();

        List<String> mediaUrls = new ArrayList<>(mediaList.stream().map(PostMedia::getMediaUrl).toList());
        if (mediaUrls.isEmpty() && post.getImageUrl() != null && !post.getImageUrl().isBlank()) {
            mediaUrls.add(post.getImageUrl());
        }

        PostResponse.GroupSummary groupSummary = null;
        if (post.getGroup() != null) {
            CommunityGroup g = post.getGroup();
            groupSummary = new PostResponse.GroupSummary(g.getId(), g.getName(), g.getSlug(), g.getIconUrl(), g.getGroupType());
        }

        String authorFlat = author.getFlatNo();
        if (authorFlat != null && author.getBlock() != null && !authorFlat.contains(author.getBlock())) {
            authorFlat = author.getBlock() + "-" + authorFlat;
        }
        Long communityId = post.getCommunity() != null ? post.getCommunity().getId() : null;

        PollResponse pollResponse = null;
        if (post.getPostType() == PostType.POLL && optionsList != null) {
            long totalVotes = pollVotes != null ? pollVotes.values().stream().mapToLong(Long::longValue).sum() : 0L;
            List<PollResponse.PollOptionDto> optionDtos = new ArrayList<>();
            long optId = 1L;
            for (String optText : optionsList) {
                long count = pollVotes != null ? pollVotes.getOrDefault(optText, 0L) : 0L;
                optionDtos.add(new PollResponse.PollOptionDto(optId++, optText, count));
            }
            Long votedOptId = null;
            if (userVotedOption != null) {
                int idx = optionsList.indexOf(userVotedOption);
                if (idx >= 0) {
                    votedOptId = (long) (idx + 1);
                }
            }
            boolean isActive = post.getPollEndDate() == null || post.getPollEndDate().isAfter(LocalDateTime.now());
            pollResponse = new PollResponse(
                    optionDtos,
                    votedOptId,
                    votedOptId != null ? List.of(votedOptId) : List.of(),
                    totalVotes,
                    post.getPollEndDate(),
                    isActive,
                    false,
                    post.isPollAnonymous()
            );
        }

        return new PostResponse(
                post.getId(),
                post.getContent(),
                post.getTitle(),
                post.getImageUrl(),
                post.isOfficial(),
                post.isPinned(),
                post.getLikesCount(),
                post.getCommentsCount(),
                post.getSharesCount(),
                post.getBookmarksCount(),
                post.getViewsCount(),
                liked,
                bookmarked,
                userReaction.orElse(null),
                reactionCounts,
                author.getId(),
                author.getFullName(),
                initials,
                mapRole(author),
                author.getProfilePicUrl(),
                author.getProfilePicUrl(), // authorPhoto
                authorFlat,
                communityId,
                post.getCreatedAt(),
                post.getPostType(),
                post.getVisibility(),
                post.getPriority(),
                post.getPrice(),
                post.getLocation(),
                post.getPollQuestion(),
                optionsList,
                pollVotes,
                userVotedOption,
                post.getPollEndDate(),
                post.isPollAnonymous(),
                post.getHashtags(),
                post.getMentions(),
                post.getLinkUrl(),
                post.getLinkTitle(),
                post.getLinkDescription(),
                post.getLinkImage(),
                post.getEventDate(),
                post.getEventEndDate(),
                post.getEventVenue(),
                post.getCategory(),
                post.getStatus(),
                post.getRating(),
                post.getMetadata(),
                mediaResponses,
                mediaUrls,
                groupSummary,
                post.getModerationStatus(),
                pollResponse
        );
    }

    private CommentResponse toCommentResponse(PostComment comment) {
        AppUser author = comment.getUser();
        String initials = getInitials(author.getFullName());
        return new CommentResponse(
                comment.getId(),
                comment.getPost().getId(),
                comment.getContent(),
                author.getId(),
                author.getFullName(),
                initials,
                mapRole(author),
                author.getProfilePicUrl(),
                author.getProfilePicUrl(), // authorPhoto
                comment.getCreatedAt(),
                comment.getParent() != null ? comment.getParent().getId() : null,
                comment.getLikesCount(),
                comment.getRepliesCount(),
                comment.isPinned(),
                comment.isAcceptedAnswer(),
                null
        );
    }

    private CommentResponse toCommentResponseWithReplies(PostComment comment, Map<Long, List<PostComment>> repliesMap) {
        AppUser author = comment.getUser();
        String initials = getInitials(author.getFullName());
        List<PostComment> replies = repliesMap.getOrDefault(comment.getId(), List.of());
        List<CommentResponse> replyResponses = replies.stream()
                .map(r -> toCommentResponseWithReplies(r, repliesMap))
                .toList();

        return new CommentResponse(
                comment.getId(),
                comment.getPost().getId(),
                comment.getContent(),
                author.getId(),
                author.getFullName(),
                initials,
                mapRole(author),
                author.getProfilePicUrl(),
                author.getProfilePicUrl(), // authorPhoto
                comment.getCreatedAt(),
                comment.getParent() != null ? comment.getParent().getId() : null,
                comment.getLikesCount(),
                comment.getRepliesCount(),
                comment.isPinned(),
                comment.isAcceptedAnswer(),
                replyResponses
        );
    }

    private String getInitials(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) return "U";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    private static final Set<String> ADMIN_ROLES = Set.of("ADMIN", "SUPER_ADMIN", "COMMUNITY_ADMIN");

    private boolean isAdminRole(String role) {
        return role != null && ADMIN_ROLES.contains(role.toUpperCase());
    }

    private String mapRole(AppUser user) {
        if (communityLeaderRepository != null) {
            List<CommunityLeader> leaders = communityLeaderRepository.findByUserIdAndIsActiveTrue(user.getId());
            if (!leaders.isEmpty()) {
                CommunityLeader leader = leaders.get(0);
                if (leader.getCommittee() != null && !leader.getCommittee().isBlank()) {
                    return leader.getDesignation() + " (" + leader.getCommittee() + ")";
                }
                return leader.getDesignation();
            }
        }

        String rawRole = user.getRole();
        if (isAdminRole(rawRole)) return "Admin";
        if ("COMMITTEE".equalsIgnoreCase(rawRole)) return "Committee Member";
        return "Verified Member";
    }
}

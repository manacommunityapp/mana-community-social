package com.manacommunity.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.manacommunity.common.enums.*;
import com.manacommunity.common.enums.PostType;
import com.manacommunity.common.enums.PostVisibility;
import com.manacommunity.common.enums.PostPriority;
import com.manacommunity.common.enums.ReactionType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record PostResponse(
    Long id,
    String content,
    String title,
    String imageUrl,
    boolean official,
    boolean pinned,
    int likesCount,
    int commentsCount,
    int sharesCount,
    int bookmarksCount,
    int viewsCount,
    boolean likedByCurrentUser,
    boolean bookmarkedByCurrentUser,
    ReactionType currentUserReaction,
    Map<String, Long> reactionCounts,
    Long authorId,
    String authorName,
    String authorAvatar,
    String authorRole,
    String authorProfilePic,
    @JsonProperty("authorPhoto") String authorPhoto,
    @JsonProperty("authorFlat") String authorFlat,
    @JsonProperty("communityId") Long communityId,
    LocalDateTime createdAt,
    PostType postType,
    PostVisibility visibility,
    PostPriority priority,
    Double price,
    String location,
    String pollQuestion,
    List<String> pollOptionsList,
    Map<String, Long> pollVotes,
    String userVotedOption,
    LocalDateTime pollEndDate,
    boolean pollAnonymous,
    String hashtags,
    String mentions,
    String linkUrl,
    String linkTitle,
    String linkDescription,
    String linkImage,
    LocalDateTime eventDate,
    LocalDateTime eventEndDate,
    String eventVenue,
    String category,
    String status,
    Double rating,
    String metadata,
    List<MediaResponse> media,
    @JsonProperty("mediaUrls") List<String> mediaUrls,
    GroupSummary group,
    String moderationStatus,
    @JsonProperty("poll") PollResponse poll
) {
    public record MediaResponse(
        Long id,
        String mediaUrl,
        String mediaType,
        String thumbnailUrl,
        String altText,
        int sortOrder
    ) {}

    public record GroupSummary(
        Long id,
        String name,
        String slug,
        String iconUrl,
        String groupType
    ) {}

    @JsonProperty("likeCount")
    public int likeCount() {
        return likesCount;
    }

    @JsonProperty("commentCount")
    public int commentCount() {
        return commentsCount;
    }

    @JsonProperty("liked")
    public boolean liked() {
        return likedByCurrentUser;
    }

    @JsonProperty("type")
    public String type() {
        if (postType == null) return "post";
        return switch (postType) {
            case ANNOUNCEMENT, COMMITTEE_NOTICE, EMERGENCY, MAINTENANCE, COMMUNITY_NEWS -> "announcement";
            case POLL -> "poll";
            case EVENT -> "event";
            case JOB -> "job";
            case MARKETPLACE, CLASSIFIED, FOOD -> "marketplace";
            default -> "post";
        };
    }

    public List<String> getMediaUrls() { return mediaUrls != null ? mediaUrls : List.of(); }
    public String getType() { return type(); }
    public int getLikeCount() { return likesCount; }
    public int getCommentCount() { return commentsCount; }
    public boolean isLiked() { return likedByCurrentUser; }
    public Long getCommunityId() { return communityId; }
}

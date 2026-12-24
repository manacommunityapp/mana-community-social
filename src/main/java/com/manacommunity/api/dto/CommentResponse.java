package com.manacommunity.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;

public record CommentResponse(
    Long id,
    Long postId,
    String content,
    Long authorId,
    String authorName,
    String authorInitials,
    String authorRole,
    String authorProfilePic,
    @JsonProperty("authorPhoto") String authorPhoto,
    LocalDateTime createdAt,
    Long parentId,
    int likesCount,
    int repliesCount,
    boolean pinned,
    boolean acceptedAnswer,
    List<CommentResponse> replies
) {}

package com.manacommunity.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;

public record PollResponse(
    List<PollOptionDto> options,
    Long votedOptionId,
    List<Long> votedOptionIds,
    long totalVotes,
    LocalDateTime deadline,
    @JsonProperty("isActive") boolean isActive,
    boolean allowMultipleVotes,
    boolean isAnonymous
) {
    public record PollOptionDto(
        Long id,
        String text,
        long voteCount
    ) {}
}

package com.manacommunity.api.controller;

import com.manacommunity.api.dto.PageResponse;
import com.manacommunity.api.model.ContentReport;
import com.manacommunity.api.model.Post;
import com.manacommunity.api.service.ModerationService;
import com.manacommunity.api.user.service.LoggedInUserService;
import com.manacommunity.common.dto.ApiResponse;
import com.manacommunity.common.user.model.AppUser;
import com.manacommunity.common.user.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/posts/moderation")
@RequiredArgsConstructor
public class ModerationController {

    private final ModerationService moderationService;
    private final LoggedInUserService loggedInUserService;

    @GetMapping("/reports")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COMMUNITY_ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<PageResponse<ContentReport>>> getPendingReports(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AppUser currentUser = loggedInUserService.resolve(principal);
        Long communityId = currentUser.getCommunity() != null ? currentUser.getCommunity().getId() : null;
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(size, 1), 50));
        Page<ContentReport> reports = moderationService.getPendingReports(communityId, pageable);
        return ResponseEntity.ok(ApiResponse.success("Pending moderation reports retrieved", PageResponse.of(reports)));
    }

    @PutMapping("/{postId}/action")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COMMUNITY_ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<Post>> actionPost(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long postId,
            @RequestParam String action,
            @RequestParam(required = false) String notes) {
        AppUser currentUser = loggedInUserService.resolve(principal);
        log.info("[API] Admin {} actioning post {} with action={}", currentUser.getId(), postId, action);
        Post post = moderationService.actionPost(postId, action, notes, currentUser);
        return ResponseEntity.ok(ApiResponse.success("Post moderation action applied successfully", post));
    }

    @PutMapping("/reports/{reportId}/resolve")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'COMMUNITY_ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse<ContentReport>> resolveReport(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long reportId,
            @RequestParam(defaultValue = "RESOLVED") String status,
            @RequestParam(required = false) String note) {
        AppUser currentUser = loggedInUserService.resolve(principal);
        log.info("[API] Admin {} resolving report {} with status={}", currentUser.getId(), reportId, status);
        ContentReport report = moderationService.resolveReport(reportId, status, note, currentUser);
        return ResponseEntity.ok(ApiResponse.success("Report resolved successfully", report));
    }
}

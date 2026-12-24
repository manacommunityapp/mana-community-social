package com.manacommunity.api.service;

import com.manacommunity.api.model.ContentReport;
import com.manacommunity.api.model.Post;
import com.manacommunity.api.repository.ContentReportRepository;
import com.manacommunity.api.repository.PostRepository;
import com.manacommunity.common.exception.ResourceNotFoundException;
import com.manacommunity.common.user.model.AppUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class ModerationService {

    private final PostRepository postRepository;
    private final ContentReportRepository contentReportRepository;

    private static final int REPORT_FLAG_THRESHOLD = 3;

    private static final Set<String> BLOCKED_KEYWORDS = Set.of(
            "scam", "fraud", "abusive", "harass", "threat", "hate speech"
    );

    public String evaluateContent(String content, String title) {
        String combined = (content != null ? content : "") + " " + (title != null ? title : "");
        String lower = combined.toLowerCase(Locale.ROOT);

        for (String word : BLOCKED_KEYWORDS) {
            if (lower.contains(word)) {
                log.warn("Auto-moderation keyword detected: '{}'", word);
                return "FLAGGED";
            }
        }
        return "APPROVED";
    }

    @Transactional
    public void handleContentReport(ContentReport report) {
        contentReportRepository.save(report);

        if ("POST".equalsIgnoreCase(report.getContentType())) {
            long reportCount = contentReportRepository.countByContentTypeAndContentId("POST", report.getContentId());
            log.info("Post id={} has {} total report(s)", report.getContentId(), reportCount);

            if (reportCount >= REPORT_FLAG_THRESHOLD) {
                postRepository.findById(report.getContentId()).ifPresent(post -> {
                    if (!"REJECTED".equalsIgnoreCase(post.getModerationStatus())) {
                        post.setModerationStatus("FLAGGED");
                        post.setModerationNote("Automatically flagged due to " + reportCount + " user reports");
                        postRepository.save(post);
                        log.warn("Post id={} automatically FLAGGED due to report threshold reached ({})", post.getId(), reportCount);
                    }
                });
            }
        }
    }

    @Transactional
    public Post actionPost(Long postId, String action, String notes, AppUser admin) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post", postId));

        String upperAction = action != null ? action.toUpperCase(Locale.ROOT) : "APPROVED";
        post.setModerationStatus(upperAction);
        post.setModerationNote(notes);

        if ("REJECTED".equals(upperAction) || "BLOCKED".equals(upperAction)) {
            post.setDeleted(true);
            post.setDeletedAt(LocalDateTime.now());
        } else if ("APPROVED".equals(upperAction)) {
            post.setDeleted(false);
            post.setDeletedAt(null);
        }

        log.info("Admin {} performed moderation action '{}' on post id={}",
                admin != null ? admin.getId() : "SYSTEM", upperAction, postId);
        return postRepository.save(post);
    }

    @Transactional
    public ContentReport resolveReport(Long reportId, String status, String note, AppUser admin) {
        ContentReport report = contentReportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("ContentReport", reportId));

        report.setStatus(status != null ? status.toUpperCase(Locale.ROOT) : "RESOLVED");
        report.setReviewedBy(admin);
        report.setReviewNote(note);
        report.setReviewedAt(LocalDateTime.now());

        log.info("Admin {} resolved report id={} with status={}",
                admin != null ? admin.getId() : "SYSTEM", reportId, report.getStatus());
        return contentReportRepository.save(report);
    }

    @Transactional(readOnly = true)
    public Page<ContentReport> getPendingReports(Long communityId, Pageable pageable) {
        return contentReportRepository.findByCommunityIdAndStatusOrderByCreatedAtDesc(communityId, "PENDING", pageable);
    }
}

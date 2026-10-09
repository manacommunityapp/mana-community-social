package com.manacommunity.api;

import com.manacommunity.api.model.ContentReport;
import com.manacommunity.api.model.Post;
import com.manacommunity.api.repository.ContentReportRepository;
import com.manacommunity.api.repository.PostRepository;
import com.manacommunity.api.service.ModerationService;
import com.manacommunity.common.user.model.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ModerationServiceTest {

    @Mock
    private PostRepository postRepository;

    @Mock
    private ContentReportRepository contentReportRepository;

    @InjectMocks
    private ModerationService moderationService;

    private AppUser adminUser;
    private Post samplePost;

    @BeforeEach
    void setUp() {
        adminUser = new AppUser();
        adminUser.setId(100L);
        adminUser.setEmail("admin@example.com");

        samplePost = Post.builder()
                .id(1L)
                .title("Community Update")
                .content("Welcome all neighbors to our monthly meet!")
                .moderationStatus("APPROVED")
                .build();
    }

    @Test
    void testEvaluateContent_CleanText() {
        String status = moderationService.evaluateContent("Great event yesterday!", "Community Meetup");
        assertEquals("APPROVED", status);
    }

    @Test
    void testEvaluateContent_FlaggedOnProhibitedKeyword() {
        String status = moderationService.evaluateContent("This is an urgent investment scam opportunity", "Quick cash");
        assertEquals("FLAGGED", status);
    }

    @Test
    void testHandleContentReport_AutoFlagsWhenThresholdReached() {
        ContentReport report = ContentReport.builder()
                .id(10L)
                .contentType("POST")
                .contentId(1L)
                .reason("SPAM")
                .build();

        when(contentReportRepository.save(any(ContentReport.class))).thenReturn(report);
        when(contentReportRepository.countByContentTypeAndContentId("POST", 1L)).thenReturn(3L);
        when(postRepository.findById(1L)).thenReturn(Optional.of(samplePost));

        moderationService.handleContentReport(report);

        verify(contentReportRepository).save(report);
        verify(postRepository).save(samplePost);
        assertEquals("FLAGGED", samplePost.getModerationStatus());
        assertTrue(samplePost.getModerationNote().contains("Automatically flagged"));
    }

    @Test
    void testHandleContentReport_UnderThresholdNotFlagged() {
        ContentReport report = ContentReport.builder()
                .id(11L)
                .contentType("POST")
                .contentId(1L)
                .reason("INAPPROPRIATE")
                .build();

        when(contentReportRepository.save(any(ContentReport.class))).thenReturn(report);
        when(contentReportRepository.countByContentTypeAndContentId("POST", 1L)).thenReturn(2L);

        moderationService.handleContentReport(report);

        verify(contentReportRepository).save(report);
        verify(postRepository, never()).save(any(Post.class));
        assertEquals("APPROVED", samplePost.getModerationStatus());
    }

    @Test
    void testActionPost_RejectActionSoftDeletesPost() {
        when(postRepository.findById(1L)).thenReturn(Optional.of(samplePost));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Post result = moderationService.actionPost(1L, "REJECTED", "Violated rules", adminUser);

        assertEquals("REJECTED", result.getModerationStatus());
        assertEquals("Violated rules", result.getModerationNote());
        assertTrue(result.isDeleted());
        assertNotNull(result.getDeletedAt());
    }

    @Test
    void testActionPost_ApproveActionRestoresPost() {
        samplePost.setDeleted(true);
        when(postRepository.findById(1L)).thenReturn(Optional.of(samplePost));
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Post result = moderationService.actionPost(1L, "APPROVED", "False positive restored", adminUser);

        assertEquals("APPROVED", result.getModerationStatus());
        assertFalse(result.isDeleted());
        assertNull(result.getDeletedAt());
    }

    @Test
    void testResolveReport_MarksStatusResolved() {
        ContentReport report = ContentReport.builder()
                .id(20L)
                .status("PENDING")
                .build();

        when(contentReportRepository.findById(20L)).thenReturn(Optional.of(report));
        when(contentReportRepository.save(any(ContentReport.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ContentReport resolved = moderationService.resolveReport(20L, "RESOLVED", "Reviewed and handled", adminUser);

        assertEquals("RESOLVED", resolved.getStatus());
        assertEquals("Reviewed and handled", resolved.getReviewNote());
        assertEquals(adminUser, resolved.getReviewedBy());
        assertNotNull(resolved.getReviewedAt());
    }
}

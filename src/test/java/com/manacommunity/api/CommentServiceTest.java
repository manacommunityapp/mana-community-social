package com.manacommunity.api;

import com.manacommunity.api.dto.CommentResponse;
import com.manacommunity.api.model.Post;
import com.manacommunity.api.model.PostComment;
import com.manacommunity.api.repository.PostCommentRepository;
import com.manacommunity.api.repository.PostRepository;
import com.manacommunity.api.service.FeedService;
import com.manacommunity.common.enums.PostType;
import com.manacommunity.common.enums.PostVisibility;
import com.manacommunity.common.model.Community;
import com.manacommunity.common.user.model.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private PostRepository postRepository;

    @Mock
    private PostCommentRepository postCommentRepository;

    @InjectMocks
    private FeedService feedService;

    private AppUser author;
    private AppUser commenter;
    private Post post;
    private PostComment comment;

    @BeforeEach
    void setUp() {
        Community community = new Community();
        community.setId(1L);

        author = new AppUser();
        author.setId(10L);
        author.setFullName("Post Author");
        author.setCommunity(community);

        commenter = new AppUser();
        commenter.setId(20L);
        commenter.setFullName("Helpful Neighbor");
        commenter.setCommunity(community);

        post = Post.builder()
                .id(100L)
                .user(author)
                .community(community)
                .title("Question about AC repair")
                .content("Any good technician recommendations?")
                .postType(PostType.GENERAL)
                .visibility(PostVisibility.COMMUNITY)
                .commentsCount(1)
                .build();

        comment = PostComment.builder()
                .id(501L)
                .post(post)
                .user(commenter)
                .content("Call ABC Repairs at 555-0199, they did great work!")
                .pinned(false)
                .acceptedAnswer(false)
                .deleted(false)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void testPinComment() {
        when(postCommentRepository.findById(501L)).thenReturn(Optional.of(comment));
        when(postCommentRepository.save(any(PostComment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CommentResponse response = feedService.pinComment(author, 501L);

        assertNotNull(response);
        assertTrue(response.pinned());
        verify(postCommentRepository).save(comment);

        // Toggle back
        response = feedService.pinComment(author, 501L);
        assertFalse(response.pinned());
    }

    @Test
    void testMarkAcceptedAnswer() {
        when(postCommentRepository.findById(501L)).thenReturn(Optional.of(comment));
        when(postCommentRepository.save(any(PostComment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CommentResponse response = feedService.markAcceptedAnswer(author, 501L);

        assertNotNull(response);
        assertTrue(response.acceptedAnswer());
        verify(postCommentRepository).save(comment);

        // Toggle back
        response = feedService.markAcceptedAnswer(author, 501L);
        assertFalse(response.acceptedAnswer());
    }

    @Test
    void testDeleteComment() {
        when(postCommentRepository.findById(501L)).thenReturn(Optional.of(comment));

        feedService.deleteComment(commenter, 501L);

        assertEquals(0, post.getCommentsCount());
        verify(postCommentRepository).delete(comment);
        verify(postRepository).save(post);
    }
}

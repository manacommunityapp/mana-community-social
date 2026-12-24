package com.manacommunity.api;

import com.manacommunity.api.dto.CommentRequest;
import com.manacommunity.api.dto.CommentResponse;
import com.manacommunity.api.dto.LikeToggleResponse;
import com.manacommunity.api.dto.PostRequest;
import com.manacommunity.api.dto.PostResponse;
import com.manacommunity.api.dto.ReactionResponse;
import com.manacommunity.api.model.Post;
import com.manacommunity.api.model.PostBookmark;
import com.manacommunity.api.model.PostComment;
import com.manacommunity.api.model.PostLike;
import com.manacommunity.api.model.PostReaction;
import com.manacommunity.api.repository.CommunityLeaderRepository;
import com.manacommunity.api.repository.HashtagRepository;
import com.manacommunity.api.repository.PostBookmarkRepository;
import com.manacommunity.api.repository.PostCommentRepository;
import com.manacommunity.api.repository.PostHashtagRepository;
import com.manacommunity.api.repository.PostLikeRepository;
import com.manacommunity.api.repository.PostMediaRepository;
import com.manacommunity.api.repository.PostPollVoteRepository;
import com.manacommunity.api.repository.PostReactionRepository;
import com.manacommunity.api.repository.PostRepository;
import com.manacommunity.api.service.FeedService;
import com.manacommunity.api.service.ModerationService;
import com.manacommunity.common.enums.PostType;
import com.manacommunity.common.enums.PostVisibility;
import com.manacommunity.common.enums.ReactionType;
import com.manacommunity.common.model.Community;
import com.manacommunity.common.user.model.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeedServiceTest {

    @Mock
    private PostRepository postRepository;
    @Mock
    private PostLikeRepository postLikeRepository;
    @Mock
    private PostCommentRepository postCommentRepository;
    @Mock
    private PostPollVoteRepository pollVoteRepository;
    @Mock
    private PostReactionRepository postReactionRepository;
    @Mock
    private PostBookmarkRepository postBookmarkRepository;
    @Mock
    private PostMediaRepository postMediaRepository;
    @Mock
    private PostHashtagRepository postHashtagRepository;
    @Mock
    private HashtagRepository hashtagRepository;
    @Mock
    private CommunityLeaderRepository communityLeaderRepository;
    @Mock
    private ModerationService moderationService;

    @InjectMocks
    private FeedService feedService;

    private AppUser testUser;
    private Community testCommunity;
    private Post testPost;

    @BeforeEach
    void setUp() {
        testCommunity = new Community();
        testCommunity.setId(10L);
        testCommunity.setName("Sunset Hills");

        testUser = new AppUser();
        testUser.setId(5L);
        testUser.setFullName("Jane Doe");
        testUser.setCommunity(testCommunity);

        testPost = Post.builder()
                .id(1L)
                .user(testUser)
                .community(testCommunity)
                .title("Welcome to the neighborhood")
                .content("Friendly reminder about gate hours")
                .postType(PostType.ANNOUNCEMENT)
                .visibility(PostVisibility.COMMUNITY)
                .likesCount(2)
                .bookmarksCount(1)
                .media(new ArrayList<>())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void testCreatePost_WithMediaUrlsAndTypeNormalization() {
        PostRequest request = new PostRequest(
                "Maintenance Notice",
                "Water supply maintenance scheduled tomorrow morning.",
                PostType.ANNOUNCEMENT,
                List.of("https://cdn.example.com/notice1.jpg", "https://cdn.example.com/notice2.jpg")
        );

        when(moderationService.evaluateContent(any(), any())).thenReturn("APPROVED");
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> {
            Post p = invocation.getArgument(0);
            p.setId(42L);
            return p;
        });

        PostResponse response = feedService.createPost(testUser, request);

        assertNotNull(response);
        assertEquals(42L, response.id());
        assertEquals("announcement", response.type());
        assertEquals(2, response.mediaUrls().size());
        assertEquals("https://cdn.example.com/notice1.jpg", response.mediaUrls().get(0));
        assertEquals("https://cdn.example.com/notice2.jpg", response.mediaUrls().get(1));
    }

    @Test
    void testCreatePost_AutoModerationFlagsContent() {
        PostRequest request = new PostRequest(
                "Unusual post",
                "Check out this crypto scam opportunity",
                PostType.GENERAL,
                null
        );

        when(moderationService.evaluateContent(any(), any())).thenReturn("FLAGGED");
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> {
            Post p = invocation.getArgument(0);
            p.setId(43L);
            return p;
        });

        PostResponse response = feedService.createPost(testUser, request);

        assertNotNull(response);
        assertEquals("FLAGGED", response.moderationStatus());
    }

    @Test
    void testToggleLike_NewLike() {
        when(postRepository.findById(1L)).thenReturn(Optional.of(testPost));
        when(postLikeRepository.findByPostIdAndUserId(1L, 5L)).thenReturn(Optional.empty());

        LikeToggleResponse result = feedService.toggleLike(testUser, 1L);

        assertTrue(result.liked());
        assertEquals(3, result.likesCount());
        verify(postLikeRepository).save(any(PostLike.class));
        verify(postRepository).save(testPost);
    }

    @Test
    void testToggleLike_RemoveExistingLike() {
        PostLike existingLike = PostLike.builder().id(99L).post(testPost).user(testUser).build();
        when(postRepository.findById(1L)).thenReturn(Optional.of(testPost));
        when(postLikeRepository.findByPostIdAndUserId(1L, 5L)).thenReturn(Optional.of(existingLike));

        LikeToggleResponse result = feedService.toggleLike(testUser, 1L);

        assertFalse(result.liked());
        assertEquals(1, result.likesCount());
        verify(postLikeRepository).delete(existingLike);
        verify(postRepository).save(testPost);
    }

    @Test
    void testToggleBookmark() {
        when(postRepository.findById(1L)).thenReturn(Optional.of(testPost));
        when(postBookmarkRepository.findByPostIdAndUserId(1L, 5L)).thenReturn(Optional.empty());

        PostResponse response = feedService.toggleBookmark(testUser, 1L);

        assertNotNull(response);
        assertEquals(2, response.bookmarksCount());
        verify(postBookmarkRepository).save(any(PostBookmark.class));
    }

    @Test
    void testToggleReaction() {
        when(postRepository.findById(1L)).thenReturn(Optional.of(testPost));
        when(postReactionRepository.findByPostIdAndUserId(1L, 5L)).thenReturn(Optional.empty());
        when(postReactionRepository.countReactionsByType(1L)).thenReturn(Collections.emptyList());

        ReactionResponse response = feedService.toggleReaction(testUser, 1L, ReactionType.LOVE);

        assertNotNull(response);
        assertEquals(ReactionType.LOVE, response.currentUserReaction());
        verify(postReactionRepository).save(any(PostReaction.class));
    }

    @Test
    void testAddComment_RootComment() {
        CommentRequest request = new CommentRequest("Thanks for sharing!", null);
        when(postRepository.findById(1L)).thenReturn(Optional.of(testPost));
        when(postCommentRepository.save(any(PostComment.class))).thenAnswer(invocation -> {
            PostComment c = invocation.getArgument(0);
            c.setId(101L);
            return c;
        });

        CommentResponse response = feedService.addComment(testUser, 1L, request);

        assertNotNull(response);
        assertEquals(101L, response.id());
        assertEquals("Thanks for sharing!", response.content());
        assertEquals(1L, response.postId());
        assertEquals(1, testPost.getCommentsCount());
    }

    @Test
    void testGetComments_WithNestedReplies() {
        PostComment root = PostComment.builder()
                .id(201L)
                .post(testPost)
                .user(testUser)
                .content("Root comment")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        PostComment reply = PostComment.builder()
                .id(202L)
                .post(testPost)
                .parent(root)
                .user(testUser)
                .content("Thread reply")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(postCommentRepository.findRootCommentsByPostId(1L)).thenReturn(List.of(root));
        when(postCommentRepository.findAllByPostId(1L)).thenReturn(List.of(root, reply));

        List<CommentResponse> comments = feedService.getComments(1L);

        assertEquals(1, comments.size());
        CommentResponse rootDto = comments.get(0);
        assertEquals(201L, rootDto.id());
        assertEquals(1, rootDto.replies().size());
        assertEquals(202L, rootDto.replies().get(0).id());
        assertEquals(201L, rootDto.replies().get(0).parentId());
    }
}

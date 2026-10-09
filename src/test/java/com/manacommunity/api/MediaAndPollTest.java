package com.manacommunity.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.manacommunity.api.dto.PollResponse;
import com.manacommunity.api.dto.PostResponse;
import com.manacommunity.api.model.Post;
import com.manacommunity.api.model.PostMedia;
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
class MediaAndPollTest {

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

    private ObjectMapper objectMapper;
    private AppUser author;
    private Community community;
    private Post samplePost;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());

        community = new Community();
        community.setId(1L);
        community.setName("Green Valley");

        author = new AppUser();
        author.setId(10L);
        author.setFullName("Alice Bob");
        author.setCommunity(community);

        samplePost = Post.builder()
                .id(50L)
                .user(author)
                .community(community)
                .title("Community Garden Launch")
                .content("Come join us this weekend!")
                .postType(PostType.GENERAL)
                .visibility(PostVisibility.COMMUNITY)
                .media(new ArrayList<>())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    @Test
    void testAddMediaToPost() {
        when(postRepository.findById(50L)).thenReturn(Optional.of(samplePost));
        when(postMediaRepository.findByPostIdOrderBySortOrderAsc(50L)).thenReturn(Collections.emptyList());
        when(postMediaRepository.save(any(PostMedia.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PostResponse response = feedService.addMediaToPost(
                author,
                50L,
                "https://cdn.example.com/garden.png",
                "IMAGE",
                "Garden photo"
        );

        assertNotNull(response);
        assertEquals("https://cdn.example.com/garden.png", samplePost.getImageUrl());
        verify(postMediaRepository).save(any(PostMedia.class));
        verify(postRepository).save(samplePost);
    }

    @Test
    void testPollResponseSerializationMatchesMobileContract() throws Exception {
        PollResponse.PollOptionDto opt1 = new PollResponse.PollOptionDto(1L, "Saturday Morning", 12);
        PollResponse.PollOptionDto opt2 = new PollResponse.PollOptionDto(2L, "Sunday Afternoon", 8);

        PollResponse poll = new PollResponse(
                List.of(opt1, opt2),
                1L,
                List.of(1L),
                20,
                LocalDateTime.now().plusDays(3),
                true,
                false,
                false
        );

        String json = objectMapper.writeValueAsString(poll);
        JsonNode node = objectMapper.readTree(json);

        assertEquals(20, node.get("totalVotes").asLong());
        assertEquals(1L, node.get("votedOptionId").asLong());
        assertTrue(node.get("isActive").asBoolean());

        JsonNode optionsNode = node.get("options");
        assertTrue(optionsNode.isArray());
        assertEquals(2, optionsNode.size());
        assertEquals("Saturday Morning", optionsNode.get(0).get("text").asText());
        assertEquals(12, optionsNode.get(0).get("voteCount").asLong());
    }

    @Test
    void testPostResponsePropertiesForMobile() {
        PostMedia media1 = PostMedia.builder()
                .id(1L)
                .post(samplePost)
                .mediaUrl("https://cdn.example.com/p1.jpg")
                .mediaType("IMAGE")
                .sortOrder(0)
                .build();
        samplePost.getMedia().add(media1);

        when(postRepository.findById(50L)).thenReturn(Optional.of(samplePost));

        PostResponse response = feedService.getPostById(author, samplePost.getId());

        assertNotNull(response);
        assertEquals(1, response.getMediaUrls().size());
        assertEquals("https://cdn.example.com/p1.jpg", response.getMediaUrls().get(0));
        assertEquals("post", response.getType());
        assertEquals(0, response.getLikeCount());
        assertEquals(0, response.getCommentCount());
        assertFalse(response.isLiked());
        assertEquals(1L, response.getCommunityId());
    }
}

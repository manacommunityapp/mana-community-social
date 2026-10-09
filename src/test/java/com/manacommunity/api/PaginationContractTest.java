package com.manacommunity.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.manacommunity.api.dto.PageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PaginationContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void testPageResponse_MobileCompatibilityFieldsPresent() throws Exception {
        List<String> items = List.of("item1", "item2", "item3");
        Page<String> page = new PageImpl<>(items, PageRequest.of(0, 10), 25);

        PageResponse<String> response = PageResponse.of(page);

        assertEquals(0, response.page());
        assertEquals(0, response.number());
        assertEquals(10, response.size());
        assertEquals(25L, response.totalElements());
        assertEquals(3, response.totalPages());
        assertFalse(response.last());
        assertTrue(response.first());
        assertEquals(3, response.content().size());

        // Verify JSON serialization
        String json = objectMapper.writeValueAsString(response);
        JsonNode node = objectMapper.readTree(json);

        // Crucial for mobile: feed.tsx does `const nextPage = last.page + 1`
        assertTrue(node.hasNonNull("page"), "JSON must contain 'page' property for mobile infinite-scroll");
        assertEquals(0, node.get("page").asInt());

        // Spring Data compatibility
        assertTrue(node.hasNonNull("number"), "JSON must contain 'number' property");
        assertEquals(0, node.get("number").asInt());

        assertTrue(node.hasNonNull("totalPages"), "JSON must contain 'totalPages'");
        assertEquals(3, node.get("totalPages").asInt());

        assertTrue(node.hasNonNull("totalElements"), "JSON must contain 'totalElements'");
        assertEquals(25, node.get("totalElements").asLong());

        assertTrue(node.hasNonNull("content"), "JSON must contain 'content'");
        assertEquals(3, node.get("content").size());

        assertTrue(node.hasNonNull("last"), "JSON must contain 'last'");
        assertFalse(node.get("last").asBoolean());

        assertTrue(node.hasNonNull("first"), "JSON must contain 'first'");
        assertTrue(node.get("first").asBoolean());
    }

    @Test
    void testPageResponse_LastPageFlag() {
        List<String> items = List.of("item21", "item22");
        Page<String> page = new PageImpl<>(items, PageRequest.of(2, 10), 22);

        PageResponse<String> response = PageResponse.of(page);

        assertEquals(2, response.page());
        assertEquals(2, response.number());
        assertTrue(response.last());
        assertFalse(response.first());
    }
}

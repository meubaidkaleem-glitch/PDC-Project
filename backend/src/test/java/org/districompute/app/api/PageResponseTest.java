package org.districompute.app.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

    @Test
    void mapsItemsAndCopiesPaging() {
        PageImpl<Integer> page = new PageImpl<>(List.of(1, 2, 3), PageRequest.of(1, 3), 10);
        PageResponse<String> response = PageResponse.of(page, i -> "#" + i);
        assertEquals(List.of("#1", "#2", "#3"), response.items());
        assertEquals(1, response.page());
        assertEquals(3, response.size());
        assertEquals(10, response.totalItems());
        assertEquals(4, response.totalPages());
    }

    @Test
    void handlesAnEmptyPage() {
        PageResponse<String> response = PageResponse.of(new PageImpl<Integer>(List.of(), PageRequest.of(0, 5), 0),
                String::valueOf);
        assertEquals(List.of(), response.items());
        assertEquals(0, response.totalItems());
        assertEquals(0, response.totalPages());
    }
}

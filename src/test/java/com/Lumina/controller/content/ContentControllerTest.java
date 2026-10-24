package com.Lumina.controller.content;

import com.Lumina.dto.course.*;
import com.Lumina.dto.common.PagedResponse;
import com.Lumina.exception.GlobalExceptionHandler;
import com.Lumina.service.content.CourseService;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.data.domain.Pageable;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ContentControllerTest {
    CourseService service;
    MockMvc mvc;

    @BeforeEach void setup() {
        service = mock(CourseService.class);
        mvc = MockMvcBuilders.standaloneSetup(new CourseController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }
    @Test void invalidPaginationReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/v1/courses").param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/courses").param("size", "0")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void invalidSortReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/v1/courses").param("sort", "mentor.passwordHash,asc"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void invalidBodyReturnsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/courses").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void invalidSearchPriceReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/v1/courses/search").param("minPrice", "-1"))
                .andExpect(status().isBadRequest());
    }
    @Test void pageSizeIsCapped() throws Exception {
        when(service.searchCourses(any(), any())).thenReturn(PagedResponse.<CourseSummaryResponse>builder().build());
        mvc.perform(get("/api/v1/courses").param("size", "500")).andExpect(status().isOk());
        verify(service).searchCourses(argThat(request -> Boolean.TRUE.equals(request.getIsPublished())),
                argThat(pageable -> pageable.getPageSize() == 100));
    }
}

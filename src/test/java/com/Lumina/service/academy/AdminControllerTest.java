package com.Lumina.service.academy;
import com.Lumina.controller.academy.AdminController;
import com.Lumina.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminControllerTest {
    AcademyService academy;MockMvc mvc;
    @BeforeEach void setup(){academy=mock(AcademyService.class);mvc=MockMvcBuilders.standaloneSetup(new AdminController(academy,mock(AcademyStorage.class),mock(AcademyRecovery.class),mock(AcademyPayments.class))).setControllerAdvice(new GlobalExceptionHandler()).build();}
    @Test void invalidStudentAndMarksBodiesAreRejectedBeforeMutation() throws Exception {
        mvc.perform(post("/api/v1/admin/students").contentType("application/json").content("{\"fullName\":\"\",\"email\":\"invalid\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/exams/00000000-0000-0000-0000-000000000001/marks").contentType("application/json").content("{\"marks\":[{\"studentId\":null,\"marks\":-1}]}")).andExpect(status().isBadRequest());
        verifyNoInteractions(academy);
    }
    @Test void nullPostKindCannotCreateContent() throws Exception {
        mvc.perform(post("/api/v1/admin/posts").contentType("application/json").content("{\"title\":\"A title\"}")).andExpect(status().isBadRequest());verifyNoInteractions(academy);
    }
}

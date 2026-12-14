package com.jaewan.helpdesk.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// Spring 컨텍스트·보안 없이 advice만 붙여서, 예외가 약속한 JSON 형식으로 바뀌는지 확인한다.
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    @DisplayName("입력 오류는 400 VALIDATION_FAILED와 항목별 errors로 응답한다")
    void validationFailed() throws Exception {
        mockMvc.perform(post("/test/body")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\": \" \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors.length()").value(2))
            .andExpect(jsonPath("$.errors[?(@.field == 'title')].reason").value("제목을 입력해 주세요."))
            .andExpect(jsonPath("$.errors[?(@.field == 'version')].reason").value("버전은 필수입니다."));
    }

    @Test
    @DisplayName("깨진 JSON은 400 VALIDATION_FAILED로 응답한다")
    void unreadableBody() throws Exception {
        mockMvc.perform(post("/test/body")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\": "))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("경로 변수 타입이 틀리면 400 VALIDATION_FAILED로 응답한다")
    void typeMismatch() throws Exception {
        mockMvc.perform(get("/test/requests/abc"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("BusinessException은 ErrorCode의 상태와 예외 메시지로 응답한다")
    void businessException() throws Exception {
        mockMvc.perform(get("/test/requests/1"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"))
            .andExpect(jsonPath("$.message").value("현재 상태(완료)에서는 할 수 없는 작업입니다."));
    }

    @Test
    @DisplayName("서비스에서 던진 항목 오류도 @Valid 오류와 같은 400 형식(항목별 errors)으로 응답한다")
    void invalidField() throws Exception {
        mockMvc.perform(get("/test/invalid-field"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("dueDate"))
            .andExpect(jsonPath("$.errors[0].reason").value("희망 완료일은 오늘 또는 그 이후 날짜여야 합니다."));
    }

    @Test
    @DisplayName("커밋 시점의 낙관적 락 실패는 409 VERSION_CONFLICT로 응답한다")
    void optimisticLock() throws Exception {
        mockMvc.perform(get("/test/optimistic-lock"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }

    @Test
    @DisplayName("컨트롤러에서 난 AccessDeniedException은 500이 아니라 403 FORBIDDEN이다")
    void accessDenied() throws Exception {
        mockMvc.perform(get("/test/access-denied"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("예상하지 못한 예외는 500 INTERNAL_ERROR이고 내부 메시지를 노출하지 않는다")
    void unexpected() throws Exception {
        mockMvc.perform(get("/test/unexpected"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(jsonPath("$.message").value(ErrorCode.INTERNAL_ERROR.getMessage()));
    }

    record TestBody(
        @NotBlank(message = "제목을 입력해 주세요.") String title,
        @NotNull(message = "버전은 필수입니다.") Long version
    ) {
    }

    @RestController
    static class TestController {

        @PostMapping("/test/body")
        void body(@Valid @RequestBody TestBody body) {
        }

        @GetMapping("/test/requests/{id}")
        void request(@PathVariable Long id) {
            throw new BusinessException(
                ErrorCode.INVALID_STATUS_TRANSITION,
                "현재 상태(완료)에서는 할 수 없는 작업입니다.");
        }

        @GetMapping("/test/invalid-field")
        void invalidField() {
            throw BusinessException.invalidField("dueDate", "희망 완료일은 오늘 또는 그 이후 날짜여야 합니다.");
        }

        @GetMapping("/test/optimistic-lock")
        void optimisticLock() {
            throw new ObjectOptimisticLockingFailureException("ServiceRequest", 1L);
        }

        @GetMapping("/test/access-denied")
        void accessDenied() {
            throw new AccessDeniedException("denied");
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new IllegalStateException("SQL 내부 정보 같은 민감한 메시지");
        }
    }
}

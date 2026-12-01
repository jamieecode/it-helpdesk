package com.jaewan.helpdesk.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jaewan.helpdesk.TestcontainersConfiguration;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 실제 MySQL(Testcontainers) + V2 시드 계정으로 로그인 흐름 전체를 확인한다. 시드 비밀번호는 모두 test1234!
// CSRF는 spring-security-test의 csrf()를 쓰지 않고 브라우저와 같은 방법(쿠키로 받아 헤더로 보냄)으로 보낸다.
// csrf()는 필터의 저장소를 세션 기반 테스트 저장소로 바꿔 버려서, csrf.spa() 설정 자체를 검증하지 못하기 때문이다.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTest {

    private static final String PASSWORD = "test1234!";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("브라우저와 같은 흐름: CSRF 쿠키를 받아 헤더로 보내면 로그인된다 ($2b$ 시드 해시 검증 포함)")
    void loginWithCsrfCookieFlow() throws Exception {
        mockMvc.perform(get("/api/auth/csrf"))
            .andExpect(status().isNoContent())
            .andExpect(cookie().exists("XSRF-TOKEN"))
            .andExpect(cookie().httpOnly("XSRF-TOKEN", false));

        mockMvc.perform(login("kyomu1", PASSWORD))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(6))
            .andExpect(jsonPath("$.name").value("박교무"))
            .andExpect(jsonPath("$.role").value("REQUESTER"))
            .andExpect(jsonPath("$.departmentName").value("교무팀"))
            .andExpect(jsonPath("$.password").doesNotExist())
            // 로그인 전 토큰은 버린다 (클라이언트가 /api/auth/csrf로 새로 받음)
            .andExpect(cookie().maxAge("XSRF-TOKEN", 0));
    }

    @Test
    @DisplayName("로그인하면 세션 ID가 바뀌고, 그 세션으로 /me를 조회할 수 있다")
    void loginChangesSessionIdAndKeepsLogin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String before = session.getId();

        MvcResult result = mockMvc.perform(login("admin", PASSWORD).session(session))
            .andExpect(status().isOk())
            .andReturn();

        MockHttpSession loggedIn = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(loggedIn.getId()).isNotEqualTo(before);

        mockMvc.perform(get("/api/auth/me").session(loggedIn))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("ADMIN"))
            .andExpect(jsonPath("$.departmentName").value("전산팀"));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401 INVALID_CREDENTIALS")
    void wrongPassword() throws Exception {
        mockMvc.perform(login("admin", "wrong-password"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("없는 아이디도 비밀번호 오류와 같은 INVALID_CREDENTIALS (아이디 존재 여부 비노출)")
    void unknownUser() throws Exception {
        mockMvc.perform(login("nobody", PASSWORD))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("아이디는 대소문자를 구분한다 (login_id 컬럼이 utf8mb4_bin)")
    void loginIdIsCaseSensitive() throws Exception {
        mockMvc.perform(login("ADMIN", PASSWORD))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("비활성 계정은 비밀번호가 맞을 때만 ACCOUNT_DISABLED, 틀리면 INVALID_CREDENTIALS")
    void disabledAccount() throws Exception {
        mockMvc.perform(login("staff9", PASSWORD))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));

        mockMvc.perform(login("staff9", "wrong-password"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("빈 아이디는 400 VALIDATION_FAILED와 항목별 오류")
    void blankLoginId() throws Exception {
        mockMvc.perform(login("", PASSWORD))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("loginId"));
    }

    @Test
    @DisplayName("CSRF 토큰 없이 로그인하면 403 FORBIDDEN (JSON)")
    void loginWithoutCsrf() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson("admin", PASSWORD)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("로그인하지 않고 /me를 부르면 401 UNAUTHORIZED (JSON)")
    void meWithoutLogin() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("로그아웃하면 204, 세션이 무효화되고 XSRF-TOKEN 쿠키가 지워진다")
    void logout() throws Exception {
        MvcResult result = mockMvc.perform(login("staff1", PASSWORD)).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);

        mockMvc.perform(withCsrf(post("/api/auth/logout").session(session)))
            .andExpect(status().isNoContent())
            .andExpect(cookie().maxAge("XSRF-TOKEN", 0));

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("로그인하지 않고 로그아웃하면 401")
    void logoutWithoutLogin() throws Exception {
        mockMvc.perform(withCsrf(post("/api/auth/logout")))
            .andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder login(String loginId, String password) throws Exception {
        return withCsrf(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(loginJson(loginId, password)));
    }

    // 브라우저처럼 XSRF-TOKEN 쿠키를 받아, 쿠키와 X-XSRF-TOKEN 헤더에 함께 싣는다.
    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder) throws Exception {
        Cookie xsrf = mockMvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return builder.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    private static String loginJson(String loginId, String password) {
        return "{\"loginId\":\"" + loginId + "\",\"password\":\"" + password + "\"}";
    }
}

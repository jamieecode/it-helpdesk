package com.jaewan.helpdesk;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 통합 테스트 공통: 시드 계정으로 로그인한 세션과, 브라우저와 같은 방식의 CSRF 헤더.
 * spring-security-test의 csrf()는 쓰지 않는다. 필터의 저장소를 세션 기반으로 바꿔 csrf.spa() 설정을 검증하지 못하고,
 * 같은 컨텍스트를 쓰는 다른 테스트까지 오염시킨다.
 */
public final class ApiTestClient {

    // V2 시드의 모든 계정 비밀번호
    public static final String PASSWORD = "test1234!";

    private final MockMvc mockMvc;

    public ApiTestClient(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    public MockHttpSession loginAs(String loginId) throws Exception {
        return (MockHttpSession) mockMvc.perform(withCsrf(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loginId\":\"" + loginId + "\",\"password\":\"" + PASSWORD + "\"}")))
            .andExpect(status().isOk())
            .andReturn().getRequest().getSession(false);
    }

    // XSRF-TOKEN 쿠키를 받아, 쿠키와 X-XSRF-TOKEN 헤더에 함께 싣는다.
    public MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder) throws Exception {
        Cookie xsrf = mockMvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return builder.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    // 로그인한 세션으로 JSON 본문을 보내는 변경 요청 (POST·PUT 등)
    public MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, MockHttpSession session,
                                              String body) throws Exception {
        return withCsrf(builder.session(session).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}

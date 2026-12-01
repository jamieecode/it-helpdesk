package com.jaewan.helpdesk.auth;

import com.jaewan.helpdesk.common.ErrorCode;
import com.jaewan.helpdesk.common.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 필터 단계(컨트롤러 도착 전)에서 난 401·403을 ErrorResponse 형식으로 쓴다.
 * 보안 필터는 DispatcherServlet 앞에서 돌기 때문에 @RestControllerAdvice가 잡지 못한다.
 */
@Component
@RequiredArgsConstructor
public class SecurityErrorResponder implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final JsonMapper jsonMapper;

    // 로그인하지 않은 상태로 보호된 API를 부른 경우
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        write(response, ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getMessage());
    }

    // 권한 부족 또는 CSRF 토큰 누락·불일치
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        String message = accessDeniedException instanceof CsrfException
            ? "보안 토큰이 없거나 만료되었습니다. 화면을 새로고침해 주세요."
            : ErrorCode.FORBIDDEN.getMessage();
        write(response, ErrorCode.FORBIDDEN, message);
    }

    private void write(HttpServletResponse response, ErrorCode errorCode, String message) throws IOException {
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getWriter(), ErrorResponse.of(errorCode, message));
    }
}

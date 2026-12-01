package com.jaewan.helpdesk.auth;

import com.jaewan.helpdesk.common.BusinessException;
import com.jaewan.helpdesk.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.logout.CompositeLogoutHandler;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Service;

/**
 * formLogin 필터 대신 직접 처리하는 JSON 로그인.
 * 필터가 해 주던 세 가지(세션 ID 교체, CSRF 토큰 교체, SecurityContext 저장)를 여기서 직접 한다.
 */
@Service
public class LoginService {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;
    private final LogoutHandler logoutHandler;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

    public LoginService(
        AuthenticationManager authenticationManager,
        SecurityContextRepository securityContextRepository,
        CsrfTokenRepository csrfTokenRepository
    ) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;

        SecurityContextLogoutHandler contextLogoutHandler = new SecurityContextLogoutHandler();
        contextLogoutHandler.setSecurityContextRepository(securityContextRepository);
        this.logoutHandler = new CompositeLogoutHandler(
            new CsrfLogoutHandler(csrfTokenRepository), // XSRF-TOKEN 쿠키 삭제
            contextLogoutHandler                        // 세션 무효화, SecurityContext 비우기
        );
    }

    public LoginUser login(LoginRequest loginRequest, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(loginRequest.loginId(), loginRequest.password()));
        } catch (DisabledException e) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        } catch (BadCredentialsException e) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        // 세션 고정 공격 방지: 로그인 전 세션 ID를 공격자가 심어 두었더라도 로그인 후에는 쓸 수 없게 바꾼다.
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        // 로그인 전 CSRF 토큰을 버린다. 클라이언트는 GET /api/auth/csrf로 새 토큰을 받는다.
        csrfTokenRepository.saveToken(null, request, response);

        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        contextHolder.setContext(context);
        // Spring Security 6부터는 자동 저장되지 않는다. 세션에 직접 저장해야 다음 요청에서도 로그인 상태가 유지된다.
        securityContextRepository.saveContext(context, request, response);

        return (LoginUser) authentication.getPrincipal();
    }

    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        logoutHandler.logout(request, response, authentication);
    }
}

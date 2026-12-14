package com.jaewan.helpdesk.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;

@Configuration
@EnableWebSecurity
// 컨트롤러 메서드의 @PreAuthorize로 역할을 확인한다 (openapi의 x-roles와 1:1로 맞춘다).
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        CsrfTokenRepository csrfTokenRepository,
        SecurityContextRepository securityContextRepository,
        SecurityErrorResponder securityErrorResponder
    ) throws Exception {
        http
            // spa(): 토큰을 XSRF-TOKEN 쿠키(JS에서 읽을 수 있음)로 내려주고 X-XSRF-TOKEN 헤더로 받는다.
            // spa()가 내부에서 만드는 것과 같은 저장소를 빈으로 넘겨서, 로그인 때 LoginService가 같은 저장소로 토큰을 교체한다.
            .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
            .securityContext(context -> context.securityContextRepository(securityContextRepository))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                .requestMatchers("/api/**").authenticated()
                // API가 아닌 경로는 배포 때 React 정적 파일과 index.html
                .anyRequest().permitAll())
            .exceptionHandling(exception -> exception
                .authenticationEntryPoint(securityErrorResponder)
                .accessDeniedHandler(securityErrorResponder))
            // 로그인·로그아웃은 AuthController가 JSON으로 처리한다.
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable);
        return http.build();
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    // 시드 데이터의 $2b$ 해시도 그대로 검증된다.
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(
        UserDetailsService userDetailsService,
        PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        // 기본값은 비밀번호를 확인하기 "전"에 비활성 계정을 검사한다. 그러면 비밀번호를 몰라도
        // ACCOUNT_DISABLED 응답으로 비활성(퇴사자) 아이디를 알아낼 수 있으므로, 비밀번호가 맞은 "뒤"로 옮긴다.
        provider.setPreAuthenticationChecks(user -> { });
        provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        return new ProviderManager(provider);
    }
}

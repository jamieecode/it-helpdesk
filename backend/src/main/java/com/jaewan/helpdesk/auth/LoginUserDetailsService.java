package com.jaewan.helpdesk.auth;

import com.jaewan.helpdesk.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String loginId) {
        return userRepository.findWithDepartmentByLoginId(loginId)
            .map(LoginUser::from)
            // DaoAuthenticationProvider가 이 예외를 BadCredentialsException으로 바꾼다.
            // 그래서 없는 아이디와 틀린 비밀번호가 같은 응답이 되어 아이디 존재 여부가 드러나지 않는다.
            .orElseThrow(() -> new UsernameNotFoundException("사용자를 찾을 수 없습니다."));
    }
}

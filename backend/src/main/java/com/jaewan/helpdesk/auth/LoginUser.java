package com.jaewan.helpdesk.auth;

import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import java.util.Collection;
import java.util.List;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * 세션에 저장되는 로그인 사용자. 엔티티(User)를 그대로 넣지 않는 이유:
 * 세션은 직렬화되어 요청 사이에 살아 있으므로, 지연 로딩 프록시나 영속성 컨텍스트에 묶인 객체를 두면 안 된다.
 */
@Getter
public class LoginUser implements UserDetails, CredentialsContainer {

    private final Long id;
    private final String loginId;
    private String password;
    private final String name;
    private final Role role;
    private final String departmentName;
    private final boolean enabled;

    private LoginUser(User user) {
        this.id = user.getId();
        this.loginId = user.getLoginId();
        this.password = user.getEncodedPassword();
        this.name = user.getName();
        this.role = user.getRole();
        this.departmentName = user.getDepartment().getName();
        this.enabled = user.isEnabled();
    }

    public static LoginUser from(User user) {
        return new LoginUser(user);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() {
        return loginId;
    }

    // 인증이 끝나면 ProviderManager가 호출한다. 세션에 비밀번호 해시가 남지 않는다.
    @Override
    public void eraseCredentials() {
        this.password = null;
    }
}

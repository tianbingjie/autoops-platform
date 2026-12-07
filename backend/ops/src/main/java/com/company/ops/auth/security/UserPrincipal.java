package com.company.ops.auth.security;

import com.company.ops.user.entity.User;
import com.company.ops.user.entity.UserStatus;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class UserPrincipal implements UserDetails {
    private final Long id;
    private final String username;
    private final String password;
    private final Set<String> authorities;
    private final boolean enabled;

    private UserPrincipal(Long id, String username, String password, Set<String> authorities, boolean enabled) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.authorities = authorities;
        this.enabled = enabled;
    }

    public static UserPrincipal from(User user) {
        Set<String> authorities = new LinkedHashSet<>();
        authorities.add("INTERACTIVE_LOGIN");
        user.getRoles().forEach(role -> {
            authorities.add("ROLE_" + role.getCode());
            role.getPermissions().forEach(permission -> authorities.add(permission.getCode()));
        });
        return new UserPrincipal(user.getId(), user.getUsername(), user.getPasswordHash(),
                authorities, user.getStatus() == UserStatus.ACTIVE);
    }

    public static UserPrincipal fromApiToken(User user, Set<String> permissions) {
        Set<String> authorities = new LinkedHashSet<>(permissions);
        authorities.add("API_TOKEN");
        return new UserPrincipal(user.getId(), user.getUsername(), "", authorities,
                user.getStatus() == UserStatus.ACTIVE);
    }

    public Long getId() { return id; }
    @Override public String getUsername() { return username; }
    @Override public String getPassword() { return password; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities.stream().map(SimpleGrantedAuthority::new).toList();
    }
}

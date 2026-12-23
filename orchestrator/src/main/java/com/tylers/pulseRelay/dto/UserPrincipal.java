package com.tylers.pulseRelay.dto;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;
import java.util.UUID;

@Getter
public class UserPrincipal extends User {

    private final long id;
    private final UUID publicId;

    public UserPrincipal(long id,UUID publicId,String username, @Nullable String password, Collection<? extends GrantedAuthority> authorities) {
        super(username,password,authorities);
        this.id = id;
        this.publicId = publicId;
    }
    public UserPrincipal(long id,UUID publicId,String username, @Nullable String password, boolean enabled, boolean accountNonExpired, boolean credentialsNonExpired, boolean accountNonLocked, Collection<? extends GrantedAuthority> authorities) {
        super(username, password, enabled, accountNonExpired, credentialsNonExpired, accountNonLocked, authorities);
        this.id = id;
        this.publicId = publicId;
    }
}

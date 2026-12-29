package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.RegisterRequest;
import com.tylers.pulseRelay.enums.Role;
import com.tylers.pulseRelay.models.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapperImpl implements UserMapper{
    @Override
    public User toUser(RegisterRequest request) {
        if(request == null) return null;
        return User.builder()
                .email(request.email())
                .password(request.password())
                .fullName(request.fullName())
                .role(Role.USER)
                .enabled(false)
                .build();
    }
}

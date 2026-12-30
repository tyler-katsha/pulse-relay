package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.RegisterRequest;
import com.tylers.pulseRelay.models.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(target = "role", constant = "USER")
    @Mapping(target = "enabled", constant = "false")
    User toUser(RegisterRequest request);
}

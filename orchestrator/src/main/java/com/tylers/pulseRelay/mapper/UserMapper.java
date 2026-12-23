package com.tylers.pulseRelay.mapper;

import com.tylers.pulseRelay.dto.RegisterRequest;
import com.tylers.pulseRelay.models.User;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface UserMapper {

    User toUser(RegisterRequest request);
}

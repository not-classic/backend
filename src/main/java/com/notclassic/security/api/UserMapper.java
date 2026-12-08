package com.notclassic.security.api;

import com.notclassic.security.api.dto.AuthDtos.AuthResponse;
import com.notclassic.security.api.dto.AuthDtos.UserSummary;
import com.notclassic.security.application.AuthService.AuthResult;
import com.notclassic.security.domain.AppUser;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface UserMapper {

    UserSummary toSummary(AppUser user);

    @Mapping(target = "tokenType", constant = "Bearer")
    @Mapping(target = "expiresIn", source = "expiresInSeconds")
    AuthResponse toResponse(AuthResult result);
}

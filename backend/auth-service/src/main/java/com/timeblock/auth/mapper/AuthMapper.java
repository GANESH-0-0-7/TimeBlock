package com.timeblock.auth.mapper;

import com.timeblock.auth.dto.AuthDtos;
import com.timeblock.auth.entity.PersonalAccessToken;
import com.timeblock.auth.entity.User;

public final class AuthMapper {
    private AuthMapper() {}

    public static AuthDtos.Account account(User u) {
        return new AuthDtos.Account(u.getId(), u.getUsername(), u.getEmail(), u.isEmailVerified(), u.roleNames());
    }

    public static AuthDtos.TokenView token(PersonalAccessToken t) {
        return new AuthDtos.TokenView(t.getId(), t.getName(), t.getPrefix(), t.scopeList(), t.getExpiresAt(),
                t.getLastUsedAt(), t.getCreatedAt());
    }
}

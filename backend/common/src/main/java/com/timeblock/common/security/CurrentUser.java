package com.timeblock.common.security;

import java.util.List;
import java.util.UUID;

public record CurrentUser(UUID id, String username, List<String> roles) {
    public static UUID idOf(CurrentUser user) { return user == null ? null : user.id(); }
}

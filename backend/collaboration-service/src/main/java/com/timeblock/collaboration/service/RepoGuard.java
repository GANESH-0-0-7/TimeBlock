package com.timeblock.collaboration.service;

import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import org.springframework.stereotype.Component;

@Component
public class RepoGuard {
    private final RepositoryClient repositories;

    public RepoGuard(RepositoryClient repositories) { this.repositories = repositories; }

    public RepoAccess require(String owner, String name, CurrentUser user, Permission needed) {
        RepoAccess access = repositories.byName(owner, name, CurrentUser.idOf(user));
        if (access.permission() == Permission.NONE) throw ApiException.notFound("Repository not found");
        if (!access.permission().atLeast(needed)) throw ApiException.forbidden("You do not have " + needed + " access");
        return access;
    }
}

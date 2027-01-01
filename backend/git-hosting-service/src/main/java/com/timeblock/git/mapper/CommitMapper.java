package com.timeblock.git.mapper;

import com.timeblock.git.dto.GitDtos;
import java.util.Arrays;
import org.eclipse.jgit.revwalk.RevCommit;

public final class CommitMapper {
    private CommitMapper() {}

    public static GitDtos.Commit map(RevCommit c) {
        var author = c.getAuthorIdent();
        return new GitDtos.Commit(c.name(), c.getFullMessage().strip(), author.getName(), author.getEmailAddress(),
                author.getWhenAsInstant(), Arrays.stream(c.getParents()).map(p -> p.name()).toList());
    }
}

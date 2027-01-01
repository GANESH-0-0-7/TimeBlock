package com.timeblock.repository.mapper;

import com.timeblock.repository.dto.RepoDtos;
import com.timeblock.repository.entity.Repo;
import com.timeblock.repository.repository.RepoRelations;
import com.timeblock.repository.repository.RepoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RepoMapper {
    private final RepoRelations relations;
    private final RepoRepository repos;
    private final String publicUrl;

    public RepoMapper(RepoRelations relations, RepoRepository repos,
                      @Value("${TIMEBLOCK_PUBLIC_URL:http://localhost:8080}") String publicUrl) {
        this.relations = relations;
        this.repos = repos;
        this.publicUrl = publicUrl;
    }

    public RepoDtos.Repository map(Repo r) {
        // Never reveal the name of a private parent through a fork.
        String parent = r.getForkedFromId() == null ? null : repos.findById(r.getForkedFromId())
                .filter(p -> !p.isPrivateRepo()).map(p -> p.getOwnerName() + "/" + p.getName()).orElse(null);
        return new RepoDtos.Repository(r.getId(), r.getOwnerId(), r.getOwnerName(), r.getName(), r.getDescription(),
                r.isPrivateRepo(), r.getDefaultBranch(), publicUrl + "/" + r.getOwnerName() + "/" + r.getName() + ".git",
                relations.count("repository_stars", r.getId()), relations.forkCount(r.getId()),
                relations.count("repository_watchers", r.getId()), parent, r.getCreatedAt(), r.getUpdatedAt());
    }
}

package com.timeblock.repository.repository;

import com.timeblock.repository.entity.Repo;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

public interface RepoRepository extends JpaRepository<Repo, UUID> {
    Optional<Repo> findByOwnerNameIgnoreCaseAndNameIgnoreCase(String owner, String name);

    /** Repositories visible to the viewer. Pass a random UUID for anonymous viewers. */
    @Query(value = """
            select r.* from repositories r
            where (not r.is_private or r.owner_id = :viewer
                   or exists (select 1 from repository_permissions p where p.repository_id = r.id and p.user_id = :viewer))
              and (:owner = '' or lower(r.owner_name) = lower(:owner))
              and (:q = '' or position(lower(:q) in lower(r.owner_name || '/' || r.name || ' ' || coalesce(r.description, ''))) > 0)
              and (not :mine or r.owner_id = :viewer
                   or exists (select 1 from repository_permissions p where p.repository_id = r.id and p.user_id = :viewer))
            order by r.updated_at desc
            """, countQuery = """
            select count(*) from repositories r
            where (not r.is_private or r.owner_id = :viewer
                   or exists (select 1 from repository_permissions p where p.repository_id = r.id and p.user_id = :viewer))
              and (:owner = '' or lower(r.owner_name) = lower(:owner))
              and (:q = '' or position(lower(:q) in lower(r.owner_name || '/' || r.name || ' ' || coalesce(r.description, ''))) > 0)
              and (not :mine or r.owner_id = :viewer
                   or exists (select 1 from repository_permissions p where p.repository_id = r.id and p.user_id = :viewer))
            """, nativeQuery = true)
    Page<Repo> search(UUID viewer, String owner, String q, boolean mine, Pageable page);
}

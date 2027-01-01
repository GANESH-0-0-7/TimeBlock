package com.timeblock.user.repository;

import com.timeblock.user.entity.Profile;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

public interface ProfileRepository extends JpaRepository<Profile, UUID> {
    Optional<Profile> findByUsernameIgnoreCase(String username);

    Page<Profile> findByUsernameContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(String u, String d, Pageable page);

    @Modifying
    @Query(value = "insert into followers(follower_id, followee_id) values (?1, ?2) on conflict do nothing", nativeQuery = true)
    void follow(UUID follower, UUID followee);

    @Modifying
    @Query(value = "delete from followers where follower_id = ?1 and followee_id = ?2", nativeQuery = true)
    void unfollow(UUID follower, UUID followee);

    @Query(value = "select count(*) from followers where followee_id = ?1", nativeQuery = true)
    long followerCount(UUID id);

    @Query(value = "select count(*) from followers where follower_id = ?1", nativeQuery = true)
    long followingCount(UUID id);

    @Query(value = "select exists(select 1 from followers where follower_id = ?1 and followee_id = ?2)", nativeQuery = true)
    boolean follows(UUID follower, UUID followee);

    @Query(value = "select p.username from followers f join user_profiles p on p.user_id = f.follower_id where f.followee_id = ?1 order by p.username limit 200", nativeQuery = true)
    List<String> followerNames(UUID id);

    @Query(value = "select p.username from followers f join user_profiles p on p.user_id = f.followee_id where f.follower_id = ?1 order by p.username limit 200", nativeQuery = true)
    List<String> followingNames(UUID id);
}

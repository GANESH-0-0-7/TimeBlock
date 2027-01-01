package com.timeblock.auth.repository;

import com.timeblock.auth.entity.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);
    @Modifying @Query("update RefreshToken t set t.revokedAt = current_timestamp where t.familyId = :familyId and t.revokedAt is null")
    void revokeFamily(UUID familyId);
    @Modifying @Query("update RefreshToken t set t.revokedAt = current_timestamp where t.userId = :userId and t.revokedAt is null")
    void revokeUser(UUID userId);
}

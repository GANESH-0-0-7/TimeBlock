package com.timeblock.auth.repository;

import com.timeblock.auth.entity.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface PersonalAccessTokenRepository extends JpaRepository<PersonalAccessToken, UUID> {
    Optional<PersonalAccessToken> findByTokenHash(String tokenHash);
    List<PersonalAccessToken> findByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(UUID userId);
}

package com.timeblock.auth.repository;

import com.timeblock.auth.entity.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface OneTimeTokenRepository extends JpaRepository<OneTimeToken, UUID> {
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<OneTimeToken> findByTokenHashAndPurpose(String tokenHash, OneTimeToken.Purpose purpose);
}

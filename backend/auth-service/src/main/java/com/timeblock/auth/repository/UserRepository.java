package com.timeblock.auth.repository;

import com.timeblock.auth.entity.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByUsernameIgnoreCase(String username);
    Optional<User> findByEmailIgnoreCase(String email);
    @Query("select u from User u where lower(u.email) in :emails")
    List<User> findByEmails(Collection<String> emails);
}

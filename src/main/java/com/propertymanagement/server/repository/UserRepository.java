package com.propertymanagement.server.repository;

import com.propertymanagement.server.domain.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for the users table. */
public interface UserRepository extends JpaRepository<User, Long> {

    /** Exact (case-sensitive) username lookup used by the login flow. */
    Optional<User> findByUsername(String username);

    /** Uniqueness pre-check for self-service registration (email column is unique). */
    boolean existsByEmail(String email);
}

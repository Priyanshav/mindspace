package com.mindspace.users;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    /**
     * Finds a user by email address.
     *
     * <p><b>Pass an already-lowercased address.</b> Addresses are stored
     * lowercased by {@code AuthService.normalizeEmail}, and a unique index on
     * {@code lower(email)} stops mixed-case duplicates from existing. Passing a
     * mixed-case string here would simply find nothing.
     */
    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);
}

package com.mindspace.exercises;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserStreakRepository extends JpaRepository<UserStreak, UserStreak.UserStreakId> {

    default Optional<UserStreak> findFor(UUID userId, String streakType) {
        return findById(new UserStreak.UserStreakId(userId, streakType));
    }
}

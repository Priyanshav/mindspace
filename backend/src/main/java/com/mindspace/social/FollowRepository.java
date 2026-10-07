package com.mindspace.social;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FollowRepository extends JpaRepository<Follow, Follow.FollowId> {

    long countByIdFolloweeUserId(UUID followeeUserId);

    long countByIdFollowerUserId(UUID followerUserId);
}

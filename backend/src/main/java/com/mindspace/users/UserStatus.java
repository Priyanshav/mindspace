package com.mindspace.users;

/** Account lifecycle state. Matches the users.status CHECK constraint. */
public enum UserStatus {
    ACTIVE,
    SUSPENDED,
    DELETED
}

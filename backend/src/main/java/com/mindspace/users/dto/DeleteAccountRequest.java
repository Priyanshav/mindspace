package com.mindspace.users.dto;

/**
 * Confirmation sent when deleting the signed-in user's own account.
 *
 * @param password current password to confirm deletion, may be null for
 *                 accounts created without a password
 */
public record DeleteAccountRequest(String password) {
}

package com.propertymanagement.server.service;

/**
 * The identity Google reported for a completed authorization-code exchange
 * (see GoogleAuthService.exchangeCode).
 *
 * Accounts are matched by email; subject is Google's stable account id,
 * kept for future account linking.
 */
public record GoogleProfile(String subject, String email) {
}

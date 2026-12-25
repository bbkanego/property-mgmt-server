package com.propertymanagement.server.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/auth/register — self-service account creation.
 *
 * The username size limit mirrors the users table column; the minimum keeps
 * throwaway accounts out. Email is optional (the column is nullable and
 * unique) but validated when present. The password floor matches what the
 * client enforces, and the ceiling is BCrypt's 72-byte input limit.
 *
 * Note: the role is NOT part of this body — self-registration always
 * creates APPLICANT accounts (see AuthService.register). Staff roles are
 * provisioned by an administrator via db/data.sql.
 */
public record RegisterRequest(
        @NotBlank @Size(min = 3, max = 64) String username,
        @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 72) String password) {
}

package com.abc.icbtc.security;

import com.abc.icbtc.domain.DocumentVisibility;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Role checks for knowledge-document access control.
 * Enforced in the service layer so it applies no matter which endpoint
 * reaches the service (JSON ingest, file upload, list, detail, retrieval).
 * SecurityConfig is intentionally untouched.
 *
 * <p>When there is no authenticated user (a background seeder, an agent
 * running outside a request), every check denies: restricted documents
 * are never visible without an authenticated privileged role.
 */
public final class DocumentAccess {

    /** Roles allowed to see {@link DocumentVisibility#RESTRICTED} documents. */
    private static final Set<String> RESTRICTED_VIEWER_ROLES =
            Set.of("ROLE_ADMINISTRATOR", "ROLE_COMPLIANCE_OFFICER");

    /** Roles allowed to ingest knowledge documents. */
    private static final Set<String> INGEST_ROLES = Set.of(
            "ROLE_ADMINISTRATOR", "ROLE_SOLUTION_ARCHITECT", "ROLE_DATA_ENGINEER");

    private DocumentAccess() {
        // Utility class.
    }

    /** Whether the current user may see RESTRICTED documents. */
    public static boolean canViewRestricted() {
        return hasAnyRole(RESTRICTED_VIEWER_ROLES);
    }

    /** Whether the current user may ingest knowledge documents. */
    public static boolean canIngest() {
        return hasAnyRole(INGEST_ROLES);
    }

    /** Whether the current user may see the given document. */
    public static boolean canView(DocumentVisibility visibility) {
        return visibility != DocumentVisibility.RESTRICTED || canViewRestricted();
    }

    /** Throws 403 unless the current user may see the given document. */
    public static void requireView(DocumentVisibility visibility) {
        if (!canView(visibility)) {
            throw new AccessDeniedException(
                    "This document is restricted to administrators and compliance officers");
        }
    }

    /** Throws 403 unless the current user may ingest knowledge documents. */
    public static void requireIngest() {
        if (!canIngest()) {
            throw new AccessDeniedException(
                    "Only administrators, solution architects and data engineers "
                    + "may ingest knowledge documents");
        }
    }

    private static boolean hasAnyRole(Set<String> roles) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> roles.contains(authority.getAuthority()));
    }
}

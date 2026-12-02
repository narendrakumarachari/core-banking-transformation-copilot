package com.abc.icbtc.domain;

/**
 * Who may see a knowledge document.
 *
 * <ul>
 *   <li>{@code GENERAL} — visible to every authenticated user (the
 *       default; all documents seeded before are GENERAL).</li>
 *   <li>{@code RESTRICTED} — visible only to ADMINISTRATOR and
 *       COMPLIANCE_OFFICER, in the document list, the document detail,
 *       and Knowledge Assistant retrieval.</li>
 * </ul>
 */
public enum DocumentVisibility {
    GENERAL,
    RESTRICTED
}

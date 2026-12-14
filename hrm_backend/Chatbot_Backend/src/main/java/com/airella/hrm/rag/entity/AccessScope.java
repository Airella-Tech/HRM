package com.airella.hrm.rag.entity;

import java.util.Locale;

/**
 * Who may read a document's content. Member 2 filters retrieval with this value.
 * ALL_EMPLOYEES = every employee, HR and admin; HR_ONLY = HR_MANAGER and ADMIN; ADMIN_ONLY = ADMIN.
 */
public enum AccessScope {
    ALL_EMPLOYEES, HR_ONLY, ADMIN_ONLY;

    public static AccessScope parse(String value) {
        if (value == null || value.isBlank()) return ALL_EMPLOYEES;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new com.airella.hrm.rag.exception.DocumentValidationException(
                    "Invalid access scope. Use ALL_EMPLOYEES, HR_ONLY or ADMIN_ONLY.");
        }
    }
}

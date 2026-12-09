package com.smartdup.duplicatepersistence;

/** Explicit opt-in execution modes for the CLI runner. */
public enum DuplicatePersistenceMode {
    DRY_RUN,
    PERSIST;

    public static DuplicatePersistenceMode parse(String value) {
        if (value == null || value.isBlank()) {
            return DRY_RUN;
        }
        return valueOf(value.trim().toUpperCase().replace('-', '_'));
    }
}

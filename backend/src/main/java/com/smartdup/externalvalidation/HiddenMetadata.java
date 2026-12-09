package com.smartdup.externalvalidation;

/**
 * Synthetic metadata used only for internal sampling and identity governance.
 * Instances are never serialized into reviewer artifacts.
 */
public record HiddenMetadata(
        boolean syntheticPositive,
        boolean seedDuplicate,
        Long originalId,
        long identityGroupId) {
}

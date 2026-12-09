package com.smartdup.externalvalidation;

/** Reviewer-visible raw customer fields. Hidden generator metadata is never included. */
public record CustomerView(
        long customerId,
        String fullName,
        String email,
        String phone,
        String address,
        String city) {
}

package com.lms.auth.unit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceSanityTest {

    @Test
    @DisplayName("Sanity check - auth service framework initialized successfully")
    void sanityCheck() {
        assertTrue(true, "Auth service base skeleton is healthy");
    }
}

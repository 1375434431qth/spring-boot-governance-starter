package com.qintianhong.governance.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class DigestUtilsTest {

    @Test
    void md5IsStable() {
        assertEquals(DigestUtils.md5("governance"), DigestUtils.md5("governance"));
    }

    @Test
    void differentArgsProduceDifferentDigest() {
        assertNotEquals(DigestUtils.argsDigest(new Object[]{1L, "a"}),
                DigestUtils.argsDigest(new Object[]{2L, "a"}));
    }

    @Test
    void nullArgsAreHandled() {
        assertEquals(DigestUtils.md5("empty"), DigestUtils.argsDigest(null));
        assertEquals(DigestUtils.md5("empty"), DigestUtils.argsDigest(new Object[0]));
    }
}

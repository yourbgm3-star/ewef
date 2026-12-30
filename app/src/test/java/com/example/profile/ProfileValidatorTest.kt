package com.example.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidatorTest {

    @Test
    fun usernameValidation_enforcesSixCharRuleAndOwnerMeException() {
        // Regular users must be >= 6 chars
        assertNull(ProfileValidator.validateUsername("azizbek_dev", "other@gmail.com"))
        assertNull(ProfileValidator.validateUsername("@Student_2026", "other@gmail.com"))
        assertEquals("azizbek_01", ProfileValidator.normalizeUsernameInput("@Azizbek_01"))

        assertEquals("Kamida 6 ta belgi", ProfileValidator.validateUsername("", "other@gmail.com"))
        assertEquals("Kamida 6 ta belgi", ProfileValidator.validateUsername("abcde", "other@gmail.com"))
        assertEquals("Kamida 6 ta belgi", ProfileValidator.validateUsername("a".repeat(25), "other@gmail.com"))
        assertEquals("Kamida 6 ta belgi", ProfileValidator.validateUsername("bad-user!", "other@gmail.com"))

        // Reserved 'me' blocked for all other emails
        assertEquals("Bu nom band", ProfileValidator.validateUsername("me", "other@gmail.com"))
        assertEquals("Bu nom band", ProfileValidator.validateUsername("@me", ""))
        assertEquals("Bu nom band", ProfileValidator.validateUsername("admin", "yourbgm3@gmail.com"))

        // Exclusive owner exception
        assertNull(ProfileValidator.validateUsername("me", "yourbgm3@gmail.com"))
        assertNull(ProfileValidator.validateUsername("@me", "YOURBGM3@GMAIL.COM"))
        assertEquals("Kamida 6 ta belgi", ProfileValidator.validateUsername("abc", "yourbgm3@gmail.com"))
    }

    @Test
    fun fullNameAndBioValidation_enforceBounds() {
        assertNotNull(ProfileValidator.validateFullName("   "))
        assertNotNull(ProfileValidator.validateFullName("A"))
        assertNull(ProfileValidator.validateFullName("Azizbek Karimov"))
        assertEquals(150, ProfileValidator.sanitizeBio("x".repeat(220)).length)
    }

    @Test
    fun urlAndPlaceholderChecks_blockUnsafeSchemes() {
        assertTrue(ProfileValidator.isPlaceholderValue("YOUR_SUPABASE_URL"))
        assertTrue(ProfileValidator.isPlaceholderValue("YOUR_SUPABASE_ANON_KEY"))
        assertTrue(ProfileValidator.isPlaceholderValue("   "))
        assertFalse(ProfileValidator.isPlaceholderValue("https://demo.supabase.co"))

        assertTrue(ProfileValidator.isValidHttpsUrl("https://demo.supabase.co/storage/v1/object/public/avatars/u1/avatar.webp"))
        assertFalse(ProfileValidator.isValidHttpsUrl("http://insecure.example.com/a.webp"))
        assertFalse(ProfileValidator.isValidHttpsUrl("javascript:alert(1)"))
        assertFalse(ProfileValidator.isValidHttpsUrl("data:image/webp;base64,abc"))
        assertFalse(ProfileValidator.isValidHttpsUrl("not-a-url"))
    }

    @Test
    fun cacheBuster_appendsAndReplacesTimestampCleanly() {
        val base = "https://demo.supabase.co/storage/v1/object/public/avatars/u1/avatar.webp"
        val first = ProfileValidator.appendCacheBuster(base, 1000L)
        assertEquals("$base?t=1000", first)

        val second = ProfileValidator.appendCacheBuster(first, 2000L)
        assertEquals("$base?t=2000", second)

        val withOtherQuery = "$base?download=1&t=100"
        assertEquals("$base?download=1&t=3000", ProfileValidator.appendCacheBuster(withOtherQuery, 3000L))
    }

    @Test
    fun formatSizeKb_roundsSensibly() {
        assertEquals(0, ProfileValidator.formatSizeKb(0))
        assertEquals(1, ProfileValidator.formatSizeKb(120))
        assertEquals(54, ProfileValidator.formatSizeKb(54 * 1024))
    }

    @Test
    fun privilegedSupabaseKey_blocksSecretAndAllowsPublic() {
        assertTrue(ProfileValidator.isPrivilegedSupabaseKey("sb_secret_example"))
        assertTrue(ProfileValidator.isPrivilegedSupabaseKey("sbp_example"))
        assertTrue(ProfileValidator.isPrivilegedSupabaseKey("service_role_key"))
        assertFalse(ProfileValidator.isPrivilegedSupabaseKey("sb_publishable_example"))
        assertFalse(ProfileValidator.isPrivilegedSupabaseKey("eyJhbGciOiJIUzI1NiJ9.payload.sig"))
    }
}

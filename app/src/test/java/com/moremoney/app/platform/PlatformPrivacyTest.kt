package com.moremoney.app.platform

import androidx.biometric.BiometricManager.Authenticators
import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformPrivacyTest {
    @Test
    fun modernAndroidRequiresStrongBiometricsOrDeviceCredential() {
        val expected = Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL
        assertEquals(expected, PlatformPrivacy.unlockAuthenticators(30))
        assertEquals(expected, PlatformPrivacy.unlockAuthenticators(35))
    }

    @Test
    fun legacyAndroidRetainsCompatibleBiometricsAndCredentialFallback() {
        val expected = Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL
        assertEquals(expected, PlatformPrivacy.unlockAuthenticators(26))
        assertEquals(expected, PlatformPrivacy.unlockAuthenticators(29))
    }
}

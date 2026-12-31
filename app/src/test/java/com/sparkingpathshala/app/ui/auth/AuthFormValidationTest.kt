package com.sparkingpathshala.app.ui.auth

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuthFormValidationTest {

    @Test
    fun `validateSignupPassword requires length letter and digit`() {
        assertNotNull(AuthViewModel.validateSignupPassword("short1", "short1"))
        assertNotNull(AuthViewModel.validateSignupPassword("onlyletters", "onlyletters"))
        assertNotNull(AuthViewModel.validateSignupPassword("12345678", "12345678"))
        assertNotNull(AuthViewModel.validateSignupPassword("ValidPass1", "Mismatch1"))
        assertNull(AuthViewModel.validateSignupPassword("ValidPass1", "ValidPass1"))
    }

    @Test
    fun `validateAdmissionRegistration checks required fields and consent`() {
        assertNotNull(
            AuthViewModel.validateAdmissionRegistration("", "9876543210", "a@b.com", "Class 10", true)
        )
        assertNotNull(
            AuthViewModel.validateAdmissionRegistration("Aarav", "12345", "a@b.com", "Class 10", true)
        )
        assertNotNull(
            AuthViewModel.validateAdmissionRegistration("Aarav", "9876543210", "bad-email", "Class 10", true)
        )
        assertNotNull(
            AuthViewModel.validateAdmissionRegistration("Aarav", "9876543210", "a@b.com", "Class 10", false)
        )
        assertNull(
            AuthViewModel.validateAdmissionRegistration("Aarav", "9876543210", "a@b.com", "Class 10", true)
        )
    }

    @Test
    fun `validateAiCourseRegistration enforces dob parent mobile email and both consents`() {
        assertNotNull(
            AuthViewModel.validateAiCourseRegistration(
                studentName = "Riya",
                dateOfBirth = "",
                parentName = "Rajesh",
                mobile = "9876543210",
                email = "riya@example.com",
                classSelection = "Class 9",
                privacyAccepted = true,
                dataConsentAccepted = true
            )
        )
        assertNotNull(
            AuthViewModel.validateAiCourseRegistration(
                studentName = "Riya",
                dateOfBirth = "10/05/2012",
                parentName = "",
                mobile = "9876543210",
                email = "riya@example.com",
                classSelection = "Class 9",
                privacyAccepted = true,
                dataConsentAccepted = true
            )
        )
        assertNotNull(
            AuthViewModel.validateAiCourseRegistration(
                studentName = "Riya",
                dateOfBirth = "10/05/2012",
                parentName = "Rajesh",
                mobile = "9876543210",
                email = "riya@example.com",
                classSelection = "Class 9",
                privacyAccepted = true,
                dataConsentAccepted = false
            )
        )
        assertNull(
            AuthViewModel.validateAiCourseRegistration(
                studentName = "Riya",
                dateOfBirth = "10/05/2012",
                parentName = "Rajesh",
                mobile = "9876543210",
                email = "riya@example.com",
                classSelection = "Class 9",
                privacyAccepted = true,
                dataConsentAccepted = true
            )
        )
    }

    @Test
    fun `validateCoachingAdmissionFull checks mobile score and terms`() {
        assertNotNull(
            AuthViewModel.validateCoachingAdmissionFull(
                studentName = "Aarav",
                dob = "2010-05-10",
                fatherName = "Rajesh",
                motherName = "Sunita",
                classSelection = "Class 10",
                schoolName = "DAV Public",
                permanentAddress = "Faridabad 121003",
                mobile = "5123456789", // Invalid Indian mobile start digit
                altMobile = "",
                email = "aarav@example.com",
                marksheetValue = "88.5",
                termsAccepted = true
            )
        )
        assertNotNull(
            AuthViewModel.validateCoachingAdmissionFull(
                studentName = "Aarav",
                dob = "2010-05-10",
                fatherName = "Rajesh",
                motherName = "Sunita",
                classSelection = "Class 10",
                schoolName = "DAV Public",
                permanentAddress = "Faridabad 121003",
                mobile = "9876543210",
                altMobile = "",
                email = "aarav@example.com",
                marksheetValue = "105", // Over 100
                termsAccepted = true
            )
        )
        assertNull(
            AuthViewModel.validateCoachingAdmissionFull(
                studentName = "Aarav",
                dob = "2010-05-10",
                fatherName = "Rajesh",
                motherName = "Sunita",
                classSelection = "Class 11 & 12, PCM",
                schoolName = "DAV Public",
                permanentAddress = "Faridabad 121003",
                mobile = "9876543210",
                altMobile = "8383967339",
                email = "aarav@example.com",
                marksheetValue = "91.2",
                termsAccepted = true
            )
        )
    }

    @Test
    fun `resendVerificationRateLimiter allows max 2 requests per minute`() {
        var nowMs = 10_000L
        val limiter = AuthViewModel.Companion.ResendVerificationRateLimiter(
            maxPerWindow = 2,
            windowMs = 60_000L,
            clockMs = { nowMs }
        )
        // First 2 attempts allowed immediately
        org.junit.Assert.assertEquals(0, limiter.tryAcquireOrWaitSeconds())
        nowMs += 5_000L
        org.junit.Assert.assertEquals(0, limiter.tryAcquireOrWaitSeconds())

        // 3rd attempt within 60s blocked with remaining wait seconds
        nowMs += 10_000L
        val waitSec = limiter.tryAcquireOrWaitSeconds()
        org.junit.Assert.assertEquals(45, waitSec)

        // Once 60s passes since the 1st request, 1 slot frees up
        nowMs = 70_000L
        org.junit.Assert.assertEquals(0, limiter.tryAcquireOrWaitSeconds())
        // 4th attempt is still blocked until the 2nd request ages out
        org.junit.Assert.assertEquals(5, limiter.tryAcquireOrWaitSeconds())
    }
}

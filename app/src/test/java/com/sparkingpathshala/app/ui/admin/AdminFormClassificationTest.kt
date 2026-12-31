package com.sparkingpathshala.app.ui.admin

import com.sparkingpathshala.app.data.remote.AdminAdmissionItem
import com.sparkingpathshala.app.data.remote.EnquiryInfo
import com.sparkingpathshala.app.data.repository.parseAdminAdmissionsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminFormClassificationTest {

    @Test
    fun `isAiCourseAdmission separates AI course and admission forms accurately`() {
        val aiByType = AdminAdmissionItem(
            id = "1",
            formType = "ai_course",
            referenceCode = "SP-1001"
        )
        val aiByRefPrefix = AdminAdmissionItem(
            id = "2",
            formType = "",
            referenceCode = "AI-2026-01"
        )
        val aiBySlot = AdminAdmissionItem(
            id = "3",
            formType = null,
            preferredSlot = "Saturday 5 PM"
        )
        val admission = AdminAdmissionItem(
            id = "4",
            formType = "admission",
            referenceCode = "ADM-2026-01",
            fatherName = "Rajesh Kumar"
        )
        val admissionBlank = AdminAdmissionItem(
            id = "5",
            formType = "",
            referenceCode = "SP-2002",
            schoolName = "DPS"
        )

        assertTrue(isAiCourseAdmission(aiByType))
        assertTrue(isAiCourseAdmission(aiByRefPrefix))
        assertTrue(isAiCourseAdmission(aiBySlot))
        assertFalse(isAiCourseAdmission(admission))
        assertFalse(isAiCourseAdmission(admissionBlank))
    }

    @Test
    fun `classifyEnquiry separates enquiries, admission, and AI course submissions`() {
        val aiBySubject = EnquiryInfo(
            id = "1",
            name = "Aarav",
            email = "aarav@example.com",
            mobile = "9876543210",
            classSelection = "Class 9",
            subject = "Free Weekly AI Course",
            message = "Interested in batch",
            status = "pending",
            createdAt = "2026-12-31T10:00:00Z"
        )
        val aiByMessage = EnquiryInfo(
            id = "2",
            name = "Diya",
            email = "diya@example.com",
            mobile = "9876543211",
            classSelection = "Class 8",
            subject = "Course",
            message = "type=free_ai_course slot=Sunday",
            status = "pending",
            createdAt = "2026-12-31T10:05:00Z"
        )
        val admissionBySubject = EnquiryInfo(
            id = "3",
            name = "Rohan",
            email = "rohan@example.com",
            mobile = "9876543212",
            classSelection = "Class 11 (PCM)",
            subject = "Admission Registration",
            message = "Applying for PCM",
            status = "pending",
            createdAt = "2026-12-31T10:10:00Z"
        )
        val admissionByMessage = EnquiryInfo(
            id = "4",
            name = "Meera",
            email = "meera@example.com",
            mobile = "9876543213",
            classSelection = "Class 10",
            subject = null,
            message = "admission_registration form submitted",
            status = "pending",
            createdAt = "2026-12-31T10:15:00Z"
        )
        val generalEnquiry = EnquiryInfo(
            id = "5",
            name = "Kabir",
            email = "kabir@example.com",
            mobile = "9876543214",
            classSelection = "Class 12",
            subject = "Fee structure",
            message = "What are the batch timings?",
            status = "contacted",
            createdAt = "2026-12-31T10:20:00Z"
        )

        assertEquals(EnquiryTabCategory.AI_COURSE, classifyEnquiry(aiBySubject))
        assertEquals(EnquiryTabCategory.AI_COURSE, classifyEnquiry(aiByMessage))
        assertEquals(EnquiryTabCategory.ADMISSION, classifyEnquiry(admissionBySubject))
        assertEquals(EnquiryTabCategory.ADMISSION, classifyEnquiry(admissionByMessage))
        assertEquals(EnquiryTabCategory.ENQUIRIES, classifyEnquiry(generalEnquiry))
    }

    @Test
    fun `parseAdminAdmissionsJson parses live applications and registrations payloads`() {
        val admissionsJson = """
            {
              "applications": [
                {
                  "id": "adm_1",
                  "reference_code": "SP/2026/001",
                  "student_name": "Priya Sharma",
                  "class": "Class 11 (PCM)",
                  "email": "priya@example.com",
                  "mobile": "9876543210",
                  "status": "pending"
                }
              ],
              "total": 1
            }
        """.trimIndent()

        val aiJson = """
            {
              "registrations": [
                {
                  "id": "ai_1",
                  "reference_code": "SPAI/2026/12/0001",
                  "student_name": "Arjun Verma",
                  "class": "Class 9",
                  "email": "arjun@example.com",
                  "email_verified_at": "2026-12-31T10:15:00Z",
                  "preferred_slot": "Saturday 5 PM",
                  "status": "pending"
                }
              ],
              "total": 1
            }
        """.trimIndent()

        val admissions = parseAdminAdmissionsJson(admissionsJson, "admission")
        assertEquals(1, admissions.size)
        assertEquals("adm_1", admissions[0].id)
        assertEquals("Class 11 (PCM)", admissions[0].classSelection)
        assertEquals("admission", admissions[0].formType)
        assertFalse(isAiCourseAdmission(admissions[0]))

        val aiRegs = parseAdminAdmissionsJson(aiJson, "ai_course")
        assertEquals(1, aiRegs.size)
        assertEquals("ai_1", aiRegs[0].id)
        assertEquals("Class 9", aiRegs[0].classSelection)
        assertEquals("2026-12-31T10:15:00Z", aiRegs[0].emailVerifiedAt)
        assertEquals("ai_course", aiRegs[0].formType)
        assertTrue(isAiCourseAdmission(aiRegs[0]))
    }
}

package com.sparkingpathshala.app.data.remote

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Test

class MockInterceptorTest {

    @Test
    fun testPendingStudentsEndpoint() {
        val client = OkHttpClient.Builder()
            .addInterceptor(MockInterceptor(useMock = true))
            .build()

        val request = Request.Builder()
            .url("https://api.sparkingpathshala.in/api/admin/pending-students")
            .build()

        val response = client.newCall(request).execute()
        val bodyString = response.body.string()
        
        assertTrue(response.isSuccessful)
        assertTrue(bodyString.contains("Harish Chander"))
        assertTrue(bodyString.contains("Kavita Roy"))
    }
}

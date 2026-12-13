package com.sparkingpathshala.app.data.repository

import com.sparkingpathshala.app.data.local.AttendanceEntity
import com.sparkingpathshala.app.data.local.FeeEntity
import com.sparkingpathshala.app.data.local.ResultEntity
import com.sparkingpathshala.app.data.remote.InitializePaymentRequest
import com.sparkingpathshala.app.data.remote.TransactionResponse
import com.sparkingpathshala.app.data.remote.VerifyPaymentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException

/**
 * Coordinates academic dashboard sync and student fee, result, attendance, and UPI verification flows.
 */
internal class AcademicRepositoryDelegate(
    private val support: RepositorySupport,
    private val onUnauthorizedLogout: suspend () -> Unit
) {
    private val api = support.api

    suspend fun syncDashboard(): Result<Unit> = withContext(Dispatchers.IO) {
        support.dashboardSyncMutex.withLock {
            val now = System.currentTimeMillis()
            if (now - support.lastDashboardSyncTime < 15_000L) {
                return@withContext Result.success(Unit)
            }
            try {
                val user = support.userDao.getUserDirect() ?: return@withContext Result.success(Unit)
                val uid = user.id
                val token = support.getAuthToken()
                if (token.isEmpty()) return@withContext Result.success(Unit)

                val response = support.retryWithExponentialBackoff { api.getStudentDashboard(token, limit = 100) }

                val fees = response.fees.map {
                    FeeEntity(
                        id = it.id,
                        title = "${it.month} School Fee",
                        amount = it.totalDue,
                        dueDate = it.paymentDate,
                        isPaid = it.status.equals("Paid", ignoreCase = true),
                        paidDate = it.paymentDate,
                        receiptUrl = it.transactionRefNo ?: "",
                        status = it.status,
                        month = it.month,
                        amountPaid = it.amountPaid,
                        adjustedAmount = it.adjustedAmount,
                        remarks = it.remarks,
                        paymentMode = it.paymentMode,
                        userId = uid
                    )
                }
                support.feeDao.replaceAllFees(uid, fees)

                val results = response.results.map {
                    ResultEntity(
                        id = it.id,
                        subject = it.subject,
                        marksObtained = it.marksObtained,
                        maxMarks = it.maxMarks,
                        examType = "Evaluation",
                        date = it.examDate,
                        userId = uid
                    )
                }
                support.resultDao.replaceAllResults(uid, results)

                val attendance = response.attendance.map {
                    AttendanceEntity(
                        date = it.date,
                        isPresent = it.status.equals("Present", ignoreCase = true),
                        remarks = it.status,
                        userId = uid
                    )
                }
                support.attendanceDao.replaceAllAttendance(uid, attendance)

                support.lastDashboardSyncTime = System.currentTimeMillis()
                Result.success(Unit)
            } catch (e: Exception) {
                if (e is HttpException && e.code() == 401) {
                    try {
                        onUnauthorizedLogout()
                    } catch (_: Exception) {}
                    Result.failure(Exception("Session expired. Please log in again."))
                } else {
                    support.safeFailure(e, "Failed to sync academic dashboard.")
                }
            }
        }
    }

    fun getFees(): Flow<List<FeeEntity>> = support.activeUserFlow(emptyList()) { user ->
        support.feeDao.getFeesFlow(user.id)
    }

    fun getResults(): Flow<List<ResultEntity>> = support.activeUserFlow(emptyList()) { user ->
        support.resultDao.getResultsFlow(user.id)
    }

    fun getAttendance(): Flow<List<AttendanceEntity>> = support.activeUserFlow(emptyList()) { user ->
        support.attendanceDao.getAttendanceFlow(user.id)
    }

    suspend fun initializePayment(month: String, amount: Double): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.initializePayment(token, InitializePaymentRequest(month, amount))
            Result.success(response.txnRefId)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun verifyPayment(txnRefId: String, utrNumber: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.verifyPayment(token, VerifyPaymentRequest(txnRefId, utrNumber))
            support.lastDashboardSyncTime = 0L
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getStudentTransactions(): Result<List<TransactionResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getStudentTransactions(token)
            Result.success(response)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }
}

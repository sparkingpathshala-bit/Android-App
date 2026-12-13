package com.sparkingpathshala.app.security

import android.app.Activity
import android.content.Context
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityException
import com.google.android.play.core.integrity.StandardIntegrityManager
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityDialogRequest
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityDialogRequest.StandardIntegrityResponse.ExceptionDetails
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityDialogRequest.StandardIntegrityResponse.TokenResponse
import com.google.android.play.core.integrity.model.IntegrityDialogResponseCode
import com.google.android.play.core.integrity.model.IntegrityDialogTypeCode
import com.google.android.play.core.integrity.model.StandardIntegrityErrorCode
import com.sparkingpathshala.app.BuildConfig
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Coordinates Google Play Integrity API Standard requests for high-risk mutations
 * (authentication, payments, graded quiz submissions, account deletion, admin operations).
 *
 * Includes bounded re-warming on `INTEGRITY_TOKEN_PROVIDER_INVALID` (at most 5 warm-ups per minute)
 * and Play remediation dialog triggers (`GET_INTEGRITY`, `GET_LICENSED`).
 */
object PlayIntegrityManager {

    const val MAX_WARMUPS_PER_MINUTE: Int = 5
    private const val WARMUP_WINDOW_MS: Long = 60_000L

    sealed interface AttestationResult {
        data class Token(val token: String, val requestHash: String) : AttestationResult
        data class Unavailable(val reason: String, val requestHash: String) : AttestationResult
    }

    sealed interface RemediationRequest {
        val typeCode: Int

        data class FromException(
            val exception: StandardIntegrityException,
            override val typeCode: Int
        ) : RemediationRequest

        data class FromToken(
            val integrityToken: StandardIntegrityManager.StandardIntegrityToken,
            override val typeCode: Int
        ) : RemediationRequest
    }

    internal class WarmUpRateLimiter(
        private val maxPerWindow: Int = MAX_WARMUPS_PER_MINUTE,
        private val windowMs: Long = WARMUP_WINDOW_MS,
        private val clockMs: () -> Long = System::currentTimeMillis
    ) {
        private val timestamps = ArrayDeque<Long>()

        @Synchronized
        fun tryAcquire(): Boolean {
            val now = clockMs()
            while (timestamps.isNotEmpty() && now - timestamps.first() >= windowMs) {
                timestamps.removeFirst()
            }
            if (timestamps.size >= maxPerWindow) return false
            timestamps.addLast(now)
            return true
        }

        @Synchronized
        fun reset() {
            timestamps.clear()
        }
    }

    internal sealed interface TokenFetchOutcome {
        data class Success(val token: String) : TokenFetchOutcome
        data class Failure(
            val errorCode: Int?,
            val message: String,
            val remediableException: StandardIntegrityException? = null
        ) : TokenFetchOutcome
    }

    @Volatile
    private var tokenProvider: StandardIntegrityManager.StandardIntegrityTokenProvider? = null

    @Volatile
    private var latestIntegrityToken: StandardIntegrityManager.StandardIntegrityToken? = null

    private val warmUpRateLimiter = WarmUpRateLimiter()

    private val _remediationEvents = MutableSharedFlow<RemediationRequest>(extraBufferCapacity = 1)
    val remediationEvents: SharedFlow<RemediationRequest> = _remediationEvents.asSharedFlow()

    /**
     * Computes a deterministic SHA-256 requestHash bound to the HTTP method, route, and payload reference.
     */
    fun computeActionRequestHash(action: String, subjectId: String, payloadRef: String): String {
        val raw = "$action|$subjectId|$payloadRef"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun isSensitiveEndpoint(method: String, encodedPath: String): Boolean {
        if (method.equals("GET", ignoreCase = true)) return false
        return encodedPath.contains("api/auth/login") ||
            encodedPath.contains("api/auth/delete-account") ||
            encodedPath.contains("api/payments/") ||
            encodedPath.contains("api/student/quiz/submit") ||
            encodedPath.contains("api/admin/")
    }

    fun warmUp(context: Context, cloudProjectNumber: Long = BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER) {
        if (cloudProjectNumber <= 0L) return
        if (!warmUpRateLimiter.tryAcquire()) return
        try {
            val appContext = context.applicationContext ?: context
            val manager = IntegrityManagerFactory.createStandard(appContext)
            val request = StandardIntegrityManager.PrepareIntegrityTokenRequest.builder()
                .setCloudProjectNumber(cloudProjectNumber)
                .build()
            manager.prepareIntegrityToken(request)
                .addOnSuccessListener { provider ->
                    tokenProvider = provider
                }
        } catch (_: Throwable) {
            // Unavailable on devices without Play Services or in local test environments
        }
    }

    internal suspend fun executeWithProviderInvalidRecovery(
        requestHash: String,
        hasProvider: () -> Boolean,
        prepareProvider: suspend () -> Boolean,
        requestToken: suspend () -> TokenFetchOutcome,
        onInvalidateProvider: () -> Unit,
        onRemediation: (StandardIntegrityException, Int) -> Unit = { _, _ -> }
    ): AttestationResult {
        if (!hasProvider() && !prepareProvider()) {
            return AttestationResult.Unavailable("StandardIntegrityTokenProvider unavailable", requestHash)
        }

        val firstOutcome = requestToken()
        if (firstOutcome is TokenFetchOutcome.Success) {
            return AttestationResult.Token(firstOutcome.token, requestHash)
        }

        val failure = firstOutcome as TokenFetchOutcome.Failure
        if (failure.errorCode == StandardIntegrityErrorCode.INTEGRITY_TOKEN_PROVIDER_INVALID) {
            onInvalidateProvider()
            if (prepareProvider()) {
                val retryOutcome = requestToken()
                if (retryOutcome is TokenFetchOutcome.Success) {
                    return AttestationResult.Token(retryOutcome.token, requestHash)
                }
                val retryFailure = retryOutcome as TokenFetchOutcome.Failure
                retryFailure.remediableException?.let { ex ->
                    onRemediation(ex, resolveDialogTypeCode(ex))
                }
                return AttestationResult.Unavailable(retryFailure.message, requestHash)
            }
            return AttestationResult.Unavailable("Integrity provider re-warm rate limited or unavailable", requestHash)
        }

        failure.remediableException?.let { ex ->
            onRemediation(ex, resolveDialogTypeCode(ex))
        }
        return AttestationResult.Unavailable(failure.message, requestHash)
    }

    internal fun resolveDialogTypeCode(exception: StandardIntegrityException): Int {
        return when (exception.errorCode) {
            StandardIntegrityErrorCode.APP_NOT_INSTALLED -> IntegrityDialogTypeCode.GET_LICENSED
            else -> IntegrityDialogTypeCode.GET_INTEGRITY
        }
    }

    suspend fun attestAction(
        context: Context,
        action: String,
        subjectId: String,
        payloadRef: String,
        cloudProjectNumber: Long = BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER
    ): AttestationResult {
        val requestHash = computeActionRequestHash(action, subjectId, payloadRef)
        if (cloudProjectNumber <= 0L) {
            return AttestationResult.Unavailable("PLAY_INTEGRITY_PROJECT_NUMBER not configured", requestHash)
        }

        return executeWithProviderInvalidRecovery(
            requestHash = requestHash,
            hasProvider = { tokenProvider != null },
            prepareProvider = {
                prepareProviderSync(context, cloudProjectNumber) != null
            },
            requestToken = {
                val provider = tokenProvider
                    ?: return@executeWithProviderInvalidRecovery TokenFetchOutcome.Failure(
                        errorCode = null,
                        message = "StandardIntegrityTokenProvider unavailable"
                    )
                requestFromProvider(provider, requestHash)
            },
            onInvalidateProvider = {
                tokenProvider = null
            },
            onRemediation = { ex, typeCode ->
                _remediationEvents.tryEmit(RemediationRequest.FromException(ex, typeCode))
            }
        )
    }

    /**
     * Triggers Play Integrity's remediation dialog (`GET_INTEGRITY` or `GET_LICENSED`) from an active [Activity].
     */
    fun launchRemediationDialog(
        activity: Activity,
        request: RemediationRequest,
        cloudProjectNumber: Long = BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER
    ) {
        try {
            val manager = IntegrityManagerFactory.createStandard(activity.applicationContext)
            val responseDetails = when (request) {
                is RemediationRequest.FromToken -> TokenResponse(request.integrityToken)
                is RemediationRequest.FromException -> ExceptionDetails(request.exception)
            }
            val dialogReq = StandardIntegrityDialogRequest.builder()
                .setActivity(activity)
                .setTypeCode(request.typeCode)
                .setStandardIntegrityResponse(responseDetails)
                .build()
            manager.showDialog(dialogReq).addOnSuccessListener { resultCode ->
                if (resultCode == IntegrityDialogResponseCode.DIALOG_SUCCESSFUL) {
                    tokenProvider = null
                    warmUp(activity.applicationContext, cloudProjectNumber)
                }
            }
        } catch (_: Throwable) {
            // Remediation unavailable on devices without Play Store
        }
    }

    /**
     * Requests a `GET_LICENSED` or `GET_INTEGRITY` dialog on the latest issued token when backend
     * verdict inspection asks for user remediation.
     */
    fun requestTokenDialogRemediation(typeCode: Int = IntegrityDialogTypeCode.GET_LICENSED): Boolean {
        val token = latestIntegrityToken ?: return false
        return _remediationEvents.tryEmit(RemediationRequest.FromToken(token, typeCode))
    }

    private suspend fun requestFromProvider(
        provider: StandardIntegrityManager.StandardIntegrityTokenProvider,
        requestHash: String
    ): TokenFetchOutcome {
        return withTimeoutOrNull(1500L) {
            suspendCancellableCoroutine { cont ->
                try {
                    val tokenReq = StandardIntegrityManager.StandardIntegrityTokenRequest.builder()
                        .setRequestHash(requestHash)
                        .build()
                    provider.request(tokenReq)
                        .addOnSuccessListener { response ->
                            latestIntegrityToken = response
                            if (cont.isActive) {
                                cont.resume(TokenFetchOutcome.Success(response.token()))
                            }
                        }
                        .addOnFailureListener { err ->
                            val integrityEx = err as? StandardIntegrityException
                            val remediable = if (integrityEx?.isRemediable == true) integrityEx else null
                            if (cont.isActive) {
                                cont.resume(
                                    TokenFetchOutcome.Failure(
                                        errorCode = integrityEx?.errorCode,
                                        message = err.message ?: "Integrity request failed",
                                        remediableException = remediable
                                    )
                                )
                            }
                        }
                } catch (t: Throwable) {
                    if (cont.isActive) {
                        cont.resume(
                            TokenFetchOutcome.Failure(
                                errorCode = (t as? StandardIntegrityException)?.errorCode,
                                message = t.message ?: "Integrity exception"
                            )
                        )
                    }
                }
            }
        } ?: TokenFetchOutcome.Failure(errorCode = null, message = "Integrity request timed out")
    }

    /**
     * Synchronous bounded attestation helper for OkHttp background dispatcher threads.
     * Avoids `runBlocking` event-loop bridges inside network interceptors.
     */
    fun attestActionBlocking(
        context: Context,
        action: String,
        subjectId: String,
        payloadRef: String,
        cloudProjectNumber: Long = BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER
    ): AttestationResult {
        val requestHash = computeActionRequestHash(action, subjectId, payloadRef)
        if (cloudProjectNumber <= 0L) {
            return AttestationResult.Unavailable("PLAY_INTEGRITY_PROJECT_NUMBER not configured", requestHash)
        }

        if (tokenProvider == null) {
            prepareProviderLatch(context, cloudProjectNumber)
        }
        val provider = tokenProvider
            ?: return AttestationResult.Unavailable("StandardIntegrityTokenProvider unavailable", requestHash)

        val firstOutcome = requestFromProviderLatch(provider, requestHash)
        if (firstOutcome is TokenFetchOutcome.Success) {
            return AttestationResult.Token(firstOutcome.token, requestHash)
        }

        val failure = firstOutcome as TokenFetchOutcome.Failure
        if (failure.errorCode == StandardIntegrityErrorCode.INTEGRITY_TOKEN_PROVIDER_INVALID) {
            tokenProvider = null
            val rewarmed = prepareProviderLatch(context, cloudProjectNumber)
            if (rewarmed != null) {
                val retryOutcome = requestFromProviderLatch(rewarmed, requestHash)
                if (retryOutcome is TokenFetchOutcome.Success) {
                    return AttestationResult.Token(retryOutcome.token, requestHash)
                }
                val retryFailure = retryOutcome as TokenFetchOutcome.Failure
                retryFailure.remediableException?.let { ex ->
                    _remediationEvents.tryEmit(RemediationRequest.FromException(ex, resolveDialogTypeCode(ex)))
                }
                return AttestationResult.Unavailable(retryFailure.message, requestHash)
            }
            return AttestationResult.Unavailable("Integrity provider re-warm rate limited or unavailable", requestHash)
        }

        failure.remediableException?.let { ex ->
            _remediationEvents.tryEmit(RemediationRequest.FromException(ex, resolveDialogTypeCode(ex)))
        }
        return AttestationResult.Unavailable(failure.message, requestHash)
    }

    private fun requestFromProviderLatch(
        provider: StandardIntegrityManager.StandardIntegrityTokenProvider,
        requestHash: String
    ): TokenFetchOutcome {
        val latch = CountDownLatch(1)
        var outcome: TokenFetchOutcome = TokenFetchOutcome.Failure(errorCode = null, message = "Integrity request timed out")
        try {
            val tokenReq = StandardIntegrityManager.StandardIntegrityTokenRequest.builder()
                .setRequestHash(requestHash)
                .build()
            provider.request(tokenReq)
                .addOnSuccessListener { response ->
                    latestIntegrityToken = response
                    outcome = TokenFetchOutcome.Success(response.token())
                    latch.countDown()
                }
                .addOnFailureListener { err ->
                    val integrityEx = err as? StandardIntegrityException
                    val remediable = if (integrityEx?.isRemediable == true) integrityEx else null
                    outcome = TokenFetchOutcome.Failure(
                        errorCode = integrityEx?.errorCode,
                        message = err.message ?: "Integrity request failed",
                        remediableException = remediable
                    )
                    latch.countDown()
                }
            latch.await(1500L, TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            outcome = TokenFetchOutcome.Failure(
                errorCode = (t as? StandardIntegrityException)?.errorCode,
                message = t.message ?: "Integrity exception"
            )
        }
        return outcome
    }

    private fun prepareProviderLatch(
        context: Context,
        cloudProjectNumber: Long
    ): StandardIntegrityManager.StandardIntegrityTokenProvider? {
        if (!warmUpRateLimiter.tryAcquire()) return null
        val latch = CountDownLatch(1)
        var resolved: StandardIntegrityManager.StandardIntegrityTokenProvider? = null
        try {
            val appContext = context.applicationContext ?: context
            val manager = IntegrityManagerFactory.createStandard(appContext)
            val req = StandardIntegrityManager.PrepareIntegrityTokenRequest.builder()
                .setCloudProjectNumber(cloudProjectNumber)
                .build()
            manager.prepareIntegrityToken(req)
                .addOnSuccessListener { provider ->
                    tokenProvider = provider
                    resolved = provider
                    latch.countDown()
                }
                .addOnFailureListener {
                    latch.countDown()
                }
            latch.await(1500L, TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
            // Unavailable without Play Services
        }
        return resolved
    }

    private suspend fun prepareProviderSync(
        context: Context,
        cloudProjectNumber: Long
    ): StandardIntegrityManager.StandardIntegrityTokenProvider? {
        if (!warmUpRateLimiter.tryAcquire()) return null
        return withTimeoutOrNull(1500L) {
            suspendCancellableCoroutine { cont ->
                try {
                    val appContext = context.applicationContext ?: context
                    val manager = IntegrityManagerFactory.createStandard(appContext)
                    val req = StandardIntegrityManager.PrepareIntegrityTokenRequest.builder()
                        .setCloudProjectNumber(cloudProjectNumber)
                        .build()
                    manager.prepareIntegrityToken(req)
                        .addOnSuccessListener { provider ->
                            tokenProvider = provider
                            if (cont.isActive) cont.resume(provider)
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
}

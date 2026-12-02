package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class AppCheckDiagnostics(
    val initialized: Boolean = false,
    val providerMode: String = "UNCONFIGURED",
    val projectId: String = "",
    val applicationId: String = "",
    val hasConfiguredDebugToken: Boolean = false,
    val debugTokenSource: String = "NONE",
    val recaptchaSiteKeyPresent: Boolean = false,
    val initError: String? = null
)

private object AppCheckStateHolder {
    val lock = Any()

    @Volatile
    var isProviderInstalled: Boolean = false

    @Volatile
    var lastAppliedDebugToken: String? = null

    @Volatile
    var diagnostics: AppCheckDiagnostics = AppCheckDiagnostics()
}

fun getAppCheckDiagnostics(): AppCheckDiagnostics = AppCheckStateHolder.diagnostics

fun configureAppCheck(context: Context, intent: Intent?) {
    val appContext = context.applicationContext ?: context
    synchronized(AppCheckStateHolder.lock) {
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }

            val firebaseApp = FirebaseApp.getInstance()
            val options = firebaseApp.options
            val configuredProjectId = options.projectId.orEmpty()
            val configuredAppId = options.applicationId

            val expectedProjectId = runCatching {
                appContext.getString(R.string.project_id)
            }.getOrDefault("")
            if (expectedProjectId.isNotBlank() && configuredProjectId != expectedProjectId) {
                Log.e(
                    TAG,
                    "Firebase project mismatch: options.projectId=$configuredProjectId, expected=$expectedProjectId"
                )
            }

            if (BuildConfig.DEBUG) {
                val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().orEmpty()
                val devBuildDebugToken = BuildConfig.APPCHECK_DEBUG_TOKEN.trim()
                val effectiveDebugToken = intentDebugToken.ifEmpty { devBuildDebugToken }
                val hasConfiguredToken = effectiveDebugToken.isNotEmpty()
                val tokenSource = when {
                    intentDebugToken.isNotEmpty() -> "INTENT_EXTRA"
                    devBuildDebugToken.isNotEmpty() -> "DEV_BUILD_CONFIG"
                    AppCheckStateHolder.lastAppliedDebugToken != null -> AppCheckStateHolder.diagnostics.debugTokenSource
                    else -> "DEVICE_LOCAL_GENERATED"
                }
                val tokenChanged = hasConfiguredToken &&
                    effectiveDebugToken != AppCheckStateHolder.lastAppliedDebugToken

                if (hasConfiguredToken) {
                    val prefs = appContext.getSharedPreferences(
                        "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
                        Context.MODE_PRIVATE
                    )
                    // Synchronous commit() is mandatory so DebugAppCheckProvider reads the secret immediately.
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, effectiveDebugToken)
                        .commit()
                    AppCheckStateHolder.lastAppliedDebugToken = effectiveDebugToken
                    Log.d(TAG, "App Check debug secret persisted from $tokenSource.")
                } else if (!AppCheckStateHolder.isProviderInstalled) {
                    Log.w(
                        TAG,
                        "No FIREBASE_APPCHECK_DEBUG_TOKEN in launch Intent or debug .env; DebugAppCheckProvider will use device-local debug UUID."
                    )
                }

                if (!AppCheckStateHolder.isProviderInstalled || tokenChanged) {
                    FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    AppCheckStateHolder.isProviderInstalled = true
                    Log.d(
                        TAG,
                        "DebugAppCheckProviderFactory installed (project=$configuredProjectId, appId=$configuredAppId, source=$tokenSource)."
                    )
                }

                AppCheckStateHolder.diagnostics = AppCheckDiagnostics(
                    initialized = true,
                    providerMode = "DEBUG_PROVIDER",
                    projectId = configuredProjectId,
                    applicationId = configuredAppId,
                    hasConfiguredDebugToken = hasConfiguredToken || AppCheckStateHolder.lastAppliedDebugToken != null,
                    debugTokenSource = tokenSource,
                    recaptchaSiteKeyPresent = true,
                    initError = null
                )
            } else {
                val resId = appContext.resources.getIdentifier(
                    RECAPTCHA_SITE_KEY_RES,
                    "string",
                    appContext.packageName
                )
                val siteKey = if (resId != 0) appContext.getString(resId).trim() else ""

                if (siteKey.isNotEmpty()) {
                    if (!AppCheckStateHolder.isProviderInstalled) {
                        FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                        )
                        AppCheckStateHolder.isProviderInstalled = true
                        Log.d(
                            TAG,
                            "RecaptchaAppCheckProviderFactory installed (project=$configuredProjectId, appId=$configuredAppId)."
                        )
                    }
                    AppCheckStateHolder.diagnostics = AppCheckDiagnostics(
                        initialized = true,
                        providerMode = "RECAPTCHA_ENTERPRISE",
                        projectId = configuredProjectId,
                        applicationId = configuredAppId,
                        hasConfiguredDebugToken = false,
                        debugTokenSource = "RECAPTCHA_ENTERPRISE",
                        recaptchaSiteKeyPresent = true,
                        initError = null
                    )
                } else {
                    val missingMsg = "Release App Check failed: recaptcha_site_key string resource is missing or blank."
                    Log.e(TAG, missingMsg)
                    AppCheckStateHolder.diagnostics = AppCheckDiagnostics(
                        initialized = false,
                        providerMode = "UNCONFIGURED",
                        projectId = configuredProjectId,
                        applicationId = configuredAppId,
                        hasConfiguredDebugToken = false,
                        debugTokenSource = "UNCONFIGURED",
                        recaptchaSiteKeyPresent = false,
                        initError = missingMsg
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Firebase App Check", e)
            AppCheckStateHolder.diagnostics = AppCheckStateHolder.diagnostics.copy(
                initialized = false,
                initError = e.localizedMessage ?: e.toString()
            )
        }
    }
}

internal fun readLocalDebugSecretForDiagnostics(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return runCatching {
        val appContext = context.applicationContext ?: context
        val firebaseApp = FirebaseApp.getInstance()
        val prefs = appContext.getSharedPreferences(
            "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

fun isAppCheckError(throwable: Throwable): Boolean {
    val fullMessage = generateSequence(throwable) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" | ")
        .lowercase()
    return fullMessage.contains("app check") ||
        fullMessage.contains("appcheck") ||
        fullMessage.contains("attestation") ||
        (fullMessage.contains("403") && fullMessage.contains("token")) ||
        fullMessage.contains("to access this model, you must enforce firebase app check")
}

fun isTransientModelOverloadError(throwable: Throwable): Boolean {
    if (isAppCheckError(throwable)) return false
    val fullMessage = generateSequence(throwable) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" | ")
        .lowercase()
    return fullMessage.contains("high demand") ||
        fullMessage.contains("spikes in demand") ||
        fullMessage.contains("overloaded") ||
        fullMessage.contains("temporarily unavailable") ||
        fullMessage.contains("service unavailable") ||
        fullMessage.contains("deadline exceeded") ||
        fullMessage.contains("503") ||
        fullMessage.contains("try again later")
}

fun formatFirebaseAiError(context: Context?, throwable: Throwable): String {
    val rootMessage = generateSequence(throwable) { it.cause }
        .mapNotNull { it.message?.takeIf { msg -> msg.isNotBlank() } }
        .lastOrNull()
        ?: throwable.localizedMessage
        ?: "Firebase AI request failed."

    if (!isAppCheckError(throwable)) {
        val lower = rootMessage.lowercase()
        return when {
            isTransientModelOverloadError(throwable) ->
                "Gemini AI servers are temporarily experiencing high traffic. Your Firebase App Check connection is working—please wait a few seconds and tap Retry. ($rootMessage)"
            lower.contains("genai config not found") ->
                "Firebase AI Logic is not enabled for this Firebase project yet. Enable AI Logic in Firebase Console -> AI Services -> AI Logic, or verify project configuration. ($rootMessage)"
            lower.contains("api key") && lower.contains("403") ->
                "Firebase API key restriction blocked Firebase AI Logic. Allow Firebase AI Logic API (firebasevertexai.googleapis.com) in Google Cloud Console API restrictions. ($rootMessage)"
            else -> rootMessage
        }
    }

    val diag = getAppCheckDiagnostics()
    val projectInfo = if (diag.projectId.isNotBlank()) {
        "Project: ${diag.projectId}, App ID: ${diag.applicationId}"
    } else {
        "Package: ${context?.packageName ?: "unknown"}"
    }

    if (!diag.initialized && !diag.initError.isNullOrBlank()) {
        return "App Check configuration error ($projectInfo): ${diag.initError}"
    }

    return if (BuildConfig.DEBUG) {
        val localSecret = context?.let { readLocalDebugSecretForDiagnostics(it) }
        if (!diag.hasConfiguredDebugToken) {
            val tokenHint = if (localSecret != null) {
                "Device debug UUID: $localSecret. "
            } else {
                ""
            }
            "Firebase App Check token is invalid ($projectInfo). ${tokenHint}Standalone debug builds cannot read tokens directly from Firebase Console unless injected via AI Studio Streaming Emulator, adb Intent extra, or debug-only FIREBASE_APPCHECK_DEBUG_TOKEN in .env/Secrets. Register the Device debug UUID above in Firebase Console -> App Check -> Apps -> Manage debug tokens."
        } else {
            "Firebase App Check token is invalid ($projectInfo, source=${diag.debugTokenSource}). The configured debug token was rejected by Firebase App Check. Verify the token matches Firebase Console -> App Check -> Apps -> Manage debug tokens for this Android App ID and check Replay Protection under App Check -> APIs -> Firebase AI Logic."
        }
    } else {
        "Firebase App Check token is invalid in release build ($projectInfo). Verify reCAPTCHA Enterprise key (recaptcha_site_key) in Firebase Console -> App Check -> Apps and ensure Play Integrity / reCAPTCHA Enterprise attestation is linked."
    }
}

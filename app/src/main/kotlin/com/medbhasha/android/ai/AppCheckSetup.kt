package com.medbhasha.android.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.medbhasha.android.BuildConfig

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val META_PREFS = "medbhasha_appcheck_meta"
private const val KEY_HARNESS_TOKEN_SAVED = "harness_debug_token_saved"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Configures Firebase App Check before Compose UI, ViewModels, or Firebase AI calls.
 *
 * - In AI Studio Streaming Emulator / CI debug runs where FIREBASE_APPCHECK_DEBUG_TOKEN is
 *   passed via launch Intent, persists the debug token synchronously via commit() and installs
 *   DebugAppCheckProviderFactory.
 * - On real physical Android phones running an exported debug or release APK (no harness Intent
 *   debug token), installs RecaptchaAppCheckProviderFactory using the provisioned recaptcha_site_key
 *   so Gemini Vision OCR works reliably without "Firebase App Check token is invalid" errors.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val appCheck = FirebaseAppCheck.getInstance()

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            val metaPrefs = context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE,
            )

            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures token is written before DebugAppCheckProviderFactory reads it
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                metaPrefs.edit()
                    .putBoolean(KEY_HARNESS_TOKEN_SAVED, true)
                    .commit()
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance(),
                )
                Log.d(TAG, "App Check debug secret configured from Intent; DebugAppCheckProviderFactory installed.")
            } else if (metaPrefs.getBoolean(KEY_HARNESS_TOKEN_SAVED, false) &&
                !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()
            ) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance(),
                )
                Log.d(TAG, "Reusing persisted harness debug token with DebugAppCheckProviderFactory.")
            } else {
                // Real physical device launch without harness debug token -> use provisioned reCAPTCHA Enterprise
                val siteKey = resolveRecaptchaSiteKey(context)
                if (!siteKey.isNullOrBlank()) {
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                    )
                    Log.d(TAG, "Real-device debug launch: RecaptchaAppCheckProviderFactory installed.")
                } else {
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance(),
                    )
                    Log.w(TAG, "No debug token or recaptcha_site_key found; fallback DebugAppCheckProviderFactory installed.")
                }
            }
        } else {
            val siteKey = resolveRecaptchaSiteKey(context)
            if (!siteKey.isNullOrBlank()) {
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey),
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName,
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId).trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
}

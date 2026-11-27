package com.example.data.config

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.example.data.local.VoxAppPreferences
import com.example.data.local.VoxPreferencesStore
import com.example.i18n.VoxLanguage
import com.example.voice.RemoteVoiceHealthState
import com.example.voice.RemoteVoiceHealthStatus
import com.example.voice.TtsVoiceStatus

enum class VoxEnvironmentMode(
    val label: String,
    val summary: String
) {
    DEMO_ISOLATED(
        label = "Demo Mode (Sample Data Active)",
        summary = "Sample recovery data is active for walkthroughs. Keep personal patient records separate and verify Firebase configuration before clinical rollout."
    ),
    DEVELOPMENT_UNCONFIGURED(
        label = "Development / Unconfigured",
        summary = "Placeholder Firebase or unprovisioned backend configuration detected. Live cloud sign-in, Firestore sync, and Gemini cannot run until configured."
    ),
    PRODUCTION_CONFIGURED(
        label = "Production Config Detected",
        summary = "Non-placeholder Firebase configuration is present. Verify release signing, App Check, Firestore rules, and on-device voice packs before release."
    )
}

enum class IntegrationBadgeState(val label: String) {
    CONFIGURED("Configured"),
    EXTERNAL_REDIRECT("External redirect implemented"),
    DEVICE_VERIFICATION_REQUIRED("Device verification required"),
    NEEDS_VERIFICATION("Needs verification"),
    NOT_CONFIGURED("Not configured"),
    NOT_DEPLOYED("Not deployed"),
    UNPROVISIONED("Not provisioned")
}

data class IntegrationStatusItem(
    val id: String,
    val name: String,
    val status: IntegrationBadgeState,
    val detail: String
)

data class VoxConfigInput(
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val isDebugBuild: Boolean,
    val projectId: String,
    val googleAppId: String,
    val googleApiKey: String,
    val defaultWebClientId: String,
    val firestoreDatabaseId: String,
    val recaptchaSiteKey: String,
    val mapsApiKey: String,
    val isSignedIn: Boolean,
    val isUsingOfflineCache: Boolean,
    val isSampleDataActive: Boolean,
    val preferences: VoxAppPreferences,
    val remoteVoiceHealth: RemoteVoiceHealthStatus,
    val isSpeechRecognitionSupported: Boolean,
    val ttsReady: Boolean,
    val ttsLanguageStatus: TtsVoiceStatus,
    val voiceOutputLanguage: VoxLanguage
)

data class VoxConfigReport(
    val environmentMode: VoxEnvironmentMode,
    val hasPlaceholderFirebase: Boolean,
    val hasPlaceholderOAuth: Boolean,
    val hasPlaceholderMapsKey: Boolean,
    val hasValidRemoteVoiceUrl: Boolean,
    val hasPlaceholderRemoteVoiceUrl: Boolean,
    val blockingProductionWarnings: List<String>,
    val items: List<IntegrationStatusItem>
) {
    val isAuthGuardrailTriggered: Boolean
        get() = hasPlaceholderFirebase || hasPlaceholderOAuth
}

object VoxConfigValidator {

    fun captureInput(
        context: Context,
        isSignedIn: Boolean = false,
        isUsingOfflineCache: Boolean = false,
        isSampleDataActive: Boolean = true,
        preferences: VoxAppPreferences = VoxAppPreferences(),
        remoteVoiceHealth: RemoteVoiceHealthStatus = RemoteVoiceHealthStatus(),
        isSpeechRecognitionSupported: Boolean = false,
        ttsReady: Boolean = false,
        ttsLanguageStatus: TtsVoiceStatus = TtsVoiceStatus.UNINITIALIZED
    ): VoxConfigInput {
        return VoxConfigInput(
            packageName = context.packageName,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            isDebugBuild = BuildConfig.DEBUG,
            projectId = googleServiceString(context, "project_id"),
            googleAppId = googleServiceString(context, "google_app_id"),
            googleApiKey = googleServiceString(context, "google_api_key"),
            defaultWebClientId = googleServiceString(context, "default_web_client_id"),
            firestoreDatabaseId = safeString(context) { context.getString(R.string.firestore_database_id) },
            recaptchaSiteKey = safeString(context) { context.getString(R.string.recaptcha_site_key) },
            mapsApiKey = runCatching { BuildConfig.MAPS_API_KEY }.getOrDefault(""),
            isSignedIn = isSignedIn,
            isUsingOfflineCache = isUsingOfflineCache,
            isSampleDataActive = isSampleDataActive,
            preferences = preferences,
            remoteVoiceHealth = remoteVoiceHealth,
            isSpeechRecognitionSupported = isSpeechRecognitionSupported,
            ttsReady = ttsReady,
            ttsLanguageStatus = ttsLanguageStatus,
            voiceOutputLanguage = preferences.voiceOutputLanguage
        )
    }

    fun evaluate(input: VoxConfigInput): VoxConfigReport {
        val projectId = input.projectId.trim()
        val appId = input.googleAppId.trim()
        val apiKey = input.googleApiKey.trim()
        val webClientId = input.defaultWebClientId.trim()
        val dbId = input.firestoreDatabaseId.trim()
        val recaptchaKey = input.recaptchaSiteKey.trim()
        val mapsKey = input.mapsApiKey.trim()
        val remoteUrl = input.preferences.remoteVoiceBackendUrl.trim()

        val placeholderProject = projectId.isBlank() ||
            projectId.equals("remixed-project-id", ignoreCase = true) ||
            projectId.contains("placeholder", ignoreCase = true)
        val placeholderApp = appId.isBlank() ||
            appId.contains("remixedappid", ignoreCase = true) ||
            appId.startsWith("1:1234567890:")
        val placeholderApiKey = apiKey.isBlank() ||
            apiKey.equals("remixed-api-key", ignoreCase = true) ||
            apiKey.contains("placeholder", ignoreCase = true)
        val hasPlaceholderFirebase = placeholderProject || placeholderApp || placeholderApiKey

        val hasPlaceholderOAuth = webClientId.isBlank() ||
            webClientId.contains("examplewebclientid", ignoreCase = true) ||
            webClientId.startsWith("1234567890-") ||
            !webClientId.endsWith(".apps.googleusercontent.com")

        val hasPlaceholderMapsKey = mapsKey.isBlank() ||
            mapsKey.equals("YOUR_GOOGLE_MAPS_API_KEY", ignoreCase = true) ||
            mapsKey.contains("placeholder", ignoreCase = true)

        val hasValidRemoteUrl = VoxPreferencesStore.isValidRemoteBackendUrl(remoteUrl)
        val hasPlaceholderRemoteUrl = remoteUrl.isNotBlank() &&
            VoxPreferencesStore.isPlaceholderOrTestBackendUrl(remoteUrl)

        val environmentMode = when {
            input.isSampleDataActive -> VoxEnvironmentMode.DEMO_ISOLATED
            hasPlaceholderFirebase || hasPlaceholderOAuth -> VoxEnvironmentMode.DEVELOPMENT_UNCONFIGURED
            else -> VoxEnvironmentMode.PRODUCTION_CONFIGURED
        }

        val warnings = buildList {
            if (hasPlaceholderFirebase) {
                add("Placeholder Google Services configuration detected (`remixed-project-id`). Live Firebase Auth, Firestore, and Gemini cannot connect until `app/google-services.json` is replaced via Firebase provisioning.")
            }
            if (hasPlaceholderOAuth) {
                add("OAuth Web Client ID is a template placeholder. Register Android package `${input.packageName}` plus release/debug SHA-1 and SHA-256 certificates in Firebase Console.")
            }
            if (dbId.isBlank() || dbId == "(default)") {
                add("Named Firestore database ID is missing (`firestore_database_id`).")
            }
            if (recaptchaKey.isBlank()) {
                add("Firebase App Check site key (`recaptcha_site_key`) is missing.")
            }
            if (remoteUrl.isNotBlank() && !hasValidRemoteUrl) {
                add("Remote voice backend URL failed strict HTTPS host validation.")
            } else if (hasPlaceholderRemoteUrl) {
                add("Remote voice backend URL uses an example/test hostname and is not a live production deployment.")
            }
        }

        val authItem = IntegrationStatusItem(
            id = "firebase_auth",
            name = "Firebase Authentication",
            status = when {
                hasPlaceholderFirebase || hasPlaceholderOAuth -> IntegrationBadgeState.NOT_CONFIGURED
                input.isSignedIn -> IntegrationBadgeState.CONFIGURED
                else -> IntegrationBadgeState.NEEDS_VERIFICATION
            },
            detail = when {
                hasPlaceholderFirebase || hasPlaceholderOAuth ->
                    "Not configured: `google-services.json` contains placeholder project/OAuth values. Live Google Sign-In requires a provisioned Firebase project and registered SHA-1/SHA-256."
                input.isSignedIn ->
                    "Firebase Auth config detected and user session is signed in. Verify on physical device with release SHA-256."
                else ->
                    "Firebase Auth config present; sign in with Google on a physical device to verify live session."
            }
        )

        val firestoreItem = IntegrationStatusItem(
            id = "cloud_firestore",
            name = "Cloud Firestore",
            status = when {
                hasPlaceholderFirebase || dbId.isBlank() || dbId == "(default)" -> IntegrationBadgeState.NOT_CONFIGURED
                input.isUsingOfflineCache -> IntegrationBadgeState.NEEDS_VERIFICATION
                else -> IntegrationBadgeState.CONFIGURED
            },
            detail = when {
                hasPlaceholderFirebase ->
                    "Not configured: targets placeholder project while configured for named database `$dbId`. Local offline cache protects the current session."
                dbId.isBlank() || dbId == "(default)" ->
                    "Not configured: named database ID required (do not use `(default)`)."
                input.isUsingOfflineCache ->
                    "Offline care-plan cache is currently displayed; reconnect to verify Firestore rules & sync on `$dbId`."
                else ->
                    "Named database `$dbId` configured. Confirm `firestore.rules` deployment before shipping."
            }
        )

        val geminiItem = IntegrationStatusItem(
            id = "gemini_ai_logic",
            name = "Gemini (Firebase AI Logic)",
            status = if (hasPlaceholderFirebase || recaptchaKey.isBlank()) {
                IntegrationBadgeState.NOT_CONFIGURED
            } else {
                IntegrationBadgeState.NEEDS_VERIFICATION
            },
            detail = if (hasPlaceholderFirebase || recaptchaKey.isBlank()) {
                "Not configured: Firebase AI Logic (`gemini-3.8-flash`) requires a live Firebase project and App Check attestation."
            } else {
                "SDK wired (`Firebase.ai`); test live care-plan Q&A and note structuring on a provisioned device."
            }
        )

        val appCheckItem = IntegrationStatusItem(
            id = "firebase_app_check",
            name = "Firebase App Check",
            status = when {
                hasPlaceholderFirebase || recaptchaKey.isBlank() -> IntegrationBadgeState.NOT_CONFIGURED
                input.isDebugBuild -> IntegrationBadgeState.NEEDS_VERIFICATION
                else -> IntegrationBadgeState.CONFIGURED
            },
            detail = when {
                hasPlaceholderFirebase || recaptchaKey.isBlank() ->
                    "Not configured: debug/reCAPTCHA providers are inactive against a placeholder Firebase project."
                input.isDebugBuild ->
                    "Debug App Check active in debug build; register reCAPTCHA Enterprise / Play Integrity for release enforcement."
                else ->
                    "Release App Check configured; confirm enforcement metrics in Firebase Console."
            }
        )

        val onDeviceAsrItem = IntegrationStatusItem(
            id = "on_device_asr",
            name = "On-device ASR",
            status = if (input.isSpeechRecognitionSupported) {
                IntegrationBadgeState.DEVICE_VERIFICATION_REQUIRED
            } else {
                IntegrationBadgeState.NOT_CONFIGURED
            },
            detail = if (input.isSpeechRecognitionSupported) {
                "Android SpeechRecognizer API available here; verify microphone accuracy and regional language packs on a physical device."
            } else {
                "Android SpeechRecognizer service unavailable on this device/emulator; typed notes and Q&A remain active."
            }
        )

        val remoteAsrItem = evaluateRemoteVoiceItem(
            id = "remote_asr",
            name = "Remote ASR",
            remoteUrl = remoteUrl,
            hasValidUrl = hasValidRemoteUrl,
            hasPlaceholderUrl = hasPlaceholderRemoteUrl,
            health = input.remoteVoiceHealth,
            isModelReady = input.remoteVoiceHealth.asrReady,
            serviceLabel = "IndicConformer / Indic-Transcribe-Core"
        )

        val onDeviceTtsItem = IntegrationStatusItem(
            id = "android_tts",
            name = "Android TTS",
            status = IntegrationBadgeState.DEVICE_VERIFICATION_REQUIRED,
            detail = when {
                !input.ttsReady ->
                    "Device TTS engine is warming up or unavailable here; verify voice playback on a physical Android device."
                input.ttsLanguageStatus == TtsVoiceStatus.MISSING_VOICE_PACK ->
                    "${input.voiceOutputLanguage.englishLabel} voice pack missing on this device; falls back cleanly to English + on-screen text."
                else ->
                    "${input.voiceOutputLanguage.englishLabel} system voice pack reports ready; verify spoken audio on physical device hardware."
            }
        )

        val remoteTtsItem = evaluateRemoteVoiceItem(
            id = "remote_tts",
            name = "Remote TTS",
            remoteUrl = remoteUrl,
            hasValidUrl = hasValidRemoteUrl,
            hasPlaceholderUrl = hasPlaceholderRemoteUrl,
            health = input.remoteVoiceHealth,
            isModelReady = input.remoteVoiceHealth.ttsReady,
            serviceLabel = "Maya 2 Native TTS"
        )

        val wisprItem = IntegrationStatusItem(
            id = "wispr_flow",
            name = "Wispr Flow Voice API",
            status = IntegrationBadgeState.UNPROVISIONED,
            detail = "Partner-gated API (platform.wisprflow.ai) is unprovisioned; excluded from active runtime engines."
        )

        val mapsItem = IntegrationStatusItem(
            id = "nearby_care_maps",
            name = "Nearby Care Maps",
            status = if (hasPlaceholderMapsKey) {
                IntegrationBadgeState.EXTERNAL_REDIRECT
            } else {
                IntegrationBadgeState.CONFIGURED
            },
            detail = if (hasPlaceholderMapsKey) {
                "External redirect implemented (`geo:` / Google Maps search). In-app Places API remains disabled until `MAPS_API_KEY` is provided via AI Studio Secrets."
            } else {
                "Places API key configured alongside external Google Maps redirect."
            }
        )

        return VoxConfigReport(
            environmentMode = environmentMode,
            hasPlaceholderFirebase = hasPlaceholderFirebase,
            hasPlaceholderOAuth = hasPlaceholderOAuth,
            hasPlaceholderMapsKey = hasPlaceholderMapsKey,
            hasValidRemoteVoiceUrl = hasValidRemoteUrl,
            hasPlaceholderRemoteVoiceUrl = hasPlaceholderRemoteUrl,
            blockingProductionWarnings = warnings,
            items = listOf(
                authItem,
                firestoreItem,
                geminiItem,
                appCheckItem,
                onDeviceAsrItem,
                remoteAsrItem,
                onDeviceTtsItem,
                remoteTtsItem,
                wisprItem,
                mapsItem
            )
        )
    }

    private fun googleServiceString(context: Context, name: String): String {
        val resourceId = context.resources.getIdentifier(name, "string", context.packageName)
        return if (resourceId == 0) "" else safeString(context) { context.getString(resourceId) }
    }

    private fun evaluateRemoteVoiceItem(
        id: String,
        name: String,
        remoteUrl: String,
        hasValidUrl: Boolean,
        hasPlaceholderUrl: Boolean,
        health: RemoteVoiceHealthStatus,
        isModelReady: Boolean,
        serviceLabel: String
    ): IntegrationStatusItem {
        if (remoteUrl.isBlank()) {
            return IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NOT_DEPLOYED,
                detail = "Not deployed: set a deployed FastAPI HTTPS URL in Settings to enable $serviceLabel."
            )
        }
        if (!hasValidUrl) {
            return IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NOT_CONFIGURED,
                detail = "Rejected invalid URL (`https://` public host required)."
            )
        }
        if (hasPlaceholderUrl) {
            return IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NOT_DEPLOYED,
                detail = "Example/test hostname configured; not connected to a deployed $serviceLabel service."
            )
        }
        return when (health.state) {
            RemoteVoiceHealthState.READY -> if (isModelReady) {
                IntegrationStatusItem(
                    id = id,
                    name = name,
                    status = IntegrationBadgeState.CONFIGURED,
                    detail = "Verified via `/health/ready`: $serviceLabel model weights reported ready."
                )
            } else {
                IntegrationStatusItem(
                    id = id,
                    name = name,
                    status = IntegrationBadgeState.NOT_DEPLOYED,
                    detail = "Server reachable, but $serviceLabel reported unavailable/unloaded on `/health/ready`."
                )
            }
            RemoteVoiceHealthState.DEGRADED_MODELS_MISSING -> IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NOT_DEPLOYED,
                detail = "Server reachable (`degraded_unconfigured`), but HF model weights/credentials are absent (HTTP 503)."
            )
            RemoteVoiceHealthState.AUTH_FAILED -> IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NOT_CONFIGURED,
                detail = "Authentication or App Check rejected (HTTP 401)."
            )
            RemoteVoiceHealthState.UNREACHABLE -> IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NOT_DEPLOYED,
                detail = health.detailMessage
            )
            RemoteVoiceHealthState.PROBING -> IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NEEDS_VERIFICATION,
                detail = "Checking `/health/ready`…"
            )
            RemoteVoiceHealthState.UNVERIFIED,
            RemoteVoiceHealthState.UNCONFIGURED,
            RemoteVoiceHealthState.INVALID_URL -> IntegrationStatusItem(
                id = id,
                name = name,
                status = IntegrationBadgeState.NEEDS_VERIFICATION,
                detail = "HTTPS URL entered; tap \"Verify Remote Backend\" to confirm `/health/ready`."
            )
        }
    }

    private inline fun safeString(context: Context, block: () -> String): String =
        try {
            block().trim()
        } catch (_: Exception) {
            ""
        }
}

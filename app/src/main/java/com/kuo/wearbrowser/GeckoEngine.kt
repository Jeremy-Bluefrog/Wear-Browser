package com.kuo.wearbrowser

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.TranslationsController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/**
 * GeckoView engine layer (2.0). Wear OS ships no system WebView provider, so
 * the Mozilla engine is bundled in the APK (arm64-v8a only).
 *
 * One process-wide [GeckoRuntime] singleton, created lazily the first time a
 * page is opened so the home screen shows immediately. Each tab owns a
 * [GeckoSession]; only the active tab is attached to the GeckoView and marked
 * active, inactive tabs are deprioritised so Gecko can reclaim them under
 * memory pressure on the 2 GB watch (they reload from their URL if killed).
 */

data class LoadRequest(val url: String, val nonce: Long)

enum class PromptKind { Alert, Confirm, Text }

data class PendingPrompt(
    val tabId: Long,
    val kind: PromptKind,
    val title: String,
    val message: String,
    val defaultValue: String = "",
    /** null = dismissed/cancelled, otherwise the confirmed text ("" for alert/confirm). */
    val complete: (String?) -> Unit,
)

data class EngineCallbacks(
    val onLocationChange: (tabId: Long, url: String) -> Unit,
    val onCanGoBack: (tabId: Long, canGoBack: Boolean) -> Unit,
    val onCanGoForward: (tabId: Long, canGoForward: Boolean) -> Unit,
    val onPageStart: (tabId: Long, url: String) -> Unit,
    val onPageStop: (tabId: Long, success: Boolean) -> Unit,
    val onProgress: (tabId: Long, progress: Int) -> Unit,
    val onTitleChange: (tabId: Long, title: String) -> Unit,
    val onVisited: (tabId: Long, url: String) -> Unit,
    val onLoadError: (tabId: Long, url: String, message: String) -> Unit,
    val onCrash: (tabId: Long) -> Unit,
    val onContextMenuLink: (tabId: Long, url: String) -> Unit,
    val onExternalResponse: (tabId: Long, response: WebResponse) -> Unit,
    val onNewTabRequest: (tabId: Long, url: String) -> GeckoSession?,
    val onCloseTabRequest: (tabId: Long) -> Unit,
    val onPrompt: (prompt: PendingPrompt) -> Unit,
    val onFilePrompt: (
        tabId: Long,
        mimeTypes: Array<String>,
        complete: (Array<Uri>?) -> Unit,
    ) -> Unit,
    val onPermissionDenied: (tabId: Long, message: String) -> Unit,
    val autoplayAllowed: () -> Boolean,
    val onTranslationState: (tabId: Long, state: TranslationUiState) -> Unit = { _, _ -> },
    /** Element/video fullscreen entered or exited (ContentDelegate). */
    val onFullScreen: (tabId: Long, fullScreen: Boolean) -> Unit = { _, _ -> },
    /** Gecko dynamic-toolbar scroll signals: show=true when scrolling up. */
    val onDynamicToolbar: (tabId: Long, show: Boolean) -> Unit = { _, _ -> },
)

/** Flattened Gecko translation state for the UI layer. */
data class TranslationUiState(
    val detectedLanguage: String? = null,
    val isEngineReady: Boolean = false,
    val hasVisibleChange: Boolean = false,
    val error: String? = null,
    val requestedFrom: String? = null,
    val requestedTo: String? = null,
)

class EngineCallbackHolder {
    var callbacks: EngineCallbacks? = null
    var appContext: Context? = null
}

/**
 * Non-web schemes that may be handed to another app, and only from a real
 * user gesture. Everything else non-web (javascript:, file:, intent:,
 * content:, view-source:, chrome:, …) is rejected outright: a page or a
 * link must never launch arbitrary apps or local files through us.
 */
val EXTERNAL_LINK_SCHEMES = setOf("tel", "mailto", "sms", "smsto", "geo", "market")

/** Lowercased scheme of [url], or null when it has none. */
fun urlSchemeOf(url: String): String? =
    runCatching { Uri.parse(url.trim()).scheme?.lowercase() }.getOrNull()

object GeckoEngine {
    @Volatile
    private var runtime: GeckoRuntime? = null

    val isInitialised: Boolean get() = runtime != null

    fun runtime(context: Context, settings: BrowserSettings): GeckoRuntime {
        runtime?.let { return it }
        synchronized(this) {
            runtime?.let { return it }
            val runtimeSettings = GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(settings.javaScriptEnabled)
                .fontSizeFactor(settings.textZoom / 100f)
                .preferredColorScheme(
                    if (settings.darkWebsites) {
                        GeckoRuntimeSettings.COLOR_SCHEME_DARK
                    } else {
                        GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
                    },
                )
                .forceUserScalableEnabled(true)
                .doubleTapZoomingEnabled(true)
                .inputAutoZoomEnabled(false)
                .lowMemoryDetection(true)
                // Watch tuning (2.1): no MSAA on a ~1.4" display, and switch
                // off subsystems a watch browser never uses so the engine
                // starts with less work and holds less memory.
                .glMsaaLevel(0)
                .webManifest(false)
                .loginAutofillEnabled(false)
                .creditCardSecurityCodeEnabled(false)
                .extensionsWebAPIEnabled(false)
                .translationsOfferPopup(false)
                .allowInsecureConnections(
                    if (settings.httpsOnly) {
                        GeckoRuntimeSettings.HTTPS_ONLY
                    } else {
                        GeckoRuntimeSettings.ALLOW_ALL
                    },
                )
                .contentBlocking(contentBlockingSettings(settings))
                // Fewer processes on a 2 GB watch: no site isolation, no
                // separate extensions process (we ship no extensions).
                .fissionEnabled(false)
                .extensionsProcessEnabled(false)
                .build()
            val created = GeckoRuntime.create(context.applicationContext, runtimeSettings)
            runtime = created
            applyImagePref(settings.loadImages)
            applyCacheCaps()
            return created
        }
    }

    fun peekRuntime(): GeckoRuntime? = runtime

    /**
     * Starts the engine ahead of first use (called once the home screen has
     * been idle a moment). GeckoRuntime.create returns quickly and finishes
     * starting asynchronously, so the first page open no longer pays the
     * whole cold-start cost. Must be called on the main thread.
     */
    fun prewarm(context: Context, settings: BrowserSettings) {
        if (runtime == null) runCatching { runtime(context, settings) }
    }

    private fun contentBlockingSettings(settings: BrowserSettings): ContentBlocking.Settings {
        val builder = ContentBlocking.Settings.Builder()
        if (settings.trackingProtection) {
            builder
                .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                .antiTracking(ContentBlocking.AntiTracking.DEFAULT)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                .cookiePurging(true)
                .queryParameterStrippingEnabled(true)
                .queryParameterStrippingPrivateBrowsingEnabled(true)
        } else {
            builder
                .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
                .antiTracking(ContentBlocking.AntiTracking.NONE)
                .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
                .cookiePurging(false)
                .queryParameterStrippingEnabled(false)
                .queryParameterStrippingPrivateBrowsingEnabled(false)
        }
        return builder.build()
    }

    private fun applyCacheCaps() {
        // Bound Gecko caches for 32 GB storage / 2 GB RAM: 32 MB disk,
        // 16 MB memory, 8 MB media. Unknown prefs are ignored by Gecko.
        runCatching {
            GeckoPreferenceController.setGeckoPref(
                "browser.cache.disk.capacity", 32768,
                GeckoPreferenceController.PREF_BRANCH_USER,
            )
            GeckoPreferenceController.setGeckoPref(
                "browser.cache.memory.capacity", 16384,
                GeckoPreferenceController.PREF_BRANCH_USER,
            )
            GeckoPreferenceController.setGeckoPref(
                "media.memory_cache_max_size", 8192,
                GeckoPreferenceController.PREF_BRANCH_USER,
            )
        }
    }

    /** Applies settings that live on the runtime; safe before init (applied at create). */
    fun applyRuntimeSettings(settings: BrowserSettings) {
        val current = runtime ?: return
        current.settings.setJavaScriptEnabled(settings.javaScriptEnabled)
        current.settings.setFontSizeFactor(settings.textZoom / 100f)
        current.settings.setPreferredColorScheme(
            if (settings.darkWebsites) {
                GeckoRuntimeSettings.COLOR_SCHEME_DARK
            } else {
                GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
            },
        )
        applyImagePref(settings.loadImages)
        current.settings.setAllowInsecureConnections(
            if (settings.httpsOnly) {
                GeckoRuntimeSettings.HTTPS_ONLY
            } else {
                GeckoRuntimeSettings.ALLOW_ALL
            },
        )
        runCatching {
            val blocking = current.settings.contentBlocking
            if (settings.trackingProtection) {
                blocking.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
                blocking.setAntiTracking(ContentBlocking.AntiTracking.DEFAULT)
                blocking.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
                blocking.setCookiePurging(true)
                blocking.setQueryParameterStrippingEnabled(true)
                blocking.setQueryParameterStrippingPrivateBrowsingEnabled(true)
            } else {
                blocking.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
                blocking.setAntiTracking(ContentBlocking.AntiTracking.NONE)
                blocking.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL)
                blocking.setCookiePurging(false)
                blocking.setQueryParameterStrippingEnabled(false)
                blocking.setQueryParameterStrippingPrivateBrowsingEnabled(false)
            }
        }
    }

    private fun applyImagePref(loadImages: Boolean) {
        // No public GeckoView API for image loading; the Gecko preference is
        // the supported knob (1 = allow, 2 = block).
        runCatching {
            GeckoPreferenceController.setGeckoPref(
                "permissions.default.image",
                if (loadImages) 1 else 2,
                GeckoPreferenceController.PREF_BRANCH_USER,
            )
        }
    }
}

fun applySessionSettings(session: GeckoSession, settings: BrowserSettings) {
    session.settings.setAllowJavascript(settings.javaScriptEnabled)
    session.settings.setUserAgentMode(
        if (settings.desktopMode) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        },
    )
    session.settings.setViewportMode(
        if (settings.desktopMode) {
            GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        },
    )
    session.settings.setSuspendMediaWhenInactive(true)
    session.settings.setUseTrackingProtection(settings.trackingProtection)
}

/** Creates a session for [tabId] with all delegates wired to [holder]. */
fun createTabSession(
    tabId: Long,
    holder: EngineCallbackHolder,
    settings: BrowserSettings,
    isPrivate: Boolean = false,
): GeckoSession {
    val session = if (isPrivate) {
        GeckoSession(
            GeckoSessionSettings.Builder()
                .usePrivateMode(true)
                .useTrackingProtection(settings.trackingProtection)
                .build(),
        )
    } else {
        GeckoSession()
    }
    applySessionSettings(session, settings)

    session.navigationDelegate = object : GeckoSession.NavigationDelegate {
        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean,
        ) {
            if (!url.isNullOrBlank()) holder.callbacks?.onLocationChange(tabId, url)
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            holder.callbacks?.onCanGoBack(tabId, canGoBack)
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            holder.callbacks?.onCanGoForward(tabId, canGoForward)
        }

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny> {
            val uri = Uri.parse(request.uri)
            val scheme = uri.scheme?.lowercase()
            // data:/blob: are page-generated content (e.g. a blob PDF);
            // about:blank is the legal window.open placeholder. file:,
            // javascript:, intent: and other about: pages never load.
            if (scheme == "http" || scheme == "https" ||
                scheme == "data" || scheme == "blob" ||
                request.uri.equals("about:blank", ignoreCase = true)
            ) {
                return GeckoResult.allow()
            }
            // tel:, mailto:, market: … hand off to another app, but only
            // when the user actually tapped and only for the allowlisted
            // schemes: a page must not be able to launch other apps (or
            // an intent:/file: target) on its own or via a crafted link.
            if (scheme != null && scheme in EXTERNAL_LINK_SCHEMES &&
                request.hasUserGesture
            ) {
                holder.appContext?.let { openExternalLink(it, uri) }
            }
            return GeckoResult.deny()
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
            val newSession = holder.callbacks?.onNewTabRequest(tabId, uri)
            return if (newSession != null) {
                GeckoResult.fromValue(newSession)
            } else {
                GeckoResult.fromException(RuntimeException("Tab limit reached"))
            }
        }

        override fun onLoadError(
            session: GeckoSession,
            uri: String?,
            error: WebRequestError,
        ): GeckoResult<String> {
            holder.callbacks?.onLoadError(
                tabId,
                uri.orEmpty(),
                loadErrorMessage(error),
            )
            // Returning null (no value) shows Gecko's built-in error page,
            // which includes the certificate details for TLS failures.
            return GeckoResult()
        }
    }

    session.progressDelegate = object : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            holder.callbacks?.onPageStart(tabId, url)
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            holder.callbacks?.onPageStop(tabId, success)
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            holder.callbacks?.onProgress(tabId, progress)
        }
    }

    session.contentDelegate = object : GeckoSession.ContentDelegate {
        override fun onTitleChange(session: GeckoSession, title: String?) {
            if (!title.isNullOrBlank()) holder.callbacks?.onTitleChange(tabId, title)
        }

        override fun onCloseRequest(session: GeckoSession) {
            holder.callbacks?.onCloseTabRequest(tabId)
        }

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            holder.callbacks?.onFullScreen(tabId, fullScreen)
        }

        override fun onShowDynamicToolbar(session: GeckoSession) {
            holder.callbacks?.onDynamicToolbar(tabId, true)
        }

        override fun onHideDynamicToolbar(session: GeckoSession) {
            holder.callbacks?.onDynamicToolbar(tabId, false)
        }

        override fun onContextMenu(
            session: GeckoSession,
            screenX: Int,
            screenY: Int,
            element: GeckoSession.ContentDelegate.ContextElement,
        ) {
            val link = element.linkUri?.takeIf { it.isNotBlank() }
                ?: element.srcUri?.takeIf { it.isNotBlank() }
            if (link != null) holder.callbacks?.onContextMenuLink(tabId, link)
        }

        override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
            holder.callbacks?.onExternalResponse(tabId, response)
        }

        override fun onCrash(session: GeckoSession) {
            holder.callbacks?.onCrash(tabId)
        }

        override fun onKill(session: GeckoSession) {
            holder.callbacks?.onCrash(tabId)
        }
    }

    session.historyDelegate = object : GeckoSession.HistoryDelegate {
        override fun onVisited(
            session: GeckoSession,
            url: String,
            lastVisitedUrl: String?,
            flags: Int,
        ): GeckoResult<Boolean> {
            if (flags and GeckoSession.HistoryDelegate.VISIT_TOP_LEVEL != 0 &&
                flags and GeckoSession.HistoryDelegate.VISIT_UNRECOVERABLE_ERROR == 0
            ) {
                holder.callbacks?.onVisited(tabId, url)
            }
            return GeckoResult.fromValue(true)
        }

        override fun getVisited(
            session: GeckoSession,
            urls: Array<String>,
        ): GeckoResult<BooleanArray> = GeckoResult.fromValue(BooleanArray(urls.size))
    }

    session.promptDelegate = object : GeckoSession.PromptDelegate {
        override fun onAlertPrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.AlertPrompt,
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            holder.callbacks?.onPrompt(
                PendingPrompt(tabId, PromptKind.Alert, prompt.title.orEmpty(), prompt.message.orEmpty()) {
                    result.complete(prompt.dismiss())
                },
            ) ?: result.complete(prompt.dismiss())
            return result
        }

        override fun onButtonPrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.ButtonPrompt,
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            holder.callbacks?.onPrompt(
                PendingPrompt(tabId, PromptKind.Confirm, prompt.title.orEmpty(), prompt.message.orEmpty()) { value ->
                    result.complete(if (value != null) prompt.confirm(0) else prompt.dismiss())
                },
            ) ?: result.complete(prompt.dismiss())
            return result
        }

        override fun onTextPrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.TextPrompt,
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            holder.callbacks?.onPrompt(
                PendingPrompt(
                    tabId,
                    PromptKind.Text,
                    prompt.title.orEmpty(),
                    prompt.message.orEmpty(),
                    prompt.defaultValue.orEmpty(),
                ) { value ->
                    result.complete(if (value != null) prompt.confirm(value) else prompt.dismiss())
                },
            ) ?: result.complete(prompt.dismiss())
            return result
        }

        override fun onFilePrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.FilePrompt,
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            val callbacks = holder.callbacks
            if (callbacks == null) {
                result.complete(prompt.dismiss())
                return result
            }
            callbacks.onFilePrompt(tabId, prompt.mimeTypes ?: emptyArray()) { uris ->
                // confirm() needs a Context to resolve the Uri; the activity
                // supplies it through the holder's context reference.
                val context = holder.appContext
                result.complete(
                    if (uris.isNullOrEmpty() || context == null) {
                        prompt.dismiss()
                    } else {
                        prompt.confirm(context, uris)
                    },
                )
            }
            return result
        }
    }

    session.translationsSessionDelegate =
        object : TranslationsController.SessionTranslation.Delegate {
            override fun onTranslationStateChange(
                session: GeckoSession,
                state: TranslationsController.SessionTranslation.TranslationState?,
            ) {
                if (state == null) return
                holder.callbacks?.onTranslationState(
                    tabId,
                    TranslationUiState(
                        detectedLanguage = state.detectedLanguages?.docLangTag,
                        isEngineReady = state.isEngineReady ?: false,
                        hasVisibleChange = state.hasVisibleChange ?: false,
                        error = state.error,
                        requestedFrom = state.requestedTranslationPair?.fromLanguage,
                        requestedTo = state.requestedTranslationPair?.toLanguage,
                    ),
                )
            }
        }

    session.permissionDelegate = object : GeckoSession.PermissionDelegate {
        override fun onAndroidPermissionsRequest(
            session: GeckoSession,
            permissions: Array<String>?,
            callback: GeckoSession.PermissionDelegate.Callback,
        ) {
            callback.reject()
        }

        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission,
        ): GeckoResult<Int> {
            val autoplay = perm.permission ==
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE ||
                perm.permission ==
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE
            if (autoplay) {
                val allow = holder.callbacks?.autoplayAllowed() ?: false
                return GeckoResult.fromValue(
                    if (allow) {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                    } else {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    },
                )
            }
            holder.callbacks?.onPermissionDenied(tabId, "已拒絕網站的權限要求")
            return GeckoResult.fromValue(
                GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY,
            )
        }

        override fun onMediaPermissionRequest(
            session: GeckoSession,
            uri: String,
            video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
            audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
            callback: GeckoSession.PermissionDelegate.MediaCallback,
        ) {
            callback.reject()
            holder.callbacks?.onPermissionDenied(tabId, "已拒絕網站使用相機或麥克風")
        }
    }

    return session
}

private fun loadErrorMessage(error: WebRequestError): String = when (error.code) {
    WebRequestError.ERROR_SECURITY_SSL,
    WebRequestError.ERROR_SECURITY_BAD_CERT,
    WebRequestError.ERROR_BAD_HSTS_CERT,
    -> "安全連線失敗（憑證問題），詳情見錯誤頁"
    WebRequestError.ERROR_UNKNOWN_HOST -> "找不到這個網站，請確認網址"
    WebRequestError.ERROR_OFFLINE -> "目前沒有網路連線"
    WebRequestError.ERROR_NET_TIMEOUT -> "連線逾時，請再試一次"
    WebRequestError.ERROR_CONNECTION_REFUSED -> "網站拒絕連線"
    WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI,
    WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI,
    WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI,
    WebRequestError.ERROR_SAFEBROWSING_HARMFUL_URI,
    -> "安全瀏覽已阻止這個危險網站"
    else -> "網頁載入失敗，請檢查網路後再試一次"
}

/** Opens a non-web link (tel:, mailto:…) in another app; false if none handles it. */
fun openExternalLink(context: Context, uri: Uri): Boolean = try {
    context.startActivity(
        Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: Exception) {
    false
}

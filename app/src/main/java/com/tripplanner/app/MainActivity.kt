package com.tripplanner.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.tripplanner.app.data.auth.AuthRepository
import com.tripplanner.app.data.auth.AuthProvider
import com.tripplanner.app.data.auth.AuthOperationResult
import com.tripplanner.app.data.auth.AuthSession
import com.tripplanner.app.data.collaboration.TripCollaborationApi
import com.tripplanner.app.data.collaboration.TripCollaborationApiException
import com.tripplanner.app.data.collaboration.TripCloudTokenStore
import com.tripplanner.app.data.collaboration.TripCloudLinkStore
import com.tripplanner.app.data.collaboration.TripCloudSyncManager
import com.tripplanner.app.data.collaboration.CloudTrip
import com.tripplanner.app.data.collaboration.CloudInvite
import com.tripplanner.app.data.backup.TripBackupRepository
import com.tripplanner.app.data.google.GoogleApiSku
import com.tripplanner.app.data.google.GooglePlaceDetails
import com.tripplanner.app.data.google.GooglePlaceSearchResult
import com.tripplanner.app.data.google.GoogleApiUsageLimiter
import com.tripplanner.app.data.google.GooglePlacesRepository
import com.tripplanner.app.data.TripRepository
import com.tripplanner.app.data.local.entity.PoolItemEntity
import com.tripplanner.app.data.local.entity.TripEntity
import com.tripplanner.app.model.TripObjectAttribute
import com.tripplanner.app.model.TripObjectAttributeInputKind
import com.tripplanner.app.model.TripObjectDraft
import com.tripplanner.app.model.TripObjectType
import com.tripplanner.app.model.TripEditorSnapshot
import com.tripplanner.app.model.validTripDates
import com.tripplanner.app.model.moveTripItem
import com.tripplanner.app.model.removeTripItem
import com.tripplanner.app.ui.map.TripMapView
import com.tripplanner.app.util.GoogleMapsIntents
import com.tripplanner.app.util.isOnline
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun serverTripLink(cloudTripId: String): String =
    Uri.parse("${BuildConfig.TRIP_API_BASE_URL.trimEnd('/')}/")
        .buildUpon()
        .appendQueryParameter("trip", cloudTripId)
        .build()
        .toString()

class MainActivity : ComponentActivity() {
    private var startupReady = false
    private var widgetRequest by mutableStateOf<WidgetLaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val savedSkin = getSharedPreferences("trip_planner_ui", 0).getString("skin", "Dark")
        val useLightSkin = savedSkin == "Light" || (savedSkin == "System" &&
            (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) !=
            android.content.res.Configuration.UI_MODE_NIGHT_YES)
        setTheme(if (useLightSkin) R.style.Theme_TripPlanner_Starting_Light else R.style.Theme_TripPlanner_Starting)
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !startupReady }
        splash.setOnExitAnimationListener { provider ->
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    provider.view.animate().alpha(0f).scaleX(.96f).scaleY(.96f).setDuration(220L)
                    .withEndAction { provider.remove() }.start()
            } else {
                provider.remove()
            }
        }
        AppUpdateChecker.checkDaily(this)
        widgetRequest = intent.toWidgetLaunchRequest()
        setContent {
            val initialScreen = when (widgetRequest?.destination) {
                TripPlannerWidgetProvider.DESTINATION_PLAN -> Screen.PlanNewTrip
                TripPlannerWidgetProvider.DESTINATION_TRIPS -> Screen.TripManagement
                TripPlannerWidgetProvider.DESTINATION_TRIP -> Screen.UseExistingTrip
                else -> Screen.MainMenu
            }
            TripPlannerApp(initialScreen = initialScreen, initialTripId = widgetRequest?.tripId,
                widgetRequest = widgetRequest, onWidgetRequestHandled = { widgetRequest = null },
                onStartupReady = { startupReady = true })
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        widgetRequest = intent.toWidgetLaunchRequest()?.copy(requiresConfirmation = true)
    }

    override fun onResume() {
        super.onResume()
        TripPlannerWidgetProvider.refresh(this)
    }
}

private data class WidgetLaunchRequest(
    val destination: String,
    val tripId: Long?,
    val requiresConfirmation: Boolean = false
)

private fun android.content.Intent?.toWidgetLaunchRequest(): WidgetLaunchRequest? {
    val destination = this?.getStringExtra(TripPlannerWidgetProvider.EXTRA_DESTINATION) ?: return null
    return WidgetLaunchRequest(destination, getLongExtra(TripPlannerWidgetProvider.EXTRA_TRIP_ID, -1L).takeIf { it > 0 })
}

private enum class Screen {
    MainMenu,
    TripManagement,
    UseExistingTrip,
    PlanNewTrip
}

private enum class AppSkin {
    System,
    Light,
    Dark
}

private enum class AuthMode {
    LocalLogin,
    CreateAccount
}

private enum class TripEditorPage {
    General,
    Itinerary,
    Items,
    Map,
    Bookings,
    LibraryPicker,
    ItemEditor
}

private const val GOOGLE_AUTH_LOG_TAG = "TripGoogleAuth"

private fun maskedGoogleEmail(email: String): String {
    val parts = email.split('@', limit = 2)
    if (parts.size != 2) return "<missing-or-invalid>"
    val local = parts[0]
    return "${local.take(1)}***@${parts[1]}"
}

private suspend fun linkGoogleAccount(
    activity: Activity,
    authRepository: AuthRepository,
    signInWithoutLocalAccount: Boolean = false
): AuthOperationResult {
    val action = if (signInWithoutLocalAccount) "sign in" else "link Google"
    val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
    Log.i(GOOGLE_AUTH_LOG_TAG, "Google $action started; webClientIdConfigured=${webClientId.isNotBlank()}")
    if (webClientId.isBlank()) {
        Log.e(GOOGLE_AUTH_LOG_TAG, "Google $action stopped: Web OAuth client ID is blank in this APK")
        return AuthOperationResult(
            errorMessage = "Google sign-in is not configured in this APK. Rebuild with GOOGLE_WEB_CLIENT_ID."
        )
    }

    val credentialManager = CredentialManager.create(activity)
    val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
        .setNonce(generateSecureRandomNonce())
        .build()
    val signInRequest = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return try {
        Log.d(GOOGLE_AUTH_LOG_TAG, "Requesting the Google sign-in credential")
        requestGoogleCredential(
            credentialManager = credentialManager,
            activity = activity,
            request = signInRequest,
            authRepository = authRepository,
            signInWithoutLocalAccount = signInWithoutLocalAccount
        )
    } catch (_: NoCredentialException) {
        Log.w(GOOGLE_AUTH_LOG_TAG, "No previously authorized Google credential; opening account chooser")
        try {
            requestGoogleCredential(
                credentialManager = credentialManager,
                activity = activity,
                request = createGoogleAccountChooserRequest(webClientId),
                authRepository = authRepository,
                signInWithoutLocalAccount = signInWithoutLocalAccount
            )
        } catch (_: NoCredentialException) {
            Log.w(GOOGLE_AUTH_LOG_TAG, "Google account chooser returned no credential")
            AuthOperationResult(errorMessage = "No Google account is available on this device")
        } catch (error: GetCredentialException) {
            Log.e(GOOGLE_AUTH_LOG_TAG, "Google account chooser failed (${error.type}): ${error.message}", error)
            AuthOperationResult(errorMessage = error.message ?: "Google $action was cancelled or unavailable")
        }
    } catch (error: GetCredentialException) {
        Log.e(GOOGLE_AUTH_LOG_TAG, "Google credential request failed (${error.type}): ${error.message}", error)
        AuthOperationResult(errorMessage = error.message ?: "Google $action was cancelled or unavailable")
    }
}

private fun createGoogleAccountChooserRequest(webClientId: String): GetCredentialRequest {
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(webClientId)
        .setNonce(generateSecureRandomNonce())
        .build()

    return GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
}

private suspend fun requestGoogleCredential(
    credentialManager: CredentialManager,
    activity: Activity,
    request: GetCredentialRequest,
    authRepository: AuthRepository,
    signInWithoutLocalAccount: Boolean
): AuthOperationResult {
    Log.d(GOOGLE_AUTH_LOG_TAG, "Credential Manager request started")
    val result = credentialManager.getCredential(
        request = request,
        context = activity
    )
    val credential = result.credential
    Log.d(GOOGLE_AUTH_LOG_TAG, "Credential Manager returned credential type=${credential.type}")
    if (
        credential !is CustomCredential ||
        credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        Log.e(GOOGLE_AUTH_LOG_TAG, "Google sign-in stopped: credential is not a Google ID-token credential")
        return AuthOperationResult(errorMessage = "Google returned an unsupported credential")
    }

    return try {
        val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val googleDisplayName = googleCredential.displayName ?: googleCredential.id
        Log.i(
            GOOGLE_AUTH_LOG_TAG,
            "Google credential parsed; account=${maskedGoogleEmail(googleCredential.id)}, idTokenPresent=${googleCredential.idToken.isNotBlank()}, idTokenLength=${googleCredential.idToken.length}"
        )
        val authResult = if (signInWithoutLocalAccount) {
            authRepository.signInWithGoogle(googleCredential.id, googleDisplayName)
        } else {
            authRepository.linkGoogleAccount(googleCredential.id, googleDisplayName)
        }
        val googleIdToken = googleCredential.idToken
        Log.i(GOOGLE_AUTH_LOG_TAG, "Phone profile step completed; profileSessionCreated=${authResult.session != null}")
        if (authResult.session == null) {
            Log.e(GOOGLE_AUTH_LOG_TAG, "Google auth stopped before Tripper request: ${authResult.errorMessage}")
            return authResult
        }
        if (googleIdToken.isBlank()) {
            Log.e(GOOGLE_AUTH_LOG_TAG, "Google auth stopped: Google ID token is empty")
            if (signInWithoutLocalAccount) authRepository.signOut()
            return AuthOperationResult(errorMessage = "Google returned an empty ID token")
        }
        val cloudSession = try {
            TripCollaborationApi().createSession(googleIdToken)
        } catch (error: Exception) {
            val apiError = error as? TripCollaborationApiException
            Log.e(
                GOOGLE_AUTH_LOG_TAG,
                "Tripper session creation failed: ${error.javaClass.simpleName}, httpStatus=${apiError?.statusCode ?: "unknown"}, serverRequestId=${apiError?.serverRequestId ?: "missing"}, detail=${error.message}",
                error
            )
            if (signInWithoutLocalAccount) {
                authRepository.signOut()
                TripCloudTokenStore(activity.applicationContext).clear()
                Log.w(GOOGLE_AUTH_LOG_TAG, "Phone sign-in rejected because Tripper did not validate the Google ID token")
                return AuthOperationResult(
                    errorMessage = "Google account was not accepted by Tripper: ${error.message ?: "service unavailable"}"
                )
            } else {
                return AuthOperationResult(
                    session = authResult.session,
                    errorMessage = "Google account linked on this phone, but Tripper sign-in failed: ${error.message ?: "service unavailable"}"
                )
            }
        }
        val cloudTokenStore = TripCloudTokenStore(activity.applicationContext)
        try {
            Log.d(GOOGLE_AUTH_LOG_TAG, "Tripper accepted Google credential; saving encrypted server session token on the phone")
            cloudTokenStore.save(cloudSession.token)
        } catch (error: Exception) {
            Log.e(GOOGLE_AUTH_LOG_TAG, "Tripper authenticated Google credential, but encrypted phone token storage failed: ${error.message}", error)
            cloudTokenStore.clear()
            if (signInWithoutLocalAccount) authRepository.signOut()
            return AuthOperationResult(
                session = if (signInWithoutLocalAccount) null else authResult.session,
                errorMessage = "Google was validated by Tripper, but the phone could not save the secure session: ${error.message ?: "storage error"}"
            )
        }
        Log.i(
            GOOGLE_AUTH_LOG_TAG,
            "Google sign-in fully accepted; serverSessionSaved=true, serverUidPresent=${cloudSession.uid.isNotBlank()}, expiresInSeconds=${((cloudSession.expiresAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)}"
        )
        AuthOperationResult(
            session = authResult.session,
            errorMessage = if (signInWithoutLocalAccount) "Signed in with Google; trip sharing is ready" else "Google account linked; trip sharing is ready"
        )
    } catch (error: GoogleIdTokenParsingException) {
        Log.e(GOOGLE_AUTH_LOG_TAG, "Google ID token credential could not be parsed: ${error.message}", error)
        if (signInWithoutLocalAccount) authRepository.signOut()
        AuthOperationResult(errorMessage = "Google returned an invalid ID token")
    }
}

private suspend fun clearGoogleCredentialState(activity: Activity) {
    CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
}

private fun generateSecureRandomNonce(byteLength: Int = 32): String {
    val randomBytes = ByteArray(byteLength)
    SecureRandom().nextBytes(randomBytes)
    return Base64.encodeToString(
        randomBytes,
        Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
    )
}

@Composable
private fun TripPlannerApp(
    initialScreen: Screen = Screen.MainMenu,
    initialTripId: Long? = null,
    widgetRequest: WidgetLaunchRequest? = null,
    onWidgetRequestHandled: () -> Unit = {},
    onStartupReady: () -> Unit = {}
) {
    var screen by rememberSaveable { mutableStateOf(initialScreen) }
    var promptForServerTrips by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("trip_planner_ui", 0) }
    var appSkin by rememberSaveable {
        mutableStateOf(runCatching { AppSkin.valueOf(preferences.getString("skin", "Dark")!!) }.getOrDefault(AppSkin.Dark))
    }
    LaunchedEffect(appSkin) {
        preferences.edit().putString("skin", appSkin.name).apply()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val mode = when (appSkin) {
                AppSkin.Light -> android.app.UiModeManager.MODE_NIGHT_NO
                AppSkin.Dark -> android.app.UiModeManager.MODE_NIGHT_YES
                AppSkin.System -> android.app.UiModeManager.MODE_NIGHT_AUTO
            }
            context.getSystemService(android.app.UiModeManager::class.java).setApplicationNightMode(mode)
        }
    }
    var usingTripId by rememberSaveable { mutableStateOf(initialTripId) }
    var pendingShareTripId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingTripId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
    var pendingWidgetRequest by remember { mutableStateOf<WidgetLaunchRequest?>(null) }
    var hasUnsavedEditorChanges by remember { mutableStateOf(false) }
    var planSessionNonce by rememberSaveable { mutableIntStateOf(0) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val activity = context as? Activity
    val authRepository = remember(context) { AuthRepository(context.applicationContext) }
    val cloudTokenStore = remember(context) { TripCloudTokenStore(context.applicationContext) }
    val collaborationApi = remember { TripCollaborationApi() }
    val database = (context.applicationContext as TripPlannerApplication).database
    val appCoroutineScope = rememberCoroutineScope()
    val startupBackupRepository = remember(database) {
        TripBackupRepository(
            context = context.applicationContext,
            database = database
        )
    }
    var authSession by remember { mutableStateOf(authRepository.currentSession()) }

    fun openWidgetDestination(request: WidgetLaunchRequest) {
        when (request.destination) {
            TripPlannerWidgetProvider.DESTINATION_PLAN -> {
                editingTripId = null
                planSessionNonce++
                screen = Screen.PlanNewTrip
            }
            TripPlannerWidgetProvider.DESTINATION_TRIPS -> { screen = Screen.TripManagement }
            TripPlannerWidgetProvider.DESTINATION_TRIP -> {
                usingTripId = request.tripId
                screen = Screen.UseExistingTrip
            }
        }
        pendingWidgetRequest = null
        hasUnsavedEditorChanges = false
        onWidgetRequestHandled()
    }

    LaunchedEffect(widgetRequest, screen, hasUnsavedEditorChanges) {
        widgetRequest?.let { request ->
            if (request.requiresConfirmation && screen == Screen.PlanNewTrip && hasUnsavedEditorChanges) {
                pendingWidgetRequest = request
            } else {
                openWidgetDestination(request)
            }
        }
    }

    LaunchedEffect(authSession?.accountId) { TripPlannerWidgetProvider.refresh(context) }

    LaunchedEffect(database, authSession?.accountId) {
        try {
            authSession?.accountId?.let { database.tripDao().observeActiveTripsForAccount(it).first() }
        } finally {
            onStartupReady()
        }
    }

    fun returnToMainPage() {
        editingTripId = null
        screen = Screen.MainMenu
    }

    fun signOut() {
        val cloudToken = cloudTokenStore.get()
        cloudTokenStore.clear()
        if (!cloudToken.isNullOrBlank()) {
            appCoroutineScope.launch { runCatching { collaborationApi.revokeSession(cloudToken) } }
        }
        val session = authSession
        val hostActivity = activity
        if (session?.hasLinkedGoogleAccount == true && hostActivity != null) {
            appCoroutineScope.launch {
                runCatching { clearGoogleCredentialState(hostActivity) }
            }
        }
        authRepository.signOut()
        authSession = null
        returnToMainPage()
    }

    BackHandler {
        if (authSession == null || screen == Screen.MainMenu) {
            showExitConfirmation = true
        } else {
            returnToMainPage()
        }
    }

    LaunchedEffect(startupBackupRepository) {
        if (BuildConfig.PREPOPULATE_MOCK_DB) {
            runCatching {
                startupBackupRepository.populateMockDatabaseIfEmpty()
            }
        }
    }

    TripPlannerTheme(appSkin = appSkin) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val session = authSession
            val destination = if (session == null) "auth" else screen.name
            AnimatedContent(
                targetState = destination,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 18 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 28 })
                },
                label = "planner-screen-transition"
            ) { currentDestination ->
            if (currentDestination == "auth" || session == null) {
                AuthScreen(
                    appSkin = appSkin,
                    onAppSkinChange = { appSkin = it },
                    onAbout = { showAbout = true },
                    onLocalSignIn = { accountName, password ->
                        authRepository.signInLocal(
                            accountName = accountName,
                            password = password
                        ).also { result ->
                            result.session?.let { authSession = it }
                        }.errorMessage
                    },
                    onCreateAccount = { accountName, password ->
                        authRepository.createLocalAccount(
                            accountName = accountName,
                            password = password
                        ).also { result ->
                            result.session?.let { authSession = it }
                        }.errorMessage
                    },
                    onGoogleSignIn = {
                        Log.i(GOOGLE_AUTH_LOG_TAG, "Google sign-in button pressed")
                        val hostActivity = activity
                        if (hostActivity == null) {
                            Log.e(GOOGLE_AUTH_LOG_TAG, "Google sign-in stopped: no active Activity is attached")
                            "Google sign-in needs an active activity"
                        } else {
                            val result = linkGoogleAccount(
                                activity = hostActivity,
                                authRepository = authRepository,
                                signInWithoutLocalAccount = true
                            )
                            result.session?.let {
                                authSession = it
                                screen = Screen.TripManagement
                                promptForServerTrips = !cloudTokenStore.get().isNullOrBlank()
                                Log.i(GOOGLE_AUTH_LOG_TAG, "App accepted Google sign-in; destination=TripManagement, serverTokenPresent=$promptForServerTrips")
                            } ?: Log.w(GOOGLE_AUTH_LOG_TAG, "App rejected Google sign-in; no authenticated phone session was returned")
                            result.errorMessage
                        }
                    }
                )
            } else {
                when (Screen.valueOf(currentDestination)) {
                    Screen.MainMenu -> MainMenuScreen(
                        authSession = session,
                        appSkin = appSkin,
                        onAppSkinChange = { appSkin = it },
                        onAbout = { showAbout = true },
                        onLinkGoogleAccount = {
                            val hostActivity = activity
                            if (hostActivity == null) {
                                "Google linking needs an active activity"
                            } else {
                                linkGoogleAccount(
                                    activity = hostActivity,
                                    authRepository = authRepository
                                ).also { result ->
                                    result.session?.let { authSession = it }
                                }.errorMessage
                            }
                        },
                        onUnlinkGoogleAccount = {
                            val cloudToken = cloudTokenStore.get()
                            cloudTokenStore.clear()
                            if (!cloudToken.isNullOrBlank()) {
                                appCoroutineScope.launch { runCatching { collaborationApi.revokeSession(cloudToken) } }
                            }
                            val hostActivity = activity
                            if (hostActivity != null) {
                                appCoroutineScope.launch {
                                    runCatching { clearGoogleCredentialState(hostActivity) }
                                }
                            }
                            authRepository.unlinkGoogleAccount().also { result ->
                                result.session?.let { authSession = it }
                            }.errorMessage
                        },
                        onSignOut = ::signOut,
                        onManageTrips = { screen = Screen.TripManagement },
                        onUseExistingTrip = { usingTripId = null; screen = Screen.UseExistingTrip },
                        onOpenTrip = { usingTripId = it; screen = Screen.UseExistingTrip },
                        onShareTrip = { tripId -> pendingShareTripId = tripId; screen = Screen.TripManagement },
                        onEditTrip = { editingTripId = it; screen = Screen.PlanNewTrip }
                    )

                    Screen.TripManagement -> TripManagementScreen(
                        authSession = session,
                        appSkin = appSkin,
                        onAppSkinChange = { appSkin = it },
                        tokenStore = cloudTokenStore,
                        initialShareTripId = pendingShareTripId,
                        onShareTripHandled = { pendingShareTripId = null },
                        promptForServerTrips = promptForServerTrips,
                        onServerTripPromptHandled = { promptForServerTrips = false },
                        onSignOut = ::signOut,
                        onBack = { screen = Screen.MainMenu },
                        onNewTrip = {
                            editingTripId = null
                            screen = Screen.PlanNewTrip
                        },
                        onEditTrip = { tripId ->
                            editingTripId = tripId
                            screen = Screen.PlanNewTrip
                        }
                    )

                    Screen.UseExistingTrip -> UseExistingTripScreen(
                        authSession = session,
                        appSkin = appSkin,
                        onAppSkinChange = { appSkin = it },
                        onSignOut = ::signOut,
                        initialTripId = usingTripId,
                        onEditTrip = { editingTripId = it; screen = Screen.PlanNewTrip },
                        onBack = { screen = Screen.MainMenu }
                    )

                    Screen.PlanNewTrip -> key(editingTripId, planSessionNonce) {
                        PlanNewTripScreen(
                            authSession = session,
                            cloudTokenStore = cloudTokenStore,
                            appSkin = appSkin,
                            onAppSkinChange = { appSkin = it },
                            editingTripId = editingTripId,
                            onUnsavedChanges = { hasUnsavedEditorChanges = it },
                            onBack = { returnToMainPage() }
                        )
                    }
                }
            }
            }
            if (showExitConfirmation) {
                AlertDialog(
                    onDismissRequest = { showExitConfirmation = false },
                    title = { Text("Exit Trip Planner?") },
                    text = { Text("Do you want to close the application?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showExitConfirmation = false
                                activity?.finish()
                            }
                        ) {
                            Text("Exit")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitConfirmation = false }) {
                            Text("Stay")
                        }
                    }
                )
            }
            pendingWidgetRequest?.let { request ->
                AlertDialog(
                    onDismissRequest = { pendingWidgetRequest = null; onWidgetRequestHandled() },
                    title = { Text("Leave trip editor?") },
                    text = { Text("Any unsaved trip or item edits will be lost if you open this widget destination.") },
                    confirmButton = {
                        TextButton(onClick = { openWidgetDestination(request) }) { Text("Leave editor") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingWidgetRequest = null; onWidgetRequestHandled() }) { Text("Keep editing") }
                    }
                )
            }
            if (showAbout) {
                AboutDialog(onDismiss = { showAbout = false })
            }
        }
    }
}

@Composable
private fun MainMenuScreen(
    authSession: AuthSession,
    appSkin: AppSkin,
    onAppSkinChange: (AppSkin) -> Unit,
    onLinkGoogleAccount: suspend () -> String?,
    onUnlinkGoogleAccount: () -> String?,
    onSignOut: () -> Unit,
    onManageTrips: () -> Unit,
    onUseExistingTrip: () -> Unit,
    onAbout: () -> Unit,
    onOpenTrip: (Long) -> Unit,
    onShareTrip: (Long) -> Unit,
    onEditTrip: (Long) -> Unit
) {
    val context = LocalContext.current
    val database = (context.applicationContext as TripPlannerApplication).database
    val backupRepository = remember(database, authSession.accountId) {
        TripBackupRepository(
            context = context.applicationContext,
            database = database,
            ownerAccountId = authSession.accountId
        )
    }
    val coroutineScope = rememberCoroutineScope()
    var databaseStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var googleLinkStatus by rememberSaveable { mutableStateOf<String?>(null) }
    val exportWholeDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) {
            databaseStatus = "Whole DB export cancelled"
        } else {
            coroutineScope.launch {
                databaseStatus = "Exporting whole database"
                databaseStatus = runCatching {
                    backupRepository.exportWholeDatabaseToUri(uri).message
                }.getOrElse { error ->
                    error.message ?: "Whole database could not be exported"
                }
            }
        }
    }
    val importWholeDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            databaseStatus = "Whole DB import cancelled"
        } else {
            coroutineScope.launch {
                databaseStatus = "Importing selected whole database export"
                databaseStatus = runCatching {
                    backupRepository.importWholeDatabaseFromUri(uri).message
                }.getOrElse { error ->
                    error.message ?: "Whole database could not be imported"
                }
                TripPlannerWidgetProvider.refresh(context)
            }
        }
    }

    val trips by database.tripDao().observeActiveTripsForAccount(authSession.accountId).collectAsState(emptyList())
    val repository = remember(database, authSession.accountId) { TripRepository(database, authSession.accountId) }
    PlannerHub(trips = trips,
        header = { AppHeaderBar(appSkin = appSkin, onAppSkinChange = onAppSkinChange, onAbout = onAbout) },
        onPlan = onManageTrips, onTravel = onUseExistingTrip, onOpenTrip = onOpenTrip,
        onEditTrip = onEditTrip, onShareTrip = onShareTrip,
        library = { GeneralLibrary(trips, repository) },
        account = {
            SectionHeading("Settings")
            SectionHeading("Account", authSession.displayName)
            GoogleAccountLinkPanel(
                authSession = authSession,
                status = googleLinkStatus,
                onLinkGoogleAccount = {
                    coroutineScope.launch {
                        googleLinkStatus = "Opening Google account link"
                        googleLinkStatus = onLinkGoogleAccount() ?: "Google account linked"
                    }
                },
                onUnlinkGoogleAccount = {
                    googleLinkStatus = onUnlinkGoogleAccount() ?: "Google account unlinked"
                }
            )

            HorizontalDivider()
            DatabaseToolsPanel(
                status = databaseStatus,
                showMockTools = BuildConfig.PREPOPULATE_MOCK_DB,
                onPopulateMockDb = {
                    coroutineScope.launch {
                        databaseStatus = "Populating mock database"
                        databaseStatus = runCatching {
                            backupRepository.populateMockDatabase().message
                        }.getOrElse { error ->
                            error.message ?: "Mock database could not be populated"
                        }
                        TripPlannerWidgetProvider.refresh(context)
                    }
                },
                onClearMockedData = {
                    coroutineScope.launch {
                        databaseStatus = "Clearing mocked data"
                        databaseStatus = runCatching {
                            backupRepository.clearMockedData().message
                        }.getOrElse { error ->
                            error.message ?: "Mocked data could not be cleared"
                        }
                        TripPlannerWidgetProvider.refresh(context)
                    }
                },
                onExportWholeDb = {
                    exportWholeDbLauncher.launch(backupRepository.wholeDatabaseExportFileName())
                },
                onImportWholeDb = {
                    importWholeDbLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                }
            )

            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
        })
}

@Composable
private fun AuthScreen(
    appSkin: AppSkin,
    onAppSkinChange: (AppSkin) -> Unit,
    onAbout: () -> Unit,
    onLocalSignIn: (String, String) -> String?,
    onCreateAccount: (String, String) -> String?,
    onGoogleSignIn: suspend () -> String?
) {
    var authMode by rememberSaveable { mutableStateOf(AuthMode.LocalLogin) }
    var accountName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var authStatus by rememberSaveable { mutableStateOf<String?>(null) }
    val isGoogleSignInConfigured = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()
    val coroutineScope = rememberCoroutineScope()

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AppHeaderBar(
                appSkin = appSkin,
                onAppSkinChange = onAppSkinChange,
                onAbout = onAbout
            )
            TripHeroPanel(
                title = "Trip Planner",
                subtitle = "Choose an account before opening your trips",
                status = "Account"
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Sign in with Google",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isGoogleSignInConfigured) {
                            "No separate local account needed. Your first Google sign-in creates your profile and connects trip sharing."
                        } else {
                            "Google sign-in is unavailable in this build"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Button(
                modifier = Modifier.fillMaxWidth().height(54.dp),
                enabled = isGoogleSignInConfigured,
                onClick = {
                    authStatus = "Connecting to Google…"
                    coroutineScope.launch {
                        authStatus = onGoogleSignIn() ?: "Signed in with Google"
                    }
                },
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Continue with Google")
            }
            Text("Or use a local account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = authMode == AuthMode.LocalLogin,
                    onClick = {
                        authMode = AuthMode.LocalLogin
                        authStatus = null
                    },
                    label = { Text("Local account") },
                    shape = RoundedCornerShape(8.dp)
                )
                FilterChip(
                    selected = authMode == AuthMode.CreateAccount,
                    onClick = {
                        authMode = AuthMode.CreateAccount
                        authStatus = null
                    },
                    label = { Text("Create account") },
                    shape = RoundedCornerShape(8.dp)
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (authMode == AuthMode.LocalLogin) {
                            "Local account"
                        } else {
                            "Create account"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = accountName,
                        onValueChange = { accountName = it },
                        label = { Text("Account name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            keyboardType = KeyboardType.Text
                        )
                    )
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            keyboardType = KeyboardType.Password
                        )
                    )
                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        onClick = {
                            authStatus = if (authMode == AuthMode.LocalLogin) {
                                onLocalSignIn(accountName, password)
                            } else {
                                onCreateAccount(accountName, password)
                            } ?: if (authMode == AuthMode.LocalLogin) {
                                "Signed in"
                            } else {
                                "Account created"
                            }
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (authMode == AuthMode.LocalLogin) "Log in" else "Create account")
                    }
                }
            }
            authStatus?.let { status ->
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun DatabaseToolsPanel(
    status: String?,
    showMockTools: Boolean,
    onPopulateMockDb: () -> Unit,
    onClearMockedData: () -> Unit,
    onExportWholeDb: () -> Unit,
    onImportWholeDb: () -> Unit
) {
    var showClearConfirmation by rememberSaveable { mutableStateOf(false) }

    if (showMockTools && showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            title = { Text("Clear mocked data?") },
            text = { Text("This removes local trips, pools, map presets, and cached place details. Local accounts and exported files stay untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmation = false
                        onClearMockedData()
                    }
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Backup & restore",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (showMockTools) {
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    onClick = onPopulateMockDb,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Populate mock DB")
                }
                OutlinedButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    onClick = { showClearConfirmation = true },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Clear mocked data")
                }
            }
            OutlinedButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                onClick = onExportWholeDb,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Export backup")
            }
            OutlinedButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                onClick = onImportWholeDb,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Import backup")
            }
            status?.let { currentStatus ->
                Text(
                    text = currentStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun GoogleAccountLinkPanel(
    authSession: AuthSession,
    status: String?,
    onLinkGoogleAccount: () -> Unit,
    onUnlinkGoogleAccount: () -> Unit
) {
    val context = LocalContext.current
    val usageLimiter = remember(context) { GoogleApiUsageLimiter(context.applicationContext) }
    val placesDetailsStatus = remember(status, authSession.hasLinkedGoogleAccount) {
        usageLimiter.status(GoogleApiSku.PLACES_DETAILS)
    }
    val dynamicMapsStatus = remember(status, authSession.hasLinkedGoogleAccount) {
        usageLimiter.status(GoogleApiSku.DYNAMIC_MAPS)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Google account",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (authSession.hasLinkedGoogleAccount) {
                    "Linked to ${authSession.linkedGoogleDisplayName ?: authSession.linkedGoogleAccountId}"
                } else {
                    "Not linked"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "This month: Places Details ${placesDetailsStatus.used}/${placesDetailsStatus.limit}; Dynamic Maps ${dynamicMapsStatus.used}/${dynamicMapsStatus.limit}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (authSession.hasLinkedGoogleAccount) {
                OutlinedButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    onClick = onUnlinkGoogleAccount,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Unlink Google account")
                }
            } else {
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    onClick = onLinkGoogleAccount,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Link Google account")
                }
            }
            status?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripManagementScreen(
    authSession: AuthSession,
    appSkin: AppSkin,
    onAppSkinChange: (AppSkin) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    onNewTrip: () -> Unit,
    onEditTrip: (Long) -> Unit,
    tokenStore: TripCloudTokenStore,
    initialShareTripId: Long? = null,
    onShareTripHandled: () -> Unit = {},
    promptForServerTrips: Boolean = false,
    onServerTripPromptHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val database = (context.applicationContext as TripPlannerApplication).database
    val trips by database.tripDao()
        .observeActiveTripsForAccount(authSession.accountId)
        .collectAsState(initial = emptyList())
    val backupRepository = remember(database, authSession.accountId) {
        TripBackupRepository(
            context = context.applicationContext,
            database = database,
            ownerAccountId = authSession.accountId
        )
    }
    val coroutineScope = rememberCoroutineScope()
    val linkStore = remember(context) { TripCloudLinkStore(context.applicationContext) }
    val collaborationApi = remember { TripCollaborationApi() }
    val syncManager = remember(authSession.accountId, database, tokenStore, linkStore) {
        TripCloudSyncManager(authSession.accountId, database, backupRepository, tokenStore, linkStore)
    }
    var tripBackupStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var cloudTrips by remember { mutableStateOf<List<CloudTrip>>(emptyList()) }
    var selectedServerTripIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showServerTripPrompt by rememberSaveable { mutableStateOf(false) }
    var showServerTripPicker by rememberSaveable { mutableStateOf(false) }
    var serverTripListLoading by rememberSaveable { mutableStateOf(false) }
    var pendingInvites by remember { mutableStateOf<List<CloudInvite>>(emptyList()) }
    var showPendingInvites by rememberSaveable { mutableStateOf(false) }
    var shareTripId by rememberSaveable { mutableStateOf<Long?>(null) }
    var shareTrip by remember { mutableStateOf<CloudTrip?>(null) }
    var inviteEmail by rememberSaveable { mutableStateOf("") }
    var inviteRole by rememberSaveable { mutableStateOf("viewer") }
    var inviteStatus by remember { mutableStateOf<String?>(null) }
    var pendingTripExportId by rememberSaveable { mutableStateOf<Long?>(null) }

    fun openServerTripPicker() {
        val token = tokenStore.get()
        if (token.isNullOrBlank()) {
            tripBackupStatus = "Link Google in Settings to load trips from the server"
            return
        }
        serverTripListLoading = true
        coroutineScope.launch {
            runCatching { collaborationApi.listTrips(token) }
                .onSuccess { remoteTrips ->
                    cloudTrips = remoteTrips
                    selectedServerTripIds = remoteTrips.map { it.id }.toSet()
                    showServerTripPicker = true
                }
                .onFailure { tripBackupStatus = it.message ?: "Could not list trips on the server" }
            serverTripListLoading = false
        }
    }

    fun openShareTrip(id: Long) {
        shareTripId = id
        inviteEmail = ""
        inviteRole = "viewer"
        inviteStatus = "Saving trip to the server…"
        coroutineScope.launch {
            runCatching { syncManager.shareTrip(id) }
                .onSuccess { shareTrip = it; inviteStatus = null }
                .onFailure { inviteStatus = it.message ?: "Could not open sharing" }
        }
    }

    LaunchedEffect(initialShareTripId) {
        initialShareTripId?.let { id ->
            openShareTrip(id)
            onShareTripHandled()
        }
    }
    LaunchedEffect(promptForServerTrips) {
        if (promptForServerTrips) showServerTripPrompt = true
        if (promptForServerTrips) onServerTripPromptHandled()
    }
    val exportTripLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val tripId = pendingTripExportId
        pendingTripExportId = null
        if (uri == null || tripId == null) {
            tripBackupStatus = "Trip export cancelled"
        } else {
            coroutineScope.launch {
                tripBackupStatus = "Exporting trip"
                tripBackupStatus = runCatching {
                    backupRepository.exportTripToUri(
                        tripId = tripId,
                        uri = uri
                    ).message
                }.getOrElse { error ->
                    error.message ?: "Trip could not be exported"
                }
            }
        }
    }
    val importTripLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            tripBackupStatus = "Trip import cancelled"
        } else {
            coroutineScope.launch {
                tripBackupStatus = "Importing selected trip export"
                tripBackupStatus = runCatching {
                    backupRepository.importTripExportFromUri(uri).message.also {
                        TripPlannerWidgetProvider.refresh(context)
                    }
                }.getOrElse { error ->
                    error.message ?: "Trip export could not be imported"
                }
            }
        }
    }

    val archivedTrips by database.tripDao().observeArchivedTripsForAccount(authSession.accountId).collectAsState(emptyList())
    LaunchedEffect(syncManager, tokenStore) {
        while (true) {
            if (tokenStore.get() != null) {
                runCatching { syncManager.syncAll() }.onSuccess { result ->
                    if (result.imported + result.updated > 0) {
                        tripBackupStatus = "Shared trips refreshed (${result.imported} added, ${result.updated} updated)"
                    }
                    if (result.conflicts > 0) tripBackupStatus = "A shared trip has edits to resolve"
                    cloudTrips = runCatching { collaborationApi.listTrips(tokenStore.get()!!) }.getOrDefault(cloudTrips)
                    pendingInvites = runCatching { syncManager.pendingInvites() }.getOrDefault(pendingInvites)
                }.onFailure { /* Keep offline planning available; retry on the next pass. */ }
            }
            kotlinx.coroutines.delay(20_000)
        }
    }
    TripBrowser(trips = trips, archived = archivedTrips, status = tripBackupStatus,
        header = {
            TopAppBar(title = { Text("Plan trips") },
                navigationIcon = { ActionIcon("Back", Icons.AutoMirrored.Outlined.ArrowBack, onClick = onBack) },
                actions = {
                    if (pendingInvites.isNotEmpty()) ActionIcon("Trip invitations", Icons.Outlined.MarkEmailUnread) { showPendingInvites = true }
                    ThemeToggleButton(appSkin, onAppSkinChange)
                })
        }, onNew = onNewTrip,
        onImport = { importTripLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
        onEdit = onEditTrip,
        onPullFromServer = ::openServerTripPicker,
        sharedTripIds = remember(trips, cloudTrips) {
            linkStore.links(authSession.accountId).map { it.first }.toSet()
        },
        onShare = ::openShareTrip,
        onExport = { tripId ->
            pendingTripExportId = tripId
            exportTripLauncher.launch("trip-planner-trip-" + tripId + ".json")
        },
        onArchive = { trip ->
            coroutineScope.launch {
                runCatching {
                    if (trip.isArchived) database.tripDao().restoreTrip(trip.id, System.currentTimeMillis())
                    else database.tripDao().archiveTrip(trip.id, System.currentTimeMillis())
                    TripPlannerWidgetProvider.refresh(context)
                }.onFailure { tripBackupStatus = it.message }
            }
        })
    if (shareTripId != null) {
        AlertDialog(
            onDismissRequest = { shareTripId = null; shareTrip = null },
            title = { Text("Share trip") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(shareTrip?.title ?: trips.firstOrNull { it.id == shareTripId }?.title.orEmpty())
                    shareTrip?.let { shared ->
                        Text("Saved to the Trip Planner server", color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Last saved ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(shared.updatedAt))} · Serial #${shared.serialNumber}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("Create a join link to let anyone you share it with sign in and edit this trip.", style = MaterialTheme.typography.bodySmall)
                        if (shared.role == "owner") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        coroutineScope.launch {
                                            inviteStatus = "Creating join link…"
                                            runCatching { syncManager.createJoinLink(shareTripId ?: return@launch) }
                                                .onSuccess { link ->
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("Trip Planner join link", link))
                                                    inviteStatus = "Join link copied. It expires in 30 days."
                                                }
                                                .onFailure { inviteStatus = it.message ?: "Join link could not be created" }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy join link")
                                }
                                OutlinedButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        coroutineScope.launch {
                                            inviteStatus = "Creating join link…"
                                            runCatching { syncManager.createJoinLink(shareTripId ?: return@launch) }
                                                .onSuccess { link ->
                                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_SUBJECT, "Join my trip: ${shared.title}")
                                                        putExtra(Intent.EXTRA_TEXT, "${shared.title}\nJoin and edit this trip: $link\nSign in or create a Trip Planner account to join.")
                                                    }
                                                    context.startActivity(Intent.createChooser(sendIntent, "Share trip invite"))
                                                    inviteStatus = "Join link ready. It expires in 30 days."
                                                }
                                                .onFailure { inviteStatus = it.message ?: "Join link could not be created" }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share invite…")
                                }
                            }
                        } else {
                            Text("Ask the trip organizer to create a join link for new travelers.", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("People with access", style = MaterialTheme.typography.titleSmall)
                        shared.members.forEach { member ->
                            Text("${member.displayName.ifBlank { member.email }}  •  ${if (member.role == "viewer") "Read only" else member.role}")
                        }
                        if (shared.pendingInvites.isNotEmpty()) {
                            Text("Invited", style = MaterialTheme.typography.titleSmall)
                            shared.pendingInvites.forEach { Text("${it.email}  •  ${if (it.role == "viewer") "Read only" else "Read and write"} · pending") }
                        }
                    }
                    if (shareTrip?.role == "owner" || shareTrip == null) {
                        OutlinedTextField(inviteEmail, { inviteEmail = it }, label = { Text("Gmail address") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = inviteRole == "viewer", onClick = { inviteRole = "viewer" }, label = { Text("Read only") })
                            FilterChip(selected = inviteRole == "editor", onClick = { inviteRole = "editor" }, label = { Text("Read and write") })
                        }
                    }
                    inviteStatus?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    val localId = shareTripId
                    val link = localId?.let { linkStore.get(authSession.accountId, it) }
                    if (link?.pendingConflict == true) {
                        Text("Both people edited this trip. Choose which version to keep.")
                    }
                }
            },
            confirmButton = {
                if (shareTrip != null && shareTrip?.role != "owner") {
                    TextButton(onClick = { shareTripId = null; shareTrip = null }) { Text("Done") }
                } else {
                    TextButton(onClick = {
                        val id = shareTripId ?: return@TextButton
                        val email = inviteEmail.trim()
                        if (email.isBlank()) { inviteStatus = "Enter their Gmail address"; return@TextButton }
                        coroutineScope.launch {
                            inviteStatus = "Creating invitation…"
                            runCatching { syncManager.invite(id, email, inviteRole) }
                                .onSuccess { updatedTrip ->
                                    shareTrip = updatedTrip
                                    inviteEmail = ""
                                    val access = if (inviteRole == "viewer") "read-only" else "read and write"
                                    val inviteUrl = "https://pcapphantom.com/tripper/?trip=${updatedTrip.id}"
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                                        putExtra(Intent.EXTRA_SUBJECT, "Trip Planner invitation: ${updatedTrip.title}")
                                        putExtra(Intent.EXTRA_TEXT, "${updatedTrip.title}\nYou have been invited with $access access. Sign in to Tripper using $email, then accept the invitation:\n$inviteUrl")
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Send trip invitation"))
                                    inviteStatus = "Invitation saved. Choose an app to send it."
                                }
                                .onFailure { inviteStatus = it.message ?: "Invite could not be sent" }
                        }
                    }) { Text("Invite") }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val id = shareTripId
                    if (id != null && linkStore.get(authSession.accountId, id)?.pendingConflict == true) {
                        TextButton(onClick = { coroutineScope.launch { runCatching { syncManager.keepLocalVersion(id) }.onSuccess { inviteStatus = "Your version was shared" }.onFailure { inviteStatus = it.message } } }) { Text("Keep mine") }
                        TextButton(onClick = { coroutineScope.launch { runCatching { syncManager.useRemoteVersion(id) }.onSuccess { inviteStatus = "Latest shared version loaded" }.onFailure { inviteStatus = it.message } } }) { Text("Use theirs") }
                    }
                    TextButton(onClick = { shareTripId = null; shareTrip = null }) { Text("Done") }
                }
            }
        )
    }
    if (showServerTripPrompt) {
        AlertDialog(
            onDismissRequest = { showServerTripPrompt = false },
            title = { Text("Load trips from the server?") },
            text = { Text("You can choose which saved trips to download to this phone. Nothing is copied until you confirm the selection.") },
            confirmButton = {
                TextButton(onClick = {
                    showServerTripPrompt = false
                    openServerTripPicker()
                }) { Text("Choose trips") }
            },
            dismissButton = {
                TextButton(onClick = { showServerTripPrompt = false }) { Text("Not now") }
            }
        )
    }
    if (showServerTripPicker) {
        val allSelected = cloudTrips.isNotEmpty() && selectedServerTripIds.containsAll(cloudTrips.map { it.id })
        AlertDialog(
            onDismissRequest = { showServerTripPicker = false },
            title = { Text("Download trips") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            selectedServerTripIds = if (allSelected) emptySet() else cloudTrips.map { it.id }.toSet()
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = allSelected,
                            onCheckedChange = { checked ->
                                selectedServerTripIds = if (checked) cloudTrips.map { it.id }.toSet() else emptySet()
                            },
                            enabled = cloudTrips.isNotEmpty()
                        )
                        Text("All", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider()
                    if (cloudTrips.isEmpty()) {
                        Text("No trips are currently available for this Google account.")
                    } else {
                        cloudTrips.forEach { serverTrip ->
                            val checked = serverTrip.id in selectedServerTripIds
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedServerTripIds = if (checked) selectedServerTripIds - serverTrip.id
                                    else selectedServerTripIds + serverTrip.id
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedServerTripIds = if (isChecked) selectedServerTripIds + serverTrip.id
                                        else selectedServerTripIds - serverTrip.id
                                    }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(serverTrip.title, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${if (serverTrip.role == "viewer") "Read only" else "Read and write"} · #${serverTrip.serialNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedServerTripIds.isNotEmpty() && !serverTripListLoading,
                    onClick = {
                        val selectedIds = selectedServerTripIds
                        showServerTripPicker = false
                        coroutineScope.launch {
                            tripBackupStatus = "Downloading selected trips…"
                            runCatching { syncManager.downloadTrips(selectedIds) }
                                .onSuccess { result ->
                                    TripPlannerWidgetProvider.refresh(context)
                                    tripBackupStatus = when {
                                        result.conflicts > 0 -> "${result.conflicts} selected trip(s) need edit conflict resolution"
                                        result.imported > 0 || result.updated > 0 -> "Downloaded ${result.imported} trip(s); refreshed ${result.updated}"
                                        else -> "Selected trips are already up to date on this phone"
                                    }
                                }
                                .onFailure { tripBackupStatus = it.message ?: "Could not download selected trips" }
                        }
                    }
                ) { Text("Download (${selectedServerTripIds.size})") }
            },
            dismissButton = {
                TextButton(onClick = { showServerTripPicker = false }) { Text("Cancel") }
            }
        )
    }
    if (showPendingInvites && pendingInvites.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showPendingInvites = false },
            title = { Text("Trip invitations") },
            text = { Column { pendingInvites.forEach { invite ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(invite.title.ifBlank { "Shared trip" }, fontWeight = FontWeight.SemiBold)
                        Text("From ${invite.ownerName.ifBlank { invite.ownerEmail }}")
                    }
                    TextButton(onClick = {
                        coroutineScope.launch {
                            runCatching {
                                val accepted = syncManager.acceptInvite(invite.id)
                                syncManager.downloadTrips(setOf(accepted.id))
                            }
                                .onSuccess { pendingInvites = pendingInvites.filterNot { it.id == invite.id }; tripBackupStatus = "Trip invitation accepted" }
                                .onFailure { tripBackupStatus = it.message ?: "Could not accept invitation" }
                        }
                    }) { Text("Accept") }
                }
            } } },
            confirmButton = { TextButton(onClick = { showPendingInvites = false }) { Text("Close") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UseExistingTripScreen(
    authSession: AuthSession, appSkin: AppSkin, onAppSkinChange: (AppSkin) -> Unit,
    onSignOut: () -> Unit, initialTripId: Long?, onEditTrip: (Long) -> Unit, onBack: () -> Unit
) {
    val context = LocalContext.current
    val database = (context.applicationContext as TripPlannerApplication).database
    val repository = remember(database, authSession.accountId) { TripRepository(database, authSession.accountId) }
    val trips by database.tripDao().observeActiveTripsForAccount(authSession.accountId).collectAsState(emptyList())
    var selectedTripId by rememberSaveable(initialTripId) { mutableStateOf(initialTripId) }
    val mapQuotaSessionKey = rememberSaveable(selectedTripId) { mutableStateOf("trip-${selectedTripId}-${UUID.randomUUID()}") }.value
    var selectedItemId by rememberSaveable { mutableStateOf<Long?>(null) }
    var tab by rememberSaveable { mutableStateOf("Itinerary") }
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val tripItems = remember { mutableStateListOf<TripObjectDraft>() }
    val trip = trips.firstOrNull { it.id == selectedTripId }
    val detail = tripItems.firstOrNull { it.id == selectedItemId }
    LaunchedEffect(initialTripId) { selectedItemId = null }
    fun back() {
        if (selectedItemId != null) selectedItemId = null
        else if (selectedTripId != null) selectedTripId = null
        else onBack()
    }
    BackHandler(selectedTripId != null) { back() }
    LaunchedEffect(selectedTripId) {
        tripItems.clear()
        if (selectedTripId != null) {
            loading = true; error = null
            runCatching { repository.getEditableTrip(selectedTripId!!) }
                .onSuccess { tripItems.addAll(it?.objects.orEmpty()) }
                .onFailure { error = it.message }
            loading = false
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(if (detail != null) "Trip item" else trip?.title ?: "Use a trip",
            maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { ActionIcon("Back", Icons.AutoMirrored.Outlined.ArrowBack, onClick = ::back) },
            actions = { ThemeToggleButton(appSkin, onAppSkinChange) })
    }) { padding ->
        if (trip == null) {
            val matching = trips.filter { it.title.contains(query, true) }
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { SearchField(query, { query = it }, "Search trips") }
                if (matching.isEmpty()) item { EmptyState("No saved trips", "Create a trip in Plan trips first.") }
                items(matching.size) { index ->
                    val entry = matching[index]
                    TripEntry(entry, { selectedTripId = entry.id })
                }
            }
        } else Column(Modifier.fillMaxSize().padding(padding)
            .verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (detail != null) {
                ReadOnlyItem(detail, tripItems.filter { it.id in detail.relatedObjectIds }) { selectedItemId = null }
            } else {
                SectionHeading(trip.destination, readableDates(trip.startDate, trip.endDate),
                    action = { ActionIcon("Edit trip", Icons.Outlined.Edit) { onEditTrip(trip.id) } })
                Text(if (context.isOnline()) "Saved on this device" else "Offline - saved on this device",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                WorkspaceTabs(listOf("Itinerary", "Map", "Bookings", "Details"), tab) { tab = it }
                if (loading) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                when (tab) {
                    "Itinerary" -> DayAgenda(tripItems, trip.startDate, trip.endDate) { selectedItemId = it.id }
                    "Map" -> {
                        TripMapView(tripItems, isGoogleApiAllowed = authSession.hasLinkedGoogleAccount,
                            quotaSessionKey = mapQuotaSessionKey,
                            googleApiBlockedReason = "Link Google in Account to load the online map.")
                        PrivateMapPresetPanel(tripItems, true, onOpenGoogleMaps = {
                            val mapIntent = GoogleMapsIntents.openMapIntent(tripItems)
                            if (mapIntent == null) error = "Add a Google Maps link, address, or coordinates to a trip item first."
                            else runCatching { context.startActivity(mapIntent) }
                                .onFailure { error = "No app can open this map link." }
                        })
                    }
                    "Bookings" -> {
                        BookingsPanel(tripItems)
                        TransportationBoardPanel(tripItems)
                    }
                    else -> {
                        TravelEssentialsPanel(tripItems)
                        SectionHeading("All items")
                        tripItems.sortedBy { it.priorityOrder }.forEach { entry ->
                            Row(Modifier.fillMaxWidth().clickable { selectedItemId = entry.id }.padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ItemSymbol(entry.type)
                                Text(entry.name, Modifier.weight(1f))
                                androidx.compose.material3.Icon(Icons.Outlined.ChevronRight, null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedTripCard(
    trip: TripEntity,
    actionLabel: String,
    secondaryActionLabel: String? = null,
    accent: Color,
    onClick: () -> Unit,
    onSecondaryClick: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = trip.title.firstOrNull()?.uppercase() ?: "T",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = trip.title.ifBlank { "Untitled trip" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tripDateRange(trip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End
            ) {
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text(actionLabel)
                }
                if (secondaryActionLabel != null && onSecondaryClick != null) {
                    OutlinedButton(
                        onClick = onSecondaryClick,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(secondaryActionLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTripsCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Text(
            modifier = Modifier.padding(16.dp),
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemPoolPanel(
    trips: List<TripEntity>, selectedTripPoolId: Long?, selectedTypeFilter: TripObjectType?,
    poolItems: List<PoolItemEntity>, totalItemCount: Int, currentTripObjectIds: Set<Long>,
    onSelectTripPool: (Long?) -> Unit, onSelectTypeFilter: (TripObjectType?) -> Unit,
    onUseItem: (PoolItemEntity) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PoolPicker(trips, selectedTripPoolId, onSelectTripPool)
        SearchField(query, { query = it }, "Search library")
        TypeFilters(selectedTypeFilter, onSelectTypeFilter)
        val matching = poolItems.filter { it.name.contains(query, true) }
        if (matching.isEmpty()) Text("No matching items", color = MaterialTheme.colorScheme.onSurfaceVariant)
        matching.forEach { item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                ItemSymbol(item.type)
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.SemiBold)
                    Text(item.type.displayName, style = MaterialTheme.typography.bodySmall)
                }
                ActionIcon(if (item.id in currentTripObjectIds) "Already linked" else "Link " + item.name,
                    if (item.id in currentTripObjectIds) Icons.Outlined.Check else Icons.Outlined.Add,
                    enabled = item.id !in currentTripObjectIds) { onUseItem(item) }
            }
        }
    }
}

@Composable
private fun PoolItemRow(
    poolItem: PoolItemEntity,
    isAlreadyInTrip: Boolean,
    onUseItem: () -> Unit
) {
    val accent = accentForTripObjectType(poolItem.type)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = poolItem.type.displayName.first().uppercase(),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = poolItem.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = poolItem.type.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = onUseItem,
            enabled = !isAlreadyInTrip
        ) {
            Text(if (isAlreadyInTrip) "In trip" else "Use")
        }
    }
}

@Composable
private fun HomeActionCard(
    title: String,
    subtitle: String,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp),
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title.first().uppercase(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PrimaryMenuButton(
    label: String,
    onClick: () -> Unit
) {
    Button(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        onClick = onClick,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SecondaryMenuButton(label: String) {
    Button(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        onClick = {},
        enabled = false,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Text(text = label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun AppHeaderBar(
    modifier: Modifier = Modifier,
    displayName: String = "Local account",
    linkedGoogleDisplayName: String? = null,
    onSignOut: (() -> Unit)? = null,
    appSkin: AppSkin? = null,
    onAppSkinChange: ((AppSkin) -> Unit)? = null,
    onAbout: (() -> Unit)? = null
) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_brand_mark),
            contentDescription = null,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
        )
        Text("Trip Planner", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (appSkin != null && onAppSkinChange != null) {
            ThemeToggleButton(appSkin, onAppSkinChange)
        }
        ActionIcon("About", androidx.compose.material.icons.Icons.Outlined.Info,
            onClick = { if (onAbout != null) onAbout() else showAbout = true })
    }
    if (showAbout) AboutDialog { showAbout = false }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val uriHandler = LocalUriHandler.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About Trip Planner") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Developer: Andrei Efremuahkin")
                TextButton(onClick = { uriHandler.openUri("mailto:andrei.efr@gmail.com") }) {
                    Text("Email: andrei.efr@gmail.com")
                }
                TextButton(onClick = { uriHandler.openUri("https://github.com/efremandrei/TripPlanner") }) {
                    Text("GitHub: https://github.com/efremandrei/TripPlanner")
                }
                Text("Version: ${BuildConfig.VERSION_NAME} build ${BuildConfig.VERSION_CODE}")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
        dismissButton = {
            TextButton(onClick = { activity?.let(AppUpdateChecker::checkNow) }) {
                Text("Check for updates")
            }
        }
    )
}

@Composable
private fun ThemeToggleButton(
    appSkin: AppSkin,
    onAppSkinChange: (AppSkin) -> Unit
) {
    val systemIsDark = isSystemInDarkTheme()
    val isDark = when (appSkin) {
        AppSkin.System -> systemIsDark
        AppSkin.Light -> false
        AppSkin.Dark -> true
    }
    val actionLabel = if (isDark) "Use light theme" else "Use dark theme"
    val iconColor = MaterialTheme.colorScheme.onSurface
    val cutoutColor = MaterialTheme.colorScheme.background

    IconButton(
        modifier = Modifier.semantics { contentDescription = actionLabel },
        onClick = {
            onAppSkinChange(if (isDark) AppSkin.Light else AppSkin.Dark)
        }
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            if (isDark) {
                drawCircle(
                    color = iconColor,
                    radius = size.minDimension * 0.22f,
                    center = center,
                    style = Stroke(width = size.minDimension * 0.08f)
                )
                repeat(8) { index ->
                    val angle = Math.toRadians(index * 45.0)
                    val innerRadius = size.minDimension * 0.34f
                    val outerRadius = size.minDimension * 0.46f
                    drawLine(
                        color = iconColor,
                        start = Offset(
                            x = center.x + (kotlin.math.cos(angle) * innerRadius).toFloat(),
                            y = center.y + (kotlin.math.sin(angle) * innerRadius).toFloat()
                        ),
                        end = Offset(
                            x = center.x + (kotlin.math.cos(angle) * outerRadius).toFloat(),
                            y = center.y + (kotlin.math.sin(angle) * outerRadius).toFloat()
                        ),
                        strokeWidth = size.minDimension * 0.08f,
                        cap = StrokeCap.Round
                    )
                }
            } else {
                drawCircle(
                    color = iconColor,
                    radius = size.minDimension * 0.36f,
                    center = center
                )
                drawCircle(
                    color = cutoutColor,
                    radius = size.minDimension * 0.34f,
                    center = Offset(
                        x = center.x + size.minDimension * 0.17f,
                        y = center.y - size.minDimension * 0.12f
                    )
                )
            }
        }
    }
}

@Composable
private fun TripHeroPanel(title: String, subtitle: String, status: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TripHeroVisual(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFB07C),
                    Color(0xFF86C7D4),
                    Color(0xFF176B5B)
                )
            )
        )
        drawCircle(
            color = Color(0xFFFFE6A3),
            radius = size.minDimension * 0.11f,
            center = Offset(size.width * 0.78f, size.height * 0.27f)
        )

        val hill = Path().apply {
            moveTo(0f, size.height * 0.74f)
            cubicTo(
                size.width * 0.25f,
                size.height * 0.58f,
                size.width * 0.43f,
                size.height * 0.78f,
                size.width * 0.68f,
                size.height * 0.61f
            )
            cubicTo(
                size.width * 0.86f,
                size.height * 0.49f,
                size.width,
                size.height * 0.66f,
                size.width,
                size.height * 0.66f
            )
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path = hill, color = Color(0xFF0E4F43))

        val templeRoof = Path().apply {
            moveTo(size.width * 0.13f, size.height * 0.59f)
            lineTo(size.width * 0.35f, size.height * 0.38f)
            lineTo(size.width * 0.58f, size.height * 0.59f)
            lineTo(size.width * 0.52f, size.height * 0.63f)
            lineTo(size.width * 0.35f, size.height * 0.49f)
            lineTo(size.width * 0.19f, size.height * 0.63f)
            close()
        }
        drawPath(path = templeRoof, color = Color(0xFFE36D3C))
        drawRect(
            color = Color(0xFFFFD092),
            topLeft = Offset(size.width * 0.24f, size.height * 0.62f),
            size = Size(size.width * 0.22f, size.height * 0.16f)
        )
        drawLine(
            color = Color(0xFF4F7CAC),
            start = Offset(size.width * 0.12f, size.height * 0.84f),
            end = Offset(size.width * 0.88f, size.height * 0.54f),
            strokeWidth = 7f,
            cap = StrokeCap.Round
        )
        listOf(
            Offset(size.width * 0.20f, size.height * 0.81f),
            Offset(size.width * 0.53f, size.height * 0.68f),
            Offset(size.width * 0.82f, size.height * 0.56f)
        ).forEachIndexed { index, offset ->
            drawCircle(
                color = if (index == 1) Color(0xFFFF8A3D) else Color(0xFF00A6A6),
                radius = 11f,
                center = offset
            )
            drawCircle(
                color = Color.White,
                radius = 4f,
                center = offset
            )
        }
    }
}

@Composable
private fun TripSummaryStrip(
    firstTitle: String,
    firstSubtitle: String,
    secondTitle: String,
    secondSubtitle: String,
    status: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SummaryMetric(
                modifier = Modifier.weight(1f),
                title = firstTitle,
                subtitle = firstSubtitle
            )
            SummaryMetric(
                modifier = Modifier.weight(1f),
                title = secondTitle,
                subtitle = secondSubtitle
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFD7FFE7))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFF176B5B),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DashboardPreviewPanel() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Your itinerary",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        PreviewTimelineItem(
            time = "09:00",
            title = "Hotel check-in",
            tag = "Hotel",
            accent = MaterialTheme.colorScheme.primary
        )
        PreviewTimelineItem(
            time = "13:00",
            title = "Lunch near the old town",
            tag = "Food",
            accent = Color(0xFFFF8A3D)
        )
        PreviewTimelineItem(
            time = "17:30",
            title = "Sunset attraction",
            tag = "Activity",
            accent = Color(0xFF6C63FF)
        )
    }
}

@Composable
private fun PreviewTimelineItem(
    time: String,
    title: String,
    tag: String,
    accent: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            modifier = Modifier.width(48.dp),
            text = time,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = tag.first().uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = tag,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
    }
}

@Composable
private fun BottomAppNavigation(
    activeItem: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Home", "My Trips", "Explore", "Community", "Profile").forEach { item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                if (item == activeItem) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                                } else {
                                    Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.first().uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (item == activeItem) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Text(
                        text = item,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item == activeItem) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlanNewTripScreen(
    authSession: AuthSession,
    cloudTokenStore: TripCloudTokenStore? = null,
    appSkin: AppSkin,
    onAppSkinChange: (AppSkin) -> Unit,
    editingTripId: Long?,
    onUnsavedChanges: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    var savedTripId by rememberSaveable(editingTripId) { mutableStateOf(editingTripId) }
    val mapQuotaSessionKey = rememberSaveable(editingTripId) {
        mutableStateOf(editingTripId?.let { "trip-editor-$it" } ?: "trip-editor-${UUID.randomUUID()}")
    }.value
    var isSaving by remember { mutableStateOf(false) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    var showItemDiscardConfirmation by remember { mutableStateOf(false) }
    var lastSaved by remember(editingTripId) { mutableStateOf<TripEditorSnapshot?>(null) }
    var destination by rememberSaveable(editingTripId) { mutableStateOf("") }
    var startDate by rememberSaveable(editingTripId) { mutableStateOf("") }
    var endDate by rememberSaveable(editingTripId) { mutableStateOf("") }
    var editorPage by rememberSaveable(editingTripId) {
        mutableStateOf(TripEditorPage.General)
    }
    var selectedObjectType by rememberSaveable(editingTripId) { mutableStateOf(TripObjectType.FAMILY_MEMBER) }
    var objectName by rememberSaveable(editingTripId) { mutableStateOf("") }
    var priorityOrder by rememberSaveable(editingTripId) { mutableStateOf("1") }
    var editingObjectId by rememberSaveable(editingTripId) { mutableStateOf<Long?>(null) }
    var nextObjectId by rememberSaveable(editingTripId) { mutableLongStateOf(-1L) }
    var saveStatus by rememberSaveable(editingTripId) { mutableStateOf<String?>(null) }
    var googleFetchStatus by rememberSaveable(editingTripId) { mutableStateOf<String?>(null) }
    var googlePlaceSearchQuery by rememberSaveable(editingTripId) { mutableStateOf("") }
    var googlePlaceSearchStatus by rememberSaveable(editingTripId) { mutableStateOf<String?>(null) }
    var isSearchingGooglePlaces by remember { mutableStateOf(false) }
    var isFetchingGoogleDetails by remember { mutableStateOf(false) }
    var isLoadingTrip by remember(editingTripId) { mutableStateOf(editingTripId != null) }
    var selectedPoolTripId by rememberSaveable(editingTripId) { mutableStateOf<Long?>(null) }
    var selectedPoolTypeFilter by rememberSaveable(editingTripId) {
        mutableStateOf<TripObjectType?>(null)
    }
    var showLinkedItemPicker by rememberSaveable(editingTripId, editingObjectId) {
        mutableStateOf(false)
    }
    val attributeValues = remember(editingTripId) { mutableStateMapOf<TripObjectAttribute, String>() }
    val relatedObjectIds = remember(editingTripId) { mutableStateListOf<Long>() }
    val tripObjects = remember(editingTripId) { mutableStateListOf<TripObjectDraft>() }
    val googlePlaceSearchResults = remember(editingTripId) {
        mutableStateListOf<GooglePlaceSearchResult>()
    }
    val context = LocalContext.current
    val database = (context.applicationContext as TripPlannerApplication).database
    val activeTrips by database.tripDao()
        .observeActiveTripsForAccount(authSession.accountId)
        .collectAsState(initial = emptyList())
    val generalPoolItems by database.poolItemDao().observeGeneralPoolItems().collectAsState(initial = emptyList())
    val selectedTripPoolItems by remember(database, selectedPoolTripId) {
        selectedPoolTripId?.let { tripId ->
            database.poolItemDao().observeTripPoolItems(tripId)
        } ?: flowOf(emptyList<PoolItemEntity>())
    }.collectAsState(initial = emptyList())
    val tripRepository = remember(database, authSession.accountId) {
        TripRepository(
            database = database,
            ownerAccountId = authSession.accountId
        )
    }
    val cloudBackupRepository = remember(database, authSession.accountId) {
        TripBackupRepository(context.applicationContext, database, authSession.accountId)
    }
    val googleApiUsageLimiter = remember(context) {
        GoogleApiUsageLimiter(context.applicationContext)
    }
    val googlePlacesRepository = remember(database, googleApiUsageLimiter) {
        GooglePlacesRepository(
            context = context.applicationContext,
            cacheDao = database.googlePlaceCacheDao(),
            usageLimiter = googleApiUsageLimiter
        )
    }
    val coroutineScope = rememberCoroutineScope()
    val cloudLinkStore = remember(context) { TripCloudLinkStore(context.applicationContext) }
    val cloudSyncManager = remember(authSession.accountId, database, cloudTokenStore, cloudLinkStore) {
        if (cloudTokenStore == null) null else TripCloudSyncManager(
            authSession.accountId, database, cloudBackupRepository, cloudTokenStore, cloudLinkStore
        )
    }
    val readOnlySharedTrip = savedTripId?.let { cloudLinkStore.get(authSession.accountId, it)?.role == "viewer" } == true

    LaunchedEffect(savedTripId, tripRepository) {
        if (savedTripId == null) {
            isLoadingTrip = false
            return@LaunchedEffect
        }

        isLoadingTrip = true
        runCatching {
            tripRepository.getEditableTrip(savedTripId!!)
        }.onSuccess { editableTrip ->
            if (editableTrip == null) {
                saveStatus = "Trip #$editingTripId was not found"
            } else {
                destination = editableTrip.trip.destination
                startDate = editableTrip.trip.startDate
                endDate = editableTrip.trip.endDate
                tripObjects.clear()
                tripObjects.addAll(editableTrip.objects)
                lastSaved = TripEditorSnapshot(destination, startDate, endDate, tripObjects.toList())
                nextObjectId = -1L
                priorityOrder = (
                    (editableTrip.objects.maxOfOrNull { it.priorityOrder } ?: 0) + 1
                ).toString()
                saveStatus = null
            }
        }.onFailure { error ->
            saveStatus = error.message ?: "Trip could not be loaded"
        }
        isLoadingTrip = false
    }

    fun nextAvailablePriority(): Int {
        val usedOrders = tripObjects.map { it.priorityOrder }.toSet()
        return generateSequence(1) { it + 1 }
            .first { it !in usedOrders }
    }

    fun resetObjectForm() {
        selectedObjectType = TripObjectType.FAMILY_MEMBER
        objectName = ""
        priorityOrder = nextAvailablePriority().toString()
        editingObjectId = null
        attributeValues.clear()
        relatedObjectIds.clear()
        googleFetchStatus = null
        googlePlaceSearchQuery = ""
        googlePlaceSearchStatus = null
        googlePlaceSearchResults.clear()
    }

    fun editObject(tripObject: TripObjectDraft) {
        saveStatus = null
        selectedObjectType = tripObject.type
        objectName = tripObject.name
        priorityOrder = tripObject.priorityOrder.toString()
        editingObjectId = tripObject.id
        attributeValues.clear()
        attributeValues.putAll(tripObject.attributes)
        relatedObjectIds.clear()
        relatedObjectIds.addAll(tripObject.relatedObjectIds)
        googleFetchStatus = null
        googlePlaceSearchQuery = tripObject.name
        googlePlaceSearchStatus = null
        googlePlaceSearchResults.clear()
        editorPage = TripEditorPage.ItemEditor
    }

    fun applyGooglePlaceDetails(details: GooglePlaceDetails) {
        if (objectName.isBlank()) {
            details.displayName?.let { objectName = it }
        }

        fun setAttribute(attribute: TripObjectAttribute, value: String?) {
            if (attribute in selectedObjectType.attributes && !value.isNullOrBlank()) {
                attributeValues[attribute] = value
            }
        }

        setAttribute(TripObjectAttribute.GOOGLE_PLACE_ID, details.placeId)
        setAttribute(TripObjectAttribute.ADDRESS, details.formattedAddress)
        setAttribute(TripObjectAttribute.LATITUDE, details.latitude?.toString())
        setAttribute(TripObjectAttribute.LONGITUDE, details.longitude?.toString())
        setAttribute(TripObjectAttribute.PHONE_NUMBER, details.phoneNumber)
        setAttribute(TripObjectAttribute.WEBSITE_URL, details.websiteUrl)
        setAttribute(TripObjectAttribute.GOOGLE_MAPS_URL, details.googleMapsUri)
        setAttribute(TripObjectAttribute.WORKING_HOURS, details.openingHours)
    }

    val parsedPriorityOrder = priorityOrder.toIntOrNull()
    val priorityError = when {
        priorityOrder.isBlank() -> null
        parsedPriorityOrder == null -> "Enter a number"
        parsedPriorityOrder < 1 -> "Use 1 or higher"
        tripObjects.any {
            it.priorityOrder == parsedPriorityOrder && it.id != editingObjectId
        } -> "Order number already used"
        else -> null
    }
    val canSaveObject = objectName.isNotBlank() &&
        parsedPriorityOrder != null &&
        priorityError == null
    val googlePlaceId = attributeValues[TripObjectAttribute.GOOGLE_PLACE_ID].orEmpty().trim()
    val canUseOnlineGoogleApis = authSession.hasLinkedGoogleAccount
    val canFetchGoogleDetails = selectedObjectType.supportsGooglePlaceDetails() &&
        googlePlaceId.isNotBlank() &&
        !isFetchingGoogleDetails

    fun fetchGoogleDetails(
        placeId: String,
        statusPrefix: String = "Google details"
    ) {
        coroutineScope.launch {
            isFetchingGoogleDetails = true
            googleFetchStatus = null
            val cachedOnly = !context.isOnline()
            runCatching {
                if (cachedOnly) {
                    googlePlacesRepository.getCachedPlace(placeId)
                        ?: error("No cached Google details for this place ID")
                } else if (!canUseOnlineGoogleApis) {
                    error("Link Google in Account before searching online")
                } else {
                    googlePlacesRepository.fetchAndCachePlace(placeId)
                }
            }.onSuccess { details ->
                applyGooglePlaceDetails(details)
                googleFetchStatus = if (cachedOnly) {
                    "Cached Google details applied"
                } else {
                    "$statusPrefix saved locally"
                }
            }.onFailure { error ->
                googleFetchStatus = error.message ?: "Google details unavailable"
            }
            isFetchingGoogleDetails = false
        }
    }

    fun searchGooglePlaces() {
        coroutineScope.launch {
            isSearchingGooglePlaces = true
            googlePlaceSearchStatus = null
            googlePlaceSearchResults.clear()
            runCatching {
                when {
                    !context.isOnline() -> error("Connect to internet to search Google Places")
                    !canUseOnlineGoogleApis -> error("Link Google in Account before searching online")
                    else -> googlePlacesRepository.searchPlaces(googlePlaceSearchQuery)
                }
            }.onSuccess { results ->
                googlePlaceSearchResults.addAll(results)
                googlePlaceSearchStatus = if (results.isEmpty()) {
                    "No Google Places results"
                } else {
                    "${results.size} Google Places results"
                }
            }.onFailure { error ->
                googlePlaceSearchStatus = error.message ?: "Google Places search unavailable"
            }
            isSearchingGooglePlaces = false
        }
    }

    fun selectGooglePlaceSearchResult(result: GooglePlaceSearchResult) {
        attributeValues[TripObjectAttribute.GOOGLE_PLACE_ID] = result.placeId
        if (objectName.isBlank()) {
            objectName = result.primaryText
        }
        googlePlaceSearchStatus = "Selected ${result.primaryText}"
        fetchGoogleDetails(
            placeId = result.placeId,
            statusPrefix = "Selected Google place"
        )
    }

    fun openNewItemEditor() {
        resetObjectForm()
        saveStatus = null
        editorPage = TripEditorPage.ItemEditor
    }

    fun closeItemEditor() {
        resetObjectForm()
        editorPage = TripEditorPage.Items
    }

    val snapshot = TripEditorSnapshot(destination, startDate, endDate, tripObjects.toList())
    val hasChanges = lastSaved?.let { snapshot != it }
        ?: (destination.isNotBlank() || startDate.isNotBlank() || endDate.isNotBlank() || tripObjects.isNotEmpty())
    LaunchedEffect(hasChanges, editorPage) {
        onUnsavedChanges(hasChanges || editorPage == TripEditorPage.ItemEditor)
    }

    fun saveTrip(items: List<TripObjectDraft> = tripObjects.toList(), afterSave: () -> Unit = {}) {
        if (readOnlySharedTrip) {
            saveStatus = "This shared trip is read-only for your Google account"
            return
        }
        if (isSaving) return
        val pending = TripEditorSnapshot(destination, startDate, endDate, items)
        if (!pending.canSave) return
        val existingId = savedTripId
        isSaving = true
        saveStatus = null
        coroutineScope.launch {
            runCatching {
                val result = if (existingId == null) {
                    tripRepository.createTrip(pending.destination, pending.startDate, pending.endDate, pending.items)
                } else {
                    tripRepository.updateTrip(existingId, pending.destination, pending.startDate, pending.endDate, pending.items)
                }
                if (existingId != null && cloudSyncManager != null && cloudLinkStore.get(authSession.accountId, result.tripId) != null) {
                        runCatching { cloudSyncManager.syncTripAfterSave(result.tripId) }
                        .onFailure { syncError ->
                            saveStatus = if ((syncError as? TripCollaborationApiException)?.statusCode == 409) {
                                "Saved on this device. Shared edits need conflict resolution."
                            } else {
                                "Saved on this device. Sharing sync will retry when online."
                            }
                        }
                }
                tripRepository.getEditableTrip(result.tripId) ?: error("Saved trip could not be loaded")
            }.onSuccess { saved ->
                savedTripId = saved.trip.id
                tripObjects.clear(); tripObjects.addAll(saved.objects)
                lastSaved = TripEditorSnapshot(pending.destination, pending.startDate, pending.endDate, saved.objects)
                if (saveStatus == null) saveStatus = "Saved on this device"
                TripPlannerWidgetProvider.refresh(context)
                if (existingId == null) editorPage = TripEditorPage.Items
                afterSave()
            }.onFailure { saveStatus = it.message ?: "Trip could not be saved" }
            isSaving = false
        }
    }

    fun saveItem() {
        val savedObject = TripObjectDraft(editingObjectId ?: nextObjectId--, selectedObjectType, objectName.trim(),
            parsedPriorityOrder ?: nextAvailablePriority(),
            selectedObjectType.attributes.associateWith { attributeValues[it].orEmpty().trim() }.filterValues { it.isNotBlank() },
            relatedObjectIds.toSet())
        val items = tripObjects.filterNot { it.id == savedObject.id } + savedObject
        saveTrip(items) { resetObjectForm(); editorPage = TripEditorPage.Items }
    }

    fun navigateBack() {
        if (isSaving) return
        when (editorPage) {
            TripEditorPage.General -> if (hasChanges) showDiscardConfirmation = true else onBack()
            TripEditorPage.Items, TripEditorPage.Itinerary, TripEditorPage.Map, TripEditorPage.Bookings -> editorPage = TripEditorPage.General
            TripEditorPage.LibraryPicker -> editorPage = TripEditorPage.Items
            TripEditorPage.ItemEditor -> {
                val original = tripObjects.firstOrNull { it.id == editingObjectId }
                val changed = if (original == null) {
                    objectName.isNotBlank() || attributeValues.values.any { it.isNotBlank() } || relatedObjectIds.isNotEmpty()
                } else {
                    original.name != objectName.trim() || original.type != selectedObjectType ||
                        original.priorityOrder != parsedPriorityOrder || original.relatedObjectIds != relatedObjectIds.toSet() ||
                        original.attributes != selectedObjectType.attributes.associateWith { attributeValues[it].orEmpty().trim() }.filterValues { it.isNotBlank() }
                }
                if (changed) showItemDiscardConfirmation = true else closeItemEditor()
            }
        }
    }

    BackHandler {
        navigateBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (editorPage) {
                            TripEditorPage.General -> {
                                if (savedTripId == null) "New trip" else destination.ifBlank { "Edit trip" }
                            }
                            TripEditorPage.Items -> "Trip items"
                            TripEditorPage.Itinerary -> "Plan itinerary"
                            TripEditorPage.Map -> "Trip map"
                            TripEditorPage.Bookings -> "Bookings"
                            TripEditorPage.LibraryPicker -> "Choose saved items"
                            TripEditorPage.ItemEditor -> {
                                if (editingObjectId == null) {
                                    "Add trip item"
                                } else {
                                    "Edit ${selectedObjectType.displayName}"
                                }
                            }
                        }, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    ActionIcon("Back", Icons.AutoMirrored.Outlined.ArrowBack, onClick = ::navigateBack)
                },
                actions = {
                    ThemeToggleButton(
                        appSkin = appSkin,
                        onAppSkinChange = onAppSkinChange
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (editorPage != TripEditorPage.LibraryPicker) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        saveStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (editorPage == TripEditorPage.ItemEditor) priorityError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (hasChanges && savedTripId != null && editorPage != TripEditorPage.ItemEditor) {
                            Text("Unsaved changes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (savedTripId == null || hasChanges || editorPage == TripEditorPage.ItemEditor) {
                        if (!readOnlySharedTrip) Button(onClick = { if (editorPage == TripEditorPage.ItemEditor) saveItem() else saveTrip() },
                            enabled = snapshot.canSave && !isLoadingTrip && !isSaving && !readOnlySharedTrip &&
                                (if (editorPage == TripEditorPage.ItemEditor) canSaveObject else savedTripId == null || hasChanges),
                            modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(8.dp)) {
                            androidx.compose.material3.Icon(Icons.Outlined.Save, null)
                            Spacer(Modifier.width(8.dp))
                            Text(when { isSaving -> "Saving..."; editorPage == TripEditorPage.ItemEditor -> "Save item";
                                savedTripId == null -> "Create trip"; else -> "Save trip" })
                        }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(remember(editorPage) { androidx.compose.foundation.ScrollState(0) })
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (readOnlySharedTrip) {
                Text("Read-only shared trip · changes cannot be saved", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge)
            }
            if (savedTripId != null && editorPage != TripEditorPage.ItemEditor && editorPage != TripEditorPage.LibraryPicker) {
                WorkspaceTabs(listOf("Trip", "Items", "Itinerary", "Map"),
                    if (editorPage == TripEditorPage.General) "Trip" else editorPage.name) {
                    if (!isSaving) editorPage = if (it == "Trip") TripEditorPage.General else TripEditorPage.valueOf(it)
                }
            }
            if (editorPage == TripEditorPage.Itinerary) {
                DayAgenda(tripObjects, startDate, endDate, ::editObject)
            }
            if (editorPage == TripEditorPage.General) {
                if (savedTripId != null) SectionHeading("Trip details", readableDates(startDate, endDate))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = destination,
                            onValueChange = { destination = it; saveStatus = null },
                            enabled = !isSaving && !readOnlySharedTrip,
                            label = { Text("Destination") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words
                            )
                        )
                        TripDatePickerField(
                            label = "Start date",
                            value = startDate,
                            onValueChange = { startDate = it; saveStatus = null }
                        )
                        TripDatePickerField(
                            label = "End date",
                            value = endDate,
                            onValueChange = { endDate = it; saveStatus = null }
                        )
                }
                if ((startDate.isNotBlank() || endDate.isNotBlank()) && !validTripDates(startDate, endDate)) {
                    Text("Choose both dates, with the end on or after the start.", color = MaterialTheme.colorScheme.error)
                }
                if (savedTripId != null) ExpandableSection("Bookings & transportation") {
                    BookingsPanel(tripObjects)
                    TransportationBoardPanel(tripObjects)
                }
            }
            if (editorPage == TripEditorPage.LibraryPicker) {
                val tripObjectIds = tripObjects.map { it.id }.toSet()
                val selectedPoolItems = if (selectedPoolTripId == null) {
                    generalPoolItems
                } else {
                    selectedTripPoolItems
                }
                val visiblePoolItems = selectedPoolItems.filter { poolItem ->
                    selectedPoolTypeFilter == null || poolItem.type == selectedPoolTypeFilter
                }
                ItemPoolPanel(
                    trips = activeTrips,
                    selectedTripPoolId = selectedPoolTripId,
                    selectedTypeFilter = selectedPoolTypeFilter,
                    poolItems = visiblePoolItems,
                    totalItemCount = selectedPoolItems.size,
                    currentTripObjectIds = tripObjectIds,
                    onSelectTripPool = { selectedPoolTripId = it },
                    onSelectTypeFilter = { selectedPoolTypeFilter = it },
                    onUseItem = { poolItem ->
                        coroutineScope.launch {
                            val pooledDraft = tripRepository.getPoolItemDraft(poolItem.id)
                                ?: return@launch
                            val currentObjectIds = tripObjects.map { it.id }.toSet()
                            upsertTripObject(
                                tripObjects = tripObjects,
                                savedObject = pooledDraft.copy(
                                    priorityOrder = nextAvailablePriority(),
                                    relatedObjectIds = pooledDraft.relatedObjectIds
                                        .filter { it in currentObjectIds }
                                        .toSet()
                                )
                            )
                            saveTrip() { editorPage = TripEditorPage.Items }
                        }
                    }
                )
            }
            if (editorPage == TripEditorPage.Items) {
                SectionHeading("Trip items", tripObjects.size.toString() + if (tripObjects.size == 1) " item" else " items")
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    onClick = ::openNewItemEditor,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    androidx.compose.material3.Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("New item")
                }
                OutlinedButton(onClick = { editorPage = TripEditorPage.LibraryPicker },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    androidx.compose.material3.Icon(Icons.Outlined.Bookmarks, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add saved item")
                }

                if (tripObjects.isEmpty()) {
                    EmptyTripsCard(text = "No trip items yet")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tripObjects
                            .sortedBy { it.priorityOrder }
                            .forEach { tripObject ->
                                EditableTripRow(tripObject, onEdit = { editObject(tripObject) },
                                    canUp = tripObject.id != tripObjects.minByOrNull { it.priorityOrder }?.id,
                                    canDown = tripObject.id != tripObjects.maxByOrNull { it.priorityOrder }?.id,
                                    onUp = {
                                        saveStatus = null
                                        val moved = moveTripItem(tripObjects.toList(), tripObject.id, -1)
                                        tripObjects.clear(); tripObjects.addAll(moved)
                                    },
                                    onDown = {
                                        saveStatus = null
                                        val moved = moveTripItem(tripObjects.toList(), tripObject.id, 1)
                                        tripObjects.clear(); tripObjects.addAll(moved)
                                    },
                                    onRemove = {
                                        saveStatus = null
                                        val remaining = removeTripItem(tripObjects.toList(), tripObject.id)
                                        tripObjects.clear(); tripObjects.addAll(remaining)
                                    })
                            }
                    }
                }

            }
            if (editorPage == TripEditorPage.ItemEditor) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ItemTypePicker(selectedObjectType) { type ->
                        if (type != selectedObjectType) {
                            selectedObjectType = type
                            googleFetchStatus = null
                            googlePlaceSearchStatus = null
                            googlePlaceSearchResults.clear()
                        }
                    }
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = objectName,
                        onValueChange = { objectName = it },
                        label = { Text("${selectedObjectType.displayName} name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words
                        )
                    )
                    if (selectedObjectType.supportsGooglePlaceDetails()) {
                        ExpandableSection("Find on Google Maps") {
                        GooglePlaceSearchPanel(
                            query = googlePlaceSearchQuery,
                            onQueryChange = { googlePlaceSearchQuery = it },
                            results = googlePlaceSearchResults,
                            status = googlePlaceSearchStatus,
                            isSearching = isSearchingGooglePlaces,
                            isFetchingDetails = isFetchingGoogleDetails,
                            onSearch = ::searchGooglePlaces,
                            onSelectResult = ::selectGooglePlaceSearchResult
                        )
                        }
                    }
                    AttributeSections(selectedObjectType, { attributeValues[it].orEmpty() },
                        { attribute, value -> attributeValues[attribute] = value })
                    if (TripObjectAttribute.NOTES in selectedObjectType.attributes) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Notes",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                modifier = Modifier.fillMaxWidth(),
                                value = attributeValues[TripObjectAttribute.NOTES].orEmpty(),
                                onValueChange = {
                                    attributeValues[TripObjectAttribute.NOTES] = it
                                },
                                label = { Text("Add notes") },
                                minLines = 4,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences
                                )
                            )
                        }
                    }
                    ExpandableSection("Order & advanced settings") {
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = priorityOrder,
                        onValueChange = { priorityOrder = it.filter(Char::isDigit) },
                        label = { Text("Priority / order") },
                        singleLine = true,
                        isError = priorityError != null,
                        supportingText = priorityError?.let { error ->
                            { Text(error) }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        )
                    )
                        if (selectedObjectType.supportsGooglePlaceDetails()) {
                            OutlinedButton(onClick = { fetchGoogleDetails(googlePlaceId) }, enabled = canFetchGoogleDetails) {
                                Text("Refresh Google details")
                            }
                        }
                    }
                    googleFetchStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    val relatedObjectCandidates = tripObjects
                        .filter { it.id != editingObjectId }
                        .sortedBy { it.priorityOrder }
                    if (relatedObjectCandidates.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Linked items",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${relatedObjectIds.size} selected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { showLinkedItemPicker = !showLinkedItemPicker }
                            ) {
                                Text(if (showLinkedItemPicker) "Hide" else "Show")
                            }
                        }
                        if (showLinkedItemPicker) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                relatedObjectCandidates.forEach { tripObject ->
                                    val isRelated = tripObject.id in relatedObjectIds
                                    FilterChip(
                                        selected = isRelated,
                                        onClick = {
                                            if (isRelated) {
                                                relatedObjectIds.remove(tripObject.id)
                                            } else {
                                                relatedObjectIds.add(tripObject.id)
                                            }
                                        },
                                        label = {
                                            Text("${tripObject.priorityOrder}. ${tripObject.name}")
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                }
                            }
                        }
                    }

                }
            }
            if (editorPage == TripEditorPage.Map) {
                TripMapView(
                    tripObjects = tripObjects,
                    isGoogleApiAllowed = authSession.hasLinkedGoogleAccount,
                    quotaSessionKey = mapQuotaSessionKey,
                    googleApiBlockedReason = "Link Google in Account to load the online map. Saved places remain available offline."
                )
                PrivateMapPresetPanel(
                    tripObjects = tripObjects,
                    isSavedTrip = savedTripId != null,
                    onOpenGoogleMaps = {
                        val mapIntent = GoogleMapsIntents.openMapIntent(tripObjects)
                        if (mapIntent == null) {
                            saveStatus = "Add a Google Maps link, address, or coordinates before opening the map"
                        } else {
                            try {
                                context.startActivity(mapIntent)
                            } catch (_: ActivityNotFoundException) {
                                saveStatus = "No app can open this map link"
                            }
                        }
                    }
                )
            }
            if (editorPage == TripEditorPage.Bookings) {
                BookingsPanel(tripObjects)
                TransportationBoardPanel(tripObjects)
            }

        }
    }

    LaunchedEffect(activeTrips, selectedPoolTripId) {
        if (selectedPoolTripId != null && activeTrips.none { it.id == selectedPoolTripId }) {
            selectedPoolTripId = null
        }
    }
    if (showDiscardConfirmation) AlertDialog(
        onDismissRequest = { showDiscardConfirmation = false },
        title = { Text("Unsaved changes") },
        confirmButton = { TextButton(onClick = { showDiscardConfirmation = false; onBack() }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { showDiscardConfirmation = false }) { Text("Keep editing") } }
    )
    if (showItemDiscardConfirmation) AlertDialog(
        onDismissRequest = { showItemDiscardConfirmation = false },
        title = { Text("Discard item edits?") },
        confirmButton = { TextButton(onClick = { showItemDiscardConfirmation = false; closeItemEditor() }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { showItemDiscardConfirmation = false }) { Text("Keep editing") } }
    )
    if (isSaving) AlertDialog(onDismissRequest = {},
        title = { Text("Saving...") },
        text = { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = {})
}

private fun tripDateSubtitle(
    startDate: String,
    endDate: String
): String {
    val start = startDate.ifBlank { "Start date" }
    val end = endDate.ifBlank { "End date" }
    return "$start - $end"
}

private fun tripDateRange(trip: TripEntity): String {
    return tripDateSubtitle(
        startDate = trip.startDate,
        endDate = trip.endDate
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDatePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    var showDatePicker by rememberSaveable(label) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        OutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value.ifBlank { "Choose date" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (value.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                androidx.compose.material3.Icon(Icons.Outlined.CalendarMonth, "Choose " + label.lowercase(),
                    tint = MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = value.toDatePickerMillisOrNull()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = datePickerState.selectedDateMillis != null,
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedDateMillis ->
                            onValueChange(selectedDateMillis.toTripDateString())
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Use date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun String.toDatePickerMillisOrNull(): Long? {
    val dateText = trim().takeIf { it.isNotBlank() } ?: return null
    return runCatching {
        LocalDate.parse(dateText, tripDateFormatter)
            .atStartOfDay()
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
    }.getOrNull()
}

private fun Long.toTripDateString(): String {
    return Instant.ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .format(tripDateFormatter)
}

private val tripDateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

@Composable
private fun TravelItineraryPanel(
    tripObjects: List<TripObjectDraft>,
    modifier: Modifier = Modifier
) {
    val itineraryItems = tripObjects
        .filter { it.type != TripObjectType.FAMILY_MEMBER }
        .sortedWith(
            compareBy<TripObjectDraft> { it.timelineSortKey() }
                .thenBy { it.priorityOrder }
        )

    TravelSectionCard(
        title = "Itinerary",
        subtitle = if (itineraryItems.isEmpty()) "No planned items yet" else "${itineraryItems.size} planned stops",
        modifier = modifier
    ) {
        if (itineraryItems.isEmpty()) {
            EmptySectionText("Add transportation, hotels, food, or attractions to build the travel timeline.")
        } else {
            itineraryItems.forEach { tripObject ->
                ItineraryTimelineRow(tripObject = tripObject)
            }
        }
    }
}

@Composable
private fun ItineraryTimelineRow(
    tripObject: TripObjectDraft
) {
    val accent = accentForTripObjectType(tripObject.type)
    val timeLabel = tripObject.timelineDateTime()?.ifBlank { null } ?: "#${tripObject.priorityOrder}"
    val detail = tripObject.travelSummary()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 72.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = tripObject.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tripObject.type.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
            detail?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TransportationBoardPanel(
    tripObjects: List<TripObjectDraft>,
    modifier: Modifier = Modifier
) {
    val transportationItems = tripObjects
        .filter { it.type == TripObjectType.TRANSPORTATION }
        .sortedWith(
            compareBy<TripObjectDraft> {
                it.attributes[TripObjectAttribute.DEPARTURE_DATE_TIME].orEmpty().ifBlank { "9999" }
            }.thenBy { it.priorityOrder }
        )

    TravelSectionCard(
        title = "Transportation board",
        subtitle = if (transportationItems.isEmpty()) "No legs yet" else "${transportationItems.size} legs",
        modifier = modifier
    ) {
        if (transportationItems.isEmpty()) {
            EmptySectionText("Add flights, trains, cars, taxis, walking legs, or other transport to see them here.")
        } else {
            transportationItems.forEach { tripObject ->
                TransportationLegCard(tripObject = tripObject)
            }
        }
    }
}

@Composable
private fun TransportationLegCard(
    tripObject: TripObjectDraft
) {
    val attributes = tripObject.attributes
    val mode = attributes[TripObjectAttribute.TRANSPORTATION_MODE]
    val provider = attributes[TripObjectAttribute.TRANSPORT_PROVIDER]
    val service = attributes[TripObjectAttribute.TRANSPORT_SERVICE_NUMBER]
    val departure = attributes[TripObjectAttribute.DEPARTURE_LOCATION]
    val departureTime = attributes[TripObjectAttribute.DEPARTURE_DATE_TIME]
    val arrival = attributes[TripObjectAttribute.ARRIVAL_LOCATION]
    val arrivalTime = attributes[TripObjectAttribute.ARRIVAL_DATE_TIME]
    val price = attributes[TripObjectAttribute.PRICE]
    val duration = attributes[TripObjectAttribute.DURATION]
    val ticket = attributes[TripObjectAttribute.BOOKING_REFERENCE]
        ?: attributes[TripObjectAttribute.TICKET_NUMBER]
    val terminal = listOfNotNull(
        attributes[TripObjectAttribute.DEPARTURE_TERMINAL],
        attributes[TripObjectAttribute.DEPARTURE_GATE]
    ).joinToString(" / ").ifBlank { null }
    val seat = attributes[TripObjectAttribute.SEAT_ASSIGNMENT]
    val baggage = attributes[TripObjectAttribute.BAGGAGE_DETAILS]
    val disruption = attributes[TripObjectAttribute.DISRUPTION_NOTES]
    val transfer = attributes[TripObjectAttribute.TRANSFER_INSTRUCTIONS]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF00A6A6).copy(alpha = 0.10f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = tripObject.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = listOfNotNull(mode, provider, service).joinToString(" - ").ifBlank { "Transportation" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ticket?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF00A6A6),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        TravelDetailLine(label = "Depart", value = listOfNotNull(departureTime, departure).joinToString(" - "))
        TravelDetailLine(label = "Arrive", value = listOfNotNull(arrivalTime, arrival).joinToString(" - "))
        TravelDetailLine(label = "Terminal", value = terminal)
        TravelDetailLine(label = "Seat", value = seat)
        TravelDetailLine(label = "Baggage", value = baggage)
        TravelDetailLine(label = "Price", value = listOfNotNull(price, duration).joinToString(" - "))
        TravelDetailLine(label = "Transfer", value = transfer)
        TravelDetailLine(label = "Status", value = disruption)
    }
}

@Composable
private fun TravelEssentialsPanel(
    tripObjects: List<TripObjectDraft>,
    modifier: Modifier = Modifier
) {
    val familyMembers = tripObjects
        .filter { it.type == TripObjectType.FAMILY_MEMBER }
        .sortedBy { it.priorityOrder }
    val hotels = tripObjects
        .filter { it.type == TripObjectType.HOTEL }
        .sortedWith(compareBy<TripObjectDraft> {
            it.attributes[TripObjectAttribute.CHECK_IN].orEmpty().ifBlank { "9999" }
        }.thenBy { it.priorityOrder })
    val ticketedAttractions = tripObjects
        .filter { it.type == TripObjectType.PAID_ATTRACTION }
        .sortedWith(compareBy<TripObjectDraft> {
            it.attributes[TripObjectAttribute.PLANNED_VISIT_DATE_TIME].orEmpty().ifBlank { "9999" }
        }.thenBy { it.priorityOrder })

    TravelSectionCard(
        title = "Travel essentials",
        subtitle = "${familyMembers.size} travellers, ${hotels.size} hotels, ${ticketedAttractions.size} paid attractions",
        modifier = modifier
    ) {
        if (familyMembers.isEmpty() && hotels.isEmpty() && ticketedAttractions.isEmpty()) {
            EmptySectionText("Add travellers, hotels, and ticketed attractions to keep essentials available offline.")
        }
        familyMembers.take(6).forEach { member ->
            EssentialRow(
                accent = accentForTripObjectType(member.type),
                title = member.name,
                subtitle = listOfNotNull(
                    member.attributes[TripObjectAttribute.RELATION],
                    member.attributes[TripObjectAttribute.AGE]?.let { "Age $it" },
                    member.attributes[TripObjectAttribute.PASSPORT_NUMBER]?.let { "Passport $it" }
                ).joinToString(" - ")
            )
        }
        hotels.forEach { hotel ->
            EssentialRow(
                accent = accentForTripObjectType(hotel.type),
                title = hotel.name,
                subtitle = listOfNotNull(
                    hotel.attributes[TripObjectAttribute.CHECK_IN]?.let { "In $it" },
                    hotel.attributes[TripObjectAttribute.CHECK_OUT]?.let { "Out $it" },
                    hotel.attributes[TripObjectAttribute.ROOM_NUMBER]?.let { "Room $it" },
                    hotel.attributes[TripObjectAttribute.ADDRESS]
                ).joinToString(" - ")
            )
        }
        ticketedAttractions.forEach { attraction ->
            EssentialRow(
                accent = accentForTripObjectType(attraction.type),
                title = attraction.name,
                subtitle = listOfNotNull(
                    attraction.attributes[TripObjectAttribute.PLANNED_VISIT_DATE_TIME],
                    attraction.attributes[TripObjectAttribute.TICKET_PRICES]
                ).joinToString(" - ")
            )
        }
    }
}

@Composable
private fun TravelSectionCard(title: String, subtitle: String, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(title, subtitle)
        content()
    }
}

@Composable
private fun EmptySectionText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun EssentialRow(
    accent: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.10f))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TravelDetailLine(
    label: String,
    value: String?
) {
    if (value.isNullOrBlank()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            modifier = Modifier.width(74.dp),
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            modifier = Modifier.weight(1f),
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun TripObjectDraft.timelineDateTime(): String? {
    return when (type) {
        TripObjectType.TRANSPORTATION -> attributes[TripObjectAttribute.DEPARTURE_DATE_TIME]
        TripObjectType.HOTEL -> attributes[TripObjectAttribute.CHECK_IN]
        TripObjectType.PAID_ATTRACTION,
        TripObjectType.FREE_ATTRACTION -> attributes[TripObjectAttribute.PLANNED_VISIT_DATE_TIME]
        else -> null
    }?.takeIf { it.isNotBlank() }
}

private fun TripObjectDraft.timelineSortKey(): String {
    return timelineDateTime() ?: "9999-${priorityOrder.toString().padStart(6, '0')}"
}

private fun TripObjectDraft.travelSummary(): String? {
    return when (type) {
        TripObjectType.TRANSPORTATION -> {
            val departure = attributes[TripObjectAttribute.DEPARTURE_LOCATION]
            val arrival = attributes[TripObjectAttribute.ARRIVAL_LOCATION]
            listOfNotNull(departure, arrival).joinToString(" -> ").ifBlank { null }
        }
        TripObjectType.HOTEL -> listOfNotNull(
            attributes[TripObjectAttribute.ADDRESS],
            attributes[TripObjectAttribute.ROOM_NUMBER]?.let { "Room $it" }
        ).joinToString(" - ").ifBlank { null }
        TripObjectType.FOOD_PLACE -> listOfNotNull(
            attributes[TripObjectAttribute.FOOD_TYPE],
            attributes[TripObjectAttribute.ADDRESS]
        ).joinToString(" - ").ifBlank { null }
        TripObjectType.PAID_ATTRACTION,
        TripObjectType.FREE_ATTRACTION -> listOfNotNull(
            attributes[TripObjectAttribute.DESCRIPTION],
            attributes[TripObjectAttribute.ADDRESS]
        ).joinToString(" - ").ifBlank { null }
        TripObjectType.SHOP -> listOfNotNull(
            attributes[TripObjectAttribute.CATEGORY],
            attributes[TripObjectAttribute.ADDRESS]
        ).joinToString(" - ").ifBlank { null }
        TripObjectType.FAMILY_MEMBER -> null
    }
}

@Composable
private fun PrivateMapPresetPanel(
    tripObjects: List<TripObjectDraft>,
    isSavedTrip: Boolean,
    onOpenGoogleMaps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mappedItemCount = tripObjects.count { it.hasMapPresetPoint() }
    val hasGoogleMapLocation = GoogleMapsIntents.hasMapLocation(tripObjects)
    val status = when {
        mappedItemCount == 0 -> "No map items"
        isSavedTrip -> "$mappedItemCount stored"
        else -> "$mappedItemCount ready"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Private preset map",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Trip Planner",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        BookingSummaryRow(
            label = "Local preset",
            value = status,
            accent = MaterialTheme.colorScheme.primary
        )
        BookingSummaryRow(
            label = "Google Maps",
            value = if (hasGoogleMapLocation) "Open online" else "Not ready",
            accent = Color(0xFF4F7CAC)
        )
        OutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            onClick = onOpenGoogleMaps,
            enabled = tripObjects.isNotEmpty(),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Open in Google Maps")
        }
    }
}

@Composable
private fun TripItemsPanel(
    tripObjects: List<TripObjectDraft>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Trip items",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        tripObjects
            .sortedBy { it.priorityOrder }
            .forEach { tripObject ->
                TripItemSummaryRow(tripObject = tripObject)
            }
    }
}

@Composable
private fun TripItemSummaryRow(
    tripObject: TripObjectDraft
) {
    val accent = accentForTripObjectType(tripObject.type)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = tripObject.priorityOrder.toString(),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = tripObject.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = tripObject.type.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun TripObjectDraft.hasMapPresetPoint(): Boolean {
    fun hasCoordinates(
        latitudeAttribute: TripObjectAttribute,
        longitudeAttribute: TripObjectAttribute
    ): Boolean {
        val latitude = attributes[latitudeAttribute]?.toDoubleOrNull()
        val longitude = attributes[longitudeAttribute]?.toDoubleOrNull()
        return latitude != null &&
            longitude != null &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0
    }

    if (type == TripObjectType.TRANSPORTATION) {
        return hasCoordinates(
            latitudeAttribute = TripObjectAttribute.DEPARTURE_LATITUDE,
            longitudeAttribute = TripObjectAttribute.DEPARTURE_LONGITUDE
        ) || hasCoordinates(
            latitudeAttribute = TripObjectAttribute.ARRIVAL_LATITUDE,
            longitudeAttribute = TripObjectAttribute.ARRIVAL_LONGITUDE
        )
    }

    return hasCoordinates(
        latitudeAttribute = TripObjectAttribute.LATITUDE,
        longitudeAttribute = TripObjectAttribute.LONGITUDE
    )
}

@Composable
private fun BookingsPanel(tripObjects: List<TripObjectDraft>, modifier: Modifier = Modifier) {
    val planned = tripObjects.filter { it.type == TripObjectType.HOTEL || it.type == TripObjectType.PAID_ATTRACTION }
        .sortedBy { it.priorityOrder }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Stays & tickets")
        if (planned.isEmpty()) EmptyState("No stays or tickets yet", "Your hotels and paid attractions will appear here.")
        planned.forEach { item ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ItemSymbol(item.type)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(item.name, fontWeight = FontWeight.SemiBold)
                    val date = item.attributes[TripObjectAttribute.CHECK_IN]
                        ?: item.attributes[TripObjectAttribute.PLANNED_VISIT_DATE_TIME]
                    date?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    item.attributes[TripObjectAttribute.ROOM_NUMBER]?.let { Text("Room " + it) }
                    item.attributes[TripObjectAttribute.ADDRESS]?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item.attributes[TripObjectAttribute.TICKET_PRICES]?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun BookingSummaryRow(
    label: String,
    value: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label.first().uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Text(
            modifier = Modifier.weight(1f),
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GooglePlaceSearchPanel(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<GooglePlaceSearchResult>,
    status: String?,
    isSearching: Boolean,
    isFetchingDetails: Boolean,
    onSearch: () -> Unit,
    onSelectResult: (GooglePlaceSearchResult) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Google Places search",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Search by name, address, or category") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words
            )
        )
        Button(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            onClick = onSearch,
            enabled = query.isNotBlank() && !isSearching && !isFetchingDetails,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(if (isSearching) "Searching Google Places" else "Search Google Places")
        }
        status?.let { currentStatus ->
            Text(
                text = currentStatus,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        results.forEach { result ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = result.primaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    result.secondaryText?.let { secondaryText ->
                        Text(
                            text = secondaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = { onSelectResult(result) },
                    enabled = !isFetchingDetails
                ) {
                    Text(if (isFetchingDetails) "Saving" else "Select")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TripAttributeInput(
    attribute: TripObjectAttribute,
    value: String,
    onValueChange: (String) -> Unit
) {
    if (attribute.inputKind == TripObjectAttributeInputKind.DATE_TIME) {
        DateTimeInput(attribute.displayName, value, onValueChange)
        return
    }
    if (attribute.options.isNotEmpty()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = attribute.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attribute.options.forEach { option ->
                    FilterChip(
                        selected = value == option,
                        onClick = { onValueChange(option) },
                        label = { Text(option) },
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }
        }
        return
    }

    val isLongText = attribute.inputKind == TripObjectAttributeInputKind.LONG_TEXT ||
        attribute.inputKind == TripObjectAttributeInputKind.MAP ||
        attribute.inputKind == TripObjectAttributeInputKind.IMAGE

    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(),
        value = value,
        onValueChange = onValueChange,
        label = { Text(attribute.displayName) },
        singleLine = !isLongText,
        minLines = if (isLongText) 3 else 1,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalizationFor(attribute.inputKind),
            keyboardType = keyboardTypeFor(attribute.inputKind)
        )
    )
}

private fun keyboardTypeFor(inputKind: TripObjectAttributeInputKind): KeyboardType {
    return when (inputKind) {
        TripObjectAttributeInputKind.URL,
        TripObjectAttributeInputKind.IMAGE,
        TripObjectAttributeInputKind.MAP -> KeyboardType.Uri
        TripObjectAttributeInputKind.PHONE -> KeyboardType.Phone
        TripObjectAttributeInputKind.EMAIL -> KeyboardType.Email
        TripObjectAttributeInputKind.NUMBER -> KeyboardType.Number
        TripObjectAttributeInputKind.MONEY -> KeyboardType.Decimal
        else -> KeyboardType.Text
    }
}

private fun capitalizationFor(
    inputKind: TripObjectAttributeInputKind
): KeyboardCapitalization {
    return when (inputKind) {
        TripObjectAttributeInputKind.EMAIL,
        TripObjectAttributeInputKind.URL,
        TripObjectAttributeInputKind.IMAGE,
        TripObjectAttributeInputKind.MAP -> KeyboardCapitalization.None
        else -> KeyboardCapitalization.Sentences
    }
}

private fun upsertTripObject(
    tripObjects: SnapshotStateList<TripObjectDraft>,
    savedObject: TripObjectDraft
) {
    val existingIndex = tripObjects.indexOfFirst { it.id == savedObject.id }
    if (existingIndex >= 0) {
        tripObjects[existingIndex] = savedObject
    } else {
        tripObjects.add(savedObject)
    }

    tripObjects.indices.forEach { index ->
        val tripObject = tripObjects[index]
        if (tripObject.id == savedObject.id) return@forEach

        val nextRelatedObjectIds = if (tripObject.id in savedObject.relatedObjectIds) {
            tripObject.relatedObjectIds + savedObject.id
        } else {
            tripObject.relatedObjectIds - savedObject.id
        }

        if (nextRelatedObjectIds != tripObject.relatedObjectIds) {
            tripObjects[index] = tripObject.copy(
                relatedObjectIds = nextRelatedObjectIds
            )
        }
    }
}

private fun TripObjectType.supportsGooglePlaceDetails(): Boolean {
    return this in setOf(
        TripObjectType.HOTEL,
        TripObjectType.FOOD_PLACE,
        TripObjectType.SHOP,
        TripObjectType.PAID_ATTRACTION,
        TripObjectType.FREE_ATTRACTION
    )
}

@Composable
private fun TripObjectRow(
    tripObject: TripObjectDraft,
    relatedObjects: List<TripObjectDraft>,
    onEdit: () -> Unit
) {
    val accent = accentForTripObjectType(tripObject.type)
    var showLinkedItems by rememberSaveable(tripObject.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.width(44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "#${tripObject.priorityOrder}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tripObject.type.displayName.first().uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = tripObject.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tripObject.type.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(onClick = onEdit) {
                    Text("Edit")
                }
            }
            if (tripObject.attributes.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tripObject.attributes.entries.take(4).forEach { (attribute, value) ->
                        AttributeTag(label = attribute.displayName, value = value)
                    }
                }
            }
            if (relatedObjects.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { showLinkedItems = !showLinkedItems }
                    ) {
                        Text(
                            if (showLinkedItems) {
                                "Hide linked items (${relatedObjects.size})"
                            } else {
                                "Show linked items (${relatedObjects.size})"
                            }
                        )
                    }
                    if (showLinkedItems) {
                        Text(
                            text = relatedObjects.joinToString { "${it.priorityOrder}. ${it.name}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        ObjectThumbnail(
            type = tripObject.type,
            accent = accent,
            modifier = Modifier.size(58.dp)
        )
    }
}

@Composable
private fun AttributeTag(
    label: String,
    value: String
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun ObjectThumbnail(
    type: TripObjectType,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.10f))
            .aspectRatio(1f)
    ) {
        drawCircle(
            color = accent.copy(alpha = 0.18f),
            radius = size.minDimension * 0.42f,
            center = Offset(size.width * 0.50f, size.height * 0.50f)
        )
        when (type) {
            TripObjectType.TRANSPORTATION -> {
                drawLine(
                    color = accent,
                    start = Offset(size.width * 0.22f, size.height * 0.70f),
                    end = Offset(size.width * 0.76f, size.height * 0.32f),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
                drawCircle(color = accent, radius = 6f, center = Offset(size.width * 0.22f, size.height * 0.70f))
                drawCircle(color = accent, radius = 6f, center = Offset(size.width * 0.76f, size.height * 0.32f))
            }
            TripObjectType.HOTEL -> {
                drawRect(
                    color = accent,
                    topLeft = Offset(size.width * 0.24f, size.height * 0.26f),
                    size = Size(size.width * 0.52f, size.height * 0.48f)
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset(size.width * 0.34f, size.height * 0.40f),
                    size = Size(size.width * 0.12f, size.height * 0.12f)
                )
                drawRect(
                    color = Color.White,
                    topLeft = Offset(size.width * 0.54f, size.height * 0.40f),
                    size = Size(size.width * 0.12f, size.height * 0.12f)
                )
            }
            TripObjectType.FOOD_PLACE -> {
                drawCircle(color = accent, radius = size.minDimension * 0.24f, center = Offset(size.width * 0.5f, size.height * 0.52f))
                drawCircle(color = Color.White, radius = size.minDimension * 0.14f, center = Offset(size.width * 0.5f, size.height * 0.52f))
            }
            TripObjectType.FAMILY_MEMBER -> {
                drawCircle(color = accent, radius = size.minDimension * 0.16f, center = Offset(size.width * 0.5f, size.height * 0.34f))
                drawArc(
                    color = accent,
                    startAngle = 205f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.25f, size.height * 0.46f),
                    size = Size(size.width * 0.50f, size.height * 0.42f),
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
            }
            else -> {
                val pin = Path().apply {
                    moveTo(size.width * 0.50f, size.height * 0.78f)
                    cubicTo(
                        size.width * 0.28f,
                        size.height * 0.56f,
                        size.width * 0.30f,
                        size.height * 0.26f,
                        size.width * 0.50f,
                        size.height * 0.24f
                    )
                    cubicTo(
                        size.width * 0.70f,
                        size.height * 0.26f,
                        size.width * 0.72f,
                        size.height * 0.56f,
                        size.width * 0.50f,
                        size.height * 0.78f
                    )
                    close()
                }
                drawPath(path = pin, color = accent)
                drawCircle(color = Color.White, radius = size.minDimension * 0.08f, center = Offset(size.width * 0.5f, size.height * 0.42f))
            }
        }
    }
}

private fun accentForTripObjectType(type: TripObjectType): Color {
    return when (type) {
        TripObjectType.FAMILY_MEMBER -> Color(0xFF7552B8)
        TripObjectType.HOTEL -> Color(0xFF2F6CB5)
        TripObjectType.FOOD_PLACE -> Color(0xFFB95F12)
        TripObjectType.TRANSPORTATION -> Color(0xFF138578)
        TripObjectType.SHOP -> Color(0xFFA34778)
        TripObjectType.PAID_ATTRACTION -> Color(0xFF8B6800)
        TripObjectType.FREE_ATTRACTION -> Color(0xFF287849)
    }
}

@Composable
@Suppress("DEPRECATION")
private fun TripPlannerTheme(
    appSkin: AppSkin = AppSkin.System,
    content: @Composable () -> Unit
) {
    val systemIsDark = isSystemInDarkTheme()
    val useDarkSkin = when (appSkin) {
        AppSkin.System -> systemIsDark
        AppSkin.Light -> false
        AppSkin.Dark -> true
    }
    val colorScheme = if (useDarkSkin) {
        androidx.compose.material3.darkColorScheme(
            primary = Color(0xFF79E5C0),
            onPrimary = Color(0xFF073B32),
            primaryContainer = Color(0xFF214D46),
            onPrimaryContainer = Color(0xFFBDF7E2),
            secondary = Color(0xFFFFD166),
            secondaryContainer = Color(0xFF4D3C28),
            onSecondaryContainer = Color(0xFFFFE9B0),
            tertiary = Color(0xFFFF8A7A),
            background = Color(0xFF19182B),
            surface = Color(0xFF24223A),
            surfaceVariant = Color(0xFF34324F),
            onSurface = Color(0xFFFFF8E8),
            onSurfaceVariant = Color(0xFFD0C8E0)
        )
    } else {
        androidx.compose.material3.lightColorScheme(
            primary = Color(0xFF087F73),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD5F5E9),
            onPrimaryContainer = Color(0xFF124D43),
            secondary = Color(0xFFA64E16),
            secondaryContainer = Color(0xFFFFE8B8),
            onSecondaryContainer = Color(0xFF593500),
            tertiary = Color(0xFF5264B8),
            background = Color(0xFFFFF9ED),
            surface = Color.White,
            surfaceVariant = Color(0xFFF2ECFA),
            onSurface = Color(0xFF29263A),
            onSurfaceVariant = Color(0xFF625D70)
        )
    }
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !useDarkSkin
                isAppearanceLightNavigationBars = !useDarkSkin
            }
            view.systemUiVisibility = if (useDarkSkin) {
                0
            } else {
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}

@Preview(showBackground = true)
@Composable
private fun MainMenuPreview() {
    TripPlannerTheme {
        MainMenuScreen(
            authSession = AuthSession(
                accountId = "preview",
                displayName = "Preview",
                provider = AuthProvider.LOCAL
            ),
            appSkin = AppSkin.System,
            onAppSkinChange = {},
            onLinkGoogleAccount = { null },
            onUnlinkGoogleAccount = { null },
            onSignOut = {},
            onManageTrips = {},
            onUseExistingTrip = {},
            onAbout = {},
            onOpenTrip = {},
            onShareTrip = {},
            onEditTrip = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PlanNewTripPreview() {
    TripPlannerTheme {
        PlanNewTripScreen(
            authSession = AuthSession(
                accountId = "preview",
                displayName = "Preview",
                provider = AuthProvider.LOCAL
            ),
            appSkin = AppSkin.System,
            onAppSkinChange = {},
            editingTripId = null,
            onUnsavedChanges = {},
            onBack = {}
        )
    }
}

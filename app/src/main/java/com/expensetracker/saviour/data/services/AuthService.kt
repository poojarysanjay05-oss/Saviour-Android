package com.expensetracker.saviour.data.services

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.messaging.FirebaseMessaging
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

/**
 * Modern Google Sign-In via Credentials Manager (replaces deprecated GoogleSignInClient).
 *
 * Setup steps:
 *  1. Add your Web Client ID from Firebase Console → Project settings → General → Web client (auto-generated).
 *     Either inject via BuildConfig or paste below.
 *  2. Add SHA-1/SHA-256 of your debug + release signing certs to the Firebase project's Android app.
 */
class AuthService(private val appContext: Context) {

    private val auth: FirebaseAuth get() = Firebase.auth

    companion object {
        private const val TAG = "AuthService"
    }

    var user by mutableStateOf<FirebaseUser?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
    /** True until Firebase resolves the cached session — prevents Login flash. */
    var isCheckingAuth by mutableStateOf(true)
        private set
    /** Reflects whether the current user's email is verified. Updated on auth-state change and after reload(). */
    var isEmailVerified by mutableStateOf(false)
        private set
    /** Flips to true when we've just sent a verification email — drives the "check your inbox" UI. */
    var verificationEmailSent by mutableStateOf(false)

    private val authListener = FirebaseAuth.AuthStateListener { fbAuth ->
        user = fbAuth.currentUser
        isEmailVerified = fbAuth.currentUser?.isEmailVerified == true
    }

    fun startListening() {
        user = auth.currentUser
        isEmailVerified = auth.currentUser?.isEmailVerified == true
        isCheckingAuth = false
        auth.addAuthStateListener(authListener)
        // Persist the FCM token now in case onNewToken fired before sign-in
        persistFcmToken()
    }

    private fun persistFcmToken() {
        val uid = auth.currentUser?.uid ?: return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            com.google.firebase.ktx.Firebase.firestore
                .collection("users").document(uid)
                .set(mapOf("fcmToken" to token), SetOptions.merge())
        }
    }

    val isSignedIn: Boolean get() = user != null
    val displayName: String get() = user?.displayName?.takeIf { it.isNotBlank() } ?: "User"
    val email: String get() = user?.email.orEmpty()
    val photoURL: String? get() = user?.photoUrl?.toString()

    suspend fun signInWithGoogle(activityContext: Context) {
        isLoading = true
        errorMessage = null
        try {
            val webClientId = fetchWebClientId()
                ?: throw IllegalStateException(
                    "Web Client ID missing — paste it into BuildConfig.WEB_CLIENT_ID or AuthService.fetchWebClientId()"
                )

            val credentialManager = CredentialManager.create(activityContext)
            val nonce = generateNonce()

            val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(nonce)
                .build()

            val response = credentialManager.getCredential(
                activityContext,
                GetCredentialRequest.Builder().addCredentialOption(signInOption).build(),
            )
            val credential = response.credential

            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential =
                    GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                auth.signInWithCredential(firebaseCredential).await()
                // Google accounts are always pre-verified.
                isEmailVerified = true
            } else {
                throw IllegalStateException("Unexpected credential type")
            }
        } catch (e: GetCredentialCancellationException) {
            // User dismissed — not an error.
        } catch (e: NoCredentialException) {
            errorMessage = "No Google account available. On a real device, add one in Settings → Accounts. " +
                    "On an emulator, use one with Play Store and sign into Google."
        } catch (e: GetCredentialException) {
            val raw = e.localizedMessage ?: e::class.java.simpleName
            errorMessage = if (raw.contains("reauth", ignoreCase = true) ||
                raw.contains("16") ||
                raw.contains("10") ||
                raw.contains("developer error", ignoreCase = true)
            ) {
                "Google Sign-In refused (Error 16/10). This usually means:\n" +
                "1. Your debug SHA-1 isn't registered in Firebase console.\n" +
                "2. The Web Client ID in AuthService is incorrect.\n" +
                "3. Your package name doesn't match the one in Firebase."
            } else {
                "Google Sign-In failed: $raw"
            }
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Sign-in failed"
        } finally {
            isLoading = false
        }
    }

    // ── Email / password ─────────────────────────────────────────────────────

    suspend fun signInWithEmail(email: String, password: String) {
        isLoading = true
        errorMessage = null
        try {
            auth.signInWithEmailAndPassword(normalizeEmail(email), password).await()
            isEmailVerified = auth.currentUser?.isEmailVerified == true
            // NOTE: do NOT resend a verification email here — sending a new one
            // invalidates the existing link, causing "link already used" errors.
            // The user can request a resend from VerificationPendingScreen if needed.
        } catch (e: Exception) {
            errorMessage = friendlyAuthError(e)
        } finally {
            isLoading = false
        }
    }

    /** Convenience overload used by LoginScreen (no name capture). */
    suspend fun signUpWithEmail(email: String, password: String) =
        signUpWithEmail(name = "", email = email, password = password)

    suspend fun signUpWithEmail(name: String, email: String, password: String) {
        isLoading = true
        errorMessage = null
        try {
            auth.createUserWithEmailAndPassword(normalizeEmail(email), password).await()
            if (name.isNotBlank()) {
                val request = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                    .setDisplayName(name.trim())
                    .build()
                auth.currentUser?.updateProfile(request)?.await()
                // Reassign user so Compose re-reads the updated displayName
                user = auth.currentUser
            }
            sendVerificationEmailToCurrentUser()
            isEmailVerified = false   // newly created — never verified yet
            verificationEmailSent = true
        } catch (e: Exception) {
            errorMessage = friendlyAuthError(e)
        } finally {
            isLoading = false
        }
    }

    /**
     * Reloads the Firebase user from the server and refreshes [isEmailVerified].
     * Shows a loading spinner — use for explicit user-triggered checks.
     * Returns true if verification is now confirmed.
     */
    suspend fun reloadUser(): Boolean {
        isLoading = true
        errorMessage = null
        return try {
            auth.currentUser?.reload()?.await()
            val verified = auth.currentUser?.isEmailVerified == true
            isEmailVerified = verified
            user = auth.currentUser
            verified
        } catch (e: Exception) {
            errorMessage = "Couldn't check verification status. Check your connection."
            false
        } finally {
            isLoading = false
        }
    }

    /**
     * Same as [reloadUser] but silent — no loading spinner, no error message.
     * Used by the background polling loop on VerificationPendingScreen.
     */
    suspend fun reloadUserSilent() {
        try {
            auth.currentUser?.reload()?.await()
            val verified = auth.currentUser?.isEmailVerified == true
            isEmailVerified = verified
            if (verified) user = auth.currentUser
        } catch (_: Exception) {
            // Network hiccup — next poll will retry.
        }
    }

    /**
     * Resends the verification email to the currently signed-in (unverified) user.
     * Returns true on success.
     */
    suspend fun resendVerificationEmail(): Boolean {
        isLoading = true
        errorMessage = null
        return try {
            sendVerificationEmailToCurrentUser()
            verificationEmailSent = true
            true
        } catch (e: Exception) {
            errorMessage = "Couldn't send email. Try again in a moment."
            false
        } finally {
            isLoading = false
        }
    }

    /**
     * Handles Firebase email action links that open the app.
     *
     * Firebase hosted web pages can show "expired or already used" if an older
     * email was clicked after a resend, or if a mail client/security scanner
     * prefetched the link. Handling verifyEmail in-app lets us reload the user
     * and treat an already-applied code as success when Firebase says the
     * account is verified.
     */
    suspend fun handleEmailActionLink(uri: Uri?): Boolean {
        val action = extractEmailAction(uri) ?: return false
        if (action.mode != "verifyEmail") return false

        isLoading = true
        errorMessage = null
        return try {
            auth.applyActionCode(action.oobCode).await()
            auth.currentUser?.reload()?.await()
            isEmailVerified = auth.currentUser?.isEmailVerified == true
            user = auth.currentUser
            verificationEmailSent = false
            true
        } catch (e: Exception) {
            auth.currentUser?.reload()?.await()
            val verified = auth.currentUser?.isEmailVerified == true
            isEmailVerified = verified
            user = auth.currentUser
            if (verified) {
                verificationEmailSent = false
                true
            } else {
                errorMessage = "That verification link has expired. Tap Resend email and use the newest link."
                false
            }
        } finally {
            isLoading = false
        }
    }

    /**
     * Checks whether an account exists for [email].
     * Returns true  = existing account (show Sign In flow)
     *         false = no account      (show Create Account flow)
     *         null  = can't determine (email enumeration protection on — default to Sign In)
     */
    suspend fun checkEmailExists(email: String): Boolean? {
        return try {
            val result = auth.fetchSignInMethodsForEmail(normalizeEmail(email)).await()
            result.signInMethods?.isNotEmpty() == true
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Sends a password-reset email. Returns true on success.
     *
     * Follows the canonical Firebase Android pattern from
     * https://firebase.google.com/docs/auth/android/manage-users#send_a_password_reset_email
     * (KTX `Firebase.auth.sendPasswordResetEmail` + language code + success/failure
     * logging), so we can see in logcat exactly when a reset link is issued.
     * That trail is important because sending a fresh reset email supersedes any
     * older link — logging the send time makes stale-link diagnoses easy.
     */

    /**
     * Updates the current user's display name and/or photo URI in Firebase Auth.
     */
    suspend fun updateProfile(displayName: String? = null, photoUri: android.net.Uri? = null) {
        isLoading = true
        errorMessage = null
        try {
            val request = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .apply {
                    if (displayName != null) setDisplayName(displayName)
                    if (photoUri != null) setPhotoUri(photoUri)
                }
                .build()
            auth.currentUser?.updateProfile(request)?.await()
            user = auth.currentUser
        } catch (e: Exception) {
            errorMessage = "Couldn't update profile. Try again."
        } finally {
            isLoading = false
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Boolean {
        isLoading = true
        errorMessage = null
        val normalized = normalizeEmail(email)
        return try {
            auth.useAppLanguage()
            Firebase.auth.sendPasswordResetEmail(normalized).await()
            Log.d(TAG, "Password reset email sent.")
            true
        } catch (e: Exception) {
            Log.w(TAG, "sendPasswordResetEmail failed.", e)
            errorMessage = friendlyAuthError(e)
            false
        } finally {
            isLoading = false
        }
    }

    private fun friendlyAuthError(e: Exception): String {
        if (e is FirebaseAuthException) {
            return when (e.errorCode) {
                "ERROR_INVALID_EMAIL" -> "Invalid email address."
                "ERROR_USER_NOT_FOUND" -> "No account found for that email."
                "ERROR_WRONG_PASSWORD",
                "ERROR_INVALID_CREDENTIAL" -> "Incorrect email or password."
                "ERROR_EMAIL_ALREADY_IN_USE" -> "An account with that email already exists. Try signing in instead."
                "ERROR_WEAK_PASSWORD" -> "Password must be at least 6 characters."
                "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Try again later."
                "ERROR_OPERATION_NOT_ALLOWED" -> "Email sign-in is not enabled in Firebase Auth."
                "ERROR_INVALID_CONTINUE_URI",
                "ERROR_UNAUTHORIZED_CONTINUE_URI" -> "Email verification is not configured correctly. Check Firebase authorized domains."
                else -> e.localizedMessage ?: "Authentication failed. Try again."
            }
        }

        val msg = e.localizedMessage ?: e::class.java.simpleName
        return when {
            msg.contains("INVALID_EMAIL", ignoreCase = true) ||
            msg.contains("badly formatted", ignoreCase = true)       -> "Invalid email address."
            msg.contains("EMAIL_NOT_FOUND", ignoreCase = true) ||
            msg.contains("no user record", ignoreCase = true)        -> "No account found for that email."
            // Firebase newer SDK uses "invalid-credential" for wrong email/password combos.
            msg.contains("WRONG_PASSWORD", ignoreCase = true) ||
            msg.contains("invalid-credential", ignoreCase = true) ||
            msg.contains("invalid credential", ignoreCase = true) ||
            msg.contains("malformed", ignoreCase = true) ||
            msg.contains("supplied auth credential", ignoreCase = true) -> "Incorrect email or password."
            msg.contains("EMAIL_EXISTS", ignoreCase = true) ||
            msg.contains("already in use", ignoreCase = true)        -> "An account with that email already exists. Try signing in instead."
            msg.contains("WEAK_PASSWORD", ignoreCase = true) ||
            msg.contains("at least 6", ignoreCase = true)            -> "Password must be at least 6 characters."
            msg.contains("network", ignoreCase = true)               -> "Network error. Check your connection."
            msg.contains("too-many-requests", ignoreCase = true)     -> "Too many attempts. Try again later."
            else -> msg
        }
    }

    fun signOut() {
        runCatching { auth.signOut() }
        isEmailVerified = false
        verificationEmailSent = false
    }

    /**
     * Sends an address-verification email to the currently signed-in user, following
     * the canonical pattern from the Firebase docs:
     * https://firebase.google.com/docs/auth/android/manage-users#send_a_user_a_verification_email
     *
     * Notes:
     *  - Plain `sendEmailVerification()` — no ActionCodeSettings. handleCodeInApp(true)
     *    requires a Firebase Dynamic Link domain (shut down), which causes
     *    "operation is not valid". The default Firebase-hosted verification page
     *    works fine without any ActionCodeSettings.
     *  - `auth.useAppLanguage()` is called before sending so the email arrives in
     *    the app's locale, as recommended by the docs' "localize the verification
     *    email" section.
     *  - Explicit success/failure logging matches the docs' addOnCompleteListener
     *    example and gives us a definitive record of exactly one send per call —
     *    critical for diagnosing "link already used" reports where email scanners
     *    or duplicate sends could otherwise be blamed.
     */
    private suspend fun sendVerificationEmailToCurrentUser() {
        val user = Firebase.auth.currentUser
        if (user == null) {
            Log.w(TAG, "sendEmailVerification skipped — no signed-in user.")
            return
        }
        auth.useAppLanguage()
        try {
            user.sendEmailVerification().await()
            Log.d(TAG, "Email sent.")
        } catch (e: Exception) {
            Log.w(TAG, "sendEmailVerification failed.", e)
            throw e
        }
    }

    private fun normalizeEmail(input: String): String {
        return input
            .trim()
            .filterNot { char ->
                char.isWhitespace() ||
                char.isISOControl() ||
                char == '\u200B' ||
                char == '\u200C' ||
                char == '\u200D' ||
                char == '\uFEFF'
            }
    }

    private data class EmailAction(val mode: String, val oobCode: String)

    private fun extractEmailAction(uri: Uri?): EmailAction? {
        if (uri == null) return null

        val mode = uri.getQueryParameter("mode")
        val oobCode = uri.getQueryParameter("oobCode")
        if (!mode.isNullOrBlank() && !oobCode.isNullOrBlank()) {
            return EmailAction(mode, oobCode)
        }

        val nestedLink = uri.getQueryParameter("link")
            ?: uri.getQueryParameter("deep_link_id")
        return nestedLink?.let { extractEmailAction(Uri.parse(it)) }
    }

    private fun fetchWebClientId(): String? {
        return "379017571818-vs2d3te3s5or504jjffm4nkvlc1ng9la.apps.googleusercontent.com"
    }

    private fun generateNonce(): String {
        val rawNonce = UUID.randomUUID().toString()
        val bytes = rawNonce.toByteArray()
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        return digest.fold("") { str, it -> str + "%02x".format(it) }
    }
}

package app.quantashare.android.security

import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import app.quantashare.android.R
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.network.QuantaApi
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import java.security.SecureRandom
import java.security.MessageDigest
import java.util.Base64
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Firebase owns the login. Cloud credentials remain in the encrypted device vault. */
class GoogleAccountManager(private val context: Context) {
    private val sessionLock = Mutex()
    private val firebase: FirebaseAuth? by lazy {
        (FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context))?.let(FirebaseAuth::getInstance)
    }
    val currentUser: FirebaseUser? get() = firebase?.currentUser
    val configured: Boolean get() = firebase != null && webClientId() != null

    private fun webClientId(): String? {
        // A direct resource reference keeps the OAuth client in optimized release APKs.
        return context.getString(R.string.default_web_client_id).takeIf { it.endsWith(".apps.googleusercontent.com") }
    }

    suspend fun signIn(activity: Activity): FirebaseUser {
        val clientId = webClientId() ?: throw IllegalStateException("Google sign-in is not configured in this build yet.")
        val auth = firebase ?: throw IllegalStateException("Firebase is not configured in this build yet.")
        val nonceBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes)
        nonceBytes.fill(0)
        val option = GetSignInWithGoogleOption.Builder(clientId).setNonce(nonce).build()
        val result = CredentialManager.create(context).getCredential(MutableContextWrapper(activity), GetCredentialRequest.Builder().addCredentialOption(option).build())
        val credential = result.credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("Choose a Google account to sign in.")
        }
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        require(google.idToken.length <= 32_768) { "Invalid Google sign-in response." }
        val tokenNonce = org.json.JSONObject(String(Base64.getUrlDecoder().decode(google.idToken.split('.')[1]), Charsets.UTF_8)).optString("nonce")
        require(MessageDigest.isEqual(nonce.toByteArray(Charsets.UTF_8), tokenNonce.toByteArray(Charsets.UTF_8))) { "Invalid Google sign-in response." }
        return auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).awaitResult().user
            ?: throw IllegalStateException("Google sign-in could not finish.")
    }

    suspend fun signOut(activity: Activity) {
        clearSession()
        try { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { /* Firebase is already signed out; provider state can be cleared next time. */ }
    }
    fun clearSession() { firebase?.signOut() }
    suspend fun clearCloudIdentity(repository: TransferRepository) = sessionLock.withLock {
        clearSession()
        repository.cloudIdentity(null)
        repository.preferences { it.copy(displayName = "") }
    }

    /** Share the refresh lock so a late session response cannot undo a profile edit. */
    suspend fun updateProfile(repository: TransferRepository, api: QuantaApi, expectedUid: String, name: String) = sessionLock.withLock {
        repository.awaitLoaded()
        if (currentUser?.uid != expectedUid) throw CancellationException("Account changed while saving your name")
        val current = repository.state.value.cloudIdentity?.takeIf { it.firebaseUid == expectedUid }
            ?: throw CancellationException("Cloud session ended while saving your name")
        val profile = api.updateProfile(current.token, name)
        require(profile.id == current.id && profile.firebase_uid == expectedUid) { "The updated profile could not be verified." }
        if (currentUser?.uid != expectedUid) throw CancellationException("Account changed while saving your name")
        repository.updateCloudName(current.id, expectedUid, profile.name)
            ?: throw CancellationException("Cloud session ended while saving your name")
    }

    suspend fun ensureCloudIdentity(repository: TransferRepository, api: QuantaApi, force: Boolean = false): CloudIdentity? = sessionLock.withLock {
        repository.awaitLoaded()
        val user = currentUser ?: return@withLock null
        val before = repository.state.value
        val cached = before.cloudIdentity
        if (!force && cached?.firebaseUid == user.uid && cached.expiresAt > System.currentTimeMillis() + 60_000) return@withLock cached
        val idToken = user.getIdToken(false).awaitResult().token ?: throw IllegalStateException("Please sign in with Google again.")
        val legacy = cached?.takeIf { it.firebaseUid == null }?.token ?: before.legacyCloudToken
        val result = api.firebaseAuth(idToken, legacy)
        require(result.profile.firebase_uid == user.uid && result.expires_at > System.currentTimeMillis()) { "The cloud session could not be verified." }
        // A logout/account switch during an HTTP request must not attach the previous account again.
        if (currentUser?.uid != user.uid) throw CancellationException("Account changed during cloud sync")
        val identity = CloudIdentity(token = result.token, id = result.profile.id, name = result.profile.name, firebaseUid = user.uid, photoUrl = result.profile.photo_url, expiresAt = result.expires_at)
        repository.cloudIdentity(identity, legacyOwnerId = cached?.takeIf { it.firebaseUid == null && it.token == legacy }?.id)
        identity
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        if (task.isCanceled) continuation.cancel()
        else if (task.isSuccessful) continuation.resume(task.result)
        else continuation.resumeWithException(task.exception ?: IllegalStateException("Google authentication could not finish."))
    }
}

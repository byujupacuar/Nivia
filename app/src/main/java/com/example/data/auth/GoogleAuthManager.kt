package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import android.util.Base64
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.SecureRandom

data class GoogleUserProfile(
    val uid: String,
    val email: String,
    val displayName: String,
    val photoUrl: String?
)

sealed class GoogleSignInOutcome {
    data class Success(val profile: GoogleUserProfile) : GoogleSignInOutcome()
    data object Cancelled : GoogleSignInOutcome()
    data class Error(val message: String) : GoogleSignInOutcome()
}

class GoogleAuthManager {

    companion object {
        private const val TAG = "Auth"
    }

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        val auth = Firebase.auth
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInInteractive(activity: Activity): GoogleSignInOutcome {
        val clientId = readWebClientId(activity)
            ?: return GoogleSignInOutcome.Error(
                "Falta configurar el identificador de cliente OAuth de Firebase."
            )

        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId)
            .setNonce(generateSecureRandomNonce())
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return executeCredentialRequest(activity, credentialManager, request)
    }

    suspend fun attemptAutoSignIn(activity: Activity): GoogleSignInOutcome {
        if (Firebase.auth.currentUser != null) {
            val u = Firebase.auth.currentUser!!
            return GoogleSignInOutcome.Success(
                GoogleUserProfile(
                    uid = u.uid,
                    email = u.email.orEmpty(),
                    displayName = u.displayName?.takeIf { it.isNotBlank() } ?: u.email.orEmpty().substringBefore('@'),
                    photoUrl = u.photoUrl?.toString()
                )
            )
        }
        if (!com.example.util.NetworkConnectivityObserver.isCurrentlyOnline(activity)) {
            return GoogleSignInOutcome.Cancelled
        }
        val clientId = readWebClientId(activity)
            ?: return GoogleSignInOutcome.Cancelled

        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .setNonce(generateSecureRandomNonce())
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return executeCredentialRequest(activity, credentialManager, request)
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
            } catch (e: Exception) {
                Log.w(TAG, "Error al cerrar sesión en Firebase Auth: ${e.message}")
            }
            try {
                CredentialManager.create(context)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo limpiar el estado de credenciales: ${e.message}")
            }
        }
    }

    private suspend fun executeCredentialRequest(
        activity: Activity,
        credentialManager: CredentialManager,
        request: GetCredentialRequest
    ): GoogleSignInOutcome {
        return try {
            val activityWrapper = MutableContextWrapper(activity)
            val result = credentialManager.getCredential(
                context = activityWrapper,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
                val firebaseUser = authResult.user
                    ?: return GoogleSignInOutcome.Error("No se pudo autenticar el usuario en Firebase.")

                val email = firebaseUser.email?.takeIf { it.isNotBlank() } ?: googleCred.id.trim()
                val displayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: googleCred.displayName?.takeIf { it.isNotBlank() }
                    ?: googleCred.givenName?.takeIf { it.isNotBlank() }
                    ?: email.substringBefore('@')

                GoogleSignInOutcome.Success(
                    GoogleUserProfile(
                        uid = firebaseUser.uid,
                        email = email,
                        displayName = displayName,
                        photoUrl = (firebaseUser.photoUrl ?: googleCred.profilePictureUri)?.toString()
                    )
                )
            } else {
                GoogleSignInOutcome.Error("Tipo de credencial de Google no compatible.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelado o cerrado por el usuario: ${e.message}", e)
            GoogleSignInOutcome.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No se encontraron cuentas de Google disponibles: ${e.message}", e)
            GoogleSignInOutcome.Error(
                "No hay una cuenta de Google configurada en este dispositivo. Agrega una cuenta en los ajustes de Android."
            )
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "Error al analizar la credencial de Google", e)
            GoogleSignInOutcome.Error("No se pudo validar la respuesta de Google.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Error en Google Sign-In", e)
            GoogleSignInOutcome.Error(
                e.localizedMessage ?: "No se pudo iniciar sesión con Google."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error inesperado en Google Sign-In con Firebase", e)
            GoogleSignInOutcome.Error(
                e.localizedMessage ?: "Error al iniciar sesión con Firebase."
            )
        }
    }

    private fun readWebClientId(context: Context): String? {
        return try {
            context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun generateSecureRandomNonce(byteLength: Int = 32): String {
        val randomBytes = ByteArray(byteLength)
        SecureRandom().nextBytes(randomBytes)
        return Base64.encodeToString(
            randomBytes,
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
        )
    }
}

package com.example.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject

enum class FirestoreOperationType {
    CREATE,
    UPDATE,
    DELETE,
    GET,
    LIST,
    WRITE
}

sealed interface FirestoreResourceState<out T> {
    data object Loading : FirestoreResourceState<Nothing>
    data class Success<T>(val data: T) : FirestoreResourceState<T>
    data class Error(val message: String, val cause: Throwable? = null) : FirestoreResourceState<Nothing>
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun handleFirestoreError(
        error: Throwable,
        operationType: FirestoreOperationType,
        path: String
    ): String {
        val currentUser = FirebaseAuth.getInstance().currentUser
        val payload = JSONObject().apply {
            put("error", error.message ?: error.javaClass.simpleName)
            put("operationType", operationType.name.lowercase())
            put("path", path)
            put("authInfo", JSONObject().apply {
                put("userId", currentUser?.uid ?: JSONObject.NULL)
                put("email", currentUser?.email ?: JSONObject.NULL)
                put("emailVerified", currentUser?.isEmailVerified ?: false)
            })
        }
        Log.e(TAG, "Firestore Error: $payload", error)

        return when (error) {
            is FirebaseFirestoreException -> when (error.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "No tienes permisos para realizar esta operación en Firebase."
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    "Sin conexión con Firebase. Los cambios se sincronizarán al reconectar."
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    "Tu sesión expiró. Inicia sesión con Google nuevamente."
                else -> "Error de Firebase (${error.code.name}): ${error.localizedMessage ?: "intenta de nuevo."}"
            }
            else -> error.localizedMessage ?: "Ocurrió un error al sincronizar con Firebase."
        }
    }
}

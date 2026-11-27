package com.example.data.drive

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

sealed class DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome()
    data class NeedsResolution(val authorizationResult: AuthorizationResult) : DriveAuthOutcome()
    data class Error(val message: String) : DriveAuthOutcome()
}

sealed class DriveResolutionOutcome {
    data class Token(val accessToken: String) : DriveResolutionOutcome()
    data class Error(val message: String) : DriveResolutionOutcome()
}

sealed class DriveDownloadOutcome {
    data class Found(val fileItem: DriveFileItem, val payload: SaldoBackupPayload) : DriveDownloadOutcome()
    data object NotFound : DriveDownloadOutcome()
}

class GoogleDriveSyncManager {

    companion object {
        const val BACKUP_FILE_NAME = "saldo_backup_v1.json"
        const val WEB_COMPANION_FILE_NAME = "nivia_pc_web.html"
        val REQUIRED_SCOPES = listOf(
            Scope("https://www.googleapis.com/auth/drive.file"),
            Scope("https://www.googleapis.com/auth/userinfo.email"),
            Scope("https://www.googleapis.com/auth/userinfo.profile")
        )

        internal fun mapPlayServicesError(error: Throwable): String {
            val apiException = error as? ApiException
            if (apiException != null) {
                val code = apiException.statusCode
                val rawMsg = apiException.localizedMessage.orEmpty()
                return when {
                    code == CommonStatusCodes.CANCELED || code == 12501 ->
                        "Autorización de Google Drive cancelada por el usuario."
                    code == CommonStatusCodes.DEVELOPER_ERROR || code == 10 ->
                        "Error de configuración OAuth en Google Cloud (código 10). Verifica el cliente OAuth y la huella SHA-1 de Nivia."
                    code == CommonStatusCodes.NETWORK_ERROR ->
                        "Error de red al conectar con Google Play Services. Revisa tu conexión a internet."
                    code == CommonStatusCodes.SIGN_IN_REQUIRED ||
                        code == 12500 ||
                        rawMsg.contains("access_denied", ignoreCase = true) ||
                        rawMsg.contains("403") ->
                        "Error de acceso o autorización de Google (403 / access_denied, código $code). " +
                            "Verifica la pantalla de consentimiento OAuth en Google Cloud o usa la sincronización en Firebase."
                    else ->
                        "Error al autorizar Google Drive (código $code): ${
                            rawMsg.ifBlank { CommonStatusCodes.getStatusCodeString(code) }
                        }"
                }
            }
            val msg = error.localizedMessage.orEmpty()
            return when {
                msg.contains("access_denied", ignoreCase = true) || msg.contains("403") ->
                    "Error de acceso o autorización de Google (403 / access_denied). Verifica el consentimiento OAuth de Google Drive."
                msg.isNotBlank() -> msg
                else -> "No fue posible conectar con Google Play Services."
            }
        }

        internal fun parseDriveHttpError(
            code: Int,
            errorBody: String?,
            actionLabel: String
        ): String {
            var reason = ""
            var apiMessage = ""
            if (!errorBody.isNullOrBlank()) {
                try {
                    val root = JSONObject(errorBody)
                    val errObj = root.optJSONObject("error")
                    if (errObj != null) {
                        apiMessage = errObj.optString("message", "").trim()
                        val errorsArr = errObj.optJSONArray("errors")
                        if (errorsArr != null && errorsArr.length() > 0) {
                            reason = errorsArr.optJSONObject(0)?.optString("reason", "").orEmpty().trim()
                        }
                    } else {
                        apiMessage = root.optString("error_description", "").trim()
                        reason = root.optString("error", "").trim()
                    }
                } catch (_: Exception) {
                    // Non-JSON error body; keep status code fallback
                }
            }

            return when (code) {
                401 -> "Tu sesión de Google Drive expiró (401). Toca Conectar o Sincronizar ahora para volver a autorizar."
                403 -> {
                    when {
                        reason.equals("accessNotConfigured", ignoreCase = true) ||
                            apiMessage.contains("has not been used in project", ignoreCase = true) ||
                            apiMessage.contains("is disabled", ignoreCase = true) ->
                            "La API de Google Drive no está habilitada en Google Cloud (403: accessNotConfigured). " +
                                "Activa Google Drive API en tu proyecto o usa Firebase."
                        reason.contains("insufficientPermissions", ignoreCase = true) ||
                            reason.contains("insufficientScope", ignoreCase = true) ||
                            reason.equals("access_denied", ignoreCase = true) ||
                            apiMessage.contains("insufficient", ignoreCase = true) ->
                            "Permiso denegado por Google Drive (403 / access_denied). Vuelve a conectar tu cuenta aceptando los permisos de Drive."
                        reason.contains("RateLimitExceeded", ignoreCase = true) ||
                            reason.contains("dailyLimitExceeded", ignoreCase = true) ->
                            "Se alcanzó el límite temporal de Google Drive (403). Inténtalo nuevamente en unos minutos."
                        else ->
                            "Error de acceso en Google Drive (403${if (reason.isNotBlank()) ": $reason" else ""})" +
                                "${if (apiMessage.isNotBlank()) " — $apiMessage" else ""}. Tus datos siguen respaldados en Firebase."
                    }
                }
                404 -> "Archivo no encontrado en Google Drive (404)."
                else -> "Error al $actionLabel (HTTP $code)" +
                    if (apiMessage.isNotBlank()) ": $apiMessage" else "."
            }
        }
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(SaldoBackupPayload::class.java)

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api: GoogleApiService = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleApiService::class.java)

    suspend fun requestDriveAuthorization(context: Context): DriveAuthOutcome {
        return suspendCancellableCoroutine { continuation ->
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(REQUIRED_SCOPES)
                .build()

            Identity.getAuthorizationClient(context)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (!continuation.isActive) return@addOnSuccessListener
                    when {
                        result.hasResolution() -> {
                            continuation.resume(DriveAuthOutcome.NeedsResolution(result))
                        }
                        !result.accessToken.isNullOrBlank() -> {
                            continuation.resume(DriveAuthOutcome.Authorized(result.accessToken!!))
                        }
                        else -> {
                            continuation.resume(
                                DriveAuthOutcome.Error("No se recibió token de acceso de Google Drive.")
                            )
                        }
                    }
                }
                .addOnFailureListener { e ->
                    if (!continuation.isActive) return@addOnFailureListener
                    continuation.resume(DriveAuthOutcome.Error(mapPlayServicesError(e)))
                }
        }
    }

    fun extractTokenFromIntent(activity: Activity, data: Intent?): String? {
        return when (val res = extractTokenResultFromIntent(activity, data)) {
            is DriveResolutionOutcome.Token -> res.accessToken
            is DriveResolutionOutcome.Error -> null
        }
    }

    fun extractTokenResultFromIntent(activity: Activity, data: Intent?): DriveResolutionOutcome {
        return try {
            val result = Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveResolutionOutcome.Token(token)
            } else {
                DriveResolutionOutcome.Error("No se obtuvo token de permiso para Google Drive.")
            }
        } catch (e: Exception) {
            DriveResolutionOutcome.Error(mapPlayServicesError(e))
        }
    }

    suspend fun fetchUserEmail(accessToken: String): String? = withContext(Dispatchers.IO) {
        try {
            val resp = api.getUserInfo("Bearer $accessToken")
            if (resp.isSuccessful) resp.body()?.email else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun uploadBackupJson(
        accessToken: String,
        payload: SaldoBackupPayload,
        knownFileId: String?
    ): Result<DriveFileItem> = withContext(Dispatchers.IO) {
        try {
            val bearer = "Bearer $accessToken"
            val jsonString = backupAdapter.toJson(payload)
            upsertDriveTextFile(
                bearer = bearer,
                fileName = BACKUP_FILE_NAME,
                mimeType = "application/json",
                content = jsonString,
                knownFileId = knownFileId
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadBackupOrNotFound(
        accessToken: String,
        knownFileId: String?
    ): Result<DriveDownloadOutcome> = withContext(Dispatchers.IO) {
        try {
            val bearer = "Bearer $accessToken"
            val lookupResult = findFileByName(bearer, BACKUP_FILE_NAME, knownFileId)
            val fileItem = lookupResult.getOrElse { return@withContext Result.failure(it) }
                ?: return@withContext Result.success(DriveDownloadOutcome.NotFound)

            val mediaResp = api.downloadFileMedia(bearer, fileItem.id)
            if (mediaResp.code() == 404) {
                return@withContext Result.success(DriveDownloadOutcome.NotFound)
            }
            if (!mediaResp.isSuccessful) {
                val msg = parseDriveHttpError(
                    code = mediaResp.code(),
                    errorBody = mediaResp.errorBody()?.string(),
                    actionLabel = "descargar el respaldo"
                )
                return@withContext Result.failure(Exception(msg))
            }
            val rawJson = mediaResp.body()?.string()
                ?: return@withContext Result.failure(Exception("El archivo de respaldo está vacío."))

            val parsed = backupAdapter.fromJson(rawJson)
                ?: return@withContext Result.failure(Exception("El formato del respaldo en Drive no es válido."))

            Result.success(DriveDownloadOutcome.Found(fileItem, parsed))
        } catch (e: IOException) {
            Result.failure(Exception("Error de conexión con Google Drive. Verifica tu internet.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadBackupJson(
        accessToken: String,
        knownFileId: String?
    ): Result<Pair<DriveFileItem, SaldoBackupPayload>> {
        return downloadBackupOrNotFound(accessToken, knownFileId).fold(
            onSuccess = { outcome ->
                when (outcome) {
                    is DriveDownloadOutcome.Found -> Result.success(outcome.fileItem to outcome.payload)
                    DriveDownloadOutcome.NotFound -> Result.failure(
                        Exception("No se encontró ningún respaldo previo en tu Google Drive.")
                    )
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun uploadCsvFile(
        accessToken: String,
        fileName: String,
        csvContent: String
    ): Result<DriveFileItem> = withContext(Dispatchers.IO) {
        try {
            val bearer = "Bearer $accessToken"
            val safeName = fileName.replace("\"", "")
            val metadata = """{"name":"$safeName","mimeType":"text/csv"}"""
            val body = buildMultipartRelated(metadata, csvContent, "text/csv")
            val resp = api.createMultipartFile(bearer, body)
            if (resp.isSuccessful && resp.body() != null) {
                Result.success(resp.body()!!)
            } else {
                val msg = parseDriveHttpError(
                    code = resp.code(),
                    errorBody = resp.errorBody()?.string(),
                    actionLabel = "subir el CSV a Drive"
                )
                Result.failure(Exception(msg))
            }
        } catch (e: IOException) {
            Result.failure(Exception("Error de conexión al subir el CSV a Drive.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadWebCompanionHtml(
        accessToken: String,
        htmlContent: String
    ): Result<DriveFileItem> = withContext(Dispatchers.IO) {
        try {
            val bearer = "Bearer $accessToken"
            upsertDriveTextFile(
                bearer = bearer,
                fileName = WEB_COMPANION_FILE_NAME,
                mimeType = "text/html",
                content = htmlContent,
                knownFileId = null
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun upsertDriveTextFile(
        bearer: String,
        fileName: String,
        mimeType: String,
        content: String,
        knownFileId: String?
    ): Result<DriveFileItem> {
        val lookupId = if (!knownFileId.isNullOrBlank()) {
            knownFileId
        } else {
            val found = findFileByName(bearer, fileName, null).getOrElse { return Result.failure(it) }
            found?.id
        }
        if (lookupId != null) {
            val metadata = """{"name":"$fileName"}"""
            val body = buildMultipartRelated(metadata, content, mimeType)
            val patchResp = api.updateMultipartFile(bearer, lookupId, body)
            if (patchResp.isSuccessful && patchResp.body() != null) {
                return Result.success(patchResp.body()!!)
            } else if (patchResp.code() != 404) {
                val msg = parseDriveHttpError(
                    code = patchResp.code(),
                    errorBody = patchResp.errorBody()?.string(),
                    actionLabel = "actualizar $fileName"
                )
                return Result.failure(Exception(msg))
            }
        }
        val createMeta = """{"name":"$fileName","mimeType":"$mimeType"}"""
        val createBody = buildMultipartRelated(createMeta, content, mimeType)
        val createResp = api.createMultipartFile(bearer, createBody)
        return if (createResp.isSuccessful && createResp.body() != null) {
            Result.success(createResp.body()!!)
        } else {
            val msg = parseDriveHttpError(
                code = createResp.code(),
                errorBody = createResp.errorBody()?.string(),
                actionLabel = "subir $fileName"
            )
            Result.failure(Exception(msg))
        }
    }

    private suspend fun findFileByName(
        bearer: String,
        fileName: String,
        knownFileId: String?
    ): Result<DriveFileItem?> {
        val q = "name = '$fileName' and trashed = false"
        val resp = api.listFiles(bearer, q)
        if (resp.isSuccessful) {
            val found = resp.body()?.files?.firstOrNull()
            if (found != null) return Result.success(found)
            return Result.success(
                if (!knownFileId.isNullOrBlank()) DriveFileItem(knownFileId, fileName) else null
            )
        }
        val msg = parseDriveHttpError(
            code = resp.code(),
            errorBody = resp.errorBody()?.string(),
            actionLabel = "consultar archivos en Google Drive"
        )
        return Result.failure(Exception(msg))
    }

    private fun buildMultipartRelated(
        metadataJson: String,
        content: String,
        contentMimeType: String
    ): RequestBody {
        return MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(content.toRequestBody("$contentMimeType; charset=UTF-8".toMediaType()))
            .build()
    }
}

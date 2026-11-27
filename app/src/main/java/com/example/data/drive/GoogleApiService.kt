package com.example.data.drive

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface GoogleApiService {
    @GET("https://www.googleapis.com/oauth2/v3/userinfo")
    suspend fun getUserInfo(
        @Header("Authorization") bearerToken: String
    ): Response<GoogleUserInfo>

    @GET("https://www.googleapis.com/drive/v3/files")
    suspend fun listFiles(
        @Header("Authorization") bearerToken: String,
        @Query("q") query: String,
        @Query("fields") fields: String = "files(id,name,modifiedTime,version)",
        @Query("spaces") spaces: String = "drive",
        @Query("orderBy") orderBy: String = "modifiedTime desc"
    ): Response<DriveFileListResponse>

    @GET("https://www.googleapis.com/drive/v3/files/{fileId}")
    suspend fun downloadFileMedia(
        @Header("Authorization") bearerToken: String,
        @Path("fileId") fileId: String,
        @Query("alt") alt: String = "media"
    ): Response<ResponseBody>

    @POST("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,version")
    suspend fun createMultipartFile(
        @Header("Authorization") bearerToken: String,
        @Body body: RequestBody
    ): Response<DriveFileItem>

    @PATCH("https://www.googleapis.com/upload/drive/v3/files/{fileId}?uploadType=multipart&fields=id,name,modifiedTime,version")
    suspend fun updateMultipartFile(
        @Header("Authorization") bearerToken: String,
        @Path("fileId") fileId: String,
        @Body body: RequestBody
    ): Response<DriveFileItem>
}

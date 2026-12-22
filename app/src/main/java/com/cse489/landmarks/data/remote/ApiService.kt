package com.cse489.landmarks.data.remote

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

/**
 * Single PHP script routed by ?action=. The ?key= parameter is added
 * to every request by an OkHttp interceptor (see ApiClient).
 */
interface ApiService {

    @GET("api.php")
    suspend fun getLandmarks(
        @Query("action") action: String = "get_landmarks"
    ): List<LandmarkDto>

    /** Async: returns {job_id, status:"pending"}. The distance comes later via getJobStatus. */
    @POST("api.php")
    suspend fun visitLandmark(
        @Body body: VisitRequest,
        @Query("action") action: String = "visit_landmark"
    ): JobResponse

    @GET("api.php")
    suspend fun getJobStatus(
        @Query("job_id") jobId: Long,
        @Query("action") action: String = "get_job_status"
    ): JobResponse

    /**
     * Must be multipart/form-data, otherwise PHP's $_FILES is empty.
     * Text fields are MultipartBody.Part, not @Part("name") RequestBody: the latter adds a
     * "Content-Transfer-Encoding" header to each part, which the server's firewall rejects with a 403.
     */
    @Multipart
    @POST("api.php")
    suspend fun createLandmark(
        @Part title: MultipartBody.Part,
        @Part lat: MultipartBody.Part,
        @Part lon: MultipartBody.Part,
        @Part image: MultipartBody.Part?,
        @Query("action") action: String = "create_landmark"
    ): CreateResponse

    @FormUrlEncoded
    @POST("api.php")
    suspend fun deleteLandmark(
        @Field("id") id: Int,
        @Query("action") action: String = "delete_landmark"
    ): StatusResponse

    @FormUrlEncoded
    @POST("api.php")
    suspend fun restoreLandmark(
        @Field("id") id: Int,
        @Query("action") action: String = "restore_landmark"
    ): StatusResponse
}

package com.example.data.remote

import com.example.core.constants.AppConstants
import com.example.data.remote.dto.GeminiGenerateContentRequest
import com.example.data.remote.dto.GeminiGenerateContentResponse
import com.example.data.remote.dto.GeminiModelInfoResponse
import com.example.data.remote.dto.GeminiModelsListResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

interface GeminiApiService {

    @POST
    suspend fun generateContent(
        @Url endpointUrl: String,
        @Header(AppConstants.API_KEY_HEADER) apiKey: String,
        @Body request: GeminiGenerateContentRequest
    ): Response<GeminiGenerateContentResponse>

    @GET
    suspend fun getModelInfo(
        @Url endpointUrl: String,
        @Header(AppConstants.API_KEY_HEADER) apiKey: String
    ): Response<GeminiModelInfoResponse>

    @GET
    suspend fun listModels(
        @Url endpointUrl: String,
        @Header(AppConstants.API_KEY_HEADER) apiKey: String
    ): Response<GeminiModelsListResponse>
}

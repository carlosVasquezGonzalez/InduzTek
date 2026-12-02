package com.example.induztek.repository.remote

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path

// Gson solo rellena lo que declaramos; el resto del JSON de GitHub se ignora
data class GithubUserDto(
    val id: Long,
    val login: String,
    val name: String?,
    @SerializedName("avatar_url") val avatarUrl: String,
    @SerializedName("public_repos") val publicRepos: Int
)

interface GithubApi {

    @GET("users/{user}")
    suspend fun obtenerUsuario(@Path("user") user: String): Response<GithubUserDto>
}
package com.example.induztek.repository.remote

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {

    // 10.0.2.2 = tu Mac, visto desde el emulador de Android.
    // En un teléfono real se usa la IP de tu Mac, por ejemplo http://192.168.1.10:8080/
    private const val BASE_URL = "http://localhost:8080/"

    val api: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}

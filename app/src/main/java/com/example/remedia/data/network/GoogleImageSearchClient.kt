package com.example.remedia.data.network

import com.example.remedia.BuildConfig
import com.example.remedia.data.api.GoogleImageSearchApi
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object GoogleImageSearchClient {

    /** True solo cuando el usuario puso la API key y el motor de búsqueda (cx). */
    val habilitado: Boolean get() =
        BuildConfig.GOOGLE_SEARCH_API_KEY.isNotBlank() && BuildConfig.GOOGLE_SEARCH_CX.isNotBlank()

    // Sin logging: el interceptor de Retrofit imprimiría la URL con ?key=...
    private val cliente = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    val api: GoogleImageSearchApi = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(cliente)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GoogleImageSearchApi::class.java)
}

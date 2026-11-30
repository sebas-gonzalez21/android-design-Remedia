package com.example.remedia.data.network

import com.example.remedia.BuildConfig
import com.example.remedia.data.api.SerperImageSearchApi
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object SerperImageSearchClient {

    /** True solo cuando el usuario puso SERPER_API_KEY en local.properties. */
    val habilitado: Boolean get() = BuildConfig.SERPER_API_KEY.isNotBlank()

    // Sin logging: el interceptor imprimiría el header con la key.
    private val cliente = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    val api: SerperImageSearchApi = Retrofit.Builder()
        .baseUrl("https://google.serper.dev/")
        .client(cliente)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(SerperImageSearchApi::class.java)
}

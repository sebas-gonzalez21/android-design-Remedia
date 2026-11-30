package com.example.remedia.data.network

import com.example.remedia.data.api.CalendarApi
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object CalendarClient {

    // Sin interceptor de logging: la petición lleva el token de acceso en el header.
    private val cliente = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    val api: CalendarApi = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(cliente)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(CalendarApi::class.java)
}

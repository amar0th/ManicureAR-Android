package com.viktoriastoycheva.manicurear.network

import android.content.Context
import com.google.gson.GsonBuilder
import com.viktoriastoycheva.manicurear.adapters.LocalDateTimeAdapter
import com.viktoriastoycheva.manicurear.network.ApiService
import com.viktoriastoycheva.manicurear.utils.SessionManager
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.time.LocalDateTime

object ApiClient {
    // ВАЖНО: "10.0.2.2" е адресът на твоя компютър (localhost), видян от Android емулатора.
    // "localhost" в Android се отнася за самия телефон/емулатор, а не за IntelliJ.
    private const val BASE_URL = "http://192.168.1.3:8080/"

    // lateinit backing field for session access
    private lateinit var sessionManager: SessionManager

    fun init(context: Context) {
        sessionManager = SessionManager(context.applicationContext)
    }

    val gson = GsonBuilder()
        .registerTypeAdapter(LocalDateTime::class.java, LocalDateTimeAdapter())
        .create()

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder().apply {
                    sessionManager.getToken()?.let { token ->
                        header("Authorization", "Bearer $token")
                    }
                }.build()
                chain.proceed(request)
            }
            .build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    // Тази променлива ни позволява да пишем ApiClient.instance.getAllServices()
    val instance: ApiService by lazy {
        retrofit.create(ApiService::class.java)
    }
}

/*object ApiClient {
    private const val BASE_URL = "http://localhost:8080/" // При тестване с реално устройство ще трябва да сменя това с IP-то на устройството
    private var retrofit: Retrofit? = null

    fun getClient(): Retrofit {
        if (retrofit == null) {
            retrofit = Retrofit.Builder()
                .baseUrl(BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
        }
        return retrofit!!
    }
}*/

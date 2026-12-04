package com.cse489.landmarks.data.remote

import com.cse489.landmarks.data.ApiConfig
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    val gson: Gson = GsonBuilder()
        .registerTypeAdapter(Double::class.javaObjectType, LenientDouble)
        .registerTypeAdapter(Int::class.javaObjectType, LenientInt)
        .registerTypeAdapter(Long::class.javaObjectType, LenientLong)
        .create()

    private val okHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            // Attach the student key to every call.
            .addInterceptor { chain ->
                val original = chain.request()
                val url = original.url.newBuilder()
                    .addQueryParameter("key", ApiConfig.API_KEY)
                    .build()
                chain.proceed(original.newBuilder().url(url).build())
            }
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            })
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val service: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.BASE_URL)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(ApiService::class.java)
    }

    // --- Lenient number parsing: accepts 12, 12.5, "12", "12.5", null, "" ---

    private fun readNumberString(reader: JsonReader): String? = when (reader.peek()) {
        JsonToken.NULL -> { reader.nextNull(); null }
        JsonToken.NUMBER, JsonToken.STRING -> reader.nextString().trim()
        JsonToken.BOOLEAN -> if (reader.nextBoolean()) "1" else "0"
        else -> { reader.skipValue(); null }
    }

    private object LenientDouble : TypeAdapter<Double?>() {
        override fun write(out: JsonWriter, value: Double?) {
            if (value == null) out.nullValue() else out.value(value)
        }
        override fun read(reader: JsonReader): Double? = readNumberString(reader)?.toDoubleOrNull()
    }

    private object LenientInt : TypeAdapter<Int?>() {
        override fun write(out: JsonWriter, value: Int?) {
            if (value == null) out.nullValue() else out.value(value.toLong())
        }
        override fun read(reader: JsonReader): Int? = readNumberString(reader)?.toDoubleOrNull()?.toInt()
    }

    private object LenientLong : TypeAdapter<Long?>() {
        override fun write(out: JsonWriter, value: Long?) {
            if (value == null) out.nullValue() else out.value(value)
        }
        override fun read(reader: JsonReader): Long? = readNumberString(reader)?.toDoubleOrNull()?.toLong()
    }
}

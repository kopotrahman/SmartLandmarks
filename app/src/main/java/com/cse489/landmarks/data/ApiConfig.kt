package com.cse489.landmarks.data

object ApiConfig {
    const val BASE_URL = "https://labs.anontech.info/cse489/exm3/"
    const val API_KEY = "22201986"

    fun imageUrl(path: String?): String? = when {
        path.isNullOrBlank() -> null
        path.startsWith("http://") || path.startsWith("https://") -> path
        else -> BASE_URL + path.trimStart('/')
    }
}

package com.music.musicflame.api

import androidx.core.text.HtmlCompat
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    private const val BASE_URL = "https://www.googleapis.com/youtube/v3/"

    /** La API de YouTube devuelve textos con entidades HTML (&#39; &amp;): se decodifican al leer. */
    private val gson = GsonBuilder().registerTypeAdapter(String::class.java, object : TypeAdapter<String>() {
        override fun read(r: JsonReader): String = HtmlCompat.fromHtml(
            r.nextString().replace("<", "&lt;").replace("\n", "<br>").replace("  ", "&#32;&#32;"),
            HtmlCompat.FROM_HTML_MODE_LEGACY
        ).toString()
        override fun write(w: JsonWriter, v: String) { w.value(v) }
    }.nullSafe()).create()

    val instance: YouTubeApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(AppHttp.client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(YouTubeApiService::class.java)
    }
}
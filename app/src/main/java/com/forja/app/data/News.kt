package com.forja.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

@Serializable data class NewsItem(val title: String, val text: String)
@Serializable data class NewsEntry(val id: Int, val title: String, val items: List<NewsItem>)

/** Qué hay de nuevo. Se escribe en assets/novedades.json, la más nueva primero; el mismo texto sale en la página de descarga. */
object News {
    fun read(context: Context): List<NewsEntry> = parse(context.assets.open("novedades.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    fun parse(text: String): List<NewsEntry> = ForjaJson.decodeFromString(ListSerializer(NewsEntry.serializer()), text).sortedByDescending { it.id }
    /** Lo que aún no viste. Si te saltaste versiones, llegan juntas. */
    fun fresh(all: List<NewsEntry>, seen: Int): List<NewsEntry> = all.filter { it.id > seen }.take(3)
}

package com.rancho.assistant

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser

data class RssItem(val title: String, val link: String)

object RssFetcher {
    private val client = OkHttpClient()

    suspend fun fetch(url: String): List<RssItem> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList<RssItem>()
            val body = resp.body?.string() ?: return@withContext emptyList<RssItem>()
            parseRss(body)
        }
    }

    private fun parseRss(xml: String): List<RssItem> {
        val result = mutableListOf<RssItem>()
        val parser: XmlPullParser = Xml.newPullParser()
        parser.setInput(xml.reader())
        var event = parser.eventType
        var inItem = false
        var title: String? = null
        var link: String? = null

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase()) {
                        "item", "entry" -> inItem = true
                        "title" -> if (inItem) title = parser.nextText()
                        "link" -> if (inItem) {
                            link = try {
                                parser.getAttributeValue(null, "href") ?: parser.nextText()
                            } catch (_: Exception) { parser.nextText() }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (inItem && (parser.name.equals("item", true) || parser.name.equals("entry", true))) {
                        if (!title.isNullOrBlank() && !link.isNullOrBlank()) {
                            result.add(RssItem(title!!.trim(), link!!.trim()))
                        }
                        inItem = false; title = null; link = null
                    }
                }
            }
            event = parser.next()
        }
        return result
    }
}
package com.llamacorp.equate.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.JsonReader
import android.util.JsonToken
import com.llamacorp.equate.core.RegionRules
import java.io.InputStream
import java.io.StringReader
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal fun Context.hasInternet(): Boolean {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

internal fun InputStream.readBounded(limit: Int): String {
    val buffer = ByteArray(limit + 1)
    var total = 0
    while (total < buffer.size) {
        val size = read(buffer, total, buffer.size - total)
        if (size < 0) break
        total += size
    }
    require(total in 1..limit)
    return buffer.decodeToString(0, total, throwOnInvalidSequence = true)
}

internal fun downloadPublicData(endpoint: String, accept: String, limit: Int): String {
    val connection = URL(endpoint).openConnection() as HttpsURLConnection
    return try {
        connection.connectTimeout = 5000
        connection.readTimeout = 7000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.setRequestProperty("Accept", accept)
        check(connection.responseCode == 200)
        connection.inputStream.use { it.readBounded(limit) }
    } finally {
        connection.disconnect()
    }
}

internal fun JsonReader.fields(read: (String) -> Unit) {
    val keys = hashSetOf<String>()
    beginObject()
    while (hasNext()) {
        val key = nextName()
        require(keys.add(key))
        read(key)
    }
    endObject()
}

internal object CountryService {
    fun lookup(): String = parse(downloadPublicData("https://api.country.is/", "application/json", 1024))

    /** Discard the IP field. Only a valid ISO country code leaves this function. */
    fun parse(body: String): String {
        var code = ""
        JsonReader(StringReader(body)).use { json ->
            json.fields { key -> if (key == "country") code = json.nextString() else json.skipValue() }
            require(json.peek() == JsonToken.END_DOCUMENT)
        }
        return code.also { require(RegionRules.valid(it)) }
    }
}

package ci.cyrille.fuscall

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup

/** Nom d'un numéro : contacts du téléphone, carte SIM, puis groupes Fuscall. */
object Names {
    private val cache = mutableMapOf<String, String>()

    fun clear() = cache.clear()

    fun photo(c: Context, number: String): Uri? = try {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        c.contentResolver.query(uri, arrayOf(PhoneLookup.PHOTO_URI), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0)?.let(Uri::parse) else null }
    } catch (e: Exception) { null }

    fun find(c: Context, number: String): String? {
        val key = CallManager.key(number)
        cache[key]?.let { return it }
        val found = contacts(c, number) ?: sim(c, key) ?: groups(c, key)
        if (found != null) cache[key] = found
        return found
    }

    private fun contacts(c: Context, number: String): String? = try {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        c.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }

    private fun sim(c: Context, key: String): String? = try {
        var name: String? = null
        c.contentResolver.query(Uri.parse("content://icc/adn"), null, null, null, null)?.use {
            val n = it.getColumnIndex("name")
            val t = it.getColumnIndex("number")
            while (name == null && n >= 0 && t >= 0 && it.moveToNext())
                if (CallManager.key(it.getString(t) ?: "") == key) name = it.getString(n)
        }
        name
    } catch (e: Exception) { null }

    private fun groups(c: Context, key: String): String? = try {
        var name: String? = null
        c.getSharedPreferences("groupes", Context.MODE_PRIVATE).all.values.forEach { v ->
            val json = org.json.JSONArray(v as String)
            for (i in 0 until json.length()) {
                val m = json.getJSONArray(i)
                if (CallManager.key(m.getString(1)) == key) name = m.getString(0)
            }
        }
        name
    } catch (e: Exception) { null }
}

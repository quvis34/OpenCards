// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.net.Uri

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.nio.charset.StandardCharsets

object CardIO {
    class ImportResult(val cards: List<Card>, val invalid: Int)

    fun exportTo(c: Context, uri: Uri, cards: List<Card>) {
        val array = JSONArray()
        for (card in cards) {
            val item = JSONObject()
            item.put("name", card.name)
            item.put("uid", Uid.format(card.uid))
            item.put("hide_uid", card.hideUid)
            array.put(item)
        }

        val json = try {
            array.toString(2)
        } catch (ignored: JSONException) {
            array.toString()
        }

        val raw: OutputStream = c.getContentResolver().openOutputStream(uri, "w")
            ?: throw IOException("Cannot open output")
        OutputStreamWriter(raw, StandardCharsets.UTF_8).use { out: Writer ->
            out.write(json)
            out.write('\n'.code)
        }
    }

    fun importFrom(c: Context, uri: Uri): ImportResult {
        val raw: InputStream = c.getContentResolver().openInputStream(uri)
            ?: throw IOException("Cannot open input")
        val text = StringBuilder()
        BufferedReader(InputStreamReader(raw, StandardCharsets.UTF_8)).use { input ->
            val buffer = CharArray(8192)
            var count: Int
            while (true) {
                count = input.read(buffer)
                if (count <= 0) break
                text.append(buffer, 0, count)
            }
        }
        return parse(c, text.toString())
    }

    fun parse(c: Context, json: String?): ImportResult {
        if (json == null) throw JSONException("Empty JSON")
        var text = json.trim()
        if (text.startsWith("\uFEFF")) text = text.substring(1).trim()
        if (text.isEmpty()) throw JSONException("Empty JSON")

        val array: JSONArray
        if (text.startsWith("[")) {
            array = JSONArray(text)
        } else {
            val root = JSONObject(text)
            val existing = root.optJSONArray("cards")
            if (existing == null) {
                array = JSONArray()
                array.put(root)
            } else {
                array = existing
            }
        }

        val cards = ArrayList<Card>()
        var invalid = 0
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i)
            if (item == null) {
                invalid++
                continue
            }
            val rawUid = first(item, "uid", "cardId", "card_id", "UID", "cardUid")
            val uid = Uid.normalize(rawUid)
            if (!Uid.valid(uid)) {
                invalid++
                continue
            }

            var name = first(item, "name", "cardName", "card_name", "title")
            if (name.isEmpty()) name = c.getString(R.string.default_card_name)

            val hideUid: Boolean
            if (item.has("hide_uid")) {
                hideUid = item.optBoolean("hide_uid", false)
            } else if (item.has("hideUid")) {
                hideUid = item.optBoolean("hideUid", false)
            } else if (item.has("cardVisible")) {
                hideUid = item.optInt("cardVisible", 1) == 0
            } else {
                hideUid = Settings.hideUid(c)
            }

            cards.add(Card(name, uid, hideUid))
        }
        return ImportResult(cards, invalid)
    }

    private fun first(item: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) continue
            val value = item.optString(key, "").trim()
            if (value.isNotEmpty()) return value
        }
        return ""
    }
}

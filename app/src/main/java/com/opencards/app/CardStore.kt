// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.content.SharedPreferences

import org.json.JSONArray
import org.json.JSONObject


object CardStore {
    private const val PREF = "nfcuid"
    private const val KEY = "cards"

    fun load(c: Context): List<Card> {
        val out = ArrayList<Card>()
        val sp: SharedPreferences = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY, "[]")
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val uid = Uid.normalize(item.optString("uid", ""))
                if (!Uid.valid(uid)) continue
                var name = item.optString("name", "").trim()
                if (name.isEmpty()) name = c.getString(R.string.default_card_name)
                val hideUid = item.optBoolean("hide_uid", false)
                out.add(Card(name, uid, hideUid))
            }
        } catch (ignored: Exception) {
        }
        return out
    }

    fun save(c: Context, cards: List<Card>) {
        val array = JSONArray()
        try {
            for (card in cards) {
                val item = JSONObject()
                item.put("name", card.name)
                item.put("uid", card.uid)
                item.put("hide_uid", card.hideUid)
                array.put(item)
            }
        } catch (ignored: Exception) {
        }
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY, array.toString()).apply()
    }
}

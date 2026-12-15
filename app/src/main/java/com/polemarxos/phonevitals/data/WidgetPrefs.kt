package com.polemarxos.phonevitals.data

import android.content.Context
import androidx.core.content.edit
import com.polemarxos.phonevitals.core.WStyle

/** The style of each home-screen widget (by its id), and the style new widgets start with. */
class WidgetPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun default(): WStyle = WStyle.fromJson(sp.getString("default", null))
    fun get(id: Int): WStyle = sp.getString("w_$id", null)?.let { WStyle.fromJson(it) } ?: default()
    fun set(id: Int, s: WStyle) = sp.edit { putString("w_$id", s.toJson()) }
    fun setDefault(s: WStyle) = sp.edit { putString("default", s.toJson()) }
    fun remove(id: Int) = sp.edit { remove("w_$id") }
}

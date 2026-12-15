package com.happypuppy.prismcascade

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

class GdxPreferencesStore(
    private val prefName: String = "prismcascade_prefs",
) : PreferencesStore {
    private val prefs: Preferences by lazy { Gdx.app.getPreferences(prefName) }

    override fun getString(key: String, defaultValue: String): String =
        prefs.getString(key, defaultValue) ?: defaultValue

    override fun putString(key: String, value: String) {
        prefs.putString(key, value)
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.putBoolean(key, value)
    }

    override fun flush() {
        prefs.flush()
    }
}

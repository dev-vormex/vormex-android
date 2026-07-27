package com.kyant.backdrop.catalog.linkedin

import android.content.Context
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.kyant.backdrop.catalog.BuildConfig
import kotlin.random.Random

/** Remote kill switch and stable percentage rollout for the Find/Profile v2 data path. */
internal object FindRemoteConfig {
    const val KEY_ENABLED = "vormex_find_v2_enabled"
    const val KEY_ROLLOUT_PERCENT = "vormex_find_v2_rollout_percent"

    private const val PREFS_NAME = "vormex_find_v2_flags"
    private const val PREF_ROLLOUT_BUCKET = "rollout_bucket"

    private val remoteConfig by lazy { FirebaseRemoteConfig.getInstance() }

    fun initialize() {
        remoteConfig.setDefaultsAsync(
            mapOf(
                KEY_ENABLED to BuildConfig.DEBUG,
                KEY_ROLLOUT_PERCENT to if (BuildConfig.DEBUG) 100L else 0L
            )
        )
    }

    fun isEnabled(context: Context): Boolean {
        // Before the asynchronous defaults call completes, preserve the local v2 default.
        val values = remoteConfig.all
        val enabled = values[KEY_ENABLED]?.asBoolean() ?: BuildConfig.DEBUG
        val rolloutPercent = values[KEY_ROLLOUT_PERCENT]
            ?.asLong()
            ?.toInt()
            ?.coerceIn(0, 100)
            ?: if (BuildConfig.DEBUG) 100 else 0
        return enabled && rolloutBucket(context) < rolloutPercent
    }

    private fun rolloutBucket(context: Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getInt(PREF_ROLLOUT_BUCKET, -1)
        if (stored in 0..99) return stored
        val generated = Random.nextInt(100)
        prefs.edit().putInt(PREF_ROLLOUT_BUCKET, generated).apply()
        return generated
    }
}

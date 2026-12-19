package com.example.data.remote

import com.example.BuildConfig

/**
 * Reads Supabase configuration exclusively from BuildConfig injected by the Secrets Gradle Plugin.
 */
object SupabaseConfig {
    val url: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() {
            val u = url
            val k = anonKey
            return u.startsWith("https://") &&
                !u.contains("YOUR_SUPABASE", ignoreCase = true) &&
                !u.contains("your-project-ref", ignoreCase = true) &&
                k.length > 20 &&
                !k.contains("YOUR_SUPABASE", ignoreCase = true)
        }
}

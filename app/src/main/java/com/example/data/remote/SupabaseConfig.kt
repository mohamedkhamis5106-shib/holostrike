package com.example.data.remote

import com.example.BuildConfig

/**
 * Reads Supabase configuration exclusively from BuildConfig injected by the Secrets Gradle Plugin.
 * Normalizes common formatting quirks (whitespace, quotes, trailing slashes or /rest/v1 suffixes).
 */
object SupabaseConfig {
    val url: String
        get() {
            var raw = BuildConfig.SUPABASE_URL.trim().trim('"', '\'').trimEnd('/')
            raw = raw.removeSuffix("/rest/v1").removeSuffix("/auth/v1").trimEnd('/')
            if (raw.isNotEmpty() && !raw.startsWith("http://") && !raw.startsWith("https://") &&
                !raw.contains("YOUR_SUPABASE", ignoreCase = true)
            ) {
                raw = "https://$raw"
            }
            return raw
        }

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim().trim('"', '\'')

    val isConfigured: Boolean
        get() {
            val u = url
            val k = anonKey
            return u.startsWith("https://") &&
                u.contains(".") &&
                !u.contains("YOUR_SUPABASE", ignoreCase = true) &&
                !u.contains("your-project-ref", ignoreCase = true) &&
                k.length > 20 &&
                !k.contains("YOUR_SUPABASE", ignoreCase = true)
        }
}

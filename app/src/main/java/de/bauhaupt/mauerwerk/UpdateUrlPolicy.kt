package de.bauhaupt.mauerwerk

import java.net.URI
import java.util.Locale

/** Every request, redirect and APK link must obey this same policy. */
object UpdateUrlPolicy {
    fun pruefe(value: String): URI {
        val u = URI(value)
        val host = u.host?.lowercase(Locale.ROOT) ?: error("Missing host")
        require(u.scheme.equals("https", ignoreCase = true) && u.userInfo == null &&
            (u.port == -1 || u.port == 443) && u.fragment == null &&
            (host == "e.pcloud.link" || host == "u.pcloud.link" ||
                host == "pcloud.com" || host.endsWith(".pcloud.com")))
        return u
    }
}

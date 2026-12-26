package de.bauhaupt.mauerwerk

import org.junit.Assert.*
import org.junit.Test

class UpdateUrlPolicyTest {
    @Test fun erlaubtPcloudHttps() {
        listOf("https://e.pcloud.link/publink/show?code=abc", "https://elax1.pcloud.com/file",
            "https://eapi.pcloud.com:443/getpublinkdownload?code=abc").forEach {
            assertEquals("https", UpdateUrlPolicy.pruefe(it).scheme)
        }
    }
    @Test fun erlaubtGithubHttps() {
        listOf("https://raw.githubusercontent.com/kkarma64/MauerWerk/main/version.json",
            "https://github.com/kkarma64/MauerWerk/releases/latest/download/MauerWerk.apk",
            "https://objects.githubusercontent.com/github-production-release-asset-2e65be/123").forEach {
            assertEquals("https", UpdateUrlPolicy.pruefe(it).scheme)
        }
    }
    @Test fun blockiertFremdeOderManipulierteAdressen() {
        listOf("http://e.pcloud.link/x", "https://e.pcloud.link.evil.example/x",
            "https://evil.example/?next=pcloud.com", "https://pcloud.com@evil.example/x",
            "https://evil.example@pcloud.com/x", "https://127.0.0.1/x",
            "https://e.pcloud.link:444/x", "file:///etc/passwd", "https://e.pcloud.link/#frag", "https://github.com.evil.example/x",
            "https://evilgithub.com/x", "https://raw.githubusercontent.com.evil.example/x",
            "http://raw.githubusercontent.com/x").forEach { url ->
            try { UpdateUrlPolicy.pruefe(url); fail("Accepted $url") } catch (_: Exception) { }
        }
    }
}

package de.bauhaupt.mauerwerk

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runInterruptible
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

object UpdateChecker {
    // Versionsdatei im GitHub-Repo (wird mit jeder Release-Version mitgepflegt).
    private const val VERSION_URL = "https://raw.githubusercontent.com/kkarma64/MauerWerk/main/version.json"
    private const val MAX_BYTES = 64 * 1024
    private const val TIMEOUT_MS = 8000
    private const val GESAMTZEIT_MS = 25_000L

    internal fun sichereUrl(value: String): URI = UpdateUrlPolicy.pruefe(value)

    private fun lesen(url: String, budget: UpdateZeitbudget): String {
        var uri = sichereUrl(url)
        repeat(4) { versuch ->
            val verbleibend = minOf(TIMEOUT_MS, budget.verbleibendeMillis())
            val connection = (uri.toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = verbleibend
                readTimeout = verbleibend
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            budget.registriere(connection)
            try {
                val status = connection.responseCode
                budget.verbleibendeMillis()
                if (status in 300..399) {
                    check(versuch < 3)
                    val location = connection.getHeaderField("Location") ?: error("Missing redirect")
                    uri = sichereUrl(uri.resolve(location).toString())
                } else {
                    check(status in 200..299)
                    val length = connection.getHeaderField("Content-Length")?.toLongOrNull()
                    check(length == null || length <= MAX_BYTES)
                    return connection.inputStream.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        while (true) {
                            budget.verbleibendeMillis()
                            val n = input.read(buffer)
                            budget.verbleibendeMillis()
                            if (n < 0) break
                            check(output.size() + n <= MAX_BYTES)
                            output.write(buffer, 0, n)
                        }
                        output.toString("UTF-8")
                    }
                }
            } finally { budget.freigeben(connection); connection.disconnect() }
        }
        error("Too many redirects")
    }

    private fun direktLink(url: String, budget: UpdateZeitbudget): String {
        val uri = sichereUrl(url)
        val host = uri.host.lowercase(Locale.ROOT)
        if (host != "e.pcloud.link" && host != "u.pcloud.link") return uri.toString()
        val code = uri.rawQuery?.split('&')?.mapNotNull {
            val parts = it.split('=', limit = 2)
            if (parts.size == 2 && parts[0] == "code") parts[1] else null
        }?.singleOrNull() ?: error("Missing or repeated code")
        require(code.matches(Regex("[A-Za-z0-9_-]{1,160}")))
        val apiHost = if (host == "e.pcloud.link") "eapi.pcloud.com" else "api.pcloud.com"
        val response = JSONObject(lesen("https://$apiHost/getpublinkdownload?code=${URLEncoder.encode(code, "UTF-8")}", budget))
        check(response.getInt("result") == 0)
        val path = response.getString("path")
        require(path.startsWith("/") && !path.startsWith("//"))
        val direct = "https://${response.getJSONArray("hosts").getString(0)}$path"
        return sichereUrl(direct).toString()
    }

    @Volatile
    private var pruefungLaeuft = false

    fun checkForUpdate(activity: AppCompatActivity) {
        startePruefung(activity, manuell = false, onStateChanged = null)
    }

    /** Manuelle Pruefung aus den Einstellungen: Rueckmeldung auch ohne Update oder bei Fehler. */
    fun checkForUpdateManuell(activity: AppCompatActivity, onStateChanged: ((Boolean) -> Unit)? = null) {
        startePruefung(activity, manuell = true, onStateChanged = onStateChanged)
    }

    private fun startePruefung(activity: AppCompatActivity, manuell: Boolean, onStateChanged: ((Boolean) -> Unit)?) {
        if (pruefungLaeuft) {
            onStateChanged?.invoke(false)
            return
        }
        pruefungLaeuft = true
        onStateChanged?.invoke(true)
        activity.lifecycleScope.launch {
            try {
                val current = activity.packageManager.getPackageInfo(activity.packageName, 0).let {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else {
                        @Suppress("DEPRECATION")
                        it.versionCode.toLong()
                    }
                }
                val update = withTimeout(GESAMTZEIT_MS) {
                    runInterruptible(Dispatchers.IO) {
                        UpdateZeitbudget(GESAMTZEIT_MS).use { budget ->
                            val data = JSONObject(lesen(direktLink(VERSION_URL, budget), budget))
                            val version = data.getLong("versionCode")
                            if (version <= current) null else {
                                val name = data.getString("versionName").take(100)
                                val info = data.optString("info", "").take(2000)
                                Triple(name, info, direktLink(data.getString("apkUrl"), budget))
                            }
                        }
                    }
                }
                if (update != null) activity.lifecycle.withStarted {
                  if (!activity.isFinishing && !activity.isDestroyed) {
                    val message = update.second.ifBlank { activity.getString(R.string.update_available_message) }
                    val dialog = AlertDialog.Builder(activity)
                        .setTitle(activity.getString(R.string.update_available_title, update.first))
                        .setMessage(message)
                        .setPositiveButton(R.string.update_now) { _, _ ->
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(sichereUrl(update.third).toString()))
                                activity.startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(activity, R.string.update_open_error, Toast.LENGTH_LONG).show()
                            }
                        }
                        .setNegativeButton(R.string.update_later, null)
                        .create()
                    val observer = object : DefaultLifecycleObserver {
                        override fun onDestroy(owner: LifecycleOwner) { dialog.dismiss() }
                    }
                    activity.lifecycle.addObserver(observer)
                    dialog.setOnDismissListener { activity.lifecycle.removeObserver(observer) }
                    dialog.show()
                  }
                } else if (manuell && !activity.isFinishing && !activity.isDestroyed) {
                    Toast.makeText(activity, R.string.update_check_current, Toast.LENGTH_LONG).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline, invalid metadata or unsupported host: app remains usable.
                if (manuell && !activity.isFinishing && !activity.isDestroyed) {
                    Toast.makeText(activity, R.string.update_check_failed, Toast.LENGTH_LONG).show()
                }
            } finally {
                pruefungLaeuft = false
                onStateChanged?.invoke(false)
            }
        }
    }
}

package com.shaanguard.studyfocus

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONObject

data class UpdateRelease(val version: String, val releaseUrl: String, val apkUrl: String?)
data class UpdateResult(val code: String, val message: String, val release: UpdateRelease? = null)

/** Protocol with exact, case-sensitive paths and separate install identities. Never trusts URLs from notes or redirects. */
internal object PublicReleasePolicy {
    const val REPO = "Shaan4854/Student-Focus"
    const val ORIGINAL = "com.shaanguard.studyfocus"
    const val PREVIEW = "com.shaanguard.studyfocus.themes"
    const val DAY_MS = 86_400_000L
    private val numeric = Regex("^(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})$")
    fun compare(a: String, b: String): Int? {
        val x = numeric.matchEntire(a)?.groupValues?.drop(1)?.map(String::toInt) ?: return null
        val y = numeric.matchEntire(b)?.groupValues?.drop(1)?.map(String::toInt) ?: return null
        for (i in 0..2) if (x[i] != y[i]) return x[i].compareTo(y[i])
        return 0
    }
    fun version(tag: String): String? = if(tag.startsWith("v") && compare(tag.drop(1),tag.drop(1))==0) tag.drop(1) else null
    fun releaseUrl(version: String) = "https://github.com/$REPO/releases/tag/v$version"
    fun assetName(packageName: String, version: String): String? = when(packageName) {
        ORIGINAL -> "Student-Focus-v$version.apk"
        PREVIEW -> "Student-Focus-Themes-v$version-preview.apk"
        else -> null
    }
    fun assetUrl(packageName: String, version: String): String? =
        assetName(packageName, version)?.let { "https://github.com/$REPO/releases/download/v$version/$it" }
    fun endpoint(packageName: String): String? = when(packageName) {
        ORIGINAL -> "https://api.github.com/repos/$REPO/releases/latest"
        PREVIEW -> "https://api.github.com/repos/$REPO/releases?per_page=10"
        else -> null
    }
    fun allowed(packageName: String, release: UpdateRelease): Boolean =
        compare(release.version,release.version)==0 &&
            release.releaseUrl==releaseUrl(release.version) &&
            release.apkUrl!=null && release.apkUrl==assetUrl(packageName,release.version)
    fun allowAutomatic(enabled: Boolean, now: Long, lastAttempt: Long): Boolean =
        enabled && (lastAttempt <= 0L || (now >= lastAttempt && now - lastAttempt >= DAY_MS))
}

/**
 * Explicit opt-in. Automatic checks happen once when the app opens, at most daily. No alarms, worker
 * service, telemetry, identifiers, API token, login or APK installation. GitHub receives an ordinary
 * HTTPS GET (network address and headers); private records never enter the request. A manual tap can
 * check once even with the opt-in disabled. Android/browser handles all user-confirmed downloads.
 */
object UpdateChecker {
    const val OPT_IN = "updates_on_open"
    private const val LAST_ATTEMPT = "updates_last_attempt_ms"
    private const val LIMIT_BYTES = 512 * 1024
    private val running = AtomicBoolean(false)

    @Suppress("DEPRECATION")
    fun check(context: Context, force: Boolean = false, deliver: (UpdateResult) -> Unit) {
        val app = context.applicationContext
        val prefs = FocusStore.get(app).prefs
        val now = System.currentTimeMillis()
        val main = Handler(Looper.getMainLooper())
        fun done(result: UpdateResult) { main.post { deliver(result) } }
        if(!force && !PublicReleasePolicy.allowAutomatic(prefs.getBoolean(OPT_IN,false),now,prefs.getLong(LAST_ATTEMPT,0L))) {
            done(UpdateResult("skipped","Automatic checks are off or already checked within 24 hours.")); return
        }
        val endpoint = PublicReleasePolicy.endpoint(app.packageName)
        if(endpoint == null) { done(UpdateResult("error","This install track is not configured for updates.")); return }
        if(!running.compareAndSet(false,true)) { done(UpdateResult("skipped","An update check is already running.")); return }
        prefs.edit().putLong(LAST_ATTEMPT,now).apply()
        Thread({
            val result = try {
                // Re-check consent before any automatic connection. Manual checks are one-time actions.
                if(!force && !prefs.getBoolean(OPT_IN,false)) UpdateResult("skipped","Automatic updates disabled.")
                else {
                    val installed = app.packageManager.getPackageInfo(app.packageName,0).versionName.orEmpty()
                    evaluate(fetch(endpoint),app.packageName,installed)
                }
            } catch (_: Exception) {
                UpdateResult("error","Couldn't check GitHub. Your timer and rules still work offline. Try again later.")
            }
            running.set(false)
            // Input already queued on the main thread can turn checks off after the worker
            // finishes. Read consent where the suggestion would actually be delivered.
            main.post {
                if(!force && !prefs.getBoolean(OPT_IN,false)) deliver(UpdateResult("skipped","Automatic checks are off."))
                else deliver(result)
            }
        },"Focus release check").start()
    }

    private fun fetch(endpoint: String): String {
        // The endpoint originates exclusively from PublicReleasePolicy. Platform TLS and trust defaults,
        // never allow untrusted certs/redirects. Connection does not read/append any private records.
        val connection = URL(endpoint).openConnection() as HttpsURLConnection
        val start = SystemClock.elapsedRealtime()
        try {
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.useCaches = false
            connection.setRequestProperty("Accept","application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version","2022-11-28")
            connection.setRequestProperty("User-Agent","Student-Focus-update-check")
            if(connection.responseCode != 200) throw IllegalStateException("GitHub release endpoint unavailable")
            if(connection.contentLength > LIMIT_BYTES) throw IllegalStateException("Response too large")
            return connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while(true) {
                    if(SystemClock.elapsedRealtime()-start > 20_000L) throw IllegalStateException("Response took too long")
                    val read = input.read(buffer)
                    if(read<0) break
                    if(output.size()+read>LIMIT_BYTES) throw IllegalStateException("Response too large")
                    output.write(buffer,0,read)
                }
                output.toString("UTF-8")
            }
        } finally { connection.disconnect() }
    }

    /** Select only published releases carrying the exact matching-track/version asset. Do not trust other URLs. */
    internal fun evaluate(body: String, packageName: String, installed: String): UpdateResult {
        if(PublicReleasePolicy.compare(installed,installed)!=0) return UpdateResult("error","Unrecognized installed version.")
        val preview = packageName==PublicReleasePolicy.PREVIEW
        if(PublicReleasePolicy.endpoint(packageName)==null) return UpdateResult("error","Unrecognized update track.")
        val releases = if(preview) JSONArray(body) else JSONArray().put(JSONObject(body))
        var newest: UpdateRelease? = null
        for(i in 0 until minOf(releases.length(),10)) {
            val item = releases.optJSONObject(i) ?: continue
            // Published-release flags must be actual JSON booleans.
            if(item.opt("draft") != false) continue
            val prerelease = item.opt("prerelease") as? Boolean ?: continue
            if(!preview && prerelease) continue
            val version=PublicReleasePolicy.version(item.optString("tag_name")) ?: continue
            val releaseUrl=PublicReleasePolicy.releaseUrl(version)
            if(item.optString("html_url")!=releaseUrl) continue
            val expectedName=PublicReleasePolicy.assetName(packageName,version) ?: continue
            val expectedUrl=PublicReleasePolicy.assetUrl(packageName,version) ?: continue
            val assets=item.optJSONArray("assets") ?: continue
            var matched=false
            for(j in 0 until minOf(assets.length(),100)) {
                val asset=assets.optJSONObject(j) ?: continue
                // Reject quoted, fractional and overflowing size values rather than coercing them.
                val hasSize = when(val size=asset.opt("size")) {
                    is Int -> size>0
                    is Long -> size>0L
                    else -> false
                }
                if(asset.optString("state")=="uploaded" && asset.optString("name")==expectedName && hasSize &&
                    asset.optString("browser_download_url")==expectedUrl) { matched=true; break }
            }
            if(!matched) continue
            val candidate=UpdateRelease(version,releaseUrl,expectedUrl)
            if(!PublicReleasePolicy.allowed(packageName,candidate)) continue
            if(newest==null || PublicReleasePolicy.compare(version,newest.version)==1) newest=candidate
        }
        val latest=newest ?: return UpdateResult("error","No published APK matches this install track yet.")
        return if(PublicReleasePolicy.compare(latest.version,installed)==1)
            UpdateResult("available","Version ${latest.version} is available for this install track. Open its GitHub release; download and install only if you trust its publisher.",latest)
        else UpdateResult("current","This install is current for its published track.")
    }

    /** Only the exact canonical page is opened. The user reviews release and chooses an APK in a browser. */
    fun openRelease(activity: Activity, release: UpdateRelease): Boolean {
        if(!PublicReleasePolicy.allowed(activity.packageName,release)) return false
        return try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.releaseUrl)).addCategory(Intent.CATEGORY_BROWSABLE))
            true
        } catch (_: ActivityNotFoundException) { false }
          catch (_: SecurityException) { false }
    }
}

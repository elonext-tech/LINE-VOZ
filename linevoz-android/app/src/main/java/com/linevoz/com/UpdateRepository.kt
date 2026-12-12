package com.linevoz.com

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.net.ssl.HttpsURLConnection

data class ReleaseInfo(
    val versionCode: Int, val versionName: String, val notes: String,
    val sha256: String, val size: Long
)

internal class UpdateError(message: String) : Exception(message)
private fun reject(message: String): Nothing = throw UpdateError(message)
private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

class UpdateRepository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("stable_updates", Context.MODE_PRIVATE)
    private val directory = File(app.cacheDir, "updates")
    private val manager = app.packageManager
    private val localCode get() = PackageInfoCompat.getLongVersionCode(manager.getPackageInfo(app.packageName, 0))
    @Volatile private var verified: File? = null

    private companion object {
        val lock = Mutex()
        const val API = "https://api.github.com/repos/oanalistapro/MEU-PDF/releases/latest"
        const val ASSETS = "https://github.com/oanalistapro/MEU-PDF/releases/download"
        const val CERT = "b6c49a2850650b5e810b27f8e0e1d1fdecf78684f25aaae3a819b1674598c40f"
        val VERSION = Regex("""[0-9]+\.[0-9]+\.[0-9]+""")
    }

    private fun online() {
        val network = app.getSystemService(ConnectivityManager::class.java)
        if (network?.getNetworkCapabilities(network.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true)
            reject("Sem internet. Verifique sua conexão e tente novamente.")
    }

    // Only fixed repository paths are requested. Follow GitHub's signed asset redirects explicitly.
    private fun <T> request(address: String, etag: String? = null, read: (HttpsURLConnection) -> T): T {
        var url = URL(address)
        repeat(4) {
            val c = url.openConnection() as HttpsURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 10000
                c.readTimeout = 15000
                c.setRequestProperty("User-Agent", "LineVoz-Android")
                c.setRequestProperty("Accept-Encoding", "identity")
                if (etag != null) c.setRequestProperty("If-None-Match", etag)
                when (c.responseCode) {
                    200 -> return read(c)
                    304 -> if (etag != null) return read(c) else reject("Resposta inválida.")
                    301, 302, 303, 307, 308 -> {
                        val next = URL(c.getHeaderField("Location"))
                        if (address == API || next.protocol != "https" || next.userInfo != null ||
                            next.port !in listOf(-1, 443) || next.host !in setOf(
                                "release-assets.githubusercontent.com", "objects.githubusercontent.com"
                            )) reject("Origem da atualização recusada.")
                        url = next
                    }
                    403, 429 -> reject("Limite do GitHub atingido. Tente mais tarde.")
                    404 -> reject(if (address == API) "Ainda não há versão estável disponível."
                        else "Arquivo da atualização indisponível.")
                    else -> reject("GitHub indisponível. Tente mais tarde.")
                }
            } finally { c.disconnect() }
        }
        reject("Redirecionamentos em excesso.")
    }

    private fun HttpsURLConnection.json(limit: Int): JSONObject {
        val bytes = ByteArrayOutputStream()
        inputStream.use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (bytes.size() + count > limit) reject("Resposta muito grande.")
                bytes.write(buffer, 0, count)
            }
        }
        return JSONObject(bytes.toString("UTF-8"))
    }

    private fun release(data: JSONObject): ReleaseInfo? {
        val code = data.getLong("versionCode")
        if (code !in 1L..Int.MAX_VALUE.toLong()) reject("Código de versão inválido.")
        if (code <= localCode) return null
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        if (signer(manager.getPackageInfo(app.packageName, flags)) != CERT)
            reject("A assinatura instalada é incompatível. Mantenha seus dados e consulte o administrador.")
        if (!UpdatePolicy.eligible(localCode, code, Build.VERSION.SDK_INT, data.getInt("minSdk")))
            reject("A atualização exige outra versão do Android.")
        val version = data.getString("versionName")
        val sha = data.getString("sha256")
        val size = data.getLong("size")
        if (!VERSION.matches(version) || !sha.matches(Regex("[a-f0-9]{64}")) ||
            size !in 1L..200_000_000L) reject("Dados da atualização inválidos.")
        return ReleaseInfo(code.toInt(), version, data.optString("notes").take(600), sha, size)
    }

    suspend fun check(manual: Boolean): ReleaseInfo? = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val now = System.currentTimeMillis()
                val code = localCode
                directory.listFiles()?.forEach { f ->
                    if (f.name.endsWith(".part") || (f.name.substringBefore('-').toLongOrNull() ?: 0L) <= code ||
                        now - f.lastModified() > 7 * 24 * 3600000L) f.delete()
                }
                if (!manual && !UpdatePolicy.due(now, prefs.getLong("last", 0))) return@withLock null
                online()
                prefs.edit().putLong("last", now).apply()
                val cached = prefs.getString("release", null)
                val etag = cached?.let { prefs.getString("etag", null) }
                val (response, tag) = request(API, etag) { c ->
                    if (c.responseCode == 304) null to etag
                    else c.json(512 * 1024) to c.getHeaderField("ETag")
                }
                if (response == null) return@withLock release(JSONObject(requireNotNull(cached)))
                val name = response.getString("tag_name")
                if (!UpdatePolicy.stable(name, response.getBoolean("draft"), response.getBoolean("prerelease"))) reject("Versão não estável.")
                val assets = response.getJSONArray("assets")
                fun asset(file: String) = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .singleOrNull { it.getString("browser_download_url") == "$ASSETS/$name/$file" &&
                        it.getString("state") == "uploaded" } ?: reject("Versão incompleta.")
                val apk = asset("LineVoz.apk")
                asset("update.json")
                val data = request("$ASSETS/$name/update.json") { it.json(16384) }
                if (data.getString("versionName") != name.drop(1)) reject("Versões divergentes.")
                data.put("size", apk.getLong("size"))
                val result = release(data)
                prefs.edit().putString("release", data.toString()).putString("etag", tag).apply()
                result
            } catch (e: CancellationException) { throw e }
            catch (e: UpdateError) { if (manual) throw e else null }
            catch (_: Exception) { if (manual) reject("Não foi possível verificar a atualização.") else null }
        }
    }

    @Suppress("DEPRECATION")
    private fun signer(info: PackageInfo): String? {
        val cert = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners
            else info.signatures
        return cert?.singleOrNull()?.let { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() }
    }

    @Suppress("DEPRECATION")
    private suspend fun verify(file: File, info: ReleaseInfo) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        if (file.length() != info.size || !UpdatePolicy.matches(info.sha256, digest.digest().hex()))
            reject("Arquivo corrompido. Baixe a atualização novamente.")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        val current = manager.getPackageInfo(app.packageName, flags)
        val next = manager.getPackageArchiveInfo(file.absolutePath, flags) ?: reject("APK inválido.")
        if (!Regex(Regex.escape(info.versionName) + "(-[a-f0-9]{12})?").matches(next.versionName.orEmpty()))
            reject("Versão incorreta.")
        val installedSigner = signer(current)
        if (installedSigner != CERT || !UpdatePolicy.trusted(app.packageName, next.packageName,
                PackageInfoCompat.getLongVersionCode(current), PackageInfoCompat.getLongVersionCode(next),
                info.versionCode.toLong(), installedSigner, signer(next)))
            reject("Pacote, versão ou assinatura incompatível. Instalação bloqueada.")
        if ((next.applicationInfo?.minSdkVersion ?: Int.MAX_VALUE) > Build.VERSION.SDK_INT)
            reject("Versão do Android incompatível.")
        ZipFile(file).use { zip ->
            if (Build.SUPPORTED_ABIS.none { abi -> zip.getEntry("lib/$abi/libjingle_peerconnection_so.so") != null })
                reject("A atualização não suporta este processador.")
        }
    }

    suspend fun download(info: ReleaseInfo, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        lock.withLock {
            if (!VERSION.matches(info.versionName) || !info.sha256.matches(Regex("[a-f0-9]{64}")) ||
                info.size !in 1L..200_000_000L) reject("Atualização inválida.")
            val file = File(directory, "${info.versionCode}-${info.sha256}.apk")
            val partial = File(directory, "download.part")
            try {
                if (!file.exists()) {
                    online()
                    directory.mkdirs()
                    if (directory.usableSpace < info.size + 8_000_000) reject("Libere espaço para atualizar.")
                    request("$ASSETS/v${info.versionName}/LineVoz.apk") { c ->
                        var written = 0L
                        var previous = -1
                        c.inputStream.use { input ->
                            partial.outputStream().use { output ->
                                val buffer = ByteArray(65536)
                                while (true) {
                                    job.ensureActive()
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    written += n
                                    if (written > info.size) reject("Tamanho do APK inválido.")
                                    output.write(buffer, 0, n)
                                    val percent = (100 * written / info.size).toInt().coerceAtMost(99)
                                    if (percent != previous) progress(percent)
                                    previous = percent
                                }
                            }
                        }
                        if (written != info.size) reject("Download interrompido. Tente novamente.")
                    }
                    if (!partial.renameTo(file)) reject("Não foi possível salvar a atualização.")
                }
                verify(file, info)
                job.ensureActive()
                verified = file
                progress(100)
                file
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                file.delete()
                job.ensureActive()
                if (e is UpdateError) throw e
                reject("Falha no download. Confira a internet e o espaço livre.")
            } finally { partial.delete() }
        }
    }

    fun install(file: File): Intent {
        if (file != verified || !file.isFile || !manager.canRequestPackageInstalls())
            reject("Verifique o arquivo e a permissão de instalação.")
        try {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", file)
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                putExtra(Intent.EXTRA_RETURN_RESULT, true)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) { reject("Não foi possível abrir o instalador do Android.") }
    }
}

package com.linevoz.com
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
class ApiError(val status:Int,message:String):Exception(message)
object Api {
 val calls = java.util.concurrent.atomic.AtomicLong()
 private var day = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
 @Volatile var session = ""
 suspend fun call(action:String, data:JSONObject=JSONObject()):JSONObject {
  val room = session
  val token = kotlinx.coroutines.withTimeoutOrNull(15000) { FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token } ?: error("Entre com Google")
  return withContext(Dispatchers.IO) {
   check(room == session) { "Sessão alterada" }
   synchronized(calls) {
    val now = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
    if (now != day) { day = now; calls.set(0) }
    calls.incrementAndGet()
   }
   val c=URL("https://black-forest-bda5linevoz-api.junhodorval.workers.dev/api").openConnection() as HttpsURLConnection
   try { c.requestMethod="POST"; c.connectTimeout=15000; c.readTimeout=15000; c.doOutput=true
    c.setRequestProperty("Authorization","Bearer $token"); c.setRequestProperty("Content-Type","application/json")
    val payload=JSONObject(data.toString()).put("action",action).put("session",room); c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
    val status = c.responseCode
    val success = status in 200..299
    val stream = if (success) c.inputStream else c.errorStream
    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    val response = try {
        JSONObject(body)
    } catch (_: org.json.JSONException) {
        null
    }
    if (!success) {
        val message = response?.optString("error")?.takeIf { it.isNotBlank() }
        throw ApiError(status, message ?: "Erro HTTP $status")
    }
    response ?: throw ApiError(status, "Resposta inválida do servidor")
   } finally { c.disconnect() }
  }
 }
}

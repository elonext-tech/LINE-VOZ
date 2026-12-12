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
 @Volatile var session = ""
 suspend fun call(action:String, data:JSONObject=JSONObject()):JSONObject {
  val token=FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: error("Entre com Google")
  return withContext(Dispatchers.IO) {
   val c=URL("https://black-forest-bda5linevoz-api.junhodorval.workers.dev/api").openConnection() as HttpsURLConnection
   try { c.requestMethod="POST"; c.connectTimeout=15000; c.readTimeout=15000; c.doOutput=true
    c.setRequestProperty("Authorization","Bearer $token"); c.setRequestProperty("Content-Type","application/json")
    val payload=JSONObject(data.toString()).put("action",action).put("session",session); c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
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

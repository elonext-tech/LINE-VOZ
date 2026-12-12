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
    val status=c.responseCode; val j=JSONObject((if(status in 200..299)c.inputStream else c.errorStream).bufferedReader().use{it.readText()}); if(status !in 200..299) throw ApiError(status,j.optString("error","HTTP $status")); j
   } finally { c.disconnect() }
  }
 }
}

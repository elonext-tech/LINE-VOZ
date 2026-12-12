package com.linevoz.com

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object Api {

    @Volatile
    var session = ""

    suspend fun call(
        action: String,
        data: JSONObject = JSONObject()
    ): JSONObject {

        val token = FirebaseAuth.getInstance()
            .currentUser
            ?.getIdToken(false)
            ?.await()
            ?.token
            ?: error("Entre com Google")

        return withContext(Dispatchers.IO) {

            val connection = URL(
                "https://black-forest-bda5linevoz-api.junhodorval.workers.dev/api"
            ).openConnection() as HttpsURLConnection

            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.doOutput = true

                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $token"
                )

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                data.put("action", action)
                data.put("session", session)

                connection.outputStream.use {
                    it.write(data.toString().toByteArray())
                }

                val status = connection.responseCode

                val stream = if (status in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val response = stream
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: error("Servidor sem resposta")

                val json = JSONObject(response)

                if (status !in 200..299) {
                    error(json.optString("error", "HTTP $status"))
                }

                json

            } finally {
                connection.disconnect()
            }
        }
    }
}

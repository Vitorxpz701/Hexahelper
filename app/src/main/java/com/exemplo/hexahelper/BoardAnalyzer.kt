package com.exemplo.hexahelper

import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class Hint(val fx: Float, val fy: Float, val tx: Float, val ty: Float, val why: String)

object BoardAnalyzer {

    private const val MODEL = "claude-sonnet-5-5"

    private const val PROMPT =
        "Esta é a tela do jogo Hexa Sort (pilhas de hexágonos coloridos; juntar a mesma cor limpa o tabuleiro). " +
        "Ignore setas ou círculos coloridos desenhados por cima. " +
        "Sugira a melhor jogada: qual pilha pegar e em qual célula do tabuleiro colocar. " +
        "Responda SOMENTE um JSON: {\"fx\":0.0,\"fy\":0.0,\"tx\":0.0,\"ty\":0.0,\"why\":\"motivo em até 8 palavras\"} " +
        "onde fx,fy = centro da pilha a pegar e tx,ty = centro da célula de destino, " +
        "como fração (0 a 1) da largura e da altura da imagem."

    fun analyze(frame: Bitmap, apiKey: String): Hint {
        return try {
            val height = (frame.height * 720f / frame.width).toInt()
            val small = Bitmap.createScaledBitmap(frame, 720, height, true)
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 70, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

            val image = JSONObject()
                .put("type", "image")
                .put("source", JSONObject()
                    .put("type", "base64")
                    .put("media_type", "image/jpeg")
                    .put("data", b64))
            val text = JSONObject().put("type", "text").put("text", PROMPT)
            val body = JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 200)
                .put("messages", JSONArray().put(JSONObject()
                    .put("role", "user")
                    .put("content", JSONArray().put(image).put(text))))

            val conn = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("x-api-key", apiKey)
            conn.setRequestProperty("anthropic-version", "2023-06-01")
            conn.setRequestProperty("content-type", "application/json")
            conn.doOutput = true
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.outputStream.use { it.write(body.toString().toByteArray()) }

            if (conn.responseCode != 200) {
                return Hint(-1f, -1f, -1f, -1f, "Erro ${conn.responseCode}: confira chave e saldo")
            }
            val reply = conn.inputStream.bufferedReader().readText()
            val answer = JSONObject(reply).getJSONArray("content").getJSONObject(0).getString("text")
            val json = JSONObject(answer.substring(answer.indexOf('{'), answer.lastIndexOf('}') + 1))
            Hint(
                json.getDouble("fx").toFloat(), json.getDouble("fy").toFloat(),
                json.getDouble("tx").toFloat(), json.getDouble("ty").toFloat(),
                json.optString("why")
            )
        } catch (e: Exception) {
            Hint(-1f, -1f, -1f, -1f, "Falha: ${e.javaClass.simpleName}")
        }
    }
}

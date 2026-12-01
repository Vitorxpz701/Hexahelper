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

    // Se der erro 404, o nome mudou: tente "gemini-flash-latest"
    private const val MODEL = "gemini-flash-latest"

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

            val image = JSONObject().put(
                "inline_data",
                JSONObject().put("mime_type", "image/jpeg").put("data", b64)
            )
            val text = JSONObject().put("text", PROMPT)
            val body = JSONObject()
                .put("contents", JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(image).put(text))
                ))
                .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.setRequestProperty("content-type", "application/json")
            conn.doOutput = true
            conn.connectTimeout = 15000
            conn.readTimeout = 40000
            conn.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = conn.responseCode
            if (code != 200) {
                val msg = when (code) {
                    429 -> "Limite grátis atingido, espere um pouco"
                    404 -> "Modelo não encontrado: troque o MODEL"
                    400, 403 -> "Erro $code: confira a chave"
                    else -> "Erro $code"
                }
                return Hint(-1f, -1f, -1f, -1f, msg)
            }

            val reply = conn.inputStream.bufferedReader().readText()
            val parts = JSONObject(reply)
                .getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
            val answer = sb.toString()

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

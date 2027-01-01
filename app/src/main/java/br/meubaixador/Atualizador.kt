package br.meubaixador

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Atualiza o yt-dlp só a partir do GitHub oficial, por HTTPS, e só instala se o SHA-256 bater
 * com a lista publicada na mesma versão. Qualquer falha mantém o motor que já está no aparelho.
 */
object Atualizador {
    private const val BASE = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/"
    private const val LIMITE = 20L * 1024 * 1024

    fun atualizar(contexto: Context) {
        val pasta = File(File(contexto.noBackupFilesDir, YoutubeDL.baseName), YoutubeDL.ytdlpDirName)
        val motor = File(pasta, YoutubeDL.ytdlpBin)
        val lista = ByteArrayOutputStream().also { baixar(BASE + "SHA2-256SUMS", it, 1024 * 1024) }.toString("UTF-8")
        val esperado = hashNaLista(lista, "yt-dlp") ?: throw IOException("Lista de verificação inválida.")
        if (motor.exists() && sha256(motor) == esperado) return
        val novo = File(pasta, "yt-dlp.novo")
        try {
            novo.outputStream().use { baixar(BASE + "yt-dlp", it, LIMITE) }
            if (sha256(novo) != esperado) throw IOException("O arquivo baixado não confere.")
            if (!novo.renameTo(motor)) throw IOException("Não foi possível trocar o motor.")
        } finally {
            novo.delete()
        }
    }

    internal fun hashNaLista(lista: String, nome: String): String? = lista.lineSequence()
        .map { it.trim().split(Regex("\\s+\\*?")) }
        .firstOrNull { it.size == 2 && it[1] == nome && it[0].matches(Regex("[0-9a-fA-F]{64}")) }
        ?.get(0)?.lowercase()

    internal fun enderecoPermitido(url: URL) = url.protocol == "https" &&
        (url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))

    internal fun sha256(arquivo: File): String {
        val resumo = MessageDigest.getInstance("SHA-256")
        arquivo.inputStream().use { copiar(it, LIMITE) { b, n -> resumo.update(b, 0, n) } }
        return resumo.digest().joinToString("") { "%02x".format(it) }
    }

    private fun baixar(endereco: String, saida: OutputStream, limite: Long) {
        var url = URL(endereco)
        repeat(6) {
            if (!enderecoPermitido(url)) throw IOException("Endereço não autorizado: ${url.host}")
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            try {
                when (c.responseCode) {
                    200 -> { c.inputStream.use { copiar(it, limite) { b, n -> saida.write(b, 0, n) } }; return }
                    301, 302, 303, 307, 308 ->
                        url = URL(url, c.getHeaderField("Location") ?: throw IOException("Redirecionamento inválido."))
                    else -> throw IOException("Resposta ${c.responseCode}")
                }
            } finally {
                c.disconnect()
            }
        }
        throw IOException("Redirecionamentos demais.")
    }

    private fun copiar(entrada: InputStream, limite: Long, usar: (ByteArray, Int) -> Unit) {
        val b = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = entrada.read(b)
            if (n < 0) return
            total += n
            if (total > limite) throw IOException("Arquivo grande demais.")
            usar(b, n)
        }
    }
}

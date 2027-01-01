package br.meubaixador

import android.content.Context
import android.webkit.CookieManager
import java.io.File

/**
 * Sessão do Instagram, usada somente para stories. A senha é digitada na página do Instagram;
 * o app guarda apenas os cookies da sessão, na área privada dele e fora de backups.
 */
object Login {
    private const val SITE = "https://www.instagram.com/"

    private fun arquivo(contexto: Context) = File(contexto.noBackupFilesDir, "instagram-sessao-2.txt")
    private fun arquivoNavegador(contexto: Context) = File(contexto.noBackupFilesDir, "instagram-navegador.txt")

    fun existe(contexto: Context) = arquivo(contexto).length() > 0

    /** Copia a sessão para a pasta temporária do download, porque o yt-dlp regrava o arquivo que recebe. */
    fun copiarPara(contexto: Context, pasta: File): File =
        arquivo(contexto).copyTo(File(pasta, "sessao.txt"), overwrite = true)

    /** Guarda a sessão aberta na tela de login. Devolve falso se a pessoa ainda não entrou. */
    fun guardar(contexto: Context, navegador: String): Boolean {
        val texto = paraNetscape(CookieManager.getInstance().getCookie(SITE), System.currentTimeMillis() / 1000)
            ?: return false
        arquivoNavegador(contexto).writeText(navegador)
        arquivo(contexto).writeText(texto)
        File(contexto.noBackupFilesDir, "instagram-sessao.txt").delete() // formato da versão 1.3
        limparNavegador()
        return true
    }

    fun sair(contexto: Context) {
        arquivo(contexto).delete()
        arquivoNavegador(contexto).delete()
        limparNavegador()
    }

    /** Identificação do navegador em que o login foi feito; os downloads usam a mesma. */
    fun navegador(contexto: Context): String? =
        arquivoNavegador(contexto).takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }

    /** O mesmo que a opção "Para computador" do Chrome, que é a versão do site que o yt-dlp conhece. */
    internal fun comoComputador(original: String): String {
        val versao = Regex("Chrome/(\\d+)").find(original)?.groupValues?.get(1) ?: "140"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$versao.0.0.0 Safari/537.36"
    }

    /** Já há sessão completa e a página saiu das etapas de senha, código ou verificação. */
    fun terminou(url: String): Boolean {
        val caminho = android.net.Uri.parse(url).path.orEmpty()
        if (EM_ANDAMENTO.any { caminho.startsWith(it) }) return false
        return paraNetscape(CookieManager.getInstance().getCookie(SITE), 0) != null
    }

    private val EM_ANDAMENTO = listOf("/accounts/login", "/accounts/two_factor", "/accounts/suspended",
        "/accounts/emailsignup", "/challenge", "/checkpoint", "/auth_platform", "/two_factor")

    private fun limparNavegador() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    internal fun paraNetscape(cabecalho: String?, agora: Long): String? {
        val pares = cabecalho.orEmpty().split(";").map { it.trim() }
            .filter { it.indexOf('=') > 0 && it.none { c -> c == '\t' || c == '\n' || c == '\r' } }
            .map { it.substringBefore('=') to it.substringAfter('=') }
        fun tem(nome: String) = pares.any { it.first == nome && it.second.length > 2 }
        if (!tem("sessionid") || !tem("ds_user_id")) return null
        val validade = agora + 365L * 24 * 60 * 60
        return pares.joinToString("", "# Netscape HTTP Cookie File\n") { (nome, valor) ->
            ".instagram.com\tTRUE\t/\tTRUE\t$validade\t$nome\t$valor\n"
        }
    }
}

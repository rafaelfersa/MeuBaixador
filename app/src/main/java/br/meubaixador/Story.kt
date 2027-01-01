package br.meubaixador

/** Link de story do Instagram. [pk] é o número do story; nulo quando o link traz só o perfil. */
data class Story(val usuario: String, val pk: Long?) {
    val url get() = "https://www.instagram.com/stories/$usuario/" + (pk?.let { "$it/" } ?: "")

    companion object {
        /** Valores de "seguintes": só o story do link, ou todos a partir dele. Acima de zero é a quantidade. */
        const val SO_ESTE = 0
        const val TODOS = -1

        private const val ALFABETO = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        private val LINK = Regex(
            "^https://(?:www\\.)?instagram\\.com/stories/([A-Za-z0-9._]+)(?:/(\\d+))?/?(?:[?#].*)?$", RegexOption.IGNORE_CASE)

        fun doLink(url: String): Story? {
            val (usuario, pk) = LINK.find(url)?.destructured ?: return null
            if (pk.isNotEmpty() && pk.toLongOrNull() == null) return null
            return Story(usuario, pk.toLongOrNull())
        }

        fun ehDestaque(url: String) = doLink(url)?.usuario.equals("highlights", ignoreCase = true)

        /** O yt-dlp identifica o story por um código (base 64) do mesmo número que aparece no link. */
        internal fun codigoParaPk(codigo: String): Long? {
            if (codigo.isEmpty() || codigo.length > 11) return null
            return codigo.fold(0L) { total, c ->
                val v = ALFABETO.indexOf(c)
                if (v < 0) return null
                total * 64 + v
            }
        }

        /** Escolhe, em ordem de publicação, o story do link e os seguintes. */
        fun escolher(codigos: List<String>, inicio: Long?, seguintes: Int): List<String> {
            val ordem = codigos.distinct().mapNotNull { c -> codigoParaPk(c)?.let { it to c } }.sortedBy { it.first }
            val depois = ordem.filter { inicio == null || it.first > inicio }
            val este = ordem.filter { it.first == inicio }
            if (seguintes == TODOS) return (este + depois).map { it.second }
            // Sem número no link, o primeiro story publicado faz o papel de "este".
            val quantos = if (inicio == null) seguintes.toLong() + 1 else seguintes.toLong()
            return (este + depois.take(quantos.coerceAtMost(1000).toInt())).map { it.second }
        }
    }
}

/** Um story no ar agora. [codigo] é o id que o yt-dlp imprime; [pk] é o número do link. */
data class ItemStory(
    val codigo: String,
    val pk: Long,
    val quando: Long,
    val ext: String,
    val melhoresAmigos: Boolean,
) {
    val ehFoto get() = ext in FOTOS

    companion object {
        private val FOTOS = setOf("jpg", "jpeg", "png", "webp", "heic")
        private val CODIGO = Regex("[A-Za-z0-9_-]{1,11}")

        /** Linha impressa pelo yt-dlp: story=codigo, horário, extensão e se é Melhores Amigos. */
        fun interpretarLinha(linha: String): ItemStory? {
            if (!linha.startsWith("story=")) return null
            val partes = linha.removePrefix("story=").trim().split('\t')
            if (partes.size < 4) return null
            val codigo = partes[0].trim()
            if (!CODIGO.matches(codigo)) return null
            val pk = Story.codigoParaPk(codigo) ?: return null
            val quando = partes[1].trim().substringBefore('.').toLongOrNull() ?: 0L
            val ext = partes[2].trim().lowercase().let { if (it.isEmpty() || it == "na") "?" else it }
            val melhores = partes[3].trim().equals("melhores", ignoreCase = true)
            return ItemStory(codigo, pk, quando, ext, melhores)
        }
    }
}


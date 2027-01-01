package br.meubaixador

import android.os.Handler
import android.os.Looper

/** Situação do download, compartilhada entre o serviço e a tela. Lida e avisada na thread principal. */
data class Situacao(val ativo: Boolean = false, val progresso: Int = -1, val texto: String = "")

/** Stories de uma pessoa, para a tela de seleção. Nada aqui é baixado sozinho. */
data class ListaStories(
    val usuario: String,
    val pkDoLink: Long?,
    val qualidade: Int,
    val itens: List<ItemStory>,
    val aviso: String,
)

object Estado {
    private val principal = Handler(Looper.getMainLooper())
    var atual = Situacao()
        private set
    var ouvinte: ((Situacao) -> Unit)? = null

    /** Lista ainda não mostrada. A tela de escolha fica em [listaAberta]. */
    var listaPendente: ListaStories? = null
        private set
    var listaAberta: ListaStories? = null
    var aoListar: (() -> Unit)? = null

    fun publicar(s: Situacao) {
        principal.post { atual = s; ouvinte?.invoke(s) }
    }

    fun publicarLista(l: ListaStories) {
        principal.post {
            listaPendente = l
            aoListar?.invoke()
        }
    }

    fun consumirLista(): ListaStories? = listaPendente.also { listaPendente = null }
}

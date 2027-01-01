package br.meubaixador

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Marca quais stories de uma pessoa baixar. Nada é baixado antes da confirmação. */
class EscolherActivity : Activity() {
    private val caixas = mutableListOf<CheckBox>()
    private lateinit var baixar: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lista = Estado.listaAberta
        if (lista == null || lista.itens.isEmpty()) {
            Toast.makeText(this, "A lista de stories não está mais disponível.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        setContentView(R.layout.activity_escolher)
        val soAudio = lista.qualidade == SO_AUDIO
        val nomes = arrayOf("melhor qualidade", "1080p", "720p", "480p", "só áudio")
        findViewById<TextView>(R.id.titulo).text = "Stories de @${lista.usuario}"
        findViewById<TextView>(R.id.subtitulo).text =
            "Marque os que quer baixar. Qualidade: ${nomes.getOrElse(lista.qualidade) { nomes[0] }}." +
                if (soAudio) " Fotos ficam de fora no só áudio." else ""
        val aviso = findViewById<TextView>(R.id.aviso)
        if (lista.aviso.isBlank()) aviso.visibility = View.GONE else aviso.text = lista.aviso
        val guardados = savedInstanceState?.getStringArrayList(MARCADOS)?.toSet()
        val grupo = findViewById<LinearLayout>(R.id.lista)
        lista.itens.forEachIndexed { indice, item ->
            val caixa = CheckBox(this).apply {
                textSize = 16f
                minHeight = (48 * resources.displayMetrics.density).toInt()
                text = rotulo(indice, item, soAudio)
                tag = item.codigo
                isEnabled = !(soAudio && item.ehFoto)
                isChecked = isEnabled && (guardados?.contains(item.codigo) ?: (item.pk == lista.pkDoLink))
                setOnCheckedChangeListener { _, _ -> atualizarBotao() }
            }
            caixas += caixa
            grupo.addView(caixa)
        }
        baixar = findViewById(R.id.baixarSelecao)
        findViewById<Button>(R.id.todos).setOnClickListener {
            caixas.forEach { if (it.isEnabled) it.isChecked = true }
        }
        findViewById<Button>(R.id.limpar).setOnClickListener {
            caixas.forEach { it.isChecked = false }
        }
        baixar.setOnClickListener { confirmar(lista) }
        atualizarBotao()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!::baixar.isInitialized) return
        outState.putStringArrayList(MARCADOS, ArrayList(caixas.filter { it.isChecked }.map { it.tag as String }))
    }

    private fun confirmar(lista: ListaStories) {
        val codigos = caixas.filter { it.isChecked }.map { it.tag as String }
        if (codigos.isEmpty()) {
            Toast.makeText(this, "Marque pelo menos um story.", Toast.LENGTH_LONG).show()
            return
        }
        val i = Intent(this, DownloadService::class.java)
            .putExtra(DownloadService.URL, "https://www.instagram.com/stories/${lista.usuario}/")
            .putExtra(DownloadService.CODIGOS, codigos.joinToString(","))
            .putExtra(DownloadService.QUALIDADE, lista.qualidade)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        finish()
    }

    private fun atualizarBotao() {
        val n = caixas.count { it.isChecked }
        baixar.isEnabled = n > 0
        baixar.text = when (n) {
            0 -> "Baixar selecionados"
            1 -> "Baixar 1 story"
            else -> "Baixar $n stories"
        }
    }

    private fun rotulo(indice: Int, item: ItemStory, soAudio: Boolean): String {
        val hora = if (item.quando > 0) FORMATO.format(Date(item.quando * 1000)) else "sem horário"
        val tipo = if (item.ehFoto) "foto" else "vídeo"
        val extras = buildList {
            if (item.melhoresAmigos) add("Melhores Amigos")
            if (soAudio && item.ehFoto) add("não entra em só áudio")
        }
        return "${indice + 1}. $hora · $tipo" + if (extras.isEmpty()) "" else " · " + extras.joinToString(" · ")
    }

    private companion object {
        const val MARCADOS = "marcados"
        const val SO_AUDIO = 4
        val FORMATO = SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"))
    }
}

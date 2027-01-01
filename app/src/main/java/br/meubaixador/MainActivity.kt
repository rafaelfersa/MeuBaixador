package br.meubaixador

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var link: EditText
    private var aguardandoLogin = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        link = findViewById(R.id.link)
        link.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { atualizarAcao() }
        })
        findViewById<Button>(R.id.colar).setOnClickListener {
            val area = getSystemService(ClipboardManager::class.java)
            val texto = area.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)
            usarTexto(texto?.toString())
        }
        findViewById<Button>(R.id.baixar).setOnClickListener { baixar() }
        findViewById<Button>(R.id.sairInsta).setOnClickListener {
            Login.sair(this)
            atualizarSair()
            aviso("Pronto. O app não está mais conectado ao Instagram.")
        }
        findViewById<Button>(R.id.cancelar).setOnClickListener {
            startService(Intent(this, DownloadService::class.java).setAction(DownloadService.CANCELAR))
        }
        if (savedInstanceState == null) receber(intent)
        atualizarAcao()
        pedirPermissao()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receber(intent)
    }

    override fun onStart() {
        super.onStart()
        Estado.ouvinte = ::mostrar
        mostrar(Estado.atual)
        Estado.aoListar = ::abrirLista
        if (Estado.listaPendente != null) abrirLista()
        atualizarSair()
    }

    private fun atualizarSair() {
        findViewById<Button>(R.id.sairInsta).visibility = if (Login.existe(this)) View.VISIBLE else View.GONE
    }

    private fun atualizarAcao() {
        val story = acharLink(link.text.toString())?.let { Story.doLink(it) } != null
        findViewById<Button>(R.id.baixar).text = if (story) "Ver stories" else "Baixar"
    }

    @Deprecated("Activity simples, sem androidx")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != PEDIR_LOGIN) return
        aguardandoLogin = false
        if (resultCode == RESULT_OK) baixar()
    }

    override fun onStop() {
        Estado.ouvinte = null
        Estado.aoListar = null
        super.onStop()
    }

    private fun receber(i: Intent) {
        if (i.action != Intent.ACTION_SEND) return
        usarTexto(i.getStringExtra(Intent.EXTRA_TEXT))
    }

    private fun usarTexto(texto: String?) {
        val url = acharLink(texto)
        if (url == null) aviso("Nenhum link https:// encontrado.") else link.setText(url)
    }

    private fun acharLink(texto: String?) =
        texto?.let { Regex("https://\\S+", RegexOption.IGNORE_CASE).find(it)?.value }

    private fun baixar() {
        val url = acharLink(link.text.toString())
        if (url == null) { aviso("Cole um link que comece com https://"); return }
        if (!podeGravar()) { pedirPermissao(); return }
        val story = Story.doLink(url) != null
        if (story) {
            if (Story.ehDestaque(url)) { aviso("Destaques ainda não são compatíveis. Use o link de um story."); return }
            if (!Login.existe(this)) {
                aguardandoLogin = true
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(this, LoginActivity::class.java), PEDIR_LOGIN)
                return
            }
        }
        val i = Intent(this, DownloadService::class.java)
            .putExtra(DownloadService.URL, url)
            .putExtra(DownloadService.QUALIDADE, findViewById<Spinner>(R.id.qualidade).selectedItemPosition)
        if (story) i.action = DownloadService.LISTAR
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun abrirLista() {
        val pendente = Estado.consumirLista() ?: return
        Estado.listaAberta = pendente
        startActivity(Intent(this, EscolherActivity::class.java))
    }

    private fun mostrar(s: Situacao) {
        findViewById<Button>(R.id.baixar).isEnabled = !s.ativo
        val visivel = if (s.ativo) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.cancelar).visibility = visivel
        findViewById<ProgressBar>(R.id.progresso).apply {
            visibility = visivel
            isIndeterminate = s.progresso < 0
            if (s.progresso >= 0) progress = s.progresso
        }
        findViewById<TextView>(R.id.status).text = s.texto
    }

    private fun podeGravar() = Build.VERSION.SDK_INT >= 29 ||
        checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    private fun pedirPermissao() {
        val p = when {
            Build.VERSION.SDK_INT >= 33 -> Manifest.permission.POST_NOTIFICATIONS
            Build.VERSION.SDK_INT < 29 -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            else -> return
        }
        if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(p), 1)
    }

    private fun aviso(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private companion object { const val PEDIR_LOGIN = 2 }
}

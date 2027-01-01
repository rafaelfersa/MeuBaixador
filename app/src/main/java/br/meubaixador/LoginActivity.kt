package br.meubaixador

import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.Toast

/** Mostra a página oficial de login do Instagram e fecha sozinha quando a pessoa entra. */
class LoginActivity : Activity() {
    private lateinit var web: WebView
    private var concluindo = false

    @SuppressLint("SetJavaScriptEnabled") // a página de login do Instagram não funciona sem JavaScript
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Impede captura de tela enquanto a senha é digitada.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_login)
        web = findViewById(R.id.pagina)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            userAgentString = Login.comoComputador(userAgentString.orEmpty())
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.isForMainFrame && !paginaPermitida(request.url)

            override fun onPageFinished(view: WebView, url: String) { conferir(url) }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { conferir(url) }
        }
        findViewById<Button>(R.id.concluir).setOnClickListener { concluir() }
        web.loadUrl("https://www.instagram.com/accounts/login/")
    }

    /** Quando o login termina, espera o Instagram gravar o resto da sessão antes de guardá-la. */
    private fun conferir(url: String) {
        if (concluindo || !Login.terminou(url)) return
        concluindo = true
        Toast.makeText(this, "Login feito. Concluindo…", Toast.LENGTH_SHORT).show()
        web.postDelayed({ concluir() }, 4000)
    }

    private fun concluir() {
        if (isFinishing || isDestroyed) return
        if (Login.guardar(this, web.settings.userAgentString)) {
            WebStorage.getInstance().deleteAllData()
            setResult(RESULT_OK)
            finish()
        } else {
            concluindo = false
            Toast.makeText(this, "O login ainda não foi concluído.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    companion object {
        internal fun paginaPermitida(uri: Uri): Boolean {
            val host = uri.host?.lowercase() ?: return false
            return uri.scheme == "https" &&
                listOf("instagram.com", "facebook.com").any { host == it || host.endsWith(".$it") }
        }
    }
}

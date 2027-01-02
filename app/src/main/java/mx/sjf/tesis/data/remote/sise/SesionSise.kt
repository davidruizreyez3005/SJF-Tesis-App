package mx.sjf.tesis.data.remote.sise

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mx.sjf.tesis.core.NetLog
import mx.sjf.tesis.data.model.DocumentoSise
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Sesión con el Buscador de Sentencias del Poder Judicial de la Federación.
 *
 * El servicio solo atiende a su propia página, que abre una sesión de
 * visitante por sí misma. Las credenciales con que lo hace son del sitio y no
 * se copian aquí: la app carga la página oficial en un WebView y hace las
 * consultas desde ella, con la misma sesión de visitante que tendría un
 * navegador. La app nunca lee ni guarda esa sesión.
 */
class SesionSise(private val app: Application) : TransporteSise {

    private class Respuesta(val estado: Int, val texto: String)

    private val _vista = MutableStateFlow<WebView?>(null)
    override val vista = _vista.asStateFlow()

    private val contexto = MutableContextWrapper(app)
    private val pendientes = ConcurrentHashMap<String, CompletableDeferred<Respuesta>>()

    /** Una sola carga (o recarga) de la página a la vez. */
    private val preparacion = Mutex()
    /** Cambia con cada recarga, para no renovar dos veces la misma sesión. */
    private var generacion = 0
    private var lista = false
    private var errorDeCarga: String? = null

    /** Un documento a la vez: la página solo muestra un expediente. */
    private val turno = Mutex()
    @Volatile private var captura: Pair<String, CompletableDeferred<String>>? = null

    /** Lo que la página puede entregar a la app. Cada respuesta debe traer el id, al azar, de una petición viva. */
    private inner class Puente {
        @JavascriptInterface
        fun respuesta(id: String, estado: Int, texto: String) {
            pendientes.remove(id)?.complete(Respuesta(estado, texto))
        }

        @JavascriptInterface
        fun documento(id: String, texto: String) {
            captura?.takeIf { it.first == id }?.second?.complete(texto)
        }
    }

    /** La vista necesita el contexto de la actividad mientras está en pantalla (p. ej. para abrir listas). */
    fun usarContexto(c: Context?) { contexto.baseContext = c ?: app }

    // ── Página ──

    @SuppressLint("SetJavaScriptEnabled")
    private fun crear(): WebView = WebView(contexto).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setGeolocationEnabled(false)
            setSupportMultipleWindows(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        addJavascriptInterface(Puente(), PUENTE)
        webViewClient = Cliente()
        webChromeClient = object : WebChromeClient() {
            // Las ventanas nuevas no se abren: la dirección de la sentencia llega por el gancho.
            override fun onCreateWindow(v: WebView, d: Boolean, g: Boolean, m: Message): Boolean = false
        }
    }

    private inner class Cliente : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            request.isForMainFrame && !(request.url.scheme == "https" && request.url.host == ANFITRION)

        /** No se cargan las estadísticas de uso: no hacen falta para consultar. */
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val host = request.url.host.orEmpty()
            return if (ESTADISTICAS.any { host == it || host.endsWith(".$it") })
                WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            else null
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { errorDeCarga = null }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) fallar("${error.description}", "No hay conexión con el buscador de sentencias")
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, r: WebResourceResponse) {
            if (request.isForMainFrame) fallar("HTTP ${r.statusCode}", "El sitio de sentencias no está disponible (${r.statusCode})")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            NetLog.log("SISE: el sistema cerró la página")
            descartar("Se interrumpió la consulta")
            return true
        }

        private fun fallar(detalle: String, mensaje: String) {
            NetLog.log("SISE página ✗ $detalle")
            errorDeCarga = mensaje
        }
    }

    private suspend fun evaluar(js: String): String {
        val v = _vista.value ?: return "null"
        val r = CompletableDeferred<String>()
        v.evaluateJavascript(js) { r.complete(it ?: "null") }
        return withTimeoutOrNull(10_000) { r.await() } ?: "null"
    }

    /** Espera a que la página abra su sesión de visitante. */
    private suspend fun esperarSesion() {
        val inicio = System.currentTimeMillis()
        while (System.currentTimeMillis() - inicio < ESPERA_SESION) {
            errorDeCarga?.let { throw SiseException(0, it) }
            if (_vista.value == null) throw SiseException(0, "Se interrumpió la consulta")
            if (evaluar(HAY_SESION) == "true") {
                NetLog.log("SISE: sesión de visitante lista · ${System.currentTimeMillis() - inicio} ms")
                return
            }
            delay(250)
        }
        NetLog.log("SISE: la página no abrió sesión en ${ESPERA_SESION / 1000} s")
        throw SiseException(0, "El buscador de sentencias no respondió. Inténtalo de nuevo.")
    }

    private suspend fun preparar() = preparacion.withLock {
        if (lista && _vista.value != null) return@withLock
        NetLog.log("SISE: abriendo $PAGINA")
        errorDeCarga = null
        val v = _vista.value ?: runCatching { crear() }.getOrElse {
            NetLog.log("SISE: WebView ✗ ${it.message}")
            throw SiseException(0, "Este teléfono no tiene disponible Android System WebView, que se necesita para consultar sentencias")
        }.also { _vista.value = it }
        v.loadUrl(PAGINA)
        esperarSesion()
        generacion++
        lista = true
    }

    /** La sesión caducó: se descarta y la página abre otra. */
    private suspend fun renovar(vieja: Int) = preparacion.withLock {
        if (generacion != vieja || _vista.value == null) return@withLock
        NetLog.log("SISE: la sesión caducó, se renueva")
        lista = false
        errorDeCarga = null
        evaluar("localStorage.removeItem('credentialUser')")
        // Al recargar se pierden las respuestas en camino: se vuelven a pedir.
        soltar(Respuesta(401, ""))
        _vista.value?.reload()
        esperarSesion()
        generacion++
        lista = true
    }

    private fun soltar(r: Respuesta) {
        pendientes.keys.toList().forEach { pendientes.remove(it)?.complete(r) }
    }

    private fun descartar(motivo: String) {
        lista = false
        soltar(Respuesta(0, motivo))
        captura?.second?.completeExceptionally(SiseException(0, motivo))
        _vista.value?.let { v ->
            _vista.value = null
            (v.parent as? ViewGroup)?.removeView(v)
            v.destroy()
        }
    }

    // ── Consultas ──

    private suspend fun enviar(metodo: String, ruta: String, cuerpo: String?): Respuesta {
        val id = UUID.randomUUID().toString()
        val espera = CompletableDeferred<Respuesta>()
        pendientes[id] = espera
        try {
            val v = _vista.value ?: return Respuesta(0, "sin página")
            v.evaluateJavascript(
                PETICION + listOf(id, metodo, ruta, cuerpo.orEmpty()).joinToString(",", "(", ")") { JSONObject.quote(it) }, null
            )
            return withTimeoutOrNull(ESPERA_RESPUESTA + 5_000) { espera.await() } ?: Respuesta(0, "sin respuesta")
        } finally {
            pendientes.remove(id)
        }
    }

    override suspend fun pedir(metodo: String, ruta: String, cuerpo: String?): String = withContext(Dispatchers.Main) {
        preparar()
        val inicio = System.currentTimeMillis()
        val vieja = generacion
        var r = enviar(metodo, ruta, cuerpo)
        if (r.estado == 401 || r.estado == 403) {
            renovar(vieja)
            r = enviar(metodo, ruta, cuerpo)
        }
        val ms = System.currentTimeMillis() - inicio
        if (r.estado in 200..299) {
            NetLog.log("SISE $metodo $ruta ✓ ${r.estado} · ${r.texto.length / 1024} KB · $ms ms")
            return@withContext r.texto
        }
        NetLog.log("SISE $metodo $ruta ✗ ${r.estado} · $ms ms · ${r.texto.take(200)}")
        throw SiseException(
            r.estado,
            when (r.estado) {
                0 -> "No hay respuesta del buscador de sentencias. Revisa tu conexión."
                401, 403 -> "El buscador de sentencias rechazó la consulta (${r.estado})"
                else -> "El buscador de sentencias respondió con un error (${r.estado})"
            }
        )
    }

    // ── Versión pública ──

    override suspend fun documento(
        neun: Long, sintesisOrden: Long, numeroOrden: Long, posicion: Int?, alNecesitarAyuda: () -> Unit
    ): DocumentoSise =
        turno.withLock {
            withContext(Dispatchers.Main) {
                preparar()
                val id = UUID.randomUUID().toString()
                val espera = CompletableDeferred<String>()
                captura = id to espera
                try {
                    NetLog.log("SISE: versión pública de $neun, renglón ${posicion?.plus(1) ?: "por elegir"}")
                    val fila = posicion?.rem(SiseApi.POR_PAGINA) ?: -1
                    val pagina = (posicion ?: 0) / SiseApi.POR_PAGINA + 1
                    evaluar("$ABRIR(${JSONObject.quote(id)},$neun,$sintesisOrden,$numeroOrden,$fila,$pagina)")
                    val sola = if (posicion == null) null else withTimeoutOrNull(ESPERA_DOCUMENTO) { espera.await() }
                    if (sola == null) {
                        NetLog.log("SISE: se muestra la página para elegir la sentencia")
                        alNecesitarAyuda()
                    }
                    SiseJson.documento(sola ?: espera.await())
                } finally {
                    captura = null
                    _vista.value?.evaluateJavascript("window.__sjfPedido='';location.hash='#/BusqExpediente'", null)
                }
            }
        }

    override fun cerrar() = descartar("Se cerró el buscador")

    companion object {
        private const val ANFITRION = "ejusticia.cjf.gob.mx"
        private const val PAGINA = "https://$ANFITRION/BuscadorSISE/#/BusqExpediente"
        private const val PUENTE = "SjfPuente"
        private const val ESPERA_SESION = 45_000L
        private const val ESPERA_RESPUESTA = 45_000L
        private const val ESPERA_DOCUMENTO = 30_000L
        private val ESTADISTICAS = listOf("google-analytics.com", "googletagmanager.com", "doubleclick.net", "clarity.ms")

        private const val HAY_SESION =
            "(function(){try{return !!JSON.parse(localStorage.getItem('credentialUser')||'{}').token}catch(e){return false}})()"

        /** Hace la consulta desde la página, con su sesión, y entrega la respuesta a la app. */
        private const val PETICION = """(function(id,metodo,ruta,cuerpo){
  var fin=function(estado,texto){$PUENTE.respuesta(id,estado,texto||'')};
  var sesion=null;
  try{sesion=JSON.parse(localStorage.getItem('credentialUser')||'{}').token}catch(e){}
  if(!sesion){fin(401,'');return}
  var corte=new AbortController();
  var reloj=setTimeout(function(){corte.abort()},$ESPERA_RESPUESTA);
  fetch('https://apisise.cjf.gob.mx/'+ruta,{
    method:metodo,
    headers:{'Authorization':'Bearer '+sesion,'Content-Type':'application/json; charset=utf-8','Accept':'application/json,text/plain'},
    body:cuerpo||undefined,
    signal:corte.signal
  }).then(function(r){return r.text().then(function(t){fin(r.status,t)})})
    .catch(function(e){fin(0,String(e))})
    .then(function(){clearTimeout(reloj)});
})"""

        /**
         * Abre el expediente en la página, va a «Listado de Resoluciones» y
         * toca el botón de la sentencia pedida (fila -1: lo toca el usuario).
         * El gancho entrega a la app la respuesta que recibe la página, pero
         * solo si el sitio pidió justo esa sentencia: con una equivocada se
         * guardaría el documento de otra resolución con el nombre de esta.
         * El listado del sitio solo enseña su primera página; para una
         * resolución de más adelante se le pide la página que la contiene.
         */
        private const val ABRIR = """(function(id,neun,sintesis,numero,fila,pagina){
  window.__sjfPedido=id;
  window.__sjfEsperada=[neun,sintesis,numero].join('/');
  window.__sjfAbierta='';
  window.__sjfPagina=pagina;
  var entregar=function(t){if(window.__sjfPedido)$PUENTE.documento(window.__sjfPedido,t)};
  if(!window.__sjfGancho){
    window.__sjfGancho=true;
    var entregarDocumento=function(t){
      if(window.__sjfAbierta===window.__sjfEsperada)entregar(t);
      else entregar(JSON.stringify({success:false,message:'El sitio abrió otra resolución del expediente. No se guardó nada.'}));
    };
    var abrir=XMLHttpRequest.prototype.open,enviar=XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.send=function(cuerpo){
      try{
        if(window.__sjfPedido&&/Login\/Safe\/System/.test(this.__sjfUrl)){
          var d=JSON.parse(cuerpo);
          window.__sjfAbierta=[d.Neun,d.SintesisOrden,d.NumeroOrden].join('/');
        }else if(window.__sjfPedido&&window.__sjfPagina>1&&/lista-resoluciones/.test(this.__sjfUrl)){
          var l=JSON.parse(cuerpo);
          l.paginate.page=window.__sjfPagina;
          cuerpo=JSON.stringify(l);
        }
      }catch(e){}
      return enviar.call(this,cuerpo);
    };
    XMLHttpRequest.prototype.open=function(metodo,url){
      var u=this.__sjfUrl=String(url);
      if(u.indexOf('wsSentenceFinder/api/Sentencia')>=0){
        this.addEventListener('load',function(){
          try{entregarDocumento(typeof this.response==='string'?this.response:JSON.stringify(this.response))}catch(e){}
        });
      }else if(u.indexOf('Login/Safe/System')>=0){
        this.addEventListener('load',function(){
          if(this.status>=400)entregar(JSON.stringify({success:false,message:'El sitio no permitió abrir la sentencia ('+this.status+')'}));
        });
      }
      return abrir.apply(this,arguments);
    };
    window.open=function(u){
      if(/[?&]arch=/.test(String(u)))entregarDocumento(JSON.stringify({success:true,data:{sURLVesionPublica:String(u)}}));
      return null;
    };
  }
  try{localStorage.setItem('IdFlujo','1')}catch(e){}
  location.hash='#/BusqExpediente';
  setTimeout(function(){location.hash='#/Detalle/'+neun},400);
  var inicio=Date.now();
  var reloj=setInterval(function(){
    if(window.__sjfPedido!==id||Date.now()-inicio>28000){clearInterval(reloj);return}
    if(Date.now()-inicio<800)return;
    var pestana=Array.prototype.find.call(document.querySelectorAll('[role=tab]'),function(e){return /Listado de Resoluciones/i.test(e.textContent)});
    if(pestana&&pestana.getAttribute('aria-selected')!=='true'){pestana.click();return}
    if(fila<0){if(pestana)clearInterval(reloj);return}
    // Por renglón y no por botón: los renglones sin archivo no tienen botón.
    var renglon=document.querySelectorAll('shared-listado-resoluciones tr.mat-row')[fila];
    var boton=renglon&&renglon.querySelector('lib-boton-sentencia-vp button');
    if(boton){clearInterval(reloj);boton.click()}
  },400);
})"""
    }
}

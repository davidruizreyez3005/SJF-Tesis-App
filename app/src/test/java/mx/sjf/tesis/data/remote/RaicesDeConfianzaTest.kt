package mx.sjf.tesis.data.remote

import java.io.File
import java.security.MessageDigest
import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La SCJN cambió su certificado el 10/12/2026 a la jerarquía DigiCert G5, cuya
 * raíz falta en muchos teléfonos. Estas pruebas comprueban que las raíces que
 * se agregan en network_security_config son las oficiales y que bastan para
 * validar la cadena real que envía sjf2.scjn.gob.mx.
 */
class RaicesDeConfianzaTest {

    private val res = File("src/main/res")
    private val fabrica = CertificateFactory.getInstance("X.509")

    private fun cert(f: File) = f.inputStream().use { fabrica.generateCertificate(it) as X509Certificate }
    private fun recurso(nombre: String) =
        cert(File(javaClass.classLoader!!.getResource("tls/$nombre")!!.toURI()))

    private fun huella(c: X509Certificate) =
        MessageDigest.getInstance("SHA-256").digest(c.encoded).joinToString("") { "%02x".format(it) }

    @Test
    fun lasRaicesSonLasOficialesDeDigiCert() {
        val rsa = cert(File(res, "raw/digicert_tls_rsa4096_root_g5.pem"))
        val ecc = cert(File(res, "raw/digicert_tls_ecc_p384_root_g5.pem"))
        assertEquals("371a00dc0533b3721a7eeb40e8419e70799d2b0a0f2c1d80693165f7cec4ad75", huella(rsa))
        assertEquals("018e13f0772532cf809bd1b17281867283fc48c6e13be9c69812854a490c1b05", huella(ecc))
        rsa.verify(rsa.publicKey) // autofirmadas: son raíces
        ecc.verify(ecc.publicKey)
    }

    @Test
    fun laConfiguracionLasUsaSoloParaLaScjn() {
        val xml = File(res, "xml/network_security_config.xml").readText()
        assertTrue(xml.contains("<domain includeSubdomains=\"true\">scjn.gob.mx</domain>"))
        assertTrue(xml.contains("<certificates src=\"system\" />"))
        assertTrue(xml.contains("@raw/digicert_tls_rsa4096_root_g5"))
        assertTrue(xml.contains("@raw/digicert_tls_ecc_p384_root_g5"))
        assertTrue("no debe tocar la confianza del resto de dominios", !xml.contains("<base-config"))
        val manifiesto = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifiesto.contains("android:networkSecurityConfig=\"@xml/network_security_config\""))
    }

    @Test
    fun laCadenaRealDeLaScjnValidaConLaRaizIncluida() {
        val hoja = recurso("scjn_hoja_2026.pem")
        val intermedia = recurso("digicert_g5_intermedia.pem")
        val raiz = cert(File(res, "raw/digicert_tls_rsa4096_root_g5.pem"))
        assertTrue(hoja.subjectX500Principal.name.contains("CN=*.scjn.gob.mx"))

        val parametros = PKIXParameters(setOf(TrustAnchor(raiz, null))).apply {
            isRevocationEnabled = false
            date = Date(1_798_761_600_000) // 1/1/2027, dentro de la vigencia de la hoja
        }
        CertPathValidator.getInstance("PKIX")
            .validate(fabrica.generateCertPath(listOf(hoja, intermedia)), parametros)
    }
}

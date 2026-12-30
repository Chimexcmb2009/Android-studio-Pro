package com.example.signing

import android.content.Context
import android.net.Uri
import com.android.apksig.ApkSigner
import com.example.models.SigningKeyInfo
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Security
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ApkKeyManager(private val context: Context) {
    private val keystoresDir = File(context.filesDir, "keystores").apply { mkdirs() }
    private val debugKeyFile = File(keystoresDir, "apkstudio_debug.p12")
    private val debugPass = "android"
    private val debugAlias = "androiddebugkey"

    init {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    fun getOrCreateDebugSigner(): Pair<ApkSigner.SignerConfig, SigningKeyInfo> {
        if (!debugKeyFile.exists()) {
            generatePkcs12Keystore(
                outFile = debugKeyFile,
                alias = debugAlias,
                storePassword = debugPass,
                commonName = "APK Studio Pro Debug",
                orgName = "APK Studio Pro"
            )
        }
        return loadSignerConfig(debugKeyFile, debugPass, debugAlias, debugPass, isBuiltIn = true)
    }

    fun generateReleaseSigner(
        alias: String,
        password: String,
        commonName: String
    ): Pair<ApkSigner.SignerConfig, SigningKeyInfo> {
        val safeAlias = alias.trim().ifBlank { "release_key" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val safePass = if (password.length >= 6) password else "apkstudio123"
        val outFile = File(keystoresDir, "${safeAlias}_${System.currentTimeMillis()}.p12")
        generatePkcs12Keystore(
            outFile = outFile,
            alias = safeAlias,
            storePassword = safePass,
            commonName = commonName.ifBlank { "APK Studio Pro Release" },
            orgName = "User Keystore"
        )
        return loadSignerConfig(outFile, safePass, safeAlias, safePass, isBuiltIn = false)
    }

    fun importKeystoreFromUri(uri: Uri, originalName: String): File {
        val safeName = originalName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "user_key.p12" }
        val outFile = File(keystoresDir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: error("Cannot read selected keystore file")
        return outFile
    }

    fun loadSignerConfig(
        keystoreFile: File,
        storePassword: String,
        alias: String,
        keyPassword: String,
        isBuiltIn: Boolean = false
    ): Pair<ApkSigner.SignerConfig, SigningKeyInfo> {
        val types = listOf("PKCS12", "JKS", KeyStore.getDefaultType()).distinct()
        var lastError: Throwable? = null
        for (ksType in types) {
            try {
                val ks = KeyStore.getInstance(ksType)
                FileInputStream(keystoreFile).use { fis ->
                    ks.load(fis, storePassword.toCharArray())
                }
                val resolvedAlias = alias.ifBlank {
                    ks.aliases().toList().firstOrNull() ?: error("No key alias found in keystore")
                }
                val keyPass = if (keyPassword.isNotBlank()) keyPassword else storePassword
                val privateKey = ks.getKey(resolvedAlias, keyPass.toCharArray()) as? PrivateKey
                    ?: error("Alias '$resolvedAlias' does not contain a valid private key")
                val cert = ks.getCertificate(resolvedAlias) as? X509Certificate
                    ?: error("Alias '$resolvedAlias' does not contain an X.509 certificate")

                val signerConfig = ApkSigner.SignerConfig.Builder(
                    resolvedAlias,
                    privateKey,
                    listOf(cert)
                ).build()

                val info = certToInfo(resolvedAlias, keystoreFile.absolutePath, cert, isBuiltIn)
                return signerConfig to info
            } catch (t: Throwable) {
                lastError = t
            }
        }
        error("Failed to open keystore: ${lastError?.message ?: "Invalid format or password"}")
    }

    private fun generatePkcs12Keystore(
        outFile: File,
        alias: String,
        storePassword: String,
        commonName: String,
        orgName: String
    ) {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val pair = kpg.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 60_000L * 60L)
        val notAfter = Date(now + 1000L * 60L * 60L * 24L * 365L * 10L) // 10 years
        val serial = BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE)
        val subject = X500Name("CN=$commonName, O=$orgName, C=US")

        val builder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            pair.public
        )
        val contentSigner = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .build(pair.private)
        val certHolder = builder.build(contentSigner)
        val cert = JcaX509CertificateConverter()
            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .getCertificate(certHolder)

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry(alias, pair.private, storePassword.toCharArray(), arrayOf(cert))
        FileOutputStream(outFile).use { fos ->
            ks.store(fos, storePassword.toCharArray())
        }
    }

    private fun certToInfo(
        alias: String,
        path: String,
        cert: X509Certificate,
        isBuiltIn: Boolean
    ): SigningKeyInfo {
        val sha256 = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .joinToString(":") { "%02X".format(it) }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return SigningKeyInfo(
            alias = alias,
            keystorePath = path,
            subject = cert.subjectX500Principal.name,
            sha256Fingerprint = sha256,
            validUntil = fmt.format(cert.notAfter),
            algorithm = cert.sigAlgName,
            isBuiltInDebug = isBuiltIn
        )
    }

    fun listSavedKeystores(): List<File> =
        keystoresDir.listFiles().orEmpty()
            .filter { it.isFile && (it.extension.equals("p12", true) || it.extension.equals("jks", true) || it.extension.equals("keystore", true)) }
            .sortedByDescending { it.lastModified() }
}

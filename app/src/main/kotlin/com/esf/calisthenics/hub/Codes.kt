package com.esf.calisthenics.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.arena.SealKey
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** This phone's key, made once and kept in Android's key store: the private half can't be read, not even by the app. */
class PhoneKey : SealKey {
    private var made: Pair<PrivateKey, String>? = null
    private val entry: Pair<PrivateKey, String> get() = synchronized(this) { made ?: read().also { made = it } }

    private fun read(): Pair<PrivateKey, String> {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        if (!store.containsAlias(NAME)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply {
            initialize(
                KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_SIGN).setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256).build(),
            )
        }.generateKeyPair()
        return store.getKey(NAME, null) as PrivateKey to encode(store.getCertificate(NAME).publicKey.encoded)
    }

    /** For "Delete my data": others recognise this phone by its key, so it goes too. The next athlete gets a new one. */
    fun forget() = synchronized(this) {
        made = null
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(NAME) }
        Unit
    }

    override val public: String get() = entry.second
    override fun sign(text: String): String = encode(Signature.getInstance(HOW).run { initSign(entry.first); update(text.toByteArray()); sign() })
    override fun verify(public: String, text: String, signature: String): Boolean = runCatching {
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(public)))
        Signature.getInstance(HOW).run { initVerify(key); update(text.toByteArray()); verify(decode(signature)) }
    }.getOrDefault(false)

    private fun encode(b: ByteArray) = Base64.encodeToString(b, FLAGS)
    private fun decode(s: String) = Base64.decode(s, FLAGS)

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val NAME = "esf-passport"
        const val HOW = "SHA256withECDSA"
        const val FLAGS = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
    }
}

/** [code] as a QR code, always dark on white, because many cameras can't read it the other way round. */
@Composable
internal fun QrPicture(code: String, spoken: String, modifier: Modifier = Modifier) {
    val squares = remember(code) { Encoder.encode(code, ErrorCorrectionLevel.L).matrix }
    Canvas(modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).semantics { contentDescription = spoken }) {
        val n = squares.width
        // The white border of 4 squares belongs to the code. Whole pixels, or thin light lines run between the squares.
        val px = kotlin.math.floor(size.width / (n + 8)).coerceAtLeast(1f)
        val from = kotlin.math.floor((size.width - px * n) / 2)
        for (y in 0 until n) {
            var x = 0
            while (x < n) {
                if (squares.get(x, y).toInt() == 0) { x++; continue }
                val start = x
                while (x < n && squares.get(x, y).toInt() == 1) x++
                drawRect(Color.Black, Offset(from + start * px, from + y * px), Size((x - start) * px, px))
            }
        }
    }
}

/** A signed code to be shown to another phone, or sent as text. [make] runs away from the thread that draws. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.CodeToShow(key: Any?, spoken: String, message: String, make: () -> String?) {
    val context = LocalContext.current
    var copied by remember(key) { mutableStateOf(false) }
    val made by produceState<Result<String?>?>(null, key) { value = withContext(Dispatchers.Default) { runCatching(make) } }
    val code = made?.getOrNull()
    if (code == null) {
        Text(if (made == null) "Making the code…" else "This phone can't make a signed code.", color = EsfColors.TextMuted)
        return
    }
    QrPicture(code, spoken, Modifier.align(Alignment.CenterHorizontally).widthIn(max = shareOfHeight(0.7f, 220.dp, 520.dp)).fillMaxWidth())
    Text("Scan it with the ESF app on the other phone. Turn the brightness up if it is slow.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { sendText(context, "$message\n$code") }, Modifier.heightIn(min = 48.dp)) { Text("Send as a message", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = { context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("ESF code", code)); copied = true }, Modifier.heightIn(min = 48.dp)) { Text(if (copied) "Copied" else "Copy the code") }
    }
}

internal fun sendText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

internal fun copiedText(context: Context): String =
    context.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()

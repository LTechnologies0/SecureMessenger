package ltechnologies.onionphone.securemessenger.protocol.signal

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import org.whispersystems.signalservice.api.push.TrustStore

@Singleton
class SignalAndroidTrustStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : TrustStore {
    override fun getKeyStoreInputStream(): InputStream =
        context.resources.openRawResource(R.raw.whisper)

    /**
     * Signal trust store keystore password — mirrors upstream Signal-Android exactly.
     * The keystore (`R.raw.whisper`) bundles trusted CAs, not user secrets.
     * Hardcoding is required for compatibility with Signal's trust store format;
     * deriving a per-install password would require re-encrypting the keystore.
     * See: https://github.com/signalapp/Signal-Android
     */
    @Suppress("HardcodedSecret")
    override fun getKeyStorePassword(): String = "whisper"
}

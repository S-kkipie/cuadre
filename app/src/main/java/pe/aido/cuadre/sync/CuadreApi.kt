package pe.aido.cuadre.sync

import pe.aido.cuadre.BuildConfig
import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal client for cuadre-backend (`/api/v1`). Blocking: call from Dispatchers.IO or a worker. */
class CuadreApi(private val baseUrl: String = BuildConfig.CUADRE_API_URL) {

    val configured: Boolean get() = baseUrl.isNotBlank()

    sealed class Result<out T> {
        data class Ok<T>(val value: T) : Result<T>()
        /** The server answered and said no (bad code, revoked device, wrong password…). Don't retry. */
        data class Rejected(val status: Int, val body: String = "") : Result<Nothing>()
        /** No connection or a 5xx. Retry later. */
        data class Failed(val reason: String) : Result<Nothing>()
    }

    fun pair(code: String, deviceName: String): Result<SyncCodec.Paired> =
        call("POST", "/devices/pair", null, SyncCodec.pairBody(code, deviceName)) { SyncCodec.parsePaired(it) }

    fun registerPush(token: String, fcmToken: String): Result<Unit> =
        call("PUT", "/devices/me/push", token, SyncCodec.pushBody(fcmToken)) { }

    fun upload(token: String, payment: ConfirmedPayment): Result<Unit> =
        call("POST", "/payments", token, SyncCodec.uploadBody(payment)) { }

    /** The store's payments posted after [since] (epoch ms), newest first. */
    fun storePayments(token: String, since: Long, limit: Int = 500): Result<List<ConfirmedPayment>> =
        call("GET", "/payments?since=$since&limit=$limit", token, "") { SyncCodec.parseStorePayments(it) }

    /** Which build the website serves; phones installed from the web use it to offer updates. */
    fun latestApp(): Result<SyncCodec.LatestApp> =
        call("GET", "/app/latest", null, "") { SyncCodec.parseLatestApp(it) }

    // --- Account (Better Auth). The session token travels as a bearer, never as a cookie. ---

    fun signInEmail(email: String, password: String): Result<SyncCodec.Session> =
        call("POST", "/auth/sign-in/email", null, SyncCodec.signInBody(email, password)) { SyncCodec.parseSession(it) }

    fun signUpEmail(name: String, email: String, password: String): Result<SyncCodec.Session> =
        call("POST", "/auth/sign-up/email", null, SyncCodec.signUpBody(name, email, password)) { SyncCodec.parseSession(it) }

    /** Google ID token from Credential Manager; the server checks it against Google's keys. */
    fun signInGoogle(idToken: String): Result<SyncCodec.Session> =
        call("POST", "/auth/sign-in/social", null, SyncCodec.googleBody(idToken)) { SyncCodec.parseSession(it) }

    fun signOut(session: String): Result<Unit> = call("POST", "/auth/sign-out", session, "{}") { }

    /** Emails a reset link. The link opens the web page, where the new password is set. */
    fun requestPasswordReset(email: String): Result<Unit> =
        call("POST", "/auth/request-password-reset", null, SyncCodec.resetBody(email, baseUrl.trimEnd('/') + "/auth/reset-password")) { }

    /** Deletes the signed-in account; stores, phones and shared payments go with it (server cascade). */
    fun deleteAccount(session: String): Result<Unit> = call("POST", "/auth/delete-user", session, "{}") { }

    /** Signed-in owner links this phone to their store, no code. 404 = no store yet: ask its name. */
    fun linkOwnDevice(session: String, deviceName: String, storeName: String?): Result<SyncCodec.Paired> =
        call("POST", "/stores/mine/devices", session, SyncCodec.linkOwnBody(deviceName, storeName)) { SyncCodec.parsePaired(it) }

    // --- Pro plan ---

    fun entitlement(session: String): Result<Entitlement> =
        call("GET", "/me/entitlement", session, "") { SyncCodec.parseEntitlement(it) }

    /** 409 = the free trial was already used. */
    fun startTrial(session: String): Result<Entitlement> =
        call("POST", "/me/trial", session, "{}") { SyncCodec.parseEntitlement(it) }

    /** 400 play_purchase_inactive|play_product_mismatch|play_purchase_invalid, 409 play_purchase_taken, 503 billing_unconfigured. */
    fun verifyPlay(session: String, purchaseToken: String): Result<Entitlement> =
        call("POST", "/billing/play/verify", session, SyncCodec.verifyPlayBody(purchaseToken)) { SyncCodec.parseEntitlement(it) }

    private fun <T> call(method: String, path: String, bearer: String?, body: String, parse: (String) -> T): Result<T> {
        if (!configured) return Result.Failed("CUADRE_API_URL not set")
        val conn = (URL(baseUrl.trimEnd('/') + "/api/v1" + path).openConnection() as HttpURLConnection)
        return try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            bearer?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            // A GET must not open the output stream: HttpURLConnection would silently turn it into a POST.
            if (method != "GET") {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = conn.responseCode
            when {
                // A 200 that isn't our JSON (captive portal, proxy page) is a failed call, not a crash.
                status in 200..299 -> runCatching { parse(conn.inputStream.bufferedReader().use { it.readText() }) }
                    .fold({ Result.Ok(it) }, { Result.Failed("Bad response: ${it.message}") })
                status >= 500 -> Result.Failed("HTTP $status")
                else -> Result.Rejected(status, conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
            }
        } catch (e: IOException) {
            Result.Failed(e.message ?: "IO")
        } finally {
            conn.disconnect()
        }
    }
}

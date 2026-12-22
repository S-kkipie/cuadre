package pe.aido.cuadre.account

import android.app.Activity
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import pe.aido.cuadre.BuildConfig

/**
 * The phone's password manager through Credential Manager: one system sheet with saved passwords
 * (and Google accounts when the build has a Web client ID) when Login opens, and "¿Guardar
 * contraseña?" after an email sign-in. Nothing saved, cancelled or unsupported → the form.
 */
object Credentials {
    sealed class Saved {
        data class Password(val email: String, val password: String) : Saved()
        data class Google(val idToken: String) : Saved()
        /** No saved login, the user closed the sheet, or the phone can't show it: show the form. */
        data object None : Saved()
    }

    suspend fun pick(activity: Activity): Saved {
        val request = GetCredentialRequest.Builder().addCredentialOption(GetPasswordOption()).apply {
            if (GoogleSignIn.available) {
                addCredentialOption(
                    GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                        .build(),
                )
            }
        }.build()
        return try {
            when (val c = CredentialManager.create(activity).getCredential(activity, request).credential) {
                is PasswordCredential -> Saved.Password(c.id, c.password)
                is CustomCredential ->
                    if (c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        try {
                            Saved.Google(GoogleIdTokenCredential.createFrom(c.data).idToken)
                        } catch (_: GoogleIdTokenParsingException) {
                            Saved.None // a malformed Google credential: type it in instead of crashing
                        }
                    } else Saved.None
                else -> Saved.None
            }
        } catch (_: GetCredentialException) {
            // NoCredentialException, cancellation and providers missing all mean: type it in.
            Saved.None
        }
    }

    /** Offers to save what just worked. Declining or an unsupported phone changes nothing. */
    suspend fun offerToSave(activity: Activity, email: String, password: String) {
        try {
            CredentialManager.create(activity).createCredential(activity, CreatePasswordRequest(email, password))
        } catch (_: CreateCredentialException) {
        }
    }
}

package com.padunada.app.ui.screens.account

import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.padunada.app.BuildConfig

/** Identitas Google yang didapat di perangkat. */
data class GoogleIdentity(val email: String, val displayName: String?, val verified: Boolean)

sealed interface GoogleSignInOutcome {
    data class Signed(val identity: GoogleIdentity) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

/**
 * Masuk dengan Google.
 *
 * - Bila `padunada.google.webClientId` diisi di local.properties: Credential Manager menampilkan lembar
 *   "Sign in with Google" dan mengembalikan ID token Google (identitas terverifikasi Google). Padunada
 *   belum punya server, jadi token belum diverifikasi ulang di server; saat ada backend, kirim
 *   `idToken` ke server untuk diverifikasi.
 * - Bila kosong: pemilih akun Google bawaan Android ([accountPickerIntent]) memberi email akun Google di
 *   perangkat, tanpa token (cukup untuk simulasi, ditandai belum terverifikasi).
 */
object GoogleSignIn {
    val hasClientId: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    suspend fun signInWithCredentialManager(activity: Activity): GoogleSignInOutcome {
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleSignInOutcome.Signed(GoogleIdentity(google.id, google.displayName, verified = true))
            } else {
                GoogleSignInOutcome.Error("Jenis kredensial tidak dikenali.")
            }
        } catch (e: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (e: NoCredentialException) {
            GoogleSignInOutcome.Error("Tidak ada akun Google di perangkat ini. Tambahkan akun Google di Setelan, lalu coba lagi.")
        } catch (e: GetCredentialException) {
            GoogleSignInOutcome.Error("Masuk dengan Google gagal: ${e.message ?: e.type}")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Mis. GoogleIdTokenParsingException: jangan sampai membuat aplikasi tertutup.
            GoogleSignInOutcome.Error("Masuk dengan Google gagal. Coba lagi.")
        }
    }

    /** Pemilih akun Google bawaan Android (tanpa izin tambahan, tanpa konfigurasi Google Cloud). */
    fun accountPickerIntent(): Intent =
        AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)

    fun fromAccountPicker(data: Intent?): GoogleSignInOutcome {
        val email = data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME) ?: return GoogleSignInOutcome.Cancelled
        return GoogleSignInOutcome.Signed(GoogleIdentity(email, null, verified = false))
    }
}

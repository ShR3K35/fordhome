package com.shr3k35.fordhome.data

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/** Paire PKCE (code_verifier / code_challenge S256) pour la connexion Ford. */
class Pkce private constructor(val verifier: String, val challenge: String) {
    companion object {
        fun create(): Pkce {
            val bytes = ByteArray(72)
            SecureRandom().nextBytes(bytes)
            val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            val verifier = Base64.encodeToString(bytes, flags)
            val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
            val challenge = Base64.encodeToString(digest, flags)
            return Pkce(verifier, challenge)
        }
    }
}

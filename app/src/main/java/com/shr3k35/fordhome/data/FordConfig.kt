package com.shr3k35.fordhome.data

import android.net.Uri

/**
 * Paramètres de l'API FordPass (non officielle), région France.
 * Valeurs reprises de l'intégration Home Assistant marq24/ha-fordpass.
 */
object FordConfig {
    const val OAUTH_ID = "4566605f-43a7-400a-946e-89cc9fdb0bd7"
    const val CLIENT_ID = "09852200-05fd-41f6-8c21-d36d3497dc64"
    const val APP_ID = "667D773E-1BDC-4139-8AD0-2B16474E8DC7" // Europe
    const val LOCALE = "fr-FR"
    const val COUNTRY_CODE = "FRA"
    const val LOGIN_URL = "https://login.ford.com"
    const val REDIRECT_URI = "fordapp://userauthorized"
    private const val SIGN_UP = "B2C_1A_SignInSignUp_"

    const val FOUNDATIONAL_API = "https://api.foundational.ford.com/api"
    const val VEHICLE_API = "https://api.vehicle.ford.com/api"
    const val AUTONOMIC_URL = "https://api.autonomic.ai/v1"
    const val AUTONOMIC_WS_URL = "wss://api.autonomic.ai/v1beta"
    const val AUTONOMIC_ACCOUNT_URL = "https://accounts.autonomic.ai/v1"

    const val USER_AGENT = "okhttp/4.12.0"

    val tokenUrl: String
        get() = "$LOGIN_URL/$OAUTH_ID/$SIGN_UP$LOCALE/oauth2/v2.0/token"

    fun authorizeUrl(codeChallenge: String): String =
        Uri.parse("$LOGIN_URL/$OAUTH_ID/$SIGN_UP$LOCALE/oauth2/v2.0/authorize").buildUpon()
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("max_age", "3600")
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("scope", " $CLIENT_ID openid")
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("ui_locales", LOCALE)
            .appendQueryParameter("language_code", LOCALE)
            .appendQueryParameter("ford_application_id", APP_ID)
            .appendQueryParameter("country_code", COUNTRY_CODE)
            .build()
            .toString()
}

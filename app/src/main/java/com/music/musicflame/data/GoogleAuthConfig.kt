package com.music.musicflame.data

import kotlinx.coroutines.tasks.await

/**
 * Web Client ID de Google (OAuth). No es un secreto (es público por diseño), pero vive solo aquí
 * para que MainState, GoogleIdTokenHelper y Ajustes no se desincronicen.
 */
/** Token de Google recién renovado: el que guarda getLastSignedInAccount caduca y Firebase lo rechaza. */
internal suspend fun freshGoogleIdToken(context: android.content.Context): String? {
    if (com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(context) == null) return null
    val options = com.google.android.gms.auth.api.signin.GoogleSignInOptions
        .Builder(com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(WEB_CLIENT_ID)
        .requestEmail()
        .build()
    val client = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(context, options)
    return client.silentSignIn().await().idToken
}

const val WEB_CLIENT_ID = "176181653925-etnugbpe1mqhu1gl3lu1njbu9iihcn1k.apps.googleusercontent.com"

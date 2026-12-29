package com.lumaris.app.core

import java.net.URLEncoder

/// Worker endpoints — mirrors Config.swift / account-runtime.js:
/// https://<service>-client-worker.<username>-cloudflare-account.workers.dev
object Config {
    const val siteBase = "https://lumaris.fr.eu.org"

    /// Shared key letting the app skip the Turnstile widget at login —
    /// verified server-side against the APP_LOGIN_KEY secret-store secret.
    const val appLoginKey = "30c00ab9828a385e3ba658d6c1584dfb9ebed434a652eebe"

    fun encoded(username: String): String =
        URLEncoder.encode(username, "UTF-8").replace("+", "%20")

    fun authWorkerBase(username: String) =
        "https://authentication-client-worker.${encoded(username)}-cloudflare-account.workers.dev"

    fun mainWorkerBase(username: String) =
        "https://main-client-worker.${encoded(username)}-cloudflare-account.workers.dev"

    fun lumaquizWorkerBase(username: String) =
        "https://lumaquiz-client-worker.${encoded(username)}-cloudflare-account.workers.dev"
}

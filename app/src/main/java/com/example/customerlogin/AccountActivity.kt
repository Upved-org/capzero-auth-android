package com.example.customerlogin

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import net.openid.appauth.*
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

class AccountActivity : Activity() {
    private val issuer by lazy { Uri.parse(getString(R.string.issuer)) }
    private val client by lazy { getString(R.string.client_id) }
    private val resource by lazy { getString(R.string.resource) }
    private val callback by lazy { Uri.withAppendedPath(issuer, "app").buildUpon().appendPath("callback").build() }
    private val store by lazy { GrantStore(this, "$issuer|$client|$resource") }
    private val service by lazy { AuthorizationService(this) }
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private val buttons = mutableListOf<Button>()
    private fun finishAction(text: String) { status.text = text; buttons.forEach { it.isEnabled = true } }
    private fun refused() = finishAction("Access unavailable. Check your session and connection, then try again.")
    private fun safe(action: () -> Unit) { try { action() } catch (_: Exception) { refused() } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 100, 32, 32) }
        layout.addView(TextView(this).apply { text = "Customer account"; textSize = 26f })
        status = TextView(this)
        fun button(label: String, action: () -> Unit) {
            val button = Button(this).apply { text = label; setOnClickListener {
                buttons.forEach { it.isEnabled = false }; status.text = "Working…"; safe(action)
            } }
            buttons.add(button); layout.addView(button)
        }
        button("Sign in", ::login); button("Call the protected API", ::api); button("Refresh session", ::refresh); button("Sign out", ::logout)
        layout.addView(status); setContentView(layout)
    }
    override fun onDestroy() { service.dispose(); worker.shutdown(); super.onDestroy() }
    private fun discover(action: (AuthorizationServiceConfiguration) -> Unit) {
        AuthorizationServiceConfiguration.fetchFromIssuer(issuer) { config, _ -> safe {
            requireNotNull(config)
            require(config.discoveryDoc?.issuer == issuer.toString())
            listOf(config.authorizationEndpoint, config.tokenEndpoint, config.endSessionEndpoint).forEach {
                require(isIssuerEndpoint(issuer.toString(), it?.toString()))
            }
            action(config)
        } }
    }
    private fun login() {
        val saved = store.read()
        require(saved?.optBoolean("revoking") != true)
        if (saved?.has("access") == true) { api(); return }
        discover { config ->
            val request = AuthorizationRequest.Builder(config, client, ResponseTypeValues.CODE, callback)
                .setScope("openid email offline_access").setAdditionalParameters(mapOf("resource" to resource)).build()
            store.write(JSONObject().put("state", request.state))
            startActivityForResult(service.getAuthorizationRequestIntent(request), 1)
        }
    }
    @Deprecated("Android activity result adapter")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        safe {
            require(resultCode == RESULT_OK && data != null)
            if (requestCode == 2) {
                require(EndSessionResponse.fromIntent(data) != null && store.read()?.optBoolean("revoking") == true)
                store.clear(); finishAction("Signed out."); return@safe
            }
            require(requestCode == 1)
            val response = requireNotNull(AuthorizationResponse.fromIntent(data))
            require(response.request.clientId == client && response.request.redirectUri == callback &&
                response.request.state == store.read()?.getString("state") && response.state == response.request.state)
            store.clear()
            val grant = response.createTokenExchangeRequest(mapOf("resource" to resource))
            exchange(grant, null)
        }
    }
    private fun exchange(request: TokenRequest, previous: JSONObject?) {
        service.performTokenRequest(request) { tokens, _ -> safe {
            requireNotNull(tokens)
            val hint = tokens.idToken ?: previous?.getString("hint") ?: error("Missing identity")
            val claims = JSONObject(String(Base64.decode(hint.split(".")[1], Base64.URL_SAFE or Base64.NO_WRAP)))
            val subject = claims.getString("sub")
            require(subject.isNotEmpty() && (previous == null || previous.getString("subject") == subject))
            store.write(JSONObject().put("access", requireNotNull(tokens.accessToken)).put("refresh", requireNotNull(tokens.refreshToken))
                .put("hint", hint).put("subject", subject))
            api()
        } }
    }
    private fun active() = requireNotNull(store.read()).also { require(!it.optBoolean("revoking") && it.has("access")) }
    private fun refresh() {
        val grant = active()
        discover { config -> exchange(TokenRequest.Builder(config, client).setGrantType(GrantTypeValues.REFRESH_TOKEN)
            .setRefreshToken(grant.getString("refresh")).setAdditionalParameters(mapOf("resource" to resource)).build(), grant) }
    }
    private fun connection(url: String) = (URL(url).openConnection() as HttpsURLConnection).apply {
        instanceFollowRedirects = false; useCaches = false; connectTimeout = 5000; readTimeout = 5000
    }
    private fun api() {
        val grant = active()
        worker.execute {
            val result = runCatching {
                val http = connection(resource)
                try {
                    http.setRequestProperty("Authorization", "Bearer " + grant.getString("access"))
                    check(http.responseCode == 200)
                    val sub = http.inputStream.bufferedReader().use { JSONObject(it.readText()).getString("subject") }
                    check(sub == grant.getString("subject")); "Signed in as $sub"
                } finally { http.disconnect() }
            }
            runOnUiThread { result.fold(::finishAction) { refused() } }
        }
    }
    private fun logout() {
        val grant = store.read()
        if (grant == null || !grant.has("refresh")) { store.clear(); finishAction("Signed out."); return }
        store.write(grant.put("revoking", true))
        discover { config ->
            val url = Uri.parse(config.discoveryDoc!!.docJson.getString("revocation_endpoint"))
            require(isIssuerEndpoint(issuer.toString(), url.toString()))
            worker.execute {
                val done = runCatching {
                    val http = connection(url.toString())
                    try {
                        http.requestMethod = "POST"; http.doOutput = true
                        http.setRequestProperty("Content-Type","application/x-www-form-urlencoded")
                        val fields = mapOf("client_id" to client, "token_type_hint" to "refresh_token", "token" to grant.getString("refresh"))
                        http.outputStream.bufferedWriter().use { out -> out.write(fields.entries.joinToString("&") { (key,value) -> "$key=" + URLEncoder.encode(value,"UTF-8") }) }
                        check(http.responseCode in 200..299)
                    } finally { http.disconnect() }
                }
                runOnUiThread { safe {
                    done.getOrThrow()
                    val request = EndSessionRequest.Builder(config).setIdTokenHint(grant.getString("hint")).setPostLogoutRedirectUri(callback).build()
                    startActivityForResult(service.getEndSessionRequestIntent(request), 2)
                } }
            }
        }
    }
}

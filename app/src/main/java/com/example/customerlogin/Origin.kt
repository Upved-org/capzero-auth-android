package com.example.customerlogin

import java.net.URI

/** Discovery and callbacks can only direct a request back to the configured HTTPS origin. */
internal fun isIssuerEndpoint(issuer: String, endpoint: String?): Boolean = runCatching {
    val root = URI(issuer)
    val url = URI(requireNotNull(endpoint))
    root.scheme == "https" && url.scheme == "https" && root.host != null && url.host.equals(root.host, ignoreCase = true) &&
        root.port == url.port && url.userInfo == null && url.fragment == null
}.getOrDefault(false)

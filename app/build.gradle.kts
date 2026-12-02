import java.net.URI

plugins { id("com.android.application") }
android {
    namespace = "com.example.customerlogin"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.customerlogin"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        val host = providers.gradleProperty("authHost").getOrElse("signin.example.com")
        val clientId = providers.gradleProperty("authClientId").getOrElse("example-client")
        val api = providers.gradleProperty("authResource").getOrElse("https://api.example.com/api/me")
        require(Regex("[a-z0-9.-]+").matches(host) && URI(api).scheme == "https")
        manifestPlaceholders["authHost"] = host
        manifestPlaceholders["appAuthRedirectScheme"] = "unused-example"
        resValue("string", "issuer", "https://$host")
        resValue("string", "client_id", clientId)
        resValue("string", "resource", api)
    }
    val loopbackCaDir = providers.gradleProperty("loopbackCaDir").orNull
    if (loopbackCaDir != null) {
        require(URI(providers.gradleProperty("authResource").get()).host == "localhost")
        val caRoot = file(loopbackCaDir)
        require(caRoot.walkTopDown().filter { it.isFile }.toList() == listOf(caRoot.resolve("raw/loopback_ca.crt"))) {
            "The loopbackCaDir resource directory must contain only raw/loopback_ca.crt"
        }
        sourceSets.getByName("debug") {
            manifest.srcFile("src/loopback/AndroidManifest.xml")
            res.srcDirs("src/loopback/res", loopbackCaDir)
        }
    }
    buildFeatures { resValues = true }
}
dependencies {
    implementation("net.openid:appauth:0.11.1")
    testImplementation("junit:junit:4.13.2")
}

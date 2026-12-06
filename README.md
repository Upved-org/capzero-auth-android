# CapZero Auth for Android

Sign a customer in using their system browser, return to the installed app through a verified HTTPS link, and fetch the customer identity from your own protected API.

[Open the CapZero Auth quickstart](https://docs.capzero.ai/auth/mobile-quickstarts/#android)

## Connect the application

1. Create a workspace, finish MFA and install CapZero Auth. Open **Auth → Developer → Application settings** and register a **Development** application with your HTTPS API resource, such as `https://api.example.com/api/me`. Use a callback you control for initial registration. Copy the issued hostname and client ID.
2. In **Application settings**, select your framework, then **Use this phone callback**. The registered address is `https://<issued-host>/app/callback`. Confirm that address as the sign-out return when issuing the API credential. Sign in and sign out use separate browser requests and both return to the same registered path.
3. Under **Developer → Native applications**, register the iOS team and bundle ID and/or Android package and SHA-256 signing fingerprints. Set each return path to `/app/callback`. On iOS enable browser sign-in, and add both `applinks:<issued-host>` and `webcredentials:<issued-host>` to the app’s associated domains. Check `/.well-known/apple-app-site-association` or `/.well-known/assetlinks.json` on the issued hostname. Save the links and issue the resource-server credential. Allow time for the OS to verify the association.
4. Deploy the [public Express resource server](https://github.com/Upved-org/capzero-auth-express) at the registered HTTPS resource. Configure its issuer, client ID, API resource and server credential. Use an API reachable from your device. Only the API service holds this credential. Its `GET /api/me` endpoint checks the bearer token with the issuer on each call.
5. In **Users → All users**, invite an inbox you control. Open the installed example, choose **Sign in**, receive the code, and return to the app. **Call the protected API** shows the subject returned by your own service. **Refresh session** renews access. **Sign out** revokes the grant and opens hosted sign-out. After a suspension the next protected API call is refused.

## Build or add to an existing project

Install JDK 17 and Android SDK 36. Set `authHost`, `authClientId` and `authResource` in your local Gradle properties and select your own application ID in `app/build.gradle.kts`. Run `./gradlew :app:installDebug`. Register the SHA-256 certificate fingerprint from `./gradlew :app:signingReport` for this build. For distribution, register the Play app-signing fingerprint. In an existing Kotlin app, add the pinned AppAuth dependency, the verified receiver from AndroidManifest.xml and the flow and encrypted store from the example. The AES key stays in the device Keystore.

Production has its own client, resource credential, permanent account hostname and verified sender. Build the production app with the production hostname and public client ID. Physical iOS builds need a provisioning profile with associated domains. Keep production signing material, the API credential, tokens and authentication logs out of the repository.

## Test an API running on your computer

For a private emulator test, bind your HTTPS API to loopback and use a certificate valid for `localhost`. Register its exact resource URL, for example `https://localhost:34321/api/me`. Put the public certificate of your local CA in `raw/loopback_ca.crt` in a directory outside this checkout. Keep the private key on the server.

Run `adb reverse tcp:34321 tcp:34321`. Add `-PloopbackCaDir=/absolute/path/to/certificate-directory` to the debug build command above. The debug client trusts that CA only for `localhost`; the hosted sign-in page still uses system trust. Release builds use the normal Android trust settings. When finished, run `adb reverse --remove tcp:34321`.

package app.structuredonwrist

import android.content.Context
import android.net.Uri
import androidx.wear.phone.interactions.authentication.CodeChallenge
import androidx.wear.phone.interactions.authentication.CodeVerifier
import androidx.wear.phone.interactions.authentication.OAuthRequest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

internal class PendingAuth(
    val request: OAuthRequest?,
    val browserUrl: Uri,
    val redirect: Uri,
    val state: String,
    val verifier: CodeVerifier,
    val clientId: String,
    val issuer: String
)

internal class StructuredOAuth(
    private val context: Context,
    private val wire: Wire,
    private val store: CredentialStore
) {
    private val mutex = Mutex()
    private val redirect = Uri.withAppendedPath(Uri.parse(OAuthRequest.WEAR_REDIRECT_URL_PREFIX), context.packageName)
    private val random = SecureRandom()
    private var endpoints: Endpoints? = null

    private data class Endpoints(val issuer: String, val authorize: String, val token: String, val register: String)

    private fun discover(): Endpoints {
        endpoints?.let { return it }
        val protected = wire.json("https://mcp.structured.app/.well-known/oauth-protected-resource/mcp").json
        if (protected.optString("resource") != RESOURCE || !protected.arrayContains("scopes_supported", "email")) {
            throw AppError("Structured sign-in metadata changed.")
        }
        val issuer = protected.getJSONArray("authorization_servers").getString(0)
        val uri = URI(issuer)
        if (uri.scheme != "https" || uri.host == null || uri.rawUserInfo != null ||
            uri.rawQuery != null || uri.rawFragment != null) throw AppError("Invalid authorization issuer.")
        val metadataUrl = "https://${uri.rawAuthority}/.well-known/oauth-authorization-server${uri.rawPath}"
        val metadata = wire.json(metadataUrl).json
        if (metadata.optString("issuer") != issuer ||
            !metadata.arrayContains("token_endpoint_auth_methods_supported", "none") ||
            !metadata.arrayContains("code_challenge_methods_supported", "S256") ||
            !metadata.arrayContains("grant_types_supported", "authorization_code") ||
            !metadata.arrayContains("grant_types_supported", "refresh_token")) {
            throw AppError("Structured sign-in capabilities changed.")
        }
        fun validated(name: String): String {
            val endpoint = URI(metadata.getString(name))
            if (endpoint.scheme != "https" || endpoint.rawAuthority != uri.rawAuthority ||
                endpoint.rawFragment != null) throw AppError("Unexpected authorization endpoint.")
            return endpoint.toString()
        }
        return Endpoints(issuer, validated("authorization_endpoint"), validated("token_endpoint"),
            validated("registration_endpoint")).also { endpoints = it }
    }

    suspend fun prepare(usePhone: Boolean): PendingAuth = mutex.withLock {
        val auth = discover()
        val existing = store.load()?.takeIf { it.issuer == auth.issuer && (usePhone || it.supportsWatchBrowser) }
        val grant = existing ?: register(auth, includeLoopback = !usePhone)
        val verifier = CodeVerifier()
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
        val url = Uri.parse(auth.authorize).buildUpon()
            .appendQueryParameter("scope", "email")
            .appendQueryParameter("state", state)
            .appendQueryParameter("resource", RESOURCE)
            .build()
        val challenge = CodeChallenge(verifier)
        if (!usePhone) {
            val loopback = Uri.parse(LOOPBACK_REDIRECT)
            val browserUrl = url.buildUpon().appendQueryParameter("client_id", grant.clientId)
                .appendQueryParameter("redirect_uri", LOOPBACK_REDIRECT)
                .appendQueryParameter("response_type", "code").appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("code_challenge", challenge.value).build()
            return@withLock PendingAuth(null, browserUrl, loopback, state, verifier, grant.clientId, auth.issuer)
        }
        val request = OAuthRequest.Builder(context)
            .setAuthProviderUrl(url)
            .setRedirectUrl(Uri.parse(OAuthRequest.WEAR_REDIRECT_URL_PREFIX))
            .setClientId(grant.clientId)
            .setCodeChallenge(challenge)
            .build()
        if (request.redirectUrl != redirect.toString()) throw AppError("The Wear OS callback differs from the registration.")
        PendingAuth(request, request.requestUrl, redirect, state, verifier, grant.clientId, auth.issuer)
    }

    private fun register(auth: Endpoints, includeLoopback: Boolean): Grant {
        val redirects = JSONArray().put(redirect.toString())
        if (includeLoopback) redirects.put(LOOPBACK_REDIRECT)
        val body = JSONObject().put("client_name", "Structured on Wrist")
            .put("redirect_uris", redirects)
            .put("grant_types", JSONArray().put("authorization_code").put("refresh_token"))
            .put("response_types", JSONArray().put("code"))
            .put("token_endpoint_auth_method", "none").put("scope", "email")
        val registered = wire.json(auth.register, body.toString()).json
        val client = registered.getString("client_id")
        if (client.isBlank() || registered.optString("token_endpoint_auth_method") != "none" ||
            !registered.arrayContains("redirect_uris", redirect.toString()) ||
            (includeLoopback && !registered.arrayContains("redirect_uris", LOOPBACK_REDIRECT))) {
            throw AppError("Structured did not accept the Wear OS callback.")
        }
        return Grant(client, auth.issuer, supportsWatchBrowser = includeLoopback).also(store::save)
    }

    suspend fun finish(pending: PendingAuth, callback: Uri) = mutex.withLock {
        val grant = store.load()
        if (grant?.clientId != pending.clientId || grant.issuer != pending.issuer) {
            throw AppError("The sign-in attempt is no longer active.")
        }
        val code = authorizationCode(pending.redirect.toString(), pending.state, callback.toString())
        exchange(grant, mapOf("grant_type" to "authorization_code", "code" to code,
            "code_verifier" to pending.verifier.value, "redirect_uri" to pending.redirect.toString()))
    }

    suspend fun token(force: Boolean = false, rejected: String? = null): Grant = mutex.withLock {
        val grant = store.load() ?: throw AppError("Connect Structured to continue.", 401)
        val stillValid = grant.access.isNotEmpty() && grant.expiresAt > System.currentTimeMillis() + 30_000
        if (stillValid && !force && (rejected == null || rejected != grant.access)) return@withLock grant
        if (grant.refresh.isBlank()) throw AppError("Connect Structured to continue.", 401)
        try {
            exchange(grant, mapOf("grant_type" to "refresh_token", "refresh_token" to grant.refresh))
        } catch (error: AppError) {
            if (error.status !in setOf(400, 401)) throw error
            store.save(grant.copy(access = "", refresh = "", expiresAt = 0))
            throw AppError("Structured needs you to reconnect.", 401)
        }
    }

    private fun exchange(grant: Grant, fields: Map<String, String>): Grant {
        val auth = discover()
        if (auth.issuer != grant.issuer) throw AppError("Structured's issuer changed. Reconnect to continue.", 401)
        val data = wire.form(auth.token, fields + mapOf("client_id" to grant.clientId, "resource" to RESOURCE))
        val access = data.getString("access_token")
        val seconds = data.getLong("expires_in")
        if (access.isBlank() || seconds !in 1..86_400 || !data.optString("token_type").equals("bearer", true)) {
            throw AppError("Structured returned an invalid token response.")
        }
        return grant.copy(access = access, refresh = data.optString("refresh_token").ifEmpty { grant.refresh },
            expiresAt = System.currentTimeMillis() + seconds * 1000).also(store::save)
    }

    suspend fun signedIn(): Boolean = mutex.withLock {
        store.load()?.let { it.access.isNotEmpty() || it.refresh.isNotEmpty() } == true
    }

    suspend fun signOut() = mutex.withLock { store.clear() }
}

internal fun authorizationCode(redirect: String, state: String, callback: String): String {
    val uri = runCatching { URI(callback) }.getOrNull()
    if (uri == null || uri.rawFragment != null || callback.substringBefore('?') != redirect) {
        throw AppError("Structured returned an unexpected callback.")
    }
    fun decode(value: String) = URLDecoder.decode(value, "UTF-8")
    val query = uri.rawQuery.orEmpty().split('&').mapNotNull { parameter ->
        val parts = parameter.split('=', limit = 2)
        if (parts.size == 2) decode(parts[0]) to decode(parts[1]) else null
    }
    fun values(name: String) = query.filter { it.first == name }.map { it.second }
    val actual = values("state").singleOrNull()
    if (actual == null || !MessageDigest.isEqual(actual.encodeToByteArray(), state.encodeToByteArray())) {
        throw AppError("The sign-in security check failed.")
    }
    if (values("error").isNotEmpty()) throw AppError("Structured sign-in was cancelled or declined.")
    return values("code").singleOrNull()?.takeIf { it.isNotBlank() }
        ?: throw AppError("Structured did not return an authorization code.")
}

private fun JSONObject.arrayContains(name: String, value: String): Boolean =
    optJSONArray(name)?.let { array -> (0 until array.length()).any { array.optString(it) == value } } == true

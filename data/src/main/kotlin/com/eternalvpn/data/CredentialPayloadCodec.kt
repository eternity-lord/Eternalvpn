package com.eternalvpn.data

import com.eternalvpn.parser.Credential
import com.eternalvpn.parser.IdCredential
import com.eternalvpn.parser.PasswordCredential
import com.eternalvpn.parser.ShadowsocksCredential
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class StoredCredential(
    val kind: String,
    val id: String? = null,
    val password: String? = null,
    val method: String? = null,
) {
    override fun toString(): String = "StoredCredential(kind=$kind, credentials=••••)"
}

/** Serializes credentials in memory only; the result is encrypted before it reaches Room. */
internal object CredentialPayloadCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun serialize(credential: Credential): String {
        val stored = when (credential) {
            is IdCredential -> StoredCredential(kind = "id", id = credential.id)
            is PasswordCredential -> StoredCredential(kind = "password", password = credential.password)
            is ShadowsocksCredential -> StoredCredential(
                kind = "shadowsocks",
                method = credential.method,
                password = credential.password,
            )
        }
        return json.encodeToString(StoredCredential.serializer(), stored)
    }

    fun deserialize(payload: String): Credential {
        val stored = json.decodeFromString(StoredCredential.serializer(), payload)
        return when (stored.kind) {
            "id" -> IdCredential(requireNotNull(stored.id) { "Missing id credential field" })
            "password" -> PasswordCredential(requireNotNull(stored.password) { "Missing password credential field" })
            "shadowsocks" -> ShadowsocksCredential(
                method = requireNotNull(stored.method) { "Missing Shadowsocks method field" },
                password = requireNotNull(stored.password) { "Missing Shadowsocks password field" },
            )
            else -> throw IllegalArgumentException("Unknown credential kind")
        }
    }
}

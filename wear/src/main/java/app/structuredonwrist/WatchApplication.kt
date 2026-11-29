package app.structuredonwrist

import android.app.Application

class WatchApplication : Application() {
    private val wire = Wire()
    internal val oauth by lazy { StructuredOAuth(this, wire, CredentialStore(this)) }
    internal val mcp by lazy { StructuredMcp(wire, oauth) }
}

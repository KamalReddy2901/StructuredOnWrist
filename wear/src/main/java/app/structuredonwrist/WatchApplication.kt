package app.structuredonwrist

import android.app.Application

class WatchApplication : Application() {
    private val wire = Wire()
    internal val oauth by lazy { StructuredOAuth(this, wire, CredentialStore(this)) }
    private val mcp by lazy { StructuredMcp(wire, oauth) }
    internal val planner by lazy { PlannerRepository(this, mcp) }
    internal val sync by lazy { WatchSync(this, planner) }
}

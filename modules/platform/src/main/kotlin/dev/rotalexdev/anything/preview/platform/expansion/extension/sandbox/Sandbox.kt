package dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox

/*
 * Sandbox policies, quotas and audit for extension execution.
 *
 * Policies are data plus pure evaluators: given a request describing what
 * an extension wants to do, the sandbox answers allow/deny with a reason
 * and records the decision. No real process isolation lives here; this is
 * the policy layer a host enforces before dispatch.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier

/** Resource a sandbox request touches. */
public enum class SandboxResource {
    FILE_READ,
    FILE_WRITE,
    NETWORK,
    PROCESS,
    ENVIRONMENT,
    CLIPBOARD,
    SECRET,
    CPU_TIME,
    MEMORY,
    THREAD,
    SOCKET,
    DNS,
    REFLECTION,
    NATIVE_LIBRARY,
    TEMP_FILE,
    IPC,
    TIMER,
    RANDOM,
    LOCALE,
    SYSTEM_INFO,
}

/** One attempted action by an extension. */
public data class SandboxRequest(
    public val pluginId: String,
    public val resource: SandboxResource,
    public val target: String = "",
    public val byteCount: Long = 0L,
    public val millis: Long = 0L,
    public val count: Int = 0,
)

/** Allow/deny answer with the rule that decided it. */
public data class SandboxDecision(public val allowed: Boolean, public val rule: String, public val detail: String) {
    public fun describe(): String = (if (allowed) "allow" else "deny") + " [" + rule + "] " + detail
}

/** Quotas applied per plugin per window. */
public data class SandboxQuota(
    public val maxFileBytes: Long = 16_777_216L,
    public val maxNetworkBytes: Long = 4_194_304L,
    public val maxCpuMillis: Long = 5_000L,
    public val maxProcesses: Int = 4,
    public val maxThreads: Int = 8,
    public val maxRequests: Int = 10_000,
) {
    init {
        require(maxFileBytes > 0 && maxCpuMillis > 0) { "quotas must be positive" }
        require(maxProcesses >= 0 && maxThreads >= 0 && maxRequests > 0) {
            "count quotas must be >= 0 and maxRequests > 0"
        }
    }

    public companion object {
        public val TRUSTED: SandboxQuota = SandboxQuota(
            maxFileBytes = 268_435_456L,
            maxNetworkBytes = 67_108_864L,
            maxCpuMillis = 60_000L,
            maxProcesses = 32,
            maxThreads = 64,
            maxRequests = 1_000_000,
        )
        public val RESTRICTED: SandboxQuota = SandboxQuota(
            maxFileBytes = 1_048_576L,
            maxNetworkBytes = 0L,
            maxCpuMillis = 1_000L,
            maxProcesses = 0,
            maxThreads = 2,
            maxRequests = 1_000,
        )

        public fun forTier(tier: SandboxTier): SandboxQuota = when (tier) {
            SandboxTier.TRUSTED -> TRUSTED
            SandboxTier.STANDARD -> SandboxQuota()
            SandboxTier.RESTRICTED -> RESTRICTED
            SandboxTier.ISOLATED -> RESTRICTED.copy(maxRequests = 500)
        }
    }
}

/** Tracks usage against a quota; decisions are pure reads of counters. */
public class QuotaTracker(private val quota: SandboxQuota) {
    private var fileBytes = 0L
    private var networkBytes = 0L
    private var cpuMillis = 0L
    private var processes = 0
    private var threads = 0
    private var requests = 0

    public fun record(request: SandboxRequest) {
        requests++
        when (request.resource) {
            SandboxResource.FILE_READ, SandboxResource.FILE_WRITE,
            SandboxResource.TEMP_FILE,
            -> fileBytes += request.byteCount
            SandboxResource.NETWORK, SandboxResource.SOCKET,
            SandboxResource.DNS,
            -> networkBytes += request.byteCount
            SandboxResource.CPU_TIME -> cpuMillis += request.millis
            SandboxResource.PROCESS -> processes += maxOf(request.count, 1)
            SandboxResource.THREAD -> threads += maxOf(request.count, 1)
            else -> cpuMillis += request.millis
        }
    }

    public fun check(request: SandboxRequest): SandboxDecision {
        if (requests >= quota.maxRequests) {
            return SandboxDecision(false, "quota.requests", "request budget exhausted")
        }
        return when (request.resource) {
            SandboxResource.FILE_READ, SandboxResource.FILE_WRITE,
            SandboxResource.TEMP_FILE,
            ->
                if (fileBytes + request.byteCount <= quota.maxFileBytes) {
                    SandboxDecision(true, "quota.file", "within file budget")
                } else {
                    SandboxDecision(false, "quota.file", "file budget exceeded")
                }
            SandboxResource.NETWORK, SandboxResource.SOCKET, SandboxResource.DNS ->
                if (networkBytes + request.byteCount <= quota.maxNetworkBytes) {
                    SandboxDecision(true, "quota.network", "within network budget")
                } else {
                    SandboxDecision(false, "quota.network", "network budget exceeded")
                }
            SandboxResource.PROCESS ->
                if (processes + maxOf(request.count, 1) <= quota.maxProcesses) {
                    SandboxDecision(true, "quota.process", "within process budget")
                } else {
                    SandboxDecision(false, "quota.process", "process budget exceeded")
                }
            SandboxResource.THREAD ->
                if (threads + maxOf(request.count, 1) <= quota.maxThreads) {
                    SandboxDecision(true, "quota.thread", "within thread budget")
                } else {
                    SandboxDecision(false, "quota.thread", "thread budget exceeded")
                }
            else ->
                if (cpuMillis + request.millis <= quota.maxCpuMillis) {
                    SandboxDecision(true, "quota.cpu", "within cpu budget")
                } else {
                    SandboxDecision(false, "quota.cpu", "cpu budget exceeded")
                }
        }
    }

    public fun usageSummary(): String = "requests=" + requests + " fileBytes=" + fileBytes +
        " networkBytes=" + networkBytes + " cpuMillis=" + cpuMillis +
        " processes=" + processes + " threads=" + threads

    public fun reset() {
        fileBytes = 0L
        networkBytes = 0L
        cpuMillis = 0L
        processes = 0
        threads = 0
        requests = 0
    }
}

/** Path rules: workspace-relative, no traversal, no sensitive names. */
public object PathPolicy {
    private val sensitiveNames = setOf(
        ".ssh", ".gnupg", ".aws", "id_rsa", "id_ed25519", ".env",
        "credentials", ".netrc", "keystore", ".keystore",
    )

    public fun normalize(path: String): String {
        val parts = ArrayList<String>()
        for (segment in path.replace('\\', '/').split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(segment)
            }
        }
        return parts.joinToString("/")
    }

    public fun escapesWorkspace(path: String): Boolean {
        var depth = 0
        for (segment in path.replace('\\', '/').split('/')) {
            when (segment) {
                ".." -> {
                    depth--
                    if (depth < 0) return true
                }
                "", "." -> Unit
                else -> depth++
            }
        }
        return false
    }

    public fun isSensitive(path: String): Boolean = normalize(path).split('/').any { segment ->
        segment.lowercase() in sensitiveNames ||
            segment.endsWith(".pem") ||
            segment.endsWith(".key")
    }

    public fun evaluate(path: String, write: Boolean): SandboxDecision = when {
        path.isBlank() -> SandboxDecision(false, "path.blank", "empty path")
        escapesWorkspace(path) -> SandboxDecision(false, "path.traversal", "escapes workspace")
        isSensitive(path) -> SandboxDecision(false, "path.sensitive", "sensitive location")
        write && normalize(path).startsWith(".git/") ->
            SandboxDecision(false, "path.vcs", "direct .git writes are forbidden")
        else -> SandboxDecision(true, "path.ok", normalize(path))
    }
}

/** Host allowlist matching with `*.example.com` style patterns. */
public class HostPolicy(private val patterns: List<String>) {
    public fun allows(host: String): Boolean {
        val normalized = host.lowercase().substringBefore(':')
        return patterns.any { pattern -> matches(pattern.lowercase(), normalized) }
    }

    private fun matches(pattern: String, host: String): Boolean = when {
        pattern == "*" -> true
        pattern.startsWith("*.") -> host.endsWith(pattern.substring(1)) &&
            host.length > pattern.length - 1
        else -> pattern == host
    }

    public fun evaluate(host: String): SandboxDecision = if (allows(host)) {
        SandboxDecision(true, "host.allowlist", host)
    } else {
        SandboxDecision(false, "host.allowlist", "host not allowlisted: " + host)
    }

    public fun isPrivateAddress(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        return nums[0] == 10 ||
            nums[0] == 127 ||
            (nums[0] == 172 && nums[1] in 16..31) ||
            (nums[0] == 192 && nums[1] == 168)
    }
}

/** Audit trail of sandbox decisions, bounded. */
public class SandboxAudit(private val capacity: Int = 512) {
    private val entries = ArrayDeque<String>()
    private var denied = 0
    private var allowed = 0

    init {
        require(capacity > 0) { "capacity must be > 0" }
    }

    public fun record(request: SandboxRequest, decision: SandboxDecision) {
        if (decision.allowed) allowed++ else denied++
        entries.addLast(
            request.pluginId + " " + request.resource + " " +
                request.target + " -> " + decision.describe(),
        )
        while (entries.size > capacity) entries.removeFirst()
    }

    public fun entries(): List<String> = entries.toList()

    public fun deniedCount(): Int = denied

    public fun allowedCount(): Int = allowed

    public fun denialRate(): Double =
        if (allowed + denied == 0) 0.0 else denied.toDouble() / (allowed + denied).toDouble()
}

/** Context shared by per-resource sandbox rules. */
public data class SandboxContext(
    public val tier: SandboxTier,
    public val granted: Set<CapabilityKind>,
    public val workspaceTrusted: Boolean = true,
    public val userGesture: Boolean = false,
)

/**
 * Sandbox rule for file read: reads stay inside the workspace.
 * Requires the read files capability to be granted first.
 */
public object FileReadSandboxRule {
    public val resource: SandboxResource = SandboxResource.FILE_READ
    public val requiredCapability: CapabilityKind = CapabilityKind.READ_FILES

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = !PathPolicy.escapesWorkspace(request.target)
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: reads stay inside the workspace" else "denied: reads stay inside the workspace",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: reads stay inside the workspace"
}

/**
 * Sandbox rule for file write: writes need trust and a safe path.
 * Requires the write files capability to be granted first.
 */
public object FileWriteSandboxRule {
    public val resource: SandboxResource = SandboxResource.FILE_WRITE
    public val requiredCapability: CapabilityKind = CapabilityKind.WRITE_FILES

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = context.workspaceTrusted && PathPolicy.evaluate(request.target, true).allowed
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) {
                "allowed: writes need trust and a safe path"
            } else {
                "denied: writes need trust and a safe path"
            },
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: writes need trust and a safe path"
}

/**
 * Sandbox rule for network: network needs a named host.
 * Requires the network capability to be granted first.
 */
public object NetworkSandboxRule {
    public val resource: SandboxResource = SandboxResource.NETWORK
    public val requiredCapability: CapabilityKind = CapabilityKind.NETWORK

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.target.contains(".")
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: network needs a named host" else "denied: network needs a named host",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: network needs a named host"
}

/**
 * Sandbox rule for process: processes need trust and a gesture.
 * Requires the process capability to be granted first.
 */
public object ProcessSandboxRule {
    public val resource: SandboxResource = SandboxResource.PROCESS
    public val requiredCapability: CapabilityKind = CapabilityKind.PROCESS

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = context.workspaceTrusted && context.userGesture && request.count >= 0
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) {
                "allowed: processes need trust and a gesture"
            } else {
                "denied: processes need trust and a gesture"
            },
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: processes need trust and a gesture"
}

/**
 * Sandbox rule for environment: environment names are allowlisted by shape.
 * Requires the environment capability to be granted first.
 */
public object EnvironmentSandboxRule {
    public val resource: SandboxResource = SandboxResource.ENVIRONMENT
    public val requiredCapability: CapabilityKind = CapabilityKind.ENVIRONMENT

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.target.all { it.isUpperCase() || it.isDigit() || it == '_' }
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) {
                "allowed: environment names are allowlisted by shape"
            } else {
                "denied: environment names are allowlisted by shape"
            },
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: environment names are allowlisted by shape"
}

/**
 * Sandbox rule for clipboard: clipboard needs a gesture.
 * Requires the clipboard capability to be granted first.
 */
public object ClipboardSandboxRule {
    public val resource: SandboxResource = SandboxResource.CLIPBOARD
    public val requiredCapability: CapabilityKind = CapabilityKind.CLIPBOARD

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = context.userGesture && request.byteCount >= 0L
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: clipboard needs a gesture" else "denied: clipboard needs a gesture",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: clipboard needs a gesture"
}

/**
 * Sandbox rule for secret: secrets need trust and a gesture.
 * Requires the secret read capability to be granted first.
 */
public object SecretSandboxRule {
    public val resource: SandboxResource = SandboxResource.SECRET
    public val requiredCapability: CapabilityKind = CapabilityKind.SECRET_READ

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = context.workspaceTrusted && context.userGesture && request.target.isNotBlank()
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: secrets need trust and a gesture" else "denied: secrets need trust and a gesture",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: secrets need trust and a gesture"
}

/**
 * Sandbox rule for cpu time: cpu slices are bounded.
 * Requires the preview render capability to be granted first.
 */
public object CpuTimeSandboxRule {
    public val resource: SandboxResource = SandboxResource.CPU_TIME
    public val requiredCapability: CapabilityKind = CapabilityKind.PREVIEW_RENDER

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.millis in 0..10_000L
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: cpu slices are bounded" else "denied: cpu slices are bounded",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: cpu slices are bounded"
}

/**
 * Sandbox rule for memory: allocations are bounded.
 * Requires the preview render capability to be granted first.
 */
public object MemorySandboxRule {
    public val resource: SandboxResource = SandboxResource.MEMORY
    public val requiredCapability: CapabilityKind = CapabilityKind.PREVIEW_RENDER

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.byteCount in 0..268_435_456L
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: allocations are bounded" else "denied: allocations are bounded",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: allocations are bounded"
}

/**
 * Sandbox rule for thread: thread spawns are bounded.
 * Requires the process capability to be granted first.
 */
public object ThreadSandboxRule {
    public val resource: SandboxResource = SandboxResource.THREAD
    public val requiredCapability: CapabilityKind = CapabilityKind.PROCESS

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.count in 0..32
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: thread spawns are bounded" else "denied: thread spawns are bounded",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: thread spawns are bounded"
}

/**
 * Sandbox rule for socket: sockets need a host:port target.
 * Requires the network capability to be granted first.
 */
public object SocketSandboxRule {
    public val resource: SandboxResource = SandboxResource.SOCKET
    public val requiredCapability: CapabilityKind = CapabilityKind.NETWORK

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.target.contains(":")
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: sockets need a host:port target" else "denied: sockets need a host:port target",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: sockets need a host:port target"
}

/**
 * Sandbox rule for dns: dns lookups name a host.
 * Requires the network capability to be granted first.
 */
public object DnsSandboxRule {
    public val resource: SandboxResource = SandboxResource.DNS
    public val requiredCapability: CapabilityKind = CapabilityKind.NETWORK

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.target.isNotBlank()
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: dns lookups name a host" else "denied: dns lookups name a host",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: dns lookups name a host"
}

/**
 * Sandbox rule for reflection: reflection needs a trusted tier.
 * Requires the native code capability to be granted first.
 */
public object ReflectionSandboxRule {
    public val resource: SandboxResource = SandboxResource.REFLECTION
    public val requiredCapability: CapabilityKind = CapabilityKind.NATIVE_CODE

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = context.tier == SandboxTier.TRUSTED && request.target.isNotBlank()
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: reflection needs a trusted tier" else "denied: reflection needs a trusted tier",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: reflection needs a trusted tier"
}

/**
 * Sandbox rule for native library: native libraries need trust.
 * Requires the native code capability to be granted first.
 */
public object NativeLibrarySandboxRule {
    public val resource: SandboxResource = SandboxResource.NATIVE_LIBRARY
    public val requiredCapability: CapabilityKind = CapabilityKind.NATIVE_CODE

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = context.tier == SandboxTier.TRUSTED && context.workspaceTrusted && request.target.isNotBlank()
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: native libraries need trust" else "denied: native libraries need trust",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: native libraries need trust"
}

/**
 * Sandbox rule for temp file: temp files use safe names.
 * Requires the write files capability to be granted first.
 */
public object TempFileSandboxRule {
    public val resource: SandboxResource = SandboxResource.TEMP_FILE
    public val requiredCapability: CapabilityKind = CapabilityKind.WRITE_FILES

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = !PathPolicy.isSensitive(request.target)
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: temp files use safe names" else "denied: temp files use safe names",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: temp files use safe names"
}

/**
 * Sandbox rule for ipc: ipc payloads are bounded.
 * Requires the commands capability to be granted first.
 */
public object IpcSandboxRule {
    public val resource: SandboxResource = SandboxResource.IPC
    public val requiredCapability: CapabilityKind = CapabilityKind.COMMANDS

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.byteCount in 0..1_048_576L
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: ipc payloads are bounded" else "denied: ipc payloads are bounded",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: ipc payloads are bounded"
}

/**
 * Sandbox rule for timer: timers are not sub-millisecond loops.
 * Requires the notifications capability to be granted first.
 */
public object TimerSandboxRule {
    public val resource: SandboxResource = SandboxResource.TIMER
    public val requiredCapability: CapabilityKind = CapabilityKind.NOTIFICATIONS

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.millis >= 1L
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) {
                "allowed: timers are not sub-millisecond loops"
            } else {
                "denied: timers are not sub-millisecond loops"
            },
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: timers are not sub-millisecond loops"
}

/**
 * Sandbox rule for random: random draws are bounded.
 * Requires the telemetry capability to be granted first.
 */
public object RandomSandboxRule {
    public val resource: SandboxResource = SandboxResource.RANDOM
    public val requiredCapability: CapabilityKind = CapabilityKind.TELEMETRY

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.count in 0..10_000
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: random draws are bounded" else "denied: random draws are bounded",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: random draws are bounded"
}

/**
 * Sandbox rule for locale: locale reads are always safe.
 * Requires the settings capability to be granted first.
 */
public object LocaleSandboxRule {
    public val resource: SandboxResource = SandboxResource.LOCALE
    public val requiredCapability: CapabilityKind = CapabilityKind.SETTINGS

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.count >= 0
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: locale reads are always safe" else "denied: locale reads are always safe",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: locale reads are always safe"
}

/**
 * Sandbox rule for system info: system info is coarse only.
 * Requires the environment capability to be granted first.
 */
public object SystemInfoSandboxRule {
    public val resource: SandboxResource = SandboxResource.SYSTEM_INFO
    public val requiredCapability: CapabilityKind = CapabilityKind.ENVIRONMENT

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        if (requiredCapability !in context.granted) {
            return SandboxDecision(false, "capability.missing", requiredCapability.name)
        }
        val allowed = request.count in 0..16
        return SandboxDecision(
            allowed,
            "sandbox." + resource.name.lowercase(),
            if (allowed) "allowed: system info is coarse only" else "denied: system info is coarse only",
        )
    }

    public fun describe(): String = resource.name + " requires " + requiredCapability.name +
        "; rule: system info is coarse only"
}

/** Dispatches a request to its per-resource rule, then quota. */
public class SandboxEngine(private val quotaTracker: QuotaTracker, private val audit: SandboxAudit = SandboxAudit()) {
    private val rules: Map<
        SandboxResource,
        (SandboxRequest, SandboxContext) -> SandboxDecision,
        > = mapOf(
        SandboxResource.FILE_READ to { req, ctx -> FileReadSandboxRule.evaluate(req, ctx) },
        SandboxResource.FILE_WRITE to { req, ctx -> FileWriteSandboxRule.evaluate(req, ctx) },
        SandboxResource.NETWORK to { req, ctx -> NetworkSandboxRule.evaluate(req, ctx) },
        SandboxResource.PROCESS to { req, ctx -> ProcessSandboxRule.evaluate(req, ctx) },
        SandboxResource.ENVIRONMENT to { req, ctx -> EnvironmentSandboxRule.evaluate(req, ctx) },
        SandboxResource.CLIPBOARD to { req, ctx -> ClipboardSandboxRule.evaluate(req, ctx) },
        SandboxResource.SECRET to { req, ctx -> SecretSandboxRule.evaluate(req, ctx) },
        SandboxResource.CPU_TIME to { req, ctx -> CpuTimeSandboxRule.evaluate(req, ctx) },
        SandboxResource.MEMORY to { req, ctx -> MemorySandboxRule.evaluate(req, ctx) },
        SandboxResource.THREAD to { req, ctx -> ThreadSandboxRule.evaluate(req, ctx) },
        SandboxResource.SOCKET to { req, ctx -> SocketSandboxRule.evaluate(req, ctx) },
        SandboxResource.DNS to { req, ctx -> DnsSandboxRule.evaluate(req, ctx) },
        SandboxResource.REFLECTION to { req, ctx -> ReflectionSandboxRule.evaluate(req, ctx) },
        SandboxResource.NATIVE_LIBRARY to { req, ctx -> NativeLibrarySandboxRule.evaluate(req, ctx) },
        SandboxResource.TEMP_FILE to { req, ctx -> TempFileSandboxRule.evaluate(req, ctx) },
        SandboxResource.IPC to { req, ctx -> IpcSandboxRule.evaluate(req, ctx) },
        SandboxResource.TIMER to { req, ctx -> TimerSandboxRule.evaluate(req, ctx) },
        SandboxResource.RANDOM to { req, ctx -> RandomSandboxRule.evaluate(req, ctx) },
        SandboxResource.LOCALE to { req, ctx -> LocaleSandboxRule.evaluate(req, ctx) },
        SandboxResource.SYSTEM_INFO to { req, ctx -> SystemInfoSandboxRule.evaluate(req, ctx) },
    )

    public fun evaluate(request: SandboxRequest, context: SandboxContext): SandboxDecision {
        val rule = rules[request.resource]
        val ruleDecision = if (rule == null) {
            SandboxDecision(false, "sandbox.unknown", request.resource.name)
        } else {
            rule(request, context)
        }
        val decision = if (!ruleDecision.allowed) ruleDecision else quotaTracker.check(request)
        if (decision.allowed) quotaTracker.record(request)
        audit.record(request, decision)
        return decision
    }

    public fun audit(): SandboxAudit = audit

    public fun usageSummary(): String = quotaTracker.usageSummary()
}

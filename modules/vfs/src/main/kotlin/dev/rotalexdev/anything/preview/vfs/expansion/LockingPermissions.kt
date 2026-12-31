package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Locking and access control. [LockManager] provides shared/exclusive
 * leases over paths (subtree-aware) with logical-time expiry and deadlock
 * detection over a wait-for graph. [AclVfs] enforces per-path rules for a
 * principal; [LockingVfs] vetoes writes to paths locked by someone else.
 */

public enum class LockMode(public val label: String) {
    SHARED("shared"),
    EXCLUSIVE("exclusive"),
    ;

    public fun conflictsWith(other: LockMode): Boolean = this == EXCLUSIVE || other == EXCLUSIVE
}

/** One held lock lease. */
public data class LockLease(
    public val id: Long,
    public val path: VPath,
    public val owner: String,
    public val mode: LockMode,
    public val acquiredTick: Long,
    public val expiresTick: Long,
) {
    public fun isExpired(now: Long): Boolean = expiresTick in 0..now

    public fun describe(): String = "lock #$id ${mode.label} $path by $owner (t=$acquiredTick..$expiresTick)"
}

/**
 * Lease manager. A lock on a directory covers its subtree. Acquisition is
 * non-blocking: conflicts return null (or throw via [acquireOrThrow]);
 * callers decide whether to wait, and [wouldDeadlock] checks a wait-for
 * edge before they do.
 */
public class LockManager(private val clock: LogicalClock = LogicalClock()) {
    private val leases = LinkedHashMap<Long, LockLease>()
    private var nextId: Long = 1

    public fun acquire(
        path: VPath,
        owner: String,
        mode: LockMode = LockMode.EXCLUSIVE,
        ttlTicks: Long = -1,
    ): LockLease? {
        synchronized(this) {
            purgeExpiredLocked()
            val conflict = leases.values.any { existing ->
                existing.owner != owner &&
                    PathAlgebra.overlaps(existing.path, path) &&
                    existing.mode.conflictsWith(mode)
            }
            if (conflict) return null
            val now = clock.tick()
            val lease = LockLease(
                id = nextId++,
                path = path,
                owner = owner,
                mode = mode,
                acquiredTick = now,
                expiresTick = if (ttlTicks < 0) -1 else now + ttlTicks,
            )
            leases[lease.id] = lease
            return lease
        }
    }

    public fun acquireOrThrow(
        path: VPath,
        owner: String,
        mode: LockMode = LockMode.EXCLUSIVE,
        ttlTicks: Long = -1,
    ): LockLease = acquire(path, owner, mode, ttlTicks)
        ?: throw VfsException("LOCKED at $path: held by ${holderOf(path)?.owner}")

    public fun release(id: Long): Boolean = synchronized(this) { leases.remove(id) != null }

    public fun releaseAll(owner: String): Int = synchronized(this) {
        val mine = leases.values.filter { it.owner == owner }.map { it.id }
        mine.forEach { leases.remove(it) }
        mine.size
    }

    /** Extends a lease; returns the updated lease or null when gone/expired. */
    public fun renew(id: Long, ttlTicks: Long): LockLease? = synchronized(this) {
        purgeExpiredLocked()
        val existing = leases[id] ?: return null
        val renewed = existing.copy(expiresTick = clock.now() + ttlTicks)
        leases[id] = renewed
        renewed
    }

    public fun holderOf(path: VPath): LockLease? = synchronized(this) {
        purgeExpiredLocked()
        leases.values.firstOrNull { PathAlgebra.isSelfOrAncestor(it.path, path) }
    }

    public fun isLocked(path: VPath, forOwner: String? = null): Boolean = synchronized(this) {
        purgeExpiredLocked()
        leases.values.any {
            it.owner != forOwner &&
                it.mode == LockMode.EXCLUSIVE &&
                PathAlgebra.isSelfOrAncestor(it.path, path)
        }
    }

    public fun locks(): List<LockLease> = synchronized(this) {
        purgeExpiredLocked()
        leases.values.toList()
    }

    public fun locksOf(owner: String): List<LockLease> = locks().filter { it.owner == owner }

    /**
     * True when [waiter] waiting for a lock held by [holder] would close a
     * cycle in the wait-for graph built from [waitingOn] edges.
     */
    public fun wouldDeadlock(waiter: String, holder: String, waitingOn: Map<String, String>): Boolean {
        var cursor: String? = holder
        val seen = HashSet<String>()
        while (cursor != null) {
            if (cursor == waiter) return true
            if (!seen.add(cursor)) return true
            cursor = waitingOn[cursor]
        }
        return false
    }

    public fun purgeExpired(): Int = synchronized(this) { purgeExpiredLocked() }

    private fun purgeExpiredLocked(): Int {
        val now = clock.now()
        val expired = leases.values.filter { it.isExpired(now) }.map { it.id }
        expired.forEach { leases.remove(it) }
        return expired.size
    }
}

/**
 * Locking wrapper for one [owner]: writes/deletes/moves to paths locked
 * exclusively by others are vetoed. [withLock] scopes an exclusive lease
 * around a block.
 */
public class LockingVfs(delegate: VirtualFileSystem, public val locks: LockManager, public val owner: String) :
    PolicyVfs(delegate) {
    override fun beforeOperation(operation: VfsOperation, path: VPath, sizeBytes: Long) {
        if (operation.mutating && locks.isLocked(path, forOwner = owner)) {
            veto(
                VfsErrorKind.LOCKED,
                path,
                "locked by ${locks.holderOf(path)?.owner}",
            )
        }
    }

    public fun <T> withLock(path: VPath, mode: LockMode = LockMode.EXCLUSIVE, ttlTicks: Long = -1, block: () -> T): T {
        val lease = locks.acquireOrThrow(path, owner, mode, ttlTicks)
        try {
            return block()
        } finally {
            locks.release(lease.id)
        }
    }

    override fun capabilities(): VfsCapabilities = VfsCapabilities.FULL.copy(supportsLocking = true)
}

public enum class AclEffect(public val label: String) {
    ALLOW("allow"),
    DENY("deny"),
}

/**
 * One ACL rule: [effect] for [operations] on paths matching [glob], for a
 * principal id, a `group:name`, or `*` for everyone. First match wins;
 * when nothing matches, [AclVfs.defaultEffect] applies.
 */
public data class AclRule(
    public val subject: String,
    public val glob: ExtendedGlob,
    public val operations: Set<VfsOperation>,
    public val effect: AclEffect,
    public val label: String = "",
) {
    public fun matches(principal: Principal, operation: VfsOperation, path: VPath): Boolean {
        if (operation !in operations) return false
        if (!glob.matches(path)) return false
        return when {
            subject == "*" -> true
            subject.startsWith("group:") -> subject.drop(6) in principal.groups
            else -> subject == principal.id
        }
    }

    public fun describe(): String = "${effect.label} $subject ${operations.joinToString(",") { it.label }} " +
        "on ${glob.source}" + if (label.isNotEmpty()) " ($label)" else ""

    public companion object {
        public fun allowAll(subject: String, glob: String): AclRule = AclRule(
            subject = subject,
            glob = ExtendedGlob(glob),
            operations = VfsOperation.entries.toSet(),
            effect = AclEffect.ALLOW,
        )

        public fun readOnly(subject: String, glob: String): AclRule = AclRule(
            subject = subject,
            glob = ExtendedGlob(glob),
            operations = VfsOperation.READ_ONLY.toSet(),
            effect = AclEffect.ALLOW,
        )

        public fun denyWrites(subject: String, glob: String): AclRule = AclRule(
            subject = subject,
            glob = ExtendedGlob(glob),
            operations = VfsOperation.MUTATING.toSet(),
            effect = AclEffect.DENY,
        )
    }
}

/** ACL decision with the rule that made it, for explainable denials. */
public data class AclDecision(
    public val allowed: Boolean,
    public val rule: AclRule?,
    public val operation: VfsOperation,
    public val path: VPath,
) {
    public fun explain(): String = when {
        rule != null -> "${operation.label} $path: ${if (allowed) "allowed" else "denied"} by ${rule.describe()}"
        allowed -> "${operation.label} $path: allowed by default"
        else -> "${operation.label} $path: denied by default (no rule matched)"
    }
}

/** ACL-enforcing wrapper for one [principal]. System principal bypasses. */
public class AclVfs(
    delegate: VirtualFileSystem,
    public val principal: Principal,
    rules: List<AclRule>,
    public val defaultEffect: AclEffect = AclEffect.DENY,
) : PolicyVfs(delegate) {
    private val rules: List<AclRule> = rules.toList()
    private var denied: Long = 0

    public val deniedCount: Long get() = synchronized(this) { denied }

    public fun decide(operation: VfsOperation, path: VPath): AclDecision {
        if (principal.isSystem) return AclDecision(true, null, operation, path)
        val rule = rules.firstOrNull { it.matches(principal, operation, path) }
        val allowed = when (rule?.effect ?: defaultEffect) {
            AclEffect.ALLOW -> true
            AclEffect.DENY -> false
        }
        return AclDecision(allowed, rule, operation, path)
    }

    public fun canRead(path: VPath): Boolean = decide(VfsOperation.READ, path).allowed

    public fun canWrite(path: VPath): Boolean = decide(VfsOperation.WRITE, path).allowed

    override fun beforeOperation(operation: VfsOperation, path: VPath, sizeBytes: Long) {
        val decision = decide(operation, path)
        if (!decision.allowed) {
            synchronized(this) { denied++ }
            veto(VfsErrorKind.PERMISSION_DENIED, path, decision.explain())
        }
    }

    override fun list(path: VPath): List<dev.rotalexdev.anything.preview.vfs.VfsStat> = super.list(path).filter { canRead(it.path) }

    override fun walk(root: VPath): List<dev.rotalexdev.anything.preview.vfs.VfsStat> = delegate.walk(root).filter { canRead(it.path) }
}

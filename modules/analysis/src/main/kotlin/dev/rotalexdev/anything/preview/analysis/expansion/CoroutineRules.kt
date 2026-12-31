package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * coroutines rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * GlobalScope coroutines are not tied to any lifecycle.
 */
public class CoroutineGlobalScopeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-global-scope",
        code = "COROUTINE_GLOBAL_SCOPE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "GlobalScope",
        description = "GlobalScope coroutines are not tied to any lifecycle.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "GlobalScope.launch {}",
        goodExample = "viewModelScope.launch {}",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "GlobalScope leaks coroutines")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bGlobalScope\\b")
    }
}

/**
 * runBlocking blocks the thread and can deadlock.
 */
public class CoroutineRunBlockingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-run-blocking",
        code = "COROUTINE_RUN_BLOCKING",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "runBlocking",
        description = "runBlocking blocks the thread and can deadlock.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "runBlocking { }",
        goodExample = "suspend function or lifecycleScope",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "runBlocking blocks the calling thread")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\brunBlocking\\s*\\{")
    }
}

/**
 * Thread.sleep blocks a dispatcher thread; use delay.
 */
public class CoroutineThreadSleepRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-thread-sleep",
        code = "COROUTINE_THREAD_SLEEP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Thread.sleep in coroutine code",
        description = "Thread.sleep blocks a dispatcher thread; use delay.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "Thread.sleep(100)",
        goodExample = "delay(100)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Thread.sleep blocks a dispatcher thread")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Thread\\.sleep\\s*\\(")
    }
}

/**
 * IO work on Dispatchers.Main janks the UI.
 */
public class CoroutineDispatchersMainIoRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-dispatchers-main-io",
        code = "COROUTINE_DISPATCHERS_MAIN_IO",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Dispatchers.Main for IO",
        description = "IO work on Dispatchers.Main janks the UI.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "withContext(Dispatchers.Main) { file.read() }",
        goodExample = "Dispatchers.IO",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Verify no IO inside Dispatchers.Main block")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("withContext\\s*\\(\\s*Dispatchers\\.Main\\s*\\)")
    }
}

/**
 * Unconfined dispatcher resumes on arbitrary threads; rarely correct.
 */
public class CoroutineDispatchersUnconfinedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-dispatchers-unconfined",
        code = "COROUTINE_DISPATCHERS_UNCONFINED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Dispatchers.Unconfined",
        description = "Unconfined dispatcher resumes on arbitrary threads; rarely correct.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "launch(Dispatchers.Unconfined)",
        goodExample = "launch(Dispatchers.Default)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Unconfined dispatcher resumes anywhere")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Dispatchers\\.Unconfined")
    }
}

/**
 * async whose Deferred is never awaited swallows exceptions.
 */
public class CoroutineAsyncNoAwaitRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-async-no-await",
        code = "COROUTINE_ASYNC_NO_AWAIT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "async without await",
        description = "async whose Deferred is never awaited swallows exceptions.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "scope.async { load() }",
        goodExample = "await() or launch",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val asyncCount = Regex("""\.async\s*\{""").findAll(masked).count()
        val awaitCount = Regex("""\.await\s*\(""").findAll(masked).count() +
            Regex("""awaitAll\s*\(""").findAll(masked).count()
        if (asyncCount > awaitCount) {
            context.reportAt(
                descriptor,
                ".async",
                "async without matching await swallows exceptions",
            )
        }
    }
}

/**
 * Launching coroutines in init makes construction do async work invisibly.
 */
public class CoroutineLaunchInInitRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-launch-in-init",
        code = "COROUTINE_LAUNCH_IN_INIT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "launch in init",
        description = "Launching coroutines in init makes construction do async work invisibly.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "init { scope.launch { load() } }",
        goodExample = "explicit start() or Flow",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Coroutine launched from init block")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("init\\s*\\{[^}]*\\.launch\\s*\\{")
    }
}

/**
 * Catching CancellationException breaks structured cancellation unless rethrown.
 */
public class CoroutineCatchCancellationRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-catch-cancellation",
        code = "COROUTINE_CATCH_CANCELLATION",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.KOTLIN,
        title = "Catching CancellationException",
        description = "Catching CancellationException breaks structured cancellation unless rethrown.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "catch (e: CancellationException) {}",
        goodExample = "rethrow CancellationException",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""catch\s*\(\s*\w+\s*:\s*CancellationException\s*\)\s*\{([^}]*)\}""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            if ("throw" !in match.groupValues[1]) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "CancellationException caught without rethrow",
                )
            }
        }
    }
}

/**
 * Catching Exception in launch also catches CancellationException.
 */
public class CoroutineCatchGenericInLaunchRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-catch-generic-in-launch",
        code = "COROUTINE_CATCH_GENERIC_IN_LAUNCH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Generic catch in launch",
        description = "Catching Exception in launch also catches CancellationException.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "launch { try {} catch (e: Exception) {} }",
        goodExample = "catch specific or rethrow cancellation",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Generic catch in launch catches cancellation")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("launch\\s*\\{[^}]*catch\\s*\\(\\s*\\w+\\s*:\\s*Exception\\s*\\)")
    }
}

/**
 * Sibling coroutines failing together may need supervisorScope.
 */
public class CoroutineSupervisorMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-supervisor-missing",
        code = "COROUTINE_SUPERVISOR_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "SupervisorJob missing",
        description = "Sibling coroutines failing together may need supervisorScope.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "coroutineScope { launch{}; launch{} }",
        goodExample = "supervisorScope when independent",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "coroutineScope cancels siblings on failure; verify intent (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bcoroutineScope\\s*\\{")
    }
}

/**
 * Stored Job that is never cancelled leaks work.
 */
public class CoroutineJobNotCancelledRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-job-not-cancelled",
        code = "COROUTINE_JOB_NOT_CANCELLED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Job never cancelled",
        description = "Stored Job that is never cancelled leaks work.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "val job = scope.launch {}",
        goodExample = "cancel in onCleared/onDestroy",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if (Regex("""val\s+\w*[Jj]ob\s*=""").containsMatchIn(masked) &&
            ".cancel(" !in masked
        ) {
            context.reportFile(descriptor, "Stored Job is never cancelled in this file")
        }
    }
}

/**
 * collect in Activity without repeatOnLifecycle wastes work in background.
 */
public class CoroutineFlowCollectNoLifecycleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-flow-collect-no-lifecycle",
        code = "COROUTINE_FLOW_COLLECT_NO_LIFECYCLE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Flow collected without lifecycle",
        description = "collect in Activity without repeatOnLifecycle wastes work in background.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "lifecycleScope.launch { flow.collect {} }",
        goodExample = "repeatOnLifecycle(STARTED)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val inUi = "Activity" in masked || "Fragment" in masked
        if (".collect" in masked && "repeatOnLifecycle" !in masked && inUi) {
            context.reportAt(
                descriptor,
                ".collect",
                "Flow collected in UI without repeatOnLifecycle",
            )
        }
    }
}

/**
 * Exposing MutableStateFlow lets UI mutate state; expose StateFlow.
 */
public class CoroutineStateflowValueSetRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-stateflow-value-set",
        code = "COROUTINE_STATEFLOW_VALUE_SET",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "StateFlow value set from UI",
        description = "Exposing MutableStateFlow lets UI mutate state; expose StateFlow.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "val state = MutableStateFlow(...) public",
        goodExample = "private mutable + public StateFlow",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "MutableStateFlow exposed publicly")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("(?m)^\\s*(public\\s+)?val\\s+\\w+\\s*[:=][^\\n]*MutableStateFlow")
    }
}

/**
 * replay > 0 on SharedFlow can deliver stale events; verify.
 */
public class CoroutineSharedFlowReplayRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-shared-flow-replay",
        code = "COROUTINE_SHARED_FLOW_REPLAY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "SharedFlow replay",
        description = "replay > 0 on SharedFlow can deliver stale events; verify.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "MutableSharedFlow(replay = 1)",
        goodExample = "replay = 0 for events",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SharedFlow with replay delivers stale events")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("MutableSharedFlow\\s*\\([^)]*replay\\s*=\\s*[1-9]")
    }
}

/**
 * UNLIMITED channel buffers without bound and can OOM.
 */
public class CoroutineChannelUnlimitedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-channel-unlimited",
        code = "COROUTINE_CHANNEL_UNLIMITED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Unlimited channel",
        description = "UNLIMITED channel buffers without bound and can OOM.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "Channel(UNLIMITED)",
        goodExample = "bounded capacity with overflow policy",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Unlimited channel can grow without bound")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Channel\\s*\\([^)]*UNLIMITED")
    }
}

/**
 * Switching dispatchers per iteration is wasteful; hoist the block.
 */
public class CoroutineWithContextLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-with-context-loop",
        code = "COROUTINE_WITH_CONTEXT_LOOP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "withContext in loop",
        description = "Switching dispatchers per iteration is wasteful; hoist the block.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "for (...) withContext(IO) {}",
        goodExample = "withContext(IO) { for (...) }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "withContext inside a loop")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*withContext\\s*\\(")
    }
}

/**
 * delay(0) is a yield in disguise; use yield() to say so.
 */
public class CoroutineDelayZeroRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-delay-zero",
        code = "COROUTINE_DELAY_ZERO",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "delay(0)",
        description = "delay(0) is a yield in disguise; use yield() to say so.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "delay(0)",
        goodExample = "yield()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "delay(0) should be yield()")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bdelay\\s*\\(\\s*0\\s*\\)")
    }
}

/**
 * delay over 60s in UI code suggests polling that should be event-driven.
 */
public class CoroutineDelayLongRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-delay-long",
        code = "COROUTINE_DELAY_LONG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Very long delay",
        description = "delay over 60s in UI code suggests polling that should be event-driven.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "delay(120_000)",
        goodExample = "observe state instead of polling",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Long delay; verify polling is intended")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bdelay\\s*\\(\\s*(\\d[\\d_]*)\\s*\\)")
    }
}

/**
 * Suspending network calls without withTimeout can hang forever.
 */
public class CoroutineTimeoutMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-timeout-missing",
        code = "COROUTINE_TIMEOUT_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Network without timeout",
        description = "Suspending network calls without withTimeout can hang forever.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "api.load() without timeout",
        goodExample = "withTimeout(10_000) { api.load() }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val networkCalls = listOf(".execute()", "api.", "service.", "client.")
        val hasNetwork = networkCalls.any { it in masked }
        if (hasNetwork && "withTimeout" !in masked && "suspend" in masked) {
            context.reportFile(
                descriptor,
                "Suspending network-like calls without withTimeout in this file",
            )
        }
    }
}

/**
 * Calling suspend functions from callbacks needs a scope; verify lifecycle.
 */
public class CoroutineSuspendInCallbackRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-suspend-in-callback",
        code = "COROUTINE_SUSPEND_IN_CALLBACK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Suspend call in callback",
        description = "Calling suspend functions from callbacks needs a scope; verify lifecycle.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "onClick { load() } suspend",
        goodExample = "scope.launch { load() }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 10) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many suspend functions; check call-site scopes (" + matches.size + " occurrences, limit 10)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bsuspend\\s+fun\\b")
    }
}

/**
 * Tests touching Dispatchers.Main need a test dispatcher set.
 */
public class CoroutineMainDispatcherInTestRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-main-dispatcher-in-test",
        code = "COROUTINE_MAIN_DISPATCHER_IN_TEST",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Dispatchers.Main in test",
        description = "Tests touching Dispatchers.Main need a test dispatcher set.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "Dispatchers.Main in test",
        goodExample = "Dispatchers.setMain(testDispatcher)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        if ("Dispatchers.Main" in file.text && "setMain" !in file.text) {
            context.reportAt(
                descriptor,
                "Dispatchers.Main",
                "Test uses Dispatchers.Main without setMain",
            )
        }
    }
}

/**
 * runBlocking in tests hides virtual-time control; use runTest.
 */
public class CoroutineRunTestMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-run-test-missing",
        code = "COROUTINE_RUN_TEST_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "runBlocking in test",
        description = "runBlocking in tests hides virtual-time control; use runTest.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "@Test fun x() = runBlocking {}",
        goodExample = "@Test fun x() = runTest {}",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        if ("runBlocking" in file.text) {
            context.reportAt(
                descriptor,
                "runBlocking",
                "Use runTest instead of runBlocking in tests",
            )
        }
    }
}

/**
 * Root launch exceptions crash the app; install a handler or supervisor.
 */
public class CoroutineExceptionHandlerMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-exception-handler-missing",
        code = "COROUTINE_EXCEPTION_HANDLER_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "No CoroutineExceptionHandler",
        description = "Root launch exceptions crash the app; install a handler or supervisor.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "CoroutineScope(Dispatchers.Main)",
        goodExample = "scope with CoroutineExceptionHandler",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Scope without exception handler or supervisor")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("CoroutineScope\\s*\\(\\s*Dispatchers\\.\\w+\\s*\\)")
    }
}

/**
 * Passing a Job in context breaks parent-child cancellation.
 */
public class CoroutineJobInContextRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "coroutine-job-in-context",
        code = "COROUTINE_JOB_IN_CONTEXT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Job in coroutine context",
        description = "Passing a Job in context breaks parent-child cancellation.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "launch(Job()) {}",
        goodExample = "launch { } with structured concurrency",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Job() in context breaks structured concurrency")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("launch\\s*\\(\\s*Job\\s*\\(\\s*\\)")
    }
}

/**
 * All coroutines rules in this file.
 */
public fun coroutineRules(): List<ExpansionRule> = listOf(
    CoroutineGlobalScopeRule(),
    CoroutineRunBlockingRule(),
    CoroutineThreadSleepRule(),
    CoroutineDispatchersMainIoRule(),
    CoroutineDispatchersUnconfinedRule(),
    CoroutineAsyncNoAwaitRule(),
    CoroutineLaunchInInitRule(),
    CoroutineCatchCancellationRule(),
    CoroutineCatchGenericInLaunchRule(),
    CoroutineSupervisorMissingRule(),
    CoroutineJobNotCancelledRule(),
    CoroutineFlowCollectNoLifecycleRule(),
    CoroutineStateflowValueSetRule(),
    CoroutineSharedFlowReplayRule(),
    CoroutineChannelUnlimitedRule(),
    CoroutineWithContextLoopRule(),
    CoroutineDelayZeroRule(),
    CoroutineDelayLongRule(),
    CoroutineTimeoutMissingRule(),
    CoroutineSuspendInCallbackRule(),
    CoroutineMainDispatcherInTestRule(),
    CoroutineRunTestMissingRule(),
    CoroutineExceptionHandlerMissingRule(),
    CoroutineJobInContextRule(),
)

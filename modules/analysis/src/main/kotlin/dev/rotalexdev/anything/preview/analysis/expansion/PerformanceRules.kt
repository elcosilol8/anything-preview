package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * performance rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Allocating objects inside a hot loop pressures the GC.
 */
public class PerfAllocInLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-alloc-in-loop",
        code = "PERF_ALLOC_IN_LOOP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Allocation in loop",
        description = "Allocating objects inside a hot loop pressures the GC.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "for (...) { val item = Item() }",
        goodExample = "reuse or hoist allocation",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Allocation inside a loop")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*=\\s*[A-Z]\\w*\\s*\\(")
    }
}

/**
 * String.format is slow; use templates or StringBuilder.
 */
public class PerfStringFormatInLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-string-format-in-loop",
        code = "PERF_STRING_FORMAT_IN_LOOP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "String.format in loop",
        description = "String.format is slow; use templates or StringBuilder.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "for (...) String.format(...)",
        goodExample = "template or builder",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String.format inside a loop")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*String\\.format")
    }
}

/**
 * Compiling Regex per iteration is expensive.
 */
public class PerfRegexInLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-regex-in-loop",
        code = "PERF_REGEX_IN_LOOP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Regex compiled in loop",
        description = "Compiling Regex per iteration is expensive.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "for (...) Regex(p)",
        goodExample = "hoist the Regex",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Regex compiled inside a loop")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*Regex\\s*\\(")
    }
}

/**
 * BitmapFactory.decode* on the UI thread janks; decode off-main or use an image loader.
 */
public class PerfBitmapDecodeMainRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-bitmap-decode-main",
        code = "PERF_BITMAP_DECODE_MAIN",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Bitmap decode on main thread",
        description = "BitmapFactory.decode* on the UI thread janks; decode off-main or use an image loader.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "BitmapFactory.decodeFile(path) in onCreate",
        goodExample = "coil/glide or IO dispatcher",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Bitmap decode should be off the main thread")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("BitmapFactory\\.decode\\w*\\s*\\(")
    }
}

/**
 * File reads in Activity/Fragment code block the main thread.
 */
public class PerfIoOnMainRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-io-on-main",
        code = "PERF_IO_ON_MAIN",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "File IO in UI code",
        description = "File reads in Activity/Fragment code block the main thread.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "File(path).readText() in onCreate",
        goodExample = "IO dispatcher or repository",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("Activity" !in masked && "Fragment" !in masked) return
        for (call in IO_CALLS) {
            context.checkCancelled()
            var index = masked.indexOf(call)
            while (index >= 0) {
                context.report(
                    descriptor,
                    file.span(index, index + call.length),
                    "Possible main-thread IO: $call in UI class",
                )
                index = masked.indexOf(call, index + call.length)
            }
        }
    }

    private companion object {
        val IO_CALLS: List<String> = listOf(
            ".readText()",
            ".readBytes()",
            "FileInputStream(",
            "openFileInput(",
            ".bufferedReader()",
        )
    }
}

/**
 * Network APIs in UI classes risk NetworkOnMainThreadException.
 */
public class PerfNetworkOnMainRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-network-on-main",
        code = "PERF_NETWORK_ON_MAIN",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.PERFORMANCE,
        title = "Network call pattern in UI",
        description = "Network APIs in UI classes risk NetworkOnMainThreadException.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "URL(url).openStream() in Activity",
        goodExample = "repository with IO dispatcher",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Network call; ensure it is off the main thread")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.openStream\\s*\\(\\)|\\.openConnection\\s*\\(\\)")
    }
}

/**
 * synchronized blocks contend under load; consider confinement or atomics.
 */
public class PerfSynchronizedHotRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-synchronized-hot",
        code = "PERF_SYNCHRONIZED_HOT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "synchronized on hot path",
        description = "synchronized blocks contend under load; consider confinement or atomics.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "synchronized(lock) in getter",
        goodExample = "StateFlow or AtomicReference",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many synchronized blocks; check contention (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bsynchronized\\s*\\(")
    }
}

/**
 * List<Int> boxes every element; use IntArray or primitive collections in hot paths.
 */
public class PerfBoxingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-boxing",
        code = "PERF_BOXING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Boxing in collections",
        description = "List<Int> boxes every element; use IntArray or primitive collections in hot paths.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "val ids: List<Int>",
        goodExample = "val ids: IntArray",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Boxed primitive collections (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\b(List|ArrayList|MutableList)<(Int|Long|Double|Float|Boolean)>")
    }
}

/**
 * Long map/filter chains allocate intermediate lists; consider asSequence for large data.
 */
public class PerfSequenceMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-sequence-missing",
        code = "PERF_SEQUENCE_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Long collection chain",
        description = "Long map/filter chains allocate intermediate lists; consider asSequence for large data.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "list.map{}.filter{}.map{}",
        goodExample = "list.asSequence().map{}.filter{}.toList()",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Long collection chain; consider sequences")
        }
    }

    private companion object {
        val PATTERN: Regex =
            Regex("\\.(map|filter)\\s*\\{[^}]*\\}\\s*\\.(map|filter)\\s*\\{[^}]*\\}\\s*\\.(map|filter)\\s*\\{")
    }
}

/**
 * Sorting inside a loop is quadratic waste; sort once outside.
 */
public class PerfSortInLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-sort-in-loop",
        code = "PERF_SORT_IN_LOOP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Sort inside loop",
        description = "Sorting inside a loop is quadratic waste; sort once outside.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "for (...) list.sorted()",
        goodExample = "sort before the loop",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Sort inside a loop")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*\\.sorted\\w*\\s*\\(")
    }
}

/**
 * List.contains inside a loop is O(n^2); convert to a Set first.
 */
public class PerfContainsInLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-contains-in-loop",
        code = "PERF_CONTAINS_IN_LOOP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "contains in loop",
        description = "List.contains inside a loop is O(n^2); convert to a Set first.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "for (x in xs) if (x in list)",
        goodExample = "val set = list.toSet()",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Linear contains inside a loop; use a Set")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*\\bin\\s+\\w*[Ll]ist\\b")
    }
}

/**
 * Reflection is slow and breaks under R8 without keep rules.
 */
public class PerfReflectionHotRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-reflection-hot",
        code = "PERF_REFLECTION_HOT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Reflection usage",
        description = "Reflection is slow and breaks under R8 without keep rules.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "method.invoke(obj)",
        goodExample = "direct calls or codegen",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Reflection usage; verify R8 rules and cost")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.invoke\\s*\\(\\s*\\w+\\s*[,)]|getDeclaredMethod|getDeclaredField")
    }
}

/**
 * Double cannot represent decimal money exactly; use BigDecimal or minor units.
 */
public class PerfBigDecimalMoneyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-big-decimal-money",
        code = "PERF_BIG_DECIMAL_MONEY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Double for money",
        description = "Double cannot represent decimal money exactly; use BigDecimal or minor units.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "val price: Double",
        goodExample = "val priceCents: Long",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Money as Double loses precision")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\b(price|cost|amount|balance|total)\\w*\\s*:\\s*Double\\b")
    }
}

/**
 * Exact float equality is unreliable after arithmetic.
 */
public class PerfFloatCompareRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-float-compare",
        code = "PERF_FLOAT_COMPARE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Float equality comparison",
        description = "Exact float equality is unreliable after arithmetic.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "if (ratio == 0.5f)",
        goodExample = "if (abs(ratio - 0.5f) < epsilon)",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Exact floating-point equality")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("==\\s*\\d+\\.\\d+f?\\b|\\b\\w+\\s*==\\s*\\d+\\.\\d+")
    }
}

/**
 * Handler() binds to the current thread Looper and can leak the Activity.
 */
public class PerfHandlerLeakRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-handler-leak",
        code = "PERF_HANDLER_LEAK",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Handler without Looper",
        description = "Handler() binds to the current thread Looper and can leak the Activity.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "val handler = Handler()",
        goodExample = "Handler(Looper.getMainLooper())",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Handler without explicit Looper")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bHandler\\s*\\(\\s*\\)")
    }
}

/**
 * AsyncTask is deprecated and leaks Activities.
 */
public class PerfAsyncTaskRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-async-task",
        code = "PERF_ASYNC_TASK",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "AsyncTask used",
        description = "AsyncTask is deprecated and leaks Activities.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "class LoadTask : AsyncTask<...>",
        goodExample = "coroutines with lifecycleScope",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "AsyncTask is deprecated; use coroutines")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bAsyncTask\\b")
    }
}

/**
 * WakeLock.acquire() without timeout can drain battery forever.
 */
public class PerfWakeLockNoTimeoutRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-wake-lock-no-timeout",
        code = "PERF_WAKE_LOCK_NO_TIMEOUT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "WakeLock without timeout",
        description = "WakeLock.acquire() without timeout can drain battery forever.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "wakeLock.acquire()",
        goodExample = "wakeLock.acquire(timeout)",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "WakeLock acquired without timeout")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.acquire\\s*\\(\\s*\\)")
    }
}

/**
 * requestLocationUpdates without removeUpdates keeps GPS running.
 */
public class PerfLocationUpdatesNoRemoveRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-location-updates-no-remove",
        code = "PERF_LOCATION_UPDATES_NO_REMOVE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Location updates not removed",
        description = "requestLocationUpdates without removeUpdates keeps GPS running.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "requestLocationUpdates(...) alone",
        goodExample = "removeUpdates in onStop",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("requestLocationUpdates" in masked && "removeUpdates" !in masked) {
            context.reportAt(
                descriptor,
                "requestLocationUpdates",
                "Location updates requested but never removed in this file",
            )
        }
    }
}

/**
 * registerListener without unregisterListener keeps sensors powered.
 */
public class PerfSensorListenerNoUnregisterRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-sensor-listener-no-unregister",
        code = "PERF_SENSOR_LISTENER_NO_UNREGISTER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Sensor listener not unregistered",
        description = "registerListener without unregisterListener keeps sensors powered.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "registerListener(...) alone",
        goodExample = "unregisterListener in onPause",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("registerListener" in masked && "unregisterListener" !in masked) {
            context.reportAt(
                descriptor,
                "registerListener",
                "Sensor listener registered but never unregistered in this file",
            )
        }
    }
}

/**
 * registerReceiver without unregisterReceiver leaks the receiver.
 */
public class PerfBroadcastReceiverLeakRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-broadcast-receiver-leak",
        code = "PERF_BROADCAST_RECEIVER_LEAK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Receiver not unregistered",
        description = "registerReceiver without unregisterReceiver leaks the receiver.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "registerReceiver(r, filter) alone",
        goodExample = "unregisterReceiver(r) in onStop",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("registerReceiver" in masked && "unregisterReceiver" !in masked) {
            context.reportAt(
                descriptor,
                "registerReceiver",
                "BroadcastReceiver registered but never unregistered in this file",
            )
        }
    }
}

/**
 * Cursor should be closed with use {} to avoid resource leaks.
 */
public class PerfCursorNotClosedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-cursor-not-closed",
        code = "PERF_CURSOR_NOT_CLOSED",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Cursor not closed",
        description = "Cursor should be closed with use {} to avoid resource leaks.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "val cursor = db.query(...)",
        goodExample = "db.query(...).use { cursor -> }",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if (".query(" in masked && ".use" !in masked && "close()" !in masked) {
            context.reportAt(
                descriptor,
                ".query(",
                "Cursor from query() is never closed in this file",
            )
        }
    }
}

/**
 * Streams should be closed with use {}.
 */
public class PerfStreamNotClosedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-stream-not-closed",
        code = "PERF_STREAM_NOT_CLOSED",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.PERFORMANCE,
        title = "Stream not closed",
        description = "Streams should be closed with use {}.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "val input = FileInputStream(f)",
        goodExample = "FileInputStream(f).use { }",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val opens = Regex("""(FileInputStream|FileOutputStream|BufferedReader|BufferedWriter)\s*\(""")
        for (match in opens.findAll(masked)) {
            context.checkCancelled()
            val window = masked.substring(
                match.range.first,
                minOf(masked.length, match.range.first + 200),
            )
            if (".use" !in window) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Stream opened without use {} closing",
                )
            }
        }
    }
}

/**
 * File over 1000 lines is hard to navigate and review.
 */
public class PerfLargeClassRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-large-class",
        code = "PERF_LARGE_CLASS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Very large file",
        description = "File over 1000 lines is hard to navigate and review.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "1500-line file",
        goodExample = "split by responsibility",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val lines = file.text.lines().size
        if (lines > 1000) {
            context.reportFile(descriptor, "File is $lines lines (limit 1000)")
        }
    }
}

/**
 * More than 7 parameters suggests a parameter object.
 */
public class PerfManyParametersRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "perf-many-parameters",
        code = "PERF_MANY_PARAMETERS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.PERFORMANCE,
        title = "Function with many parameters",
        description = "More than 7 parameters suggests a parameter object.",
        rationale = "This pattern wastes CPU, memory or battery on paths that run often.",
        badExample = "fun f(a,b,c,d,e,f,g,h)",
        goodExample = "fun f(config: Config)",
        extensions = setOf("kt", "java"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""\bfun\s+(\w+)\s*\(([^)]*)\)""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val params = match.groupValues[2].split(',').count { it.isNotBlank() }
            if (params > 7) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Function ${match.groupValues[1]} has $params parameters",
                )
            }
        }
    }
}

/**
 * All performance rules in this file.
 */
public fun performanceRules(): List<ExpansionRule> = listOf(
    PerfAllocInLoopRule(),
    PerfStringFormatInLoopRule(),
    PerfRegexInLoopRule(),
    PerfBitmapDecodeMainRule(),
    PerfIoOnMainRule(),
    PerfNetworkOnMainRule(),
    PerfSynchronizedHotRule(),
    PerfBoxingRule(),
    PerfSequenceMissingRule(),
    PerfSortInLoopRule(),
    PerfContainsInLoopRule(),
    PerfReflectionHotRule(),
    PerfBigDecimalMoneyRule(),
    PerfFloatCompareRule(),
    PerfHandlerLeakRule(),
    PerfAsyncTaskRule(),
    PerfWakeLockNoTimeoutRule(),
    PerfLocationUpdatesNoRemoveRule(),
    PerfSensorListenerNoUnregisterRule(),
    PerfBroadcastReceiverLeakRule(),
    PerfCursorNotClosedRule(),
    PerfStreamNotClosedRule(),
    PerfLargeClassRule(),
    PerfManyParametersRule(),
)

package dev.rotalexdev.anything.preview.engine.coverage

/**
 * Lossless JSON persistence for snapshots and evidence, so CI can store the
 * denominator + evidence of a run and diff the next run against it. The
 * format is versioned (`format: 1`); unknown versions are rejected instead
 * of being half-read.
 */
public object SnapshotJson {
    public const val FORMAT_VERSION: Int = 1

    public fun encode(snapshot: CoverageSnapshot): String {
        val root = jsonObject(
            "format" to FORMAT_VERSION.json(),
            "weighted" to snapshot.weighted.json(),
            "entries" to jsonArray(snapshot.denominator.entries.map { entryJson(it) }),
            "evidence" to jsonArray(
                snapshot.perEntry.values.flatMap { it.evidence }.map { evidenceJson(it) },
            ),
            "weights" to jsonObject(
                *snapshot.perEntry.values
                    .filter { it.weight != 0.0 }
                    .map { it.entry.id to it.weight.json() }
                    .toTypedArray(),
            ),
        )
        return root.render()
    }

    public fun decode(text: String): CoverageSnapshot {
        val root = JsonParser.parse(text).asObject("root")
        val format = root.required("format").asDouble("format").toInt()
        require(format == FORMAT_VERSION) { "unsupported coverage snapshot format $format" }
        val entries = root.required("entries").asArray("entries").map { decodeEntry(it) }
        val registry = CoverageRegistry(SurfaceDenominator(entries))
        for (item in root.required("evidence").asArray("evidence")) {
            val result = registry.register(decodeEvidence(item))
            require(result.isAccepted) {
                "stored evidence rejected on load: " +
                    (result as ClaimResult.Rejected).rejection.message
            }
        }
        val weights = (root.fields["weights"] as? JsonValue.Obj)?.fields
            ?.mapValues { (key, value) -> value.asDouble("weights.$key") }
            ?: emptyMap()
        return registry.snapshot(weights)
    }

    private fun entryJson(entry: SurfaceEntry): JsonValue = jsonObject(
        "kind" to entry.kind.name.json(),
        "owner" to entry.owner.json(),
        "name" to entry.name.json(),
        "library" to entry.library.name.json(),
        "version" to entry.library.version.json(),
        "detail" to entry.detail.json(),
    )

    private fun decodeEntry(value: JsonValue): SurfaceEntry {
        val obj = value.asObject("entries[]")
        val kindName = obj.required("kind").asString("kind")
        val kind = SurfaceKind.entries.firstOrNull { it.name == kindName }
            ?: throw IllegalArgumentException("unknown surface kind '$kindName'")
        return SurfaceEntry(
            kind = kind,
            owner = obj.required("owner").asString("owner"),
            name = obj.required("name").asString("name"),
            library = LibraryRef(
                obj.required("library").asString("library"),
                obj.required("version").asString("version"),
            ),
            detail = obj.fields["detail"]?.asString("detail") ?: "",
        )
    }

    private fun evidenceJson(evidence: OracleEvidence): JsonValue = jsonObject(
        "entryId" to evidence.entryId.json(),
        "level" to evidence.level.code.json(),
        "passed" to evidence.passed.json(),
        "testId" to evidence.testId.json(),
        "oracleId" to evidence.oracleId.json(),
        "oracleKind" to evidence.oracleKind.name.json(),
        "runId" to evidence.runId.json(),
        "note" to evidence.note.json(),
        "metrics" to jsonObject(
            *evidence.metrics.entries.map { (key, metric) -> key to metric.json() }.toTypedArray(),
        ),
    )

    private fun decodeEvidence(value: JsonValue): OracleEvidence {
        val obj = value.asObject("evidence[]")
        val levelCode = obj.required("level").asString("level")
        val level = FidelityLevel.parse(levelCode)
            ?: throw IllegalArgumentException("unknown fidelity level '$levelCode'")
        // Snapshots written before oracleKind existed carry undeclared
        // provenance: decode as SELF_REFERENCE so they cannot count above
        // L0 until re-measured against a declared external oracle.
        val oracleKindName = obj.fields["oracleKind"]?.asString("oracleKind")
        val oracleKind = if (oracleKindName == null) {
            OracleKind.SELF_REFERENCE
        } else {
            OracleKind.entries.firstOrNull { it.name == oracleKindName }
                ?: throw IllegalArgumentException("unknown oracle kind '$oracleKindName'")
        }
        val metrics = (obj.fields["metrics"] as? JsonValue.Obj)?.fields
            ?.mapValues { (key, metric) -> metric.asDouble("metrics.$key") }
            ?: emptyMap()
        return OracleEvidence(
            entryId = obj.required("entryId").asString("entryId"),
            level = level,
            passed = obj.required("passed").asBool("passed"),
            testId = obj.required("testId").asString("testId"),
            oracleId = obj.required("oracleId").asString("oracleId"),
            oracleKind = oracleKind,
            metrics = metrics,
            runId = obj.fields["runId"]?.asString("runId") ?: "",
            note = obj.fields["note"]?.asString("note") ?: "",
        )
    }
}

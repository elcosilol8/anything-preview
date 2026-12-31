package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Logical persistence: snapshot codec, migration, compaction, segments.
 */

/**
 * Logical persistence for index snapshots: a line-oriented text
 * codec with escaping and a CRC trailer, plus schema versioning
 * and migration. No file I/O here; hosts store the string wherever
 * they like (disk, database, bundle) and hand it back on restore.
 */
public object IndexSnapshotCodec {
    /** Current schema version written by [encode]. */
    public const val SCHEMA_VERSION: Int = 3

    private const val MAGIC: String = "ROTA-INDEX-SNAPSHOT"

    /** Encode entries and stamps into a snapshot string. */
    public fun encode(entries: List<IndexEntryRecord>, stamps: List<EntryStamp>): String {
        val body = buildString {
            appendLine("$MAGIC $SCHEMA_VERSION")
            appendLine("entries ${entries.size}")
            for (entry in entries.sortedWith(IndexSortOrder.KEY_ASC.comparator())) {
                appendLine(encodeEntry(entry))
            }
            appendLine("stamps ${stamps.size}")
            for (stamp in stamps.sortedWith(compareBy({ s -> s.domain.wireName }, { s -> s.documentId.value }))) {
                appendLine(encodeStamp(stamp))
            }
        }
        val crc = IndexHash.crc32Hex(body.encodeToByteArray())
        return body + "crc $crc\n"
    }

    /** Decode a snapshot; throws on corruption or unknown schema. */
    public fun decode(text: String): IndexSnapshot {
        val lines = text.lines().filter { line -> line.isNotEmpty() }
        require(lines.size >= 3) { "snapshot too short" }
        val header = lines.first().split(' ')
        require(header.size == 2 && header[0] == MAGIC) { "bad snapshot magic: ${lines.first()}" }
        val schema = header[1].toIntOrNull() ?: error("bad schema version: ${header[1]}")
        require(schema in 1..SCHEMA_VERSION) { "unsupported snapshot schema: $schema" }
        val crcLine = lines.last()
        require(crcLine.startsWith("crc ")) { "snapshot missing crc trailer" }
        val body = text.substringBeforeLast("crc ")
        val expectedCrc = crcLine.removePrefix("crc ").trim()
        val actualCrc = IndexHash.crc32Hex(body.encodeToByteArray())
        require(actualCrc == expectedCrc) { "snapshot crc mismatch: expected $expectedCrc, computed $actualCrc" }
        var cursor = 1
        val entryCount = sectionCount(lines, cursor, "entries")
        cursor++
        val entries = mutableListOf<IndexEntryRecord>()
        repeat(entryCount) {
            entries += decodeEntry(lines[cursor], schema)
            cursor++
        }
        val stampCount = sectionCount(lines, cursor, "stamps")
        cursor++
        val stamps = mutableListOf<EntryStamp>()
        repeat(stampCount) {
            stamps += decodeStamp(lines[cursor])
            cursor++
        }
        return IndexSnapshot(schema, entries, stamps)
    }

    private fun sectionCount(lines: List<String>, cursor: Int, name: String): Int {
        val line = lines.getOrNull(cursor) ?: error("snapshot truncated at $name section")
        val parts = line.split(' ')
        require(parts.size == 2 && parts[0] == name) { "expected '$name <count>', got: $line" }
        return parts[1].toIntOrNull() ?: error("bad $name count: $line")
    }

    private fun encodeEntry(entry: IndexEntryRecord): String {
        val fields = listOf(
            entry.id.value,
            entry.domain.wireName,
            entry.key,
            entry.name,
            entry.documentId.value,
            entry.span?.start?.toString() ?: "-1",
            entry.span?.end?.toString() ?: "-1",
            entry.span?.line?.toString() ?: "0",
            entry.span?.column?.toString() ?: "0",
            entry.kind,
            entry.tags.sorted().joinToString(","),
            entry.attributes.entries.sortedBy { attr -> attr.key }
                .joinToString(";") { attr -> "${escape(attr.key)}=${escape(attr.value)}" },
            entry.version.toString(),
            entry.origin.wireName,
        )
        return fields.joinToString("\t") { field -> escape(field) }
    }

    private fun decodeEntry(line: String, schema: Int): IndexEntryRecord {
        val fields = line.split('\t').map { field -> unescape(field) }
        require(fields.size >= 12) { "entry line has ${fields.size} fields, expected at least 12" }
        val domain = IndexDomain.byWireName(fields[1]) ?: error("unknown domain: ${fields[1]}")
        val documentId = IndexDocumentId(fields[4])
        val start = fields[5].toIntOrNull() ?: -1
        val span = if (start >= 0) {
            SourceSpan(
                documentId = documentId,
                start = start,
                end = fields[6].toIntOrNull() ?: start,
                line = fields[7].toIntOrNull() ?: 0,
                column = fields[8].toIntOrNull() ?: 0,
            )
        } else {
            null
        }
        val tags = fields[10].split(',').filter { tag -> tag.isNotEmpty() }.toSet()
        val attributes = if (fields[11].isEmpty()) {
            emptyMap()
        } else {
            fields[11].split(';').mapNotNull { pair ->
                val eq = pair.indexOf('=')
                if (eq < 0) null else unescape(pair.substring(0, eq)) to unescape(pair.substring(eq + 1))
            }.toMap()
        }
        val version = if (schema >= 2 && fields.size > 12) fields[12].toLongOrNull() ?: 0 else 0
        val origin = if (schema >= 3 && fields.size > 13) {
            EntryOrigin.entries.firstOrNull { candidate -> candidate.wireName == fields[13] }
                ?: EntryOrigin.RESTORED
        } else {
            EntryOrigin.RESTORED
        }
        return IndexEntryRecord(
            id = IndexEntryId(fields[0]),
            domain = domain,
            key = fields[2],
            name = fields[3],
            documentId = documentId,
            span = span,
            kind = fields[9],
            tags = tags,
            attributes = attributes,
            version = version,
            origin = origin,
        )
    }

    private fun encodeStamp(stamp: EntryStamp): String = listOf(
        stamp.domain.wireName,
        stamp.documentId.value,
        stamp.documentVersion.toString(),
        stamp.extractorId,
        stamp.extractorVersion.toString(),
        stamp.entryCount.toString(),
        stamp.checksum,
    ).joinToString("\t") { field -> escape(field) }

    private fun decodeStamp(line: String): EntryStamp {
        val fields = line.split('\t').map { field -> unescape(field) }
        require(fields.size == 7) { "stamp line has ${fields.size} fields, expected 7" }
        return EntryStamp(
            domain = IndexDomain.byWireName(fields[0]) ?: error("unknown domain: ${fields[0]}"),
            documentId = IndexDocumentId(fields[1]),
            documentVersion = fields[2].toLongOrNull() ?: error("bad document version: ${fields[2]}"),
            extractorId = fields[3],
            extractorVersion = fields[4].toIntOrNull() ?: error("bad extractor version: ${fields[4]}"),
            entryCount = fields[5].toIntOrNull() ?: error("bad entry count: ${fields[5]}"),
            checksum = fields[6],
        )
    }

    /** Escape tabs, newlines, and the escape character itself. */
    public fun escape(text: String): String = buildString {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    /** Inverse of [escape]. */
    public fun unescape(text: String): String {
        if ('\\' !in text) return text
        val result = StringBuilder()
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (ch == '\\' && index + 1 < text.length) {
                when (text[index + 1]) {
                    't' -> result.append('\t')
                    'n' -> result.append('\n')
                    'r' -> result.append('\r')
                    '\\' -> result.append('\\')
                    else -> result.append(text[index + 1])
                }
                index += 2
            } else {
                result.append(ch)
                index++
            }
        }
        return result.toString()
    }
}

/** A decoded snapshot: schema, entries, and stamps. */
public data class IndexSnapshot(
    public val schemaVersion: Int,
    public val entries: List<IndexEntryRecord>,
    public val stamps: List<EntryStamp>,
) {
    /** True when the snapshot predates the current schema. */
    public val needsMigration: Boolean get() = schemaVersion < IndexSnapshotCodec.SCHEMA_VERSION

    /** Entries grouped by bucket, for restore. */
    public fun entriesByBucket(): Map<Pair<IndexDomain, IndexDocumentId>, List<IndexEntryRecord>> =
        entries.groupBy { entry -> entry.domain to entry.documentId }

    /** Restore into [store], replacing buckets present in the snapshot. */
    public fun restoreInto(store: TypedIndexStore) {
        val stampByBucket = stamps.associateBy { stamp -> stamp.domain to stamp.documentId }
        for ((bucket, bucketEntries) in entriesByBucket()) {
            val stamp = stampByBucket[bucket]
            store.replace(
                domain = bucket.first,
                documentId = bucket.second,
                documentVersion = stamp?.documentVersion ?: 0,
                extractorId = stamp?.extractorId ?: "restored",
                extractorVersion = stamp?.extractorVersion ?: 0,
                entries = bucketEntries,
            )
        }
    }

    /** Buckets whose stamp no longer matches current versions. */
    public fun staleBuckets(
        documentVersions: Map<IndexDocumentId, Long>,
        extractorVersions: Map<IndexDomain, Int>,
    ): List<EntryStamp> = stamps.filter { stamp ->
        val documentVersion = documentVersions[stamp.documentId]
        val extractorVersion = extractorVersions[stamp.domain]
        documentVersion == null ||
            stamp.documentVersion != documentVersion ||
            (extractorVersion != null && stamp.extractorVersion != extractorVersion)
    }
}

/** Snapshot of a whole store, ready to encode. */
public fun TypedIndexStore.snapshot(): IndexSnapshot = IndexSnapshot(IndexSnapshotCodec.SCHEMA_VERSION, all(), stamps())

/** Encode this store as a snapshot string. */
public fun TypedIndexStore.encodeSnapshot(): String = IndexSnapshotCodec.encode(all(), stamps())

/**
 * Compaction: drop duplicate entries (same id, keep newest version),
 * entries of deleted documents, and empty buckets, then report
 * what was removed. Pure function over entry lists.
 */
public object IndexCompaction {
    /** Result of a compaction pass. */
    public data class Result(
        public val kept: List<IndexEntryRecord>,
        public val duplicatesRemoved: Int,
        public val orphanedRemoved: Int,
    ) {
        /** Total removed. */
        public val removed: Int get() = duplicatesRemoved + orphanedRemoved
    }

    /** Compact [entries], keeping only [liveDocuments] when given. */
    public fun compact(entries: List<IndexEntryRecord>, liveDocuments: Set<IndexDocumentId>? = null): Result {
        var orphaned = 0
        val live = entries.filter { entry ->
            val keep = liveDocuments == null || entry.documentId in liveDocuments
            if (!keep) orphaned++
            keep
        }
        val byId = mutableMapOf<IndexEntryId, IndexEntryRecord>()
        var duplicates = 0
        for (entry in live) {
            val existing = byId[entry.id]
            if (existing == null) {
                byId[entry.id] = entry
            } else {
                duplicates++
                if (entry.version > existing.version) byId[entry.id] = entry
            }
        }
        return Result(
            kept = byId.values.sortedWith(IndexSortOrder.KEY_ASC.comparator()),
            duplicatesRemoved = duplicates,
            orphanedRemoved = orphaned,
        )
    }

    /** Estimated encoded size in bytes of [entries]. */
    public fun estimatedBytes(entries: List<IndexEntryRecord>): Int =
        IndexSnapshotCodec.encode(entries, emptyList()).encodeToByteArray().size
}

/**
 * Segmented snapshot storage: entries split into fixed-size
 * segments, each independently checksummed, so a host can store
 * and verify them separately (logical persistence layout).
 */
public class SegmentedSnapshot(public val segmentSize: Int = 500) {
    init {
        require(segmentSize > 0) { "segmentSize must be > 0" }
    }

    /** One segment: index, entry count, checksum, payload. */
    public data class Segment(
        public val index: Int,
        public val entryCount: Int,
        public val checksum: String,
        public val payload: String,
    ) {
        /** True when the payload still matches its checksum. */
        public fun verify(): Boolean = IndexHash.crc32Hex(payload.encodeToByteArray()) == checksum
    }

    /** Split entries into segments. */
    public fun segment(entries: List<IndexEntryRecord>): List<Segment> =
        entries.sortedWith(IndexSortOrder.KEY_ASC.comparator())
            .chunked(segmentSize)
            .mapIndexed { index, chunk ->
                val payload = IndexSnapshotCodec.encode(chunk, emptyList())
                Segment(index, chunk.size, IndexHash.crc32Hex(payload.encodeToByteArray()), payload)
            }

    /** Reassemble entries from segments, verifying each checksum. */
    public fun assemble(segments: List<Segment>): List<IndexEntryRecord> {
        val entries = mutableListOf<IndexEntryRecord>()
        for (segment in segments.sortedBy { item -> item.index }) {
            require(segment.verify()) { "segment ${segment.index} checksum mismatch" }
            entries += IndexSnapshotCodec.decode(segment.payload).entries
        }
        return entries
    }

    /** Manifest line describing segments, for host bookkeeping. */
    public fun manifest(segments: List<Segment>): String = segments.joinToString("\n") { segment ->
        "segment ${segment.index} entries=${segment.entryCount} crc=${segment.checksum}"
    }
}

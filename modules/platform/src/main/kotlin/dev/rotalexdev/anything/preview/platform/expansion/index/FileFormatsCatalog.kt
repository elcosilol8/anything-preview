package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * File format catalog: extensions, MIME types, indexability.
 */
/** File formats by extension and MIME type (chunk A, 48 entries). */
public object FileFormatChunkA {
    /** Entries in chunk A. */
    public val entries: List<FileFormatDescriptor> = listOf(
        FileFormatDescriptor(
            extension = "kt",
            mimeType = "text/x-kotlin",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "kts",
            mimeType = "text/x-kotlin",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "java",
            mimeType = "text/x-java",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "xml",
            mimeType = "application/xml",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "json",
            mimeType = "application/json",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "yaml",
            mimeType = "application/yaml",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "yml",
            mimeType = "application/yaml",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "toml",
            mimeType = "application/toml",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "properties",
            mimeType = "text/x-properties",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "gradle",
            mimeType = "text/x-gradle",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "md",
            mimeType = "text/markdown",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "txt",
            mimeType = "text/plain",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "html",
            mimeType = "text/html",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "css",
            mimeType = "text/css",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "js",
            mimeType = "text/javascript",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "ts",
            mimeType = "text/typescript",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "py",
            mimeType = "text/x-python",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "rs",
            mimeType = "text/rust",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "go",
            mimeType = "text/x-go",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "c",
            mimeType = "text/x-c",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "h",
            mimeType = "text/x-c",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "cpp",
            mimeType = "text/x-c++",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "hpp",
            mimeType = "text/x-c++",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "swift",
            mimeType = "text/x-swift",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "sh",
            mimeType = "application/x-sh",
            category = "source",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "sql",
            mimeType = "application/sql",
            category = "source",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "proto",
            mimeType = "text/x-protobuf",
            category = "source",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "graphql",
            mimeType = "application/graphql",
            category = "source",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "png",
            mimeType = "image/png",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "jpg",
            mimeType = "image/jpeg",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "jpeg",
            mimeType = "image/jpeg",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "webp",
            mimeType = "image/webp",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "gif",
            mimeType = "image/gif",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "svg",
            mimeType = "image/svg+xml",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "bmp",
            mimeType = "image/bmp",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "ico",
            mimeType = "image/x-icon",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "avif",
            mimeType = "image/avif",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "heic",
            mimeType = "image/heic",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "heif",
            mimeType = "image/heif",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "tiff",
            mimeType = "image/tiff",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "tif",
            mimeType = "image/tiff",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "raw",
            mimeType = "image/x-raw",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "dng",
            mimeType = "image/x-adobe-dng",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "psd",
            mimeType = "image/vnd.adobe.photoshop",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "ai",
            mimeType = "application/postscript",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "eps",
            mimeType = "application/postscript",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "9.png",
            mimeType = "image/png",
            category = "image",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mp3",
            mimeType = "audio/mpeg",
            category = "audio",
            isText = false,
            indexable = false,
        ),
    )
}

/** File formats by extension and MIME type (chunk B, 48 entries). */
public object FileFormatChunkB {
    /** Entries in chunk B. */
    public val entries: List<FileFormatDescriptor> = listOf(
        FileFormatDescriptor(
            extension = "wav",
            mimeType = "audio/wav",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "ogg",
            mimeType = "audio/ogg",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "opus",
            mimeType = "audio/opus",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "flac",
            mimeType = "audio/flac",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "aac",
            mimeType = "audio/aac",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "m4a",
            mimeType = "audio/mp4",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mid",
            mimeType = "audio/midi",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "midi",
            mimeType = "audio/midi",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "amr",
            mimeType = "audio/amr",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "awb",
            mimeType = "audio/amr-wb",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "wma",
            mimeType = "audio/x-ms-wma",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "aiff",
            mimeType = "audio/aiff",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "caf",
            mimeType = "audio/x-caf",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "3gp",
            mimeType = "audio/3gpp",
            category = "audio",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mp4",
            mimeType = "video/mp4",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mkv",
            mimeType = "video/x-matroska",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "webm",
            mimeType = "video/webm",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mov",
            mimeType = "video/quicktime",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "avi",
            mimeType = "video/x-msvideo",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "wmv",
            mimeType = "video/x-ms-wmv",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "flv",
            mimeType = "video/x-flv",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "m4v",
            mimeType = "video/x-m4v",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "3gp",
            mimeType = "video/3gpp",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "ts",
            mimeType = "video/mp2t",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mpg",
            mimeType = "video/mpeg",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mpeg",
            mimeType = "video/mpeg",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "gifv",
            mimeType = "video/mp4",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "ogv",
            mimeType = "video/ogg",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "m3u8",
            mimeType = "application/vnd.apple.mpegurl",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "mpd",
            mimeType = "application/dash+xml",
            category = "video",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "ttf",
            mimeType = "font/ttf",
            category = "font",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "otf",
            mimeType = "font/otf",
            category = "font",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "woff",
            mimeType = "font/woff",
            category = "font",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "woff2",
            mimeType = "font/woff2",
            category = "font",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "eot",
            mimeType = "application/vnd.ms-fontobject",
            category = "font",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "zip",
            mimeType = "application/zip",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "jar",
            mimeType = "application/java-archive",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "aar",
            mimeType = "application/octet-stream",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "apk",
            mimeType = "application/vnd.android.package-archive",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "aab",
            mimeType = "application/octet-stream",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "tar",
            mimeType = "application/x-tar",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "gz",
            mimeType = "application/gzip",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "bz2",
            mimeType = "application/x-bzip2",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "xz",
            mimeType = "application/x-xz",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "7z",
            mimeType = "application/x-7z-compressed",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "rar",
            mimeType = "application/vnd.rar",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "dex",
            mimeType = "application/octet-stream",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "class",
            mimeType = "application/java-vm",
            category = "archive",
            isText = false,
            indexable = false,
        ),
    )
}

/** File formats by extension and MIME type (chunk C, 36 entries). */
public object FileFormatChunkC {
    /** Entries in chunk C. */
    public val entries: List<FileFormatDescriptor> = listOf(
        FileFormatDescriptor(
            extension = "so",
            mimeType = "application/x-sharedlib",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "dylib",
            mimeType = "application/x-mach-binary",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "dll",
            mimeType = "application/x-msdownload",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "wasm",
            mimeType = "application/wasm",
            category = "archive",
            isText = false,
            indexable = false,
        ),
        FileFormatDescriptor(
            extension = "pdf",
            mimeType = "application/pdf",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "doc",
            mimeType = "application/msword",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "xls",
            mimeType = "application/vnd.ms-excel",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "xlsx",
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "ppt",
            mimeType = "application/vnd.ms-powerpoint",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "pptx",
            mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "odt",
            mimeType = "application/vnd.oasis.opendocument.text",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "ods",
            mimeType = "application/vnd.oasis.opendocument.spreadsheet",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "odp",
            mimeType = "application/vnd.oasis.opendocument.presentation",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "rtf",
            mimeType = "application/rtf",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "epub",
            mimeType = "application/epub+zip",
            category = "document",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "csv",
            mimeType = "text/csv",
            category = "document",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "tsv",
            mimeType = "text/tab-separated-values",
            category = "document",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "arsc",
            mimeType = "application/octet-stream",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "apks",
            mimeType = "application/octet-stream",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "apkm",
            mimeType = "application/octet-stream",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "xapk",
            mimeType = "application/octet-stream",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "obb",
            mimeType = "application/octet-stream",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "keystore",
            mimeType = "application/octet-stream",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "jks",
            mimeType = "application/octet-stream",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "pem",
            mimeType = "application/x-pem-file",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "der",
            mimeType = "application/x-x509-ca-cert",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "p12",
            mimeType = "application/x-pkcs12",
            category = "android",
            isText = false,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "pro",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "cfg",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "conf",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "ini",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "env",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "lock",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "gitignore",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
        FileFormatDescriptor(
            extension = "editorconfig",
            mimeType = "text/plain",
            category = "android",
            isText = true,
            indexable = true,
        ),
    )
}

/** File formats by extension and MIME type: full catalog aggregated from 3 chunk(s). */
public object FileFormatCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<FileFormatDescriptor> =
        FileFormatChunkA.entries + FileFormatChunkB.entries + FileFormatChunkC.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a file format. */
public data class FileFormatDescriptor(
    public val extension: String,
    public val mimeType: String,
    public val category: String,
    public val isText: Boolean,
    public val indexable: Boolean,
) {
    init {
        require(extension.isNotBlank()) { "FileFormatDescriptor.extension must not be blank" }
    }
}

/** Lookups over the file-format catalog. */
public object FileFormats {
    /** Descriptor by extension (dot optional), or null. */
    public fun byExtension(extension: String): FileFormatDescriptor? =
        FileFormatCatalog.entries.firstOrNull { descriptor ->
            descriptor.extension == extension.lowercase().removePrefix(".")
        }

    /** Descriptor for a file name, or null. */
    public fun forFileName(fileName: String): FileFormatDescriptor? {
        val lower = fileName.lowercase()
        if (lower.endsWith(".9.png")) return byExtension("9.png")
        return byExtension(lower.substringAfterLast('.', ""))
    }

    /** Formats of one category. */
    public fun ofCategory(category: String): List<FileFormatDescriptor> =
        FileFormatCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** MIME type for a file name, or octet-stream fallback. */
    public fun mimeTypeOf(fileName: String): String = forFileName(fileName)?.mimeType ?: "application/octet-stream"

    /** True when the file should be text-indexed. */
    public fun isIndexable(fileName: String): Boolean = forFileName(fileName)?.indexable ?: false

    /** Distinct categories, sorted. */
    public fun categories(): List<String> =
        FileFormatCatalog.entries.map { descriptor -> descriptor.category }.distinct().sorted()
}

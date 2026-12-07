package com.example.data.model

data class ZipEntryItem(
    val path: String,
    val bytes: ByteArray,
    val isDirectory: Boolean = false
) {
    val sizeBytes: Long get() = bytes.size.toLong()

    val isLikelyText: Boolean
        get() {
            if (isDirectory) return false
            val lower = path.lowercase()
            val textExtensions = listOf(
                ".kt", ".kts", ".java", ".xml", ".json", ".md", ".txt", ".yml", ".yaml",
                ".gradle", ".properties", ".pro", ".gitignore", ".js", ".ts", ".tsx",
                ".jsx", ".html", ".css", ".py", ".go", ".rs", ".c", ".cpp", ".h",
                ".sh", ".bat", ".sql", ".toml", ".env", ".svg", ".csv"
            )
            if (textExtensions.any { lower.endsWith(it) }) return true
            if (bytes.isEmpty()) return true
            val sample = bytes.take(512)
            return sample.none { it == 0.toByte() }
        }

    fun decodeText(): String = bytes.toString(Charsets.UTF_8)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ZipEntryItem) return false
        return path == other.path && isDirectory == other.isDirectory && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = path.hashCode()
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + isDirectory.hashCode()
        return result
    }
}

data class AiDetectedFix(
    val id: String,
    val filePath: String,
    val severity: FixSeverity,
    val issueTitle: String,
    val explanationTr: String,
    val originalSnippet: String,
    val fixedFullContent: String,
    val commitMessage: String,
    val applied: Boolean = false,
    val applying: Boolean = false
)

enum class ProjectTemplateType(
    val labelTr: String,
    val subtitleTr: String,
    val buildSystemTr: String
) {
    ANDROID_COMPOSE(
        "Android Compose",
        "Kotlin + Gradle + GitHub Actions APK Derleyici",
        "Gradle + Actions"
    ),
    WEB_APP(
        "Web Uygulaması / Canva UI",
        "Modern HTML/CSS/JS veya React + GitHub Pages / Vite",
        "Vite / Pages"
    ),
    PYTHON_APP(
        "Python Programı",
        "FastAPI / CLI + Pytest + PyInstaller Binary Derleme",
        "Python + PyInstaller"
    ),
    NODE_TS(
        "Node.js / TypeScript",
        "Express / CLI + TypeScript Derleme Workflow'u",
        "TSC + Actions"
    )
}

data class GeneratedProjectFile(
    val path: String,
    val descriptionTr: String,
    val content: String
)

data class GeneratedProjectResult(
    val suggestedRepoName: String,
    val projectSummaryTr: String,
    val buildInstructionsTr: String,
    val files: List<GeneratedProjectFile>
)

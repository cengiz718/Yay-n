package com.example.data.model

enum class TransferType(val labelTr: String) {
    ZIP_ARCHIVE("ZIP Arşivi"), SINGLE_FILE("Dosya"), AI_PATCH("YZ Onarım Yaması"), CODE_SNIPPET("Kod Paketi");
    companion object { fun fromRaw(raw: String?): TransferType = entries.firstOrNull { it.name == raw } ?: SINGLE_FILE }
}

enum class FixSeverity(val labelTr: String) {
    CRITICAL("Kritik"), HIGH("Yüksek"), MEDIUM("Orta"), LOW("Düşük");
    companion object { fun fromRaw(raw: String?): FixSeverity = entries.firstOrNull { it.name == raw } ?: MEDIUM }
}

data class LocalTransfer(
    val id: String = "", val userId: String = "", val title: String = "", val fileName: String = "",
    val transferType: String = TransferType.SINGLE_FILE.name, val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L, val contentBase64: String = "", val entryCount: Long = 1L,
    val shareCode: String = "", val sourceRepo: String? = null, val notes: String? = null,
    val createdAt: Long? = null, val updatedAt: Long? = null
) { val typeEnum: TransferType get() = TransferType.fromRaw(transferType) }

data class AiFixRecord(
    val id: String = "", val userId: String = "", val repoFullName: String = "", val branch: String = "main",
    val filePath: String = "", val issueSummary: String = "", val fixSummary: String = "",
    val severity: String = FixSeverity.MEDIUM.name, val appliedToGitHub: Boolean = false,
    val commitSha: String? = null, val createdAt: Long? = null, val updatedAt: Long? = null
) { val severityEnum: FixSeverity get() = FixSeverity.fromRaw(severity) }

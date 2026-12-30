package com.example.timetable

enum class WeekType(val id: String, val label: String) {
    BOTH("BOTH", "Har hafta"),
    SURAT("SURAT", "Surat hafta"),
    MAXRAJ("MAXRAJ", "Maxraj hafta"),
    UNCERTAIN("UNCERTAIN", "Aniqlanmagan");

    companion object {
        fun fromId(id: String?): WeekType =
            entries.firstOrNull { it.id == id } ?: BOTH
    }
}

enum class ExtractionConfidence(val id: String, val label: String) {
    HIGH("HIGH", "Yuqori"),
    MEDIUM("MEDIUM", "O'rtacha"),
    LOW("LOW", "Tekshirish kerak");

    companion object {
        fun fromId(id: String?): ExtractionConfidence =
            entries.firstOrNull { it.id == id } ?: HIGH
    }
}

enum class VerticalMergeType {
    NONE, RESTART, CONTINUE
}

enum class IssueSeverity {
    ERROR, WARNING, INFO
}

data class DocxBorderInfo(
    val hasTop: Boolean = false,
    val hasBottom: Boolean = false,
    val hasBetween: Boolean = false,
    val topStyle: String = "",
    val bottomStyle: String = ""
) {
    val hasHorizontalBottom: Boolean
        get() = hasBottom && bottomStyle.isVisibleBorderStyle()

    val hasHorizontalTop: Boolean
        get() = hasTop && topStyle.isVisibleBorderStyle()

    companion object {
        fun String.isVisibleBorderStyle(): Boolean {
            val s = this.lowercase()
            return s.isNotEmpty() && s != "none" && s != "nil"
        }
    }
}

data class DocxParagraphInfo(
    val text: String,
    val borders: DocxBorderInfo = DocxBorderInfo(),
    val hasHorizontalDrawingLine: Boolean = false,
    val hasInlineRuleText: Boolean = false,
    val hasPageBreakBefore: Boolean = false,
    val hasSectionBreakAfter: Boolean = false,
    val styleId: String = "",
    val isNumbered: Boolean = false,
    val alignment: String = "",
    val spaceBeforeTwips: Int = 0,
    val spaceAfterTwips: Int = 0,
    val isBold: Boolean = false
) {
    val isBlank: Boolean get() = text.trim().isEmpty()
    val isSeparatorOnly: Boolean
        get() = isBlank && (hasHorizontalDrawingLine || hasInlineRuleText) ||
            (hasInlineRuleText && text.trim().all { it in "─━—–-_=*" })
}

data class DocxCellModel(
    val rawRow: Int,
    val rawCol: Int,
    val gridColStart: Int,
    val gridSpan: Int = 1,
    val vMerge: VerticalMergeType = VerticalMergeType.NONE,
    val rowSpan: Int = 1,
    val isAnchor: Boolean = true,
    val borders: DocxBorderInfo = DocxBorderInfo(),
    val paragraphs: List<DocxParagraphInfo> = emptyList(),
    val nestedTables: List<DocxTableModel> = emptyList(),
    val shadingFill: String = "",
    val anchorCell: DocxCellModel? = null
) {
    val gridColEnd: Int get() = gridColStart + gridSpan - 1

    val fullText: String
        get() = paragraphs.joinToString("\n") { it.text }.trim()

    val nonEmptyParagraphs: List<DocxParagraphInfo>
        get() = paragraphs.filter { it.text.trim().isNotEmpty() }

    val isEmpty: Boolean
        get() = paragraphs.all { it.text.trim().isEmpty() && !it.hasHorizontalDrawingLine } &&
            nestedTables.isEmpty()
}

data class DocxRowModel(
    val rowIndex: Int,
    val cells: List<DocxCellModel>,
    val isHeaderRow: Boolean = false,
    val gridCells: List<DocxCellModel?> = emptyList()
)

data class DocxTableModel(
    val tableIndex: Int,
    val sectionIndex: Int,
    val rowCount: Int,
    val colCount: Int,
    val tableBorders: DocxBorderInfo = DocxBorderInfo(),
    val rows: List<DocxRowModel> = emptyList()
) {
    fun cellAt(row: Int, col: Int): DocxCellModel? {
        if (row !in rows.indices) return null
        val grid = rows[row].gridCells
        if (col !in grid.indices) return null
        return grid[col]
    }
}

data class DocxPackageModel(
    val tables: List<DocxTableModel>,
    val headersText: List<String>,
    val footersText: List<String>,
    val sha256Fingerprint: String,
    val hasStylesXml: Boolean,
    val hasNumberingXml: Boolean,
    val hasRelsXml: Boolean,
    val bodyTopText: List<String> = emptyList()
)

data class FractionSegment(
    val weekType: WeekType,
    val text: String,
    val confidence: ExtractionConfidence,
    val ambiguityReason: String = ""
)

data class FractionDetectionResult(
    val segments: List<FractionSegment>,
    val strategyUsed: String,
    val isFractionCell: Boolean
)

data class GroupColumnMatch(
    val tableIndex: Int,
    val headerRowIndex: Int,
    val colStart: Int,
    val colEnd: Int,
    val matchedHeaderText: String
)

data class ExtractedLesson(
    val subject: String,
    val weekdayIso: Int,
    val weekdayLabel: String,
    val periodNumber: Int,
    val periodLabel: String,
    val startTime: String,
    val endTime: String,
    val classroom: String,
    val teacher: String,
    val lessonType: String,
    val weekType: WeekType,
    val confidence: ExtractionConfidence,
    val isAmbiguous: Boolean,
    val ambiguityReason: String = "",
    val isSpecialEvent: Boolean = false,
    val sourceGroupMatch: String = "",
    val tableIndex: Int = 0,
    val rowIndex: Int = 0,
    val colIndex: Int = 0,
    val rawCellText: String = ""
)

data class ValidationIssue(
    val code: String,
    val severity: IssueSeverity,
    val message: String,
    val weekdayIso: Int = 0,
    val periodNumber: Int = 0
)

data class TimetableExtractionResult(
    val success: Boolean,
    val groupCode: String,
    val normalizedGroupCode: String,
    val groupFound: Boolean,
    val groupMatches: List<GroupColumnMatch>,
    val tablesAnalyzed: Int,
    val weekdaysProcessed: List<Int>,
    val lessons: List<ExtractedLesson>,
    val issues: List<ValidationIssue>,
    val sha256Fingerprint: String,
    val errorMessage: String? = null,
    val processedAtMillis: Long = System.currentTimeMillis(),
    val detectedInitialWeekType: WeekType? = null
) {
    val ambiguousCount: Int get() = lessons.count { it.isAmbiguous }
    val highConfidenceCount: Int get() = lessons.count { it.confidence == ExtractionConfidence.HIGH && !it.isAmbiguous }
}

object TimetableWeekdays {
    val orderedIso = listOf(1, 2, 3, 4, 5, 6)

    fun labelForIso(iso: Int): String = when (iso) {
        1 -> "Dushanba"
        2 -> "Seshanba"
        3 -> "Chorshanba"
        4 -> "Payshanba"
        5 -> "Juma"
        6 -> "Shanba"
        7 -> "Yakshanba"
        else -> "Noma'lum"
    }
}

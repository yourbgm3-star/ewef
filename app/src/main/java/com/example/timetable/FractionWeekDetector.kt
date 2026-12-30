package com.example.timetable

/**
 * Multi-strategy SURAT / MAXRAJ fraction week detector.
 * Inspects actual DOCX structural layout (nested tables, paragraph borders, DrawingML/VML lines,
 * horizontal rule paragraphs, explicit week markers) — NEVER naively splits on "/" characters!
 */
object FractionWeekDetector {

    private val SURAT_MARKER = Regex(
        "(?<![\\p{L}\\p{N}])(surat|сурат|числитель|числ\\.?|toq\\s*hafta|1\\s*-?\\s*hafta|i\\s*-?\\s*hafta|numerator)(?![\\p{L}\\p{N}])",
        RegexOption.IGNORE_CASE
    )
    private val MAXRAJ_MARKER = Regex(
        "(?<![\\p{L}\\p{N}])(maxraj|mahraj|махраж|знаменатель|знам\\.?|juft\\s*hafta|2\\s*-?\\s*hafta|ii\\s*-?\\s*hafta|denominator)(?![\\p{L}\\p{N}])",
        RegexOption.IGNORE_CASE
    )

    fun analyzeCell(cell: DocxCellModel): FractionDetectionResult {
        if (cell.isEmpty) {
            return FractionDetectionResult(emptyList(), "empty", isFractionCell = false)
        }

        // Strategy 1: Nested 2+ row table inside the cell (highest structural fidelity)
        val nestedFractionTable = cell.nestedTables.firstOrNull { it.rowCount >= 2 }
        if (nestedFractionTable != null) {
            val topText = nestedFractionTable.rows[0].cells.joinToString(" ") { it.fullText }.trim()
            val bottomText = nestedFractionTable.rows[1].cells.joinToString(" ") { it.fullText }.trim()
            val segs = buildList {
                if (topText.isNotBlank()) {
                    add(FractionSegment(WeekType.SURAT, topText, ExtractionConfidence.HIGH))
                }
                if (bottomText.isNotBlank()) {
                    add(FractionSegment(WeekType.MAXRAJ, bottomText, ExtractionConfidence.HIGH))
                }
            }
            return FractionDetectionResult(
                segments = segs,
                strategyUsed = "nested_table",
                isFractionCell = true
            )
        }

        val paras = cell.paragraphs

        // Strategy 2: Horizontal drawing / VML line / explicit rule paragraph inside cell
        val drawingSplitIdx = paras.indexOfFirst { it.hasHorizontalDrawingLine || it.hasInlineRuleText }
        if (drawingSplitIdx >= 0) {
            val split = splitAtParagraph(
                paras = paras,
                separatorIdx = drawingSplitIdx,
                includeSeparatorInTop = paras[drawingSplitIdx].text.trim().isNotEmpty() && !paras[drawingSplitIdx].isSeparatorOnly
            )
            return FractionDetectionResult(
                segments = buildFractionSegments(split.first, split.second, ExtractionConfidence.HIGH),
                strategyUsed = if (paras[drawingSplitIdx].hasHorizontalDrawingLine) "drawing_line" else "rule_paragraph",
                isFractionCell = true
            )
        }

        // Strategy 3: Paragraph borders (pBdr bottom on upper paragraph, or pBdr top on lower paragraph)
        // Exclude bottom border of the very last paragraph and top border of the very first paragraph.
        for (i in paras.indices) {
            val p = paras[i]
            val hasInternalBottom = i < paras.lastIndex && p.borders.hasHorizontalBottom
            val hasInternalTop = i > 0 && p.borders.hasHorizontalTop
            if (hasInternalBottom) {
                val topText = joinParagraphTexts(paras.subList(0, i + 1))
                val bottomText = joinParagraphTexts(paras.subList(i + 1, paras.size))
                return FractionDetectionResult(
                    segments = buildFractionSegments(topText, bottomText, ExtractionConfidence.HIGH),
                    strategyUsed = "paragraph_bottom_border",
                    isFractionCell = true
                )
            }
            if (hasInternalTop) {
                val topText = joinParagraphTexts(paras.subList(0, i))
                val bottomText = joinParagraphTexts(paras.subList(i, paras.size))
                return FractionDetectionResult(
                    segments = buildFractionSegments(topText, bottomText, ExtractionConfidence.HIGH),
                    strategyUsed = "paragraph_top_border",
                    isFractionCell = true
                )
            }
        }

        // Strategy 4: Explicit week labels ("Surat:", "Maxraj:", "Числитель:", "Знаменатель:", etc.)
        val fullText = cell.fullText
        val hasSuratLabel = SURAT_MARKER.containsMatchIn(fullText)
        val hasMaxrajLabel = MAXRAJ_MARKER.containsMatchIn(fullText)
        if (hasSuratLabel || hasMaxrajLabel) {
            val suratLines = mutableListOf<String>()
            val maxrajLines = mutableListOf<String>()
            var currentTarget: WeekType? = null

            for (line in fullText.lines()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                val lineHasSurat = SURAT_MARKER.containsMatchIn(trimmed)
                val lineHasMaxraj = MAXRAJ_MARKER.containsMatchIn(trimmed)
                when {
                    lineHasSurat && !lineHasMaxraj -> {
                        currentTarget = WeekType.SURAT
                        val stripped = stripMarker(trimmed, SURAT_MARKER)
                        if (stripped.isNotBlank()) suratLines.add(stripped)
                    }
                    lineHasMaxraj && !lineHasSurat -> {
                        currentTarget = WeekType.MAXRAJ
                        val stripped = stripMarker(trimmed, MAXRAJ_MARKER)
                        if (stripped.isNotBlank()) maxrajLines.add(stripped)
                    }
                    else -> {
                        when (currentTarget) {
                            WeekType.SURAT -> suratLines.add(trimmed)
                            WeekType.MAXRAJ -> maxrajLines.add(trimmed)
                            null -> {
                                if (hasSuratLabel && !hasMaxrajLabel) suratLines.add(trimmed)
                                else if (hasMaxrajLabel && !hasSuratLabel) maxrajLines.add(trimmed)
                            }
                            else -> Unit
                        }
                    }
                }
            }

            val segs = buildFractionSegments(
                topText = suratLines.joinToString("\n"),
                bottomText = maxrajLines.joinToString("\n"),
                confidence = ExtractionConfidence.HIGH
            )
            if (segs.isNotEmpty()) {
                return FractionDetectionResult(
                    segments = segs,
                    strategyUsed = "explicit_week_marker",
                    isFractionCell = true
                )
            }
        }

        // Strategy 5: Check if a single paragraph contains embedded empty gap separating 2 distinct lesson blocks
        // (e.g., blank paragraph between 2 lesson blocks each containing lesson-type/teacher/room clues).
        // Do NOT guess SURAT vs MAXRAJ silently -> mark as UNCERTAIN so user verifies!
        val blocks = splitByBlankParagraphs(paras)
        if (blocks.size >= 2 && blocks.count { looksLikeIndependentLessonBlock(it) } >= 2) {
            val segs = blocks.mapIndexed { idx, blockText ->
                FractionSegment(
                    weekType = WeekType.UNCERTAIN,
                    text = blockText,
                    confidence = ExtractionConfidence.LOW,
                    ambiguityReason = "Katak ichida ${idx + 1}-blok ajratish chizig'isiz joylashgan — Surat/Maxraj haftasini tekshiring"
                )
            }
            return FractionDetectionResult(
                segments = segs,
                strategyUsed = "ambiguous_stacked_blocks",
                isFractionCell = true
            )
        }

        // Strategy 6: Ordinary single-lesson cell applying to BOTH weeks
        val cleaned = fullText.trim()
        if (cleaned.isEmpty()) {
            return FractionDetectionResult(emptyList(), "empty", isFractionCell = false)
        }
        return FractionDetectionResult(
            segments = listOf(
                FractionSegment(
                    weekType = WeekType.BOTH,
                    text = cleaned,
                    confidence = ExtractionConfidence.HIGH
                )
            ),
            strategyUsed = "single_both_weeks",
            isFractionCell = false
        )
    }

    private fun buildFractionSegments(
        topText: String,
        bottomText: String,
        confidence: ExtractionConfidence
    ): List<FractionSegment> {
        val segs = mutableListOf<FractionSegment>()
        val topClean = topText.trim()
        val bottomClean = bottomText.trim()
        if (topClean.isNotEmpty()) {
            segs.add(FractionSegment(WeekType.SURAT, topClean, confidence))
        }
        if (bottomClean.isNotEmpty()) {
            segs.add(FractionSegment(WeekType.MAXRAJ, bottomClean, confidence))
        }
        return segs
    }

    private fun splitAtParagraph(
        paras: List<DocxParagraphInfo>,
        separatorIdx: Int,
        includeSeparatorInTop: Boolean
    ): Pair<String, String> {
        val topEnd = if (includeSeparatorInTop) separatorIdx + 1 else separatorIdx
        val bottomStart = separatorIdx + 1
        val top = if (topEnd > 0) joinParagraphTexts(paras.subList(0, topEnd)) else ""
        val bottom = if (bottomStart < paras.size) joinParagraphTexts(paras.subList(bottomStart, paras.size)) else ""
        return top to bottom
    }

    private fun joinParagraphTexts(paras: List<DocxParagraphInfo>): String {
        return paras
            .filter { !it.isSeparatorOnly && it.text.trim().isNotEmpty() }
            .joinToString("\n") { it.text.trim() }
    }

    private fun splitByBlankParagraphs(paras: List<DocxParagraphInfo>): List<String> {
        val blocks = mutableListOf<String>()
        val current = mutableListOf<String>()
        for (p in paras) {
            if (p.text.trim().isEmpty()) {
                if (current.isNotEmpty()) {
                    blocks.add(current.joinToString("\n"))
                    current.clear()
                }
            } else {
                current.add(p.text.trim())
            }
        }
        if (current.isNotEmpty()) {
            blocks.add(current.joinToString("\n"))
        }
        return blocks
    }

    private fun looksLikeIndependentLessonBlock(blockText: String): Boolean {
        val lessonTypeClue = Regex("(ma['’`]?ruza|amaliy|seminar|lab|лекция|практ|семинар|амалий|лаб)", RegexOption.IGNORE_CASE)
        val roomClue = Regex("(\\d{2,4}\\s*-?\\s*xona|ауд\\.?\\s*\\d+|\\b\\d{3}[a-zA-Z]?\\b)", RegexOption.IGNORE_CASE)
        val teacherClue = Regex("(dots\\.|prof\\.|o['’`]?qit\\.|ass\\.|доц\\.|проф\\.|преп\\.|[A-ZА-ЯЁЎҚҒҲ][a-zа-яёўқғҳ]+\\s+[A-ZА-ЯЁЎҚҒҲ]\\.)", RegexOption.IGNORE_CASE)
        return lessonTypeClue.containsMatchIn(blockText) ||
            roomClue.containsMatchIn(blockText) ||
            teacherClue.containsMatchIn(blockText)
    }

    private fun stripMarker(line: String, regex: Regex): String {
        return line.replace(regex, "")
            .replace(Regex("^[:\\-–—.\\s()]+"), "")
            .trim()
    }
}

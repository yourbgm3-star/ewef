package com.example.timetable

import java.io.InputStream

/**
 * Fully offline intelligent DOCX timetable extraction engine.
 * Handles multi-page / multi-table documents, dynamic group columns, merged cells,
 * nested tables, paragraph/drawing fraction separators, 2-subrow SURAT/MAXRAJ periods,
 * empty cells, special events, and comprehensive post-extraction validation.
 */
object TimetableExtractionEngine {

    fun extractFromStream(
        inputStream: InputStream,
        groupCode: String,
        onProgress: ((stepMessage: String, fraction: Float) -> Unit)? = null
    ): TimetableExtractionResult {
        val bytes = runCatching { inputStream.readBytes() }.getOrElse { e ->
            return failedResult(groupCode, "", "Faylni o'qib bo'lmadi: ${e.message}")
        }
        return extractFromBytes(bytes, groupCode, onProgress)
    }

    fun extractFromBytes(
        docxBytes: ByteArray,
        groupCode: String,
        onProgress: ((stepMessage: String, fraction: Float) -> Unit)? = null
    ): TimetableExtractionResult {
        val trimmedGroup = groupCode.trim()
        val normalizedGroup = GroupAndFieldExtractor.normalizeGroupCode(trimmedGroup)
        if (normalizedGroup.isEmpty()) {
            return failedResult(trimmedGroup, "", "Iltimos, guruh kodini kiriting (masalan: 4D24)")
        }

        onProgress?.invoke("DOCX tuzilmasi o'qilmoqda...", 0.15f)
        val pkg = try {
            DocxOoxmlParser.parse(docxBytes)
        } catch (e: DocxParseException) {
            return failedResult(trimmedGroup, "", e.message ?: "DOCX fayl buzilgan yoki qo'llab-quvvatlanmaydi")
        } catch (e: Exception) {
            return failedResult(trimmedGroup, "", "Hujjatni tahlil qilishda xatolik: ${e.message}")
        }

        if (pkg.tables.isEmpty()) {
            return TimetableExtractionResult(
                success = false,
                groupCode = trimmedGroup,
                normalizedGroupCode = normalizedGroup,
                groupFound = false,
                groupMatches = emptyList(),
                tablesAnalyzed = 0,
                weekdaysProcessed = emptyList(),
                lessons = emptyList(),
                issues = listOf(
                    ValidationIssue(
                        code = "NO_TABLES",
                        severity = IssueSeverity.ERROR,
                        message = "Hujjatda jadval topilmadi"
                    )
                ),
                sha256Fingerprint = pkg.sha256Fingerprint,
                errorMessage = "Hujjatda dars jadvali topilmadi"
            )
        }

        onProgress?.invoke("Guruh ustuni qidirilmoqda...", 0.40f)
        val groupMatches = mutableListOf<GroupColumnMatch>()
        val extractedLessons = mutableListOf<ExtractedLesson>()
        val issues = mutableListOf<ValidationIssue>()
        val processedWeekdays = sortedSetOf<Int>()

        // Track active weekday across split/multi-page tables when a table continues the previous weekday
        var carryOverWeekdayIso: Int? = null
        var carryOverPeriodCounter = 0

        for ((idx, table) in pkg.tables.withIndex()) {
            val progress = 0.40f + (0.45f * (idx + 1).toFloat() / pkg.tables.size.coerceAtLeast(1))
            onProgress?.invoke("${idx + 1}/${pkg.tables.size}-jadval tahlil qilinmoqda...", progress)

            val match = findGroupInTable(table, trimmedGroup)
            if (match == null) {
                continue
            }
            groupMatches.add(match)

            val weekdayCol = detectWeekdayColumn(table, match.headerRowIndex, match.colStart)
            val periodCol = detectPeriodColumn(table, match.headerRowIndex, match.colStart, weekdayCol)
            val timeCol = detectTimeColumn(table, match.headerRowIndex, match.colStart, weekdayCol, periodCol)

            val startRow = (match.headerRowIndex + 1).coerceAtMost(table.rowCount)
            var currentWeekdayIso: Int? = carryOverWeekdayIso
            var lastPeriodNumber = if (table.rowCount > 0 && detectWeekdayInTable(table, startRow) != null) 0 else carryOverPeriodCounter
            var currentPeriodLabel = ""
            var currentStartTime = ""
            var currentEndTime = ""

            var rowIdx = startRow
            while (rowIdx < table.rowCount) {
                val row = table.rows[rowIdx]

                // Detect a full-row weekday banner (e.g., merged row containing "DUSHANBA")
                val bannerWeekday = detectBannerWeekday(row)
                if (bannerWeekday != null) {
                    currentWeekdayIso = bannerWeekday
                    processedWeekdays.add(bannerWeekday)
                    lastPeriodNumber = 0
                    currentPeriodLabel = ""
                    currentStartTime = ""
                    currentEndTime = ""
                    rowIdx++
                    continue
                }

                // Skip repeated header rows inside multi-page tables
                if (isRepeatedHeaderRow(row, trimmedGroup)) {
                    rowIdx++
                    continue
                }

                // Read weekday from detected weekday column (respecting vMerge anchor!)
                if (weekdayCol != null) {
                    val wdCell = resolveAnchorCell(table, rowIdx, weekdayCol)
                    val wdText = wdCell?.fullText.orEmpty()
                    val detectedWd = GroupAndFieldExtractor.detectWeekday(wdText)
                    if (detectedWd != null) {
                        if (detectedWd != currentWeekdayIso) {
                            lastPeriodNumber = 0
                        }
                        currentWeekdayIso = detectedWd
                        processedWeekdays.add(detectedWd)
                    }
                }

                // Read period & time from detected columns (respecting vMerge anchor)
                val periodCell = periodCol?.let { resolveAnchorCell(table, rowIdx, it) }
                val timeCell = timeCol?.let { resolveAnchorCell(table, rowIdx, it) }
                val periodText = periodCell?.fullText.orEmpty()
                val timeText = timeCell?.fullText.orEmpty()

                val detectedPeriod = GroupAndFieldExtractor.detectPeriodNumber(periodText)
                val periodInlineTime = GroupAndFieldExtractor.extractTimeRange(periodText)
                val colTime = GroupAndFieldExtractor.extractTimeRange(timeText)

                // Detect 2-row SURAT / MAXRAJ period layout:
                // When period or time cell has vMerge rowSpan == 2 (or next row has identical period anchor & no new period)
                val isTwoRowPeriod = shouldTreatAsTwoRowPeriod(
                    table = table,
                    rowIdx = rowIdx,
                    periodCol = periodCol,
                    timeCol = timeCol,
                    matchColStart = match.colStart
                )

                val periodNum = when {
                    detectedPeriod != null -> detectedPeriod
                    periodCell != null && periodCell.rawRow == rowIdx && lastPeriodNumber >= 0 -> lastPeriodNumber + 1
                    lastPeriodNumber > 0 -> lastPeriodNumber
                    else -> 1
                }
                if (detectedPeriod != null) {
                    lastPeriodNumber = detectedPeriod
                    currentPeriodLabel = periodText.replace('\n', ' ').trim().take(20)
                } else if (currentPeriodLabel.isEmpty()) {
                    currentPeriodLabel = "$periodNum-para"
                }

                val timePair = colTime ?: periodInlineTime
                if (timePair != null) {
                    currentStartTime = timePair.first
                    currentEndTime = timePair.second
                } else if (timeCol != null && timeText.isBlank()) {
                    // Do NOT invent times when document omits them
                    currentStartTime = ""
                    currentEndTime = ""
                }

                val activeWeekday = currentWeekdayIso ?: 1
                if (currentWeekdayIso != null) {
                    processedWeekdays.add(currentWeekdayIso)
                }

                if (isTwoRowPeriod && rowIdx + 1 < table.rowCount) {
                    // Top physical row = SURAT, Bottom physical row = MAXRAJ
                    val topCell = resolveEffectiveGroupCell(table, rowIdx, match.colStart, match.colEnd)
                    val bottomCell = resolveEffectiveGroupCell(table, rowIdx + 1, match.colStart, match.colEnd)

                    val sameAnchorSpanningBothRows = topCell != null && bottomCell != null &&
                        topCell.rawRow == bottomCell.rawRow && topCell.rawCol == bottomCell.rawCol

                    if (sameAnchorSpanningBothRows) {
                        // Single cell merged across both rows -> run multi-strategy fraction detector!
                        processCellForGroup(
                            cell = topCell,
                            forcedWeekType = null,
                            weekdayIso = activeWeekday,
                            periodNum = periodNum,
                            periodLabel = currentPeriodLabel,
                            startTime = currentStartTime,
                            endTime = currentEndTime,
                            groupMatch = match,
                            tableIndex = table.tableIndex,
                            rowIndex = rowIdx,
                            out = extractedLessons
                        )
                    } else {
                        if (topCell != null && !topCell.isEmpty) {
                            processCellForGroup(
                                cell = topCell,
                                forcedWeekType = WeekType.SURAT,
                                weekdayIso = activeWeekday,
                                periodNum = periodNum,
                                periodLabel = currentPeriodLabel,
                                startTime = currentStartTime,
                                endTime = currentEndTime,
                                groupMatch = match,
                                tableIndex = table.tableIndex,
                                rowIndex = rowIdx,
                                out = extractedLessons
                            )
                        }
                        if (bottomCell != null && !bottomCell.isEmpty) {
                            processCellForGroup(
                                cell = bottomCell,
                                forcedWeekType = WeekType.MAXRAJ,
                                weekdayIso = activeWeekday,
                                periodNum = periodNum,
                                periodLabel = currentPeriodLabel,
                                startTime = currentStartTime,
                                endTime = currentEndTime,
                                groupMatch = match,
                                tableIndex = table.tableIndex,
                                rowIndex = rowIdx + 1,
                                out = extractedLessons
                            )
                        }
                    }
                    lastPeriodNumber = periodNum
                    rowIdx += 2
                    continue
                }

                // Standard single-row period: inspect group cell with full multi-strategy fraction detector
                val targetCell = resolveEffectiveGroupCell(table, rowIdx, match.colStart, match.colEnd)
                if (targetCell != null && !targetCell.isEmpty) {
                    // Guard against repeating a vMerged lesson cell from the previous row
                    val isVerticalContinuationOfLesson = !isAnchorAtRow(table, rowIdx, match.colStart)
                    if (!isVerticalContinuationOfLesson) {
                        processCellForGroup(
                            cell = targetCell,
                            forcedWeekType = null,
                            weekdayIso = activeWeekday,
                            periodNum = periodNum,
                            periodLabel = currentPeriodLabel,
                            startTime = currentStartTime,
                            endTime = currentEndTime,
                            groupMatch = match,
                            tableIndex = table.tableIndex,
                            rowIndex = rowIdx,
                            out = extractedLessons
                        )
                    }
                }

                lastPeriodNumber = periodNum
                rowIdx++
            }

            carryOverWeekdayIso = currentWeekdayIso
            carryOverPeriodCounter = lastPeriodNumber
        }

        onProgress?.invoke("Natijalar tekshirilmoqda...", 0.90f)

        // Post-extraction validation & deduplication
        val (dedupedLessons, validationIssues) = validateAndDeduplicate(
            groupCode = trimmedGroup,
            groupFound = groupMatches.isNotEmpty(),
            tablesCount = pkg.tables.size,
            weekdaysProcessed = processedWeekdays.toList(),
            lessons = extractedLessons
        )
        issues.addAll(validationIssues)

        val sortedLessons = dedupedLessons.sortedWith(
            compareBy<ExtractedLesson>(
                { it.weekdayIso },
                { it.periodNumber },
                {
                    when (it.weekType) {
                        WeekType.BOTH -> 0
                        WeekType.SURAT -> 1
                        WeekType.MAXRAJ -> 2
                        WeekType.UNCERTAIN -> 3
                    }
                }
            )
        )

        // Detect whether the uploaded document itself specifies "Maxraj hafta" or "Surat hafta"
        val topBannerLines = pkg.tables.flatMap { t ->
            t.rows.take(2).flatMap { r ->
                r.cells.filter { it.gridSpan >= 2 || r.rowIndex == 0 }.map { it.fullText }
            }
        }
        val detectedInitialWeek = WeekCycleEngine.detectDocumentInitialWeekType(
            headersText = pkg.headersText,
            footersText = pkg.footersText,
            bodyTopText = pkg.bodyTopText,
            extraBannerLines = topBannerLines
        )

        onProgress?.invoke("Tayyor", 1.0f)

        return TimetableExtractionResult(
            success = groupMatches.isNotEmpty(),
            groupCode = trimmedGroup,
            normalizedGroupCode = normalizedGroup,
            groupFound = groupMatches.isNotEmpty(),
            groupMatches = groupMatches,
            tablesAnalyzed = pkg.tables.size,
            weekdaysProcessed = processedWeekdays.toList(),
            lessons = sortedLessons,
            issues = issues,
            sha256Fingerprint = pkg.sha256Fingerprint,
            errorMessage = if (groupMatches.isEmpty()) {
                "\"$trimmedGroup\" guruhi hujjatdagi jadvallardan topilmadi"
            } else {
                null
            },
            detectedInitialWeekType = detectedInitialWeek
        )
    }

    private fun processCellForGroup(
        cell: DocxCellModel,
        forcedWeekType: WeekType?,
        weekdayIso: Int,
        periodNum: Int,
        periodLabel: String,
        startTime: String,
        endTime: String,
        groupMatch: GroupColumnMatch,
        tableIndex: Int,
        rowIndex: Int,
        out: MutableList<ExtractedLesson>
    ) {
        val raw = cell.fullText.trim()
        if (cell.nestedTables.isEmpty() && (raw.isEmpty() || GroupAndFieldExtractor.isDecorativeOrBreakText(raw))) return

        // If cell belongs to a merged horizontal span covering many columns, keep it ONLY if it really covers our group column
        if (groupMatch.colStart !in cell.gridColStart..cell.gridColEnd &&
            groupMatch.colEnd !in cell.gridColStart..cell.gridColEnd
        ) {
            return
        }

        val detection = if (forcedWeekType != null && cell.nestedTables.isEmpty()) {
            // Still check explicit drawing/border fraction inside the sub-cell just in case
            val inner = FractionWeekDetector.analyzeCell(cell)
            if (inner.isFractionCell && inner.segments.size >= 2) {
                inner
            } else {
                FractionDetectionResult(
                    segments = listOf(FractionSegment(forcedWeekType, raw, ExtractionConfidence.HIGH)),
                    strategyUsed = "two_row_subrow",
                    isFractionCell = true
                )
            }
        } else {
            FractionWeekDetector.analyzeCell(cell)
        }

        for (seg in detection.segments) {
            val segText = seg.text.trim()
            if (segText.isEmpty() || GroupAndFieldExtractor.isDecorativeOrBreakText(segText)) continue

            val fields = GroupAndFieldExtractor.parseLessonFields(segText)
            if (fields.subject.isBlank()) continue

            val effStart = fields.inlineTimeRange?.first ?: startTime
            val effEnd = fields.inlineTimeRange?.second ?: endTime

            val isMergedAcrossManyGroups = cell.gridSpan >= 4
            val isAmbiguous = seg.weekType == WeekType.UNCERTAIN || seg.confidence == ExtractionConfidence.LOW
            val reason = when {
                seg.ambiguityReason.isNotBlank() -> seg.ambiguityReason
                isMergedAcrossManyGroups && !fields.isSpecialEvent ->
                    "Katak ${cell.gridSpan} ta ustunga birlashtirilgan — tegishliligini tekshiring"
                else -> ""
            }
            val finalConfidence = when {
                isAmbiguous -> ExtractionConfidence.LOW
                isMergedAcrossManyGroups && !fields.isSpecialEvent -> ExtractionConfidence.MEDIUM
                else -> seg.confidence
            }

            out.add(
                ExtractedLesson(
                    subject = fields.subject,
                    weekdayIso = weekdayIso,
                    weekdayLabel = TimetableWeekdays.labelForIso(weekdayIso),
                    periodNumber = periodNum,
                    periodLabel = periodLabel,
                    startTime = effStart,
                    endTime = effEnd,
                    classroom = fields.classroom,
                    teacher = fields.teacher,
                    lessonType = fields.lessonType,
                    weekType = seg.weekType,
                    confidence = finalConfidence,
                    isAmbiguous = isAmbiguous,
                    ambiguityReason = reason,
                    isSpecialEvent = fields.isSpecialEvent,
                    sourceGroupMatch = groupMatch.matchedHeaderText,
                    tableIndex = tableIndex,
                    rowIndex = rowIndex,
                    colIndex = groupMatch.colStart,
                    rawCellText = segText
                )
            )
        }
    }

    private fun findGroupInTable(table: DocxTableModel, requestedGroup: String): GroupColumnMatch? {
        val scanRows = minOf(table.rowCount, 6)
        for (r in 0 until scanRows) {
            val row = table.rows[r]
            for (cell in row.cells) {
                val text = cell.fullText
                if (GroupAndFieldExtractor.headerMatchesGroup(text, requestedGroup)) {
                    return GroupColumnMatch(
                        tableIndex = table.tableIndex,
                        headerRowIndex = r,
                        colStart = cell.gridColStart,
                        colEnd = cell.gridColEnd,
                        matchedHeaderText = text.replace('\n', ' ').trim()
                    )
                }
            }
        }
        return null
    }

    private fun detectWeekdayColumn(table: DocxTableModel, headerRowIdx: Int, groupColStart: Int): Int? {
        val limit = minOf(groupColStart, 3)
        var bestCol: Int? = null
        var bestScore = 0
        for (c in 0 until limit) {
            var score = 0
            for (r in (headerRowIdx + 1) until table.rowCount) {
                val cell = resolveAnchorCell(table, r, c)
                if (cell != null && GroupAndFieldExtractor.detectWeekday(cell.fullText) != null) {
                    score++
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestCol = c
            }
        }
        return bestCol
    }

    private fun detectPeriodColumn(
        table: DocxTableModel,
        headerRowIdx: Int,
        groupColStart: Int,
        weekdayCol: Int?
    ): Int? {
        val limit = minOf(groupColStart, 4)
        var bestCol: Int? = null
        var bestScore = 0
        for (c in 0 until limit) {
            if (c == weekdayCol) continue
            var score = 0
            for (r in (headerRowIdx + 1) until table.rowCount) {
                val cell = resolveAnchorCell(table, r, c)
                if (cell != null && GroupAndFieldExtractor.detectPeriodNumber(cell.fullText) != null) {
                    score++
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestCol = c
            }
        }
        return bestCol
    }

    private fun detectTimeColumn(
        table: DocxTableModel,
        headerRowIdx: Int,
        groupColStart: Int,
        weekdayCol: Int?,
        periodCol: Int?
    ): Int? {
        val limit = minOf(groupColStart, 4)
        var bestCol: Int? = null
        var bestScore = 0
        for (c in 0 until limit) {
            if (c == weekdayCol || c == periodCol) continue
            var score = 0
            for (r in (headerRowIdx + 1) until table.rowCount) {
                val cell = resolveAnchorCell(table, r, c)
                if (cell != null && GroupAndFieldExtractor.extractTimeRange(cell.fullText) != null) {
                    score++
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestCol = c
            }
        }
        return bestCol
    }

    private fun detectWeekdayInTable(table: DocxTableModel, startRow: Int): Int? {
        for (r in startRow until minOf(table.rowCount, startRow + 4)) {
            val wd = detectBannerWeekday(table.rows[r])
            if (wd != null) return wd
            for (c in 0 until minOf(table.colCount, 2)) {
                val cell = resolveAnchorCell(table, r, c)
                val found = cell?.fullText?.let { GroupAndFieldExtractor.detectWeekday(it) }
                if (found != null) return found
            }
        }
        return null
    }

    private fun detectBannerWeekday(row: DocxRowModel): Int? {
        val nonEmpty = row.cells.filter { !it.isEmpty }
        if (nonEmpty.size == 1 && nonEmpty[0].gridSpan >= 3) {
            return GroupAndFieldExtractor.detectWeekday(nonEmpty[0].fullText)
        }
        return null
    }

    private fun isRepeatedHeaderRow(row: DocxRowModel, requestedGroup: String): Boolean {
        if (row.isHeaderRow) return true
        return row.cells.any { GroupAndFieldExtractor.headerMatchesGroup(it.fullText, requestedGroup) }
    }

    private fun shouldTreatAsTwoRowPeriod(
        table: DocxTableModel,
        rowIdx: Int,
        periodCol: Int?,
        timeCol: Int?,
        matchColStart: Int
    ): Boolean {
        if (rowIdx + 1 >= table.rowCount) return false
        val periodCell = periodCol?.let { table.cellAt(rowIdx, it) }
        val timeCell = timeCol?.let { table.cellAt(rowIdx, it) }
        val periodSpansTwo = periodCell != null && periodCell.isAnchor && periodCell.rowSpan == 2
        val timeSpansTwo = timeCell != null && timeCell.isAnchor && timeCell.rowSpan == 2

        if (periodSpansTwo || timeSpansTwo) {
            // Confirm group cell does NOT just represent two totally unrelated weekdays
            val nextWd = detectBannerWeekday(table.rows[rowIdx + 1])
            return nextWd == null && matchColStart in 0 until table.colCount
        }
        return false
    }

    private fun resolveAnchorCell(table: DocxTableModel, row: Int, col: Int): DocxCellModel? {
        val cell = table.cellAt(row, col) ?: return null
        return if (cell.isAnchor) cell else cell.anchorCell
    }

    private fun resolveEffectiveGroupCell(
        table: DocxTableModel,
        row: Int,
        colStart: Int,
        colEnd: Int
    ): DocxCellModel? {
        for (c in colStart..colEnd) {
            val raw = table.cellAt(row, c) ?: continue
            val anchor = if (raw.isAnchor) raw else raw.anchorCell
            if (anchor != null && !anchor.isEmpty) return anchor
        }
        return resolveAnchorCell(table, row, colStart)
    }

    private fun isAnchorAtRow(table: DocxTableModel, row: Int, col: Int): Boolean {
        val cell = table.cellAt(row, col) ?: return true
        val anchor = if (cell.isAnchor) cell else cell.anchorCell ?: return true
        return anchor.rawRow == row
    }

    private fun validateAndDeduplicate(
        groupCode: String,
        groupFound: Boolean,
        tablesCount: Int,
        weekdaysProcessed: List<Int>,
        lessons: List<ExtractedLesson>
    ): Pair<List<ExtractedLesson>, List<ValidationIssue>> {
        val issues = mutableListOf<ValidationIssue>()
        if (!groupFound) {
            issues.add(
                ValidationIssue(
                    code = "GROUP_NOT_FOUND",
                    severity = IssueSeverity.ERROR,
                    message = "\"$groupCode\" guruhi $tablesCount ta jadvalda topilmadi"
                )
            )
            return emptyList<ExtractedLesson>() to issues
        }

        // Deduplicate exact identical lesson entries
        val seenKeys = mutableSetOf<String>()
        val unique = mutableListOf<ExtractedLesson>()
        var duplicateCount = 0

        for (l in lessons) {
            val key = "${l.weekdayIso}|${l.periodNumber}|${l.weekType.id}|${l.subject.lowercase()}|${l.classroom.lowercase()}|${l.teacher.lowercase()}"
            if (seenKeys.add(key)) {
                unique.add(l)
            } else {
                duplicateCount++
            }
        }

        if (duplicateCount > 0) {
            issues.add(
                ValidationIssue(
                    code = "DUPLICATES_REMOVED",
                    severity = IssueSeverity.INFO,
                    message = "$duplicateCount ta takroriy dars olib tashlandi"
                )
            )
        }

        // Validate invalid times & overlapping slots
        val bySlot = unique.groupBy { it.weekdayIso to it.periodNumber }
        for ((slot, slotLessons) in bySlot) {
            val hasBoth = slotLessons.any { it.weekType == WeekType.BOTH }
            val hasSurat = slotLessons.any { it.weekType == WeekType.SURAT }
            val hasMaxraj = slotLessons.any { it.weekType == WeekType.MAXRAJ }
            if (hasBoth && (hasSurat || hasMaxraj)) {
                issues.add(
                    ValidationIssue(
                        code = "OVERLAP_WEEK_TYPE",
                        severity = IssueSeverity.WARNING,
                        message = "${TimetableWeekdays.labelForIso(slot.first)} ${slot.second}-para: hafta turi to'qnashuvi mavjud",
                        weekdayIso = slot.first,
                        periodNumber = slot.second
                    )
                )
            }
        }

        for (l in unique) {
            if (l.startTime.isNotEmpty() && l.endTime.isNotEmpty()) {
                val startMin = toMinutes(l.startTime)
                val endMin = toMinutes(l.endTime)
                if (startMin != null && endMin != null && endMin <= startMin) {
                    issues.add(
                        ValidationIssue(
                            code = "INVALID_TIME_RANGE",
                            severity = IssueSeverity.WARNING,
                            message = "${l.weekdayLabel} ${l.periodNumber}-para: tugash vaqti boshlanishdan oldin (${l.startTime}-${l.endTime})",
                            weekdayIso = l.weekdayIso,
                            periodNumber = l.periodNumber
                        )
                    )
                }
            }
        }

        val ambiguousCount = unique.count { it.isAmbiguous }
        if (ambiguousCount > 0) {
            issues.add(
                ValidationIssue(
                    code = "AMBIGUOUS_ENTRIES",
                    severity = IssueSeverity.WARNING,
                    message = "$ambiguousCount ta darsni tekshirish tavsiya etiladi"
                )
            )
        }

        if (weekdaysProcessed.isEmpty() && unique.isEmpty()) {
            issues.add(
                ValidationIssue(
                    code = "NO_LESSONS",
                    severity = IssueSeverity.INFO,
                    message = "Tanlangan guruh uchun darslar topilmadi"
                )
            )
        }

        return unique to issues
    }

    private fun toMinutes(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun failedResult(groupCode: String, fingerprint: String, error: String): TimetableExtractionResult {
        return TimetableExtractionResult(
            success = false,
            groupCode = groupCode,
            normalizedGroupCode = GroupAndFieldExtractor.normalizeGroupCode(groupCode),
            groupFound = false,
            groupMatches = emptyList(),
            tablesAnalyzed = 0,
            weekdaysProcessed = emptyList(),
            lessons = emptyList(),
            issues = listOf(
                ValidationIssue(
                    code = "PARSE_FAILED",
                    severity = IssueSeverity.ERROR,
                    message = error
                )
            ),
            sha256Fingerprint = fingerprint,
            errorMessage = error
        )
    }
}

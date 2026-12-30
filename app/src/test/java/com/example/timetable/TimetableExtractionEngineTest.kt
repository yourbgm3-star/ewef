package com.example.timetable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Comprehensive 10-scenario offline test suite for the DOCX Smart Timetable Extraction Engine.
 * Builds realistic OOXML (.docx) ZIP packages in memory with zero external dependencies or network access.
 */
class TimetableExtractionEngineTest {

    // -------------------------------------------------------------------------
    // Helper builders for minimal valid OOXML .docx packages
    // -------------------------------------------------------------------------

    private fun buildDocxBytes(
        bodyXml: String,
        stylesXml: String? = null,
        headerXml: String? = null
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }

            putEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Default Extension="xml" ContentType="application/xml"/>
                    <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>""".trimIndent()
            )

            putEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                </Relationships>""".trimIndent()
            )

            putEntry(
                "word/document.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <w:document
                    xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                    xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                    xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                    xmlns:v="urn:schemas-microsoft-com:vml"
                    xmlns:o="urn:schemas-microsoft-com:office:office">
                    <w:body>$bodyXml</w:body>
                </w:document>""".trimIndent()
            )

            if (stylesXml != null) {
                putEntry("word/styles.xml", stylesXml)
            }
            if (headerXml != null) {
                putEntry("word/header1.xml", headerXml)
            }
        }
        return baos.toByteArray()
    }

    private fun escapeXml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private fun p(text: String, pBdrBottom: Boolean = false, pBdrTop: Boolean = false): String {
        val bdr = if (pBdrBottom || pBdrTop) {
            buildString {
                append("<w:pPr><w:pBdr>")
                if (pBdrTop) append("""<w:top w:val="single" w:sz="6"/>""")
                if (pBdrBottom) append("""<w:bottom w:val="single" w:sz="6"/>""")
                append("</w:pBdr></w:pPr>")
            }
        } else ""
        return """<w:p>$bdr<w:r><w:t xml:space="preserve">${escapeXml(text)}</w:t></w:r></w:p>"""
    }

    private fun tc(
        innerXml: String,
        gridSpan: Int = 1,
        vMerge: String? = null // "restart" or "continue"
    ): String {
        val tcPr = buildString {
            if (gridSpan > 1 || vMerge != null) {
                append("<w:tcPr>")
                if (gridSpan > 1) append("""<w:gridSpan w:val="$gridSpan"/>""")
                if (vMerge != null) {
                    if (vMerge == "restart") append("""<w:vMerge w:val="restart"/>""")
                    else append("""<w:vMerge/>""")
                }
                append("</w:tcPr>")
            }
        }
        return "<w:tc>$tcPr$innerXml</w:tc>"
    }

    private fun tr(cellsXml: String, isHeader: Boolean = false): String {
        val trPr = if (isHeader) "<w:trPr><w:tblHeader/></w:trPr>" else ""
        return "<w:tr>$trPr$cellsXml</w:tr>"
    }

    private fun tbl(rowsXml: String): String = "<w:tbl>$rowsXml</w:tbl>"

    // -------------------------------------------------------------------------
    // Scenario 1: Standard simple timetable for group 4D24
    // -------------------------------------------------------------------------
    @Test
    fun scenario01_simpleTimetable_extractsAllFieldsForGroup4D24() {
        val xml = tbl(
            tr(
                tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("4D24")),
                isHeader = true
            ) +
                tr(
                    tc(p("Dushanba"), vMerge = "restart") +
                        tc(p("1")) +
                        tc(p("08:30-09:50")) +
                        tc(p("Algoritmlar (Ma'ruza)\n301-xona\ndots. Karimov A.B."))
                ) +
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("2")) +
                        tc(p("10:00-11:20")) +
                        tc(p("Ma'lumotlar bazasi (Amaliy)\n405-xona\no'qit. Sobirova D."))
                )
        )

        val result = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(xml), "4D24")
        assertTrue(result.success)
        assertTrue(result.groupFound)
        assertEquals("4D24", result.normalizedGroupCode)
        assertEquals(2, result.lessons.size)

        val first = result.lessons[0]
        assertEquals(1, first.weekdayIso)
        assertEquals("Dushanba", first.weekdayLabel)
        assertEquals(1, first.periodNumber)
        assertEquals("08:30", first.startTime)
        assertEquals("09:50", first.endTime)
        assertTrue(first.subject.contains("Algoritmlar"))
        assertEquals("Ma'ruza", first.lessonType)
        assertEquals("301", first.classroom)
        assertTrue(first.teacher.contains("Karimov"))
        assertEquals(WeekType.BOTH, first.weekType)
        assertEquals(ExtractionConfidence.HIGH, first.confidence)
        assertFalse(first.isAmbiguous)

        val second = result.lessons[1]
        assertEquals(1, second.weekdayIso)
        assertEquals(2, second.periodNumber)
        assertEquals("10:00", second.startTime)
        assertEquals("11:20", second.endTime)
        assertEquals("Amaliy", second.lessonType)
    }

    // -------------------------------------------------------------------------
    // Scenario 2: Fraction week detection (SURAT / MAXRAJ) across all strategies
    //             PLUS slash safety test (must NOT naively split on "/")
    // -------------------------------------------------------------------------
    @Test
    fun scenario02_fractionWeeks_allStructuralStrategiesAndSlashSafety() {
        val drawingLineP = """
            <w:p>
                <w:r>
                    <w:drawing>
                        <wp:inline>
                            <wp:extent cx="900000" cy="12700"/>
                            <a:graphic><a:graphicData>
                                <a:prstGeom prst="line"/>
                            </a:graphicData></a:graphic>
                        </wp:inline>
                    </w:drawing>
                </w:r>
            </w:p>
        """.trimIndent()

        val vmlLineP = """
            <w:p>
                <w:r>
                    <w:pict>
                        <v:line from="0pt,0pt" to="120pt,0pt"/>
                    </w:pict>
                </w:r>
            </w:p>
        """.trimIndent()

        val nestedTbl = tbl(
            tr(tc(p("Fizika (Ma'ruza) 201-xona"))) +
                tr(tc(p("Kimyo (Lab.) 202-xona")))
        )

        val xml = tbl(
            tr(tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("4D24")), isHeader = true) +
                // 1) Paragraph bottom border (both Surat & Maxraj)
                tr(
                    tc(p("Dushanba"), vMerge = "restart") +
                        tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(p("Matematika 101-xona", pBdrBottom = true) + p("Geometriya 102-xona"))
                ) +
                // 2) Paragraph bottom border with EMPTY numerator -> MAXRAJ only
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("2")) + tc(p("10:00-11:20")) +
                        tc(p("", pBdrBottom = true) + p("Tarix 103-xona"))
                ) +
                // 3) Paragraph top border with EMPTY denominator -> SURAT only
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("3")) + tc(p("11:30-12:50")) +
                        tc(p("Falsafa 104-xona") + p("", pBdrTop = true))
                ) +
                // 4) DrawingML horizontal line
                tr(
                    tc(p("Seshanba"), vMerge = "restart") +
                        tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(p("Dasturlash 301-xona") + drawingLineP + p("Tarmoqlar 302-xona"))
                ) +
                // 5) VML horizontal line
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("2")) + tc(p("10:00-11:20")) +
                        tc(p("Biologiya 401-xona") + vmlLineP + p("Ekologiya 402-xona"))
                ) +
                // 6) Nested 2-row table inside cell
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("3")) + tc(p("11:30-12:50")) +
                        tc(nestedTbl + p(""))
                ) +
                // 7) Explicit markers (Russian Числитель / Знаменатель)
                tr(
                    tc(p("Chorshanba"), vMerge = "restart") +
                        tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(p("Числитель: Линейная алгебра 210") + p("Знаменатель: Дискретная математика 211"))
                ) +
                // 8) Slash inside normal lesson & room ("Ingliz tili / B1", "3/204") MUST stay BOTH
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("2")) + tc(p("10:00-11:20")) +
                        tc(p("Ingliz tili / B1 3/204"))
                ) +
                // 9) 2-subrow vMerge period layout
                tr(
                    tc(p("Payshanba"), vMerge = "restart") +
                        tc(p("I"), vMerge = "restart") +
                        tc(p("08:30-09:50"), vMerge = "restart") +
                        tc(p("Kiberxavfsizlik 501-xona"))
                ) +
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p(""), vMerge = "continue") +
                        tc(p(""), vMerge = "continue") +
                        tc(p("Sun'iy intellekt 502-xona"))
                )
        )

        val res = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(xml), "4D24")
        assertTrue(res.success)

        // pBdr both
        val mon1 = res.lessons.filter { it.weekdayIso == 1 && it.periodNumber == 1 }
        assertEquals(2, mon1.size)
        assertEquals(WeekType.SURAT, mon1[0].weekType)
        assertTrue(mon1[0].subject.contains("Matematika"))
        assertEquals(WeekType.MAXRAJ, mon1[1].weekType)
        assertTrue(mon1[1].subject.contains("Geometriya"))

        // Empty numerator -> MAXRAJ only
        val mon2 = res.lessons.filter { it.weekdayIso == 1 && it.periodNumber == 2 }
        assertEquals(1, mon2.size)
        assertEquals(WeekType.MAXRAJ, mon2[0].weekType)
        assertTrue(mon2[0].subject.contains("Tarix"))

        // Empty denominator -> SURAT only
        val mon3 = res.lessons.filter { it.weekdayIso == 1 && it.periodNumber == 3 }
        assertEquals(1, mon3.size)
        assertEquals(WeekType.SURAT, mon3[0].weekType)
        assertTrue(mon3[0].subject.contains("Falsafa"))

        // DrawingML line
        val tue1 = res.lessons.filter { it.weekdayIso == 2 && it.periodNumber == 1 }
        assertEquals(2, tue1.size)
        assertEquals(WeekType.SURAT, tue1[0].weekType)
        assertEquals(WeekType.MAXRAJ, tue1[1].weekType)

        // VML line
        val tue2 = res.lessons.filter { it.weekdayIso == 2 && it.periodNumber == 2 }
        assertEquals(2, tue2.size)
        assertEquals(WeekType.SURAT, tue2[0].weekType)
        assertEquals(WeekType.MAXRAJ, tue2[1].weekType)

        // Nested table
        val tue3 = res.lessons.filter { it.weekdayIso == 2 && it.periodNumber == 3 }
        assertEquals(2, tue3.size)
        assertTrue(tue3.any { it.weekType == WeekType.SURAT && it.subject.contains("Fizika") })
        assertTrue(tue3.any { it.weekType == WeekType.MAXRAJ && it.subject.contains("Kimyo") })

        // Explicit Russian markers
        val wed1 = res.lessons.filter { it.weekdayIso == 3 && it.periodNumber == 1 }
        assertEquals(2, wed1.size)
        assertEquals(WeekType.SURAT, wed1[0].weekType)
        assertEquals(WeekType.MAXRAJ, wed1[1].weekType)

        // Slash safety: must NOT split!
        val wed2 = res.lessons.filter { it.weekdayIso == 3 && it.periodNumber == 2 }
        assertEquals(1, wed2.size)
        assertEquals(WeekType.BOTH, wed2[0].weekType)
        assertTrue(wed2[0].subject.contains("Ingliz tili / B1"))
        assertEquals("3/204", wed2[0].classroom)

        // 2-subrow vMerge period
        val thu1 = res.lessons.filter { it.weekdayIso == 4 && it.periodNumber == 1 }
        assertEquals(2, thu1.size)
        assertTrue(thu1.any { it.weekType == WeekType.SURAT && it.subject.contains("Kiberxavfsizlik") })
        assertTrue(thu1.any { it.weekType == WeekType.MAXRAJ && it.subject.contains("Sun'iy intellekt") })
    }

    // -------------------------------------------------------------------------
    // Scenario 3: Empty cells & decorative/break text remain ignored
    // -------------------------------------------------------------------------
    @Test
    fun scenario03_emptyCellsAndDecorativeRows_doNotHallucinateLessons() {
        val xml = tbl(
            tr(tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("4D24")), isHeader = true) +
                tr(tc(p("Dushanba"), vMerge = "restart") + tc(p("1")) + tc(p("08:30-09:50")) + tc(p(""))) +
                tr(tc(p(""), vMerge = "continue") + tc(p("2")) + tc(p("10:00-11:20")) + tc(p("Tanaffus"))) +
                tr(tc(p(""), vMerge = "continue") + tc(p("3")) + tc(p("11:30-12:50")) + tc(p("Anatomiya 205-xona"))) +
                tr(tc(p("Tasdiqlayman Dekan"), gridSpan = 4))
        )

        val res = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(xml), "4D24")
        assertTrue(res.success)
        assertEquals(1, res.lessons.size)
        assertTrue(res.lessons[0].subject.contains("Anatomiya"))
        assertEquals(3, res.lessons[0].periodNumber)
    }

    // -------------------------------------------------------------------------
    // Scenario 4: Merged cells (gridSpan + vMerge + special events)
    // -------------------------------------------------------------------------
    @Test
    fun scenario04_mergedCells_andSpecialEvents_flaggedProperly() {
        val xml = tbl(
            tr(
                tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) +
                    tc(p("4D23")) + tc(p("4D24")) + tc(p("4D25")),
                isHeader = true
            ) +
                // Special event merged across all 3 group columns
                tr(
                    tc(p("Dushanba"), vMerge = "restart") +
                        tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(p("Kelajak soati (Ma'rifat soati) Aktiv zali"), gridSpan = 3)
                ) +
                // Vertically merged lesson across period 2 and 3 (must NOT duplicate!)
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("2")) + tc(p("10:00-11:20")) +
                        tc(p("Kimyo 111")) +
                        tc(p("Laboratoriya ishi 315-xona"), vMerge = "restart") +
                        tc(p("Fizika 222"))
                ) +
                tr(
                    tc(p(""), vMerge = "continue") +
                        tc(p("3")) + tc(p("11:30-12:50")) +
                        tc(p("Tarix 112")) +
                        tc(p(""), vMerge = "continue") +
                        tc(p("Iqtisod 223"))
                )
        )

        val res = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(xml), "4D24")
        assertTrue(res.success)
        assertEquals(2, res.lessons.size)

        val special = res.lessons.first { it.periodNumber == 1 }
        assertTrue(special.isSpecialEvent)
        assertTrue(special.subject.contains("Kelajak soati"))

        val merged = res.lessons.first { it.periodNumber == 2 }
        assertTrue(merged.subject.contains("Laboratoriya ishi"))
    }

    // -------------------------------------------------------------------------
    // Scenario 5: Multi-page / multi-table continuation with shifted columns
    // -------------------------------------------------------------------------
    @Test
    fun scenario05_multiTableDocument_combinesGroupAcrossTables() {
        val table1 = tbl(
            tr(
                tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("4D24")) + tc(p("4D25")),
                isHeader = true
            ) +
                tr(
                    tc(p("Dushanba")) + tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(p("Matematika 101-xona")) + tc(p("Fizika 999-xona"))
                )
        )
        val table2 = tbl(
            tr(
                tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("4D23")) + tc(p("4D24")),
                isHeader = true
            ) +
                tr(
                    tc(p("Seshanba")) + tc(p("2")) + tc(p("10:00-11:20")) +
                        tc(p("Boshqa fan 888-xona")) + tc(p("Oliy matematika 204-xona"))
                )
        )

        val res = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(table1 + p(" ") + table2), "4D24")
        assertTrue(res.success)
        assertEquals(2, res.tablesAnalyzed)
        assertEquals(2, res.groupMatches.size)
        assertEquals(2, res.lessons.size)
        assertTrue(res.lessons.any { it.weekdayIso == 1 && it.subject.contains("Matematika") })
        assertTrue(res.lessons.any { it.weekdayIso == 2 && it.subject.contains("Oliy matematika") })
        assertFalse(res.lessons.any { it.subject.contains("Fizika") || it.subject.contains("Boshqa fan") })
    }

    // -------------------------------------------------------------------------
    // Scenario 6: Multiple group columns — zero leakage from neighbors
    // -------------------------------------------------------------------------
    @Test
    fun scenario06_multipleGroupColumns_isolatesTargetGroupOnly() {
        val xml = tbl(
            tr(
                tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) +
                    tc(p("4D21")) + tc(p("4D22")) + tc(p("4D23")) + tc(p("4D24")) + tc(p("4D25")),
                isHeader = true
            ) +
                tr(
                    tc(p("Juma")) + tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(p("Fan21")) + tc(p("Fan22")) + tc(p("Fan23")) +
                        tc(p("TargetFan 404-xona")) + tc(p("Fan25"))
                )
        )

        val res = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(xml), "4D24")
        assertTrue(res.success)
        assertEquals(1, res.lessons.size)
        assertTrue(res.lessons[0].subject.contains("TargetFan"))
        assertFalse(res.lessons.any { it.subject.contains("Fan21") || it.subject.contains("Fan25") })
    }

    // -------------------------------------------------------------------------
    // Scenario 7: Similar group codes — strict boundary matching
    // -------------------------------------------------------------------------
    @Test
    fun scenario07_similarGroupCodes_blocksFalseSubstringsAndAllowsSpacingVariants() {
        assertFalse(GroupAndFieldExtractor.headerMatchesGroup("14D24", "4D24"))
        assertFalse(GroupAndFieldExtractor.headerMatchesGroup("24D24", "4D24"))
        assertFalse(GroupAndFieldExtractor.headerMatchesGroup("4D240", "4D24"))
        assertFalse(GroupAndFieldExtractor.headerMatchesGroup("A4D24", "4D24"))

        assertTrue(GroupAndFieldExtractor.headerMatchesGroup("4D24", "4D24"))
        assertTrue(GroupAndFieldExtractor.headerMatchesGroup("4d24", "4D24"))
        assertTrue(GroupAndFieldExtractor.headerMatchesGroup("4D 24", "4D24"))
        assertTrue(GroupAndFieldExtractor.headerMatchesGroup("Guruh: 4D-24", "4D24"))
        assertTrue(GroupAndFieldExtractor.headerMatchesGroup("102 A", "102-A"))
        assertTrue(GroupAndFieldExtractor.headerMatchesGroup("102-A", "102 A"))

        val xml = tbl(
            tr(
                tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) +
                    tc(p("14D24")) + tc(p("24D24")) + tc(p("4D240")) + tc(p("4D 24")),
                isHeader = true
            ) +
                tr(
                    tc(p("Dushanba")) + tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(p("Wrong1")) + tc(p("Wrong2")) + tc(p("Wrong3")) + tc(p("CorrectGroupLesson"))
                )
        )
        val res = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(xml), "4D24")
        assertTrue(res.success)
        assertEquals(1, res.lessons.size)
        assertEquals("CorrectGroupLesson", res.lessons[0].subject)
    }

    // -------------------------------------------------------------------------
    // Scenario 8: Different weekday labels (Uzbek Latin/Cyrillic, Russian, English, spaced)
    // -------------------------------------------------------------------------
    @Test
    fun scenario08_multilingualAndLetterSpacedWeekdays() {
        assertEquals(1, GroupAndFieldExtractor.detectWeekday("Dushanba"))
        assertEquals(1, GroupAndFieldExtractor.detectWeekday("Душанба"))
        assertEquals(1, GroupAndFieldExtractor.detectWeekday("Понедельник"))
        assertEquals(1, GroupAndFieldExtractor.detectWeekday("Monday"))
        assertEquals(1, GroupAndFieldExtractor.detectWeekday("D U S H A N B A"))
        assertEquals(2, GroupAndFieldExtractor.detectWeekday("Сешанба"))
        assertEquals(3, GroupAndFieldExtractor.detectWeekday("Wednesday"))
        assertEquals(4, GroupAndFieldExtractor.detectWeekday("Четверг"))
        assertEquals(5, GroupAndFieldExtractor.detectWeekday("Жума"))
        assertEquals(6, GroupAndFieldExtractor.detectWeekday("Shanba"))
        assertNull(GroupAndFieldExtractor.detectWeekday("Matematika"))
    }

    // -------------------------------------------------------------------------
    // Scenario 9: Ambiguous stacked lesson blocks without border/line separator
    // -------------------------------------------------------------------------
    @Test
    fun scenario09_ambiguousStackedBlocks_flaggedUncertainAndLowConfidence() {
        val xml = tbl(
            tr(tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("4D24")), isHeader = true) +
                tr(
                    tc(p("Dushanba")) + tc(p("1")) + tc(p("08:30-09:50")) +
                        tc(
                            p("Statistika (Ma'ruza) 201-xona") +
                                p("   ") + // blank paragraph separator, NO border/line!
                                p("Ekonometrika (Amaliy) 305-xona")
                        )
                )
        )

        val res = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(xml), "4D24")
        assertTrue(res.success)
        assertEquals(2, res.lessons.size)
        assertTrue(res.lessons.all { it.weekType == WeekType.UNCERTAIN })
        assertTrue(res.lessons.all { it.confidence == ExtractionConfidence.LOW })
        assertTrue(res.lessons.all { it.isAmbiguous })
        assertTrue(res.issues.any { it.code == "AMBIGUOUS_ENTRIES" })
    }

    // -------------------------------------------------------------------------
    // Scenario 10: Corrupted, empty, invalid ZIP, and missing group inputs
    // -------------------------------------------------------------------------
    @Test
    fun scenario10_corruptedOrIncompleteDocx_failsGracefullyWithoutCrash() {
        // 1) Empty bytes
        val emptyRes = TimetableExtractionEngine.extractFromBytes(ByteArray(0), "4D24")
        assertFalse(emptyRes.success)
        assertNotNull(emptyRes.errorMessage)

        // 2) Random garbage bytes
        val corruptRes = TimetableExtractionEngine.extractFromBytes("not a docx".toByteArray(), "4D24")
        assertFalse(corruptRes.success)
        assertNotNull(corruptRes.errorMessage)

        // 3) Valid ZIP without word/document.xml
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("hello.txt"))
            zos.write("hi".toByteArray())
            zos.closeEntry()
        }
        val missingDocRes = TimetableExtractionEngine.extractFromBytes(baos.toByteArray(), "4D24")
        assertFalse(missingDocRes.success)
        assertNotNull(missingDocRes.errorMessage)

        // 4) Valid DOCX without requested group
        val noGroupXml = tbl(
            tr(tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("9Z99")), isHeader = true) +
                tr(tc(p("Dushanba")) + tc(p("1")) + tc(p("08:30-09:50")) + tc(p("Fan")))
        )
        val notFoundRes = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(noGroupXml), "4D24")
        assertFalse(notFoundRes.success)
        assertFalse(notFoundRes.groupFound)
        assertTrue(notFoundRes.errorMessage?.contains("4D24") == true)

        // 5) Blank group code
        val blankGroupRes = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(noGroupXml), "   ")
        assertFalse(blankGroupRes.success)
        assertNotNull(blankGroupRes.errorMessage)
    }

    // -------------------------------------------------------------------------
    // Scenario 11: Calendar-driven automatic MAXRAJ -> SURAT rollover
    //              (Exact user scenario: Fri Dec 25 = Maxraj -> Mon Dec 28 = Surat)
    // -------------------------------------------------------------------------
    @Test
    fun scenario11_weekCycleEngine_autoFlipsMaxrajToSuratOnMonday() {
        // 1) Detect document-level "Maxraj hafta" from DOCX paragraph / header
        val bodyXml = p("2026-2027 o'quv yili · Maxraj hafta") +
            tbl(
                tr(tc(p("Kun")) + tc(p("Para")) + tc(p("Vaqt")) + tc(p("4D24")), isHeader = true) +
                    tr(
                        tc(p("Dushanba")) + tc(p("1")) + tc(p("08:30-09:50")) +
                            tc(p("Matematika (Surat)", pBdrBottom = true) + p("Fizika (Maxraj)"))
                    )
            )
        val extracted = TimetableExtractionEngine.extractFromBytes(buildDocxBytes(bodyXml), "4D24")
        assertTrue(extracted.success)
        assertEquals(WeekType.MAXRAJ, extracted.detectedInitialWeekType)

        // 2) Verify legend containing BOTH "Surat / Maxraj" is ignored (returns null)
        assertNull(
            WeekCycleEngine.detectDocumentInitialWeekType(
                headersText = listOf("Surat / Maxraj hafta jadvali"),
                footersText = emptyList(),
                bodyTopText = emptyList()
            )
        )

        // 3) Upload date: Friday, Dec 25, 2026 (month 11 zero-based)
        val anchorMonday = WeekCycleEngine.mondayEpochDay(2026, 11, 25)
        assertEquals(WeekType.MAXRAJ, WeekCycleEngine.resolveWeekType(anchorMonday, WeekType.MAXRAJ, 2026, 11, 25)) // Fri
        assertEquals(WeekType.MAXRAJ, WeekCycleEngine.resolveWeekType(anchorMonday, WeekType.MAXRAJ, 2026, 11, 26)) // Sat
        assertEquals(WeekType.MAXRAJ, WeekCycleEngine.resolveWeekType(anchorMonday, WeekType.MAXRAJ, 2026, 11, 27)) // Sun
        assertEquals(7, WeekCycleEngine.isoDayOfWeek(2026, 11, 27)) // Sunday

        // Monday, Dec 28, 2026 -> automatically flips to SURAT!
        assertEquals(1, WeekCycleEngine.isoDayOfWeek(2026, 11, 28))
        assertEquals(WeekType.SURAT, WeekCycleEngine.resolveWeekType(anchorMonday, WeekType.MAXRAJ, 2026, 11, 28))
        assertEquals(WeekType.SURAT, WeekCycleEngine.resolveWeekType(anchorMonday, WeekType.MAXRAJ, 2027, 0, 3)) // Sun Jan 3

        // Monday, Jan 4, 2027 -> automatically flips back to MAXRAJ!
        assertEquals(WeekType.MAXRAJ, WeekCycleEngine.resolveWeekType(anchorMonday, WeekType.MAXRAJ, 2027, 0, 4))

        // Lesson filtering check
        assertTrue(WeekCycleEngine.lessonAppliesToWeek(WeekType.BOTH, WeekType.MAXRAJ))
        assertTrue(WeekCycleEngine.lessonAppliesToWeek(WeekType.BOTH, WeekType.SURAT))
        assertTrue(WeekCycleEngine.lessonAppliesToWeek(WeekType.MAXRAJ, WeekType.MAXRAJ))
        assertFalse(WeekCycleEngine.lessonAppliesToWeek(WeekType.SURAT, WeekType.MAXRAJ))
        assertTrue(WeekCycleEngine.lessonAppliesToWeek(WeekType.SURAT, WeekType.SURAT))
        assertFalse(WeekCycleEngine.lessonAppliesToWeek(WeekType.MAXRAJ, WeekType.SURAT))
    }
}

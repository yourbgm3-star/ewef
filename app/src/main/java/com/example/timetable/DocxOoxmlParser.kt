package com.example.timetable

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

class DocxParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Pure Kotlin/JDK OOXML (.docx) structural parser.
 * Works completely offline on Android API 24+ and standard JVM unit tests with zero external libraries.
 * Preserves tables, nested tables, gridSpan, vMerge, borders, drawings, VML lines, paragraphs, and style borders.
 */
object DocxOoxmlParser {

    private const val MAX_ZIP_ENTRIES = 500
    private const val MAX_ENTRY_BYTES = 25 * 1024 * 1024 // 25 MB safety cap per XML entry
    private const val MAX_TOTAL_BYTES = 60 * 1024 * 1024 // 60 MB total uncompressed cap

    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    fun parse(inputStream: InputStream): DocxPackageModel {
        val bytes = inputStream.readBytes()
        return parse(bytes)
    }

    fun parse(docxBytes: ByteArray): DocxPackageModel {
        if (docxBytes.isEmpty()) {
            throw DocxParseException("Fayl bo'sh")
        }
        val fingerprint = sha256(docxBytes)
        val entries = unzipSafely(docxBytes)

        val documentXmlBytes = entries["word/document.xml"]
            ?: throw DocxParseException("DOCX format noto'g'ri: word/document.xml topilmadi")

        val stylesXmlBytes = entries["word/styles.xml"]
        val numberingXmlBytes = entries["word/numbering.xml"]
        val relsXmlBytes = entries["word/_rels/document.xml.rels"]

        val styleBorders = if (stylesXmlBytes != null) {
            runCatching { parseStyleBorders(parseXml(stylesXmlBytes)) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val headersText = entries
            .filterKeys { it.startsWith("word/header") && it.endsWith(".xml") }
            .values
            .mapNotNull { xml -> runCatching { extractAllText(parseXml(xml)) }.getOrNull() }
            .filter { it.isNotBlank() }

        val footersText = entries
            .filterKeys { it.startsWith("word/footer") && it.endsWith(".xml") }
            .values
            .mapNotNull { xml -> runCatching { extractAllText(parseXml(xml)) }.getOrNull() }
            .filter { it.isNotBlank() }

        val document = try {
            parseXml(documentXmlBytes)
        } catch (e: Exception) {
            throw DocxParseException("XML hujjatni o'qishda xatolik: ${e.message}", e)
        }

        val body = findFirstDirectChildByLocalName(document.documentElement, "body")
            ?: throw DocxParseException("DOCX ichida w:body topilmadi")

        val tables = mutableListOf<DocxTableModel>()
        val bodyTopText = mutableListOf<String>()
        var currentSection = 0
        var nextTableIdx = 0

        val children = body.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (localName(el)) {
                "tbl" -> {
                    val parsed = parseTable(el, nextTableIdx++, currentSection, styleBorders)
                    tables.add(parsed)
                }
                "p" -> {
                    val pInfo = parseParagraph(el, styleBorders)
                    if (pInfo.text.isNotBlank()) {
                        bodyTopText.add(pInfo.text.trim())
                    }
                    val pPr = findFirstDirectChildByLocalName(el, "pPr")
                    if (pPr != null && findFirstDirectChildByLocalName(pPr, "sectPr") != null) {
                        currentSection++
                    }
                }
                "sdt" -> {
                    // Structured document tags can wrap tables in Word
                    val sdtContent = findFirstDirectChildByLocalName(el, "sdtContent")
                    if (sdtContent != null) {
                        val sdtChildren = sdtContent.childNodes
                        for (j in 0 until sdtChildren.length) {
                            val inner = sdtChildren.item(j)
                            if (inner.nodeType == Node.ELEMENT_NODE && localName(inner as Element) == "tbl") {
                                tables.add(parseTable(inner, nextTableIdx++, currentSection, styleBorders))
                            }
                        }
                    }
                }
            }
        }

        return DocxPackageModel(
            tables = tables,
            headersText = headersText,
            footersText = footersText,
            sha256Fingerprint = fingerprint,
            hasStylesXml = stylesXmlBytes != null,
            hasNumberingXml = numberingXmlBytes != null,
            hasRelsXml = relsXmlBytes != null,
            bodyTopText = bodyTopText
        )
    }

    private fun parseTable(
        tblElement: Element,
        tableIndex: Int,
        sectionIndex: Int,
        styleBorders: Map<String, DocxBorderInfo>
    ): DocxTableModel {
        val tblPr = findFirstDirectChildByLocalName(tblElement, "tblPr")
        val tableBorders = tblPr?.let {
            findFirstDirectChildByLocalName(it, "tblBorders")?.let { b -> parseBorders(b) }
        } ?: DocxBorderInfo()

        val rawRows = directChildrenByLocalName(tblElement, "tr")
        val parsedRows = mutableListOf<DocxRowModel>()
        var maxCols = 0

        for ((rowIdx, trEl) in rawRows.withIndex()) {
            val trPr = findFirstDirectChildByLocalName(trEl, "trPr")
            val isHeader = trPr != null && findFirstDirectChildByLocalName(trPr, "tblHeader") != null
            val tcElements = directChildrenByLocalName(trEl, "tc")

            val rowCells = mutableListOf<DocxCellModel>()
            var colCursor = 0

            for ((rawColIdx, tcEl) in tcElements.withIndex()) {
                val tcPr = findFirstDirectChildByLocalName(tcEl, "tcPr")
                val gridSpan = tcPr?.let {
                    findFirstDirectChildByLocalName(it, "gridSpan")?.let { gs ->
                        getAttr(gs, "val")?.toIntOrNull()?.coerceAtLeast(1)
                    }
                } ?: 1

                val vMerge = tcPr?.let {
                    val vm = findFirstDirectChildByLocalName(it, "vMerge")
                    if (vm == null) {
                        VerticalMergeType.NONE
                    } else {
                        val v = getAttr(vm, "val")?.lowercase()
                        if (v == "restart") VerticalMergeType.RESTART else VerticalMergeType.CONTINUE
                    }
                } ?: VerticalMergeType.NONE

                val cellBorders = tcPr?.let {
                    findFirstDirectChildByLocalName(it, "tcBorders")?.let { b -> parseBorders(b) }
                } ?: DocxBorderInfo()

                val shading = tcPr?.let {
                    findFirstDirectChildByLocalName(it, "shd")?.let { s -> getAttr(s, "fill").orEmpty() }
                } ?: ""

                val paragraphs = mutableListOf<DocxParagraphInfo>()
                val nestedTables = mutableListOf<DocxTableModel>()
                var nestedIdx = 0

                val cellChildren = tcEl.childNodes
                for (k in 0 until cellChildren.length) {
                    val child = cellChildren.item(k)
                    if (child.nodeType != Node.ELEMENT_NODE) continue
                    val childEl = child as Element
                    when (localName(childEl)) {
                        "p" -> paragraphs.add(parseParagraph(childEl, styleBorders))
                        "tbl" -> nestedTables.add(parseTable(childEl, nestedIdx++, sectionIndex, styleBorders))
                    }
                }

                val cell = DocxCellModel(
                    rawRow = rowIdx,
                    rawCol = rawColIdx,
                    gridColStart = colCursor,
                    gridSpan = gridSpan,
                    vMerge = vMerge,
                    borders = cellBorders,
                    paragraphs = paragraphs,
                    nestedTables = nestedTables,
                    shadingFill = shading
                )
                rowCells.add(cell)
                colCursor += gridSpan
            }

            if (colCursor > maxCols) maxCols = colCursor
            parsedRows.add(DocxRowModel(rowIndex = rowIdx, cells = rowCells, isHeaderRow = isHeader))
        }

        // Build expanded 2D grid resolving gridSpan and vMerge vertically
        val expandedRows = Array(parsedRows.size) { arrayOfNulls<DocxCellModel>(maxCols) }
        val anchorSpanCounts = mutableMapOf<Pair<Int, Int>, Int>()

        for (r in parsedRows.indices) {
            val rowModel = parsedRows[r]
            for (cell in rowModel.cells) {
                for (c in cell.gridColStart..cell.gridColEnd) {
                    if (c !in 0 until maxCols) continue
                    if (cell.vMerge == VerticalMergeType.CONTINUE && r > 0) {
                        val above = expandedRows[r - 1][c]
                        val anchor = above?.anchorCell ?: above
                        if (anchor != null) {
                            expandedRows[r][c] = cell.copy(isAnchor = false, anchorCell = anchor)
                            if (c == cell.gridColStart) {
                                val key = anchor.rawRow to anchor.gridColStart
                                anchorSpanCounts[key] = (anchorSpanCounts[key] ?: 1) + 1
                            }
                        } else {
                            expandedRows[r][c] = cell
                        }
                    } else {
                        expandedRows[r][c] = cell
                        if (c == cell.gridColStart) {
                            anchorSpanCounts[cell.rawRow to cell.gridColStart] = 1
                        }
                    }
                }
            }
        }

        // Update rowSpan values on anchor cells
        val finalRows = parsedRows.mapIndexed { r, row ->
            val resolvedGrid = (0 until maxCols).map { c ->
                val item = expandedRows[r][c]
                if (item != null && item.isAnchor) {
                    val span = anchorSpanCounts[item.rawRow to item.gridColStart] ?: 1
                    item.copy(rowSpan = span)
                } else {
                    item
                }
            }
            row.copy(gridCells = resolvedGrid)
        }

        return DocxTableModel(
            tableIndex = tableIndex,
            sectionIndex = sectionIndex,
            rowCount = finalRows.size,
            colCount = maxCols,
            tableBorders = tableBorders,
            rows = finalRows
        )
    }

    private fun parseParagraph(
        pElement: Element,
        styleBorders: Map<String, DocxBorderInfo>
    ): DocxParagraphInfo {
        val pPr = findFirstDirectChildByLocalName(pElement, "pPr")
        val styleId = pPr?.let {
            findFirstDirectChildByLocalName(it, "pStyle")?.let { ps -> getAttr(ps, "val").orEmpty() }
        } ?: ""

        val directBorders = pPr?.let {
            findFirstDirectChildByLocalName(it, "pBdr")?.let { b -> parseBorders(b) }
        } ?: DocxBorderInfo()

        val styleBorder = styleBorders[styleId] ?: DocxBorderInfo()
        val effectiveBorders = DocxBorderInfo(
            hasTop = directBorders.hasTop || styleBorder.hasTop,
            hasBottom = directBorders.hasBottom || styleBorder.hasBottom,
            hasBetween = directBorders.hasBetween || styleBorder.hasBetween,
            topStyle = directBorders.topStyle.ifEmpty { styleBorder.topStyle },
            bottomStyle = directBorders.bottomStyle.ifEmpty { styleBorder.bottomStyle }
        )

        val isNumbered = pPr != null && findFirstDirectChildByLocalName(pPr, "numPr") != null
        val alignment = pPr?.let {
            findFirstDirectChildByLocalName(it, "jc")?.let { jc -> getAttr(jc, "val").orEmpty() }
        } ?: ""
        val hasPageBreakBefore = pPr != null && findFirstDirectChildByLocalName(pPr, "pageBreakBefore") != null
        val hasSectionBreakAfter = pPr != null && findFirstDirectChildByLocalName(pPr, "sectPr") != null

        val spacingEl = pPr?.let { findFirstDirectChildByLocalName(it, "spacing") }
        val spaceBefore = spacingEl?.let { getAttr(it, "before")?.toIntOrNull() } ?: 0
        val spaceAfter = spacingEl?.let { getAttr(it, "after")?.toIntOrNull() } ?: 0

        val textBuilder = StringBuilder()
        var hasDrawingLine = false
        var isBold = false

        extractRunsRecursive(pElement, textBuilder) { drawingFound, boldFound ->
            if (drawingFound) hasDrawingLine = true
            if (boldFound) isBold = true
        }

        val cleanedText = textBuilder.toString()
            .replace('\u00A0', ' ')
            .replace("\r", "")
            .trimEnd()

        val trimmed = cleanedText.trim()
        val hasInlineRuleText = trimmed.length >= 3 && (
            trimmed.all { it in "─━—–-_=*" } ||
                Regex("^[─━—–_=]{3,}$").matches(trimmed)
            )

        return DocxParagraphInfo(
            text = cleanedText,
            borders = effectiveBorders,
            hasHorizontalDrawingLine = hasDrawingLine,
            hasInlineRuleText = hasInlineRuleText,
            hasPageBreakBefore = hasPageBreakBefore,
            hasSectionBreakAfter = hasSectionBreakAfter,
            styleId = styleId,
            isNumbered = isNumbered,
            alignment = alignment,
            spaceBeforeTwips = spaceBefore,
            spaceAfterTwips = spaceAfter,
            isBold = isBold
        )
    }

    private fun extractRunsRecursive(
        parent: Element,
        out: StringBuilder,
        flags: (hasDrawingLine: Boolean, isBold: Boolean) -> Unit
    ) {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (localName(el)) {
                "pPr" -> Unit
                "r" -> {
                    val rPr = findFirstDirectChildByLocalName(el, "rPr")
                    val bold = rPr != null && findFirstDirectChildByLocalName(rPr, "b") != null
                    if (bold) flags(false, true)
                    extractRunsRecursive(el, out, flags)
                }
                "hyperlink", "ins", "smartTag", "fldSimple" -> {
                    extractRunsRecursive(el, out, flags)
                }
                "t" -> {
                    out.append(el.textContent ?: "")
                }
                "tab" -> out.append(' ')
                "br" -> {
                    val type = getAttr(el, "type")
                    if (type == null || type == "textWrapping") {
                        out.append('\n')
                    }
                }
                "drawing" -> {
                    if (detectHorizontalDrawingLine(el)) {
                        flags(true, false)
                    }
                }
                "pict" -> {
                    if (detectVmlHorizontalLine(el)) {
                        flags(true, false)
                    }
                }
                "del" -> Unit // ignore tracked deletions
            }
        }
    }

    /**
     * Detects DrawingML horizontal divider lines or ultra-thin wide rectangles inside w:drawing.
     */
    private fun detectHorizontalDrawingLine(drawingEl: Element): Boolean {
        val prstGeoms = findAllDescendantsByLocalName(drawingEl, "prstGeom")
        val extents = findAllDescendantsByLocalName(drawingEl, "extent") +
            findAllDescendantsByLocalName(drawingEl, "ext")

        var wideAndFlat = false
        for (ext in extents) {
            val cx = ext.getAttribute("cx").toLongOrNull() ?: continue
            val cy = ext.getAttribute("cy").toLongOrNull() ?: continue
            // Horizontal rule: width > ~8pt (100000 EMU) and height < ~6pt (76200 EMU) OR cx >= 5 * cy
            if (cx >= 100_000L && (cy <= 76_200L || cx >= cy * 5L)) {
                wideAndFlat = true
                break
            }
        }

        for (geom in prstGeoms) {
            val prst = geom.getAttribute("prst").lowercase()
            if (prst == "line" || prst == "straightconnector1") {
                return true
            }
            if ((prst == "rect" || prst == "roundrect") && wideAndFlat) {
                return true
            }
        }

        if (findAllDescendantsByLocalName(drawingEl, "ln").isNotEmpty() && wideAndFlat) {
            return true
        }
        return false
    }

    /**
     * Detects VML horizontal lines (<v:line> or ultra-thin <v:rect>) inside w:pict.
     */
    private fun detectVmlHorizontalLine(pictEl: Element): Boolean {
        val lines = findAllDescendantsByLocalName(pictEl, "line")
        for (line in lines) {
            val from = line.getAttribute("from")
            val to = line.getAttribute("to")
            if (from.contains(",") && to.contains(",")) {
                val fy = from.substringAfter(",").replace(Regex("[^0-9.-]"), "").toDoubleOrNull() ?: 0.0
                val ty = to.substringAfter(",").replace(Regex("[^0-9.-]"), "").toDoubleOrNull() ?: 0.0
                val fx = from.substringBefore(",").replace(Regex("[^0-9.-]"), "").toDoubleOrNull() ?: 0.0
                val tx = to.substringBefore(",").replace(Regex("[^0-9.-]"), "").toDoubleOrNull() ?: 0.0
                if (kotlin.math.abs(tx - fx) > kotlin.math.abs(ty - fy) * 3.0) {
                    return true
                }
            } else {
                return true
            }
        }

        val rects = findAllDescendantsByLocalName(pictEl, "rect")
        for (rect in rects) {
            val style = rect.getAttribute("style").lowercase()
            val heightMatch = Regex("height\\s*:\\s*([0-9.]+)\\s*(pt|px|in|cm|mm)").find(style)
            val widthMatch = Regex("width\\s*:\\s*([0-9.]+)\\s*(pt|px|in|cm|mm)").find(style)
            if (heightMatch != null && widthMatch != null) {
                val h = heightMatch.groupValues[1].toDoubleOrNull() ?: 99.0
                val w = widthMatch.groupValues[1].toDoubleOrNull() ?: 0.0
                if (h <= 4.0 && w >= 20.0) return true
            }
        }

        // Check Word horizontal rule attribute (o:hr="t")
        val shapes = findAllDescendantsByLocalName(pictEl, "shape") + rects
        for (s in shapes) {
            val hrAttr = s.getAttribute("o:hr").lowercase()
            if (hrAttr == "t" || hrAttr == "true") return true
        }
        return false
    }

    private fun parseStyleBorders(stylesDoc: Document): Map<String, DocxBorderInfo> {
        val result = mutableMapOf<String, DocxBorderInfo>()
        val styleNodes = findAllDescendantsByLocalName(stylesDoc.documentElement, "style")
        for (styleEl in styleNodes) {
            val styleId = getAttr(styleEl, "styleId") ?: continue
            val pPr = findFirstDirectChildByLocalName(styleEl, "pPr") ?: continue
            val pBdr = findFirstDirectChildByLocalName(pPr, "pBdr") ?: continue
            result[styleId] = parseBorders(pBdr)
        }
        return result
    }

    private fun parseBorders(borderEl: Element): DocxBorderInfo {
        val topEl = findFirstDirectChildByLocalName(borderEl, "top")
        val bottomEl = findFirstDirectChildByLocalName(borderEl, "bottom")
        val betweenEl = findFirstDirectChildByLocalName(borderEl, "between")
        val insideHEl = findFirstDirectChildByLocalName(borderEl, "insideH")

        val topVal = topEl?.let { getAttr(it, "val").orEmpty() } ?: ""
        val bottomVal = bottomEl?.let { getAttr(it, "val").orEmpty() } ?: ""
        val betweenVal = betweenEl?.let { getAttr(it, "val").orEmpty() }
            ?: insideHEl?.let { getAttr(it, "val").orEmpty() } ?: ""

        return DocxBorderInfo(
            hasTop = topEl != null && topVal.lowercase() !in setOf("none", "nil", ""),
            hasBottom = bottomEl != null && bottomVal.lowercase() !in setOf("none", "nil", ""),
            hasBetween = betweenVal.lowercase() !in setOf("none", "nil", ""),
            topStyle = topVal,
            bottomStyle = bottomVal
        )
    }

    private fun unzipSafely(docxBytes: ByteArray): Map<String, ByteArray> {
        val result = mutableMapOf<String, ByteArray>()
        var totalBytes = 0L
        var count = 0

        try {
            ZipInputStream(ByteArrayInputStream(docxBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    count++
                    if (count > MAX_ZIP_ENTRIES) {
                        throw DocxParseException("Hujjat ichida juda ko'p fayllar bor")
                    }
                    if (!entry.isDirectory) {
                        val name = entry.name.replace('\\', '/')
                        if (name.startsWith("word/") && (name.endsWith(".xml") || name.endsWith(".rels"))) {
                            val buffer = ByteArray(8192)
                            val out = java.io.ByteArrayOutputStream()
                            var read = zis.read(buffer)
                            while (read != -1) {
                                totalBytes += read
                                if (out.size() + read > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                    throw DocxParseException("Hujjat hajmi juda katta")
                                }
                                out.write(buffer, 0, read)
                                read = zis.read(buffer)
                            }
                            result[name] = out.toByteArray()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: DocxParseException) {
            throw e
        } catch (e: Exception) {
            throw DocxParseException("DOCX ZIP arxivni ochib bo'lmadi: ${e.message}", e)
        }
        return result
    }

    private fun parseXml(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun extractAllText(doc: Document): String {
        val sb = StringBuilder()
        val tNodes = findAllDescendantsByLocalName(doc.documentElement, "t")
        for (node in tNodes) {
            val txt = node.textContent
            if (!txt.isNullOrBlank()) {
                sb.append(txt).append(' ')
            }
        }
        return sb.toString().trim()
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun localName(el: Element): String {
        return el.localName ?: el.tagName.substringAfter(':')
    }

    private fun getAttr(el: Element, local: String): String? {
        val nsVal = el.getAttributeNS(W_NS, local)
        if (nsVal.isNotEmpty()) return nsVal
        val prefixed = el.getAttribute("w:$local")
        if (prefixed.isNotEmpty()) return prefixed
        val plain = el.getAttribute(local)
        return plain.ifEmpty { null }
    }

    private fun findFirstDirectChildByLocalName(parent: Element, name: String): Element? {
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && localName(n as Element) == name) {
                return n
            }
        }
        return null
    }

    private fun directChildrenByLocalName(parent: Element, name: String): List<Element> {
        val result = mutableListOf<Element>()
        val nodes: NodeList = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && localName(n as Element) == name) {
                result.add(n)
            }
        }
        return result
    }

    private fun findAllDescendantsByLocalName(root: Element, name: String): List<Element> {
        val result = mutableListOf<Element>()
        fun walk(el: Element) {
            val nodes = el.childNodes
            for (i in 0 until nodes.length) {
                val n = nodes.item(i)
                if (n.nodeType == Node.ELEMENT_NODE) {
                    val child = n as Element
                    if (localName(child) == name) result.add(child)
                    walk(child)
                }
            }
        }
        walk(root)
        return result
    }
}

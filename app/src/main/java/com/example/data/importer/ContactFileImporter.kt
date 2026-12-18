package com.example.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.RecipientEntity
import com.example.data.local.RecipientStatus
import com.example.data.repository.DraftRecipientInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

data class ParsedContactTable(
    val fileName: String,
    val fileFormat: String,
    val rows: List<List<String>>,
    val hasHeaderRow: Boolean,
    val suggestedPhoneColumn: Int,
    val suggestedNameColumn: Int?,
)

data class ExtractionResult(
    val validRecipients: List<DraftRecipientInput>,
    val invalidRowCount: Int,
    val duplicateCount: Int,
)

object ContactFileImporter {

    private val phoneHeaderHints = listOf(
        "phone", "mobile", "tel", "cell", "number", "msisdn",
        "شماره", "موبایل", "تلفن", "همراه", "تماس",
    )

    private val nameHeaderHints = listOf(
        "name", "full_name", "fullname", "contact", "customer", "client",
        "نام", "مخاطب", "مشتری", "کاربر", "فامیلی",
    )

    suspend fun parseUri(context: Context, uri: Uri): Result<ParsedContactTable> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveFileName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("امکان خواندن فایل وجود ندارد.")

            if (bytes.isEmpty()) {
                error("فایل انتخاب‌شده خالی است.")
            }

            val isZipXlsx = fileName.endsWith(".xlsx", ignoreCase = true) ||
                (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())

            val rawRows = when {
                isZipXlsx -> parseXlsx(ByteArrayInputStream(bytes))
                fileName.endsWith(".xls", ignoreCase = true) -> {
                    // Check if XML Spreadsheet 2003 or legacy BIFF8
                    val head = String(bytes.take(256).toByteArray(), Charsets.UTF_8)
                    if (head.contains("<?xml", ignoreCase = true) || head.contains("<Workbook", ignoreCase = true)) {
                        parseSpreadsheetXml(bytes)
                    } else {
                        error("فرمت قدیمی Excel 97-2003 (.xls) پشتیبانی نمی‌شود. لطفاً فایل را با پسوند .xlsx یا .csv ذخیره کنید.")
                    }
                }
                else -> parseCsv(bytes)
            }

            val cleanedRows = rawRows
                .map { row -> row.map { it.trim() } }
                .filter { row -> row.any { it.isNotEmpty() } }

            if (cleanedRows.isEmpty()) {
                error("هیچ ردیف قابل خواندنی در فایل یافت نشد.")
            }

            val maxCols = cleanedRows.maxOf { it.size }.coerceAtLeast(1)
            val normalizedRows = cleanedRows.map { row ->
                if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
            }

            val firstRow = normalizedRows.first()
            val hasHeader = detectHeaderRow(firstRow, normalizedRows)
            val suggestedPhoneCol = detectPhoneColumn(normalizedRows, hasHeader)
            val suggestedNameCol = detectNameColumn(normalizedRows, hasHeader, suggestedPhoneCol)

            ParsedContactTable(
                fileName = fileName,
                fileFormat = if (isZipXlsx) "Excel (.xlsx)" else "CSV / Text",
                rows = normalizedRows,
                hasHeaderRow = hasHeader,
                suggestedPhoneColumn = suggestedPhoneCol,
                suggestedNameColumn = suggestedNameCol,
            )
        }
    }

    fun extractRecipients(
        table: ParsedContactTable,
        phoneColumn: Int,
        nameColumn: Int?,
        skipHeaderRow: Boolean,
    ): ExtractionResult {
        val dataRows = if (skipHeaderRow && table.rows.size > 1) table.rows.drop(1) else table.rows
        val seenPhones = HashSet<String>()
        val valid = mutableListOf<DraftRecipientInput>()
        var invalid = 0
        var duplicates = 0

        for (row in dataRows) {
            val rawPhone = row.getOrNull(phoneColumn).orEmpty().trim()
            if (rawPhone.isEmpty()) continue
            val normalized = PhoneUtils.normalizePhone(rawPhone)
            if (normalized == null) {
                invalid++
                continue
            }
            if (!seenPhones.add(normalized)) {
                duplicates++
                continue
            }
            val contactName = nameColumn?.let { row.getOrNull(it).orEmpty().trim() }.orEmpty()
            valid += DraftRecipientInput(
                phoneNumber = normalized,
                rawPhone = rawPhone,
                contactName = contactName,
            )
        }
        return ExtractionResult(
            validRecipients = valid,
            invalidRowCount = invalid,
            duplicateCount = duplicates,
        )
    }

    fun buildReportCsv(campaignTitle: String, recipients: List<RecipientEntity>): ByteArray {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel renders Persian text properly
        sb.append('\uFEFF')
        sb.appendLine("ردیف,نام مخاطب,شماره تلفن,وضعیت,تعداد تلاش,زمان ارسال,توضیحات")
        recipients.forEachIndexed { idx, item ->
            val statusFa = when (item.status) {
                RecipientStatus.SENT -> "ارسال شده"
                RecipientStatus.PENDING -> "در انتظار"
                RecipientStatus.FAILED -> "ناموفق"
                RecipientStatus.SKIPPED -> "رد شده"
            }
            val timeStr = item.sentAtMillis?.let { sdf.format(Date(it)) } ?: ""
            val cells = listOf(
                (idx + 1).toString(),
                item.contactName,
                item.phoneNumber,
                statusFa,
                item.attemptCount.toString(),
                timeStr,
                item.errorNote.orEmpty(),
            ).joinToString(",") { escapeCsvField(it) }
            sb.appendLine(cells)
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun buildSampleTemplateCsv(): ByteArray {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine("نام,شماره موبایل")
        sb.appendLine("علی رضایی,09123456789")
        sb.appendLine("سارا محمدی,09198765432")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun escapeCsvField(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        var name: String? = null
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx)
            }
        }
        return name ?: uri.lastPathSegment ?: "contacts"
    }

    private fun parseCsv(bytes: ByteArray): List<List<String>> {
        val text = decodeBytesWithBomDetection(bytes)
        val lines = text.split("\r\n", "\n", "\r")
        val sampleLines = lines.filter { it.isNotBlank() }.take(5)
        val delimiter = detectCsvDelimiter(sampleLines)
        val result = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow += currentField.toString()
                        currentField.clear()
                    }
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') i++
                        currentRow += currentField.toString()
                        currentField.clear()
                        result += currentRow.toList()
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow += currentField.toString()
                        currentField.clear()
                        result += currentRow.toList()
                        currentRow.clear()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += currentField.toString()
            result += currentRow.toList()
        }
        return result
    }

    private fun decodeBytesWithBomDetection(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        // Fallback to Windows-1256 if invalid UTF-8 replacement characters appear
        return if (utf8.contains('\uFFFD')) {
            runCatching { String(bytes, Charset.forName("windows-1256")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }

    private fun detectCsvDelimiter(sampleLines: List<String>): Char {
        if (sampleLines.isEmpty()) return ','
        val candidates = listOf(',', ';', '\t')
        return candidates.maxByOrNull { delim ->
            sampleLines.sumOf { line -> line.count { it == delim } }
        } ?: ','
    }

    private fun parseXlsx(inputStream: InputStream): List<List<String>> {
        var sharedStringsBytes: ByteArray? = null
        var firstSheetBytes: ByteArray? = null
        val otherSheets = mutableMapOf<String, ByteArray>()

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    name == "xl/sharedStrings.xml" -> sharedStringsBytes = zis.readBytes()
                    name == "xl/worksheets/sheet1.xml" -> firstSheetBytes = zis.readBytes()
                    name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> {
                        otherSheets[name] = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sheetBytes = firstSheetBytes
            ?: otherSheets.entries.minByOrNull { it.key }?.value
            ?: error("برگه‌ای (Sheet) در فایل اکسل یافت نشد.")

        val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(ByteArrayInputStream(it)) }.orEmpty()
        return parseWorksheetXml(ByteArrayInputStream(sheetBytes), sharedStrings)
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val result = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(stream, "UTF-8")

        var insideSi = false
        var insideT = false
        val currentSi = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            insideSi = true
                            currentSi.clear()
                        }
                        "t" -> if (insideSi) insideT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideSi && insideT) {
                        currentSi.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> insideT = false
                        "si" -> {
                            result += currentSi.toString()
                            insideSi = false
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return result
    }

    private fun parseWorksheetXml(stream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(stream, "UTF-8")

        var currentRow = mutableListOf<String>()
        var inRow = false
        var inCell = false
        var cellType = ""
        var cellColIdx = -1
        var inValue = false
        var inInlineStr = false
        var inText = false
        val cellText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        "c" -> if (inRow) {
                            inCell = true
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            val cellRef = parser.getAttributeValue(null, "r").orEmpty()
                            cellColIdx = if (cellRef.isNotEmpty()) columnIndexFromRef(cellRef) else currentRow.size
                            cellText.clear()
                        }
                        "v" -> if (inCell) inValue = true
                        "is" -> if (inCell) inInlineStr = true
                        "t" -> if (inCell && inInlineStr) inText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inCell && (inValue || inText)) {
                        cellText.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inValue = false
                        "t" -> inText = false
                        "is" -> inInlineStr = false
                        "c" -> if (inCell) {
                            val raw = cellText.toString()
                            val resolved = when (cellType) {
                                "s" -> raw.trim().toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                                "inlineStr", "str" -> raw
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> PhoneUtils.cleanExcelNumericCell(raw)
                            }
                            while (currentRow.size <= cellColIdx) {
                                currentRow.add("")
                            }
                            if (cellColIdx >= 0) {
                                currentRow[cellColIdx] = resolved
                            }
                            inCell = false
                        }
                        "row" -> if (inRow) {
                            rows += currentRow
                            inRow = false
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return rows
    }

    private fun parseSpreadsheetXml(bytes: ByteArray): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var currentRow = mutableListOf<String>()
        var inRow = false
        var inData = false
        val dataText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "Row" -> {
                        inRow = true
                        currentRow = mutableListOf()
                    }
                    "Data" -> if (inRow) {
                        inData = true
                        dataText.clear()
                    }
                }
                XmlPullParser.TEXT -> if (inData) dataText.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "Data" -> if (inData) {
                        currentRow += PhoneUtils.cleanExcelNumericCell(dataText.toString())
                        inData = false
                    }
                    "Row" -> if (inRow) {
                        rows += currentRow
                        inRow = false
                    }
                }
            }
            eventType = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch.isLetter()) {
                col = col * 26 + (ch.uppercaseChar().code - 'A'.code + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun detectHeaderRow(firstRow: List<String>, allRows: List<List<String>>): Boolean {
        if (allRows.size <= 1) return false
        val anyPhoneInFirstRow = firstRow.any { PhoneUtils.looksLikePhone(it) }
        if (!anyPhoneInFirstRow) return true
        val lowerCells = firstRow.map { it.lowercase() }
        return lowerCells.any { cell ->
            phoneHeaderHints.any { cell.contains(it) } || nameHeaderHints.any { cell.contains(it) }
        }
    }

    private fun detectPhoneColumn(rows: List<List<String>>, hasHeader: Boolean): Int {
        if (hasHeader) {
            val headerIdx = rows.first().indexOfFirst { cell ->
                val low = cell.lowercase()
                phoneHeaderHints.any { low.contains(it) }
            }
            if (headerIdx >= 0) return headerIdx
        }
        val sampleRows = if (hasHeader) rows.drop(1).take(30) else rows.take(30)
        val colCount = rows.firstOrNull()?.size ?: 1
        return (0 until colCount).maxByOrNull { col ->
            sampleRows.count { row -> PhoneUtils.looksLikePhone(row.getOrNull(col).orEmpty()) }
        } ?: 0
    }

    private fun detectNameColumn(rows: List<List<String>>, hasHeader: Boolean, phoneCol: Int): Int? {
        if (hasHeader) {
            val headerIdx = rows.first().indexOfFirst { cell ->
                val low = cell.lowercase()
                nameHeaderHints.any { low.contains(it) }
            }
            if (headerIdx >= 0 && headerIdx != phoneCol) return headerIdx
        }
        val colCount = rows.firstOrNull()?.size ?: 1
        if (colCount <= 1) return null
        val sampleRows = if (hasHeader) rows.drop(1).take(20) else rows.take(20)
        return (0 until colCount)
            .filter { it != phoneCol }
            .maxByOrNull { col ->
                sampleRows.count { row ->
                    val cell = row.getOrNull(col).orEmpty().trim()
                    cell.isNotEmpty() && !PhoneUtils.looksLikePhone(cell)
                }
            }?.takeIf { col ->
                sampleRows.any { row ->
                    val cell = row.getOrNull(col).orEmpty().trim()
                    cell.isNotEmpty() && !PhoneUtils.looksLikePhone(cell)
                }
            }
    }
}

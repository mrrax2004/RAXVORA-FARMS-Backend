package com.dairyfarm.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.stereotype.Service;

/**
 * Generates printable PDF (1.4) documents and Excel (.xlsx OOXML) workbooks without
 * requiring heavyweight external document dependencies.
 */
@Service
public class DocumentExportService {

    public byte[] buildPdf(String title, String subtitle, List<String> headerLines,
                           List<String[]> tableHeadersAndRows, List<String> footerLines,
                           float[] colWidths) {
        PdfWriter pdf = new PdfWriter(title, subtitle, headerLines, tableHeadersAndRows, footerLines, colWidths, false);
        return pdf.render();
    }

    public byte[] buildCellPdf(String title, String subtitle, List<String> headerLines,
                               List<String[]> tableHeadersAndRows, List<String> footerLines,
                               float[] colWidths) {
        PdfWriter pdf = new PdfWriter(title, subtitle, headerLines, tableHeadersAndRows, footerLines, colWidths, true);
        return pdf.render();
    }

    public byte[] buildXlsx(String sheetName, List<String> metaLines, List<String> headers, List<List<Object>> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            writeZip(zip, "[Content_Types].xml", contentTypesXml());
            writeZip(zip, "_rels/.rels", rootRelsXml());
            writeZip(zip, "xl/workbook.xml", workbookXml(safeSheetName(sheetName)));
            writeZip(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            writeZip(zip, "xl/styles.xml", stylesXml());
            writeZip(zip, "xl/worksheets/sheet1.xml", worksheetXml(metaLines, headers, rows));
            zip.finish();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate Excel workbook.", e);
        }
    }

    public static String money(BigDecimal value) {
        BigDecimal scaled = (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
        return "Rs. " + scaled.toPlainString();
    }

    public static String num(BigDecimal value) {
        if (value == null) return "0.00";
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static void writeZip(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String safeSheetName(String raw) {
        String cleaned = (raw == null || raw.isBlank() ? "Report" : raw.replaceAll("[\\\\/?*\\[\\]:]", " ")).trim();
        return cleaned.length() > 31 ? cleaned.substring(0, 31) : cleaned;
    }

    private static String xmlEscape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private static String contentTypesXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                </Types>
                """;
    }

    private static String rootRelsXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
                """;
    }

    private static String workbookXml(String sheetName) {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="%s" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.formatted(xmlEscape(sheetName));
    }

    private static String workbookRelsXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                </Relationships>
                """;
    }

    private static String stylesXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <fonts count="2">
                    <font><sz val="11"/><name val="Calibri"/></font>
                    <font><b/><sz val="11"/><name val="Calibri"/></font>
                  </fonts>
                  <fills count="3">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FFE6F0E9"/></patternFill></fill>
                  </fills>
                  <borders count="1">
                    <border><left/><right/><top/><bottom/><diagonal/></border>
                  </borders>
                  <cellStyleXfs count="1">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                  </cellStyleXfs>
                  <cellXfs count="3">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
                    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
                  </cellXfs>
                </styleSheet>
                """;
    }

    private static String worksheetXml(List<String> metaLines, List<String> headers, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        int rowIdx = 1;
        if (metaLines != null) {
            for (String meta : metaLines) {
                sb.append("<row r=\"").append(rowIdx).append("\">");
                appendStringCell(sb, cellRef(0, rowIdx), meta, rowIdx == 1 ? 2 : 0);
                sb.append("</row>");
                rowIdx++;
            }
            if (!metaLines.isEmpty()) rowIdx++;
        }
        if (headers != null && !headers.isEmpty()) {
            sb.append("<row r=\"").append(rowIdx).append("\">");
            for (int c = 0; c < headers.size(); c++) {
                appendStringCell(sb, cellRef(c, rowIdx), headers.get(c), 1);
            }
            sb.append("</row>");
            rowIdx++;
        }
        if (rows != null) {
            for (List<Object> row : rows) {
                sb.append("<row r=\"").append(rowIdx).append("\">");
                for (int c = 0; c < row.size(); c++) {
                    Object val = row.get(c);
                    if (val instanceof Number) {
                        sb.append("<c r=\"").append(cellRef(c, rowIdx)).append("\" t=\"n\"><v>")
                          .append(val.toString()).append("</v></c>");
                    } else {
                        appendStringCell(sb, cellRef(c, rowIdx), val == null ? "" : val.toString(), 0);
                    }
                }
                sb.append("</row>");
                rowIdx++;
            }
        }
        sb.append("</sheetData></worksheet>");
        return sb.toString();
    }

    private static void appendStringCell(StringBuilder sb, String ref, String text, int style) {
        sb.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"");
        if (style > 0) sb.append(" s=\"").append(style).append("\"");
        sb.append("><is><t>").append(xmlEscape(text)).append("</t></is></c>");
    }

    private static String cellRef(int colIndex, int rowIndex) {
        StringBuilder col = new StringBuilder();
        int n = colIndex;
        while (n >= 0) {
            col.insert(0, (char) ('A' + (n % 26)));
            n = (n / 26) - 1;
        }
        return col.toString() + rowIndex;
    }

    /** Minimal, crisp multi-page PDF 1.4 renderer using built-in Type1 Helvetica fonts. */
    private static final class PdfWriter {
        private static final float MARGIN = 36f;
        private final String title;
        private final String subtitle;
        private final List<String> headerLines;
        private final List<String[]> rows;
        private final List<String> footerLines;
        private final float[] colWidths;
        private final boolean cellBased;
        private final float pageWidth;
        private final float pageHeight;

        PdfWriter(String title, String subtitle, List<String> headerLines,
                  List<String[]> rows, List<String> footerLines, float[] colWidths, boolean cellBased) {
            this.title = sanitizeAscii(title);
            this.subtitle = sanitizeAscii(subtitle);
            this.headerLines = headerLines == null ? List.of() : headerLines;
            this.rows = rows == null ? List.of() : rows;
            this.footerLines = footerLines == null ? List.of() : footerLines;
            this.colWidths = colWidths;
            this.cellBased = cellBased;
            this.pageWidth = cellBased ? 842f : 595f;
            this.pageHeight = cellBased ? 595f : 842f;
        }

        byte[] render() {
            List<StringBuilder> pages = new ArrayList<>();
            StringBuilder page = new StringBuilder();
            pages.add(page);
            float y = pageHeight - MARGIN;

            // Title banner
            page.append("0.00 0.30 0.17 rg\n");
            page.append(String.format("%.2f %.2f %.2f %.2f re f\n", MARGIN, y - 42f, pageWidth - 2 * MARGIN, 46f));
            page.append("1 1 1 rg\n");
            drawText(page, "F2", 15f, MARGIN + 12f, y - 18f, title);
            drawText(page, "F1", 9.5f, MARGIN + 12f, y - 34f, subtitle);
            page.append("0 0 0 rg\n");
            y -= 62f;

            // Header metadata lines
            for (String line : headerLines) {
                if (y < MARGIN + 40f) {
                    page = new StringBuilder();
                    pages.add(page);
                    y = pageHeight - MARGIN;
                }
                drawText(page, "F1", 9.5f, MARGIN, y, sanitizeAscii(line));
                y -= 14f;
            }
            y -= 8f;

            // Table rows (row 0 is table header)
            float totalWidth = pageWidth - 2 * MARGIN;
            for (int r = 0; r < rows.size(); r++) {
                boolean isHeader = (r == 0);
                float rowHeight = rowHeight(isHeader);
                if (y - rowHeight < MARGIN + 24f) {
                    page = new StringBuilder();
                    pages.add(page);
                    y = pageHeight - MARGIN;
                    if (!isHeader && !rows.isEmpty()) {
                        drawRow(page, rows.get(0), true, 0, y, totalWidth);
                        y -= rowHeight(true);
                    }
                }
                drawRow(page, rows.get(r), isHeader, r, y, totalWidth);
                y -= rowHeight;
            }

            y -= 12f;
            for (String line : footerLines) {
                if (y < MARGIN + 18f) {
                    page = new StringBuilder();
                    pages.add(page);
                    y = pageHeight - MARGIN;
                }
                drawText(page, line.startsWith("TOTAL") || line.startsWith("Net") || line.startsWith("Total") ? "F2" : "F1",
                        10f, MARGIN, y, sanitizeAscii(line));
                y -= 15f;
            }

            return assemblePdf(pages);
        }

        private float rowHeight(boolean isHeader) {
            return isHeader ? (cellBased ? 22f : 20f) : (cellBased ? 20f : 18f);
        }

        private void drawRow(StringBuilder page, String[] cells, boolean isHeader, int rowIndex, float topY,
                             float totalWidth) {
            float height = rowHeight(isHeader);
            float bottomY = topY - height + 4f;
            if (isHeader) {
                page.append(cellBased ? "0.00 0.30 0.17 rg\n" : "0.90 0.94 0.91 rg\n");
                page.append(String.format("%.2f %.2f %.2f %.2f re f\n", MARGIN, bottomY, totalWidth, height));
            } else if (cellBased && rowIndex % 2 == 0) {
                page.append("0.96 0.98 0.96 rg\n");
                page.append(String.format("%.2f %.2f %.2f %.2f re f\n", MARGIN, bottomY, totalWidth, height));
            }

            page.append(cellBased ? "0.55 0.62 0.56 RG 0.55 w\n" : "0.85 0.88 0.85 RG 0.5 w\n");
            page.append(String.format("%.2f %.2f m %.2f %.2f l S\n",
                    MARGIN, bottomY, MARGIN + totalWidth, bottomY));
            if (cellBased) {
                page.append(String.format("%.2f %.2f m %.2f %.2f l S\n",
                        MARGIN, topY + 4f, MARGIN + totalWidth, topY + 4f));
            }

            page.append(cellBased && isHeader ? "1 1 1 rg\n" : "0 0 0 rg\n");
            float x = MARGIN + 4f;
            float borderX = MARGIN;
            for (int c = 0; c < cells.length; c++) {
                float w = (colWidths != null && c < colWidths.length) ? colWidths[c] : (totalWidth / Math.max(1, cells.length));
                int maxChars = Math.max(6, (int) (w / 4.8f));
                String text = truncate(sanitizeAscii(cells[c]), maxChars);
                drawText(page, isHeader ? "F2" : "F1", 8.5f, x, topY - 10f, text);
                x += w;
                if (cellBased) {
                    borderX += w;
                    page.append(String.format("%.2f %.2f m %.2f %.2f l S\n",
                            borderX, bottomY, borderX, topY + 4f));
                }
            }
            page.append("0 0 0 rg\n");
        }

        private static void drawText(StringBuilder sb, String font, float size, float x, float y, String text) {
            sb.append("BT /").append(font).append(' ').append(size).append(" Tf ")
              .append(String.format("%.2f %.2f Td ", x, y))
              .append('(').append(escapePdf(text)).append(") Tj ET\n");
        }

        private static String truncate(String s, int max) {
            if (s == null) return "";
            if (s.length() <= max) return s;
            return s.substring(0, Math.max(1, max - 2)) + "..";
        }

        private static String sanitizeAscii(String text) {
            if (text == null) return "";
            String replaced = text.replace("₹", "Rs. ").replace("—", "-").replace("–", "-").replace("·", "|");
            StringBuilder out = new StringBuilder(replaced.length());
            for (char ch : replaced.toCharArray()) {
                out.append(ch >= 32 && ch <= 126 ? ch : ' ');
            }
            return out.toString();
        }

        private static String escapePdf(String text) {
            return text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
        }

        private byte[] assemblePdf(List<StringBuilder> pages) {
            List<byte[]> objects = new ArrayList<>();
            // 1: Catalog, 2: Pages, 3: F1 Helvetica, 4: F2 Helvetica-Bold
            int pageCount = pages.size();
            StringBuilder kids = new StringBuilder();
            for (int i = 0; i < pageCount; i++) {
                int pageObjId = 5 + i * 2;
                kids.append(pageObjId).append(" 0 R ");
            }
            objects.add("<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII));
            objects.add(("<< /Type /Pages /Kids [ " + kids + "] /Count " + pageCount + " >>").getBytes(StandardCharsets.US_ASCII));
            objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.US_ASCII));
            objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>".getBytes(StandardCharsets.US_ASCII));

            for (int i = 0; i < pageCount; i++) {
                int contentObjId = 6 + i * 2;
                byte[] streamBytes = pages.get(i).toString().getBytes(StandardCharsets.US_ASCII);
                String pageDict = String.format(
                        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.0f %.0f] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents %d 0 R >>",
                        pageWidth, pageHeight, contentObjId);
                objects.add(pageDict.getBytes(StandardCharsets.US_ASCII));
                String streamHeader = "<< /Length " + streamBytes.length + " >>\nstream\n";
                byte[] headerBytes = streamHeader.getBytes(StandardCharsets.US_ASCII);
                byte[] footerBytes = "\nendstream".getBytes(StandardCharsets.US_ASCII);
                byte[] combined = new byte[headerBytes.length + streamBytes.length + footerBytes.length];
                System.arraycopy(headerBytes, 0, combined, 0, headerBytes.length);
                System.arraycopy(streamBytes, 0, combined, headerBytes.length, streamBytes.length);
                System.arraycopy(footerBytes, 0, combined, headerBytes.length + streamBytes.length, footerBytes.length);
                objects.add(combined);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try {
                out.write("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
                List<Integer> offsets = new ArrayList<>();
                for (int i = 0; i < objects.size(); i++) {
                    offsets.add(out.size());
                    out.write(((i + 1) + " 0 obj\n").getBytes(StandardCharsets.US_ASCII));
                    out.write(objects.get(i));
                    out.write("\nendobj\n".getBytes(StandardCharsets.US_ASCII));
                }
                int xrefPos = out.size();
                out.write(("xref\n0 " + (objects.size() + 1) + "\n").getBytes(StandardCharsets.US_ASCII));
                out.write("0000000000 65535 f \n".getBytes(StandardCharsets.US_ASCII));
                for (int offset : offsets) {
                    out.write(String.format("%010d 00000 n \n", offset).getBytes(StandardCharsets.US_ASCII));
                }
                out.write(("trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefPos + "\n%%EOF")
                        .getBytes(StandardCharsets.US_ASCII));
            } catch (IOException e) {
                throw new IllegalStateException("Failed to assemble PDF.", e);
            }
            return out.toByteArray();
        }
    }
}

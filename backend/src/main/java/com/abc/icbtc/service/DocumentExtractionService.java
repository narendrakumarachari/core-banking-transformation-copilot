package com.abc.icbtc.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Text extraction for knowledge-document uploads
 * Supported: .txt/.md/.java/.cob/.cbl/.sql as plain text;
 * .pdf via Apache PDFBox; .docx/.xlsx via Apache POI. Anything else is
 * rejected with 400. Extracted text is capped by the caller at 50,000
 * characters, the same cap as text ingestion.
 */
@Service
public class DocumentExtractionService {

    /** File extensions treated as plain text. */
    public static final java.util.Set<String> TEXT_EXTENSIONS = java.util.Set.of(
            "txt", "md", "java", "cob", "cbl", "sql");

    public String extract(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        String extension = extensionOf(filename);
        try {
            return switch (extension) {
                case "pdf" -> extractPdf(file);
                case "docx" -> extractDocx(file);
                case "xlsx" -> extractXlsx(file);
                default -> {
                    if (TEXT_EXTENSIONS.contains(extension)) {
                        yield new String(file.getBytes(), StandardCharsets.UTF_8);
                    }
                    throw new IllegalArgumentException(
                            "Unsupported document type: " + filename
                                    + " (expected .txt, .md, .java, .cob, .cbl, .sql, .pdf, .docx or .xlsx)");
                }
            };
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read uploaded file: " + filename, ex);
        }
    }

    static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot >= 0 ? filename.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private String extractPdf(MultipartFile file) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            return new PDFTextStripper().getText(document);
        }
    }

    private String extractDocx(MultipartFile file) throws IOException {
        try (XWPFDocument document = new XWPFDocument(file.getInputStream());
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return extractor.getText();
        }
    }

    private String extractXlsx(MultipartFile file) throws IOException {
        DataFormatter formatter = new DataFormatter();
        StringBuilder text = new StringBuilder();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            for (Sheet sheet : workbook) {
                text.append(sheet.getSheetName()).append('\n');
                for (Row row : sheet) {
                    for (int i = 0; i < row.getLastCellNum(); i++) {
                        if (row.getCell(i) == null) {
                            continue;
                        }
                        if (text.length() > 0 && text.charAt(text.length() - 1) != '\n') {
                            text.append('\t');
                        }
                        text.append(formatter.formatCellValue(row.getCell(i)));
                    }
                    text.append('\n');
                }
            }
        }
        return text.toString();
    }
}

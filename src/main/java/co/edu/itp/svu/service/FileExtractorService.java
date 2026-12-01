package co.edu.itp.svu.service;

import co.edu.itp.svu.domain.ArchivoAdjunto;
import co.edu.itp.svu.service.storage.AttachmentStorage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class FileExtractorService {

    private final Logger log = LoggerFactory.getLogger(FileExtractorService.class);

    private final AttachmentStorage storage;

    public FileExtractorService(AttachmentStorage storage) {
        this.storage = storage;
    }

    public String extractTextFromAttachments(Set<ArchivoAdjunto> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            return "";
        }

        return attachments.stream().map(this::extractTextFromFile).collect(Collectors.joining("\n\n---\n\n"));
    }

    public String extractTextFromFile(ArchivoAdjunto attachment) {
        Path temporary = null;
        try (InputStream input = storage.open(attachment.getUrlArchivo())) {
            temporary = Files.createTempFile("svu-ocr-", ".bin");
            Files.copy(input, temporary, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            String mimeType = attachment.getTipo();
            File file = temporary.toFile();
            if ("application/pdf".equalsIgnoreCase(mimeType)) return extractTextFromPdf(file);
            if (mimeType != null && mimeType.startsWith("image/")) return extractTextFromImage(file);
            if (mimeType != null && mimeType.startsWith("text/")) return extractTextFromTextFile(file);
            return "";
        } catch (Exception e) {
            log.warn("Authorized attachment extraction failed: {}", e.getClass().getSimpleName());
            return "";
        } finally {
            if (temporary != null) try {
                Files.deleteIfExists(temporary);
            } catch (IOException e) {
                log.warn("Could not remove temporary extraction file");
            }
        }
    }

    private String extractTextFromPdf(File file) {
        try (PDDocument document = org.apache.pdfbox.Loader.loadPDF(file)) {
            PDFTextStripper pdfStripper = new PDFTextStripper();
            return pdfStripper.getText(document);
        } catch (IOException e) {
            log.warn("PDF text extraction failed: {}", e.getClass().getSimpleName());
            return "";
        }
    }

    private String extractTextFromTextFile(File file) {
        try {
            return Files.readString(file.toPath());
        } catch (IOException e) {
            log.warn("Text extraction failed: {}", e.getClass().getSimpleName());
            return "";
        }
    }

    /**
     * Extracts text from an image file using Tesseract OCR.
     * This method can be adapted to dynamically choose the language.
     *
     * @param file The image file to process.
     * @return The extracted text as a String, or an empty string if an error occurs.
     */
    private String extractTextFromImage(File file) {
        String englishText = ocrWithLanguage(file, "eng");
        String spanishText = ocrWithLanguage(file, "spa");

        return englishText + "\n" + spanishText;
    }

    /**
     * Performs OCR on a given file using the specified language.
     *
     * @param file     The image file.
     * @param language The language to use for OCR (e.g., "eng" or "spa").
     * @return The extracted text.
     */
    private String ocrWithLanguage(File file, String language) {
        Tesseract tesseract = new Tesseract();
        try {
            URL tessdataURL = getClass().getResource("/tessdata");
            if (tessdataURL == null) {
                log.error(
                    "FATAL: Cannot find the 'tessdata' directory. Please ensure 'src/main/resources/tessdata' exists and contains your .traineddata files."
                );
                return "";
            }

            File tessdataFolder = new File(tessdataURL.toURI());

            tesseract.setDatapath(tessdataFolder.getAbsolutePath());

            tesseract.setLanguage(language);

            return tesseract.doOCR(file);
        } catch (TesseractException e) {
            log.warn("Image OCR failed for language {}", language);
            return "";
        } catch (URISyntaxException e) {
            log.error("Error converting tessdata folder path. This can happen with unusual characters in the project path.", e);
            return "";
        }
    }
}

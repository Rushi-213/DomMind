package com.docmind.service;

import com.docmind.exception.DocumentProcessingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
public class DocumentParserService {

    private static final Logger log = LoggerFactory.getLogger(DocumentParserService.class);

    public List<Document> parse(MultipartFile file) {
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document";
        String contentType = file.getContentType() != null ? file.getContentType() : "";

        log.info("Parsing document: {} (size: {} bytes, contentType: {})", fileName, file.getSize(), contentType);

        try {
            byte[] bytes = file.getBytes();
            Resource resource = new ByteArrayResource(bytes) {
                @Override
                public String getFilename() {
                    return fileName;
                }
            };

            if (fileName.toLowerCase().endsWith(".pdf") || contentType.toLowerCase().contains("pdf")) {
                return parsePdf(resource);
            } else {
                return parseGenericFile(resource);
            }
        } catch (IOException ex) {
            log.error("Failed to read bytes from uploaded file: {}", fileName, ex);
            throw new DocumentProcessingException("Could not read uploaded file: " + fileName, ex);
        } catch (Exception ex) {
            log.error("Failed to parse document {}: {}", fileName, ex.getMessage(), ex);
            throw new DocumentProcessingException("Failed to parse document: " + fileName + " — " + ex.getMessage(), ex);
        }
    }

    private List<Document> parsePdf(Resource resource) {
        PdfDocumentReaderConfig config = PdfDocumentReaderConfig.builder()
                .withPageTopMargin(0)
                .withPageBottomMargin(0)
                .withPagesPerDocument(1)
                .build();

        PagePdfDocumentReader pdfReader = new PagePdfDocumentReader(resource, config);
        return pdfReader.read();
    }

    private List<Document> parseGenericFile(Resource resource) {
        TikaDocumentReader tikaReader = new TikaDocumentReader(resource);
        return tikaReader.read();
    }
}

package com.abc.icbtc.web;

import com.abc.icbtc.service.SchemaCompareService;
import com.abc.icbtc.web.dto.CompareSchemasRequest;
import com.abc.icbtc.web.dto.SchemaComparisonResponse;
import com.abc.icbtc.web.dto.SchemaDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Schema parsing and comparison. */
@RestController
@RequestMapping("/api/v1/schemas")
public class SchemaController {

    private final SchemaCompareService schemaService;

    public SchemaController(SchemaCompareService schemaService) {
        this.schemaService = schemaService;
    }

    /** Parses an uploaded.sql DDL or.json schema file. */
    @PostMapping(value = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SchemaDto> parse(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(schemaService.parse(file));
    }

    /** Compares a legacy schema against a modern schema and persists the result. */
    @PostMapping("/compare")
    public ResponseEntity<SchemaComparisonResponse> compare(
            @Valid @RequestBody CompareSchemasRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(schemaService.compare(request));
    }

    @GetMapping("/comparisons")
    public ResponseEntity<Page<SchemaComparisonResponse>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(schemaService.list(pageable));
    }

    @GetMapping("/comparisons/{id}")
    public ResponseEntity<SchemaComparisonResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(schemaService.get(id));
    }
}

package com.abc.icbtc.service;

import com.abc.icbtc.domain.BusinessAnalysis;
import com.abc.icbtc.repository.BusinessAnalysisRepository;
import com.abc.icbtc.web.dto.BusinessAnalysisResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Read access to business analyses (informational — no approve/reject). */
@Service
public class BusinessAnalysisService {

    private final BusinessAnalysisRepository analyses;
    private final ObjectMapper objectMapper;

    public BusinessAnalysisService(BusinessAnalysisRepository analyses, ObjectMapper objectMapper) {
        this.analyses = analyses;
        this.objectMapper = objectMapper;
    }

    public Page<BusinessAnalysisResponse> list(Pageable pageable, String applicationName) {
        Page<BusinessAnalysis> page;
        if (applicationName != null && !applicationName.isBlank()) {
            page = analyses.findByApplicationName(applicationName.trim(), pageable);
        } else {
            page = analyses.findAll(pageable);
        }
        return page.map(this::toResponse);
    }

    public BusinessAnalysisResponse get(Long id) {
        BusinessAnalysis analysis = analyses.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Business analysis not found: " + id));
        return toResponse(analysis);
    }

    public BusinessAnalysisResponse toResponse(BusinessAnalysis a) {
        return new BusinessAnalysisResponse(a.getId(), a.getApplicationName(), a.getTopic(),
                a.getSummary(), parseJson(a.getWorkflowStepsJson()),
                parseJson(a.getLifecycleStatesJson()), parseJson(a.getBusinessRulesJson()),
                parseJson(a.getGapsJson()), a.getConfidence(), a.getAnalysedBy(),
                a.getAnalysedAt());
    }

    private JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.nullNode();
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return objectMapper.nullNode();
        }
    }
}

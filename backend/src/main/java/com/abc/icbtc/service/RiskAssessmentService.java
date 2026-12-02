package com.abc.icbtc.service;

import com.abc.icbtc.domain.RiskAssessment;
import com.abc.icbtc.repository.RiskAssessmentRepository;
import com.abc.icbtc.web.dto.RiskAssessmentResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Read access to risk assessments (read-only facts — no approve/reject). */
@Service
public class RiskAssessmentService {

    private final RiskAssessmentRepository assessments;
    private final ObjectMapper objectMapper;

    public RiskAssessmentService(RiskAssessmentRepository assessments, ObjectMapper objectMapper) {
        this.assessments = assessments;
        this.objectMapper = objectMapper;
    }

    public Page<RiskAssessmentResponse> list(Pageable pageable, String applicationName) {
        Page<RiskAssessment> page;
        if (applicationName != null && !applicationName.isBlank()) {
            page = assessments.findByApplicationName(applicationName.trim(), pageable);
        } else {
            page = assessments.findAll(pageable);
        }
        return page.map(this::toResponse);
    }

    public RiskAssessmentResponse get(Long id) {
        RiskAssessment assessment = assessments.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Risk assessment not found: " + id));
        return toResponse(assessment);
    }

    public RiskAssessmentResponse toResponse(RiskAssessment r) {
        return new RiskAssessmentResponse(r.getId(), r.getApplicationName(), r.getScore(),
                r.getLevel(), parseJson(r.getFactorsJson()), parseJson(r.getMitigationsJson()),
                r.getAssessedBy(), r.getAssessedAt());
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

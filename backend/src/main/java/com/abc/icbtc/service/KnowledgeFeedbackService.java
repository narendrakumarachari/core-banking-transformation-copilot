package com.abc.icbtc.service;

import com.abc.icbtc.domain.AskRecord;
import com.abc.icbtc.domain.KnowledgeFeedback;
import com.abc.icbtc.repository.AskRecordRepository;
import com.abc.icbtc.repository.KnowledgeFeedbackRepository;
import com.abc.icbtc.web.dto.FeedbackRequest;
import com.abc.icbtc.web.dto.FeedbackResponse;
import java.util.NoSuchElementException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Stores and lists feedback on Knowledge Assistant answers (B2/M3). */
@Service
public class KnowledgeFeedbackService {

    private final AskRecordRepository askRecords;
    private final KnowledgeFeedbackRepository feedback;

    public KnowledgeFeedbackService(AskRecordRepository askRecords,
                                    KnowledgeFeedbackRepository feedback) {
        this.askRecords = askRecords;
        this.feedback = feedback;
    }

    @Transactional
    public FeedbackResponse submit(FeedbackRequest request, String givenBy) {
        AskRecord askRecord = askRecords.findById(request.askId())
                .orElseThrow(() -> new NoSuchElementException(
                        "Ask record not found: " + request.askId()));
        KnowledgeFeedback saved = feedback.save(new KnowledgeFeedback(
                askRecord, request.helpful(), request.comment(), givenBy));
        return toResponse(saved);
    }

    public Page<FeedbackResponse> list(Pageable pageable) {
        return feedback.findAll(pageable).map(this::toResponse);
    }

    private FeedbackResponse toResponse(KnowledgeFeedback f) {
        return new FeedbackResponse(f.getId(), f.getAskRecord().getId(), f.isHelpful(),
                f.getComment(), f.getGivenBy(), f.getGivenAt());
    }
}

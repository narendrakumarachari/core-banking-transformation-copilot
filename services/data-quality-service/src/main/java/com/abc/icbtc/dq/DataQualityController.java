package com.abc.icbtc.dq;

import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/data-quality")
public class DataQualityController {

    private final DataQualityService service;

    public DataQualityController(DataQualityService service) {
        this.service = service;
    }

    /** Short summary (used by the copilot's data-quality step). */
    @GetMapping("/summary")
    public Map<String, Object> summary() {
        return service.summary();
    }

    /** Full profile: issues with counts and sample keys, plus per-column null rates. */
    @GetMapping("/profile")
    public Map<String, Object> profile() {
        return service.profile(false);
    }

    /** Re-profile and publish DQ_PROFILE_COMPLETED to Kafka. */
    @PostMapping("/profile")
    public Map<String, Object> reprofile() {
        return service.profile(true);
    }

    @PostMapping("/dry-run")
    public Map<String, Object> dryRun() {
        return service.dryRun();
    }

    @PostMapping("/dual-run")
    public Map<String, Object> dualRun(@RequestParam(defaultValue = "31") int days) {
        return service.dualRun(Math.max(1, Math.min(days, 366)));
    }

    @GetMapping("/lineage")
    public List<Map<String, String>> lineage() {
        return service.lineage();
    }
}

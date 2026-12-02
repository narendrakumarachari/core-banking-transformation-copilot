package com.abc.icbtc.web;

import com.abc.icbtc.service.ValueMetricsService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Business-value KPIs measured from recorded activity (any signed-in role). */
@RestController
@RequestMapping("/api/v1/value")
public class ValueMetricsController {

    private final ValueMetricsService service;

    public ValueMetricsController(ValueMetricsService service) {
        this.service = service;
    }

    @GetMapping("/metrics")
    public List<ValueMetricsService.Kpi> metrics() {
        return service.measure();
    }
}

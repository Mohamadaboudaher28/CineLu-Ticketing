package edu.lu.cinelu.booking.controller;

import edu.lu.cinelu.booking.service.SystemObservabilityService;
import edu.lu.cinelu.booking.service.SystemObservabilityService.BenchmarkResult;
import edu.lu.cinelu.booking.service.SystemObservabilityService.MetricsSnapshot;
import edu.lu.cinelu.booking.service.SystemObservabilityService.SystemEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system")
public class SystemController {

    private final SystemObservabilityService observability;

    public SystemController(
            SystemObservabilityService observability
    ) {
        this.observability = observability;
    }

    @GetMapping("/metrics")
    public MetricsSnapshot getMetrics() {
        return observability.getMetrics();
    }

    @GetMapping("/events")
    public List<SystemEvent> getEvents(
            @RequestParam(defaultValue = "100")
            int limit
    ) {
        return observability.getEvents(limit);
    }

    @PostMapping("/benchmark")
    public BenchmarkResult runBenchmark(
            @RequestParam(defaultValue = "100000")
            int workItems
    ) {
        return observability.runBenchmark(
                workItems
        );
    }
}
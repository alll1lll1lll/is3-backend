package ru.itmo.is2.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ru.itmo.is2.cache.L2CacheStatisticsService;
import ru.itmo.is2.dto.cache.L2CacheLoggingRequest;
import ru.itmo.is2.dto.cache.L2CacheStatsDto;

@RestController
@RequestMapping("/api/cache")
@RequiredArgsConstructor
public class CacheController {
    private final L2CacheStatisticsService statisticsService;

    @GetMapping("/stats")
    public L2CacheStatsDto stats() {
        return statisticsService.getSnapshot();
    }

    @PutMapping("/logging")
    public L2CacheStatsDto toggleLogging(@Valid @RequestBody L2CacheLoggingRequest request) {
        statisticsService.setLoggingEnabled(request.getEnabled());
        return statisticsService.getSnapshot();
    }

    @PostMapping("/clear")
    public L2CacheStatsDto clear() {
        statisticsService.clearAll();
        return statisticsService.getSnapshot();
    }
}

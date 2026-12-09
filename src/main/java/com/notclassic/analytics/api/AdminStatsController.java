package com.notclassic.analytics.api;

import com.notclassic.analytics.application.DashboardService;
import com.notclassic.analytics.application.DashboardService.Dashboard;
import com.notclassic.analytics.application.DashboardService.DayValue;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Tag(name = "Admin — Statistics")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@Validated
@RestController
@RequestMapping("/api/v1/admin/stats")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminStatsController {

    private final DashboardService dashboard;

    @Operation(summary = "Dashboard: KPIs vs previous period, daily series, rankings, stock alerts, recent creations")
    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(defaultValue = "30") @Min(1) @Max(365) int days) {
        return dashboard.dashboard(days);
    }

    @Operation(summary = "Daily paid revenue (XOF) between two dates")
    @GetMapping("/sales")
    public List<DayValue> sales(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 366) {
            throw ApiException.unprocessable("stats.invalid-range", "The range must be between 1 and 366 days.");
        }
        return dashboard.sales(from, to);
    }
}

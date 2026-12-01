package com.lyrashop.dashboard.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DashboardResponse(
        DashboardRevenueResponse revenue,
        DashboardOrderCountsResponse orders,
        List<DashboardBestSellerResponse> bestSellers,
        DashboardSummaryResponse summary,
        DashboardSummaryResponse previous,
        DashboardPeriodResponse period,
        List<DashboardDayResponse> series
) {
}

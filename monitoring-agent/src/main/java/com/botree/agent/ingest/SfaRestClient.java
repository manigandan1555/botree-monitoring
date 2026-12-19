package com.botree.agent.ingest;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/** Calls the external SFA REST service for order counts. */
@Slf4j
@Service
public class SfaRestClient {

    @Autowired private RestTemplate restTemplate;

    @Value("${sfa.base.url:}")
    private String sfaUrl;

    @SuppressWarnings("unchecked")
    public Map<String, Object> getDailyOrderCount(String date) {
        if (sfaUrl == null || sfaUrl.isBlank()) return Map.of();
        String url = sfaUrl + "/sfaOrderCount?date=" + date;
        try {
            return restTemplate.getForObject(url, Map.class);
        } catch (ResourceAccessException ex) {
            log.error("Failed to connect to SFA service: {}", ex.getMessage());
            return Map.of();
        } catch (Exception ex) {
            log.error("Unexpected error calling SFA service", ex);
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getMonthlyOrderCount(int month, int year) {
        if (sfaUrl == null || sfaUrl.isBlank()) return Map.of();
        String url = sfaUrl + "/sfaOrderCount/monthly?month=" + month + "&year=" + year;
        try {
            return restTemplate.getForObject(url, Map.class);
        } catch (Exception ex) {
            log.error("SFA monthly call failed", ex);
            return Map.of();
        }
    }
}

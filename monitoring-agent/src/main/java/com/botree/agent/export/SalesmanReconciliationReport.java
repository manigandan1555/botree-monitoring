package com.botree.agent.export;

import lombok.*;

@Data
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SalesmanReconciliationReport {
    private String salesmanCode;
    @Builder.Default private Integer distributorCount = 0;
    @Builder.Default private Integer sfaDistributorCount = 0;
    @Builder.Default private String distributorMatch = "MISMATCH";
    @Builder.Default private Integer beatCount = 0;
    @Builder.Default private Integer sfaBeatCount = 0;
    @Builder.Default private String beatAvailable = "No";
    @Builder.Default private String beatMatch = "MISMATCH";
    @Builder.Default private Integer todaysBeatCount = 0;
    @Builder.Default private Integer sfaTodaysBeatCount = 0;
    @Builder.Default private String todaysBeatAvailable = "No";
    @Builder.Default private String todaysBeatMatch = "MISMATCH";
    @Builder.Default private Integer customerCount = 0;
    @Builder.Default private Integer sfaCustomerCount = 0;
    @Builder.Default private String customerAvailable = "No";
    @Builder.Default private String customerMatch = "MISMATCH";
    @Builder.Default private Integer iStoreDashboardCount = 0;
    @Builder.Default private Integer sfaIStoreDashboardCount = 0;
    @Builder.Default private String iStoreDashboardAvailable = "No";
    @Builder.Default private String iStoreDashboardMatch = "MISMATCH";
    @Builder.Default private Integer iStoreCustomerCount = 0;
    @Builder.Default private Integer sfaIStoreCustomerCount = 0;
    @Builder.Default private String iStoreCustomerAvailable = "No";
    @Builder.Default private String iStoreCustomerMatch = "MISMATCH";
    @Builder.Default private Integer productCount = 0;
    @Builder.Default private Integer sfaProductCount = 0;
    @Builder.Default private String productAvailable = "No";
    @Builder.Default private String productMatch = "MISMATCH";
}

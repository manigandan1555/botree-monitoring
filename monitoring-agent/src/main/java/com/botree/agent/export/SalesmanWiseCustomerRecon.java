package com.botree.agent.export;

import lombok.*;

@Data
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SalesmanWiseCustomerRecon {
    private String cmpCode;
    private String distrCode;
    private String salesmanCode;
    private String routeCode;
    @Builder.Default private Integer customerCount = 0;
    @Builder.Default private Integer sfaCustomerCount = 0;
    @Builder.Default private String customerCountMatch = "MISMATCH";
}

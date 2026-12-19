package com.botree.agent.controller;

import com.botree.agent.monitor.common.DbHealthMonitor;
import com.botree.agent.monitor.common.PortHealthMonitor;
import com.botree.agent.monitor.dms.*;
import com.botree.agent.monitor.recon.*;
import com.botree.agent.monitor.rna.RnaFailedDbJobsMonitor;
import com.botree.agent.monitor.rna.RnaMonitor;
import com.botree.agent.monitor.sfa.SfaMonitor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Manual-trigger endpoints for every scheduled monitor. Useful for ops: force
 * an immediate run outside the cron window. Each endpoint delegates to the
 * monitor's own {@code probe()}, so the same module/datasource guards apply —
 * disabled modules or missing DBs still no-op silently.
 *
 * Secure this in prod behind a reverse-proxy ACL or add an auth filter; agent
 * endpoints are typically only reachable from inside the client network.
 */
@Slf4j
@RestController
@RequestMapping("/jobs")
@RequiredArgsConstructor
public class JobsController {

    private final SfaMonitor sfaMonitor;
    private final DmsMonitor dmsMonitor;
    private final RnaMonitor rnaMonitor;
    private final DbHealthMonitor dbHealthMonitor;
    private final PortHealthMonitor portHealthMonitor;

    private final DmsFailedDbJobsMonitor dmsFailedDbJobs;
    private final DmsRegionTertiaryOrdersMonitor dmsRegionTertiary;
    private final DmsRegionSecondaryOrdersMonitor dmsRegionSecondary;
    private final DmsProcessListMonitor dmsProcessList;
    private final RnaFailedDbJobsMonitor rnaFailedDbJobs;

    private final PdaOrderCountMonitor pdaOrderCount;
    private final OrderCountCompareMonitor orderCountCompare;
    private final SalesmanMasterCountMonitor salesmanMasterCount;
    private final SalesmanRouteCustomersMonitor salesmanRouteCustomers;
    private final SalesmanRouteCustomersMissingMonitor salesmanRouteCustomersMissing;

    // ---- base per-module ----
    @PostMapping("/sfa") public Map<String, String> runSfa() { sfaMonitor.probe(); return ok("sfa"); }
    @PostMapping("/dms") public Map<String, String> runDms() { dmsMonitor.probe(); return ok("dms"); }
    @PostMapping("/rna") public Map<String, String> runRna() { rnaMonitor.probe(); return ok("rna"); }
    @PostMapping("/db-health") public Map<String, String> runDbHealth()   { dbHealthMonitor.probe();  return ok("db-health"); }
    @PostMapping("/ports")     public Map<String, String> runPortHealth() { portHealthMonitor.probe(); return ok("ports"); }

    // ---- DMS ----
    @PostMapping("/dms/failed-jobs")       public Map<String, String> dmsFailedJobs()      { dmsFailedDbJobs.probe();      return ok("dms/failed-jobs"); }
    @PostMapping("/dms/region-tertiary")   public Map<String, String> dmsRegionTertiary()  { dmsRegionTertiary.probe();    return ok("dms/region-tertiary"); }
    @PostMapping("/dms/region-secondary")  public Map<String, String> dmsRegionSecondary() { dmsRegionSecondary.probe();   return ok("dms/region-secondary"); }
    @PostMapping("/dms/processlist")       public Map<String, String> dmsProcessList()     { dmsProcessList.probe();       return ok("dms/processlist"); }

    // ---- RNA ----
    @PostMapping("/rna/failed-jobs")       public Map<String, String> rnaFailedJobs()      { rnaFailedDbJobs.probe();      return ok("rna/failed-jobs"); }

    // ---- recon (cross-module) ----
    @PostMapping("/recon/pda-orders")                       public Map<String, String> reconPdaOrders()                    { pdaOrderCount.probe();                  return ok("recon/pda-orders"); }
    @PostMapping("/recon/order-compare")                    public Map<String, String> reconOrderCompare()                 { orderCountCompare.probe();              return ok("recon/order-compare"); }
    @PostMapping("/recon/salesman-master")                  public Map<String, String> reconSalesmanMaster()               { salesmanMasterCount.probe();            return ok("recon/salesman-master"); }
    @PostMapping("/recon/salesman-route-customers")         public Map<String, String> reconSalesmanRouteCustomers()       { salesmanRouteCustomers.probe();         return ok("recon/salesman-route-customers"); }
    @PostMapping("/recon/salesman-route-customers-missing") public Map<String, String> reconSalesmanRouteCustomersMissing(){ salesmanRouteCustomersMissing.probe();  return ok("recon/salesman-route-customers-missing"); }

    private Map<String, String> ok(String job) {
        log.info("manual trigger: {}", job);
        return Map.of("status", "triggered", "job", job);
    }
}

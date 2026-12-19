package com.botree.common;

/** Canonical alert category codes — shared by agent, admin, and webhooks. */
public final class AlertCategories {
    public static final String DB_SLOWNESS   = "DB_SLOWNESS";
    public static final String DB_LOCK       = "DB_LOCK";
    public static final String JOB_FAILURE   = "JOB_FAILURE";
    public static final String PROC_ERROR    = "PROC_ERROR";
    public static final String REPORT_ERROR  = "REPORT_ERROR";
    public static final String USAGE         = "USAGE";
    public static final String WEBHOOK       = "WEBHOOK";
    private AlertCategories() {}
}

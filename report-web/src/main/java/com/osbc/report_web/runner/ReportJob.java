package com.osbc.report_web.runner;

public class ReportJob {
    private final String reportType, schema, domain, username, apiKey, project, scan, scanCode;

    public ReportJob(String reportType, String schema, String domain,
                     String username, String apiKey, String project, String scan, String scanCode) {
        this.reportType = reportType;
        this.schema     = schema;
        this.domain     = domain;
        this.username   = username;
        this.apiKey     = apiKey;
        this.project    = project;
        this.scan       = scan;
        this.scanCode   = scanCode;
    }

    public String getReportType() { return reportType; }
    public String getSchema()     { return schema; }
    public String getDomain()     { return domain; }
    public String getUsername()   { return username; }
    public String getApiKey()     { return apiKey; }
    public String getProject()    { return project; }
    public String getScan()       { return scan; }
    public String getScanCode()   { return scanCode; }
}

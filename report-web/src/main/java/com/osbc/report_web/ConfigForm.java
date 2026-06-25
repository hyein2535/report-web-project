package com.osbc.report_web;

public class ConfigForm {

    private String domain     = "fossid.osbc.co.kr";
    private String schema     = "https";
    private String username   = "Hyein";
    private String apiKey;
    private String project;
    private String scan;        // 드롭다운에서 선택된 scan name (표시용)
    private String scanCode;    // 드롭다운에서 선택된 scan code (fossid_report_hyundai 전용)
    private String reportType = "fossid_notice_report";

    public String getDomain()   { return domain; }
    public void setDomain(String domain) { this.domain = domain; }

    public String getSchema()   { return schema; }
    public void setSchema(String schema) { this.schema = schema; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getApiKey()   { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getProject()  { return project; }
    public void setProject(String project) { this.project = project; }

    public String getScan()         { return scan; }
    public void setScan(String scan) { this.scan = scan; }

    public String getScanCode()             { return scanCode; }
    public void setScanCode(String scanCode) { this.scanCode = scanCode; }

    public String getReportType() { return reportType; }
    public void setReportType(String reportType) { this.reportType = reportType; }
}

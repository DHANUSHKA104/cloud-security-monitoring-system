package com.cloudsec.monitor.agent.dto;

public class PackageReportDto {

    private String packageName;
    private String cveProduct;
    private String installedVersion;
    private String architecture;

    public PackageReportDto() {
    }

    public PackageReportDto(String packageName, String cveProduct, String installedVersion) {
        this.packageName = packageName;
        this.cveProduct = cveProduct;
        this.installedVersion = installedVersion;
    }

    public String getArchitecture() {
        return architecture;
    }

    public void setArchitecture(String architecture) {
        this.architecture = architecture;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public String getCveProduct() {
        return cveProduct;
    }

    public void setCveProduct(String cveProduct) {
        this.cveProduct = cveProduct;
    }

    public String getInstalledVersion() {
        return installedVersion;
    }

    public void setInstalledVersion(String installedVersion) {
        this.installedVersion = installedVersion;
    }
}

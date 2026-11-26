package com.labasset.device;

/**
 * 一台设备的原始事实（S20）：由一次跨事实读查询取回，不做任何判定。
 *
 * <p>为什么单独有这一层：设备能不能借、现在显示什么，都是「借用 + 归还 + 报修 + 主数据启用状态」
 * 这几张表凑出来的结论，不是某张表上的一列。把原始量取出来、把规则放到 {@link DeviceAvailability} 里，
 * 列表 SQL 与单台判定就不会各写一套、各错一处。
 */
public class DeviceFacts {

    private Integer activeBorrows;
    private Integer pendingReturns;
    private Integer openReports;
    private Integer restrictFlag;
    private Integer labEnabled;
    private Integer modelEnabled;
    private Integer categoryEnabled;

    public Integer getActiveBorrows() {
        return activeBorrows;
    }

    public void setActiveBorrows(Integer activeBorrows) {
        this.activeBorrows = activeBorrows;
    }

    public Integer getPendingReturns() {
        return pendingReturns;
    }

    public void setPendingReturns(Integer pendingReturns) {
        this.pendingReturns = pendingReturns;
    }

    public Integer getOpenReports() {
        return openReports;
    }

    public void setOpenReports(Integer openReports) {
        this.openReports = openReports;
    }

    public Integer getRestrictFlag() {
        return restrictFlag;
    }

    public void setRestrictFlag(Integer restrictFlag) {
        this.restrictFlag = restrictFlag;
    }

    public Integer getLabEnabled() {
        return labEnabled;
    }

    public void setLabEnabled(Integer labEnabled) {
        this.labEnabled = labEnabled;
    }

    public Integer getModelEnabled() {
        return modelEnabled;
    }

    public void setModelEnabled(Integer modelEnabled) {
        this.modelEnabled = modelEnabled;
    }

    public Integer getCategoryEnabled() {
        return categoryEnabled;
    }

    public void setCategoryEnabled(Integer categoryEnabled) {
        this.categoryEnabled = categoryEnabled;
    }
}

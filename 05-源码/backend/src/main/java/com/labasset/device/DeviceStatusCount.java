package com.labasset.device;

/**
 * 六桶里某一桶的设备件数（S39）：`display_status` 与同桶设备数。
 */
public class DeviceStatusCount {

    private String displayStatus;
    private Long total;

    public String getDisplayStatus() { return displayStatus; }
    public void setDisplayStatus(String displayStatus) { this.displayStatus = displayStatus; }

    public Long getTotal() { return total; }
    public void setTotal(Long total) { this.total = total; }
}
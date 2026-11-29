package com.labasset.document.entity;

import java.time.LocalDateTime;


/**
 * 对应表 `device_apply_item`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class DeviceApplyItem {

    private Long id;
    private Long deviceApplyId;
    private Integer lineNo;
    private Long assetDeviceId;
    private String assetNoSnapshot;
    private String deviceNameSnapshot;
    private String modelNameSnapshot;
    private String categoryNameSnapshot;
    private String specificationSnapshot;
    private String remark;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getDeviceApplyId() {
        return deviceApplyId;
    }

    public void setDeviceApplyId(Long deviceApplyId) {
        this.deviceApplyId = deviceApplyId;
    }

    public Integer getLineNo() {
        return lineNo;
    }

    public void setLineNo(Integer lineNo) {
        this.lineNo = lineNo;
    }

    public Long getAssetDeviceId() {
        return assetDeviceId;
    }

    public void setAssetDeviceId(Long assetDeviceId) {
        this.assetDeviceId = assetDeviceId;
    }

    public String getAssetNoSnapshot() {
        return assetNoSnapshot;
    }

    public void setAssetNoSnapshot(String assetNoSnapshot) {
        this.assetNoSnapshot = assetNoSnapshot;
    }

    public String getDeviceNameSnapshot() {
        return deviceNameSnapshot;
    }

    public void setDeviceNameSnapshot(String deviceNameSnapshot) {
        this.deviceNameSnapshot = deviceNameSnapshot;
    }

    public String getModelNameSnapshot() {
        return modelNameSnapshot;
    }

    public void setModelNameSnapshot(String modelNameSnapshot) {
        this.modelNameSnapshot = modelNameSnapshot;
    }

    public String getCategoryNameSnapshot() {
        return categoryNameSnapshot;
    }

    public void setCategoryNameSnapshot(String categoryNameSnapshot) {
        this.categoryNameSnapshot = categoryNameSnapshot;
    }

    public String getSpecificationSnapshot() {
        return specificationSnapshot;
    }

    public void setSpecificationSnapshot(String specificationSnapshot) {
        this.specificationSnapshot = specificationSnapshot;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

}

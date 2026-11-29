package com.labasset.consume;

import java.time.LocalDateTime;

/**
 * 耗材申请读模型的扁平行（一行 = 一张单 + 唯一一行明细）。
 *
 * <p>只做数据库投影容器，字段用 public 让 MyBatis 直接写；不参与对外契约。
 */
public class ConsumableApplyRow {

    public Long id;
    public String applyNo;
    public Long applicantId;
    public String applicantName;
    public Long labId;
    public String labName;
    public String purpose;
    public String status;
    public LocalDateTime submittedAt;
    public LocalDateTime createdAt;

    public Long itemId;
    public Long itemConsumableId;
    public String itemCode;
    public String itemName;
    public String itemSpecification;
    public String itemUnit;
    public Long itemCategoryId;
    public String itemCategoryName;
    public Integer appliedQuantity;
    public Integer approvedQuantity;

    public Long auditId;
    public String auditDecision;
    public String auditOpinion;
    public Long auditReviewerId;
    public String auditReviewerName;
    public LocalDateTime auditReviewedAt;

    public Long issueOrderId;
    public LocalDateTime issuedAt;

    public String executionStatus;
    public String progress;
}
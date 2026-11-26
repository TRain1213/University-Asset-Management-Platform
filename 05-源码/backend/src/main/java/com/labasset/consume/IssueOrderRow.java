package com.labasset.consume;

import java.time.LocalDateTime;

/** 发放单读模型扁平行（一单一行明细）。 */
public class IssueOrderRow {

    public Long id;
    public String orderNo;
    public Long applyId;
    public String applyNo;
    public Long labId;
    public String labName;
    public LocalDateTime issuedAt;
    public LocalDateTime createdAt;
    public String remark;

    public Long recipientId;
    public String recipientName;
    public Long issuerId;
    public String issuerName;

    public Long itemId;
    public Long applyItemId;
    public Long consumableId;
    public String consumableCode;
    public String consumableName;
    public String consumableSpecification;
    public String consumableUnit;
    public Long consumableCategoryId;
    public String consumableCategoryName;
    public Integer quantity;

    /** 页面必需（P21）：用途快照与发放前后的库存，来自源申请与 OUT 流水的同一次事实。 */
    public String purpose;
    public Long beforeStock;
    public Long afterStock;
}
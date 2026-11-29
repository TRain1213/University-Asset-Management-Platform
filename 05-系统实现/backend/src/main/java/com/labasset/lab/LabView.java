package com.labasset.lab;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.account.entity.SysLab;
import com.labasset.common.Times;

/**
 * 实验室对外投影（契约 `Lab`）。
 *
 * 责任人只给 ID，名字由前端用人员选项拼；lab_code 是稳定编码，改不了也复不了。
 *
 * <p>{@code @JsonInclude(ALWAYS)}：全局序列化配置是 non_null，会把 location/remark/responsibleUserId 这类
 * 「本来就允许为空」的键直接吞掉，前端拿到的是缺字段而不是 null。这里显式保留，契约里这些字段是可空而不是可缺。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record LabView(String id, String code, String name, String location, String remark,
                      String status, String createdAt, String updatedAt, String responsibleUserId) {

    public static LabView of(SysLab lab) {
        return new LabView(
                String.valueOf(lab.getId()),
                lab.getLabCode(),
                lab.getName(),
                lab.getLocation(),
                lab.getRemark(),
                lab.getEnabled() != null && lab.getEnabled() == 1 ? "ENABLED" : "DISABLED",
                Times.utc(lab.getCreatedAt()),
                Times.utc(lab.getUpdatedAt()),
                lab.getResponsibleUserId() == null ? null : String.valueOf(lab.getResponsibleUserId()));
    }
}

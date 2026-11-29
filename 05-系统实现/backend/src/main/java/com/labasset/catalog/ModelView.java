package com.labasset.catalog;

import com.labasset.common.Times;
import com.labasset.masterdata.entity.SysDeviceModel;

/** 型号对外投影（契约 `DeviceModel`）。设备类别用 ID，名字由前端用类别选项拼。 */
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
public record ModelView(String id, String deviceCategoryId, String name, String specification, String status,
                        String createdAt, String updatedAt, String code, String manufacturer) {

    public static ModelView of(SysDeviceModel model) {
        return new ModelView(
                String.valueOf(model.getId()),
                String.valueOf(model.getDeviceCategoryId()),
                model.getName(),
                model.getSpecification(),
                model.getEnabled() != null && model.getEnabled() == 1 ? "ENABLED" : "DISABLED",
                Times.utc(model.getCreatedAt()),
                Times.utc(model.getUpdatedAt()),
                model.getModelCode(),
                model.getManufacturer());
    }
}

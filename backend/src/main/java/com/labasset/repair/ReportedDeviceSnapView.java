package com.labasset.repair;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 报修单里的设备快照（契约 `ReportedDeviceSnapshot`）。
 *
 * <p>E11 实际只存 `device_name_snapshot`/`lab_name_snapshot`，所以这里**不**冒充
 * E08 的类别/型号快照——报修单只保证「哪台设备、在哪个实验室、什么时候报的」。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ReportedDeviceSnapView(String deviceId,
                                     String deviceName,
                                     String labId,
                                     String labName) {
}
package com.labasset.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改人员资料（契约 `UserUpdate`）：只换姓名与联系方式，角色/实验室走 assignment。 */
public record UserUpdateRequest(@NotBlank @Size(max = 64) String name, @Size(max = 128) String contact) {
}

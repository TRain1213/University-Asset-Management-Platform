package com.labasset.inbound;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 入库请求（InboundCreate）：头单 + 恰一行明细。
 *
 * <p>单号与入库时刻由服务器生成；数量只能正整数，单位不动（取品目当前单位并写进快照），
 * 不接受客户端指定 labId 或 unit。
 */
public record InboundCreateRequest(
        @NotBlank(message = "来源不能为空")
        @Size(max = 200, message = "来源最多 200 个字符")
        String source,

        @Size(max = 500, message = "备注最多 500 个字符")
        String remark,

        @NotEmpty(message = "至少一条入库明细")
        @Size(min = 1, max = 1, message = "本版入库单恰一行明细")
        List<@Valid InboundItemCreateRequest> items) {

    /** 本版恰一行：取第一条，服务层已由校验保证长度。 */
    public InboundItemCreateRequest singleItem() {
        return items.get(0);
    }

    /** 入库明细请求：consumableId + 正整数数量。 */
    public record InboundItemCreateRequest(
            @NotBlank(message = "耗材不能为空")
            @Pattern(regexp = "^[1-9][0-9]{0,18}$", message = "耗材ID必须是正整数ID")
            String consumableId,

            @NotNull(message = "数量不能为空")
            @Min(value = 1, message = "数量必须大于 0")
            @Max(value = 2147483647, message = "数量超出可登记范围")
            Long quantity) {
    }
}
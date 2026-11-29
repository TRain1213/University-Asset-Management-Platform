package com.labasset.consume;

import java.util.List;

/**
 * 发放单分页（契约 `IssueOrderPage` + P21 的 `quantitySum`）。
 *
 * <p>quantityTotal 只在筛选把范围收成一个品目时给出（同规格/同单位才可相加）；
 * 混合分组时为 null，页面据此不显示「合计」，避免把不同单位的数量加起来。
 */
public record IssueOrderPageView(List<IssueOrderView> items,
                                 long page,
                                 long size,
                                 long total,
                                 long totalPages,
                                 Long quantityTotal) {

    public static IssueOrderPageView of(List<IssueOrderView> items, long page, long size, long total,
                                        Long quantityTotal) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new IssueOrderPageView(items, page, size, total, pages, quantityTotal);
    }
}
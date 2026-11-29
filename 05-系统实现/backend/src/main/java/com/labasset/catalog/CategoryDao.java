package com.labasset.catalog;

import java.util.List;

/**
 * 设备类别与耗材类别共用的持久化形状。
 *
 * <p>两张表列结构完全一致，差别只在表名。各自的实现把实体映射成 {@link CategoryRow}，
 * 服务层于是只写一份业务规则——但接口仍然是两套，各自独立，不合并成一个「分类管理」入口。
 */
public interface CategoryDao {

    List<CategoryRow> search(String q, Integer enabled, int offset, int size);

    long count(String q, Integer enabled);

    CategoryRow findById(long id);

    CategoryRow lockById(long id);

    boolean codeExists(String code);

    boolean nameExists(String name);

    long insert(String code, String name, String remark, long createdBy);

    void update(long id, String name, String remark);

    void setEnabled(long id, int enabled);

    void delete(long id);
}

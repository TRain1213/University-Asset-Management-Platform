package com.labasset.catalog;

import com.labasset.masterdata.entity.SysDeviceCategory;
import com.labasset.masterdata.mapper.SysDeviceCategoryMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/** 设备类别（E03）的实现。 */
@Component
public class DeviceCategoryDao implements CategoryDao {

    private final SysDeviceCategoryMapper mapper;

    public DeviceCategoryDao(SysDeviceCategoryMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<CategoryRow> search(String q, Integer enabled, int offset, int size) {
        return mapper.search(q, enabled, offset, size).stream().map(DeviceCategoryDao::row).toList();
    }

    @Override
    public long count(String q, Integer enabled) {
        return mapper.countSearch(q, enabled);
    }

    @Override
    public CategoryRow findById(long id) {
        return row(mapper.selectById(id));
    }

    @Override
    public CategoryRow lockById(long id) {
        return row(mapper.selectByIdForUpdate(id));
    }

    @Override
    public boolean codeExists(String code) {
        return mapper.countByCode(code) > 0;
    }

    @Override
    public boolean nameExists(String name) {
        return mapper.selectByName(name) != null;
    }

    @Override
    public long insert(String code, String name, String remark, long createdBy) {
        SysDeviceCategory entity = new SysDeviceCategory();
        entity.setCategoryCode(code);
        entity.setName(name);
        entity.setRemark(remark);
        entity.setEnabled(1);
        entity.setCreatedBy(createdBy);
        mapper.insert(entity);
        return entity.getId();
    }

    @Override
    public void update(long id, String name, String remark) {
        mapper.updateFields(id, name, remark);
    }

    @Override
    public void setEnabled(long id, int enabled) {
        mapper.updateEnabled(id, enabled);
    }

    @Override
    public void delete(long id) {
        mapper.deleteById(id);
    }

    private static CategoryRow row(SysDeviceCategory entity) {
        if (entity == null) {
            return null;
        }
        return new CategoryRow(entity.getId(), entity.getCategoryCode(), entity.getName(),
                entity.getEnabled() == null ? 1 : entity.getEnabled(), entity.getRemark(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }
}

package com.labasset.catalog;

import com.labasset.common.BusinessException;
import com.labasset.masterdata.mapper.AssetDeviceMapper;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.masterdata.entity.SysDeviceCategory;
import com.labasset.masterdata.entity.SysDeviceModel;
import com.labasset.masterdata.mapper.SysDeviceCategoryMapper;
import com.labasset.masterdata.mapper.SysDeviceModelMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 设备型号维护（S16）。型号必须挂在启用中的设备类别下；被设备引用的型号禁删。
 */
@Service
public class ModelService {

    private static final int MAX_SIZE = 100;

    private final SysDeviceModelMapper modelMapper;
    private final SysDeviceCategoryMapper categoryMapper;
    private final AssetDeviceMapper deviceMapper;

    public ModelService(SysDeviceModelMapper modelMapper, SysDeviceCategoryMapper categoryMapper,
                        AssetDeviceMapper deviceMapper) {
        this.modelMapper = modelMapper;
        this.categoryMapper = categoryMapper;
        this.deviceMapper = deviceMapper;
    }

    @Transactional(readOnly = true)
    public ModelPageView list(String q, String categoryId, String status, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        Integer enabled = parseStatus(status);
        Long category = parseId(categoryId);
        String keyword = blankToNull(q);
        long total = modelMapper.countSearch(keyword, category, enabled);
        List<ModelView> items = modelMapper.search(keyword, category, enabled, (p - 1) * s, s).stream()
                .map(ModelView::of).toList();
        return ModelPageView.of(items, p, s, total);
    }

    @Transactional(readOnly = true)
    public ModelOptionPageView options(String q, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        String keyword = blankToNull(q);
        long total = modelMapper.countOptions(keyword);
        List<ModelOptionView> items = modelMapper.selectOptions(keyword, (p - 1) * s, s).stream()
                .map(m -> new ModelOptionView(String.valueOf(m.getId()), m.getName(),
                        String.valueOf(m.getDeviceCategoryId())))
                .toList();
        return ModelOptionPageView.of(items, p, s, total);
    }

    @Transactional(readOnly = true)
    public ModelView get(long id) {
        return ModelView.of(require(id));
    }

    @Transactional
    public ModelView create(ModelCreateRequest body, long actorId) {
        String code = body.code().trim();
        long categoryId = requireEnabledCategory(body.deviceCategoryId());
        if (modelMapper.countByCode(code) > 0) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "型号编码已存在");
        }
        SysDeviceModel model = new SysDeviceModel();
        model.setModelCode(code);
        model.setName(body.name().trim());
        model.setDeviceCategoryId(categoryId);
        model.setSpecification(blankToNull(body.specification()));
        model.setManufacturer(blankToNull(body.manufacturer()));
        model.setEnabled(1);
        model.setCreatedBy(actorId);
        try {
            modelMapper.insert(model);
        } catch (DataIntegrityViolationException duplicated) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "型号编码已存在");
        }
        return ModelView.of(require(model.getId()));
    }

    @Transactional
    public ModelView update(long id, ModelWriteRequest body) {
        SysDeviceModel existing = require(id);
        long categoryId = requireEnabledCategory(body.deviceCategoryId());
        modelMapper.updateFields(id, categoryId, body.name().trim(),
                blankToNull(body.manufacturer()), blankToNull(body.specification()));
        return ModelView.of(require(existing.getId()));
    }

    @Transactional
    public ModelView setStatus(long id, String status) {
        SysDeviceModel locked = modelMapper.selectByIdForUpdate(id);
        if (locked == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "型号不存在");
        }
        int target = "ENABLED".equals(status) ? 1 : 0;
        if (locked.getEnabled() == null || locked.getEnabled() != target) {
            modelMapper.updateEnabled(id, target);
        }
        return ModelView.of(require(id));
    }

    @Transactional
    public void delete(long id) {
        require(id);
        int devices = deviceMapper.countByModel(id);
        if (devices > 0) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS,
                    "该型号已被 " + devices + " 台设备引用，不能删除，请改用停用");
        }
        try {
            modelMapper.deleteById(id);
        } catch (DataIntegrityViolationException referenced) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS, "型号已被设备引用，不能删除，请改用停用");
        }
    }

    private SysDeviceModel require(long id) {
        SysDeviceModel model = modelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "型号不存在");
        }
        return model;
    }

    /** 型号的类别必须存在且启用：停用的类别不能再被挂新型号。 */
    private long requireEnabledCategory(String raw) {
        long categoryId;
        try {
            categoryId = Long.parseLong(raw.trim());
        } catch (NumberFormatException bad) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "ID 必须是十进制数字");
        }
        SysDeviceCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "设备类别不存在");
        }
        if (category.getEnabled() == null || category.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "设备类别已停用，不能挂型号");
        }
        return categoryId;
    }

    private static Long parseId(String raw) {
        return Ids.optionalDigitId(raw);
    }

    private static Integer parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if ("ENABLED".equals(raw)) {
            return 1;
        }
        if ("DISABLED".equals(raw)) {
            return 0;
        }
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只能是 ENABLED 或 DISABLED");
    }

    private static String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

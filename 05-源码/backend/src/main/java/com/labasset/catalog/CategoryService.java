package com.labasset.catalog;

import com.labasset.common.BusinessException;
import com.labasset.masterdata.mapper.ConsumableMapper;
import com.labasset.masterdata.mapper.SysDeviceModelMapper;
import com.labasset.common.ErrorCode;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 分类维护（S16）：设备类别与耗材类别共用一套规则，但对外是两组端点、两个页面。
 *
 * <p>规则：编码与名称都唯一（库里有唯一键），编码创建后不可改；被引用项禁删（外键 RESTRICT → 409）；
 * 停用只影响新选用的下拉，不动历史单据。
 */
@Service
public class CategoryService {

    private static final int MAX_SIZE = 100;

    /** 两个分类族。服务层靠它选 DAO，不改调用的形状。 */
    public enum Kind {
        DEVICE("设备类别"),
        CONSUMABLE("耗材类别");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final DeviceCategoryDao deviceDao;
    private final ConsumableCategoryDao consumableDao;
    private final SysDeviceModelMapper modelMapper;
    private final ConsumableMapper consumableMapper;

    public CategoryService(DeviceCategoryDao deviceDao, ConsumableCategoryDao consumableDao,
                           SysDeviceModelMapper modelMapper, ConsumableMapper consumableMapper) {
        this.deviceDao = deviceDao;
        this.consumableDao = consumableDao;
        this.modelMapper = modelMapper;
        this.consumableMapper = consumableMapper;
    }

    @Transactional(readOnly = true)
    public CategoryPageView list(Kind kind, String q, String status, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        CategoryDao dao = dao(kind);
        Integer enabled = parseStatus(status);
        String keyword = blankToNull(q);
        long total = dao.count(keyword, enabled);
        List<CategoryView> items = dao.search(keyword, enabled, (p - 1) * s, s).stream()
                .map(CategoryView::of).toList();
        return CategoryPageView.of(items, p, s, total);
    }

    @Transactional(readOnly = true)
    public CategoryOptionPageView options(Kind kind, String q, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        CategoryDao dao = dao(kind);
        String keyword = blankToNull(q);
        long total = dao.count(keyword, 1);
        List<CategoryOptionView> items = dao.search(keyword, 1, (p - 1) * s, s).stream()
                .map(row -> new CategoryOptionView(String.valueOf(row.id()), row.name())).toList();
        return CategoryOptionPageView.of(items, p, s, total);
    }

    @Transactional(readOnly = true)
    public CategoryView get(Kind kind, long id) {
        return CategoryView.of(require(kind, id));
    }

    @Transactional
    public CategoryView create(Kind kind, CategoryCreateRequest body, long actorId) {
        CategoryDao dao = dao(kind);
        String code = body.code().trim();
        String name = body.name().trim();
        if (dao.codeExists(code)) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, kind.label() + "编码已存在");
        }
        if (dao.nameExists(name)) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, kind.label() + "名称已存在");
        }
        long id;
        try {
            id = dao.insert(code, name, blankToNull(body.remark()), actorId);
        } catch (DataIntegrityViolationException duplicated) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, kind.label() + "编码或名称已存在");
        }
        return CategoryView.of(require(kind, id));
    }

    @Transactional
    public CategoryView update(Kind kind, long id, CategoryWriteRequest body) {
        CategoryDao dao = dao(kind);
        require(kind, id);
        String name = body.name().trim();
        if (dao.nameExists(name) && !name.equalsIgnoreCase(require(kind, id).name())) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, kind.label() + "名称已存在");
        }
        dao.update(id, name, blankToNull(body.remark()));
        return CategoryView.of(require(kind, id));
    }

    @Transactional
    public CategoryView setStatus(Kind kind, long id, String status) {
        CategoryDao dao = dao(kind);
        CategoryRow locked = dao.lockById(id);
        if (locked == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, kind.label() + "不存在");
        }
        int target = "ENABLED".equals(status) ? 1 : 0;
        if (locked.enabled() != target) {
            dao.setEnabled(id, target);
        }
        return CategoryView.of(require(kind, id));
    }

    @Transactional
    public void delete(Kind kind, long id) {
        require(kind, id);
        // 先把引用数量算出来：只说「已被引用」和「还有 3 个型号」对使用者是两种体验
        int refs = countReferences(kind, id);
        if (refs > 0) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS,
                    kind.label() + "下还有 " + refs + " 项引用，不能删除，请改用停用");
        }
        try {
            dao(kind).delete(id);
        } catch (DataIntegrityViolationException referenced) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS, kind.label() + "已被引用，不能删除，请改用停用");
        }
    }

    /** 设备类别数型号，耗材类别数品目——两张表各自的「下级」。 */
    private int countReferences(Kind kind, long id) {
        return kind == Kind.DEVICE ? modelMapper.countByCategory(id) : consumableMapper.countByCategory(id);
    }

    private CategoryDao dao(Kind kind) {
        return kind == Kind.DEVICE ? deviceDao : consumableDao;
    }

    private CategoryRow require(Kind kind, long id) {
        CategoryRow row = dao(kind).findById(id);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, kind.label() + "不存在");
        }
        return row;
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

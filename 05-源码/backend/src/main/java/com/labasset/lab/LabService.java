package com.labasset.lab;

import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 实验室维护与启停（S15）。
 *
 * <p>两件事必须一起看：
 * <ol>
 *   <li><b>范围</b>：资产管理员只能看/改自己那一个实验室，系统管理员全量；范围外一律 404，不泄露存在性。</li>
 *   <li><b>锁序</b>：停用与新业务抢的是<b>同一条 {@code sys_lab} 行</b>。业务侧在事务开头调用
 *       {@link #lockEnabledForNewBusiness(long)} 先锁行再看 {@code enabled}；停用侧 {@link #setStatus} 也锁这一行。
 *       两条路径因此天然串行：要么业务先拿到锁并看到启用（业务成立），要么停用先提交让业务看到停用（业务被拒）。</li>
 * </ol>
 */
@Service
public class LabService {

    private static final int MAX_SIZE = 100;

    private final SysLabMapper labMapper;
    private final SysUserMapper userMapper;

    public LabService(SysLabMapper labMapper, SysUserMapper userMapper) {
        this.labMapper = labMapper;
        this.userMapper = userMapper;
    }

    @Transactional(readOnly = true)
    public LabPageView list(AccessScope scope, String q, String status, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        Integer enabled = parseStatus(status);
        String keyword = blankToNull(q);
        Long onlyLab = scope.labFilter();
        long total = labMapper.countSearch(keyword, enabled, onlyLab);
        List<SysLab> rows = labMapper.search(keyword, enabled, onlyLab, (p - 1) * s, s);
        List<LabView> items = rows.stream().map(LabView::of).toList();
        return LabPageView.of(items, p, s, total);
    }

    /** 有效实验室选项：资产管理员只看自己那一个，使用人员与系统管理员看全部启用中的。 */
    @Transactional(readOnly = true)
    public LabOptionPageView options(AccessScope scope, String q, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);
        String keyword = blankToNull(q);
        Long onlyLab = scope.isAssetAdmin() ? scope.labId() : null;
        long total = labMapper.countSearch(keyword, 1, onlyLab);
        List<SysLab> rows = labMapper.search(keyword, 1, onlyLab, (p - 1) * s, s);
        List<LabOptionView> items = rows.stream()
                .map(l -> new LabOptionView(String.valueOf(l.getId()), l.getLabCode(), l.getName()))
                .toList();
        return LabOptionPageView.of(items, p, s, total);
    }

    @Transactional(readOnly = true)
    public LabView get(AccessScope scope, long labId) {
        SysLab lab = requireVisible(scope, labId);
        return LabView.of(lab);
    }

    @Transactional
    public LabView create(LabCreateRequest body) {
        String code = body.code().trim();
        if (labMapper.countByCode(code) > 0) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "实验室编码已存在");
        }
        SysLab lab = new SysLab();
        lab.setLabCode(code);
        lab.setName(body.name().trim());
        lab.setLocation(blankToNull(body.location()));
        lab.setRemark(blankToNull(body.remark()));
        lab.setResponsibleUserId(requireResponsible(body.responsibleUserId()));
        lab.setEnabled(1);
        try {
            labMapper.insert(lab);
        } catch (DataIntegrityViolationException duplicated) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "实验室编码已存在");
        }
        return LabView.of(requireExisting(lab.getId()));
    }

    @Transactional
    public LabView update(long labId, LabUpdateRequest body) {
        requireExisting(labId);
        labMapper.updateFields(labId, body.name().trim(), blankToNull(body.location()),
                blankToNull(body.remark()), requireResponsible(body.responsibleUserId()));
        return LabView.of(requireExisting(labId));
    }

    /**
     * 启停。与业务侧共用同一行锁，所以「停用」不会插到某个正在开的单子中间。
     * 目标状态与当前一致时按成功返回，不写 updated_at。
     */
    @Transactional
    public LabView setStatus(long labId, String status) {
        SysLab locked = labMapper.selectByIdForUpdate(labId);
        if (locked == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        int target = "ENABLED".equals(status) ? 1 : 0;
        if (locked.getEnabled() == null || locked.getEnabled() != target) {
            labMapper.updateEnabled(labId, target);
        }
        return LabView.of(requireExisting(labId));
    }

    @Transactional
    public void delete(long labId) {
        requireExisting(labId);
        try {
            labMapper.deleteById(labId);
        } catch (DataIntegrityViolationException referenced) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS, "该实验室已被业务引用，不能删除，请改用停用");
        }
    }

    /**
     * 新业务入口：锁实验室行并确认仍启用（S15 立的锁序，S18 起的申请/借出/入库/发放都从这里进）。
     *
     * <p>必须在调用方事务内执行（{@code REQUIRED}），这样锁会一直持到业务提交——
     * 业务提交前停用方拿不到锁，业务提交后停用才生效，历史单据不受影响。
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public SysLab lockEnabledForNewBusiness(long labId) {
        SysLab locked = labMapper.selectByIdForUpdate(labId);
        if (locked == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "实验室不存在");
        }
        if (locked.getEnabled() == null || locked.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "实验室已停用，不能发起新业务");
        }
        return locked;
    }

    private SysLab requireExisting(long labId) {
        SysLab lab = labMapper.selectById(labId);
        if (lab == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        return lab;
    }

    private SysLab requireVisible(AccessScope scope, long labId) {
        SysLab lab = requireExisting(labId);
        if (!scope.canSeeLab(labId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "实验室不存在");
        }
        return lab;
    }

    private Long requireResponsible(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        long id;
        try {
            id = Long.parseLong(raw.trim());
        } catch (NumberFormatException bad) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "ID 必须是十进制数字");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "责任人不存在");
        }
        return id;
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

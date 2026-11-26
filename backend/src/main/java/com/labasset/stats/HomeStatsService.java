package com.labasset.stats;

import com.labasset.auth.AccessScope;
import com.labasset.common.Times;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 首页汇总（S40 / API-089）。
 *
 * <p>四种角色的范围说清楚，就没人会拿首页的数字当另一个口径的总量：
 * <ul>
 *   <li>USER：设备数是「启用实验室里的设备目录」，待审数是**本人**的；</li>
 *   <li>ASSET_ADMIN：设备数、预警数、待审数都限定在本 lab；</li>
 *   <li>SYSTEM_ADMIN：全量。</li>
 * </ul>
 * 预警按品目<strong>条数</strong>报，不折算数量——不同单位不能相加。
 */
@Service
public class HomeStatsService {

    private final StatsMapper statsMapper;

    public HomeStatsService(StatsMapper statsMapper) {
        this.statsMapper = statsMapper;
    }

    public HomeStatsView home(AccessScope scope) {
        String scopeLabel;
        Long scopeLabId = null;
        boolean userVisibleOnly = false;
        Long applicantId = null;

        if (scope.isSystemAdmin()) {
            scopeLabel = "ALL";
        } else if (scope.isAssetAdmin()) {
            scopeLabel = "LAB";
            scopeLabId = scope.labId();
        } else {
            scopeLabel = "PUBLIC_AND_OWN";
            userVisibleOnly = true;
            applicantId = scope.userId();
        }

        long deviceCount = statsMapper.countDevices(scopeLabId, userVisibleOnly);
        long warningCount = statsMapper.countWarningConsumables(scopeLabId, userVisibleOnly);
        long pendingDevice = statsMapper.countPendingDeviceApplications(applicantId, scopeLabId);
        long pendingConsumable = statsMapper.countPendingConsumableApplications(applicantId, scopeLabId);

        return new HomeStatsView(Times.utc(LocalDateTime.now(ZoneOffset.UTC)),
                deviceCount, warningCount, pendingDevice, pendingConsumable, scopeLabel);
    }
}
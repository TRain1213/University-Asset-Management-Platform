package com.labasset.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;
import java.util.function.ToLongFunction;
import org.springframework.dao.DuplicateKeyException;

/**
 * 业务单号生成与冲突重试工具：统一 {@code 前缀-yyyyMMdd-0001} 格式的单号生成与唯一键重试逻辑。
 */
public final class DocumentNos {

    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private DocumentNos() {
    }

    public static void insertWithDailyNo(
            String tag,
            LocalDateTime at,
            int maxAttempts,
            ToLongFunction<String> countByPrefix,
            Consumer<String> assignNo,
            Runnable insertAction,
            Runnable resetOnRetry,
            String conflictMessage) {
        String prefix = tag + "-" + DAY.format(at) + "-";
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            long seq = countByPrefix.applyAsLong(prefix) + 1 + attempt;
            assignNo.accept(prefix + String.format("%04d", seq));
            try {
                insertAction.run();
                return;
            } catch (DuplicateKeyException e) {
                if (resetOnRetry != null) {
                    resetOnRetry.run();
                }
            }
        }
        throw new BusinessException(ErrorCode.STATE_CONFLICT, conflictMessage);
    }
}

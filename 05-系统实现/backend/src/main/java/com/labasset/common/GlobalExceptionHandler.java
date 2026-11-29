package com.labasset.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 全局异常处理：所有失败都收敛成 ErrorEnvelope，禁止把堆栈、SQL、类名或内部配置写给客户端。
 * 细节只进服务端日志，且带 requestId。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorEnvelope> onBusiness(BusinessException ex, HttpServletRequest request) {
        return build(ex.code(), ex.getMessage(), null, request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorEnvelope> onBeanValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ErrorField> fields = new ArrayList<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fields.add(new ErrorField(fe.getField(), reasonOf(fe)));
        }
        return build(ErrorCode.VALIDATION_FAILED, messageOf(fields), fields, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorEnvelope> onUnreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
        // 契约把「未知字段」归在 VALIDATION_FAILED（additionalProperties:false 的后果），
        // 报文本身坏掉（JSON 语法错、类型对不上）仍是 BAD_REQUEST。两者都在这一层，靠 cause 区分。
        Throwable cause = ex.getCause();
        while (cause != null && !(cause instanceof UnrecognizedPropertyException)) {
            cause = cause.getCause();
        }
        if (cause instanceof UnrecognizedPropertyException unknown) {
            // 契约把 UNKNOWN_FIELD 定为字段级原因：这里连字段名一起带出去，前端能指着那个键提示。
            return build(ErrorCode.VALIDATION_FAILED, "存在未知字段：" + unknown.getPropertyName(),
                    List.of(new ErrorField(unknown.getPropertyName(), ErrorField.UNKNOWN_FIELD)), request);
        }
        return build(ErrorCode.BAD_REQUEST, "请求体无法解析", null, request);
    }

    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMediaTypeNotSupportedException.class,
            HttpRequestMethodNotSupportedException.class
    })
    public ResponseEntity<ErrorEnvelope> onBadRequest(Exception ex, HttpServletRequest request) {
        return build(ErrorCode.BAD_REQUEST, "请求无法处理", null, request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorEnvelope> onNoResource(NoResourceFoundException ex, HttpServletRequest request) {
        return build(ErrorCode.NOT_FOUND, "资源不存在", null, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorEnvelope> onUnexpected(Exception ex, HttpServletRequest request) {
        String requestId = requestId(request);
        log.error("未处理异常 requestId={} path={} type={}", requestId, request.getRequestURI(), ex.getClass().getName(), ex);
        return build(ErrorCode.INTERNAL_ERROR, "服务内部错误", null, request);
    }

    private ResponseEntity<ErrorEnvelope> build(ErrorCode code, String message, List<ErrorField> fields, HttpServletRequest request) {
        String requestId = requestId(request);
        ErrorEnvelope body = ErrorEnvelope.of(code, requestId, ErrorData.of(message, fields == null || fields.isEmpty() ? null : fields));
        return ResponseEntity.status(code.httpStatus())
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    private String requestId(HttpServletRequest request) {
        Object v = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return v == null ? "unknown" : v.toString();
    }

    /** 把 Bean Validation 的约束注解折算成契约里的 reason 枚举，不把注解名或消息模板透给客户端。 */
    private String reasonOf(FieldError fe) {
        String code = fe.getCode() == null ? "" : fe.getCode();
        return switch (code) {
            case "NotNull", "NotBlank", "NotEmpty" -> ErrorField.REQUIRED;
            case "Size", "Min", "Max", "Positive", "PositiveOrZero", "DecimalMin", "DecimalMax", "Digits" -> ErrorField.RANGE;
            case "Pattern", "Email" -> ErrorField.FORMAT;
            default -> ErrorField.FORMAT;
        };
    }

    /** 字段名到中文名的对照。只用于拼给人看的 message，字段本身的键名照契约原样输出。 */
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("assetNo", "资产编号"),
            Map.entry("name", "名称"),
            Map.entry("deviceModelId", "设备型号"),
            Map.entry("storageLocation", "保管位置"),
            Map.entry("remark", "备注"),
            Map.entry("acquiredAt", "购置日期"),
            Map.entry("serialNo", "序列号"),
            Map.entry("username", "账号"),
            Map.entry("password", "密码"),
            Map.entry("currentPassword", "当前密码"),
            Map.entry("newPassword", "新密码"),
            Map.entry("code", "编码"),
            Map.entry("labId", "实验室"),
            Map.entry("deviceCategoryId", "设备类别"),
            Map.entry("role", "角色"),
            Map.entry("status", "状态"),
            Map.entry("displayName", "姓名"),
            Map.entry("contact", "联系方式"),
            Map.entry("specification", "规格"),
            Map.entry("unit", "计量单位"),
            Map.entry("warningThreshold", "预警阈值"),
            Map.entry("consumableCategoryId", "耗材类别"),
            Map.entry("consumableId", "耗材"),
            Map.entry("deviceIds", "设备清单"),
            Map.entry("purpose", "用途"),
            Map.entry("expectedReturnAt", "预计归还时间"),
            Map.entry("deviceId", "设备"),
            Map.entry("faultDescription", "故障描述"),
            Map.entry("borrowId", "借用记录"),
            Map.entry("conditionNote", "归还情况说明"),
            Map.entry("repairerName", "维修人"),
            Map.entry("result", "维修结果"),
            Map.entry("resultDescription", "结果说明"),
            Map.entry("cost", "费用"),
            Map.entry("opinion", "审核意见"),
            Map.entry("decision", "审核结论"),
            Map.entry("q", "搜索词"),
            Map.entry("categoryId", "类别"),
            Map.entry("location", "位置"),
            Map.entry("responsibleUserId", "责任人"),
            Map.entry("manufacturer", "生产厂商"),
            Map.entry("modelCode", "型号编码"),            Map.entry("page", "页码"),
            Map.entry("size", "每页条数"));

    /**
     * 把字段原因拼成一句中文提示（契约 message 上限 300 字）。
     * 结构固定为「字段中文名 + 怎么不对」，最多列六个字段，多了说「等」，不在 message 里透注解名或内部类名。
     */
    private String messageOf(List<ErrorField> fields) {
        StringBuilder sb = new StringBuilder("字段校验未通过：");
        int shown = 0;
        for (ErrorField field : fields) {
            if (shown >= 6) {
                sb.append(" 等");
                break;
            }
            if (shown > 0) {
                sb.append("；");
            }
            sb.append(labelOf(field.field())).append(reasonText(field.reason()));
            shown++;
        }
        String message = sb.toString();
        return message.length() <= 300 ? message : message.substring(0, 297) + "...";
    }

    private String labelOf(String field) {
        if (field == null || field.isBlank()) {
            return "字段";
        }
        return LABELS.getOrDefault(field, field);
    }

    private String reasonText(String reason) {
        return switch (reason == null ? "" : reason) {
            case ErrorField.REQUIRED -> "必填";
            case ErrorField.RANGE -> "长度或范围不符";
            case ErrorField.FORMAT -> "格式不符";
            case ErrorField.TYPE -> "类型不符";
            case ErrorField.UNKNOWN_FIELD -> "不在允许的字段内";
            case ErrorField.INVALID_COMBINATION -> "组合不合法";
            default -> "不合法";
        };
    }
}
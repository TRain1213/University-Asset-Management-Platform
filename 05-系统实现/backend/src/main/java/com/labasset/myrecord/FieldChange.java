package com.labasset.myrecord;

/** 授权可见的变更项：只给白名单字段，不泄露原始 detail_json。 */
public record FieldChange(String field, String before, String after) {
}

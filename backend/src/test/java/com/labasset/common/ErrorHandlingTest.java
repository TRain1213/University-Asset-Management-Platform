package com.labasset.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 统一错误结构自检。
 *
 * 注意：400/422/500 的触发用例是**测试专用**控制器，只存在于 src/test，不进产物，
 * 也不对外暴露任何「演示故障接口」。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ErrorHandlingTest.SelfTestController.class)
class ErrorHandlingTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("请求体无法解析 → 400 BAD_REQUEST，统一结构且无堆栈")
    void badRequestBody() throws Exception {
        String body = mvc.perform(post("/__selftest/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists(RequestIdFilter.HEADER))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andExpect(jsonPath("$.data.message").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertNoLeak(body);
    }

    @Test
    @DisplayName("字段校验失败 → 422 VALIDATION_FAILED，只给字段和 reason")
    void beanValidation() throws Exception {
        String body = mvc.perform(post("/__selftest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.data.fields[0].field").value("name"))
                .andExpect(jsonPath("$.data.fields[0].reason").value("REQUIRED"))
                .andReturn().getResponse().getContentAsString();

        assertNoLeak(body);
    }

    @Test
    @DisplayName("未处理异常 → 500 INTERNAL_ERROR，异常类型与消息不外泄")
    void unexpectedException() throws Exception {
        String body = mvc.perform(get("/__selftest/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.data.message").value("服务内部错误"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("IllegalState", "内部细节", "Exception");
        assertNoLeak(body);
    }

    @Test
    @DisplayName("未知路径 → 404 NOT_FOUND，同样走统一结构")
    void unknownPath() throws Exception {
        // 用 /api/v1 之外的路径：S11 起 /api/v1/** 上的未登记接口由鉴权层按默认拒绝返回 403，
        // 那条口径由 S11AuthzLocalCheck.unmatchedPathIsDeniedByDefault 覆盖；这里只验「找不到处理器」的 404 封套。
        String body = mvc.perform(get("/not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.requestId").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertNoLeak(body);
    }

    @Test
    @DisplayName("调用方传入 X-Request-Id 时原样回写")
    void echoRequestId() throws Exception {
        mvc.perform(get("/__selftest/boom").header(RequestIdFilter.HEADER, "trace-abc-001"))
                .andExpect(header().string(RequestIdFilter.HEADER, "trace-abc-001"))
                .andExpect(jsonPath("$.requestId").value("trace-abc-001"));
    }

    private void assertNoLeak(String body) {
        assertThat(body)
                .doesNotContain("stackTrace", "\"trace\"", "at com.labasset", "at org.springframework",
                        "java.lang.", "SQLException", "jdbc:", "password", "Exception:");
    }

    /** 仅测试使用的触发端点：不进 main，也不出现在任何交付说明里。 */
    @RestController
    @RequestMapping("/__selftest")
    static class SelfTestController {

        @PostMapping("/parse")
        String parse(@RequestBody Sample body) {
            return "ok";
        }

        @PostMapping("/validate")
        String validate(@Valid @RequestBody Sample body) {
            return "ok";
        }

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("内部细节不应外泄");
        }
    }

    record Sample(@NotBlank String name) {
    }
}
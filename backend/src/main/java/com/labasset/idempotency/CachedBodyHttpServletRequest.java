package com.labasset.idempotency;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 把请求体读一次存起来，供幂等指纹复用。
 *
 * 只在 /api/v1/** 的写请求上包一层；超过 2 MB 直接拒绝（本系统的业务请求体都在几十 KB 以内）。
 */
public class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

    private static final int MAX_BODY = 2 * 1024 * 1024;

    private final byte[] body;

    public CachedBodyHttpServletRequest(HttpServletRequest request) throws IOException {
        super(request);
        byte[] raw = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (raw.length > MAX_BODY) {
            throw new IllegalArgumentException("请求体过大");
        }
        this.body = raw;
    }

    public byte[] getCachedBody() {
        return body;
    }

    @Override
    public ServletInputStream getInputStream() {
        ByteArrayInputStream buffer = new ByteArrayInputStream(body);
        return new ServletInputStream() {
            @Override
            public boolean isFinished() {
                return buffer.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener listener) {
                // 同步读取，无需回调
            }

            @Override
            public int read() {
                return buffer.read();
            }

            @Override
            public int read(byte[] b, int off, int len) {
                return buffer.read(b, off, len);
            }
        };
    }

    @Override
    public BufferedReader getReader() {
        return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
    }
}

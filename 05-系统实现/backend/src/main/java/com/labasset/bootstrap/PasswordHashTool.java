package com.labasset.bootstrap;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 口令哈希命令行工具（S09 产出）：从标准输入读一行口令，向标准输出打印哈希串。
 *
 * 刻意不接受命令行参数——参数会留在进程列表与 shell 历史里。
 * 用法：echo 口令 | java -cp target/classes com.labasset.bootstrap.PasswordHashTool
 */
public final class PasswordHashTool {

    private PasswordHashTool() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 0) {
            System.err.println("用法：通过标准输入提供口令，不接受命令行参数");
            System.exit(2);
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String password = reader.readLine();
        if (password == null || password.isEmpty()) {
            System.err.println("标准输入没有口令");
            System.exit(2);
        }
        char[] raw = password.toCharArray();
        try {
            System.out.println(PasswordHasher.hash(raw));
        } finally {
            java.util.Arrays.fill(raw, '\0');
        }
    }
}

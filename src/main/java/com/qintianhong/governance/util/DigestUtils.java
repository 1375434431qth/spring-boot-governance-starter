package com.qintianhong.governance.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/**
 * 参数摘要工具：把方法参数折成稳定的短哈希，用作幂等 / 限流的默认 key。
 */
public final class DigestUtils {

    private DigestUtils() {
    }

    public static String md5(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 not available", e);
        }
    }

    /**
     * 按参数 toString 拼接后取摘要。超过 6 个参数时只保留前 6 个，避免 key 过长。
     */
    public static String argsDigest(Object[] args) {
        if (args == null || args.length == 0) {
            return md5("empty");
        }
        Object[] slice = args.length > 6 ? Arrays.copyOf(args, 6) : args;
        StringBuilder sb = new StringBuilder();
        for (Object arg : slice) {
            sb.append(arg == null ? "null" : String.valueOf(arg)).append('|');
        }
        return md5(sb.toString());
    }
}

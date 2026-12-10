package cn.edu.hdu.express.common.validation;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.entity.Role;

import java.math.BigInteger;
import java.util.Arrays;

public final class Inputs {
    private static final BigInteger MAX_ID = new BigInteger("18446744073709551615");

    private Inputs() {}

    private static boolean whitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) || codePoint == 0x85;
    }

    public static String trim(String value) {
        if (value == null) return "";
        int start = 0;
        int end = value.length();
        while (start < end && whitespace(value.codePointAt(start))) {
            start += Character.charCount(value.codePointAt(start));
        }
        while (end > start && whitespace(value.codePointBefore(end))) {
            end -= Character.charCount(value.codePointBefore(end));
        }
        return value.substring(start, end);
    }

    private static void noOuterWhitespace(String value, String field) {
        if (value != null && !value.equals(trim(value))) {
            throw ApiException.invalid(field, "请去掉首尾空白");
        }
    }

    public static String identifier(String value) {
        noOuterWhitespace(value, "identifier");
        if (value == null || !(value.matches("1[0-9]{10}")
                || Arrays.stream(Role.values()).anyMatch(role -> role.matchesAccount(value)))) {
            throw ApiException.invalid("identifier", "请输入有效的账号或11位绑定手机号");
        }
        return value;
    }

    public static String accountNumber(String value, Role role) {
        noOuterWhitespace(value, "accountNo");
        if (value == null || !role.matchesAccount(value)) {
            throw ApiException.invalid("accountNo", "请输入与角色匹配的账号格式");
        }
        return value;
    }

    public static Role role(String value) {
        return Arrays.stream(Role.values()).filter(role -> role.name().equals(value)).findFirst()
                .orElseThrow(() -> ApiException.invalid("role", "请选择一种有效的角色"));
    }

    public static String phone(String value, String field) {
        noOuterWhitespace(value, field);
        if (value == null || !value.matches("1[0-9]{10}")) {
            throw ApiException.invalid(field, "请输入以1开头的11位半角数字");
        }
        return value;
    }

    public static String password(String value, String field) {
        if (value != null && value.codePoints().anyMatch(cp -> cp >= 127)) {
            throw ApiException.invalid(field, "请使用半角英文字母、数字及符号，不接受全角字符");
        }
        if (value == null || !value.matches("(?=.*[a-zA-Z])(?=.*[0-9])[!-~]{8,20}")) {
            throw ApiException.invalid(field, "请输入8～20个半角字符，包含英文字母和数字且不含空白");
        }
        return value;
    }

    public static String name(String value, String field) {
        String saved = trim(value);
        if (saved.isEmpty() || saved.codePointCount(0, saved.length()) > 50) {
            throw ApiException.invalid(field, "去掉首尾空白后须为1～50个字符");
        }
        return saved;
    }

    public static String id(String value, String field) {
        if (value == null || !value.matches("[1-9][0-9]{0,19}") || new BigInteger(value).compareTo(MAX_ID) > 0) {
            throw ApiException.invalid(field, "资源ID格式错误");
        }
        return value;
    }

    public static int pageValue(String value, String field, int max) {
        try {
            int number = Integer.parseInt(value);
            if (value.matches("[0-9]+") && number >= 1 && number <= max) return number;
        } catch (NumberFormatException ignored) {
            // Unified field error below.
        }
        throw ApiException.invalid(field, field.equals("page") ? "页码须为正整数" : "每页条数须为1～100");
    }
}

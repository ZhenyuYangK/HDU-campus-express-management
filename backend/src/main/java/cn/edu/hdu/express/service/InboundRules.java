package cn.edu.hdu.express.service;

import static cn.edu.hdu.express.common.exception.ApiException.invalid;

import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.dto.request.InboundRequests.Filters;
import cn.edu.hdu.express.repository.InboundRepository.Search;

import java.time.*;
import java.util.*;

final class InboundRules {
    private InboundRules() {}

    static final Set<String> STATUSES =
            Set.of(
                    "PENDING_PICKUP",
                    "PICKED_UP",
                    "REFUSED_PENDING_RETURN",
                    "RETURNING",
                    "RETURNED");
    static final Set<String> REASONS =
            Set.of("学生拒收", "包装破损", "面单信息不全或污损", "错分错投", "违禁品或无法投递", "其他");
    static final Set<String> DESTINATIONS = Set.of("退回原快递公司", "退回寄件人");

    static String tracking(String raw) {
        String value = Inputs.trim(raw);
        if (!value.matches("[A-Za-z0-9-]{1,30}")) throw invalid("trackingNo", "请输入1～30位字母、数字或短横线");
        return value.toUpperCase(Locale.ROOT);
    }

    static String text(String value, String field, int max, boolean required) {
        String result = Inputs.trim(value);
        if ((required && result.isEmpty()) || result.codePointCount(0, result.length()) > max)
            throw invalid(field, "请检查必填内容和长度上限" + max);
        return result.isEmpty() ? null : result;
    }

    static String choice(String value, Set<String> options, String field) {
        if (value == null || !options.contains(value)) throw invalid(field, "请检查选项");
        return value;
    }

    static void reason(String reason, String detail, boolean manual) {
        choice(reason, REASONS, "returnReason");
        if (manual && "学生拒收".equals(reason)) throw invalid("returnReason", "人工异常不能选择学生拒收");
        if ("其他".equals(reason) && detail == null) throw invalid("reasonDetail", "请填写原因说明");
    }

    static String mask(String name) {
        return name.codePointCount(0, name.length()) == 1
                ? "*"
                : name.substring(0, name.offsetByCodePoints(0, 1)) + "*";
    }

    static Search search(Filters f) {
        if (f.packageStatus() != null) choice(f.packageStatus(), STATUSES, "packageStatus");
        if (f.linkStatus() != null) choice(f.linkStatus(), Set.of("待关联", "已关联"), "linkStatus");
        if (f.returnSource() != null)
            choice(f.returnSource(), Set.of("人工异常", "学生拒收"), "returnSource");
        if (f.pendingOnly() != null)
            choice(f.pendingOnly(), Set.of("true", "false"), "pendingOnly");
        String time =
                f.timeField() == null
                        ? "arrivedAt"
                        : choice(
                                f.timeField(),
                                Set.of("arrivedAt", "startedAt", "completedAt"),
                                "timeField");
        LocalDateTime start = null, end = null;
        if (f.startDate() != null || f.endDate() != null) {
            if (f.startDate() == null || f.endDate() == null) throw invalid("startDate", "日期须成对填写");
            try {
                start = LocalDate.parse(f.startDate()).atStartOfDay();
                end = LocalDate.parse(f.endDate()).plusDays(1).atStartOfDay();
                if (!start.isBefore(end) || start.getYear() < 1000 || end.getYear() > 9999)
                    throw invalid("endDate", "请检查日期范围");
            } catch (DateTimeException e) {
                throw invalid("startDate", "请输入有效日期");
            }
        }
        String keyword = Inputs.trim(f.keyword());
        if (keyword.codePointCount(0, keyword.length()) > 50) {
            throw invalid("keyword", "关键词不能超过50个字符");
        }
        int page = f.page() == null ? 1 : Inputs.pageValue(f.page(), "page", Integer.MAX_VALUE);
        int size = f.size() == null ? 20 : Inputs.pageValue(f.size(), "size", 100);
        return new Search(
                f.packageStatus(),
                f.linkStatus(),
                keyword,
                start,
                end,
                Boolean.parseBoolean(f.pendingOnly()),
                f.returnSource(),
                time,
                page,
                size);
    }
}

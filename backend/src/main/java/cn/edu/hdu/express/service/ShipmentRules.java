package cn.edu.hdu.express.service;

import static cn.edu.hdu.express.common.exception.ApiException.invalid;

import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.dto.request.ShipmentRequests.Filters;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class ShipmentRules {
    private ShipmentRules() {}

    static final Set<String> STATUSES =
            Set.of("PENDING_ACCEPTANCE", "ACCEPTED", "DISPATCHED", "CANCELLED");
    static final Set<String> CORRECTION_TYPES = Set.of("FIELD_EDIT", "APPEND_NOTE");
    static final Map<String, String> STATUS_LABELS =
            Map.of(
                    "PENDING_ACCEPTANCE", "待受理",
                    "ACCEPTED", "已受理",
                    "DISPATCHED", "已寄出",
                    "CANCELLED", "已取消");

    record Search(
            String applicantAccountId,
            String status,
            LocalDateTime start,
            LocalDateTime endExclusive,
            String keyword,
            int page,
            int size) {}

    static String applicationNo(String value) {
        if (value == null || !value.matches("^JJ[0-9]{14}$")) {
            throw invalid("applicationNo", "寄件申请编号格式错误");
        }
        return value;
    }

    static String submitToken(String value) {
        if (value == null || !value.matches("^[A-Za-z0-9_-]{1,64}$")) {
            throw invalid("submitToken", "请提供1～64位半角字母、数字、下划线或短横线提交标识");
        }
        return value;
    }

    static String trackingNo(String raw) {
        String value = Inputs.trim(raw);
        if (!value.matches("^[A-Za-z0-9-]{1,30}$")) {
            throw invalid("trackingNo", "请输入1～30位半角字母、数字或短横线运单号");
        }
        return value.toUpperCase(Locale.ROOT);
    }

    static String requiredText(String raw, String field, int max) {
        String value = Inputs.trim(raw);
        if (value.isEmpty() || value.codePointCount(0, value.length()) > max) {
            throw invalid(field, "去掉首尾空白后须为1～" + max + "个字符");
        }
        return value;
    }

    static String optionalText(String raw, String field, int max) {
        String value = Inputs.trim(raw);
        if (value.isEmpty()) return null;
        if (value.codePointCount(0, value.length()) > max) {
            throw invalid(field, "去掉首尾空白后不能超过" + max + "个字符");
        }
        return value;
    }

    static String maskName(String name) {
        if (name == null || name.isEmpty()) return "*";
        return name.codePointCount(0, name.length()) == 1
                ? "*"
                : name.substring(0, name.offsetByCodePoints(0, 1)) + "*";
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) return "***";
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    static String statusLabel(String status) {
        return STATUS_LABELS.getOrDefault(status, status);
    }

    static Search search(String applicantAccountId, Filters f) {
        String status = f.shipmentStatus();
        if (status != null && !status.isEmpty()) {
            if (!STATUSES.contains(status)) {
                throw invalid("shipmentStatus", "请选择有效的寄件状态");
            }
        } else {
            status = null;
        }
        LocalDateTime start = null;
        LocalDateTime endExclusive = null;
        String from = f.submittedFrom() != null && !f.submittedFrom().isEmpty() ? f.submittedFrom() : null;
        String to = f.submittedTo() != null && !f.submittedTo().isEmpty() ? f.submittedTo() : null;
        if (from != null || to != null) {
            if (from == null || to == null) {
                throw invalid("submittedFrom", "提交日期起止须成对填写");
            }
            try {
                LocalDate startDate = LocalDate.parse(from);
                LocalDate endDate = LocalDate.parse(to);
                if (startDate.isAfter(endDate) || startDate.getYear() < 1000 || endDate.getYear() > 9999) {
                    throw invalid("submittedTo", "结束日期不能早于开始日期");
                }
                start = startDate.atStartOfDay();
                endExclusive = endDate.plusDays(1).atStartOfDay();
            } catch (DateTimeException error) {
                throw invalid("submittedFrom", "请输入有效的YYYY-MM-DD日期");
            }
        }
        String keyword = Inputs.trim(f.keyword());
        if (keyword.codePointCount(0, keyword.length()) > 50) {
            throw invalid("keyword", "关键词不能超过50个字符");
        }
        int page = f.page() == null ? 1 : Inputs.pageValue(f.page(), "page", Integer.MAX_VALUE);
        int size = f.size() == null ? 20 : Inputs.pageValue(f.size(), "size", 100);
        return new Search(
                applicantAccountId,
                status,
                start,
                endExclusive,
                keyword.isEmpty() ? null : keyword,
                page,
                size);
    }
}

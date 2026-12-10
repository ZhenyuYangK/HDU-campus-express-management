package cn.edu.hdu.express.common.response;

import cn.edu.hdu.express.common.exception.ApiException;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

public record ApiResponse<T>(String code, String message, T data, String requestId,
                            @JsonInclude(JsonInclude.Include.NON_NULL) List<ApiException.FieldError> errors) {
    public static final String REQUEST_ID = "X-Request-Id";

    public static <T> ApiResponse<T> ok(HttpServletRequest request, T data) {
        return new ApiResponse<>("OK", "成功", data, id(request), null);
    }

    public static ApiResponse<Void> error(HttpServletRequest request, ApiException error) {
        return new ApiResponse<>(error.code(), error.getMessage(), null, id(request), error.errors());
    }

    public static String id(HttpServletRequest request) {
        return (String) request.getAttribute(REQUEST_ID);
    }
}

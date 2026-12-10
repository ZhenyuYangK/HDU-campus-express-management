package cn.edu.hdu.express.common.exception;

import cn.edu.hdu.express.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> business(HttpServletRequest request, ApiException error) {
        return ResponseEntity.status(error.status()).body(ApiResponse.error(request, error));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpected(HttpServletRequest request, Exception error) {
        if (error instanceof HttpMessageNotReadableException) {
            return business(request, ApiException.invalid("body", "请提交符合约定的JSON数据"));
        }
        if (error instanceof ErrorResponse http && http.getStatusCode().value() == 404) {
            return business(request, ApiException.missing("接口不存在"));
        }
        if (error instanceof ErrorResponse http && http.getStatusCode().is4xxClientError()) {
            var body = ApiResponse.error(request, ApiException.invalid("request", "请求格式不符合接口约定"));
            return ResponseEntity.status(http.getStatusCode()).body(body);
        }
        LOG.error("requestId={} exception={}", ApiResponse.id(request), error.getClass().getSimpleName());
        return business(request, ApiException.unavailable("服务暂不可用，请重试"));
    }
}

package cn.edu.hdu.express.common.response;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
public class RequestIdFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = request.getHeader(ApiResponse.REQUEST_ID);
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) {
            id = UUID.randomUUID().toString();
        }
        request.setAttribute(ApiResponse.REQUEST_ID, id);
        response.setHeader(ApiResponse.REQUEST_ID, id);
        if (request.getRequestURI().startsWith("/api/v1/")) {
            response.setHeader("Cache-Control", "no-store");
        }
        chain.doFilter(request, response);
    }
}

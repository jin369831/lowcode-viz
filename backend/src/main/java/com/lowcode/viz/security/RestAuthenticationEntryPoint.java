package com.lowcode.viz.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowcode.viz.common.Result;
import com.lowcode.viz.common.ResultCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 未认证访问受保护资源时返回 401 JSON（而不是默认的 HTML 登录页）。
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        SecurityResponseWriter.write(response, objectMapper, HttpStatus.UNAUTHORIZED,
                Result.fail(ResultCode.UNAUTHORIZED, ResultCode.MSG_UNAUTHORIZED));
    }
}

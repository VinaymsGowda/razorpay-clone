package com.vinayms.razorpayclone.common.advices;

import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Wraps public API responses in {@link ApiResponse}. Service-to-service ({@code /internal/**}) and
 * actuator responses are returned raw so Feign/WebClient callers get the plain contract DTO.
 */
@RestControllerAdvice
public class GlobalResponseHandler implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class converterType) {
        return true;
    }

    @Override
    public @Nullable Object beforeBodyWrite(@Nullable Object body, MethodParameter returnType, MediaType selectedContentType,
                                            Class selectedConverterType, ServerHttpRequest request, ServerHttpResponse response) {
        String path = request.getURI().getPath();
        if (path.startsWith("/internal/") || path.startsWith("/actuator")) {
            return body;
        }
        if (body instanceof ApiResponse<?>) {
            return body;
        }
        return new ApiResponse<>(body);
    }
}

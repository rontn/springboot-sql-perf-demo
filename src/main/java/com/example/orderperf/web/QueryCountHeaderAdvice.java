package com.example.orderperf.web;

import com.example.orderperf.config.SqlStatementCounter;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Runs after the controller has finished querying and before the body is written. */
@ControllerAdvice
public class QueryCountHeaderAdvice implements ResponseBodyAdvice<Object> {

    public static final String HEADER = "X-SQL-Query-Count";

    @Override
    public boolean supports(MethodParameter returnType,
            Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request,
            ServerHttpResponse response) {
        response.getHeaders().set(HEADER, Integer.toString(SqlStatementCounter.current()));
        return body;
    }
}

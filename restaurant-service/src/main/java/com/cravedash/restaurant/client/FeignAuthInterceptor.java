package com.cravedash.restaurant.client;

import com.cravedash.common.security.SecurityConstants;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class FeignAuthInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            String authHeader = servletAttrs.getRequest().getHeader(SecurityConstants.AUTH_HEADER);
            if (authHeader != null && !authHeader.isBlank()) {
                template.header(SecurityConstants.AUTH_HEADER, authHeader);
            }
        }
    }
}

package com.jpaboard.config;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Global XSS protection filter that sanitizes incoming request parameters while
 * preserving passwords, CSRF tokens, and encrypted opaque ID tokens verbatim.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class XssFilter implements Filter {

    private static final Set<String> SKIP_PARAMS = Set.of(
            "password", "userpass", "_csrf", "token"
    );

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (request instanceof HttpServletRequest httpReq) {
            chain.doFilter(new XssRequestWrapper(httpReq), response);
        } else {
            chain.doFilter(request, response);
        }
    }

    private static class XssRequestWrapper extends HttpServletRequestWrapper {
        XssRequestWrapper(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getParameter(String name) {
            String value = super.getParameter(name);
            if (value == null || SKIP_PARAMS.contains(name)) {
                return value;
            }
            return XssSanitizer.clean(value);
        }

        @Override
        public String[] getParameterValues(String name) {
            String[] values = super.getParameterValues(name);
            if (values == null || SKIP_PARAMS.contains(name)) {
                return values;
            }
            String[] sanitized = new String[values.length];
            for (int i = 0; i < values.length; i++) {
                sanitized[i] = XssSanitizer.clean(values[i]);
            }
            return sanitized;
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            Map<String, String[]> raw = super.getParameterMap();
            Map<String, String[]> result = new LinkedHashMap<>(raw.size());
            for (Map.Entry<String, String[]> entry : raw.entrySet()) {
                String key = entry.getKey();
                String[] vals = entry.getValue();
                if (vals == null || SKIP_PARAMS.contains(key)) {
                    result.put(key, vals);
                } else {
                    String[] cleaned = new String[vals.length];
                    for (int i = 0; i < vals.length; i++) {
                        cleaned[i] = XssSanitizer.clean(vals[i]);
                    }
                    result.put(key, cleaned);
                }
            }
            return result;
        }
    }
}

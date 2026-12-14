package com.assignment.chamnongdai.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestCorrelation extends OncePerRequestFilter {
    private static final String KEY="requestId";
    private static final Logger LOG=LoggerFactory.getLogger(RequestCorrelation.class);
    public static UUID current() {
        String id=MDC.get(KEY);
        return id==null?null:UUID.fromString(id);
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException,IOException {
        String id=UUID.randomUUID().toString();
        long start=System.nanoTime();
        response.setHeader("X-Request-ID",id);
        try(var ignored=MDC.putCloseable(KEY,id)) {
            try {chain.doFilter(request,response);}
            finally {
                if(response.getStatus()>=500) LOG.warn("HTTP failure requestId={} method={} status={} elapsedMs={}",id,
                    request.getMethod(),response.getStatus(),TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
            }
        }
    }
}

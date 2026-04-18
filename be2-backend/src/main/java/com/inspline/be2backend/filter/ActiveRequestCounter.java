package com.inspline.be2backend.filter;

import jakarta.servlet.*;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class ActiveRequestCounter implements Filter {

    private final AtomicInteger active = new AtomicInteger();

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        active.incrementAndGet();
        try {
            chain.doFilter(req, res);
        } finally {
            active.decrementAndGet();
        }
    }

    public int get() {
        return active.get();
    }
}

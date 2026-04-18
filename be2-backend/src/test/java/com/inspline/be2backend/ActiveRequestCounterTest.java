package com.inspline.be2backend;

import com.inspline.be2backend.filter.ActiveRequestCounter;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;

class ActiveRequestCounterTest {

    ActiveRequestCounter counter = new ActiveRequestCounter();

    @Test
    void incrementsDuringRequest_decrementsAfter() throws Exception {
        AtomicBoolean observedDuring = new AtomicBoolean();
        counter.doFilter(mock(ServletRequest.class), mock(ServletResponse.class), (req, res) -> {
            observedDuring.set(counter.get() == 1);
        });
        assertThat(observedDuring.get()).isTrue();
        assertThat(counter.get()).isEqualTo(0);
    }

    @Test
    void decrementsEvenWhenChainThrows() throws Exception {
        assertThrows(ServletException.class, () ->
            counter.doFilter(mock(ServletRequest.class), mock(ServletResponse.class), (req, res) -> {
                throw new ServletException("simulated error");
            })
        );
        assertThat(counter.get()).isEqualTo(0);
    }
}

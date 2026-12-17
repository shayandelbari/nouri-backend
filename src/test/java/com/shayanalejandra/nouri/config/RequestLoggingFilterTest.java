package com.shayanalejandra.nouri.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/** Unit tests for the request log: it shows the caller, except on reports, which are deidentified. */
class RequestLoggingFilterTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(RequestLoggingFilter.class);
    private final ListAppender<ILoggingEvent> lines = new ListAppender<>(); //keeps the log lines in a list

    @BeforeEach
    void setUp() {
        logger.setLevel(Level.INFO);
        lines.start();
        logger.addAppender(lines);
        Jwt token = Jwt.withTokenValue("t").header("alg", "none").subject("client-1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(lines);
        SecurityContextHolder.clearContext();
    }

    @Test
    void normalRequest_showsTheCaller() throws Exception {
        assertThat(logLineOf("/api/carts/me")).contains("uid=client-1");
    }

    @Test
    void report_hidesTheCaller() throws Exception {
        assertThat(logLineOf("/api/reports")).contains("uid=hidden").doesNotContain("client-1");
    }

    private String logLineOf(String path) throws Exception {
        new RequestLoggingFilter().doFilter(new MockHttpServletRequest("POST", path),
                new MockHttpServletResponse(), new MockFilterChain());
        return lines.list.getFirst().getFormattedMessage();
    }
}

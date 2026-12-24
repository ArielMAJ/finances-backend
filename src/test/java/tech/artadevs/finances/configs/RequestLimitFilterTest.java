package tech.artadevs.finances.configs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.ServletRequest;

class RequestLimitFilterTest {
    private final RequestLimitFilter filter = new RequestLimitFilter(3);

    private MockHttpServletResponse request(String address) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/health");
        request.setRemoteAddr(address);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void stopsWhoAsksTooMuchAndNobodyElse() throws Exception {
        for (int i = 0; i < 3; i++)
            assertEquals(200, request("1.1.1.1").getStatus());

        MockHttpServletResponse refused = request("1.1.1.1");
        assertEquals(429, refused.getStatus());
        assertEquals("60", refused.getHeader("Retry-After"));
        assertEquals(200, request("2.2.2.2").getStatus());
    }

    @Test
    void refusesABodyThatSaysItIsHuge() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/login");
        request.setContent(new byte[RequestLimitFilter.MAX_BODY_BYTES + 1]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertEquals(413, response.getStatus());
    }

    @Test
    void stopsReadingABodyThatDoesNotSayItsSize() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/login") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContent(new byte[RequestLimitFilter.MAX_BODY_BYTES + 1]);
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        ServletRequest limited = chain.getRequest();
        assertThrows(IOException.class, () -> limited.getInputStream().readAllBytes());
    }
}

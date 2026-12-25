package com.valhalla.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

public class WholeTextFilterTest {

  @Test
  public void shouldHideTheRangeAndKeepTheOtherHeaders() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/js/toasts.js");
    request.addHeader("Range", "bytes=0-99");
    request.addHeader("Accept-Encoding", "gzip");
    MockFilterChain chain = new MockFilterChain();

    new WholeTextFilter().doFilter(request, new MockHttpServletResponse(), chain);

    HttpServletRequest seen = (HttpServletRequest) chain.getRequest();
    assertThat(seen.getHeader("range"), is(nullValue()));
    assertThat(seen.getHeader("Accept-Encoding"), is("gzip"));
  }
}

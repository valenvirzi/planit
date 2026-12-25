package com.valhalla.presentation.shared;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public class ListReturnTest {

  private static final String LIST = "redirect:/admin/plans";

  @AfterEach
  public void clearRequest() {
    RequestContextHolder.resetRequestAttributes();
  }

  @Test
  public void theListRecoversItsFiltersAndPage() {
    requestFrom("q=caf%C3%A9+%26+bar&page=2");

    assertThat(ListReturn.to(LIST), is(LIST + "?q=caf%C3%A9+%26+bar&page=2"));
    assertThat(
      ListReturn.through(LIST + "/1/edit"),
      is(LIST + "/1/edit?from=q%3Dcaf%25C3%25A9%2B%2526%2Bbar%26page%3D2")
    );
  }

  @Test
  public void withoutAnOriginTheAddressStaysTheSame() {
    requestFrom(null);
    assertThat(ListReturn.to(LIST), is(LIST));
    assertThat(ListReturn.through(LIST), is(LIST));

    RequestContextHolder.resetRequestAttributes();
    assertThat(ListReturn.to(LIST), is(LIST));
  }

  @Test
  public void onlyTheQueryOfAListIsAccepted() {
    assertThat(ListReturn.valid("q=museo&status=active"), is("q=museo&status=active"));
    assertThat(ListReturn.valid(null), is(nullValue()));
    assertThat(ListReturn.valid(""), is(nullValue()));
    assertThat(ListReturn.valid("/otra/pagina"), is(nullValue()));
    assertThat(ListReturn.valid("https://example.com"), is(nullValue()));
    assertThat(ListReturn.valid("q=a\r\nX: 1"), is(nullValue()));
    assertThat(ListReturn.valid("q=" + "a".repeat(1000)), is(nullValue()));
  }

  private static void requestFrom(String from) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (from != null) {
      request.setParameter(ListReturn.PARAM, from);
    }
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }
}

package com.valhalla.presentation.shared;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import com.valhalla.domain.paging.ResultPage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

public class AdminListTest {

  private static final String PATH = "/admin/users";

  @Test
  public void aPageNumberOutsideTheRangeIsTheFirstOne() {
    assertThat(AdminList.pageNumber(null), is(1));
    assertThat(AdminList.pageNumber("dos"), is(1));
    assertThat(AdminList.pageNumber("0"), is(1));
    assertThat(AdminList.pageNumber("-3"), is(1));
    assertThat(AdminList.pageNumber("99999999999"), is(1));
    assertThat(AdminList.pageNumber("12"), is(12));
  }

  @Test
  public void anUnknownFlagDoesNotFilter() {
    assertThat(AdminList.flag("active", "active", "inactive"), is(true));
    assertThat(AdminList.flag("inactive", "active", "inactive"), is(false));
    assertThat(AdminList.flag("otro", "active", "inactive"), is(nullValue()));
    assertThat(AdminList.flag(null, "active", "inactive"), is(nullValue()));
  }

  @Test
  public void aMiddlePageKeepsTheFiltersInBothDirections() {
    AdminList<String> list = list(filters("josé & cía", "", null), 2, 5);

    assertThat(list.items(), contains("x", "y"));
    assertThat(list.filtered(), is(true));
    assertThat(list.from(), is("q=jos%C3%A9+%26+c%C3%ADa&page=2"));
    assertThat(list.previous(), is(PATH + "?q=jos%C3%A9+%26+c%C3%ADa"));
    assertThat(list.next(), is(PATH + "?q=jos%C3%A9+%26+c%C3%ADa&page=3"));
  }

  @Test
  public void theFirstUnfilteredPageHasNothingToRemember() {
    AdminList<String> list = list(filters(" ", null, null), 1, 5);

    assertThat(list.filtered(), is(false));
    assertThat(list.from(), is(nullValue()));
    assertThat(list.previous(), is(nullValue()));
    assertThat(list.next(), is(PATH + "?page=2"));
    assertThat(list(filters(null, null, null), 2, 5).previous(), is(PATH));
    assertThat(list(filters(null, null, null), 3, 5).next(), is(nullValue()));
  }

  @Test
  public void theSummarySaysHowManyThereAre() {
    assertThat(
      list(filters(null, null, null), 1, 2).summary("usuario", "usuarios"),
      is("2 usuarios")
    );
    assertThat(
      list(filters(null, null, null), 2, 5).summary("usuario", "usuarios"),
      is("3–4 de 5 usuarios")
    );
    assertThat(
      list(filters(null, "ADMIN", null), 1, 1).summary("usuario", "usuarios"),
      is("1 usuario · 9 en total")
    );
  }

  private static AdminList<String> list(Map<String, String> filters, int page, long matches) {
    return new AdminList<>(PATH, filters, new ResultPage<>(List.of("x", "y"), page, 2, matches, 9));
  }

  private static Map<String, String> filters(String query, String role, String status) {
    Map<String, String> filters = new LinkedHashMap<>();
    filters.put("q", query);
    filters.put("role", role);
    filters.put("status", status);
    return filters;
  }
}

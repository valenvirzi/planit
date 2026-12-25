package com.valhalla.domain.paging;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.util.List;
import org.junit.jupiter.api.Test;

public class ResultPageTest {

  @Test
  public void theLastPageCanBeIncomplete() {
    ResultPage<String> page = new ResultPage<>(List.of("e"), 3, 2, 5, 9);

    assertThat(page.pages(), is(3L));
    assertThat(page.first(), is(5L));
    assertThat(page.last(), is(5L));
  }

  @Test
  public void anExactMultipleDoesNotAddAnEmptyPage() {
    ResultPage<String> page = new ResultPage<>(List.of("a", "b"), 1, 2, 4, 4);

    assertThat(page.pages(), is(2L));
    assertThat(page.first(), is(1L));
    assertThat(page.last(), is(2L));
  }

  @Test
  public void withoutResultsThereIsOneEmptyPage() {
    assertThat(new ResultPage<>(List.of(), 1, 25, 0, 9).pages(), is(1L));
  }
}

package com.valhalla.infrastructure.paging;

import com.valhalla.domain.paging.ResultPage;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Lleva una consulta paginada de Spring Data al {@link ResultPage} del dominio. */
public final class ResultPages {

  private ResultPages() {}

  /**
   * Pide la página {@code number}. Si quedó más allá del final, porque se borró lo último que tenía
   * o porque la dirección es vieja, devuelve la última que existe.
   */
  public static <T> ResultPage<T> load(
    int number,
    int size,
    long total,
    Function<Pageable, Page<T>> query
  ) {
    Page<T> found = query.apply(PageRequest.of(number - 1, size));
    if (found.isEmpty() && found.getTotalPages() > 0) {
      found = query.apply(PageRequest.of(found.getTotalPages() - 1, size));
    }
    return new ResultPage<>(
      found.getContent(),
      found.getNumber() + 1,
      size,
      found.getTotalElements(),
      total
    );
  }
}

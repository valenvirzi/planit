package com.valhalla.infrastructure.user;

import com.valhalla.domain.user.User;
import com.valhalla.infrastructure.paging.Folded;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaUserRepository extends JpaRepository<User, UUID> {
  Optional<User> findByEmail(String email);
  boolean existsByEmail(String email);

  /**
   * [USEARCH] LIKE case-insensitive y sin acentos sobre "nombre apellido" como un solo texto
   * (asi "lucia peralta" encuentra a Lucia Peralta), con el usuario de la sesion y las cuentas
   * desactivadas excluidos. {@code translate} baja los acentos a ASCII
   * (HSQLDB y PostgreSQL lo soportan) y {@code lower} iguala mayusculas. El {@code escape '!'}
   * hace que {@code %} y {@code _} se busquen como texto: una consulta de solo comodines no puede
   * listar a todos.
   */
  @Query(
    """
    select u from User u
    where u.id <> :excludeUserId
      and u.active = true
      and lower(function('translate',
          concat(coalesce(u.firstName, ''), ' ', coalesce(u.lastName, '')),
          'áàäâãéèêëíìîïóòôöõúùûüñçÁÀÄÂÃÉÈÊËÍÌÎÏÓÒÔÖÕÚÙÛÜÑÇ',
          'aaaaaeeeeiiiiooooouuuuncAAAAAEEEEIIIIOOOOOUUUUNC'))
        like lower(concat('%', :query, '%')) escape '!'
    order by lower(u.firstName), lower(u.lastName), u.id
    """
  )
  List<User> searchByName(
    @Param("query") String normalizedQuery,
    @Param("excludeUserId") UUID excludeUserId
  );

  /**
   * Listado del panel, con las cuentas desactivadas incluidas. Busca en "nombre apellido" como un
   * solo texto, igual que {@link #searchByName}, y en el correo. {@code role} y {@code active}
   * nulos no filtran.
   */
  @Query(
    "select u from User u " +
    "where (:role is null or u.role = :role) " +
    "and (:active is null or coalesce(u.active, false) = :active) " +
    "and (" +
    Folded.OPEN +
    "concat(coalesce(u.firstName, ''), ' ', coalesce(u.lastName, ''))" +
    Folded.CLOSE +
    " like concat('%', :text, '%') escape '!' " +
    "or lower(u.email) like concat('%', :text, '%') escape '!') " +
    "order by " +
    Folded.OPEN +
    "concat(coalesce(u.firstName, ''), ' ', coalesce(u.lastName, ''))" +
    Folded.CLOSE +
    ", lower(u.email), u.id"
  )
  Page<User> search(
    @Param("text") String normalizedText,
    @Param("role") String role,
    @Param("active") Boolean active,
    Pageable page
  );
}

package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Usuario;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    /*
     * Bloquea la fila del veterinario durante la transacción.
     *
     * Si otra solicitud intenta reservar con el mismo veterinario,
     * debe esperar hasta que termine la primera.
     *
     * Bloqueamos al veterinario porque existe aunque su agenda esté vacía.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT usuario FROM Usuario usuario WHERE usuario.id = :id")
    Optional<Usuario> buscarParaBloquearAgenda(@Param("id") Long id);
}

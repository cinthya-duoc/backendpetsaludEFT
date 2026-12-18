package com.petsalud.backendpetsalud.security;

import java.util.Arrays;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Punto único de consulta de roles para los enlaces; los endpoints siguen autorizando el acceso. */
@Component
public class IdentidadActual {
    public boolean tieneAlguno(String... roles) {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        return autenticacion != null && autenticacion.isAuthenticated()
                && autenticacion.getAuthorities().stream()
                    .anyMatch(a -> Arrays.asList(roles).contains(a.getAuthority()));
    }
}

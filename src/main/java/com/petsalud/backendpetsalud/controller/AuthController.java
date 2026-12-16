package com.petsalud.backendpetsalud.controller;

import com.petsalud.backendpetsalud.dto.AuthResponse;
import com.petsalud.backendpetsalud.dto.LoginRequest;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.monitor.LoginAttemptService;

import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/**
 * Endpoint público de login (/auth/login): recibe email y contraseña y, si son correctos, entrega
 * el token JWT. Registra cada intento y bloquea tras 5 fallos en 15 minutos.
 */
@RestController
@RequestMapping("/auth")
@Tag(name = "Autenticación", description = "Inicio de sesión y revocación de JWT")
public class AuthController {

    @Autowired private LoginAttemptService loginAttempts;

    @Autowired private JwtUtil jwtUtil;

    @Autowired private JwtRevocations revocations;

    @Operation(
            summary = "Iniciar sesión",
            description =
                    "Público. Devuelve un JWT con el claim rol obtenido de la cuenta en MySQL; el"
                            + " solicitante no elige ese rol. Registra fallos y aplica bloqueo"
                            + " temporal.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "JWT emitido", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "400", description = "Credenciales con formato inválido"),
        @ApiResponse(responseCode = "401", description = "Credenciales incorrectas"),
        @ApiResponse(responseCode = "429", description = "Bloqueo temporal por intentos fallidos")
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {

        UserDetails user =
                loginAttempts.authenticate(request.getEmail(), request.getPassword(), httpRequest);
        String token = jwtUtil.getToken(user);
        return ResponseEntity.ok(new AuthResponse(token));
    }

    @Operation(
            summary = "Cerrar sesión y revocar el JWT",
            description = "Revoca el jti del token actual en MySQL hasta su expiración.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Token revocado; sin cuerpo"),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente, inválido, vencido o revocado")
    })
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestAttribute(JwtAuthFilter.VALIDATED_CLAIMS) Claims claims) {
        revocations.revoke(claims);
    }
}

package com.petsalud.backendpetsalud.security;

import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.*;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

/**
 * SecurityConfig: el "reglamento" de seguridad de la API. Define qué rutas son públicas, qué rol
 * necesita cada ruta, que no se usen sesiones (stateless), quién responde los errores 401/403 y en
 * qué lugar se ubica el filtro JWT.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Autowired private JwtAuthFilter jwtAuthFilter;

    @Autowired private UsuarioDetailsService usuarioDetailsService;

    @Autowired private JwtAuthenticationEntryPoint authenticationEntryPoint;

    @Autowired private JwtAccessDeniedHandler accessDeniedHandler;

    /**
     * Arma la cadena de seguridad que revisa CADA petición. Las reglas se leen de arriba hacia
     * abajo y se aplica la primera que calce: por eso las más específicas van primero y
     * "anyRequest().authenticated()" al final.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, UrlBasedCorsConfigurationSource corsConfigurationSource)
            throws Exception {
        http.cors(cors -> cors.configurationSource(corsConfigurationSource))
                .headers(
                        headers ->
                                headers.addHeaderWriter(
                                                (request, response) -> {
                                                    String ruta = request.getServletPath();

                                                    // Swagger necesita recursos locales para
                                                    // mostrar su interfaz.
                                                    boolean esSwagger =
                                                            ruta.equals("/swagger-ui.html")
                                                                    || ruta.startsWith(
                                                                            "/swagger-ui/");

                                                    String politica =
                                                            esSwagger
                                                                    ? "default-src 'none';"
                                                                          + " script-src 'self';"
                                                                          + " style-src 'self'"
                                                                          + " 'unsafe-inline';"
                                                                          + " img-src 'self' data:;"
                                                                          + " font-src 'self';"
                                                                          + " connect-src 'self';"
                                                                          + " base-uri 'none';"
                                                                          + " frame-ancestors"
                                                                          + " 'none'; form-action"
                                                                          + " 'none'"
                                                                    // Las respuestas de la API
                                                                    // conservan la política
                                                                    // restrictiva.
                                                                    : "default-src 'none'; base-uri"
                                                                            + " 'none';"
                                                                            + " frame-ancestors"
                                                                            + " 'none'; form-action"
                                                                            + " 'none'";

                                                    response.setHeader(
                                                            "Content-Security-Policy", politica);
                                                })
                                        .httpStrictTransportSecurity(
                                                hsts ->
                                                        hsts.maxAgeInSeconds(31536000)
                                                                .includeSubDomains(false))
                                        .referrerPolicy(
                                                policy ->
                                                        policy.policy(ReferrerPolicy.NO_REFERRER)))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(
                        auth ->
                                auth
                                        // 1. PÚBLICAS: no requieren login
                                        .requestMatchers(HttpMethod.POST, "/api/usuarios/registro")
                                        .permitAll()
                                        .requestMatchers(HttpMethod.POST, "/auth/login")
                                        .permitAll()
                                        .requestMatchers("/error")
                                        .permitAll()
                                        // Documentación pública: permite cargar Swagger UI y la
                                        // especificación.
                                        // Esta regla no habilita el acceso a los endpoints
                                        // protegidos de /api/**.
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/swagger-ui.html",
                                                "/swagger-ui/**",
                                                "/v3/api-docs",
                                                "/v3/api-docs/**",
                                                "/v3/api-docs.yaml")
                                        .permitAll()

                                        // 2. SOLO ADMIN
                                        // Borrar cualquier recurso
                                        .requestMatchers(HttpMethod.DELETE, "/api/**")
                                        .hasAuthority("ADMIN")
                                        // Listar todos los usuarios (solo la lista, no /{id})
                                        .requestMatchers(HttpMethod.GET, "/api/usuarios")
                                        .hasAuthority("ADMIN")
                                        // Crear y modificar productos (inventario y precios)
                                        .requestMatchers(HttpMethod.POST, "/api/productos")
                                        .hasAuthority("ADMIN")
                                        .requestMatchers(HttpMethod.PUT, "/api/productos/**")
                                        .hasAuthority("ADMIN")
                                        .requestMatchers(
                                                HttpMethod.GET, "/api/productos/stock-bajo")
                                        .hasAuthority("ADMIN")
                                        // Reporte de todas las ventas
                                        .requestMatchers(HttpMethod.GET, "/api/ventas")
                                        .hasAuthority("ADMIN")
                                        // El titular puede solicitar un canje; @PreAuthorize
                                        // comprueba propiedad.
                                        .requestMatchers(
                                                HttpMethod.POST, "/api/recompensas/*/canjes")
                                        .authenticated()
                                        // Enviar notificaciones y asignar recompensas
                                        .requestMatchers(HttpMethod.POST, "/api/notificaciones/**")
                                        .hasAuthority("ADMIN")
                                        .requestMatchers(HttpMethod.POST, "/api/recompensas/**")
                                        .hasAuthority("ADMIN")

                                        // 3. VETERINARIO y ADMIN
                                        // El cliente puede ver el historial de SU mascota:
                                        // @PreAuthorize revisa que sea el dueño
                                        .requestMatchers(
                                                HttpMethod.GET, "/api/expedientes/mascota/*")
                                        .authenticated()
                                        // Expedientes médicos (datos clínicos sensibles)
                                        .requestMatchers("/api/expedientes/**")
                                        .hasAnyAuthority("VETERINARIO", "ADMIN")
                                        // Gestión de citas del lado clínico
                                        .requestMatchers(HttpMethod.GET, "/api/citas")
                                        .hasAnyAuthority("VETERINARIO", "ADMIN")
                                        .requestMatchers(HttpMethod.PUT, "/api/citas/*/estado")
                                        .hasAnyAuthority("VETERINARIO", "ADMIN")
                                        .requestMatchers(
                                                HttpMethod.GET, "/api/citas/veterinario/**")
                                        .hasAnyAuthority("VETERINARIO", "ADMIN")
                                        .requestMatchers(HttpMethod.GET, "/api/citas/entre-fechas")
                                        .hasAnyAuthority("VETERINARIO", "ADMIN")

                                        // 4. RED DE SEGURIDAD: todo lo demás requiere estar
                                        // logueado
                                        .anyRequest()
                                        .authenticated())
                .userDetailsService(usuarioDetailsService)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        ex ->
                                ex.authenticationEntryPoint(authenticationEntryPoint) // 401
                                        .accessDeniedHandler(accessDeniedHandler) // 403
                        )
                .addFilterBefore(
                        jwtAuthFilter,
                        UsernamePasswordAuthenticationFilter
                                .class); // Agregamos el filtro para autenticar con el token

        return http.build();
    }

    @Bean
    public UrlBasedCorsConfigurationSource corsConfigurationSource(
            @Value("${APP_CORS_ALLOWED_ORIGINS:}") String allowedOrigins) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(
                Arrays.stream(allowedOrigins.split(","))
                        .map(String::trim)
                        .filter(origin -> !origin.isEmpty())
                        .map(SecurityConfig::explicitOrigin)
                        .toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setAllowCredentials(false);
        cors.setMaxAge(600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        source.registerCorsConfiguration("/auth/**", cors);
        return source;
    }

    private static String explicitOrigin(String value) {
        URI origin = URI.create(value);
        if (!("http".equalsIgnoreCase(origin.getScheme())
                        || "https".equalsIgnoreCase(origin.getScheme()))
                || origin.getHost() == null
                || origin.getRawUserInfo() != null
                || !origin.getRawPath().isEmpty()
                || origin.getRawQuery() != null
                || origin.getRawFragment() != null
                || origin.getPort() == 0
                || origin.getPort() > 65535
                || value.endsWith(":")) {
            throw new IllegalArgumentException(
                    "APP_CORS_ALLOWED_ORIGINS requiere orígenes HTTP(S) explícitos, sin rutas");
        }
        return value;
    }

    /**
     * Entrega el algoritmo BCrypt: cifra la contraseña al registrar y la compara en el login. Es el
     * mismo objeto en ambos lados, por eso las claves calzan.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // Necesario para la autenticación en AuthController
    /**
     * Entrega el "revisor de credenciales" que usa AuthController en el login: busca al usuario por
     * email y compara la clave con BCrypt.
     */
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}

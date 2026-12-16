package com.petsalud.backendpetsalud.security.monitor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petsalud.backendpetsalud.exception.CuentaBloqueadaException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.User;

import java.sql.ResultSet;
import java.util.List;
import java.util.stream.LongStream;

/** Reglas del contador con reloj y JDBC simulados; la persistencia real se verifica en MySQL IT. */
@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {
    private static final String EMAIL = "cuenta@example.test";
    private static final long AHORA = 1_800_000_000_000L;
    private static final long QUINCE_MINUTOS = 15 * 60_000L;

    @Mock private JdbcTemplate jdbc;
    @Mock private AuthenticationManager autenticacion;
    @Mock private ActividadSospechosaService monitor;
    private final ObjectMapper json = new ObjectMapper();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private LoginAttemptService servicio;

    @BeforeEach
    void preparar() {
        request.setRemoteAddr("127.0.0.1");
        servicio = new LoginAttemptService(jdbc, json, autenticacion, monitor);
    }

    @ParameterizedTest(name = "Con {0} fallos previos, registra el siguiente intento")
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void cuentaCadaFalloHastaElQuinto(int anteriores) throws Exception {
        List<Long> previos =
                LongStream.range(0, anteriores).map(i -> AHORA - 1000 - i).boxed().toList();
        prepararEstado(previos, AHORA + QUINCE_MINUTOS);
        when(jdbc.queryForObject(contains("UNIX_TIMESTAMP"), eq(Long.class))).thenReturn(AHORA);
        when(autenticacion.authenticate(any()))
                .thenThrow(new BadCredentialsException("Clave incorrecta"));

        assertThrows(
                BadCredentialsException.class,
                () -> servicio.authenticate(EMAIL, "ClaveErronea123", request));

        var fechas = ArgumentCaptor.forClass(String.class);
        verify(jdbc)
                .update(
                        startsWith("UPDATE auth_login_attempts"),
                        fechas.capture(),
                        eq(AHORA + QUINCE_MINUTOS),
                        anyString());
        List<Long> guardadas =
                json.readValue(fechas.getValue(), new TypeReference<List<Long>>() {});
        assertEquals(anteriores + 1, guardadas.size());
        assertEquals(previos, guardadas.subList(0, anteriores));
        assertEquals(AHORA, guardadas.get(anteriores));
        verify(monitor).registrarLoginFallido(EMAIL, request, anteriores + 1);
        verify(monitor, never()).registrarLoginExitoso(anyString(), any());
    }

    @Test
    void conCincoFallosRechazaInclusoAntesDeComprobarLaContrasena() throws Exception {
        prepararEstado(
                List.of(AHORA - 5, AHORA - 4, AHORA - 3, AHORA - 2, AHORA - 1),
                AHORA + QUINCE_MINUTOS);

        assertThrows(
                CuentaBloqueadaException.class,
                () -> servicio.authenticate(EMAIL, "ClaveCorrecta123", request));

        verifyNoInteractions(autenticacion);
        verify(monitor).registrarLoginBloqueado(EMAIL, request);
        // Un intento durante el bloqueo no incrementa el contador ni prolonga su duración.
        verify(jdbc, never())
                .update(
                        startsWith("UPDATE auth_login_attempts"),
                        anyString(),
                        anyLong(),
                        anyString());
        verify(jdbc, never()).update(startsWith("DELETE FROM auth_login_attempts"), anyString());
    }

    @Test
    void unLoginCorrectoAntesDelQuintoFalloLimpiaElContador() throws Exception {
        prepararEstado(List.of(AHORA - 4, AHORA - 3, AHORA - 2, AHORA - 1), AHORA + QUINCE_MINUTOS);
        var cuenta =
                User.withUsername(EMAIL).password("hash-artificial").authorities("CLIENTE").build();
        when(autenticacion.authenticate(any()))
                .thenReturn(
                        UsernamePasswordAuthenticationToken.authenticated(
                                cuenta, null, cuenta.getAuthorities()));

        assertSame(cuenta, servicio.authenticate(EMAIL, "ClaveCorrecta123", request));
        verify(jdbc).update(startsWith("DELETE FROM auth_login_attempts"), anyString());
        verify(monitor).registrarLoginExitoso(EMAIL, request);
        verify(monitor, never()).registrarLoginFallido(anyString(), any(), anyInt());
    }

    @Test
    void permiteAutenticarAlVencerLosQuinceMinutos() throws Exception {
        prepararEstado(
                List.of(
                        AHORA - QUINCE_MINUTOS,
                        AHORA - QUINCE_MINUTOS,
                        AHORA - QUINCE_MINUTOS,
                        AHORA - QUINCE_MINUTOS,
                        AHORA - QUINCE_MINUTOS),
                AHORA);
        var cuenta =
                User.withUsername(EMAIL).password("hash-artificial").authorities("CLIENTE").build();
        when(autenticacion.authenticate(any()))
                .thenReturn(
                        UsernamePasswordAuthenticationToken.authenticated(
                                cuenta, null, cuenta.getAuthorities()));

        assertSame(cuenta, servicio.authenticate(EMAIL, "ClaveCorrecta123", request));
        verify(monitor, never()).registrarLoginBloqueado(anyString(), any());
        verify(jdbc).update(startsWith("DELETE FROM auth_login_attempts"), anyString());
    }

    @Test
    void descartaFallosFueraDeLaVentanaIncluidoSuLimite() throws Exception {
        prepararEstado(
                List.of(AHORA - QUINCE_MINUTOS - 1, AHORA - QUINCE_MINUTOS, AHORA - 1000),
                AHORA + QUINCE_MINUTOS);
        when(jdbc.queryForObject(contains("UNIX_TIMESTAMP"), eq(Long.class))).thenReturn(AHORA);
        when(autenticacion.authenticate(any()))
                .thenThrow(new BadCredentialsException("Clave incorrecta"));

        assertThrows(
                BadCredentialsException.class,
                () -> servicio.authenticate(EMAIL, "ClaveErronea123", request));
        var fechas = ArgumentCaptor.forClass(String.class);
        verify(jdbc)
                .update(
                        startsWith("UPDATE auth_login_attempts"),
                        fechas.capture(),
                        eq(AHORA + QUINCE_MINUTOS),
                        anyString());
        assertEquals(
                List.of(AHORA - 1000, AHORA),
                json.readValue(fechas.getValue(), new TypeReference<List<Long>>() {}));
        verify(monitor).registrarLoginFallido(EMAIL, request, 2);
    }

    /** Ejecuta el RowMapper real con una fila simulada; no accede a una base ni espera al reloj. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void prepararEstado(List<Long> fallos, long expiracion) throws Exception {
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), eq(EMAIL))).thenReturn(EMAIL);
        ResultSet fila = mock(ResultSet.class);
        when(fila.getString("failures")).thenReturn(json.writeValueAsString(fallos));
        when(fila.getLong("expires_at_ms")).thenReturn(expiracion);
        when(fila.getLong("now_ms")).thenReturn(AHORA);
        when(jdbc.queryForObject(contains("FOR UPDATE"), any(RowMapper.class), anyString()))
                .thenAnswer(
                        invocacion -> ((RowMapper<?>) invocacion.getArgument(1)).mapRow(fila, 0));
    }
}

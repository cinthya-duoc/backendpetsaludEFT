package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Instalación en MySQL aislado: scripts de seguridad y creación de entidades, sin datos reales. */
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect",
    "spring.sql.init.mode=always",
    "spring.sql.init.schema-locations=classpath:db/instalacion-limpia.sql,classpath:db/jwt-revocations.sql,classpath:db/login-attempts.sql"
})
@ActiveProfiles("test")
class InstalacionMysqlIT {
    @Autowired JdbcTemplate jdbc;
    @DynamicPropertySource
    static void configurar(DynamicPropertyRegistry r) {
        String url = System.getenv("MYSQL_IT_URL"), usuario = System.getenv("MYSQL_IT_USER"), clave = System.getenv("MYSQL_IT_PASSWORD");
        if (url == null || !url.matches("jdbc:mysql://localhost:3306/petsalud_it_feedback_s6(?:\\?.*)?"))
            throw new IllegalStateException("Se requiere la base aislada petsalud_it_feedback_s6");
        if (usuario == null || usuario.isBlank() || clave == null) throw new IllegalStateException("Faltan credenciales MySQL de prueba");
        r.add("spring.datasource.url", () -> url);
        r.add("spring.datasource.username", () -> usuario);
        r.add("spring.datasource.password", () -> clave);
        r.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }
    @Test
    void creaTablasDeSeguridadYEntidadesEnBaseAislada() {
        for (String tabla : new String[]{"jwt_revocations", "auth_login_attempts", "usuarios", "sucursales", "ventas", "servicios_clinica", "seguimientos_salud"}) {
            Integer cantidad = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?", Integer.class, tabla);
            assertEquals(1, cantidad, tabla);
        }
    }
}

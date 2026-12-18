-- EXCLUSIVO para la base aislada petsalud_it_feedback_s6 durante InstalacionMysqlIT.
-- Permite comprobar que los scripts de la aplicación crean las tablas desde cero.
DROP TABLE IF EXISTS jwt_revocations;
DROP TABLE IF EXISTS auth_login_attempts;

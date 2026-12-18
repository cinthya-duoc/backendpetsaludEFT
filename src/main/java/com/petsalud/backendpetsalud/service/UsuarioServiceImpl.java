package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.exception.EmailDuplicadoException;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class UsuarioServiceImpl implements UsuarioService {

    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private UsuarioRepository usuarioRepository;

    /**
     * Registra un usuario nuevo: si el email ya existe lanza EmailDuplicadoException (responde
     * 409); asigna siempre el rol CLIENTE y cifra la clave con BCrypt antes de guardar.
     */
    @Override
    public Usuario registrarUsuario(Usuario usuario) {
        // Verificar si el email ya está registrado
        Optional<Usuario> usuarioExistente = usuarioRepository.findByEmail(usuario.getEmail());
        if (usuarioExistente.isPresent()) {
            throw new EmailDuplicadoException(usuario.getEmail());
        }

        usuario.setRol(
                Rol.CLIENTE); // Esto asigna que cualquier usario que se cree por postman tengo
        // rol CLIENTE por seguridad
        usuario.setPassword(
                passwordEncoder.encode(
                        usuario.getPassword())); // Con esta linea se encripta la constraseña

        return usuarioRepository.save(usuario);
    }

    @Override
    public Optional<Usuario> obtenerUsuarioPorId(Long id) {
        return usuarioRepository.findById(id);
    }

    @Override
    public Optional<Usuario> obtenerUsuarioPorEmail(String email) {
        return usuarioRepository.findByEmail(email);
    }

    /** Cambia solo los datos de contacto. Email, contraseña y rol no se modifican aquí. */
    @Override
    public Usuario actualizarUsuario(Long id, Usuario usuarioActualizado) {
        return usuarioRepository
                .findById(id)
                .map(
                        usuario -> {
                            usuario.setNombre(usuarioActualizado.getNombre());
                            usuario.setApellido(usuarioActualizado.getApellido());
                            usuario.setTelefono(usuarioActualizado.getTelefono());
                            usuario.setDireccion(usuarioActualizado.getDireccion());
                            // No actualizar email ni password aquí por seguridad
                            return usuarioRepository.save(usuario);
                        })
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));
    }

    @Override
    public void eliminarUsuario(Long id) {
        usuarioRepository.deleteById(id);
    }

    @Override
    public List<Usuario> listarUsuarios() {
        return usuarioRepository.findAll();
    }
}

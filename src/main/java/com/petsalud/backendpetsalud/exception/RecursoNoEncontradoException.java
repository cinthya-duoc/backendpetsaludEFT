package com.petsalud.backendpetsalud.exception;

/** Recurso inexistente en una operación autorizada de eliminación. */
public class RecursoNoEncontradoException extends RuntimeException {
    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}

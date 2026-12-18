package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.repository.ProductoRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class ProductoServiceImpl implements ProductoService {

    @Autowired private ProductoRepository productoRepository;

    @Override
    public Producto agregarProducto(Producto producto) {
        // Verificar si el producto ya existe
        Optional<Producto> productoExistente =
                productoRepository.findByNombre(producto.getNombre());
        if (productoExistente.isPresent()) {
            throw new IllegalArgumentException("El producto ya existe");
        }
        // El alta del catálogo no crea existencias: se registran por sucursal.
        producto.setStock(0);
        return productoRepository.save(producto);
    }

    @Override
    public Optional<Producto> obtenerProductoPorId(Long id) {
        return productoRepository.findById(id);
    }

    @Override
    public Producto actualizarProducto(Long id, Producto productoActualizado) {
        return productoRepository
                .findById(id)
                .map(
                        producto -> {
                            producto.setNombre(productoActualizado.getNombre());
                            producto.setDescripcion(productoActualizado.getDescripcion());
                            producto.setPrecio(productoActualizado.getPrecio());
                            // Editar el catálogo no modifica existencias ni el stock histórico.
                            producto.setCategoria(productoActualizado.getCategoria());
                            return productoRepository.save(producto);
                        })
                .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado"));
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void eliminarProducto(Long id) {
        // No dependemos del comportamiento silencioso de deleteById ante IDs ausentes.
        if (!productoRepository.existsById(id)) {
            throw new com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException(
                    "Recurso no encontrado");
        }
        productoRepository.deleteById(id);
    }

    @Override
    public List<Producto> listarProductos() {
        return productoRepository.findAll();
    }

    @Override
    public List<Producto> listarProductosPorCategoria(String categoria) {
        return productoRepository.findByCategoria(categoria);
    }

    @Override
    public List<Producto> listarProductosConStockBajo(Integer cantidad) {
        return productoRepository.findByStockLessThan(cantidad);
    }
}

package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record ServicioMaestro(
        String id,
        String nombre,
        CategoriaServicio categoria,      // VEHICULO, GUIA, MUSEO, IGLESIA, PUNTO_HISTORICO
        String destino,                   // "Lima", "Paracas", "Arequipa", "Cusco"
        String agenciaId,
        BigDecimal precio,
        LocalTime apertura,
        LocalTime cierre,
        Duration duracionVisita,
        List<String> diasDisponibles,     // ["MON","TUE",...] o fechas ISO
        String direccion,
        Double latitud,
        Double longitud,
        Integer capacidadMaxima,          // pax
        String descripcion,               // texto libre (para futuro GraphRAG/vector)
        Map<String, String> atributosExtra // extensible sin romper el record
) {
    public static interface ServicioRepository {
        List<ServicioMaestro> findAll();
        List<ServicioMaestro> findByDestinoAndAgencia(String destino, String agenciaId);
        Optional<ServicioMaestro> findById(String id);
    }
}
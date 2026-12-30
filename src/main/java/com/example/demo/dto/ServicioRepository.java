package com.example.demo.dto;

import java.util.List;
import java.util.Optional;

public interface ServicioRepository {
    List<ServicioMaestro> findAll();
    List<ServicioMaestro> findByDestinoAndAgencia(String destino, String agenciaId);
    Optional<ServicioMaestro> findById(String id);
}

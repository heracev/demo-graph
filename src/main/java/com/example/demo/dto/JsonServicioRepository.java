package com.example.demo.dto;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Repository
public class JsonServicioRepository implements ServicioMaestro.ServicioRepository {

    private final List<ServicioMaestro> cache;

    public JsonServicioRepository(ObjectMapper mapper) throws IOException {
        var is = new ClassPathResource("data/servicios.json").getInputStream();
        this.cache = List.of(mapper.readValue(is, ServicioMaestro[].class));
    }

    public List<ServicioMaestro> findAll() { return cache; }

    public List<ServicioMaestro> findByDestinoAndAgencia(String d, String a) {
        return cache.stream()
                .filter(s -> s.destino().equals(d) && s.agenciaId().equals(a))
                .toList();
    }

    public Optional<ServicioMaestro> findById(String id) {
        return cache.stream().filter(s -> s.id().equals(id)).findFirst();
    }
}

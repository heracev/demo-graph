package com.example.demo.dto;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

@Repository
public class CalidadServicioRepository {

    private final Map<String, Map<String, Map<String, String>>> perfiles;

    public CalidadServicioRepository(ObjectMapper mapper) throws IOException {
        try (var input = new ClassPathResource("data/perfiles-calidad.json").getInputStream()) {
            this.perfiles = mapper.readValue(input, new TypeReference<>() {});
        }
    }

    public Map<String, String> criterios(String calidad, String categoria) {
        if (calidad == null || calidad.isBlank()) return Map.of();

        Map<String, Map<String, String>> perfil = perfiles.get(
                calidad.trim().toUpperCase(Locale.ROOT));
        if (perfil == null) {
            throw new IllegalArgumentException("Perfil de calidad no configurado: " + calidad);
        }
        return perfil.getOrDefault(categoria.toUpperCase(Locale.ROOT), Map.of());
    }
}

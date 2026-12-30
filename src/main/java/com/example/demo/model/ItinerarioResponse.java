package com.example.demo.model;

import java.util.List;

public record ItinerarioResponse(
        List<Ruta> rutas,
        List<String> advertencias
) {
    public record Ruta(
            List<Servicio> servicios,
            double costoTotal,
            int duracionTotalMin,
            String ciudad
    ) {}
}

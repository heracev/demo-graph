package com.example.demo.dto;

public enum CategoriaServicio {
    TRANSPORTE, VEHICULO, GUIA, MUSEO, IGLESIA, PUNTO_HISTORICO,
    HOTEL, TREN, BUS, TRASLADO, AVION, RESTAURANTE, ALMUERZO;

    public String iri() {
        return "http://example.org/tour#" + switch (this) {
            case TRANSPORTE -> "Transporte";
            case VEHICULO -> "Vehiculo";
            case GUIA -> "Guia";
            case MUSEO -> "Museo";
            case IGLESIA -> "Iglesia";
            case PUNTO_HISTORICO -> "PuntoHistorico";
            case HOTEL -> "Hotel";
            case TREN -> "Tren";
            case BUS -> "Bus";
            case TRASLADO -> "Traslado";
            case AVION -> "Avion";
            case RESTAURANTE -> "Restaurante";
            case ALMUERZO -> "Almuerzo";
        };
    }
}

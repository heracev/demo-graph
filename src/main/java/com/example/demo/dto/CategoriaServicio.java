package com.example.demo.dto;

public enum CategoriaServicio {
    VEHICULO, GUIA, MUSEO, IGLESIA, PUNTO_HISTORICO, HOTEL, TREN, BUS, TRASLADO;

    public String iri() {
        return "http://example.org/tour#" + switch (this) {
            case VEHICULO -> "Vehiculo";
            case GUIA -> "Guia";
            case MUSEO -> "Museo";
            case IGLESIA -> "Iglesia";
            case PUNTO_HISTORICO -> "PuntoHistorico";
            case HOTEL -> "Hotel";
            case TREN -> "Tren";
            case BUS -> "Bus";
            case TRASLADO -> "Traslado";
        };
    }
}

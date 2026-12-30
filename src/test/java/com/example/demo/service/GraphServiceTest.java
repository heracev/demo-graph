package com.example.demo.service;

import com.example.demo.dto.CalidadServicioRepository;
import com.example.demo.model.Parametros;
import com.example.demo.model.Servicio;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GraphServiceTest {

    @Test
    void buscaLaRutaDeMenorCostoConJGraphT() {
        GraphService service = new GraphService(mock(CalidadServicioRepository.class));
        List<Servicio> servicios = List.of(
                servicio("directo", "TREN", "Cusco", "Machu Picchu", "ida", 100),
                servicio("cusco-ollanta", "TRASLADO", "Cusco", "Ollantaytambo", "ida", 20),
                servicio("ollanta-machu", "TREN", "Ollantaytambo", "Machu Picchu", "ida", 30),
                servicio("ruta-inversa", "TREN", "Machu Picchu", "Cusco", "vuelta", 1)
        );

        assertEquals(List.of("cusco-ollanta", "ollanta-machu"),
                service.buscarRuta(servicios, "Cusco", "Machu Picchu", "ida"));
    }

    @Test
    void seleccionaHotelSoloConNochesYRespetaCalidadPremium() {
        CalidadServicioRepository quality = mock(CalidadServicioRepository.class);
        when(quality.criterios("PREMIUM", "HOTEL")).thenReturn(Map.of("estrellas", "5"));
        when(quality.criterios("PREMIUM", "VEHICULO"))
                .thenReturn(Map.of("nivelServicio", "PREMIUM"));
        GraphService service = new GraphService(quality);

        Servicio attraction = attraction();
        Servicio hotelFourStars = hotel("hotel-4", "4");
        Servicio hotelFiveStars = hotel("hotel-5", "5");
        Servicio busUp = route("bus-up", "VEHICULO", "Aguas Calientes",
                "Machu Picchu", "ida", 10);
        Servicio busDown = route("bus-down", "VEHICULO", "Machu Picchu",
                "Aguas Calientes", "vuelta", 10);
        for (Servicio bus : List.of(busUp, busDown)) {
            bus.atributosExtra.remove("nivelServicio");
            bus.atributosExtra.put("tipoServicio", "TRASLADO");
            bus.atributosExtra.put("tipoVehiculo", "BUS");
        }
        List<Servicio> candidates = List.of(
                attraction, hotelFourStars, hotelFiveStars,
                route("train-in", "TREN", "Cusco", "Aguas Calientes", "ida", 100),
                busUp, busDown,
                route("train-out", "TREN", "Aguas Calientes", "Cusco", "vuelta", 100));

        Parametros withNight = new Parametros();
        withNight.destinos = List.of("Cusco");
        withNight.preferencias = List.of("Machu Picchu");
        withNight.nochesPorZona = Map.of("Aguas Calientes", 1);
        withNight.calidadServicio = "PREMIUM";
        withNight.hotelEstrellas = 5;

        List<String> overnightRoute = service.generarPropuestas(candidates, withNight, 1)
                .get(0);
        assertTrue(overnightRoute.contains("hotel-5"));
        assertTrue(overnightRoute.contains("bus-up"));
        assertTrue(overnightRoute.contains("bus-down"));
        assertFalse(overnightRoute.contains("hotel-4"));

        Parametros starsOnly = new Parametros();
        starsOnly.destinos = List.of("Cusco");
        starsOnly.preferencias = List.of("Machu Picchu");
        starsOnly.nochesPorZona = Map.of("Aguas Calientes", 1);
        starsOnly.hotelEstrellas = 5;
        List<String> fiveStarRoute = service.generarPropuestas(candidates, starsOnly, 1)
                .get(0);
        assertTrue(fiveStarRoute.contains("hotel-5"));
        assertFalse(fiveStarRoute.contains("hotel-4"));

        Parametros noNight = new Parametros();
        noNight.destinos = List.of("Cusco");
        noNight.preferencias = List.of("Machu Picchu");
        noNight.calidadServicio = "PREMIUM";
        List<String> sameDayRoute = service.generarPropuestas(candidates, noNight, 1)
                .get(0);
        assertFalse(sameDayRoute.contains("hotel-5"));
        assertFalse(sameDayRoute.contains("hotel-4"));
    }

    @Test
    void explicaCuandoElTransporteRequeridoNoCumpleCalidadPremium() {
        CalidadServicioRepository quality = mock(CalidadServicioRepository.class);
        when(quality.criterios("PREMIUM", "HOTEL")).thenReturn(Map.of("estrellas", "5"));
        when(quality.criterios("PREMIUM", "VEHICULO"))
                .thenReturn(Map.of("nivelServicio", "PREMIUM"));
        GraphService service = new GraphService(quality);

        Servicio attraction = attraction();
        Servicio machuPicchuBus = route(
                "bus-up", "VEHICULO", "Aguas Calientes", "Machu Picchu", "ida", 12);
        Servicio returnBus = route(
                "bus-down", "VEHICULO", "Machu Picchu", "Aguas Calientes", "vuelta", 12);
        machuPicchuBus.atributosExtra.remove("nivelServicio");
        returnBus.atributosExtra.remove("nivelServicio");
        machuPicchuBus.atributosExtra.put("tipoServicio", "TRASLADO");
        machuPicchuBus.atributosExtra.put("tipoVehiculo", "BUS");
        returnBus.atributosExtra.put("tipoServicio", "TRASLADO");
        returnBus.atributosExtra.put("tipoVehiculo", "BUS");
        List<Servicio> candidates = List.of(
                attraction,
                hotelAt("hotel-lima", "Lima", "Miraflores"),
                hotelAt("hotel-arequipa", "Arequipa", "Centro"),
                hotelAt("hotel-cusco", "Cusco", "Centro"),
                hotelAt("hotel-aguas-calientes", "Cusco", "Aguas Calientes"),
                route("train-in", "TREN", "Cusco", "Aguas Calientes", "ida", 150),
                route("train-out", "TREN", "Aguas Calientes", "Cusco", "vuelta", 150),
                machuPicchuBus,
                returnBus
        );
        Parametros parameters = new Parametros();
        parameters.destinos = List.of("Lima", "Arequipa", "Cusco");
        parameters.preferencias = List.of("machu picchu");
        parameters.nochesPorZona = Map.of(
                "Lima", 2, "Arequipa", 4, "Cusco", 5, "Aguas Calientes", 1);
        parameters.calidadServicio = "PREMIUM";
        parameters.hotelEstrellas = 5;
        parameters.cantidadPasajeros = 1;

        assertTrue(service.generarPropuestas(candidates, parameters, 2).isEmpty());
        List<String> diagnostics = service.diagnosticarPropuestas(candidates, parameters);

        assertFalse(diagnostics.stream().anyMatch(d -> d.contains(
                "Aguas Calientes → Machu Picchu") && d.contains("calidadServicio=PREMIUM")));
        assertTrue(diagnostics.stream().anyMatch(d -> d.contains("Lima y Arequipa")));
        assertTrue(diagnostics.stream().anyMatch(d -> d.contains("Arequipa y Cusco")));
    }

    private Servicio attraction() {
        Servicio service = new Servicio();
        service.id = "PUN-046";
        service.nombre = "Machu Picchu";
        service.ciudad = "Cusco";
        service.categoria = "PUNTO_HISTORICO";
        service.atributosExtra = Map.of(
                "rol", "ATRACCION",
                "zona", "Machu Picchu",
                "alojamientoZona", "Aguas Calientes",
                "destinoBase", "Cusco"
        );
        return service;
    }

    private Servicio hotel(String id, String stars) {
        Servicio service = new Servicio();
        service.id = id;
        service.nombre = id;
        service.ciudad = "Cusco";
        service.categoria = "HOTEL";
        service.atributosExtra = Map.of("zona", "Aguas Calientes", "estrellas", stars);
        return service;
    }

    private Servicio hotelAt(String id, String city, String zone) {
        Servicio service = hotel(id, "5");
        service.ciudad = city;
        service.atributosExtra = Map.of("zona", zone, "estrellas", "5");
        return service;
    }

    private Servicio route(String id, String category, String origin, String destination,
                           String direction, double price) {
        Servicio service = servicio(id, category, origin, destination, direction, price);
        service.ciudad = "Cusco";
        if ("VEHICULO".equals(category)) {
            service.atributosExtra.put("nivelServicio", "PREMIUM");
            service.capacidadMaxima = 40;
        }
        return service;
    }

    private Servicio servicio(String id, String categoria, String origen, String destino,
                              String sentido, double precio) {
        Servicio servicio = new Servicio();
        servicio.id = id;
        servicio.categoria = categoria;
        servicio.precio = precio;
        servicio.atributosExtra = new HashMap<>(Map.of(
                "origen", origen,
                "destinoTramo", destino,
                "sentido", sentido
        ));
        return servicio;
    }
}

package com.example.demo.service;

import com.example.demo.dto.CategoriaServicio;
import com.example.demo.dto.CalidadServicioRepository;
import com.example.demo.dto.JsonServicioRepository;
import com.example.demo.dto.ServicioMaestro;
import com.example.demo.model.Parametros;
import com.example.demo.model.PedidoEstructurado;
import com.example.demo.model.Servicio;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItinerarioServiceTest {

    @Test
    void exponeElMotivoCuandoNoHayServiciosCandidatos() {
        JsonServicioRepository repository = mock(JsonServicioRepository.class);
        PedidoLlmService pedidoLlmService = mock(PedidoLlmService.class);
        RdfService rdfService = mock(RdfService.class);
        CalidadServicioRepository quality = mock(CalidadServicioRepository.class);
        when(repository.findAll()).thenReturn(List.of());
        when(rdfService.consultarCandidatos(any())).thenReturn(List.of());

        PedidoEstructurado pedido = new PedidoEstructurado();
        pedido.destinos = List.of("Cusco");
        when(pedidoLlmService.extraer(anyString())).thenReturn(pedido);

        ItinerarioService service = new ItinerarioService(
                rdfService, new GraphService(quality), repository, pedidoLlmService);

        var response = service.generar("Cusco");

        assertTrue(response.advertencias().stream()
                .anyMatch(m -> m.contains("No hay servicios candidatos")));
    }

    @Test
    void combinaElAtractivoConSuEntradaEnLaRuta() {
        JsonServicioRepository repository = mock(JsonServicioRepository.class);
        PedidoLlmService pedidoLlmService = mock(PedidoLlmService.class);
        RdfService rdfService = mock(RdfService.class);
        CalidadServicioRepository calidadRepository = mock(CalidadServicioRepository.class);

        ServicioMaestro atraccion = maestro("PUN-046", "Machu Picchu", BigDecimal.ZERO,
                Duration.ofMinutes(180), Map.of(
                        "rol", "ATRACCION",
                        "entradaId", "ENT-001",
                        "zona", "Machu Picchu",
                        "destinoBase", "Cusco"));
        ServicioMaestro entrada = maestro("ENT-001", "Entrada Machu Picchu",
                BigDecimal.valueOf(80), Duration.ZERO,
                Map.of("rol", "ENTRADA", "atraccionId", "PUN-046"));
        when(repository.findAll()).thenReturn(List.of(atraccion, entrada));

        PedidoEstructurado pedido = new PedidoEstructurado();
        pedido.destinos = List.of("Cusco");
        pedido.lugaresDeseados = List.of("Machu Picchu");
        pedido.presupuestoMaximo = 500.0;
        when(pedidoLlmService.extraer(anyString())).thenReturn(pedido);
        when(rdfService.consultarCandidatos(any())).thenReturn(List.of(
                candidato(atraccion, 0, 180),
                candidato(entrada, 80, 0),
                route("ida", "TREN", "Cusco", "Machu Picchu", "ida"),
                route("vuelta", "TREN", "Machu Picchu", "Cusco", "vuelta")));

        ItinerarioService service = new ItinerarioService(
                rdfService, new GraphService(calidadRepository), repository, pedidoLlmService);

        var response = service.generar("Visitar Machu Picchu");

        ArgumentCaptor<Parametros> parametros = ArgumentCaptor.forClass(Parametros.class);
        verify(rdfService).consultarCandidatos(parametros.capture());
        assertEquals(1, parametros.getValue().cantidadPasajeros);

        var ruta = response.rutas().get(0);
        assertEquals(3, ruta.servicios().size());
        Servicio selectedAttraction = ruta.servicios().stream()
                .filter(s -> "Machu Picchu".equals(s.nombre)).findFirst().orElseThrow();
        assertEquals(80, selectedAttraction.precio);
        assertEquals(180, selectedAttraction.duracionMin);
        assertEquals(80, ruta.costoTotal());
        assertEquals(180, ruta.duracionTotalMin());
    }

    @Test
    void traduceLasNochesDelAtractivoAlaZonaDelHotelYAplicaCalidadPremium() {
        JsonServicioRepository repository = mock(JsonServicioRepository.class);
        PedidoLlmService pedidoLlmService = mock(PedidoLlmService.class);
        RdfService rdfService = mock(RdfService.class);
        CalidadServicioRepository calidadRepository = mock(CalidadServicioRepository.class);
        when(calidadRepository.criterios("PREMIUM", "HOTEL"))
                .thenReturn(Map.of("estrellas", "5"));
        when(calidadRepository.criterios("PREMIUM", "VEHICULO"))
                .thenReturn(Map.of("nivelServicio", "PREMIUM"));

        ServicioMaestro attraction = maestro("PUN-046", "Machu Picchu", BigDecimal.ZERO,
                Duration.ofMinutes(180), Map.of(
                        "rol", "ATRACCION",
                        "zona", "Machu Picchu",
                        "alojamientoZona", "Aguas Calientes",
                        "destinoBase", "Cusco"));
        ServicioMaestro hotel = new ServicioMaestro("HOT-047", "Hotel 5 estrellas",
                CategoriaServicio.HOTEL, "Cusco", null, BigDecimal.valueOf(700),
                null, null, Duration.ZERO, List.of(), "Aguas Calientes",
                null, null, null, null, Map.of("zona", "Aguas Calientes", "estrellas", "5"));
        when(repository.findAll()).thenReturn(List.of(attraction, hotel));

        PedidoEstructurado pedido = new PedidoEstructurado();
        pedido.destinos = List.of("Cusco");
        pedido.lugaresDeseados = List.of("Machu Picchu");
        pedido.nochesPorLugar = Map.of("Machu Picchu", 1);
        pedido.calidadServicio = "5 estrellas";
        pedido.hotelEstrellas = 5;
        pedido.presupuestoMaximo = 2000.0;
        when(pedidoLlmService.extraer(anyString())).thenReturn(pedido);
        when(rdfService.consultarCandidatos(any())).thenReturn(List.of(
                candidato(attraction, 0, 180),
                candidato(hotel, 700, 0),
                route("cusco-ac", "TREN", "Cusco", "Aguas Calientes", "ida"),
                route("ac-mp", "VEHICULO", "Aguas Calientes", "Machu Picchu", "ida"),
                route("mp-ac", "VEHICULO", "Machu Picchu", "Aguas Calientes", "vuelta"),
                route("ac-cusco", "TREN", "Aguas Calientes", "Cusco", "vuelta")));

        ItinerarioService service = new ItinerarioService(
                rdfService, new GraphService(calidadRepository), repository, pedidoLlmService);

        var route = service.generar("Cusco y Machu Picchu, una noche, hoteles premium")
                .rutas().get(0);

        Servicio selectedHotel = route.servicios().stream()
                .filter(s -> "HOTEL".equals(s.categoria))
                .findFirst().orElseThrow();
        assertEquals(1, selectedHotel.nochesAlojamiento);
        assertEquals(700, route.costoTotal());
    }

    @Test
    void aplicaNochesYCalidadPremiumEnCadaParadaDelPedido() {
        JsonServicioRepository repository = mock(JsonServicioRepository.class);
        PedidoLlmService pedidoLlmService = mock(PedidoLlmService.class);
        RdfService rdfService = mock(RdfService.class);
        CalidadServicioRepository calidadRepository = mock(CalidadServicioRepository.class);
        when(calidadRepository.criterios("PREMIUM", "HOTEL"))
                .thenReturn(Map.of("estrellas", "5"));
        when(calidadRepository.criterios("PREMIUM", "VEHICULO"))
                .thenReturn(Map.of("nivelServicio", "PREMIUM"));

        ServicioMaestro attraction = maestro("PUN-046", "Machu Picchu", BigDecimal.ZERO,
                Duration.ofMinutes(180), Map.of(
                        "rol", "ATRACCION",
                        "zona", "Machu Picchu",
                        "alojamientoZona", "Aguas Calientes",
                        "destinoBase", "Cusco"));
        List<ServicioMaestro> hotels = List.of(
                hotel("HOT-LIM", "Lima", "Miraflores", 100),
                hotel("HOT-ARE", "Arequipa", "Centro", 200),
                hotel("HOT-CUS", "Cusco", "Centro", 300),
                hotel("HOT-MP", "Cusco", "Aguas Calientes", 400));
        List<ServicioMaestro> catalog = new java.util.ArrayList<>(hotels);
        catalog.add(attraction);
        when(repository.findAll()).thenReturn(catalog);

        PedidoEstructurado pedido = new PedidoEstructurado();
        pedido.destinos = List.of("Lima", "Arequipa", "Cusco");
        pedido.lugaresDeseados = List.of("Machu Picchu");
        pedido.nochesPorLugar = Map.of(
                "Lima", 2,
                "Arequipa", 4,
                "Cusco", 5,
                "Machu Picchu", 1);
        pedido.calidadServicio = "PREMIUM";
        pedido.hotelEstrellas = 5;
        pedido.presupuestoMaximo = 10000.0;
        pedido.duracionDias = 12;
        when(pedidoLlmService.extraer(anyString())).thenReturn(pedido);
        List<Servicio> candidates = new java.util.ArrayList<>();
        for (ServicioMaestro hotel : hotels) candidates.add(candidato(hotel, hotel.precio().doubleValue(), 0));
        candidates.add(candidato(attraction, 0, 180));
        candidates.add(route("flight-lima-arequipa", "AVION", "Lima", "Arequipa", "ida"));
        Servicio busArequipaCusco = route(
                "bus-arequipa-cusco", "VEHICULO", "Arequipa", "Cusco", "ida");
        busArequipaCusco.atributosExtra.remove("nivelServicio");
        busArequipaCusco.atributosExtra.put("tipoServicio", "TRASLADO");
        busArequipaCusco.atributosExtra.put("tipoVehiculo", "BUS");
        candidates.add(busArequipaCusco);
        candidates.add(route("cusco-ac", "TREN", "Cusco", "Aguas Calientes", "ida"));
        candidates.add(route("ac-mp", "VEHICULO", "Aguas Calientes", "Machu Picchu", "ida"));
        candidates.add(route("mp-ac", "VEHICULO", "Machu Picchu", "Aguas Calientes", "vuelta"));
        candidates.add(route("ac-cusco", "TREN", "Aguas Calientes", "Cusco", "vuelta"));
        when(rdfService.consultarCandidatos(any())).thenReturn(candidates);

        ItinerarioService service = new ItinerarioService(
                rdfService, new GraphService(calidadRepository), repository, pedidoLlmService);

        var response = service.generar(
                "Lima 2 noches, Arequipa 4, Cusco 5, Machu Picchu 1; hoteles 5 estrellas");
        var route = response.rutas().get(0);

        Map<String, Integer> nightsByHotel = new HashMap<>();
        route.servicios().stream()
                .filter(s -> "HOTEL".equals(s.categoria))
                .forEach(s -> nightsByHotel.put(s.id, s.nochesAlojamiento));
        assertEquals(Map.of("HOT-LIM", 2, "HOT-ARE", 4, "HOT-CUS", 5, "HOT-MP", 1),
                nightsByHotel);
        assertTrue(route.servicios().stream()
                .filter(s -> "HOTEL".equals(s.categoria))
                .allMatch(s -> "12:00".equals(s.apertura) && "10:00".equals(s.cierre)));
        assertTrue(route.servicios().stream().anyMatch(s -> "flight-lima-arequipa".equals(s.id)));
        assertTrue(route.servicios().stream().anyMatch(s -> "bus-arequipa-cusco".equals(s.id)));
        assertTrue(response.advertencias().stream()
                .noneMatch(m -> m.contains("12 noches")));
        assertEquals(2900, route.costoTotal());
    }

    private ServicioMaestro maestro(String id, String nombre, BigDecimal precio,
                                    Duration duracion, Map<String, String> atributos) {
        return new ServicioMaestro(id, nombre, CategoriaServicio.PUNTO_HISTORICO,
                "Cusco", null, precio, null, null, duracion, List.of(), null,
                null, null, null, null, atributos);
    }

    private ServicioMaestro hotel(String id, String destino, String zona, double price) {
        return new ServicioMaestro(id, "Hotel " + id, CategoriaServicio.HOTEL,
                destino, null, BigDecimal.valueOf(price), LocalTime.NOON, LocalTime.of(10, 0), Duration.ZERO,
                List.of(), zona, null, null, null, null,
                Map.of("zona", zona, "estrellas", "5"));
    }

    private Servicio candidato(ServicioMaestro maestro, double precio, int duracion) {
        Servicio servicio = new Servicio();
        servicio.id = maestro.id();
        servicio.nombre = maestro.nombre();
        servicio.ciudad = maestro.destino();
        servicio.precio = precio;
        servicio.duracionMin = duracion;
        servicio.categoria = maestro.categoria().name();
        servicio.atributosExtra = new HashMap<>();
        return servicio;
    }

    private Servicio route(String id, String category, String origin, String destination,
                           String direction) {
        Servicio service = new Servicio();
        service.id = id;
        service.ciudad = "Cusco";
        service.categoria = category;
        service.atributosExtra = new HashMap<>(Map.of(
                "origen", origin,
                "destinoTramo", destination,
                "sentido", direction
        ));
        if ("VEHICULO".equals(category)) {
            service.atributosExtra.put("nivelServicio", "PREMIUM");
            service.capacidadMaxima = 40;
        }
        return service;
    }
}

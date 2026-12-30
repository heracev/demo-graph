package com.example.demo.service;

import com.example.demo.dto.CategoriaServicio;
import com.example.demo.dto.JsonServicioRepository;
import com.example.demo.dto.ServicioMaestro;
import com.example.demo.model.PedidoEstructurado;
import com.example.demo.model.Servicio;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItinerarioServiceTest {

    @Test
    void combinaElAtractivoConSuEntradaEnLaRuta() {
        JsonServicioRepository repository = mock(JsonServicioRepository.class);
        PedidoLlmService pedidoLlmService = mock(PedidoLlmService.class);
        RdfService rdfService = mock(RdfService.class);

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
                candidato(entrada, 80, 0)));

        ItinerarioService service = new ItinerarioService(
                rdfService, new GraphService(), repository, pedidoLlmService);

        var response = service.generar("Visitar Machu Picchu");

        var ruta = response.rutas().get(0);
        assertEquals(1, ruta.servicios().size());
        assertEquals("Machu Picchu", ruta.servicios().get(0).nombre);
        assertEquals(80, ruta.servicios().get(0).precio);
        assertEquals(180, ruta.servicios().get(0).duracionMin);
        assertEquals(80, ruta.costoTotal());
        assertEquals(180, ruta.duracionTotalMin());
    }

    private ServicioMaestro maestro(String id, String nombre, BigDecimal precio,
                                    Duration duracion, Map<String, String> atributos) {
        return new ServicioMaestro(id, nombre, CategoriaServicio.PUNTO_HISTORICO,
                "Cusco", null, precio, null, null, duracion, List.of(), null,
                null, null, null, null, atributos);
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
}

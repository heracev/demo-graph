package com.example.demo.service;

import com.example.demo.dto.JsonServicioRepository;
import com.example.demo.dto.ServicioMaestro;
import com.example.demo.model.ItinerarioResponse;
import com.example.demo.model.Parametros;
import com.example.demo.model.PedidoEstructurado;
import com.example.demo.model.Servicio;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ItinerarioService {

    private static final Logger log = LoggerFactory.getLogger(ItinerarioService.class);

    private final RdfService rdfService;
    private final GraphService graphService;
    private final JsonServicioRepository servicioRepository;
    private final PedidoLlmService pedidoLlmService;

    public ItinerarioService(RdfService rdfService,
                             GraphService graphService,
                             JsonServicioRepository servicioRepository,
                             PedidoLlmService pedidoLlmService) {
        this.rdfService = rdfService;
        this.graphService = graphService;
        this.servicioRepository = servicioRepository;
        this.pedidoLlmService = pedidoLlmService;

    }

    public ItinerarioResponse generar(String texto) {
        var todosMaestro = servicioRepository.findAll();
        log.info("Total servicios en repo: {}", todosMaestro.size());

        //Parametros p = parsearTexto(texto);
        PedidoEstructurado pedido = pedidoLlmService.extraer(texto);
        Parametros p = new Parametros();

        p.destinos = pedido.destinos != null
                ? pedido.destinos.stream()
                .map(ItinerarioService::capitalizar)
                .collect(Collectors.toCollection(ArrayList::new))
                : new ArrayList<>();

        if (pedido.destinos != null) {
            for (String solicitado : pedido.destinos) {
                if (solicitado == null) continue;
                for (ServicioMaestro maestro : todosMaestro) {
                    boolean coincideAtraccion = maestro.nombre() != null
                            && maestro.nombre().equalsIgnoreCase(solicitado.trim());
                    boolean marcadaComoAtraccion = maestro.atributosExtra() != null
                            && "ATRACCION".equalsIgnoreCase(
                                    maestro.atributosExtra().getOrDefault("rol", ""));
                    if (coincideAtraccion && marcadaComoAtraccion) {
                        p.destinos.removeIf(d -> d.equalsIgnoreCase(solicitado));
                        if (!p.destinos.stream().anyMatch(
                                d -> d.equalsIgnoreCase(maestro.destino()))) {
                            p.destinos.add(capitalizar(maestro.destino()));
                        }
                        if (pedido.lugaresDeseados == null) {
                            pedido.lugaresDeseados = new ArrayList<>();
                        }
                        if (pedido.lugaresDeseados.stream().noneMatch(
                                l -> l != null && l.equalsIgnoreCase(maestro.nombre()))) {
                            pedido.lugaresDeseados.add(maestro.nombre());
                        }
                        if (maestro.atributosExtra().get("zona") != null) {
                            if (pedido.zonas == null) pedido.zonas = new ArrayList<>();
                            if (pedido.zonas.stream().noneMatch(
                                    z -> z.equalsIgnoreCase(maestro.atributosExtra().get("zona")))) {
                                pedido.zonas.add(maestro.atributosExtra().get("zona"));
                            }
                        }
                    }
                }
            }
        }

        p.presupuestoMax = pedido.presupuestoMaximo != null
                && pedido.presupuestoMaximo > 0
                ? pedido.presupuestoMaximo
                : 100000;

        p.duracionMaxMin = pedido.duracionDias != null
                && pedido.duracionDias > 0
                ? pedido.duracionDias * 1000
                : 1000;
        p.zonas = pedido.zonas != null ? pedido.zonas : new ArrayList<>();
        p.nochesPorZona = mapearNochesPorZona(pedido.nochesPorLugar, todosMaestro);
        p.calidadServicio = normalizarCalidadServicio(pedido.calidadServicio);
        p.hotelEstrellas = pedido.hotelEstrellas;
        p.cantidadPasajeros = pedido.adultos == null
                ? 1
                : Math.max(0, pedido.adultos);
        p.idioma = pedido.idiomaGuia;
        p.preferencias = pedido.lugaresDeseados != null
                ? pedido.lugaresDeseados.stream().map(String::toLowerCase).toList()
                : new ArrayList<>();


        log.info("Parámetros: destinos={}, noches={}, calidad={}, estrellasHotel={}, idioma={}, presupuesto={}",
                p.destinos, p.nochesPorZona, p.calidadServicio, p.hotelEstrellas,
                p.idioma, p.presupuestoMax);

        List<Servicio> candidatos = new ArrayList<>(rdfService.consultarCandidatos(p));

        Map<String, ServicioMaestro> maestroPorId = todosMaestro.stream()
                .collect(Collectors.toMap(ServicioMaestro::id, x -> x, (a, b) -> a));

        for (Servicio s : candidatos) {
            ServicioMaestro m = maestroPorId.get(s.id);
            if (m != null) {
                s.descripcion = m.descripcion();
                s.apertura = m.apertura() == null ? null : m.apertura().toString();
                s.cierre = m.cierre() == null ? null : m.cierre().toString();
                if (m.atributosExtra() != null) {
                    if (s.atributosExtra == null) s.atributosExtra = new HashMap<>();
                    for (var entry : m.atributosExtra().entrySet()) {
                        s.atributosExtra.putIfAbsent(entry.getKey(), entry.getValue());
                    }
                }
            }
        }

        unificarAtractivosConEntradas(candidatos, todosMaestro, maestroPorId, p.presupuestoMax);

        log.info("Candidatos: {}", candidatos.size());



        List<List<String>> rutas = graphService.generarPropuestas(candidatos, p, 2);
        log.info("Rutas: {}", rutas.size());

        Map<String, Servicio> mapa = candidatos.stream()
                .collect(Collectors.toMap(s -> s.id, s -> s, (a, b) -> a));

        List<ItinerarioResponse.Ruta> rutasEnriquecidas = new ArrayList<>();
        for (List<String> rutaIds : rutas) {
            List<Servicio> serviciosRuta = rutaIds.stream()
                    .map(mapa::get)
                    .filter(Objects::nonNull)
                    .toList();
            if (serviciosRuta.isEmpty()) continue;

            for (Servicio servicio : serviciosRuta) {
                if ("HOTEL".equalsIgnoreCase(servicio.categoria)) {
                    servicio.nochesAlojamiento = nochesParaHotel(servicio, p);
                }
            }
            double costo = serviciosRuta.stream()
                    .mapToDouble(s -> s.precio * multiplicadorNoches(s))
                    .sum();
            int duracion = serviciosRuta.stream().mapToInt(s -> s.duracionMin).sum();

            rutasEnriquecidas.add(new ItinerarioResponse.Ruta(
                    serviciosRuta, costo, duracion, String.join(", ", p.destinos)));
        }

        List<String> advertencias = new ArrayList<>();
        for (ItinerarioResponse.Ruta r : rutasEnriquecidas) {
            if (p.presupuestoMax > 0 && r.costoTotal() > p.presupuestoMax) {
                advertencias.add("Una ruta cuesta S/ " + r.costoTotal()
                        + " y excede el presupuesto S/ " + p.presupuestoMax);
            }
            if (p.duracionMaxMin > 0 && r.duracionTotalMin() > p.duracionMaxMin) {
                advertencias.add("Una ruta dura " + r.duracionTotalMin()
                        + " min y excede el máximo de " + p.duracionMaxMin + " min");
            }
        }
        if (rutasEnriquecidas.isEmpty()) {
            advertencias.addAll(graphService.diagnosticarPropuestas(candidatos, p));
        } else if (rutasEnriquecidas.size() < 2) {
            advertencias.add("Solo se pudo generar " + rutasEnriquecidas.size()
                    + " propuesta(s); no hay suficientes alternativas completas.");
        }
        int nochesSolicitadas = pedido.nochesPorLugar == null ? 0
                : pedido.nochesPorLugar.values().stream()
                .filter(Objects::nonNull).filter(n -> n > 0)
                .mapToInt(Integer::intValue).sum();
        if (pedido.duracionDias != null && nochesSolicitadas > 0
                && pedido.duracionDias < nochesSolicitadas) {
            advertencias.add("El pedido indica " + nochesSolicitadas + " noches, pero "
                    + "duracionDias es " + pedido.duracionDias + ".");
        }

        return new ItinerarioResponse(rutasEnriquecidas, advertencias);
    }

    private Map<String, Integer> mapearNochesPorZona(Map<String, Integer> nochesPorLugar,
                                                      List<ServicioMaestro> servicios) {
        Map<String, Integer> resultado = new HashMap<>();
        if (nochesPorLugar == null) return resultado;

        for (Map.Entry<String, Integer> entry : nochesPorLugar.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) continue;
            String lugar = entry.getKey().trim();
            String zonaHotel = servicios.stream()
                    .filter(s -> s.nombre() != null && s.nombre().equalsIgnoreCase(lugar))
                    .filter(s -> s.atributosExtra() != null
                            && "ATRACCION".equalsIgnoreCase(
                                    s.atributosExtra().getOrDefault("rol", "")))
                    .map(s -> s.atributosExtra().get("alojamientoZona"))
                    .filter(Objects::nonNull)
                    .filter(z -> !z.isBlank())
                    .findFirst()
                    .orElse(lugar);
            resultado.merge(zonaHotel, entry.getValue(), Integer::sum);
        }
        return resultado;
    }

    private String normalizarCalidadServicio(String calidad) {
        if (calidad == null || calidad.isBlank()) return null;
        String normalizada = java.text.Normalizer.normalize(
                        calidad.trim().toUpperCase(Locale.ROOT),
                        java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ");
        return switch (normalizada) {
            case "PREMIUM", "5 ESTRELLA", "5 ESTRELLAS", "CINCO ESTRELLAS",
                    "5 TENEDORES", "CINCO TENEDORES", "LUJO" -> "PREMIUM";
            case "ESTANDAR", "4 ESTRELLA", "4 ESTRELLAS", "CUATRO ESTRELLAS" ->
                    "ESTANDAR";
            case "ECONOMICO", "3 ESTRELLA", "3 ESTRELLAS", "TRES ESTRELLAS" ->
                    "ECONOMICO";
            default -> calidad.trim();
        };
    }

    private int nochesParaHotel(Servicio servicio, Parametros p) {
        String zona = servicio.atributosExtra == null
                ? null : servicio.atributosExtra.get("zona");
        int nochesZona = nochesEn(p.nochesPorZona, zona);
        return nochesZona > 0 ? nochesZona : nochesEn(p.nochesPorZona, servicio.ciudad);
    }

    private int nochesEn(Map<String, Integer> nochesPorZona, String lugar) {
        if (nochesPorZona == null || lugar == null) return 0;
        return nochesPorZona.entrySet().stream()
                .filter(entry -> entry.getKey() != null
                        && entry.getKey().equalsIgnoreCase(lugar.trim()))
                .map(Map.Entry::getValue)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
    }

    private double multiplicadorNoches(Servicio servicio) {
        return "HOTEL".equalsIgnoreCase(servicio.categoria)
                ? Math.max(1, servicio.nochesAlojamiento == null
                        ? 1 : servicio.nochesAlojamiento)
                : 1;
    }

    private void unificarAtractivosConEntradas(List<Servicio> candidatos,
                                                List<ServicioMaestro> todosMaestro,
                                                Map<String, ServicioMaestro> maestroPorId,
                                                double presupuestoMax) {
        Map<String, ServicioMaestro> entradaPorAtraccion = new HashMap<>();
        for (ServicioMaestro atraccion : todosMaestro) {
            if (atraccion.atributosExtra() == null
                    || !"ATRACCION".equalsIgnoreCase(
                            atraccion.atributosExtra().getOrDefault("rol", ""))) {
                continue;
            }

            String entradaId = atraccion.atributosExtra().get("entradaId");
            ServicioMaestro entrada = entradaId == null ? null : maestroPorId.get(entradaId);
            if (entrada == null || entrada.atributosExtra() == null
                    || !"ENTRADA".equalsIgnoreCase(
                            entrada.atributosExtra().getOrDefault("rol", ""))) {
                entrada = todosMaestro.stream()
                        .filter(s -> s.atributosExtra() != null)
                        .filter(s -> "ENTRADA".equalsIgnoreCase(
                                s.atributosExtra().getOrDefault("rol", "")))
                        .filter(s -> atraccion.id().equals(
                                s.atributosExtra().get("atraccionId")))
                        .findFirst()
                        .orElse(null);
            }

            if (entrada != null) entradaPorAtraccion.put(atraccion.id(), entrada);
        }

        Set<String> entradasRelacionadas = new HashSet<>();
        entradaPorAtraccion.forEach((atraccionId, entrada) -> {
            entradasRelacionadas.add(entrada.id());
            Servicio servicioAtraccion = candidatos.stream()
                    .filter(s -> atraccionId.equals(s.id))
                    .findFirst()
                    .orElse(null);
            if (servicioAtraccion != null) {
                servicioAtraccion.precio += entrada.precio() == null
                        ? 0 : entrada.precio().doubleValue();
                servicioAtraccion.duracionMin += entrada.duracionVisita() == null
                        ? 0 : (int) entrada.duracionVisita().toMinutes();
            }
        });

        candidatos.removeIf(s -> entradasRelacionadas.contains(s.id));
        candidatos.removeIf(s -> s.precio > presupuestoMax);
    }


    public static String capitalizar(String texto) {
        if (texto == null || texto.isEmpty()) return texto;
        return texto.substring(0, 1).toUpperCase() + texto.substring(1).toLowerCase();
    }

    private int levenshtein(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int costo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(
                        Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + costo
                );
            }
        }
        return dp[a.length()][b.length()];
    }
}
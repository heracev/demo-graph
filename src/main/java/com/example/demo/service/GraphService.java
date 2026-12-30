package com.example.demo.service;

import com.example.demo.dto.CalidadServicioRepository;
import com.example.demo.model.Parametros;
import com.example.demo.model.Servicio;
import org.jgrapht.Graph;
import org.jgrapht.alg.shortestpath.DijkstraShortestPath;
import org.jgrapht.graph.DefaultWeightedEdge;
import org.jgrapht.graph.DirectedWeightedMultigraph;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class GraphService {

    private final CalidadServicioRepository calidadServicioRepository;

    public GraphService(CalidadServicioRepository calidadServicioRepository) {
        this.calidadServicioRepository = calidadServicioRepository;
    }

    public List<List<String>> generarPropuestas(List<Servicio> candidatos, Parametros p, int cantidad) {
        if (p == null || p.destinos == null || p.destinos.isEmpty() || cantidad <= 0) return List.of();
        if (candidatos == null || candidatos.isEmpty()) return List.of();

        List<String> destinos = p.destinos.stream()
                .filter(Objects::nonNull).map(String::trim)
                .filter(d -> !d.isEmpty()).distinct().toList();
        if (destinos.isEmpty()) return List.of();

        Map<String, List<Servicio>> porDestino = new LinkedHashMap<>();
        for (String destino : destinos) {
            List<Servicio> disponibles = candidatos.stream()
                    .filter(s -> s != null && s.id != null && s.ciudad != null
                            && s.ciudad.trim().equalsIgnoreCase(destino))
                    .toList();
            // No se considera completa una propuesta si falta un destino.
            if (disponibles.isEmpty()) return List.of();
            porDestino.put(destino, disponibles);
        }

        List<List<String>> propuestas = new ArrayList<>();
        for (int variante = 0; variante < cantidad; variante++) {
            LinkedHashSet<String> ids = new LinkedHashSet<>();
            boolean completa = true;
            for (int i = 0; i < destinos.size(); i++) {
                String destino = destinos.get(i);
                List<String> seleccion = seleccionarPorDestino(
                        porDestino.get(destino), destino, p, variante);
                if (seleccion.isEmpty()) {
                    completa = false;
                    break;
                }
                ids.addAll(seleccion);
                if (i + 1 < destinos.size()) {
                    List<String> tramoInterurbano = buscarRuta(candidatos,
                            destino, destinos.get(i + 1), "ida",
                            p.cantidadPasajeros, p.calidadServicio);
                    if (tramoInterurbano.isEmpty()) {
                        completa = false;
                        break;
                    }
                    ids.addAll(tramoInterurbano);
                }
            }
            if (!completa) continue;
            List<String> propuesta = new ArrayList<>(ids);
            if (!propuestas.contains(propuesta)) propuestas.add(propuesta);
        }
        return propuestas;
    }

    public List<String> diagnosticarPropuestas(List<Servicio> candidatos, Parametros p) {
        LinkedHashSet<String> diagnosticos = new LinkedHashSet<>();
        if (p == null || p.destinos == null || p.destinos.isEmpty()) {
            return List.of("No se puede planificar: el pedido no contiene destinos.");
        }

        List<String> destinos = p.destinos.stream()
                .filter(Objects::nonNull).map(String::trim)
                .filter(d -> !d.isEmpty()).distinct().toList();
        if (candidatos == null || candidatos.isEmpty()) {
            return List.of("No hay servicios candidatos para los destinos y filtros solicitados.");
        }

        for (int i = 0; i + 1 < destinos.size(); i++) {
            String origen = destinos.get(i);
            String destino = destinos.get(i + 1);
            if (buscarRuta(candidatos, origen, destino, null,
                    p.cantidadPasajeros, null).isEmpty()) {
                diagnosticos.add("Falta una conexión de transporte en el catálogo entre "
                        + origen + " y " + destino + "; no se puede enlazar ese tramo del viaje.");
            }
        }

        for (String destino : destinos) {
            List<Servicio> serviciosDestino = candidatos.stream()
                    .filter(s -> s != null && s.ciudad != null
                            && s.ciudad.trim().equalsIgnoreCase(destino))
                    .toList();
            if (serviciosDestino.isEmpty()) {
                diagnosticos.add("No hay servicios candidatos para el destino " + destino + ".");
                continue;
            }

            List<Servicio> atracciones = serviciosDestino.stream()
                    .filter(s -> s.atributosExtra != null)
                    .filter(s -> "ATRACCION".equalsIgnoreCase(
                            s.atributosExtra.getOrDefault("rol", "")))
                    .filter(s -> preferencia(s, p))
                    .toList();
            for (Servicio atraccion : atracciones) {
                Map<String, String> attrs = atraccion.atributosExtra;
                String base = attrs.getOrDefault("destinoBase", destino);
                String zona = attrs.getOrDefault("zona", atraccion.nombre);
                String alojamiento = attrs.getOrDefault("alojamientoZona", "");
                if (nochesEn(p, base) > 0) diagnosticarHotel(diagnosticos, serviciosDestino, base, p);
                if (!alojamiento.isBlank() && nochesEn(p, alojamiento) > 0) {
                    diagnosticarTramo(diagnosticos, candidatos, base, alojamiento, "ida", p);
                    diagnosticarHotel(diagnosticos, serviciosDestino, alojamiento, p);
                    diagnosticarTramo(diagnosticos, candidatos, alojamiento, zona, "ida", p);
                } else {
                    diagnosticarTramo(diagnosticos, candidatos, base, zona, "ida", p);
                }
                diagnosticarTramo(diagnosticos, candidatos, zona, base, "vuelta", p);
            }

            if (nochesEn(p, destino) > 0 && atracciones.isEmpty()) {
                diagnosticarHotel(diagnosticos, serviciosDestino, destino, p);
            }
        }

        if (diagnosticos.isEmpty()) {
            diagnosticos.add("No se formó una propuesta con todos los servicios requeridos. "
                    + "Revise disponibilidad, calidad, capacidad y presupuesto.");
        }
        return new ArrayList<>(diagnosticos);
    }

    private void diagnosticarTramo(Set<String> diagnosticos, List<Servicio> servicios,
                                   String origen, String destino, String sentido,
                                   Parametros p) {
        if (origen == null || destino == null
                || origen.trim().equalsIgnoreCase(destino.trim())) return;
        if (!buscarRuta(servicios, origen, destino, sentido,
                p.cantidadPasajeros, p.calidadServicio).isEmpty()) return;

        List<String> rutaSinCalidad = buscarRuta(servicios, origen, destino, sentido,
                p.cantidadPasajeros, null);
        if (!rutaSinCalidad.isEmpty() && p.calidadServicio != null
                && !p.calidadServicio.isBlank()) {
            List<String> incompatibles = rutaSinCalidad.stream()
                    .map(id -> servicios.stream()
                            .filter(s -> id.equals(s.id))
                            .findFirst().orElse(null))
                    .filter(Objects::nonNull)
                    .filter(s -> "VEHICULO".equalsIgnoreCase(s.categoria))
                    .filter(s -> !cumpleCalidad(s, "VEHICULO", p.calidadServicio))
                    .map(s -> s.nombre == null ? s.id : s.nombre + " (" + s.id + ")")
                    .toList();
            diagnosticos.add("El tramo " + origen + " → " + destino + " (" + sentido
                    + ") tiene transporte registrado, pero no cumple calidadServicio="
                    + p.calidadServicio + (incompatibles.isEmpty() ? "." : ": "
                    + String.join(", ", incompatibles) + "."));
        } else {
            diagnosticos.add("No hay una ruta de transporte disponible para el tramo "
                    + origen + " → " + destino + " (" + sentido + ").");
        }
    }

    private void diagnosticarHotel(Set<String> diagnosticos, List<Servicio> servicios,
                                   String zona, Parametros p) {
        List<Servicio> hotelesZona = servicios.stream()
                .filter(s -> "HOTEL".equalsIgnoreCase(s.categoria))
                .filter(s -> s.atributosExtra != null)
                .filter(s -> zona.equalsIgnoreCase(
                        s.atributosExtra.getOrDefault("zona", ""))
                        || (s.ciudad != null && zona.equalsIgnoreCase(s.ciudad)))
                .toList();
        if (!filtrarHoteles(hotelesZona, p).isEmpty()) return;
        diagnosticos.add(hotelesZona.isEmpty()
                ? "No hay hoteles registrados en " + zona + "."
                : "Hay hoteles en " + zona + ", pero ninguno cumple las estrellas y calidad "
                        + "solicitadas.");
    }

    private List<String> seleccionarPorDestino(List<Servicio> servicios, String destino,
                                               Parametros p, int variante) {
        Map<String, List<Servicio>> categorias = servicios.stream()
                .filter(s -> s.categoria != null)
                .collect(Collectors.groupingBy(s -> s.categoria.toUpperCase(Locale.ROOT)));
        LinkedHashSet<String> seleccion = new LinkedHashSet<>();

        List<Servicio> atraccionesSolicitadas = servicios.stream()
                .filter(s -> s.atributosExtra != null)
                .filter(s -> "ATRACCION".equalsIgnoreCase(
                        s.atributosExtra.getOrDefault("rol", "")))
                .filter(s -> preferencia(s, p))
                .toList();

        if (!atraccionesSolicitadas.isEmpty()) {
            return seleccionarExcursion(
                    servicios, destino, atraccionesSolicitadas, p, variante);
        }

        agregarAlternativa(seleccion,
                filtrarCapacidad(
                        filtrarCalidad(categorias.getOrDefault("VEHICULO", List.of()),
                                "VEHICULO", p), p),
                variante);
        List<Servicio> guias = categorias.getOrDefault("GUIA", List.of());
        if (p.idioma != null && !p.idioma.isBlank()) {
            guias = guias.stream().filter(g -> g.atributosExtra != null
                    && Arrays.stream(g.atributosExtra.getOrDefault("idiomas", "").split("[,; ]+"))
                    .anyMatch(i -> i.equalsIgnoreCase(p.idioma))).toList();
        }
        agregarAlternativa(seleccion, guias, variante);

        List<Servicio> atractivos = servicios.stream()
                .filter(s -> Set.of("MUSEO", "IGLESIA", "PUNTO_HISTORICO").contains(
                        s.categoria == null ? "" : s.categoria.toUpperCase(Locale.ROOT)))
                .sorted(Comparator.comparingInt(s -> preferencia(s, p) ? 0 : 1))
                .toList();
        if (!atractivos.isEmpty()) {
            // Mantener un atractivo prioritario y variar el segundo cuando sea posible.
            seleccion.add(atractivos.get(0).id);
            if (atractivos.size() > 1) {
                int indice = 1 + (variante % (atractivos.size() - 1));
                seleccion.add(atractivos.get(indice).id);
            }
        }

        if (nochesEn(p, destino) > 0) {
            List<Servicio> hoteles = filtrarHoteles(
                    categorias.getOrDefault("HOTEL", List.of()), p);
            if (hoteles.isEmpty()) return List.of();
            agregarAlternativa(seleccion, hoteles, variante);
        }

        if (seleccion.isEmpty()) {
            List<Servicio> fallback = servicios.stream()
                    .filter(s -> {
                        if (!"HOTEL".equalsIgnoreCase(s.categoria)) return true;
                        if (nochesEn(p, destino) <= 0) return false;
                        return !filtrarHoteles(List.of(s), p).isEmpty();
                    })
                    .toList();
            agregarAlternativa(seleccion, fallback, variante);
        }
        return new ArrayList<>(seleccion);
    }

    private List<String> seleccionarExcursion(List<Servicio> servicios, String destinoBase,
                                             List<Servicio> atracciones, Parametros p,
                                             int variante) {
        LinkedHashSet<String> seleccion = new LinkedHashSet<>();

        agregarAlternativa(seleccion, filtrarCapacidad(filtrarCalidad(
                servicios.stream()
                        .filter(s -> "VEHICULO".equalsIgnoreCase(s.categoria))
                        .toList(),
                "VEHICULO", p), p), variante);

        List<Servicio> guias = servicios.stream()
                .filter(s -> "GUIA".equalsIgnoreCase(s.categoria)).toList();
        if (p.idioma != null && !p.idioma.isBlank()) {
            guias = guias.stream().filter(g -> g.atributosExtra != null
                    && Arrays.stream(g.atributosExtra.getOrDefault("idiomas", "").split("[,; ]+"))
                    .anyMatch(i -> i.equalsIgnoreCase(p.idioma))).toList();
        }
        agregarAlternativa(seleccion, guias, variante);

        for (Servicio atraccion : atracciones) {
            Map<String, String> attrs = atraccion.atributosExtra;
            String zonaAtraccion = attrs.getOrDefault("zona", atraccion.nombre);
            String alojamientoZona = attrs.getOrDefault("alojamientoZona", "");

            if (nochesEn(p, destinoBase) > 0) {
                if (!agregarHotelZona(seleccion, servicios, destinoBase, p, variante)) {
                    return List.of();
                }
            }

            if (!alojamientoZona.isBlank() && nochesEn(p, alojamientoZona) > 0) {
                List<String> rutaAlAlojamiento = rutaRequerida(servicios, destinoBase,
                        alojamientoZona, "ida", p);
                if (rutaAlAlojamiento == null) return List.of();
                seleccion.addAll(rutaAlAlojamiento);
                if (!agregarHotelZona(seleccion, servicios, alojamientoZona, p, variante)) {
                    return List.of();
                }
                List<String> rutaAlAtractivo = rutaRequerida(servicios, alojamientoZona,
                        zonaAtraccion, "ida", p);
                if (rutaAlAtractivo == null) return List.of();
                seleccion.addAll(rutaAlAtractivo);
            } else {
                List<String> rutaAlAtractivo = rutaRequerida(servicios, destinoBase,
                        zonaAtraccion, "ida", p);
                if (rutaAlAtractivo == null) return List.of();
                seleccion.addAll(rutaAlAtractivo);
            }

            seleccion.add(atraccion.id);

            List<String> rutaDeRegreso = rutaRequerida(servicios, zonaAtraccion,
                    destinoBase, "vuelta", p);
            if (rutaDeRegreso == null) return List.of();
            seleccion.addAll(rutaDeRegreso);
        }

        return new ArrayList<>(seleccion);
    }

    private List<String> rutaRequerida(List<Servicio> servicios, String origen, String destino,
                                       String sentido, Parametros p) {
        if (origen == null || destino == null) return null;
        if (origen.trim().equalsIgnoreCase(destino.trim())) return List.of();
        List<String> ruta = buscarRuta(servicios, origen, destino, sentido,
                p.cantidadPasajeros, p.calidadServicio);
        return ruta.isEmpty() ? null : ruta;
    }

    private boolean agregarHotelZona(Set<String> ids, List<Servicio> servicios, String zona,
                                     Parametros p, int variante) {
        if (nochesEn(p, zona) <= 0) return true;

        List<Servicio> hoteles = filtrarHoteles(servicios.stream()
                .filter(s -> "HOTEL".equalsIgnoreCase(s.categoria))
                .filter(s -> s.atributosExtra != null)
                .filter(s -> zona.equalsIgnoreCase(
                        s.atributosExtra.getOrDefault("zona", ""))
                        || (s.ciudad != null && zona.equalsIgnoreCase(s.ciudad)))
                .toList(), p);
        if (hoteles.isEmpty()) return false;
        agregarAlternativa(ids, hoteles, variante);
        return true;
    }

    private List<Servicio> filtrarHoteles(List<Servicio> hoteles, Parametros p) {
        List<Servicio> resultado = filtrarCalidad(hoteles, "HOTEL", p);
        if (p.hotelEstrellas == null) return resultado;
        return resultado.stream()
                .filter(s -> s.atributosExtra != null
                        && String.valueOf(p.hotelEstrellas).equals(
                                s.atributosExtra.get("estrellas")))
                .toList();
    }

    private List<Servicio> filtrarCapacidad(List<Servicio> servicios, Parametros p) {
        if (p.cantidadPasajeros <= 0) return servicios;
        return servicios.stream()
                .filter(s -> s.capacidadMaxima == null
                        || s.capacidadMaxima >= p.cantidadPasajeros)
                .toList();
    }

    private List<Servicio> filtrarCalidad(List<Servicio> servicios, String categoria,
                                          Parametros p) {
        if (p.calidadServicio == null || p.calidadServicio.isBlank()) return servicios;
        return servicios.stream()
                .filter(s -> cumpleCalidad(s, categoria, p.calidadServicio))
                .toList();
    }

    private boolean cumpleCalidad(Servicio servicio, String categoria, String calidad) {
        Map<String, String> criterios = calidadServicioRepository.criterios(calidad, categoria);
        if (criterios.isEmpty()) return true;
        if (servicio.atributosExtra == null) return false;
        return criterios.entrySet().stream().allMatch(entry ->
                entry.getValue().equalsIgnoreCase(
                        servicio.atributosExtra.getOrDefault(entry.getKey(), "")));
    }

    private int nochesEn(Parametros p, String lugar) {
        if (p.nochesPorZona == null || lugar == null) return 0;
        return p.nochesPorZona.entrySet().stream()
                .filter(entry -> entry.getKey() != null
                        && entry.getKey().equalsIgnoreCase(lugar.trim()))
                .map(Map.Entry::getValue)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
    }

    List<String> buscarRuta(List<Servicio> servicios, String origen, String destino,
                            String sentido) {
        return buscarRuta(servicios, origen, destino, sentido, 0, null);
    }

    private List<String> buscarRuta(List<Servicio> servicios, String origen, String destino,
                                    String sentido, int cantidadPasajeros,
                                    String calidadServicio) {
        if (origen == null || destino == null) return List.of();

        Graph<String, DefaultWeightedEdge> grafo =
                new DirectedWeightedMultigraph<>(DefaultWeightedEdge.class);
        Map<DefaultWeightedEdge, Servicio> servicioPorArista = new HashMap<>();
        for (Servicio s : servicios) {
            if (s.atributosExtra == null) continue;
            String categoria = s.categoria == null
                    ? "" : s.categoria.toUpperCase(Locale.ROOT);
            if (!Set.of("TREN", "BUS", "TRASLADO", "VEHICULO", "AVION", "TRANSPORTE")
                    .contains(categoria)) continue;
            if ("VEHICULO".equals(categoria) && !esTrasladoFijoEnBus(s)
                    && !cumpleCalidad(s, "VEHICULO", calidadServicio)) continue;

            String sentidoServicio = s.atributosExtra.getOrDefault("sentido", "");
            if (sentido != null && !sentido.isBlank() && !sentidoServicio.isBlank()
                    && !sentido.equalsIgnoreCase(sentidoServicio)) continue;

            String origenServicio = s.atributosExtra.getOrDefault("origen", "");
            String destinoServicio = s.atributosExtra.getOrDefault("destinoTramo", "");
            if (origenServicio.isBlank() || destinoServicio.isBlank()) continue;
            if (cantidadPasajeros > 0 && s.capacidadMaxima != null
                    && s.capacidadMaxima < cantidadPasajeros) continue;
            grafo.addVertex(origenServicio);
            grafo.addVertex(destinoServicio);
            DefaultWeightedEdge arista = grafo.addEdge(origenServicio, destinoServicio);
            if (arista == null) continue;
            grafo.setEdgeWeight(arista, s.precio);
            servicioPorArista.put(arista, s);
        }

        String inicio = origen.trim();
        String fin = destino.trim();
        if (inicio.equalsIgnoreCase(fin)) return List.of();

        String inicioCanonico = grafo.vertexSet().stream()
                .filter(v -> v.equalsIgnoreCase(inicio)).findFirst().orElse(null);
        String finCanonico = grafo.vertexSet().stream()
                .filter(v -> v.equalsIgnoreCase(fin)).findFirst().orElse(null);
        if (inicioCanonico == null || finCanonico == null) return List.of();

        var camino = new DijkstraShortestPath<>(grafo).getPath(inicioCanonico, finCanonico);
        if (camino == null) return List.of();
        return camino.getEdgeList().stream()
                .map(servicioPorArista::get)
                .filter(Objects::nonNull)
                .map(s -> s.id)
                .toList();
    }

    private boolean esTrasladoFijoEnBus(Servicio servicio) {
        if (servicio.atributosExtra == null) return false;
        return "TRASLADO".equalsIgnoreCase(
                servicio.atributosExtra.getOrDefault("tipoServicio", ""))
                && "BUS".equalsIgnoreCase(
                servicio.atributosExtra.getOrDefault("tipoVehiculo", ""));
    }

    private boolean preferencia(Servicio s, Parametros p) {
        if (p.preferencias == null || s.nombre == null) return false;
        String nombre = s.nombre.toLowerCase(Locale.ROOT);
        return p.preferencias.stream().filter(Objects::nonNull)
                .anyMatch(pref -> !pref.isBlank() && nombre.contains(pref.toLowerCase(Locale.ROOT)));
    }

    private void agregarAlternativa(Set<String> ids, List<Servicio> opciones, int variante) {
        if (opciones.isEmpty()) return;
        List<Servicio> ordenadas = opciones.stream()
                .sorted(Comparator.comparingDouble(s -> s.precio)).toList();
        ids.add(ordenadas.get(variante % ordenadas.size()).id);
    }
}

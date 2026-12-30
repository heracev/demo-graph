package com.example.demo.service;

import com.example.demo.model.Parametros;
import com.example.demo.model.Servicio;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class GraphService {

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
            for (Map.Entry<String, List<Servicio>> entry : porDestino.entrySet()) {
                List<String> seleccion = seleccionarPorDestino(
                        entry.getValue(), entry.getKey(), p, variante);
                if (seleccion.isEmpty()) {
                    completa = false;
                    break;
                }
                ids.addAll(seleccion);
            }
            if (!completa) continue;
            List<String> propuesta = new ArrayList<>(ids);
            if (!propuestas.contains(propuesta)) propuestas.add(propuesta);
        }
        return propuestas;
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
            seleccion.addAll(seleccionarExcursion(
                    servicios, destino, atraccionesSolicitadas, p, variante));
            if (!seleccion.isEmpty()) return new ArrayList<>(seleccion);
        }

        agregarAlternativa(seleccion, categorias.getOrDefault("VEHICULO", List.of()), variante);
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

        List<Servicio> hoteles = categorias.getOrDefault("HOTEL", List.of());
        if (p.hotelEstrellas != null) {
            hoteles = hoteles.stream().filter(h -> h.atributosExtra != null
                    && String.valueOf(p.hotelEstrellas).equals(h.atributosExtra.get("estrellas"))).toList();
        }
        agregarAlternativa(seleccion, hoteles, variante);

        // Incluir un servicio disponible de la ciudad incluso si no tiene las categorias anteriores.
        if (seleccion.isEmpty()) agregarAlternativa(seleccion, servicios, variante);
        return new ArrayList<>(seleccion);
    }

    private List<String> seleccionarExcursion(List<Servicio> servicios, String destinoBase,
                                             List<Servicio> atracciones, Parametros p,
                                             int variante) {
        LinkedHashSet<String> seleccion = new LinkedHashSet<>();

        agregarAlternativa(seleccion,
                servicios.stream().filter(s -> "VEHICULO".equalsIgnoreCase(s.categoria)).toList(),
                variante);

        List<Servicio> guias = servicios.stream()
                .filter(s -> "GUIA".equalsIgnoreCase(s.categoria)).toList();
        if (p.idioma != null && !p.idioma.isBlank()) {
            guias = guias.stream().filter(g -> g.atributosExtra != null
                    && Arrays.stream(g.atributosExtra.getOrDefault("idiomas", "").split("[,; ]+"))
                    .anyMatch(i -> i.equalsIgnoreCase(p.idioma))).toList();
        }
        agregarAlternativa(seleccion, guias, variante);

        for (Servicio atraccion : atracciones) {
            seleccion.add(atraccion.id);
            Map<String, String> attrs = atraccion.atributosExtra;
            String zonaAtraccion = attrs.getOrDefault("zona", atraccion.nombre);
            String alojamientoZona = attrs.getOrDefault("alojamientoZona", "");

            seleccion.addAll(buscarRuta(servicios, destinoBase, zonaAtraccion,
                    "ida", variante));

            if (!alojamientoZona.isBlank()) {
                agregarHotelZona(seleccion, servicios, alojamientoZona, p, variante);
            }

            seleccion.addAll(buscarRuta(servicios, zonaAtraccion, destinoBase,
                    "vuelta", variante));

            agregarHotelZona(seleccion, servicios, destinoBase, p, variante);
        }

        return new ArrayList<>(seleccion);
    }

    private void agregarHotelZona(Set<String> ids, List<Servicio> servicios, String zona,
                                  Parametros p, int variante) {
        List<Servicio> hoteles = servicios.stream()
                .filter(s -> "HOTEL".equalsIgnoreCase(s.categoria))
                .filter(s -> s.atributosExtra != null)
                .filter(s -> zona.equalsIgnoreCase(
                        s.atributosExtra.getOrDefault("zona", "")))
                .toList();
        if (p.hotelEstrellas != null) {
            hoteles = hoteles.stream()
                    .filter(h -> String.valueOf(p.hotelEstrellas)
                            .equals(h.atributosExtra.get("estrellas")))
                    .toList();
        }
        if (hoteles.isEmpty()) {
            hoteles = servicios.stream()
                    .filter(s -> "HOTEL".equalsIgnoreCase(s.categoria))
                    .filter(s -> s.atributosExtra != null)
                    .filter(s -> p.hotelEstrellas == null
                            || String.valueOf(p.hotelEstrellas)
                            .equals(s.atributosExtra.get("estrellas")))
                    .toList();
        }
        agregarAlternativa(ids, hoteles, variante);
    }

    private List<String> buscarRuta(List<Servicio> servicios, String origen, String destino,
                                    String sentido, int variante) {
        if (origen == null || destino == null) return List.of();

        Map<String, List<Servicio>> vecinos = new LinkedHashMap<>();
        for (Servicio s : servicios) {
            if (s.atributosExtra == null) continue;
            if (!Set.of("TREN", "BUS", "TRASLADO").contains(
                    s.categoria == null ? "" : s.categoria.toUpperCase(Locale.ROOT))) continue;

            String sentidoServicio = s.atributosExtra.getOrDefault("sentido", "");
            if (!sentidoServicio.isBlank()
                    && !sentido.equalsIgnoreCase(sentidoServicio)) continue;

            String origenServicio = s.atributosExtra.getOrDefault("origen", "");
            String destinoServicio = s.atributosExtra.getOrDefault("destinoTramo", "");
            if (origenServicio.isBlank() || destinoServicio.isBlank()) continue;
            vecinos.computeIfAbsent(origenServicio, k -> new ArrayList<>()).add(s);
        }

        for (List<Servicio> opciones : vecinos.values()) {
            opciones.sort(Comparator.comparingDouble(s -> s.precio));
        }

        LinkedHashMap<String, Servicio> padre = new LinkedHashMap<>();
        LinkedHashMap<String, String> padreNombre = new LinkedHashMap<>();
        Queue<String> cola = new ArrayDeque<>();
        String inicio = origen.trim();
        cola.add(inicio);
        padreNombre.put(inicio, null);

        while (!cola.isEmpty()) {
            String nodo = cola.remove();
            if (nodo.equalsIgnoreCase(destino.trim())) break;
            List<Servicio> opciones = vecinos.getOrDefault(nodo, List.of());
            for (int i = 0; i < opciones.size(); i++) {
                Servicio s = opciones.get((i + variante) % opciones.size());
                String siguiente = s.atributosExtra.get("destinoTramo");
                if (siguiente == null || padreNombre.containsKey(siguiente)) continue;
                padre.put(siguiente, s);
                padreNombre.put(siguiente, nodo);
                cola.add(siguiente);
            }
        }

        if (!padreNombre.containsKey(destino)
                && !inicio.equalsIgnoreCase(destino)) return List.of();

        LinkedHashSet<String> ruta = new LinkedHashSet<>();
        String actual = destino;
        while (actual != null && !actual.equalsIgnoreCase(inicio)) {
            Servicio s = padre.get(actual);
            if (s == null) break;
            ruta.add(s.id);
            actual = padreNombre.get(actual);
        }
        List<String> invertida = new ArrayList<>(ruta);
        Collections.reverse(invertida);
        return invertida;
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

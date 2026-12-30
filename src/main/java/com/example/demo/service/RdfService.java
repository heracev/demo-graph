package com.example.demo.service;

import com.example.demo.dto.JsonServicioRepository;
import com.example.demo.dto.ServicioMaestro;
import com.example.demo.model.Parametros;
import com.example.demo.model.Servicio;
import org.apache.jena.ontology.OntModel;
import org.apache.jena.ontology.OntModelSpec;
import org.apache.jena.query.*;
import org.apache.jena.rdf.model.*;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RdfService {

    private static final String NS = "http://example.com/service#";
    private final OntModel model;


    public RdfService(JsonServicioRepository repo) {
        OntModelSpec spec = new OntModelSpec(OntModelSpec.OWL_MEM);
        spec.setReasoner(new org.apache.jena.reasoner.rulesys.OWLMicroReasonerFactory().create(null));
        this.model = ModelFactory.createOntologyModel(spec);
        cargarOntologia(repo.findAll());
    }

    private void cargarOntologia(List<ServicioMaestro> servicios) {
        Resource Service = model.createResource(NS + "Service");
        Resource Patrimonio = model.createResource(NS + "PatrimonioHistorico");
        Resource Vehiculo = model.createResource(NS + "Vehiculo");
        Resource Guia = model.createResource(NS + "Guia");
        Resource Museo = model.createResource(NS + "Museo");
        Resource Iglesia = model.createResource(NS + "Iglesia");
        Resource Punto = model.createResource(NS + "PuntoHistorico");
        Resource Hotel = model.createResource(NS + "Hotel");
        Resource Tren = model.createResource(NS + "TREN");
        Resource Bus = model.createResource(NS + "BUS");
        Resource Traslado = model.createResource(NS + "TRASLADO");

        Vehiculo.addProperty(RDFS.subClassOf, Service);
        Guia.addProperty(RDFS.subClassOf, Service);
        Hotel.addProperty(RDFS.subClassOf, Service);
        Tren.addProperty(RDFS.subClassOf, Service);
        Bus.addProperty(RDFS.subClassOf, Service);
        Traslado.addProperty(RDFS.subClassOf, Service);
        Patrimonio.addProperty(RDFS.subClassOf, Service);
        Museo.addProperty(RDFS.subClassOf, Patrimonio);
        Iglesia.addProperty(RDFS.subClassOf, Patrimonio);
        Punto.addProperty(RDFS.subClassOf, Patrimonio);

        Property ubicadoEn = model.createProperty(NS + "ubicadoEn");
        Property categoria = model.createProperty(NS + "categoria");
        Property precio = model.createProperty(NS + "precio");
        Property duracion = model.createProperty(NS + "duracionMin");
        Property zona = model.createProperty(NS + "zona");
        Property estrella = model.createProperty(NS + "estrellas");
        Property tramo = model.createProperty(NS + "tramo");
        Property sentido = model.createProperty(NS + "sentido");
        Property origen = model.createProperty(NS + "origen");
        Property destinoTramo = model.createProperty(NS + "destinoTramo");

        for (ServicioMaestro m : servicios) {
            Resource s = model.createResource(NS + m.id());
            s.addProperty(RDF.type, model.createResource(NS + m.categoria().name()));
            s.addProperty(RDFS.label, m.nombre());
            s.addProperty(ubicadoEn, m.destino());
            s.addProperty(categoria, m.categoria().name());
            double p = (m.precio() != null) ? m.precio().doubleValue() : 0.0;
            s.addProperty(precio, model.createTypedLiteral(p));
            s.addProperty(duracion, model.createTypedLiteral(
                    m.duracionVisita() != null ? (int) m.duracionVisita().toMinutes() : 0));
            if (m.atributosExtra() != null) {
                m.atributosExtra().forEach((k, v) -> {
                    switch (k) {
                        case "zona" -> s.addProperty(model.createProperty(NS + "zona"), v);
                        case "estrellas" -> s.addProperty(model.createProperty(NS + "estrellas"), v);
                        case "tramo" -> s.addProperty(model.createProperty(NS + "tramo"), v);
                        case "sentido" -> s.addProperty(model.createProperty(NS + "sentido"), v);
                        case "origen" -> s.addProperty(model.createProperty(NS + "origen"), v);
                        case "destinoTramo" -> s.addProperty(model.createProperty(NS + "destinoTramo"), v);
                        case "tipo" -> s.addProperty(model.createProperty(NS + "tipo"), v);
                        case "rol" -> s.addProperty(model.createProperty(NS + "rol"), v);
                        case "entradaId" -> s.addProperty(model.createProperty(NS + "entradaId"), v);
                        case "alojamientoZona" -> s.addProperty(model.createProperty(NS + "alojamientoZona"), v);
                        case "destinoBase" -> s.addProperty(model.createProperty(NS + "destinoBase"), v);
                        case "atraccionId" -> s.addProperty(model.createProperty(NS + "atraccionId"), v);
                    }
                });
            }
        }
    }

    public List<Servicio> consultarCandidatos(Parametros p) {
        if (p.destinos == null || p.destinos.isEmpty()) return List.of();
        String sparql = """
        PREFIX svc: <http://example.com/service#>
        PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
        SELECT ?s ?nombre ?ciudad ?precio ?duracion ?categoria ?zona ?tramo ?sentido ?estrellas ?origen ?destinoTramo ?tipo ?rol ?entradaId ?alojamientoZona ?destinoBase ?atraccionId
        WHERE {
          ?s rdfs:label ?nombre ;
             svc:ubicadoEn ?ciudad ;
             svc:precio ?precio ;
             svc:duracionMin ?duracion ;
             svc:categoria ?categoria .
          OPTIONAL { ?s svc:zona ?zona }
          OPTIONAL { ?s svc:tramo ?tramo }
          OPTIONAL { ?s svc:sentido ?sentido }
          OPTIONAL { ?s svc:estrellas ?estrellas }
          OPTIONAL { ?s svc:origen ?origen }
          OPTIONAL { ?s svc:destinoTramo ?destinoTramo }
          OPTIONAL { ?s svc:tipo ?tipo }
          OPTIONAL { ?s svc:rol ?rol }
          OPTIONAL { ?s svc:entradaId ?entradaId }
          OPTIONAL { ?s svc:alojamientoZona ?alojamientoZona }
          OPTIONAL { ?s svc:destinoBase ?destinoBase }
          OPTIONAL { ?s svc:atraccionId ?atraccionId }
          FILTER(?precio <= %f)
        }
        """.formatted(
                p.presupuestoMax > 0 ? p.presupuestoMax : 10000
        );

        Query query = QueryFactory.create(sparql);
        List<Servicio> resultados = new ArrayList<>();
        try (QueryExecution qe = QueryExecutionFactory.create(query, model)) {
            ResultSet rs = qe.execSelect();
            while (rs.hasNext()) {
                QuerySolution sol = rs.nextSolution();
                Servicio s = new Servicio();
                s.id = sol.getResource("s").getLocalName();
                s.nombre = sol.getLiteral("nombre").getString();
                s.ciudad = sol.getLiteral("ciudad").getString();
                if (p.destinos.stream().filter(java.util.Objects::nonNull)
                        .noneMatch(d -> d.trim().equalsIgnoreCase(s.ciudad.trim()))) continue;
                s.precio = sol.getLiteral("precio").getDouble();
                s.duracionMin = sol.getLiteral("duracion").getInt();
                s.categoria = sol.getLiteral("categoria").getString();
                s.atributosExtra = new java.util.HashMap<>();
                if (sol.contains("zona")) s.atributosExtra.put("zona", sol.getLiteral("zona").getString());
                if (sol.contains("tramo")) s.atributosExtra.put("tramo", sol.getLiteral("tramo").getString());
                if (sol.contains("sentido")) s.atributosExtra.put("sentido", sol.getLiteral("sentido").getString());
                if (sol.contains("estrellas")) s.atributosExtra.put("estrellas", sol.getLiteral("estrellas").getString());
                if (sol.contains("origen")) s.atributosExtra.put("origen", sol.getLiteral("origen").getString());
                if (sol.contains("destinoTramo")) s.atributosExtra.put("destinoTramo", sol.getLiteral("destinoTramo").getString());
                if (sol.contains("tipo")) s.atributosExtra.put("tipo", sol.getLiteral("tipo").getString());
                if (sol.contains("rol")) s.atributosExtra.put("rol", sol.getLiteral("rol").getString());
                if (sol.contains("entradaId")) s.atributosExtra.put("entradaId", sol.getLiteral("entradaId").getString());
                if (sol.contains("alojamientoZona")) s.atributosExtra.put("alojamientoZona", sol.getLiteral("alojamientoZona").getString());
                if (sol.contains("destinoBase")) s.atributosExtra.put("destinoBase", sol.getLiteral("destinoBase").getString());
                if (sol.contains("atraccionId")) s.atributosExtra.put("atraccionId", sol.getLiteral("atraccionId").getString());
                resultados.add(s);
            }
        }
        return resultados;
    }
}
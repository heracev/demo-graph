package com.example.demo.service;

import com.example.demo.dto.JsonServicioRepository;
import com.example.demo.dto.ServicioMaestro;
import com.example.demo.model.Parametros;
import com.example.demo.model.Servicio;
import org.apache.jena.ontology.OntModel;
import org.apache.jena.ontology.OntModelSpec;
import org.apache.jena.query.*;
import org.apache.jena.rdf.model.*;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.io.ClassPathResource;

@Service
public class RdfService {

    private static final String NS = "http://example.org/tour#";
    private final OntModel model;


    public RdfService(JsonServicioRepository repo) throws IOException {
        OntModelSpec spec = new OntModelSpec(OntModelSpec.OWL_MEM);
        spec.setReasoner(new org.apache.jena.reasoner.rulesys.OWLMicroReasonerFactory().create(null));
        this.model = ModelFactory.createOntologyModel(spec);
        try (var ontology = new ClassPathResource("ontology/tour.ttl").getInputStream()) {
            RDFDataMgr.read(model, ontology, Lang.TURTLE);
        }
        cargarOntologia(repo.findAll());
    }

    private void cargarOntologia(List<ServicioMaestro> servicios) {
        for (ServicioMaestro m : servicios) {
            Resource s = model.createResource(NS + m.id());
            s.addProperty(RDF.type, model.createResource(m.categoria().iri()));
            s.addProperty(RDFS.label, m.nombre());
            s.addProperty(model.createProperty(NS + "ubicadoEn"), m.destino());
            s.addProperty(model.createProperty(NS + "categoria"), m.categoria().name());
            double p = (m.precio() != null) ? m.precio().doubleValue() : 0.0;
            s.addProperty(model.createProperty(NS + "precio"), model.createTypedLiteral(p));
            s.addProperty(model.createProperty(NS + "duracionMin"), model.createTypedLiteral(
                    m.duracionVisita() != null ? (int) m.duracionVisita().toMinutes() : 0));
            if (m.capacidadMaxima() != null) {
                s.addLiteral(model.createProperty(NS + "capacidadMaxima"), m.capacidadMaxima());
            }
            if (m.atributosExtra() != null) {
                m.atributosExtra().forEach((key, value) ->
                        s.addProperty(model.createProperty(NS + key), value));
            }
        }
    }

    public List<Servicio> consultarCandidatos(Parametros p) {
        if (p.destinos == null || p.destinos.isEmpty()) return List.of();
        String sparql = """
        PREFIX svc: <http://example.org/tour#>
        PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
        SELECT ?s ?nombre ?ciudad ?precio ?duracion ?categoria ?zona ?tramo ?sentido ?estrellas ?origen ?destinoTramo ?tipo ?rol ?entradaId ?alojamientoZona ?destinoBase ?atraccionId ?capacidadMaxima ?nivelServicio ?tipoServicio ?tipoVehiculo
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
          OPTIONAL { ?s svc:capacidadMaxima ?capacidadMaxima }
          OPTIONAL { ?s svc:nivelServicio ?nivelServicio }
          OPTIONAL { ?s svc:tipoServicio ?tipoServicio }
          OPTIONAL { ?s svc:tipoVehiculo ?tipoVehiculo }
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
                if (sol.contains("capacidadMaxima")) {
                    s.capacidadMaxima = sol.getLiteral("capacidadMaxima").getInt();
                }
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
                if (sol.contains("nivelServicio")) s.atributosExtra.put("nivelServicio", sol.getLiteral("nivelServicio").getString());
                if (sol.contains("tipoServicio")) s.atributosExtra.put("tipoServicio", sol.getLiteral("tipoServicio").getString());
                if (sol.contains("tipoVehiculo")) s.atributosExtra.put("tipoVehiculo", sol.getLiteral("tipoVehiculo").getString());
                resultados.add(s);
            }
        }
        return resultados;
    }
}
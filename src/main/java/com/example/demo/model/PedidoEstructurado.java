package com.example.demo.model;

import java.util.Map;
import java.util.List;

public class PedidoEstructurado {
    public List<String> destinos;        // LIMA, AREQUIPA, CUSCO
    public Integer duracionDias;
    public Integer adultos;
    public Double presupuestoMaximo;
    public String moneda;
    public List<String> intereses;
    public List<String> lugaresDeseados;
    public Map<String, Integer> nochesPorLugar;
    public String calidadServicio;
    public Integer hotelEstrellas;
    public List<String> restricciones;
    public String prioridad;
    public List<String> zonas;             // ej. ["Machu Picchu", "Aguas Calientes"]
    public String idiomaGuia;
}

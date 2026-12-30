package com.example.demo.model;

import java.util.List;

public class PedidoEstructurado {
    public List<String> destinos;        // LIMA, AREQUIPA, CUSCO
    public Integer duracionDias;
    public int adultos;
    public Double presupuestoMaximo;
    public String moneda;
    public List<String> intereses;
    public List<String> lugaresDeseados;
    public String alojamiento;             // ECONOMICO, ESTANDAR, LUJO
    public List<String> restricciones;
    public String prioridad;
    public Integer hotelEstrellas;         // derivado de alojamiento o pedido directo
    public List<String> zonas;             // ej. ["Machu Picchu", "Aguas Calientes"]
    public String idiomaGuia;
}

package com.example.demo.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Parametros {
    public List<String> destinos = new ArrayList<>();
    public double presupuestoMax;
    public int duracionMaxMin;
    public List<String> zonas;      // ej. ["Machu Picchu", "Aguas Calientes"]
    public Map<String, Integer> nochesPorZona = new LinkedHashMap<>();
    public String calidadServicio;
    public Integer hotelEstrellas;
    public int cantidadPasajeros;
    public List<String> preferencias;
    public String zonaPrincipal;   // primera zona detectada (ej. Machu Picchu)
    public String zonaAlojamiento; // zona de hotel solicitada (ej. Aguas Calientes)
    public String tipoEntrada;
    public String tipoVisita;// ej. 5
    public String idioma;
}
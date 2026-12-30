package com.example.demo.model;

import java.util.ArrayList;
import java.util.List;

public class Parametros {
    public List<String> destinos = new ArrayList<>();
    public double presupuestoMax;
    public int duracionMaxMin;
    public List<String> zonas;      // ej. ["Machu Picchu", "Aguas Calientes"]
    public Integer hotelEstrellas;
    public List<String> preferencias;
    public String zonaPrincipal;   // primera zona detectada (ej. Machu Picchu)
    public String zonaAlojamiento; // zona de hotel solicitada (ej. Aguas Calientes)
    public String tipoEntrada;
    public String tipoVisita;// ej. 5
    public String idioma;
}
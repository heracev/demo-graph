package com.example.demo.controller;

import com.example.demo.model.ItinerarioResponse;
import com.example.demo.model.TextoRequest;
import com.example.demo.service.ItinerarioService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ItinerarioController {

    private final ItinerarioService service;

    public ItinerarioController(ItinerarioService service) {
        this.service = service;
    }

    @PostMapping("/itinerario")
    public ItinerarioResponse generar(@RequestBody TextoRequest request) {
        return service.generar(request.texto());
    }
}
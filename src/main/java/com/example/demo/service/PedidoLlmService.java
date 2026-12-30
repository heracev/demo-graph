package com.example.demo.service;

import com.example.demo.model.PedidoEstructurado;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;

@Service
public class PedidoLlmService {

    private final ChatClient chatClient;
    private static final Logger log = LoggerFactory.getLogger(PedidoLlmService.class);

    public PedidoLlmService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    public PedidoEstructurado extraer(String textoCliente) {
        String system = """
            Eres un extractor de pedidos turísticos. Devuelve SOLO JSON válido con este esquema:
            {
              "destinos": [],
              "duracionDias": null,
              "adultos": null,
              "presupuestoMaximo": null,
              "moneda": null,
              "intereses": [],
              "lugaresDeseados": [],
              "alojamiento": null,
              "restricciones": [],
              "prioridad": null,
              "hotelEstrellas": null,
              "zonas": [],
              "idiomaGuia": null
            }
            Reglas:
            - "5 estrellas" → hotelEstrellas=5; "4 estrellas" → 4.
            - "francés" → idiomaGuia="fr"; "inglés" → "en"; "alemán" → "de"; "español" → "es".
            - Las ciudades y destinos base van en "destinos".
            - Los atractivos turísticos solicitados van también en "lugaresDeseados".
            - Si un atractivo pertenece a una ciudad, conserva esa ciudad en "destinos" y
              coloca el atractivo en "lugaresDeseados"; no conviertas el atractivo en ciudad.
            - Si no se indica presupuesto, usar 100000.
            """;
        /*
        return chatClient.prompt()
                .system(system)
                .user(textoCliente)
                .call()
                .entity(PedidoEstructurado.class);
        */
        var converter = new BeanOutputConverter<>(PedidoEstructurado.class);

        // 2. Ejecutamos la llamada obteniendo el ChatResponse completo
        ChatResponse response = chatClient.prompt()
                .system(system + "\n" + converter.getFormat())
                .user(textoCliente)
                .call()
                .chatResponse();

        // 3. AQUÍ pintas el log con el texto exacto que devolvió Ollama
        // (Nota: si usas Spring AI anterior a 1.0.0-M6, usa .getContent() en lugar de .getText())
        String jsonCrudo = response.getResult().getOutput().getText();
        log.info("Respuesta cruda de Ollama: \n{}", jsonCrudo);

        // 4. Convertimos el JSON crudo a tu objeto Java y lo logueamos
        PedidoEstructurado resultado = converter.convert(jsonCrudo);
        log.info("Objeto PedidoEstructurado mapeado: {}", resultado);

        return resultado;
    }
}
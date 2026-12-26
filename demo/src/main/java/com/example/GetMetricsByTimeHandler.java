package com.example;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

public class GetMetricsByTimeHandler implements HttpHandler {
    private final DataBase db;

    public GetMetricsByTimeHandler(DataBase db) {
        this.db = db;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "GET");
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            LocalDateTime from;
            LocalDateTime to;

            try {
                Map<String, String> params = parseQuery(exchange.getRequestURI().getRawQuery());

                from = LocalDateTime.parse(params.getOrDefault("from", ""));
                to = LocalDateTime.parse(params.getOrDefault("to", ""));

                if (from.isAfter(to)) {
                    send(exchange, 400, "text/plain", "from должна быть не позже to");
                    return;
                }
            } catch (DateTimeParseException | IllegalArgumentException e) {
                send(exchange, 400, "text/plain",
                    "Укажи from и to в формате YYYY-MM-DDTHH:MM:SS");
                return;
            }

            String json;
            try {
                json = ParseToJson.convertToJson(db.GetFromDateMetrics(from, to));
            } catch (SQLException | JsonProcessingException e) {
                e.printStackTrace();
                send(exchange, 500, "text/plain", "Не удалось получить метрики");
                return;
            }

            send(exchange, 200, "application/json", json);
        } finally {
            exchange.close();
        }
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> params = new HashMap<>();

        if (query != null) {
            for (String part : query.split("&")) {
                String[] pair = part.split("=", 2);
                if (pair.length == 2) {
                    params.put(
                        URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(pair[1], StandardCharsets.UTF_8)
                    );
                }
            }
        }

        return params;
    }

    private static void send(
            HttpExchange exchange, int status, String contentType, String text
    ) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set(
            "Content-Type", contentType + "; charset=utf-8"
        );
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
package com.example;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;


public class GetLastMetricHandler implements HttpHandler{
    private final DataBase db;

    public GetLastMetricHandler(DataBase db) {
        this.db = db;
    }
    @Override
    public void handle(HttpExchange exchange) throws IOException{
        try{
            String method = exchange.getRequestMethod();
            if(!"GET".equalsIgnoreCase(method)){
                exchange.getResponseHeaders().set("Allow", "GET");
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            byte[] body;
            try {
                String json = ParseToJson.convertToJson(db.GetLastMetrics());
                body = json.getBytes(StandardCharsets.UTF_8);
            } 
            catch (SQLException | JsonProcessingException e) {
                e.printStackTrace();
                exchange.sendResponseHeaders(500, -1);
                return;
            }

            exchange.getResponseHeaders().set(
                "Content-Type", "application/json; charset=utf-8"
            );
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
        finally {
            exchange.close();
        }
    }
}

package com.example;

import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.sql.SQLException;

public class server {
    public static void main(String[] args) throws IOException, SQLException{
        DataBase db = new DataBase();
        MetricsAssembly metricsAssembly = new MetricsAssembly(db);
        String bindAddress = System.getenv().getOrDefault("PCMONITOR_HTTP_BIND", "127.0.0.1");
        HttpServer server = HttpServer.create(new InetSocketAddress(bindAddress, 8080), 0);
        server.createContext("/metrics/latest", new GetLastMetricHandler(db));
        server.createContext("/metrics/range", new GetMetricsByTimeHandler(db));
        server.start();
        metricsAssembly.UpdateMetrics();
    }
}

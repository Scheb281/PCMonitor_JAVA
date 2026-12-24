package com.example;

import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.InetSocketAddress;

public class server {
    public static void Main(String[] args) throws IOException{
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.start();
    }
}

package com.Api;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.LinkedList;
import java.util.List;

public class Webserver {
    // A list to store the system output
    private static List<String> systemOutLog = new LinkedList<>();

    public static void start() throws IOException {
        new Thread(() -> {
            int port = 2083;
            // Create an HTTP server listening on port 8080
            HttpServer server;
            try {
                server = HttpServer.create(new InetSocketAddress(port), 0);

                // Define the handler for requests
                server.createContext("/", new HttpHandler() {
                    @Override
                    public void handle(HttpExchange exchange) throws IOException {
                        StringBuilder response = new StringBuilder();

                        // Generate HTML content to display the system output log
                        response.append("<html><body>");
                        response.append("<h1>System.out Output:</h1>");
                        for (String log : systemOutLog) {
                            response.append("<p>").append(log).append("</p>");
                        }
                        response.append("</body></html>");

                        // Send the response headers
                        exchange.sendResponseHeaders(200, response.length());

                        // Write the response to the output stream
                        OutputStream os = exchange.getResponseBody();
                        os.write(response.toString().getBytes());
                        os.close();
                    }
                });

                // Start the server
                server.setExecutor(null); // Default executor
                server.start();
                System.out.println("Server is running on http://localhost:" + port);

                // Simulate System.out output being added to the log
                for (int i = 1; i <= 10; i++) {
                    String message = "This is output line " + i;
                    logSystemOutput(message);
                    System.out.println(message);

                    // Simulate delay
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        e.printStackTrace();
                    }
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }).start();
    };

    // This method simulates capturing System.out output into the log
    private static void logSystemOutput(String message) {
        systemOutLog.add(message);
        // Keep the log size limited to the last 100 lines
        if (systemOutLog.size() > 100) {
            systemOutLog.remove(0);
        }
    }
}

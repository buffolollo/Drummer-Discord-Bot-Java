package com.Api;

import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class Response {
    private Socket clientSocket;
    private PrintWriter out;
    int status = 200;

    public Response(Socket clientSocket, PrintWriter out) {
        this.clientSocket = clientSocket;
        this.out = out;
    }

    public Response status(int status) {
        this.status = status;
        return this;
    }

    public void send(String body) {
        // Determine content type based on the content
        String contentType;
        try {
            JsonParser.parseString(body);

            contentType = "application/json";
        } catch (JsonSyntaxException e) {
            if (body.contains("<html>")) {
                contentType = "text/html";
            } else {
                contentType = "text/plain";
            }
        }

        // Prepare HTTP response
        out.println("HTTP/1.1 " + status + " OK");
        out.println("Content-Length: " + body.getBytes(StandardCharsets.UTF_8).length);
        out.println("Content-Type: " + contentType);

        out.println();

        out.println(body);

        close();
    }

    public void send(String[] body) {
        out.println("HTTP/1.1 " + status + " OK");
        out.println("Content-Length: " + body.length);

        if (body.toString().contains("<html>")) {
            out.println("Content-Type: text/html");
        } else {
            try {
                JsonParser.parseString(body.toString());

                out.println("Content-Type: application/json");
            } catch (JsonSyntaxException e) {
                out.println("Content-Type: text/plain");
            }
        }

        out.println();
        for (String s : body) {
            out.println(s);
        }

        close();
    }

    private void close() {
        try {
            out.close();
            clientSocket.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}

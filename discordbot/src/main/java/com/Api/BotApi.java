package com.Api;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

import net.dv8tion.jda.api.JDA;

public class BotApi {
    public static void API(JDA client) {
        int port = 8086;

        try {
            @SuppressWarnings("resource")
            ServerSocket serverSocket = new ServerSocket(port);
            System.out.println("⚡️Server is running at http://192.168.1.232:" + port);

            while (true) {
                Socket clientSocket = serverSocket.accept();
                ClientHandler clientHandler = new ClientHandler(clientSocket);

                clientHandler.get("/api", (req, res) -> {
                    res.send("Hello from the API!");
                });

                clientHandler.get("/api/test", (req, res) -> {
                    res.status(404).send("Test error!");
                });

                clientHandler.get("/music/:guildid/queue", (req, res) -> {
                    String guildId = req.params.get("guildid");
                    Queue queue = Queues.getQueue(guildId);

                    if (queue == null) {
                        res.status(404).send("Queue not found!");
                        return;
                    }

                    res.send(queue.geSongJson());
                });

                clientHandler.get("/queue/:id/:test", (req, res) -> {
                    res.send("Param: " + req.params.get("id") + "| |" + req.params.get("test"));
                });

                clientHandler.post("/add/:id", (req, res) -> {
                    res.send("POST request received! |" + req.params.get("id") + "|" + req.body.get("name") + "|"
                            + req.body.get("age") + "|");
                });

                new Thread(clientHandler).start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
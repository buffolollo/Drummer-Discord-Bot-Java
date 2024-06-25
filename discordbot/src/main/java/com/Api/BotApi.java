package com.Api;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.google.gson.Gson;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import net.dv8tion.jda.api.JDA;

public class BotApi {
    public static void API(JDA client) {
        int port = 8086;

        try {
            @SuppressWarnings("resource")
            ServerSocket serverSocket = new ServerSocket(port);
            System.out.println("Server started on port " + port);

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
                    Queue queue = Queues.getQueue(req.params.get("guildid"));

                    if (queue == null) {
                        res.status(404).send("Queue not found!");
                        return;
                    }

                    ArrayList<Song> songs = queue.getSongs();

                    Gson gson = new Gson();

                    Map<String, String> song = new HashMap<>();
                    song.put("title", songs.get(0).getTitle());
                    song.put("url", songs.get(0).getUrl());
                    song.put("duration", String.valueOf(songs.get(0).getDuration()));

                    String json = gson.toJson(song);

                    res.send(json);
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
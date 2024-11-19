package com.Api;

import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import it.buffolollo.Api;
import java.io.IOException;

import net.dv8tion.jda.api.JDA;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class BotApi {
    private static Logger logger = LogManager.getLogger(BotApi.class);

    public static void API(JDA client) {
        int port = 8086;

        try {
            Api api = new Api(port);

            api.get("/api", (req, res) -> {
                res.send("Hello from the API!");
            });

            api.get("/api/test", (req, res) -> {
                res.status(404).send("Test error!");
            });

            api.get("/music/:guildid/queue", (req, res) -> {
                String guildId = req.params.get("guildid");
                Queue queue = Queues.getQueue(guildId);

                if (queue == null) {
                    res.status(404).send("Queue not found!");
                    return;
                }

                res.send(queue.getSongJson());
            });

            api.get("/queue/:id/:test", (req, res) -> {
                res.send("Param: " + req.params.get("id") + "| |" + req.params.get("test"));
            });

            api.post("/add/:id", (req, res) -> {
                res.send("POST request received! |" + req.params.get("id") + "|" + req.body.get("name") + "|"
                        + req.body.get("age") + "|");
            });

            api.listen(() -> {
                logger.info("⚡️Server is running at http://192.168.1.232:" + port);
            });
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}